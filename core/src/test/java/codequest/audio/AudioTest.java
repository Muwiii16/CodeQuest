package codequest.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import codequest.audio.Audio.Sfx;
import codequest.audio.Audio.Track;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AudioTest {

    /** The game's assets/ folder, whether the tests run from core/ (Gradle) or from the project folder. */
    private static Path assets() {
        Path fromCore = Path.of("..", "assets");
        return Files.isDirectory(fromCore) ? fromCore : Path.of("assets");
    }

    @Test
    void everySoundTheGameAsksForIsInTheAssetsFolder() {
        for (Track t : Track.values()) {
            Path file = assets().resolve(t.path());
            assertTrue(Files.isRegularFile(file) && file.toFile().length() > 10_000, t + " is missing: " + file);
        }
        for (Sfx s : Sfx.values()) {
            Path file = assets().resolve(s.path());
            assertTrue(Files.isRegularFile(file) && file.toFile().length() > 1_000, s + " is missing: " + file);
        }
    }

    @Test
    void thereIsNoSoundAtVolumeZeroAndFullSoundAtTen() {
        assertEquals(0f, Audio.master(0));
        assertEquals(1f, Audio.master(Audio.MAX_STEPS));
        assertEquals(1f, Audio.master(99), "above the top is the top");
        assertEquals(0f, Audio.master(-3), "below zero is silent");
    }

    @Test
    void theVolumeStepsGetLouderEveryTime() {
        for (int s = 1; s <= Audio.MAX_STEPS; s++) {
            assertTrue(Audio.master(s) > Audio.master(s - 1), "step " + s);
        }
    }

    @Test
    void mutedMusicIsSilentWhateverTheFadeAndVolume() {
        assertEquals(0f, Audio.musicVolume(1f, Track.WALK_1, Audio.MAX_STEPS, true));
    }

    @Test
    void musicStaysWellBelowFullScaleSoEffectsCanBeHeard() {
        for (Track t : Track.values()) {
            float v = Audio.musicVolume(1f, t, Audio.MAX_STEPS, false);
            assertTrue(v > 0.1f && v <= Audio.MUSIC_BASE, t + " plays at " + v);
        }
    }

    @Test
    void theFadeScalesTheMusicVolume() {
        assertEquals(0f, Audio.musicVolume(0f, Track.MENU, Audio.MAX_STEPS, false));
        assertEquals(Audio.musicVolume(1f, Track.MENU, 6, false) / 2f, Audio.musicVolume(0.5f, Track.MENU, 6, false), 1e-6f);
    }

    @Test
    void trackGainsEvenOutTheRecordings() {
        // the walking track recorded quietest is the reference; the louder recordings are turned down to match it
        assertEquals(1f, Track.WALK_1.gain());
        for (Track t : Track.values()) {
            assertTrue(t.gain() > 0f && t.gain() <= 1f, t + " gain");
        }
    }

    @Test
    void lessonsAlternateBetweenTheTwoWalkingTracks() {
        Track a = Audio.nextWalkTrack();
        Track b = Audio.nextWalkTrack();
        Track c = Audio.nextWalkTrack();
        assertNotEquals(a, b);
        assertEquals(a, c);
        assertTrue((a == Track.WALK_1 || a == Track.WALK_2) && (b == Track.WALK_1 || b == Track.WALK_2));
    }

    @Test
    void withoutASoundDeviceEverythingQuietlyDoesNothing() {
        // the unit tests have no libGDX audio: none of these may throw
        Audio.music(Track.MENU);
        Audio.sfx(Sfx.HURT);
        Audio.update(0.016f);
        Audio.handleKeys();
        Audio.dispose();
        assertNull(Audio.notice());
    }
}
