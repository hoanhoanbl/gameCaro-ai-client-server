package caro.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    @Test
    void statsDefaultToZeroAndComputeTotal() {
        User u = new User("an", null, "an@example.com");
        assertEquals(0, u.getWins());
        assertEquals(0, u.getLosses());
        assertEquals(0, u.getDraws());
        assertEquals(0, u.getTotalMatches());

        u.setStats(4, 2, 1);
        assertEquals(4, u.getWins());
        assertEquals(2, u.getLosses());
        assertEquals(1, u.getDraws());
        assertEquals(7, u.getTotalMatches());
    }
}
