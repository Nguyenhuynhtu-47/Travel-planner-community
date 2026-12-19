package Travel_Planner.Travel_Planner.unit.service.itinerary;

import Travel_Planner.Travel_Planner.dto.request.SavePlaceToItineraryRequest;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService;
import Travel_Planner.Travel_Planner.service.impl.FavoriteServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.ItineraryPlaceServiceImpl;
import Travel_Planner.Travel_Planner.service.impl.SavedItineraryServiceImpl;
import java.time.LocalDateTime;
import java.util.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FavoriteServiceTest {
    FavoriteRepository favorites;
    ItineraryRepository itineraries;
    RatingRepository ratings;
    UserRepository users;
    PlatformTransactionManager transactions;
    FavoriteServiceImpl service;
    User viewer;
    Itinerary trip;
    @BeforeEach void setUp() {
        favorites = mock(FavoriteRepository.class); itineraries = mock(ItineraryRepository.class);
        ratings = mock(RatingRepository.class); users = mock(UserRepository.class);
        transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        service = new FavoriteServiceImpl(favorites, itineraries, ratings, users, transactions);
        viewer = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(9).title("Weekend").status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC).favoriteCount(3)
                .category(ItineraryCategory.builder().categoryId(4L).name("Nature").build())
                .user(User.builder().userId(2).username("owner").status(UserStatus.ACTIVE).build()).build();
    }
    void visible() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
        when(itineraries.findById(9)).thenReturn(Optional.of(trip));
    }

    @Test
    @DisplayName("TC-UNIT-ITN-45: Yêu thích — cổng xác thực: vô danh hoặc tài khoản BANNED/INACTIVE → từ chối 401/403 và không chạm bảng yêu thích lẫn lịch trình")
    void requiresKnownActiveAccount() {
        // Bước 1: username null hoặc không tồn tại -> 401 cho cả ghi lẫn đọc
        assertThrows(UnauthorizedException.class, () -> service.addFavorite(9, null), "TC-UNIT-ITN-45 bước 1");
        assertThrows(UnauthorizedException.class, () -> service.removeFavorite(9, null), "TC-UNIT-ITN-45 bước 1");
        assertThrows(UnauthorizedException.class, () -> service.addFavorite(9, "missing"), "TC-UNIT-ITN-45 bước 1");
        verifyNoInteractions(favorites, itineraries);

        // Bước 2: tài khoản BANNED/INACTIVE -> 403 khi thêm và khi đọc danh sách
        for (UserStatus status : List.of(UserStatus.BANNED, UserStatus.INACTIVE)) {
            viewer.setStatus(status);
            when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
            assertThrows(ForbiddenException.class, () -> service.addFavorite(9, "viewer"),
                    "TC-UNIT-ITN-45 bước 2 (" + status + ")");
            assertThrows(ForbiddenException.class, () -> service.getUserFavorites("viewer", 0, 10),
                    "TC-UNIT-ITN-45 bước 2 (" + status + ")");
        }
        verifyNoInteractions(favorites, itineraries);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-46: Yêu thích — đích không hợp lệ: id null, lịch trình missing/PRIVATE/DELETED/xóa mềm/chủ bị khóa/chủ null/tự thích bài mình → 400-404 và không ghi bảng yêu thích")
    void addFavoriteRejectsInvalidOrUnavailableTarget() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));

        // Bước 1: id null -> 400 trước mọi truy vấn lịch trình
        assertThrows(BadRequestException.class, () -> service.addFavorite(null, "viewer"), "TC-UNIT-ITN-46 bước 1");

        // Bước 2: lịch trình không tồn tại (bỏ yêu thích) -> 404
        assertThrows(ResourceNotFoundException.class, () -> service.removeFavorite(99, "viewer"), "TC-UNIT-ITN-46 bước 2");

        when(itineraries.findById(9)).thenReturn(Optional.of(trip));

        // Bước 3: PRIVATE -> 404 không phân biệt được với missing (chống dò)
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 3");
        trip.setVisibility(Visibility.PUBLIC);

        // Bước 4: trạng thái DELETED -> 404
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 4");
        trip.setStatus(ItineraryStatus.ACTIVE);

        // Bước 5: deletedAt tồn tại -> 404
        trip.setDeletedAt(java.time.LocalDateTime.MIN);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 5");
        trip.setDeletedAt(null);

        // Bước 6: chủ sở hữu BANNED -> 404
        trip.getUser().setStatus(UserStatus.BANNED);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 6");

        // Bước 7: chủ sở hữu null -> 404
        trip.setUser(null);
        assertThrows(ResourceNotFoundException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 7");

        // Bước 8: tự yêu thích lịch trình của mình -> 400
        trip.setUser(User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build());
        assertThrows(BadRequestException.class, () -> service.addFavorite(9, "viewer"), "TC-UNIT-ITN-46 bước 8");

        verifyNoInteractions(favorites);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-47: Yêu thích — thêm mới: lần đầu lưu quan hệ rồi mới tăng bộ đếm; lặp lại trả số hiện hữu; trùng khóa duy nhất retry ở transaction mới không cộng dồn")
    void addFavoritePersistsOnceAndSurvivesConflict() {
        visible();

        // Bước 1: yêu thích đầu tiên (bộ đếm null -> 1) — lưu quan hệ trước, tăng bộ đếm sau
        trip.setFavoriteCount(null);
        var result = service.addFavorite(9, "viewer");
        assertTrue(result.isFavorited(), "TC-UNIT-ITN-47 bước 1");
        assertTrue(result.isNewlyCreated());
        assertEquals(1, result.getFavoriteCount());
        assertEquals(9, result.getItineraryId());
        var capture = org.mockito.ArgumentCaptor.forClass(Favorite.class);
        var order = inOrder(favorites, itineraries);
        order.verify(itineraries).findById(9);
        order.verify(favorites).existsByUser_UserIdAndItinerary_ItineraryId(1, 9);
        order.verify(favorites).saveAndFlush(capture.capture());
        order.verify(itineraries).incrementFavoriteCount(9);
        assertSame(viewer, capture.getValue().getUser());
        assertSame(trip, capture.getValue().getItinerary());
        assertNotNull(capture.getValue().getCreatedAt());

        // Bước 2: đã yêu thích trước đó -> trả bộ đếm hiện hữu, không ghi, không tăng
        clearInvocations(favorites, itineraries);
        trip.setFavoriteCount(3);
        when(favorites.existsByUser_UserIdAndItinerary_ItineraryId(1, 9)).thenReturn(true);
        var repeated = service.addFavorite(9, "viewer");
        assertFalse(repeated.isNewlyCreated(), "TC-UNIT-ITN-47 bước 2");
        assertEquals(3, repeated.getFavoriteCount());
        verify(favorites, never()).saveAndFlush(any());
        verify(itineraries, never()).incrementFavoriteCount(any());

        // Bước 3: đụng ràng buộc duy nhất (chèn đồng thời) -> rollback, retry transaction mới, không cộng dồn
        clearInvocations(favorites, itineraries, transactions);
        when(favorites.existsByUser_UserIdAndItinerary_ItineraryId(1, 9)).thenReturn(false);
        when(favorites.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        var conflicted = service.addFavorite(9, "viewer");
        assertTrue(conflicted.isFavorited(), "TC-UNIT-ITN-47 bước 3");
        assertFalse(conflicted.isNewlyCreated());
        assertEquals(3, conflicted.getFavoriteCount());
        verify(transactions, times(2)).getTransaction(any());
        verify(transactions).rollback(any());
        verify(transactions).commit(any());
        verify(itineraries, never()).incrementFavoriteCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-48: Yêu thích — bỏ yêu thích: xóa đúng quan hệ rồi mới giảm bộ đếm, bộ đếm 0 không âm; bỏ khi chưa thích là idempotent kể cả bộ đếm legacy null")
    void removeFavoriteDeletesOnceAndIsIdempotent() {
        visible();

        // Bước 1: đang yêu thích, bộ đếm 0 -> xóa rồi giảm, kẹp dưới 0
        trip.setFavoriteCount(0);
        var favorite = Favorite.builder().user(viewer).itinerary(trip).build();
        when(favorites.findByUser_UserIdAndItinerary_ItineraryId(1, 9)).thenReturn(Optional.of(favorite));
        var removed = service.removeFavorite(9, "viewer");
        assertFalse(removed.isFavorited(), "TC-UNIT-ITN-48 bước 1");
        assertEquals(0, removed.getFavoriteCount());
        var order = inOrder(favorites, itineraries);
        order.verify(itineraries).findById(9);
        order.verify(favorites).findByUser_UserIdAndItinerary_ItineraryId(1, 9);
        order.verify(favorites).delete(favorite);
        order.verify(favorites).flush();
        order.verify(itineraries).decrementFavoriteCount(9);

        // Bước 2: chưa yêu thích + bộ đếm legacy null -> idempotent, không xóa không giảm
        clearInvocations(favorites, itineraries);
        trip.setFavoriteCount(null);
        when(favorites.findByUser_UserIdAndItinerary_ItineraryId(1, 9)).thenReturn(Optional.empty());
        var absent = service.removeFavorite(9, "viewer");
        assertFalse(absent.isFavorited(), "TC-UNIT-ITN-48 bước 2");
        assertEquals(0, absent.getFavoriteCount());
        verify(favorites, never()).delete(any(Favorite.class));
        verify(itineraries, never()).decrementFavoriteCount(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-49: Yêu thích — danh sách: kẹp phân trang [0..-] và size tối đa 50, điểm trung bình làm tròn 2 số kèm tác giả/danh mục; trang rỗng size tối thiểu 1 và không truy vấn rating thừa")
    void favoriteListClampsPaginationAndMapsRatings() {
        when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));

        // Bước 1: page -1, size 100 -> kẹp về 0/50; ánh xạ rating 4.666->4.67, creator, category
        when(favorites.findActivePublicFavoritedItineraries(eq(1), any()))
                .thenAnswer(i -> new PageImpl<>(List.of(trip), i.getArgument(1), 1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(9)))
                .thenReturn(Collections.singletonList(new Object[]{9, 4.666}));
        var result = service.getUserFavorites("viewer", -1, 100);
        assertEquals(0, result.getPageNumber(), "TC-UNIT-ITN-49 bước 1");
        assertEquals(50, result.getPageSize());
        assertEquals(1, result.getTotalElements());
        var summary = result.getContent().getFirst();
        assertEquals(4.67, summary.getAverageRating());
        assertEquals(2, summary.getCreator().getUserId());
        assertEquals(4L, summary.getCategoryId());
        assertEquals("Weekend", summary.getTitle());
        assertEquals(3, summary.getFavoriteCount());

        // Bước 2: trang rỗng, size 0 -> kẹp tối thiểu 1 và bỏ qua truy vấn rating
        clearInvocations(ratings);
        when(favorites.findActivePublicFavoritedItineraries(eq(1), any()))
                .thenAnswer(i -> Page.empty(i.getArgument(1)));
        var emptyPage = service.getUserFavorites("viewer", 0, 0);
        assertEquals(1, emptyPage.getPageSize(), "TC-UNIT-ITN-49 bước 2");
        assertTrue(emptyPage.getContent().isEmpty());
        verifyNoInteractions(ratings);
    }
}

@ExtendWith(MockitoExtension.class)
class SavedItineraryServiceTest {
    @Mock SavedItineraryRepository saves;
    @Mock ItineraryRepository trips;
    @Mock RatingRepository ratings;
    @Mock UserRepository users;
    @Mock PlatformTransactionManager transactions;
    SavedItineraryServiceImpl service;
    User viewer;
    User author;
    Itinerary trip;

    @BeforeEach
    void setUp() {
        service = new SavedItineraryServiceImpl(saves, trips, ratings, users, transactions);
        viewer = User.builder().userId(1).username("viewer").status(UserStatus.ACTIVE).build();
        author = User.builder().userId(2).username("author").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).user(author).title("Public trip").totalDays(1)
                .category(ItineraryCategory.builder().categoryId(7L).name("Nature").build())
                .visibility(Visibility.PUBLIC).status(ItineraryStatus.ACTIVE).build();
    }

    private void authenticated() {
        lenient().when(users.findByUsername("viewer")).thenReturn(Optional.of(viewer));
    }

    private void availableTrip() {
        authenticated();
        lenient().when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        lenient().when(trips.findById(10)).thenReturn(Optional.of(trip));
    }

    private SavedItinerary existing() {
        return SavedItinerary.builder().saveId(8).user(viewer).itinerary(trip)
                .createdAt(LocalDateTime.of(2026, 1, 1, 8, 0)).build();
    }

    @Test
    @DisplayName("TC-UNIT-ITN-39: Lưu lịch trình — cổng truy cập: vô danh không mở transaction không chạm DB; BANNED/INACTIVE 403 kèm rollback; lịch trình người khác PRIVATE/xóa mềm 404; PRIVATE của mình 400 — không dòng saves nào được ghi")
    void saveItineraryAccessAndTargetGuards() {
        // Bước 1: username null -> 401 trước mọi tài nguyên
        assertThrows(UnauthorizedException.class, () -> service.saveItinerary(10, null), "TC-UNIT-ITN-39 bước 1");
        verifyNoInteractions(transactions, saves, trips, users);

        availableTrip();

        // Bước 2: tài khoản BANNED/INACTIVE -> 403 khi lưu và khi đọc, rollback transaction, không chạm bảng
        for (UserStatus status : List.of(UserStatus.BANNED, UserStatus.INACTIVE)) {
            viewer.setStatus(status);
            clearInvocations(transactions);
            assertThrows(ForbiddenException.class, () -> service.saveItinerary(10, "viewer"),
                    "TC-UNIT-ITN-39 bước 2 (" + status + ")");
            assertThrows(ForbiddenException.class, () -> service.getUserSavedItineraries("viewer", 0, 20),
                    "TC-UNIT-ITN-39 bước 2 (" + status + ")");
            verifyNoInteractions(saves, trips, ratings);
            verify(transactions).rollback(any());
        }
        viewer.setStatus(UserStatus.ACTIVE);

        // Bước 3: PRIVATE của người khác -> 404 chống dò tồn tại
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ResourceNotFoundException.class, () -> service.saveItinerary(10, "viewer"), "TC-UNIT-ITN-39 bước 3");

        // Bước 4: xóa mềm -> 404
        trip.setVisibility(Visibility.PUBLIC);
        trip.setDeletedAt(LocalDateTime.now());
        assertThrows(ResourceNotFoundException.class, () -> service.saveItinerary(10, "viewer"), "TC-UNIT-ITN-39 bước 4");
        trip.setDeletedAt(null);

        // Bước 5: PRIVATE của chính mình -> 400 kèm hướng dẫn công khai (actionable)
        trip.setUser(viewer);
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(BadRequestException.class, () -> service.saveItinerary(10, "viewer"), "TC-UNIT-ITN-39 bước 5");

        verifyNoInteractions(saves);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-40: Lưu lịch trình — lần đầu gắn đúng user xác thực + itinerary chọn và commit; lặp lại trả nguyên saveId/mốc thời gian cũ, không ghi thêm")
    void firstSavePersistsAndRepeatIsIdempotent() {
        availableTrip();

        // Bước 1: lưu lần đầu — liên kết viewer + trip, cấp saveId
        when(saves.saveAndFlush(any())).thenAnswer(call -> {
            SavedItinerary row = call.getArgument(0);
            assertSame(viewer, row.getUser());
            assertSame(trip, row.getItinerary());
            assertNotNull(row.getCreatedAt());
            row.setSaveId(8);
            return row;
        });
        var first = service.saveItinerary(10, "viewer");
        assertTrue(first.isSaved(), "TC-UNIT-ITN-40 bước 1");
        assertTrue(first.isNewlyCreated());
        assertEquals(8, first.getSaveId());
        assertEquals(10, first.getItineraryId());

        // Bước 2: lưu lại khi đã tồn tại -> trả bản ghi gốc, không ghi mới, transaction commit
        clearInvocations(saves, transactions);
        var original = existing();
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10)).thenReturn(Optional.of(original));
        var repeated = service.saveItinerary(10, "viewer");
        assertTrue(repeated.isSaved(), "TC-UNIT-ITN-40 bước 2");
        assertFalse(repeated.isNewlyCreated());
        assertEquals(8, repeated.getSaveId());
        assertEquals(original.getCreatedAt(), repeated.getSavedAt());
        verify(saves, never()).saveAndFlush(any());
        verify(transactions).commit(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-41: Lưu lịch trình — đụng khóa duy nhất khi chèn đồng thời: rollback transaction đầu, retry transaction mới trả bản ghi thắng và commit; lỗi toàn vẹn không có bản ghi thắng được ném lại kèm rollback cả hai lượt")
    void uniqueConflictRetriesAndUnrelatedIntegrityFailurePropagates() {
        availableTrip();

        // Bước 1: chèn trùng -> tìm lại thấy người thắng ở transaction khác
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10))
                .thenReturn(Optional.empty(), Optional.of(existing()));
        when(saves.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("Duplicate save"));
        var response = service.saveItinerary(10, "viewer");
        assertEquals(8, response.getSaveId(), "TC-UNIT-ITN-41 bước 1");
        assertFalse(response.isNewlyCreated());
        verify(transactions, times(2)).getTransaction(any());
        verify(transactions).rollback(any());
        verify(transactions).commit(any());

        // Bước 2: lỗi toàn vẹn lạ (không có bản ghi thắng) -> ném lại đúng nguyên nhân, rollback cả 2 transaction, không commit
        clearInvocations(transactions);
        var failure = new DataIntegrityViolationException("Unrelated constraint");
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10)).thenReturn(Optional.empty());
        doThrow(failure).when(saves).saveAndFlush(any());
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.saveItinerary(10, "viewer")), "TC-UNIT-ITN-41 bước 2");
        verify(transactions, times(2)).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-42: Bỏ lưu — chỉ xóa dòng của chính user xác thực kèm flush; gọi lại khi không còn bản ghi vẫn trả saved=false idempotent và không đụng bảng itinerary")
    void removalIsScopedAndIdempotent() {
        authenticated();
        var row = existing();
        when(saves.findByUser_UserIdAndItinerary_ItineraryId(1, 10))
                .thenReturn(Optional.of(row), Optional.empty());

        // Bước 1+2: hai lần xóa liên tiếp — lần một xóa dòng, lần hai idempotent
        for (int attempt = 0; attempt < 2; attempt++) {
            var result = service.removeSavedItinerary(10, "viewer");
            assertFalse(result.isSaved(), "TC-UNIT-ITN-42 bước " + (attempt + 1));
            assertNull(result.getSaveId());
            assertNull(result.getSavedAt());
        }
        verify(saves).delete(row);
        verify(saves).flush();
        verifyNoInteractions(trips);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-43: Bộ sưu tập — kẹp page âm về 0 và size tối đa 50, ánh xạ category/tác giả/làm tròn rating 2 số; trang rỗng không phát truy vấn rating và size tối thiểu 1")
    void collectionClampsPaginationAndSkipsEmptyRatingQuery() {
        authenticated();

        // Bước 1: -10/1000 -> 0/50; 4.236 -> 4.24
        var page = PageRequest.of(0, 50);
        when(saves.findActivePublicSavedItineraries(1, page))
                .thenReturn(new PageImpl<>(List.of(trip), page, 1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(10)))
                .thenReturn(java.util.Collections.singletonList(new Object[]{10, 4.236}));
        var result = service.getUserSavedItineraries("viewer", -10, 1000);
        assertEquals(0, result.getPageNumber(), "TC-UNIT-ITN-43 bước 1");
        assertEquals(50, result.getPageSize());
        assertEquals(1, result.getTotalElements());
        var item = result.getContent().get(0);
        assertEquals(4.24, item.getAverageRating());
        assertEquals(7L, item.getCategoryId());
        assertEquals("Nature", item.getCategoryName());
        assertEquals(2, item.getCreator().getUserId());

        // Bước 2: trang rỗng, size 0 -> tối thiểu 1, bỏ qua truy vấn rating
        clearInvocations(ratings);
        var smallPage = PageRequest.of(0, 1);
        when(saves.findActivePublicSavedItineraries(1, smallPage))
                .thenReturn(new PageImpl<>(List.of(), smallPage, 0));
        var emptyResult = service.getUserSavedItineraries("viewer", 0, 0);
        assertTrue(emptyResult.getContent().isEmpty(), "TC-UNIT-ITN-43 bước 2");
        assertEquals(1, emptyResult.getPageSize());
        verifyNoInteractions(ratings);
    }
}

