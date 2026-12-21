package caro.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TurnCountdownTest {
    @Test
    void tickDoesNothingWhenStopped() {
        TurnCountdown c = new TurnCountdown();
        c.tick();
        assertFalse(c.isRunning());
        assertEquals("", c.text());
    }

    @Test
    void startTicksDownAndStopsAtZero() {
        TurnCountdown c = new TurnCountdown();
        c.start(2);
        assertTrue(c.isRunning());
        assertEquals("⏱ 2 giây", c.text());
        c.tick();
        c.tick();
        c.tick();
        assertEquals(0, c.getSecondsLeft());
    }

    @Test
    void startResetsAndStopClears() {
        TurnCountdown c = new TurnCountdown();
        c.start(30);
        c.tick();
        c.start(30);
        assertEquals(30, c.getSecondsLeft());
        c.start(-5);
        assertEquals(0, c.getSecondsLeft());
        c.stop();
        assertFalse(c.isRunning());
    }
}
