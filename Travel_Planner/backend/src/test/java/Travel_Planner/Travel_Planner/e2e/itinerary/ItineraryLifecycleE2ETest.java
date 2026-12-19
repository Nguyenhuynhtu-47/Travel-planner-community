package Travel_Planner.Travel_Planner.e2e.itinerary;

import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.ItineraryCategoryRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.support.database.TestDatabaseCleaner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Real HTTP, Spring Security, services and disposable MySQL; no service mocks. */
@Tag("mysql-integration")
@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ItineraryLifecycleE2ETest {
    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired ItineraryCategoryRepository categories;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private Long categoryId;
    private static final String PASSWORD = "Test-only-password1!";

    @BeforeEach
    void seedIsolatedAccounts() {
        TestDatabaseCleaner.clean(jdbc);
        for (String username : new String[]{"e2e_owner", "e2e_visitor"}) {
            users.save(User.builder().username(username).password(encoder.encode(PASSWORD))
                    .email(username + "@example.invalid").fullName(username)
                    .emailVerified(true).role(Role.USER).status(UserStatus.ACTIVE).build());
        }
        categoryId = categories.save(ItineraryCategory.builder().name("E2E nature " + UUID.randomUUID()).active(true).build())
                .getCategoryId();
    }

    @AfterEach
    void cleanIsolatedDatabase() {
        TestDatabaseCleaner.clean(jdbc);
        if (categoryId != null) {
            categories.deleteById(categoryId);
            categoryId = null;
        }
    }

    @Test
    @DisplayName("TC-E2E-ITN-01: login create activity budget ownership and soft deletion")
    void loginCreateActivityBudgetOwnershipAndSoftDeletion() throws Exception {
        String owner = login("e2e_owner");
        String visitor = login("e2e_visitor");
        var created = request("POST", "/api/itineraries", owner, Map.of(
                "title", "E2E trip", "location", "Hanoi", "totalDays", 1,
                "categoryId", categoryId, "visibility", "PUBLIC"));
        assertEquals(201, created.statusCode());
        JsonNode trip = json.readTree(created.body());
        int id = trip.path("itineraryId").asInt();
        int dayId = trip.path("days").get(0).path("dayId").asInt();
        assertTrue(id > 0);
        assertTrue(dayId > 0);
        assertEquals(0, trip.path("budget").decimalValue().compareTo(BigDecimal.ZERO));
        String tripPath = "/api/itineraries/" + id;

        var added = request("POST", tripPath + "/days/" + dayId + "/activities", owner,
                Map.of("name", "Museum visit", "cost", 50000));
        assertEquals(201, added.statusCode());
        int activityId = json.readTree(added.body()).path("activityId").asInt();
        assertTrue(activityId > 0);
        assertEquals(0, jdbc.queryForObject("select budget from itineraries where itinerary_id=?",
                BigDecimal.class, id).compareTo(new BigDecimal("50000")));

        String commentsPath = "/api/activities/" + activityId + "/comments";
        var commented = request("POST", commentsPath, visitor,
                Map.of("content", "Keep this activity discussion"));
        assertEquals(201, commented.statusCode());
        long commentId = json.readTree(commented.body()).path("commentId").asLong();
        assertTrue(commentId > 0);

        assertEquals(403, request("DELETE", tripPath, visitor, null).statusCode());
        assertEquals("ACTIVE", jdbc.queryForObject("select status from itineraries where itinerary_id=?",
                String.class, id));
        assertEquals(200, request("DELETE", tripPath, owner, null).statusCode());
        assertEquals("DELETED", jdbc.queryForObject("select status from itineraries where itinerary_id=?",
                String.class, id));
        assertNotNull(jdbc.queryForObject("select deleted_at from itineraries where itinerary_id=?",
                java.sql.Timestamp.class, id));
        assertEquals(1, jdbc.queryForObject("select count(*) from itinerary_days where day_id=? and deleted_at is null",
                Integer.class, dayId));
        assertEquals(1, jdbc.queryForObject("select count(*) from activities where activity_id=? and deleted_at is null",
                Integer.class, activityId));
        assertEquals(1, jdbc.queryForObject("select count(*) from comments c join content_objects o on c.object_id=o.object_id "
                + "join activities a on a.object_id=o.object_id where c.comment_id=? and a.activity_id=? and c.status='ACTIVE'",
                Integer.class, commentId, activityId));
        assertEquals(404, request("GET", commentsPath, visitor, null).statusCode());
        assertEquals(404, request("GET", tripPath, owner, null).statusCode());
        assertEquals(404, request("GET", tripPath, visitor, null).statusCode());
    }

    private String login(String username) throws Exception {
        var response = request("POST", "/api/auth/login", null,
                Map.of("usernameOrEmail", username, "password", PASSWORD));
        assertEquals(200, response.statusCode());
        String token = json.readTree(response.body()).path("token").asText();
        assertFalse(token.isBlank());
        return token;
    }

    @Test
    @DisplayName("TC-E2E-ITN-02: deleting activity then day preserves stored discussion but hides it from http")
    void deletingActivityThenDayPreservesStoredDiscussionButHidesItFromHttp() throws Exception {
        String owner = login("e2e_owner");
        var created = request("POST", "/api/itineraries", owner, Map.of(
                "title", "Discussion retention", "location", "Hanoi", "totalDays", 2,
                "categoryId", categoryId, "visibility", "PUBLIC"));
        assertEquals(201, created.statusCode());
        JsonNode trip = json.readTree(created.body());
        String tripPath = "/api/itineraries/" + trip.path("itineraryId").asInt();
        int dayId = trip.path("days").get(0).path("dayId").asInt();
        String activityPath = tripPath + "/days/" + dayId + "/activities";
        var added = request("POST", activityPath, owner, Map.of("name", "Free walk"));
        assertEquals(201, added.statusCode());
        int activityId = json.readTree(added.body()).path("activityId").asInt();
        String commentsPath = "/api/activities/" + activityId + "/comments";
        var commented = request("POST", commentsPath, owner, Map.of("content", "Retained discussion"));
        assertEquals(201, commented.statusCode());
        long commentId = json.readTree(commented.body()).path("commentId").asLong();
        assertEquals(200, request("DELETE", activityPath + "/" + activityId, owner, null).statusCode());
        assertEquals(404, request("GET", commentsPath, owner, null).statusCode());
        assertEquals(200, request("DELETE", tripPath + "/days/" + dayId, owner, null).statusCode());
        assertEquals(1, jdbc.queryForObject("select count(*) from comments c join activities a on a.object_id=c.object_id "
                + "where c.comment_id=? and a.activity_id=? and c.status='ACTIVE' and a.deleted_at is not null",
                Integer.class, commentId, activityId));
        assertEquals("Retained discussion", jdbc.queryForObject(
                "select content from comments where comment_id=?", String.class, commentId));
        assertEquals(1, json.readTree(request("GET", tripPath, owner, null).body()).path("totalDays").asInt());
    }

    private HttpResponse<String> request(String method, String path, String token, Object body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
