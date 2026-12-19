package Travel_Planner.Travel_Planner.unit.service.community;

import Travel_Planner.Travel_Planner.dto.response.PageResponse;
import Travel_Planner.Travel_Planner.dto.response.PostResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.Friendship;
import Travel_Planner.Travel_Planner.model.MediaAsset;
import Travel_Planner.Travel_Planner.model.Post;
import Travel_Planner.Travel_Planner.model.PostMedia;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.FriendshipStatus;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import Travel_Planner.Travel_Planner.model.enums.PostVisibility;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.impl.PostServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BR-14 — ma trận nhánh feed/chi tiết post: guard phân trang, hai biến thể query theo blockAccess, self/friend/public, authorize 4 tầng và share-count max(entity, messages). */
class PostFeedBranchMatrixTest {

    PostRepository posts;
    MediaAssetRepository mediaAssets;
    PostMediaRepository postMedia;
    PostLikeRepository likes;
    CommentRepository comments;
    PostReportRepository reports;
    UserRepository users;
    ItineraryRepository itineraries;
    FriendshipRepository friendships;
    FriendshipService blockAccess;
    MessageRepository messages;
    PostServiceImpl service;

    User author, viewer;
    Post publicPost;

    @BeforeEach
    void setUp() {
        posts = mock(PostRepository.class);
        mediaAssets = mock(MediaAssetRepository.class);
        postMedia = mock(PostMediaRepository.class);
        likes = mock(PostLikeRepository.class);
        comments = mock(CommentRepository.class);
        reports = mock(PostReportRepository.class);
        users = mock(UserRepository.class);
        itineraries = mock(ItineraryRepository.class);
        friendships = mock(FriendshipRepository.class);
        blockAccess = mock(FriendshipService.class);
        messages = mock(MessageRepository.class);
        service = new PostServiceImpl(posts, mediaAssets, postMedia, likes, comments, reports,
                users, itineraries, friendships, blockAccess, null, null);
        service.setMessageRepository(messages);

        author = User.builder().userId(2).username("author").status(UserStatus.ACTIVE).build();
        viewer = User.builder().userId(5).username("viewer").status(UserStatus.ACTIVE).build();
        publicPost = Post.builder().postId(100L).author(author).content("feed post")
                .visibility(PostVisibility.PUBLIC).status(PostStatus.ACTIVE).shareCount(3).build();
    }

    @Test
    @DisplayName("TC-UNIT-COMM-31: getPublicFeed — page âm/size 0 → 400; size >50 kẹp 50; có blockAccess dùng findPublicFeedVisibleTo còn không dùng findPublicFeed; feed rỗng trả trang trắng; có bài thì media/like/share-count được nạp batch và dòng chia sẻ hỏng bị bỏ qua")
    void publicFeedBranches() {
        assertThrows(BadRequestException.class, () -> service.getPublicFeed(-1, 10, null), "TC-UNIT-COMM-31 bước 1a");
        assertThrows(BadRequestException.class, () -> service.getPublicFeed(0, 0, null), "bước 1b");

        // bước 2: anonymous với blockAccess != null → biến thể VisibleTo(viewerId=null)
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());
        when(posts.findPublicFeedVisibleTo(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));
        PageResponse<PostResponse> empty = service.getPublicFeed(0, 999, "ghost");
        assertTrue(empty.getContent().isEmpty(), "TC-UNIT-COMM-31 bước 2: trang rỗng ngắn ngọn");
        verify(posts).findPublicFeedVisibleTo(isNull(), argThat(p -> p.getPageSize() == 50));

