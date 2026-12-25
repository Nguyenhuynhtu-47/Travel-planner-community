package Travel_Planner.Travel_Planner.unit.service.user;

import Travel_Planner.Travel_Planner.config.UserHandleBackfillRunner;
import Travel_Planner.Travel_Planner.dto.request.RegisterRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateProfileRequest;
import Travel_Planner.Travel_Planner.dto.response.PublicProfileResponse;
import Travel_Planner.Travel_Planner.dto.response.RegisterResponse;
import Travel_Planner.Travel_Planner.dto.response.RelationshipContextResponse;
import Travel_Planner.Travel_Planner.dto.response.UserResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.Follow;
import Travel_Planner.Travel_Planner.model.Itinerary;
import Travel_Planner.Travel_Planner.model.ItineraryCategory;
import Travel_Planner.Travel_Planner.model.MediaAsset;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.ConversationStatus;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.MediaAssetStatus;
import Travel_Planner.Travel_Planner.model.enums.Role;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.security.JwtTokenProvider;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import Travel_Planner.Travel_Planner.service.impl.AuthServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.ProfileServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.PublicUserServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.UserHandleServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** BR-handle/US-13 — hồ sơ công khai-only, collection phân trang, follow idempotent và vòng đời handle (format/normalize/collision/backfill). */
class UserHandlePublicCombinedTest {

    private UserRepository users;
    private FollowRepository follows;
    private ItineraryRepository trips;
    private RatingRepository ratings;
    private FriendshipService friendships;
    private PublicUserServiceImpl publicService;
    private User target;

    private UserHandleServiceImpl handleService;
    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        follows = mock(FollowRepository.class);
        trips = mock(ItineraryRepository.class);
        ratings = mock(RatingRepository.class);
        friendships = mock(FriendshipService.class);
        publicService = new PublicUserServiceImpl(users, follows, trips, ratings, friendships);
        target = User.builder().userId(2).username("target").handle("traveler").status(UserStatus.ACTIVE).build();

        handleService = new UserHandleServiceImpl(users);
        passwordEncoder = mock(PasswordEncoder.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
    }

    private void fresh() {
        reset(users, follows, trips, ratings, friendships);
        target = User.builder().userId(2).username("target").handle("traveler").status(UserStatus.ACTIVE).build();
    }

