package codequest.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import codequest.audio.Audio.Track;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MusicDirectorTest {

    /** Records what the director asked the player to do. */
    private static final class Log implements MusicDirector.Output {
        final List<String> calls = new ArrayList<>();

        @Override
        public void start(Track track, boolean fromStart) {
            calls.add("start " + track + (fromStart ? " from the top" : ""));
        }

        @Override
        public void pause(Track track) {
            calls.add("pause " + track);
        }
    }

    /** Runs the director for this many seconds in small steps. */
    private static float run(MusicDirector d, Log log, float seconds) {
        float level = 0f;
        for (float t = 0f; t < seconds; t += 0.05f) {
            level = d.update(0.05f, log);
        }
        return level;
    }

    @Test
    void nothingPlaysUntilATrackIsRequested() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        assertEquals(0f, run(d, log, 2f));
        assertNull(d.playing());
        assertTrue(log.calls.isEmpty());
    }

    @Test
    void aRequestedTrackStartsSilentlyAndFadesIn() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.MENU);
        float first = d.update(0.05f, log);
        assertEquals(List.of("start MENU"), log.calls);
        assertTrue(first > 0f && first < 0.2f, "starts quiet: " + first);
        assertEquals(1f, run(d, log, 2f), 1e-4f);
        assertEquals(1, log.calls.size(), "one start, nothing repeated");
    }

    @Test
    void askingForTheTrackThatIsPlayingChangesNothing() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.MENU);
        run(d, log, 2f);
        d.request(Track.MENU);
        run(d, log, 2f);
        assertEquals(List.of("start MENU"), log.calls);
    }

    @Test
    void aNewTrackWaitsForTheOldOneToFadeOutBeforeItStarts() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.MENU);
        run(d, log, 2f);
        d.request(Track.WALK_1);
        float mid = d.update(MusicDirector.FADE_OUT / 3f, log);
        assertEquals(Track.MENU, d.playing(), "the old track is still the one heard");
        assertTrue(mid > 0f && mid < 1f, "and it is getting quieter: " + mid);
        assertEquals(1, log.calls.size());
        run(d, log, 3f);
        assertEquals(List.of("start MENU", "pause MENU", "start WALK_1"), log.calls);
        assertEquals(Track.WALK_1, d.playing());
    }

    @Test
    void theChallengeMusicStartsFromTheTopEachTimeButWalkingMusicCarriesOn() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.WALK_2);
        run(d, log, 2f);
        d.request(Track.CHALLENGE);
        run(d, log, 3f);
        d.request(Track.WALK_2);
        run(d, log, 3f);
        d.request(Track.CHALLENGE);
        run(d, log, 3f);
        assertEquals(List.of("start WALK_2", "pause WALK_2", "start CHALLENGE from the top", "pause CHALLENGE",
                "start WALK_2", "pause WALK_2", "start CHALLENGE from the top"), log.calls);
    }

    @Test
    void changingYourMindDuringTheFadeGoesStraightToTheLastRequest() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.MENU);
        run(d, log, 2f);
        d.request(Track.WALK_1);
        d.update(0.1f, log);
        d.request(Track.CHALLENGE);
        run(d, log, 3f);
        assertEquals(Track.CHALLENGE, d.playing());
        assertEquals(List.of("start MENU", "pause MENU", "start CHALLENGE from the top"), log.calls);
    }

    @Test
    void askingForTheOldTrackAgainMidFadeBringsItBackWithoutRestarting() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.WALK_1);
        run(d, log, 2f);
        d.request(Track.CHALLENGE);
        d.update(0.2f, log);
        d.request(Track.WALK_1);
        assertEquals(1f, run(d, log, 3f), 1e-4f);
        assertEquals(List.of("start WALK_1"), log.calls);
    }

    @Test
    void silenceFadesTheMusicOutAndPausesIt() {
        MusicDirector d = new MusicDirector();
        Log log = new Log();
        d.request(Track.MENU);
        run(d, log, 2f);
        d.request(null);
        run(d, log, 2f);
        assertEquals(List.of("start MENU", "pause MENU"), log.calls);
        assertNull(d.playing());
    }
}
