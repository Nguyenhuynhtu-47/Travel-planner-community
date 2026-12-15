package Travel_Planner.Travel_Planner.unit.place;

import Travel_Planner.Travel_Planner.service.LocationRateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.*;

class LocationRateLimiterTest {
    private final LocationRateLimiter locationRateLimiter = new LocationRateLimiter();
        @Test
        @DisplayName("Guest rate limit allows 30 requests/min and rejects 31st with HTTP 429")
        void rateLimiter_guestThreshold() {
            String guestKey = "ip:198.51.100.42";
            locationRateLimiter.reset(guestKey);

            // Consume 30 tokens successfully
            for (int i = 0; i < 30; i++) {
                assertTrue(locationRateLimiter.tryConsume(guestKey, false),
                        "Guest request #" + (i + 1) + " should be allowed");
            }

            // 31st request is rejected
            assertFalse(locationRateLimiter.tryConsume(guestKey, false),
                    "Guest request #31 should be rejected due to rate limit");
        }

        @Test
        @DisplayName("Authenticated rate limit allows 60 requests/min and rejects 61st with HTTP 429")
        void rateLimiter_authenticatedThreshold() {
            String userKey = "auth:user:" + 7;
            locationRateLimiter.reset(userKey);

            // Consume 60 tokens successfully
            for (int i = 0; i < 60; i++) {
                assertTrue(locationRateLimiter.tryConsume(userKey, true),
                        "Authenticated request #" + (i + 1) + " should be allowed");
            }

            // 61st request is rejected
            assertFalse(locationRateLimiter.tryConsume(userKey, true),
                    "Authenticated request #61 should be rejected due to rate limit");
        }

        @Test
        @DisplayName("Key isolation: Consuming guest tokens does not affect authenticated user budget")
        void rateLimiter_keyIsolation() {
            String guestKey = "ip:198.51.100.99";
            String userKey = "auth:user:888";
            locationRateLimiter.reset(guestKey);
            locationRateLimiter.reset(userKey);

            // Exhaust guest bucket
            for (int i = 0; i < 30; i++) {
                locationRateLimiter.tryConsume(guestKey, false);
            }
            assertFalse(locationRateLimiter.tryConsume(guestKey, false));

            // User bucket remains fully available (60 tokens)
            assertEquals(60, locationRateLimiter.getAvailableTokens(userKey, true));
            assertTrue(locationRateLimiter.tryConsume(userKey, true));
        }
    @Test
    void resetOnlyRestoresTheSelectedClientAndClearRestoresEveryClient() {
        for (int i = 0; i < 30; i++) {
            assertTrue(locationRateLimiter.tryConsume("ip:a", false));
            assertTrue(locationRateLimiter.tryConsume("ip:b", false));
        }
        locationRateLimiter.reset("ip:a");
        assertEquals(30, locationRateLimiter.getAvailableTokens("ip:a", false));
        assertFalse(locationRateLimiter.tryConsume("ip:b", false));
        locationRateLimiter.clear();
        assertEquals(30, locationRateLimiter.getAvailableTokens("ip:b", false));
    }
}