    @Test
    @DisplayName("TC-UNIT-USER-01: collection hồ sơ — itineraries public-active batch rating + map category, phân trang kẹp trang/size; followers/following trả đúng chiều quan hệ; viewer bị chặn hoặc target khóa thì mọi collection đóng (404, không chạm repo nội dung); handle lookup chuẩn hóa '@', thiếu/inactive 404; unfollow chỉ xóa quan hệ thật và idempotent, tự-unfollow 400 (gộp ca cũ USER-01..05)")
    void profileCollectionsMatrix() {
        // bước 1 (ca 01)
        when(users.findById(2)).thenReturn(Optional.of(target));
        var category = ItineraryCategory.builder().categoryId(3L).name("Nature").build();
        var trip = Itinerary.builder().itineraryId(9).user(target).title("Trip").location("City")
                .category(category).totalDays(2).visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build();
        when(trips.findByUser_UserIdAndVisibilityAndStatusAndUser_StatusOrderByCreatedAtDesc(eq(2),
                eq(Visibility.PUBLIC), eq(ItineraryStatus.ACTIVE), eq(UserStatus.ACTIVE), any()))
                .thenAnswer(call -> new PageImpl<>(List.of(trip), call.getArgument(4), 1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(9)))
                .thenReturn(java.util.Collections.singletonList(new Object[]{9, 4.5}));
        var result = publicService.getItineraries(2, -1, 500, null);
        assertEquals(0, result.getPageNumber(), "TC-UNIT-USER-01 bước 1");
        assertEquals(50, result.getPageSize(), "bước 1b size kẹp");
        var item = result.getContent().getFirst();
        assertEquals(3L, item.getCategoryId(), "bước 1c");
        assertEquals("Nature", item.getCategoryName(), "bước 1d");
        assertEquals(4.5, item.getAverageRating(), "bước 1e");
        assertEquals(2, item.getCreator().getUserId(), "bước 1f");
        assertEquals("PUBLIC", item.getVisibility(), "bước 1g");
        verify(ratings).findAverageRatingsByItineraryIds(List.of(9));

        // bước 2 (ca 02): hai chiều followers/following
        fresh();
        when(users.findById(2)).thenReturn(Optional.of(target));
        var peer = User.builder().userId(3).handle("peer").fullName("Public name").build();
        when(follows.findByFollowing_UserIdAndFollower_StatusOrderByCreatedAtDesc(eq(2), eq(UserStatus.ACTIVE), any()))
                .thenAnswer(call -> new PageImpl<>(List.of(Follow.builder().follower(peer).following(target).build()), call.getArgument(2), 1));
        when(follows.findByFollower_UserIdAndFollowing_StatusOrderByCreatedAtDesc(eq(2), eq(UserStatus.ACTIVE), any()))
                .thenAnswer(call -> new PageImpl<>(List.of(Follow.builder().follower(target).following(peer).build()), call.getArgument(2), 1));
        var followers = publicService.getFollowers(2, -1, 0, null);
        var following = publicService.getFollowing(2, 0, 500, null);
        assertEquals(3, followers.getContent().getFirst().getUserId(), "TC-UNIT-USER-01 bước 2");
        assertEquals("peer", following.getContent().getFirst().getHandle(), "bước 2b");
        assertEquals(20, followers.getPageSize(), "bước 2c");
        assertEquals(50, following.getPageSize(), "bước 2d");

        // bước 3 (ca 03): blocked/inactive đóng collection
        fresh();
        when(users.findById(2)).thenReturn(Optional.of(target));
        var viewer = User.builder().userId(1).status(UserStatus.ACTIVE).build();
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(friendships.isBlockedBetween(1, 2)).thenReturn(true);
        assertThrows(ResourceNotFoundException.class, () -> publicService.getItineraries(2, 0, 20, "viewer"), "TC-UNIT-USER-01 bước 3a");
        assertThrows(ResourceNotFoundException.class, () -> publicService.getFollowers(2, 0, 20, "viewer"), "bước 3b");
        target.setStatus(UserStatus.BANNED);
        assertThrows(ResourceNotFoundException.class, () -> publicService.getFollowing(2, 0, 20, null), "bước 3c");
        verifyNoInteractions(trips, ratings, follows);

        // bước 4 (ca 04): handle lookup
        fresh();
        assertThrows(ResourceNotFoundException.class, () -> publicService.getProfileByHandle(" ", null), "TC-UNIT-USER-01 bước 4a");
        assertThrows(ResourceNotFoundException.class, () -> publicService.getProfileByHandle("unknown", null), "bước 4b");
        when(users.findByHandle("traveler")).thenReturn(Optional.of(target));
        when(users.findById(2)).thenReturn(Optional.of(target));
        assertEquals("traveler", publicService.getProfileByHandle(" @TraVeler ", null).getHandle(), "bước 4c chuẩn hóa @");
        target.setStatus(UserStatus.INACTIVE);
        assertThrows(ResourceNotFoundException.class, () -> publicService.getProfileByHandle("traveler", null), "bước 4d inactive");

        // bước 5 (ca 05): unfollow
        fresh();
        var actor = User.builder().userId(1).status(UserStatus.ACTIVE).build();
        when(users.findByUsername("actor")).thenReturn(Optional.of(actor));
        when(users.findById(2)).thenReturn(Optional.of(target));
        var relation = Follow.builder().follower(actor).following(target).build();
        when(follows.findByFollower_UserIdAndFollowing_UserId(1, 2)).thenReturn(Optional.of(relation), Optional.empty());
        publicService.unfollow(2, "actor");
        publicService.unfollow(2, "actor");
        verify(follows).delete(relation);
        assertThrows(BadRequestException.class, () -> publicService.unfollow(1, "actor"), "bước 5b tự-unfollow");
    }