        // bước 3: viewer thật, có bài + media + like + share batch (kèm dòng hỏng)
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(posts.findPublicFeedVisibleTo(eq(5), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPost), PageRequest.of(0, 20), 1));
        MediaAsset ma = MediaAsset.builder().mediaAssetId(9L).secureUrl("https://cdn/x.png").build();
        PostMedia pm = PostMedia.builder().post(publicPost).mediaAsset(ma).build();
        when(postMedia.findByPostIdsWithAsset(List.of(100L))).thenReturn(List.of(pm));
        when(likes.findLikedPostIds(List.of(100L), 5)).thenReturn(List.of(100L));
        when(messages.countSharesByPostIds(List.of(100L)))
                .thenReturn(Arrays.asList(new Object[]{100L, 7L}, null, new Object[]{1L}));
        var feed = service.getPublicFeed(0, 20, "viewer");
        assertEquals(1, feed.getContent().size(), "TC-UNIT-COMM-31 bước 3");
        var row = feed.getContent().getFirst();
        assertEquals(7, row.getShareCount(), "bước 3b share lấy max(entity 3, messages 7)");
        assertTrue(row.isLikedByMe(), "bước 3c liked");
        assertEquals(List.of("https://cdn/x.png"), row.getMediaUrls(), "bước 3d media batch");

        // bước 4: blockAccess null → dùng findPublicFeed gốc
        var legacy = new PostServiceImpl(posts, mediaAssets, postMedia, likes, comments, reports,
                users, itineraries, friendships, null, null, null);
        when(posts.findPublicFeed(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        assertTrue(legacy.getPublicFeed(0, 10, null).getContent().isEmpty(), "TC-UNIT-COMM-31 bước 4");
        verify(posts).findPublicFeed(any(Pageable.class));
    }

    @Test
    @DisplayName("TC-UNIT-COMM-32: getFollowingFeed — username blank → 401, user lạ → 401, BANNED → 403 (trước cả guard phân trang); page/size sai → 400; biến thể query theo blockAccess; feed rỗng ngắn")
    void followingFeedBranches() {
        assertThrows(UnauthorizedException.class, () -> service.getFollowingFeed(0, 10, " "), "TC-UNIT-COMM-32 bước 1");
        when(users.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(UnauthorizedException.class, () -> service.getFollowingFeed(0, 10, "missing"), "bước 2");
        User banned = User.builder().userId(8).username("banned").status(UserStatus.BANNED).build();
        when(users.findByUsername("banned")).thenReturn(Optional.of(banned));
        assertThrows(ForbiddenException.class, () -> service.getFollowingFeed(0, 10, "banned"), "bước 3");

        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        assertThrows(BadRequestException.class, () -> service.getFollowingFeed(-1, 10, "viewer"), "bước 4");

        when(posts.findFollowingFeedVisibleTo(eq(5), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        assertTrue(service.getFollowingFeed(0, 10, "viewer").getContent().isEmpty(), "TC-UNIT-COMM-32 bước 5");

        var legacy = new PostServiceImpl(posts, mediaAssets, postMedia, likes, comments, reports,
                users, itineraries, friendships, null, null, null);
        when(posts.findFollowingFeed(eq(5), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPost), PageRequest.of(0, 10), 1));
        when(postMedia.findByPostIdsWithAsset(List.of(100L))).thenReturn(List.of());
        when(likes.findLikedPostIds(List.of(100L), 5)).thenReturn(List.of());
        var f = legacy.getFollowingFeed(0, 10, "viewer");
        assertEquals(1, f.getContent().size(), "TC-UNIT-COMM-32 bước 6: biến thể legacy");
        assertEquals(3, f.getContent().getFirst().getShareCount(), "bước 6b không messages → entity count");
    }

    @Test
    @DisplayName("TC-UNIT-COMM-33: getUserPosts — target null không có viewer → 400; user lạ → 404; bị chặn → 403; self dùng All, bạn ACCEPTED dùng ForFriend, còn lại PublicOnly; page guard trước; bài trống trả trang trắng")
    void userPostsVisibilityRoutes() {
        assertThrows(BadRequestException.class, () -> service.getUserPosts(null, -1, 10, null), "TC-UNIT-COMM-33 guard page");

        assertThrows(BadRequestException.class, () -> service.getUserPosts(null, 0, 10, null), "bước 1 không ai xác định");
        when(users.findById(2)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getUserPosts(2, 0, 10, null), "bước 2 user 404");

        when(users.findById(2)).thenReturn(Optional.of(author));
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(blockAccess.isBlockedBetween(5, 2)).thenReturn(true);
        assertThrows(ForbiddenException.class, () -> service.getUserPosts(2, 0, 10, "viewer"), "bước 3 blocked 403");
        when(blockAccess.isBlockedBetween(5, 2)).thenReturn(false);

        // bước 4: self
        when(users.findByUsername("author")).thenReturn(Optional.of(author));
        when(posts.findUserPostsAll(eq(2), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        assertTrue(service.getUserPosts(2, 0, 10, "author").getContent().isEmpty(), "TC-UNIT-COMM-33 bước 4 self");

        // bước 5: friend accepted
        Friendship f = new Friendship();
        f.setStatus(FriendshipStatus.ACCEPTED);
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(2, 5)).thenReturn(Optional.of(f));
        when(posts.findUserPostsForFriend(eq(2), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPost), PageRequest.of(0, 10), 1));
        when(postMedia.findByPostIdsWithAsset(List.of(100L))).thenReturn(List.of());
        when(likes.findLikedPostIds(List.of(100L), 5)).thenReturn(List.of());
        var friendFeed = service.getUserPosts(2, 0, 10, "viewer");
        assertEquals(1, friendFeed.getContent().size(), "TC-UNIT-COMM-33 bước 5 friend");
        assertTrue(friendFeed.getContent().getFirst().isOwner() == false, "bước 5b viewer không phải owner");

        // bước 6: stranger → publicOnly
        when(friendships.findByUserLow_UserIdAndUserHigh_UserId(2, 5)).thenReturn(Optional.empty());
        when(posts.findUserPostsPublicOnly(eq(2), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        assertTrue(service.getUserPosts(2, 0, 10, "viewer").getContent().isEmpty(), "TC-UNIT-COMM-33 bước 6 stranger");
    }

    @Test
    @DisplayName("TC-UNIT-COMM-34: getPostById authorize — post không tồn tại/HIDDEN/DELETED, author khóa, viewer bị block, PRIVATE với người lạ đều 404; PRIVATE của chủ xem được; liked tính khi có viewer")
    void detailAuthorizationMatrix() {
        when(posts.findByIdWithDetails(1L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getPostById(1L, null), "TC-UNIT-COMM-34 bước 1");

        Post hidden = Post.builder().postId(2L).author(author).status(PostStatus.HIDDEN)
                .visibility(PostVisibility.PUBLIC).build();
        when(posts.findByIdWithDetails(2L)).thenReturn(Optional.of(hidden));
        assertThrows(ResourceNotFoundException.class, () -> service.getPostById(2L, null), "bước 2 hidden");

        Post inactiveAuthorPost = Post.builder().postId(3L)
                .author(User.builder().userId(30).username("gone").status(UserStatus.BANNED).build())
                .status(PostStatus.ACTIVE).visibility(PostVisibility.PUBLIC).build();
        when(posts.findByIdWithDetails(3L)).thenReturn(Optional.of(inactiveAuthorPost));
        assertThrows(ResourceNotFoundException.class, () -> service.getPostById(3L, null), "bước 3 author khóa");

        when(posts.findByIdWithDetails(100L)).thenReturn(Optional.of(publicPost));
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(blockAccess.isBlockedBetween(5, 2)).thenReturn(true);
        assertThrows(ResourceNotFoundException.class, () -> service.getPostById(100L, "viewer"), "bước 4 blocked");
        when(blockAccess.isBlockedBetween(5, 2)).thenReturn(false);

        Post priv = Post.builder().postId(4L).author(author).status(PostStatus.ACTIVE)
                .visibility(PostVisibility.PRIVATE).build();
        when(posts.findByIdWithDetails(4L)).thenReturn(Optional.of(priv));
        assertThrows(ResourceNotFoundException.class, () -> service.getPostById(4L, "viewer"), "bước 5 private người lạ");

        when(users.findByUsername("author")).thenReturn(Optional.of(author));
        when(postMedia.findByPost_PostIdOrderByDisplayOrderAsc(4L)).thenReturn(List.of());
        when(likes.existsByPost_PostIdAndUser_UserId(4L, 2)).thenReturn(false);
        PostResponse mine = service.getPostById(4L, "author");
        assertEquals(4L, mine.getPostId(), "TC-UNIT-COMM-34 bước 6 chủ xem private");
        assertTrue(mine.isOwner(), "bước 6b isOwner");

        when(postMedia.findByPost_PostIdOrderByDisplayOrderAsc(100L)).thenReturn(List.of());
        when(likes.existsByPost_PostIdAndUser_UserId(100L, 5)).thenReturn(true);
        PostResponse seen = service.getPostById(100L, "viewer");
        assertTrue(seen.isLikedByMe(), "TC-UNIT-COMM-34 bước 7 liked khi viewer xem");
    }

    @Test
    @DisplayName("TC-UNIT-COMM-35: resolveShareCount — batch map thắng; post không có trong map rơi về countSharesByPostId; repo messages ném lỗi thìWarnings nuốt về entity count; messageRepository null (constructor 9-nested) không chạm share query")
    void shareCountFallbacks() {
        // bước 1: không có trong batch → query lẻ
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(posts.findPublicFeedVisibleTo(eq(5), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPost), PageRequest.of(0, 10), 1));
        when(postMedia.findByPostIdsWithAsset(any())).thenReturn(List.of());
        when(likes.findLikedPostIds(any(), eq(5))).thenReturn(List.of());
        when(messages.countSharesByPostIds(List.of(100L))).thenReturn(List.of());
        when(messages.countSharesByPostId(100L)).thenReturn(9L);
        var feed = service.getPublicFeed(0, 10, "viewer");
        assertEquals(9, feed.getContent().getFirst().getShareCount(), "TC-UNIT-COMM-35 bước 1 fallback lẻ");

        // bước 2: messages ném lỗi → nuốt về entity 3
        reset(messages);
        when(messages.countSharesByPostIds(any())).thenThrow(new RuntimeException("db down"));
        var fallback = service.getPublicFeed(0, 10, "viewer");
        assertEquals(3, fallback.getContent().getFirst().getShareCount(), "TC-UNIT-COMM-35 bước 2");

        // bước 3: messageRepository null → entity count, không NPE
        var noMsg = new PostServiceImpl(posts, mediaAssets, postMedia, likes, comments, reports,
                users, itineraries, friendships, blockAccess, null, null);
        var plain = noMsg.getPublicFeed(0, 10, "viewer");
        assertEquals(3, plain.getContent().getFirst().getShareCount(), "TC-UNIT-COMM-35 bước 3");
    }
}