class ItineraryPlaceServiceTest {
    ItineraryRepository itineraries; PlaceRepository places; ItineraryPlaceRepository links; ActivityRepository activities;
    ItineraryPlaceServiceImpl service; Itinerary trip; Place place; ItineraryPlace link;
    @BeforeEach void setUp() {
        itineraries=mock(ItineraryRepository.class);places=mock(PlaceRepository.class);
        links=mock(ItineraryPlaceRepository.class);activities=mock(ActivityRepository.class);
        service=new ItineraryPlaceServiceImpl(itineraries,places,links,activities);
        trip=Itinerary.builder().itineraryId(10).status(ItineraryStatus.ACTIVE).visibility(Visibility.PUBLIC)
                .user(User.builder().userId(1).username("owner").email("owner@example.test").build()).build();
        place=Place.builder().placeId(7L).name("Museum").address("Old town").status(PlaceStatus.ACTIVE).build();
        link=ItineraryPlace.builder().id(3L).itinerary(trip).place(place).savedAt(LocalDateTime.MIN).build();
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
    }

    @Test
    @DisplayName("TC-UNIT-ITN-31: Lưu điểm đến — payload thiếu placeId chặn trước mọi truy vấn DB; ca hợp lệ lưu liên kết chụp chiếu địa điểm chuẩn theo username/email không phân biệt hoa thường và không đụng activity")
    void savePlaceValidatesPayloadThenCapturesCanonicalPlace() {
        // Bước 1: request null hoặc thiếu placeId -> 400 trước khi chạm repository
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,null,"owner"), "TC-UNIT-ITN-31 bước 1");
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,new SavePlaceToItineraryRequest(),"owner"), "TC-UNIT-ITN-31 bước 1");
        verifyNoInteractions(itineraries,places,links,activities);

        // Bước 2: lưu hợp lệ (định danh bằng email viết hoa) -> liên kết mang đúng itinerary + place snapshot
        when(places.findById(7L)).thenReturn(Optional.of(place));
        when(links.save(any())).thenAnswer(i->i.getArgument(0));
        var result=service.savePlaceToItinerary(10,new SavePlaceToItineraryRequest(7L),"OWNER@EXAMPLE.TEST");
        assertEquals(10,result.getItineraryId(),"TC-UNIT-ITN-31 bước 2");
        assertEquals(7L,result.getPlace().getPlaceId());
        assertEquals("Museum",result.getPlace().getName());
        assertNotNull(result.getSavedAt());
        var capture=org.mockito.ArgumentCaptor.forClass(ItineraryPlace.class);
        verify(links).save(capture.capture());
        assertSame(trip,capture.getValue().getItinerary());
        assertSame(place,capture.getValue().getPlace());
        verifyNoInteractions(activities);
        verify(places,never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-32: Chỉnh sửa điểm đến — ẩn/dân ngoài/chủ xóa mềm bị 403 mà không chạm bảng; địa điểm missing 404, HIDDEN 400, trùng lặp 409 — mọi ca lỗi đều không ghi liên kết")
    void mutationGuardsAndPlaceStateRejectionsNeverWrite() {
        var request=new SavePlaceToItineraryRequest(7L);

        // Bước 1: vô danh, người ngoài, lịch trình xóa mềm -> 403, không đụng places/links/activities
        assertThrows(ForbiddenException.class,()->service.savePlaceToItinerary(10,request,null), "TC-UNIT-ITN-32 bước 1");
        assertThrows(ForbiddenException.class,()->service.removePlaceFromItinerary(10,7L,"viewer"), "TC-UNIT-ITN-32 bước 1");
        trip.setDeletedAt(LocalDateTime.MIN);
        assertThrows(ForbiddenException.class,()->service.removePlaceFromItinerary(10,7L,"owner"), "TC-UNIT-ITN-32 bước 1");
        verifyNoInteractions(places,links,activities);
        trip.setDeletedAt(null);

        // Bước 2: địa điểm không tồn tại -> 404
        assertThrows(ResourceNotFoundException.class,()->service.savePlaceToItinerary(10,request,"owner"), "TC-UNIT-ITN-32 bước 2");

        // Bước 3: địa điểm HIDDEN -> 400
        when(places.findById(7L)).thenReturn(Optional.of(place));
        place.setStatus(PlaceStatus.HIDDEN);
        assertThrows(BadRequestException.class,()->service.savePlaceToItinerary(10,request,"owner"), "TC-UNIT-ITN-32 bước 3");

        // Bước 4: đã lưu trước đó -> 409
        place.setStatus(PlaceStatus.ACTIVE);
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(true);
        assertThrows(ConflictException.class,()->service.savePlaceToItinerary(10,request,"owner"), "TC-UNIT-ITN-32 bước 4");

        verify(links,never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-33: Gỡ điểm đến — liên kết chưa lưu trả 404 không ghi gì; tồn tại thì chỉ xóa dòng liên kết, không đụng bảng Place/Activity")
    void removalOnlyDeletesAssociationRow() {
        // Bước 1: chưa lưu -> 404
        assertThrows(ResourceNotFoundException.class,()->service.removePlaceFromItinerary(10,7L,"owner"), "TC-UNIT-ITN-33 bước 1");

        // Bước 2: đã lưu -> chỉ xóa ItineraryPlace, Place/Activity giữ nguyên
        when(links.findByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(Optional.of(link));
        service.removePlaceFromItinerary(10,7L,"OWNER");
        verify(links).delete(link);
        verifyNoInteractions(places,activities);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-34: Đọc danh sách điểm đến — PUBLIC đọc không cần đăng nhập; DELETED 404; PRIVATE chặn 403 với vô danh/người lạ, cho chủ sở hữu (không phân biệt hoa thường) và người có grant còn hiệu lực")
    void readAccessPolicyForPublicAndPrivate() {
        when(links.findAllByItineraryIdWithPlace(10)).thenReturn(List.of(link));

        // Bước 1: PUBLIC — khách đọc được liên kết đã lưu, không backfill thừa
        assertEquals(7L,service.getAllSavedPlaces(10,null).getFirst().getPlace().getPlaceId(), "TC-UNIT-ITN-34 bước 1");
        verifyNoInteractions(activities);

        // Bước 2: lịch trình DELETED -> 404
        trip.setStatus(ItineraryStatus.DELETED);
        assertThrows(ResourceNotFoundException.class,()->service.getAllSavedPlaces(10,"owner"), "TC-UNIT-ITN-34 bước 2");
        trip.setStatus(ItineraryStatus.ACTIVE);

        // Bước 3: PRIVATE — vô danh và người lạ không grant -> 403; chủ sở hữu đọc được
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,null), "TC-UNIT-ITN-34 bước 3");
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,"viewer"), "TC-UNIT-ITN-34 bước 3");
        assertEquals(1,service.getAllSavedPlaces(10,"OWNER").size(), "TC-UNIT-ITN-34 bước 3");

        // Bước 4: người được cấp quyền đang hiệu lực -> đọc được; grant hết hiệu lực -> 403
        var users=mock(UserRepository.class);var grants=mock(ItineraryAccessGrantService.class);
        ReflectionTestUtils.setField(service,"userRepository",users);
        ReflectionTestUtils.setField(service,"accessGrantService",grants);
        when(users.findByUsername("viewer")).thenReturn(Optional.of(User.builder().userId(2).build()));
        when(grants.hasActiveGrant(10,2)).thenReturn(true);
        assertEquals(1,service.getAllSavedPlaces(10,"viewer").size(), "TC-UNIT-ITN-34 bước 4");
        when(grants.hasActiveGrant(10,2)).thenReturn(false);
        assertThrows(ForbiddenException.class,()->service.getAllSavedPlaces(10,"viewer"), "TC-UNIT-ITN-34 bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-ITN-35: Backfill từ hoạt động — khử trùng lặp, bỏ qua địa điểm đã liên kết và hoạt động không có vị trí; trang đầu rỗng backfill rồi query lại, trang sau rỗng không backfill")
    void backfillFromActivitiesDeduplicatesAndOnlyRunsOnFirstPage() {
        // Bước 1: getAllSavedPlaces — 4 activity: place trùng x2, place đã liên kết, không vị trí -> chỉ lưu mới place 7 một lần
        var alreadySaved=Place.builder().placeId(8L).build();
        when(links.findAllByItineraryIdWithPlace(10)).thenReturn(List.of());
        when(activities.findByItineraryDay_Itinerary_ItineraryIdOrderByDisplayOrderAsc(10)).thenReturn(List.of(
                Activity.builder().place(place).build(),Activity.builder().place(place).build(),
                Activity.builder().place(alreadySaved).build(),Activity.builder().build()));
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,8L)).thenReturn(true);
        when(links.save(any())).thenAnswer(i->i.getArgument(0));
        var all=service.getAllSavedPlaces(10,null);
        assertEquals(1,all.size(),"TC-UNIT-ITN-35 bước 1");
        assertEquals(7L,all.getFirst().getPlace().getPlaceId());
        verify(links,times(1)).save(any());
        verifyNoInteractions(places);

        // Bước 2: getSavedPlaces — trang 0 rỗng -> backfill rồi query lại thấy 1 phần tử
        var first=PageRequest.of(0,10);
        when(links.findByItineraryIdWithPlace(10,first)).thenReturn(Page.empty(first),new PageImpl<>(List.of(link),first,1));
        assertEquals(1,service.getSavedPlaces(10,first,null).getTotalElements(),"TC-UNIT-ITN-35 bước 2");

        // Bước 3: trang sau rỗng -> không backfill, không ghi liên kết
        clearInvocations(activities,links);
        var later=PageRequest.of(2,10);
        when(links.findByItineraryIdWithPlace(10,later)).thenReturn(Page.empty(later));
        assertTrue(service.getSavedPlaces(10,later,null).isEmpty(),"TC-UNIT-ITN-35 bước 3");
        verifyNoInteractions(activities);
        verify(links,never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-36: Kiểm tra thành viên điểm đến — id null trả false không truy vấn DB; truy vấn đúng cặp itineraryId + placeId")
    void membershipCheckGuardsNullKeysAndUsesBothIds() {
        // Bước 1: key null -> false, không chạm bảng liên kết
        assertFalse(service.isPlaceSavedInItinerary(null,7L),"TC-UNIT-ITN-36 bước 1");
        assertFalse(service.isPlaceSavedInItinerary(10,null),"TC-UNIT-ITN-36 bước 1");
        verifyNoInteractions(links);

        // Bước 2: dùng đúng cả hai id — khớp true, sai lịch trình false
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10,7L)).thenReturn(true);
        assertTrue(service.isPlaceSavedInItinerary(10,7L),"TC-UNIT-ITN-36 bước 2");
        assertFalse(service.isPlaceSavedInItinerary(11,7L),"TC-UNIT-ITN-36 bước 2");
    }
}