    @Test
    @DisplayName("TC-UNIT-USER-02: tìm kiếm user — trả đúng field công khai + quan hệ theo batch, JSON không lộ login/email riêng; yêu cầu viewer đăng nhập (401) và tối thiểu 2 ký tự (400) trước mọi query (gộp ca cũ USER-06, 07)")
    void userSearchMatrix() {
        // bước 1 (ca 06)
        User viewer = User.builder().userId(1).username("viewer-login").status(UserStatus.ACTIVE).build();
        User found = User.builder().userId(2).username("private-login").handle("wanderer").fullName("Wanderer Name")
                .avatar("avatar.png").email("private@example.com").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("viewer-login")).thenReturn(Optional.of(viewer));
        when(users.searchActiveUsersVisibleTo("wan%", "wan", 1, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(found), PageRequest.of(0, 20), 1));
        when(friendships.relationshipContexts(1, List.of(2))).thenReturn(Map.of(2,
                RelationshipContextResponse.builder().friendshipStatus("PENDING")
                        .friendshipId(42L).friendRequestDirection("sent")
                        .canMessage(false).canSendFriendRequest(false).build()));
        var response = publicService.searchUsers("  @Wan  ", 0, 20, "viewer-login");
        assertEquals(1, response.getTotalElements(), "TC-UNIT-USER-02 bước 1");
        assertEquals("wanderer", response.getContent().get(0).getHandle(), "bước 1b");
        assertEquals("Wanderer Name", response.getContent().get(0).getFullName(), "bước 1c");
        assertEquals("sent", response.getContent().get(0).getFriendRequestDirection(), "bước 1d");
        assertEquals(42L, response.getContent().get(0).getFriendshipId(), "bước 1e");
        String json = new ObjectMapper().valueToTree(response).toString();
        assertFalse(json.contains("private-login"), "bước 1f không lộ login");
        assertFalse(json.contains("private@example.com"), "bước 1g không lộ email");
        verify(friendships).relationshipContexts(1, List.of(2));

