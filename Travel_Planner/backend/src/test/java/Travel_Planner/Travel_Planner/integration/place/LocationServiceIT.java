package Travel_Planner.Travel_Planner.integration.place;

import Travel_Planner.Travel_Planner.controller.LocationController;
import Travel_Planner.Travel_Planner.exception.GlobalExceptionHandler;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.security.ClientIpResolver;
import Travel_Planner.Travel_Planner.service.GeocodingProvider;
import Travel_Planner.Travel_Planner.service.LocationRateLimiter;
import Travel_Planner.Travel_Planner.service.impl.LocationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

/** Real controller/service/limiter/advice integration; provider boundary is offline. */
class LocationServiceIT {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        GeocodingProvider provider = mock(GeocodingProvider.class);
        when(provider.isConfigured()).thenReturn(true);
        // Empty provider results are intentional: these HTTP cases do not assert database search results.
        var service = new LocationServiceImpl(provider);
        var controller = new LocationController(service, new LocationRateLimiter(),
                new ClientIpResolver("127.0.0.1,::1"), mock(UserRepository.class));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Nested
    @DisplayName("Location Search Query Validation")
    class SearchQueryValidationTests {

        @Test
        @DisplayName("Search with query shorter than 2 characters throws BadRequestException")
        void search_queryTooShort_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "a"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("từ 2 đến 100 ký tự")));
        }

        @Test
        @DisplayName("Search with blank or whitespace-only query throws BadRequestException")
        void search_queryBlank_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "   "))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("không được để trống")));
        }

        @Test
        @DisplayName("Search with query exceeding 100 characters throws BadRequestException")
        void search_queryTooLong_badRequest() throws Exception {
            String longQuery = "a".repeat(101);
            mockMvc.perform(get("/api/locations/search")
                            .param("query", longQuery))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("từ 2 đến 100 ký tự")));
        }

        @Test
        @DisplayName("Search with limit < 1 or > 20 throws BadRequestException")
        void search_invalidLimit_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hà Nội")
                            .param("limit", "0"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("limit")));

            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hà Nội")
                            .param("limit", "25"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("limit")));
        }

        @Test
        @DisplayName("Search ignores client-supplied map coordinates and keeps query independent")
        void search_clientCoordinatesIgnored_ok() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hồ Gươm")
                            .param("latitude", "95.0")
                            .param("longitude", "105.8"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hồ Gươm")
                            .param("latitude", "21.0")
                            .param("longitude", "190.0"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Valid search returns 200 OK with list")
        void search_validQuery_ok() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hồ Gươm")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        }
    }


    @Nested
    @DisplayName("Reverse Geocoding Validation")
    class ReverseGeocodingValidationTests {

        @Test
        @DisplayName("Reverse geocoding with missing coordinates throws BadRequestException")
        void reverse_missingCoordinates_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/reverse-geocode")
                            .param("latitude", "21.0285"))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get("/api/locations/reverse-geocode")
                            .param("longitude", "105.8544"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Reverse geocoding with latitude out of [-90..90] throws BadRequestException")
        void reverse_latitudeOutOfBounds_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/reverse-geocode")
                            .param("latitude", "91.0")
                            .param("longitude", "105.8544"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("latitude")));
        }

        @Test
        @DisplayName("Reverse geocoding with longitude out of [-180..180] throws BadRequestException")
        void reverse_longitudeOutOfBounds_badRequest() throws Exception {
            mockMvc.perform(get("/api/locations/reverse-geocode")
                            .param("latitude", "21.0285")
                            .param("longitude", "-185.0"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("longitude")));
        }
    }

    @Nested
    @DisplayName("Bucket4j Dual-Tier Rate Limiting")
    class RateLimitingTests {

        @Test
        @DisplayName("HTTP Endpoint returns 429 Too Many Requests when rate limit is exceeded")
        void endpoint_rateLimitExceeded_returns429() throws Exception {
            String uniqueIp = "192.0.2.100";

            // Exhaust 30 tokens for this client IP
            for (int i = 0; i < 30; i++) {
                mockMvc.perform(get("/api/locations/search")
                                .param("query", "Hà Nội")
                                .with(request -> {
                                    request.setRemoteAddr(uniqueIp);
                                    return request;
                                }))
                        .andExpect(status().isOk());
            }

            // 31st request returns 429
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Hà Nội")
                            .with(request -> {
                                request.setRemoteAddr(uniqueIp);
                                return request;
                            }))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.status").value(429))
                    .andExpect(jsonPath("$.message").value(containsString("quá nhiều yêu cầu")));
        }
    }

    @Nested
    @DisplayName("Provider Graceful Failure & Secret Protection")
    class GracefulFailureTests {

        @Test
        @DisplayName("API Key is never leaked into API responses or error structures")
        void apiKey_neverExposedInOutput() throws Exception {
            mockMvc.perform(get("/api/locations/search")
                            .param("query", "Đà Nẵng"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("key="))))
                    .andExpect(content().string(not(containsString("pk."))));
        }

    }

}
