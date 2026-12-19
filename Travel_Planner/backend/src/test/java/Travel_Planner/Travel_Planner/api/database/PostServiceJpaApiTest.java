package Travel_Planner.Travel_Planner.api.database;

import Travel_Planner.Travel_Planner.dto.request.CreatePostRequest;
import Travel_Planner.Travel_Planner.model.MediaAsset;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.MediaAssetStatus;
import Travel_Planner.Travel_Planner.model.enums.PostVisibility;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.MediaAssetRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Travel_Planner.Travel_Planner.dto.request.UpdatePostRequest;
import Travel_Planner.Travel_Planner.dto.response.PostResponse;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class PostServiceJpaApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MediaAssetRepository mediaAssetRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private User getOrCreateUser(String username) {
        return userRepository.findByUsername(username).orElseGet(() -> {
            User u = User.builder()
                    .username(username)
                    .email(username + "@example.com")
                    .password("secret123")
                    .handle(username)
                    .fullName("HTTP Author")
                    .status(UserStatus.ACTIVE)
                    .role(Role.USER)
                    .build();
            return userRepository.save(u);
        });
    }

    @Test
    @DisplayName("TC-API-DB-01: Create post via HTTP POST /api/community/posts with real service and DB")
    @WithMockUser(username = "http_author")
    void testCreatePostHttp() throws Exception {
        User user = getOrCreateUser("http_author");

        MediaAsset asset = MediaAsset.builder()
                .uploadedBy(user)
                .cloudinaryPublicId("test/http_test_" + System.currentTimeMillis())
                .secureUrl("https://cloudinary.com/http_test.jpg")
                .mediaType("IMAGE")
                .status(MediaAssetStatus.UNATTACHED)
                .build();
        asset = mediaAssetRepository.save(asset);

        CreatePostRequest request = CreatePostRequest.builder()
                .content("HTTP Post content")
                .visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(asset.getMediaAssetId()))
                .build();

        MvcResult result = mockMvc.perform(post("/api/community/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        System.out.println("RESPONSE BODY: " + responseBody);

        PostResponse created = objectMapper.readValue(responseBody, PostResponse.class);
        assertEquals(PostStatus.PENDING, created.getStatus());

        MvcResult myPostsResult = mockMvc.perform(get("/api/community/me/posts"))
                .andExpect(status().isOk())
                .andReturn();
        var myPosts = objectMapper.readTree(myPostsResult.getResponse().getContentAsString()).get("content");
        assertTrue(myPosts.findValues("postId").stream()
                .anyMatch(id -> id.asLong() == created.getPostId()));
        assertTrue(myPosts.toString().contains("PENDING"));

        mockMvc.perform(get("/api/community/posts/" + created.getPostId()))
                .andExpect(status().isNotFound());

        MvcResult publicFeedResult = mockMvc.perform(get("/api/community/feed"))
                .andExpect(status().isOk())
                .andReturn();
        var publicPosts = objectMapper.readTree(publicFeedResult.getResponse().getContentAsString()).get("content");
        assertFalse(publicPosts.findValues("postId").stream()
                .anyMatch(id -> id.asLong() == created.getPostId()));

        MediaAsset reloaded = mediaAssetRepository.findById(asset.getMediaAssetId()).orElseThrow();
        assertEquals(MediaAssetStatus.ATTACHED, reloaded.getStatus());
    }

    @Test
    @DisplayName("TC-API-DB-02: Update post via HTTP PATCH /api/community/posts/{id} keeping old media and adding new media")
    @WithMockUser(username = "http_author")
    void testUpdatePostKeepOldAndAddNewMedia() throws Exception {
        User user = getOrCreateUser("http_author");

        // 1. Create asset 1
        MediaAsset asset1 = MediaAsset.builder()
                .uploadedBy(user)
                .cloudinaryPublicId("test/asset1_" + System.currentTimeMillis())
                .secureUrl("https://cloudinary.com/asset1.jpg")
                .mediaType("IMAGE")
                .status(MediaAssetStatus.UNATTACHED)
                .build();
        asset1 = mediaAssetRepository.save(asset1);

        // 2. Create post with asset 1
        CreatePostRequest createReq = CreatePostRequest.builder()
                .content("Initial Post Content")
                .visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(asset1.getMediaAssetId()))
                .build();

        MvcResult createResult = mockMvc.perform(post("/api/community/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        PostResponse createdPost = objectMapper.readValue(createResult.getResponse().getContentAsString(), PostResponse.class);
        Long postId = createdPost.getPostId();
        assertEquals(PostStatus.PENDING, createdPost.getStatus());

        // 3. Create asset 2 (newly picked image)
        MediaAsset asset2 = MediaAsset.builder()
                .uploadedBy(user)
                .cloudinaryPublicId("test/asset2_" + System.currentTimeMillis())
                .secureUrl("https://cloudinary.com/asset2.jpg")
                .mediaType("IMAGE")
                .status(MediaAssetStatus.UNATTACHED)
                .build();
        asset2 = mediaAssetRepository.save(asset2);

        // 4. Update post keeping asset 1 and adding asset 2
        UpdatePostRequest updateReq = UpdatePostRequest.builder()
                .content("Updated Post Content")
                .visibility(PostVisibility.PUBLIC)
                .mediaAssetIds(List.of(asset1.getMediaAssetId(), asset2.getMediaAssetId()))
                .build();

        MvcResult updateResult = mockMvc.perform(patch("/api/community/posts/" + postId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andReturn();

        PostResponse updatedPost = objectMapper.readValue(updateResult.getResponse().getContentAsString(), PostResponse.class);
        assertEquals(PostStatus.PENDING, updatedPost.getStatus());
        assertEquals(2, updatedPost.getMediaAssetIds().size());
        assertEquals(asset1.getMediaAssetId(), updatedPost.getMediaAssetIds().get(0));
        assertEquals(asset2.getMediaAssetId(), updatedPost.getMediaAssetIds().get(1));
    }
}