        // bước 2 (ca 07): guard viewer/độ dài
        fresh();
        assertThrows(UnauthorizedException.class, () -> publicService.searchUsers("ab", 0, 20, null), "TC-UNIT-USER-02 bước 2a");
        User activeViewer = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("viewer")).thenReturn(Optional.of(activeViewer));
        assertThrows(BadRequestException.class, () -> publicService.searchUsers("a", 0, 20, "viewer"), "bước 2b query ngắn");
        verify(users, never()).searchActiveUsers(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("TC-UNIT-USER-03: profile công khai — JSON chỉ chứa handle/count, chặn email/phone/address/role; viewer tiếp tục hội thoại ACCEPTED dù not allow new chat (canMessage false, canContinue true); login username không bao giờ lộ khi tra theo id/handle (gộp ca cũ USER-08, 09, 25)")
    void publicProfilePrivacy() throws Exception {
        // bước 1 (ca 08)
        User privateUser = User.builder().userId(7).username("traveler").fullName("Traveler")
                .email("private@example.com").phone("123").address("Private address")
                .role(Role.ADMIN).status(UserStatus.ACTIVE).build();
        when(users.findById(7)).thenReturn(Optional.of(privateUser));
        when(follows.countByFollowing_UserId(7)).thenReturn(4L);
        when(follows.countByFollower_UserId(7)).thenReturn(2L);
        var svc4 = new PublicUserServiceImpl(users, follows, trips, ratings);
        PublicProfileResponse response = svc4.getProfile(7, null);
        String json = new ObjectMapper().writeValueAsString(response);
        assertTrue(json.contains("\"isFollowing\":false"), "TC-UNIT-USER-03 bước 1");
        assertTrue(json.contains("\"followerCount\":4"), "bước 1b");
        assertFalse(json.contains("private@example.com"), "bước 1c");
        assertFalse(json.contains("123"), "bước 1d");
        assertFalse(json.contains("Private address"), "bước 1e");
        assertFalse(json.contains("ADMIN"), "bước 1f");

        // bước 2 (ca 09): continue accepted
        fresh();
        ConversationRepository conversations = mock(ConversationRepository.class);
        User viewer9 = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        User target9 = User.builder().userId(7).username("target").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer9));
        when(users.findById(7)).thenReturn(Optional.of(target9));
        when(friendships.relationshipContext(1, 7)).thenReturn(RelationshipContextResponse.builder()
                .canMessage(false).canSendFriendRequest(false).build());
        when(conversations.findAcceptedPeerIds(1, List.of(7), ConversationStatus.ACCEPTED)).thenReturn(List.of(7));
        when(friendships.canContinueConversation(1, 7)).thenReturn(true);
        var svc6 = new PublicUserServiceImpl(users, follows, trips, ratings, friendships, conversations);
        PublicProfileResponse profile = svc6.getProfile(7, "viewer");
        assertFalse(profile.getCanMessage(), "TC-UNIT-USER-03 bước 2");
        assertTrue(profile.getCanContinueConversation(), "bước 2b");

        // bước 3 (ca 25): không lộ login khi tra id/handle
        fresh();
        User shown = User.builder().userId(20).username("private_login_acc").handle("public_traveler")
                .fullName("John Doe").status(UserStatus.ACTIVE).build();
        when(users.findById(20)).thenReturn(Optional.of(shown));
        when(users.findByHandle("public_traveler")).thenReturn(Optional.of(shown));
        PublicProfileResponse byId = publicService.getProfile(20, null);
        assertEquals("public_traveler", byId.getHandle(), "TC-UNIT-USER-03 bước 3");
        assertNull(byId.getUsername(), "bước 3b id-path");
        PublicProfileResponse byHandle = publicService.getProfileByHandle("@public_traveler", null);
        assertEquals(20, byHandle.getUserId(), "bước 3c");
        assertNull(byHandle.getUsername(), "bước 3d handle-path");
    }

    @Test
    @DisplayName("TC-UNIT-USER-04: vòng đời follow — tự-follow 400 trước khi lock; follow lặp không tạo bản ghi trùng; follow đầu publish notify đúng một lần, lần sau im lặng; lỗi ghi notification không bị che thành 'follow trùng' (DataIntegrityViolation lan ra) (gộp ca cũ USER-10..13)")
    void followLifecycleMatrix() {
        // bước 1 (ca 10)
        User same = User.builder().userId(3).username("same").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("same")).thenReturn(Optional.of(same));
        assertThrows(BadRequestException.class, () -> publicService.follow(3, "same"), "TC-UNIT-USER-04 bước 1");
        verify(users, never()).findByUserIdForUpdate(any());

        // bước 2 (ca 11): lặp không save
        fresh();
        User actor11 = User.builder().userId(3).username("actor").status(UserStatus.ACTIVE).build();
        User target11 = User.builder().userId(7).username("target").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("actor")).thenReturn(Optional.of(actor11));
        when(users.findByUserIdForUpdate(7)).thenReturn(Optional.of(target11));
        when(follows.existsByFollower_UserIdAndFollowing_UserId(3, 7)).thenReturn(true);
        publicService.follow(7, "actor");
        verify(follows, never()).save(any(Follow.class));

        // bước 3 (ca 12): publish đúng một lần
        fresh();
        SocialNotificationService social = mock(SocialNotificationService.class);
        User actor12 = User.builder().userId(3).username("actor").status(UserStatus.ACTIVE).build();
        User target12 = User.builder().userId(7).username("target").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("actor")).thenReturn(Optional.of(actor12));
        when(users.findByUserIdForUpdate(7)).thenReturn(Optional.of(target12));
        when(follows.existsByFollower_UserIdAndFollowing_UserId(3, 7)).thenReturn(false, true);
        when(follows.save(any(Follow.class))).thenAnswer(inv -> inv.getArgument(0));
        var svc7 = new PublicUserServiceImpl(users, follows, trips, ratings, friendships,
                mock(ConversationRepository.class), social);
        svc7.follow(7, "actor");
        svc7.follow(7, "actor");
        verify(follows, times(1)).save(any(Follow.class));
        verify(social, times(1)).followed(any(Follow.class));

        // bước 4 (ca 13): lỗi notify không nhầm thành duplicate
        fresh();
        SocialNotificationService failing = mock(SocialNotificationService.class);
        User actor13 = User.builder().userId(3).username("actor").status(UserStatus.ACTIVE).build();
        User target13 = User.builder().userId(7).username("target").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("actor")).thenReturn(Optional.of(actor13));
        when(users.findByUserIdForUpdate(7)).thenReturn(Optional.of(target13));
        when(follows.existsByFollower_UserIdAndFollowing_UserId(3, 7)).thenReturn(false);
        when(follows.save(any(Follow.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new org.springframework.dao.DataIntegrityViolationException("notification write failed"))
                .when(failing).followed(any(Follow.class));
        var svcFail = new PublicUserServiceImpl(users, follows, trips, ratings, friendships,
                mock(ConversationRepository.class), failing);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> svcFail.follow(7, "actor"), "TC-UNIT-USER-04 bước 4");
        verify(follows).save(any(Follow.class));
    }

    @Test
    @DisplayName("TC-UNIT-USER-05: xử lý handle — format chấp nhận [a-z0-9._] độ dài 3-30 và từ chối space/hoa/ký tự lạ/null; normalize trim + lowercase +bỏ '@'; generateUniqueHandle lấy từ fullName KHÔNG lấy username, bỏ dấu tiếng Việt sạch, giải quyết đụng độ bằng _userId rồi bộ đếm, fallback traveler_<id> khi tên trống (gộp ca cũ USER-14..19)")
    void handleFormatAndGeneration() {
        // bước 1 (ca 14): format
        assertTrue(handleService.isValidFormat("minhdanh"), "TC-UNIT-USER-05 bước 1");
        assertTrue(handleService.isValidFormat("minh.danh"), "bước 1b");
        assertTrue(handleService.isValidFormat("danh_289"), "bước 1c");
        assertTrue(handleService.isValidFormat("user.123_abc"), "bước 1d");
        assertTrue(handleService.isValidFormat("abc"), "bước 1e min 3");
        assertFalse(handleService.isValidFormat("ab"), "bước 1f quá ngắn");
        assertFalse(handleService.isValidFormat("a".repeat(31)), "bước 1g quá dài");
        assertFalse(handleService.isValidFormat("minh danh"), "bước 1h space");
        assertFalse(handleService.isValidFormat("MinhDanh"), "bước 1i hoa");
        assertFalse(handleService.isValidFormat("minh@danh"), "bước 1j symbol");
        assertFalse(handleService.isValidFormat("minh#danh"), "bước 1k");
        assertFalse(handleService.isValidFormat(null), "bước 1l null");

        // bước 2 (ca 15): normalize
        assertEquals("minhdanh", handleService.normalize("  MinhDanh  "), "TC-UNIT-USER-05 bước 2");
        assertEquals("minhdanh", handleService.normalize("@minhdanh"), "bước 2b");
        assertEquals("minhdanh", handleService.normalize("  @MinhDanh  "), "bước 2c");
        assertEquals("traveler.01", handleService.normalize(" TRAVELER.01 "), "bước 2d");
        assertNull(handleService.normalize(null), "bước 2e");

        // bước 3 (ca 16): dẫn xuất từ fullName
        when(users.existsByHandle("minhdanh")).thenReturn(false);
        String generated = handleService.generateUniqueHandle("Minh Danh", 101);
        assertEquals("minhdanh", generated, "TC-UNIT-USER-05 bước 3");
        assertFalse(generated.contains("secret_login_username"), "bước 3b");

        // bước 4 (ca 17): bỏ dấu
        reset(users);
        when(users.existsByHandle(anyString())).thenReturn(false);
        assertEquals("nguyenhoangnam", handleService.generateUniqueHandle("Nguyễn Hoàng Nam", 1), "TC-UNIT-USER-05 bước 4a");
        assertEquals("dangthuylinh", handleService.generateUniqueHandle("Đặng Thùy Linh", 2), "bước 4b");
        assertEquals("vuminhtuan", handleService.generateUniqueHandle("Vũ Minh Tuấn", 3), "bước 4c");

        // bước 5 (ca 18): đụng độ
        reset(users);
        when(users.existsByHandle("minhdanh")).thenReturn(true);
        when(users.existsByHandle("minhdanh_42")).thenReturn(false);
        assertEquals("minhdanh_42", handleService.generateUniqueHandle("Minh Danh", 42), "TC-UNIT-USER-05 bước 5");
        when(users.existsByHandle("minhdanh_42")).thenReturn(true);
        when(users.existsByHandle("minhdanh_1")).thenReturn(false);
        assertEquals("minhdanh_1", handleService.generateUniqueHandle("Minh Danh", 42), "bước 5b bộ đếm");

        // bước 6 (ca 19): fallback
        reset(users);
        when(users.existsByHandle("traveler_99")).thenReturn(false);
        assertEquals("traveler_99", handleService.generateUniqueHandle("", 99), "TC-UNIT-USER-05 bước 6a");
        assertEquals("traveler_99", handleService.generateUniqueHandle(null, 99), "bước 6b");
    }

    @Test
    @DisplayName("TC-UNIT-USER-06: đăng ký gán handle — có handle tùy chọn thì dùng nguyên tắc; không có thì sinh từ fullName (không phải username); handle trùng bị 409 trước khi ghi (gộp ca cũ USER-20, 21)")
    void registrationHandleAssignment() {
        // bước 1 (ca 20)
        AuthServiceImpl authService = new AuthServiceImpl(users, passwordEncoder, jwtTokenProvider, handleService);
        when(users.existsByUsername(anyString())).thenReturn(false);
        when(users.existsByEmail(anyString())).thenReturn(false);
        when(users.existsByHandle(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded_pass");
        when(jwtTokenProvider.generateToken(any())).thenReturn("mock_token");
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        RegisterResponse resCustom = authService.register(RegisterRequest.builder()
                .username("login_user_private").handle("travel.wanderer").email("user@example.com")
                .password("Password123!").fullName("Travel Wanderer").build());
        assertEquals("travel.wanderer", resCustom.getUser().getHandle(), "TC-UNIT-USER-06 bước 1");
        assertEquals("login_user_private", resCustom.getUser().getUsername(), "bước 1b");
        RegisterResponse resDefault = authService.register(RegisterRequest.builder()
                .username("private_login_999").handle(null).email("user2@example.com")
                .password("Password123!").fullName("Lê Hoài An").build());
        assertEquals("lehoaian", resDefault.getUser().getHandle(), "TC-UNIT-USER-06 bước 2");
        assertNotEquals("private_login_999", resDefault.getUser().getHandle(), "bước 2b");

        // bước 3 (ca 21): trùng handle 409
        reset(users);
        when(users.existsByUsername(anyString())).thenReturn(false);
        when(users.existsByEmail(anyString())).thenReturn(false);
        when(users.existsByHandle("existing_handle")).thenReturn(true);
        assertThrows(ConflictException.class, () -> authService.register(RegisterRequest.builder()
                .username("newuser").handle("existing_handle").email("new@example.com")
                .password("Password123!").fullName("New User").build()), "TC-UNIT-USER-06 bước 3");
    }

    @Test
    @DisplayName("TC-UNIT-USER-07: đổi handle qua profile — cập nhật handle thành công giữ nguyên username đăng nhập; handle người khác giữ → 409; format sai → 400 (gộp ca cũ USER-22, 23, 24)")
    void profileHandleUpdateRules() {
        ProfileServiceImpl profileService = new ProfileServiceImpl(users, handleService);

        // bước 1 (ca 22)
        User user = User.builder().userId(15).username("secret_login").handle("old_handle")
                .fullName("Nguyen Van A").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(users.findByUsername("secret_login")).thenReturn(Optional.of(user));
        when(users.existsByHandleAndUserIdNot("new.cool.handle", 15)).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        UserResponse updated = profileService.updateCurrentProfile("secret_login",
                UpdateProfileRequest.builder().fullName("Nguyen Van A").handle("new.cool.handle").build());
        assertEquals("new.cool.handle", updated.getHandle(), "TC-UNIT-USER-07 bước 1");
        assertEquals("secret_login", updated.getUsername(), "bước 1b username bất biến");

        // bước 2 (ca 23): người khác chiếm
        reset(users);
        User user23 = User.builder().userId(15).username("secret_login").handle("my_handle").fullName("Nguyen Van A").build();
        when(users.findByUsername("secret_login")).thenReturn(Optional.of(user23));
        when(users.existsByHandleAndUserIdNot("taken_handle", 15)).thenReturn(true);
        assertThrows(ConflictException.class, () -> profileService.updateCurrentProfile("secret_login",
                UpdateProfileRequest.builder().fullName("Nguyen Van A").handle("taken_handle").build()),
                "TC-UNIT-USER-07 bước 2");

        // bước 3 (ca 24): format sai
        reset(users);
        User user24 = User.builder().userId(15).username("user1").build();
        when(users.findByUsername("user1")).thenReturn(Optional.of(user24));
        assertThrows(BadRequestException.class, () -> profileService.updateCurrentProfile("user1",
                UpdateProfileRequest.builder().fullName("User One").handle("invalid handle with spaces").build()),
                "TC-UNIT-USER-07 bước 3");

        // TC-UNIT-USER-07 bước 4: avatar đã upload của tài khoản được gắn khi lưu hồ sơ.
        reset(users);
        MediaAssetRepository mediaAssets = mock(MediaAssetRepository.class);
        ProfileServiceImpl avatarService = new ProfileServiceImpl(users, handleService, mediaAssets);
        User avatarOwner = User.builder().userId(15).username("secret_login").handle("old_handle")
                .fullName("Nguyen Van A").role(Role.USER).status(UserStatus.ACTIVE).build();
        String avatarUrl = "https://res.cloudinary.com/demo/image/upload/avatar.jpg";
        MediaAsset asset = MediaAsset.builder().uploadedBy(avatarOwner).secureUrl(avatarUrl)
                .status(MediaAssetStatus.UNATTACHED).build();
        when(users.findByUsername("secret_login")).thenReturn(Optional.of(avatarOwner));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mediaAssets.findBySecureUrlForUpdate(avatarUrl)).thenReturn(List.of(asset));

        UserResponse avatarResponse = avatarService.updateCurrentProfile("secret_login",
                UpdateProfileRequest.builder().fullName("Nguyen Van A").avatar(avatarUrl).build());

        assertEquals(avatarUrl, avatarResponse.getAvatar(), "TC-UNIT-USER-07 bước 4");
        assertEquals(MediaAssetStatus.ATTACHED, asset.getStatus(), "TC-UNIT-USER-07 bước 4");
        verify(mediaAssets).findBySecureUrlForUpdate(avatarUrl);
    }

    @Test
    @DisplayName("TC-UNIT-USER-08: backfill runner — chỉ bật khi được kích hoạt, vá handle trống theo fullName đã lưu và không đụng username đăng nhập, save đúng số tài khoản thiếu (gộp ca cũ USER-26)")
    void backfillRunnerSafety() {
        User legacy1 = User.builder().userId(1).username("login_secret1").handle(null).fullName("Tran Van B").build();
        User legacy2 = User.builder().userId(2).username("login_secret2").handle("").fullName("Le Thi C").build();
        when(users.findUsersNeedingHandle()).thenReturn(List.of(legacy1, legacy2));
        when(users.existsByHandle(anyString())).thenReturn(false);
        UserHandleBackfillRunner runner = new UserHandleBackfillRunner(users, handleService);
        runner.setBackfillEnabled(true);
        runner.run(null);
        verify(users, times(2)).save(any(User.class));
        assertEquals("tranvanb", legacy1.getHandle(), "TC-UNIT-USER-08 bước 1");
        assertEquals("lethic", legacy2.getHandle(), "bước 1b");
        assertNotEquals(legacy1.getUsername(), legacy1.getHandle(), "bước 2a không dùng login");
        assertNotEquals(legacy2.getUsername(), legacy2.getHandle(), "bước 2b");
    }
}
