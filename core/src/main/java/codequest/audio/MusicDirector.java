package codequest.audio;

import codequest.audio.Audio.Track;

/**
 * Decides which background track is playing and how loud it is, fading one track out before the next one fades in so the
 * music never cuts off or jumps. It knows nothing about libGDX: {@link Audio} gives it a way to start and pause a track and
 * applies the level it returns, which keeps the fading rules testable without a sound card.
 */
final class MusicDirector {

    /** Seconds the old track takes to fade out, and the new one to fade in. */
    static final float FADE_OUT = 0.6f;
    static final float FADE_IN = 1.0f;

    /** What the director can do to a track. */
    interface Output {
        /** Starts (or resumes) the track silently; fromStart plays it from its beginning instead of where it stopped. */
        void start(Track track, boolean fromStart);

        /** Stops the track where it is, so it can be resumed later. */
        void pause(Track track);
    }

    private Track wanted;
    private Track playing;
    private boolean restart;
    /** How loud the playing track is, 0 to 1 (before the volume setting). */
    private float level;

    /** Asks for a track (null for silence). Asking for the one already wanted changes nothing. */
    void request(Track track) {
        if (track == wanted) {
            return;
        }
        wanted = track;
        restart = track != null && track.restartsEachTime();
    }

    /** Moves the fade on by dt seconds and returns the level of {@link #playing()}. */
    float update(float dt, Output out) {
        if (playing != wanted) {
            if (playing != null && level > 0f) {
                level = Math.max(0f, level - dt / FADE_OUT);
                if (level > 0f) {
                    return level;
                }
            }
            if (playing != null) {
                out.pause(playing);
            }
            playing = wanted;
            level = 0f;
            if (playing != null) {
                out.start(playing, restart);
            }
        }
        if (playing != null && level < 1f) {
            level = Math.min(1f, level + dt / FADE_IN);
        }
        return level;
    }

    /** The track that is audible now (it may still be fading in or out), or null. */
    Track playing() {
        return playing;
    }

    Track wanted() {
        return wanted;
    }
}
