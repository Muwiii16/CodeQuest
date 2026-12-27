package codequest.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The game's sound: background music that changes with what the player is doing, and short sound effects.
 *
 * <ul>
 * <li>{@link Track#MENU}: every screen outside a lesson (login, menus, results, the professor screens);</li>
 * <li>{@link Track#WALK_1} / {@link Track#WALK_2}: the hero walking between towers (a lesson alternates between the two);</li>
 * <li>{@link Track#CHALLENGE}: while a question is open and the projectile is flying;</li>
 * <li>{@link Sfx#HURT}: the hit that lands after a wrong answer or a question that ran out of time;</li>
 * <li>{@link Sfx#STRIKE} then {@link Sfx#CORRECT}: the weapon swinging after a right answer, and the projectile going back;</li>
 * <li>{@link Sfx#CLICK}, {@link Sfx#HINT}: a button press, and a hint being opened;</li>
 * <li>{@link Sfx#WIN} / {@link Sfx#LOSE}: the lesson ending; {@link Sfx#REWARD}: the reward item being revealed.</li>
 * </ul>
 *
 * Music changes with a fade. F9 turns the sound off and on, F7 and F8 turn it down and up; the choice is remembered. Sound
 * is never allowed to break the game: with no sound card, or a file that cannot be opened, every call quietly does nothing.
 * All calls are for the render thread.
 */
public final class Audio {

    /** Background music: where the file is, how loud it is next to the others, and whether it starts over each time. */
    public enum Track {
        MENU("audio/music/menu.mp3", 0.75f, false),
        WALK_1("audio/music/walk1.mp3", 1.0f, false),
        WALK_2("audio/music/walk2.mp3", 0.82f, false),
        CHALLENGE("audio/music/challenge.mp3", 0.80f, true);

        private final String path;
        private final float gain;
        private final boolean restartsEachTime;

        Track(String path, float gain, boolean restartsEachTime) {
            this.path = path;
            this.gain = gain;
            this.restartsEachTime = restartsEachTime;
        }

        public String path() {
            return path;
        }

        /** The loudness of this track compared with the others (the recordings were mastered at different levels). */
        public float gain() {
            return gain;
        }

        /** True when every question starts the track from the top; the walking and menu music carry on where they stopped. */
        public boolean restartsEachTime() {
            return restartsEachTime;
        }
    }

    /** Short sound effects. */
    public enum Sfx {
        HURT("audio/sfx/hurt.mp3", 1.0f),
        CLICK("audio/sfx/click.mp3", 0.9f),
        STRIKE("audio/sfx/strike.mp3", 1.0f),
        CORRECT("audio/sfx/correct.mp3", 0.45f),
        HINT("audio/sfx/hint.mp3", 0.6f),
        WIN("audio/sfx/win.mp3", 0.4f),
        LOSE("audio/sfx/lose.mp3", 1.0f),
        REWARD("audio/sfx/reward.mp3", 1.0f);

        private final String path;
        private final float gain;

        Sfx(String path, float gain) {
            this.path = path;
            this.gain = gain;
        }

        public String path() {
            return path;
        }
    }

    /** Volume steps: 0 is silent, 10 is the loudest. */
    static final int MAX_STEPS = 10;
    /** The recordings are mastered close to full scale, so the music sits well below it to leave room for effects. */
    static final float MUSIC_BASE = 0.35f;
    private static final float NOTICE_SECONDS = 1.8f;
    private static final String PREFS = "codequest-sound";

    private static final MusicDirector DIRECTOR = new MusicDirector();
    private static final Map<Track, Music> MUSIC = new EnumMap<>(Track.class);
    private static final Map<Sfx, Sound> SOUNDS = new EnumMap<>(Sfx.class);
    /** Files that could not be opened: not tried again (and not reported again) this run. */
    private static final Set<Object> BROKEN = new HashSet<>();

    private static int steps = MAX_STEPS;
    private static boolean muted;
    private static boolean loadedSettings;
    private static String notice;
    private static float noticeAge = NOTICE_SECONDS;
    /** Which of the two walking tracks the next lesson uses. */
    private static int walkCount;

    private static final MusicDirector.Output OUTPUT = new MusicDirector.Output() {
        @Override
        public void start(Track track, boolean fromStart) {
            Music m = player(track);
            if (m == null) {
                return;
            }
            try {
                m.setVolume(0f); // silent first: the fade brings it in
                if (fromStart) {
                    m.stop();
                }
                m.play();
            } catch (RuntimeException e) {
                broken(track, e);
            }
        }

        @Override
        public void pause(Track track) {
            Music m = MUSIC.get(track);
            if (m != null) {
                try {
                    m.pause();
                } catch (RuntimeException e) {
                    broken(track, e);
                }
            }
        }
    };

    private Audio() {
    }

    // ── What the game asks for ───────────────────────────

    /** Plays this music (fading out whatever played before). Asking again for the track that is playing does nothing. */
    public static void music(Track track) {
        DIRECTOR.request(track);
    }

    /** Plays a short sound effect now. */
    public static void sfx(Sfx effect) {
        if (!usable() || muted || steps == 0) {
            return;
        }
        Sound sound = SOUNDS.get(effect);
        if (sound == null && !BROKEN.contains(effect)) {
            try {
                sound = Gdx.audio.newSound(Gdx.files.internal(effect.path));
                SOUNDS.put(effect, sound);
            } catch (RuntimeException e) {
                broken(effect, e);
            }
        }
        if (sound != null) {
            sound.play(effect.gain * master(steps));
        }
    }

    /** The walking track for the next lesson: they take turns, so two lessons in a row do not sound the same. */
    public static Track nextWalkTrack() {
        return walkCount++ % 2 == 0 ? Track.WALK_1 : Track.WALK_2;
    }

    // ── Called by the game loop ──────────────────────────

    /** Reads the saved sound setting. Call once when the game starts. */
    public static void init() {
        loadSettings();
    }

    /** Moves the music fade on and sets its volume. Call once per frame. */
    public static void update(float dt) {
        if (!usable()) {
            return;
        }
        loadSettings();
        float level = DIRECTOR.update(Math.min(dt, 0.1f), OUTPUT);
        Track playing = DIRECTOR.playing();
        if (playing != null) {
            Music m = MUSIC.get(playing);
            if (m != null) {
                m.setVolume(musicVolume(level, playing, steps, muted));
            }
        }
        noticeAge += dt;
    }

    /** F9 sound on/off, F7 quieter, F8 louder. Call once per frame. */
    public static void handleKeys() {
        if (Gdx.input == null) {
            return;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F9)) {
            toggleMute();
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.F7)) {
            changeVolume(-1);
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.F8)) {
            changeVolume(1);
        }
    }

    /** A line to show the player after a sound key ("Sound off", "Volume 70%"), or null once it has been up long enough. */
    public static String notice() {
        return notice != null && noticeAge < NOTICE_SECONDS ? notice : null;
    }

    /** How strongly the notice is shown, 1 and then fading to 0 at the end. */
    public static float noticeAlpha() {
        return Math.max(0f, Math.min(1f, (NOTICE_SECONDS - noticeAge) / 0.4f));
    }

    /** Frees the music and sounds when the game closes. */
    public static void dispose() {
        for (Music m : MUSIC.values()) {
            try {
                m.dispose();
            } catch (RuntimeException ignored) {
                // closing anyway
            }
        }
        MUSIC.clear();
        for (Sound s : SOUNDS.values()) {
            try {
                s.dispose();
            } catch (RuntimeException ignored) {
                // closing anyway
            }
        }
        SOUNDS.clear();
    }

    // ── The sound setting ────────────────────────────────

    static void toggleMute() {
        muted = !muted;
        say(muted ? "Sound off   (F9 turns it on)" : "Sound on   " + percent(steps));
        saveSettings();
    }

    static void changeVolume(int direction) {
        steps = Math.max(0, Math.min(MAX_STEPS, steps + direction));
        muted = false;
        say(steps == 0 ? "Volume 0%" : "Volume " + percent(steps));
        saveSettings();
    }

    private static String percent(int s) {
        return s * 100 / MAX_STEPS + "%";
    }

    private static void say(String text) {
        notice = text;
        noticeAge = 0f;
    }

    private static void loadSettings() {
        if (loadedSettings || Gdx.app == null) {
            return;
        }
        loadedSettings = true;
        try {
            Preferences prefs = Gdx.app.getPreferences(PREFS);
            steps = Math.max(0, Math.min(MAX_STEPS, prefs.getInteger("volume", MAX_STEPS)));
            muted = prefs.getBoolean("muted", false);
        } catch (RuntimeException e) {
            // an unreadable settings file just means the defaults
        }
    }

    private static void saveSettings() {
        try {
            Preferences prefs = Gdx.app.getPreferences(PREFS);
            prefs.putInteger("volume", steps);
            prefs.putBoolean("muted", muted);
            prefs.flush();
        } catch (RuntimeException e) {
            // not being able to remember the setting is not worth an error
        }
    }

    // ── Volume rules ─────────────────────────────────────

    /** The volume setting as a gain. Squared, because loudness is heard on a curve: 50% should sound about half as loud. */
    static float master(int volumeSteps) {
        float f = Math.max(0, Math.min(MAX_STEPS, volumeSteps)) / (float) MAX_STEPS;
        return f * f;
    }

    /** The volume to give the music player: the fade level, the track's own gain and the player's setting. */
    static float musicVolume(float level, Track track, int volumeSteps, boolean isMuted) {
        return isMuted ? 0f : level * track.gain * MUSIC_BASE * master(volumeSteps);
    }

    // ── libGDX plumbing ──────────────────────────────────

    private static boolean usable() {
        return Gdx.audio != null && Gdx.files != null;
    }

    private static Music player(Track track) {
        Music m = MUSIC.get(track);
        if (m == null && !BROKEN.contains(track)) {
            try {
                m = Gdx.audio.newMusic(Gdx.files.internal(track.path));
                m.setLooping(true);
                MUSIC.put(track, m);
            } catch (RuntimeException e) {
                broken(track, e);
            }
        }
        return m;
    }

    private static void broken(Object what, RuntimeException e) {
        if (BROKEN.add(what) && Gdx.app != null) {
            Gdx.app.error("Audio", "Sound " + what + " is not available, continuing without it", e);
        }
    }
}
