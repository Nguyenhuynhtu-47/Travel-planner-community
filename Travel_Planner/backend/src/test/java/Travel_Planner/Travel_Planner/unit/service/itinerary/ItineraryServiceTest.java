package Travel_Planner.Travel_Planner.unit.service.itinerary;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.ActivityResponse;
import Travel_Planner.Travel_Planner.exception.*;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.impl.ItineraryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Lịch trình: vòng đời create/update/delete/clone, ngày + hoạt động (thêm/sửa/xóa/sắp xếp/đã ghé), khám phá & đề xuất. */
@ExtendWith(MockitoExtension.class)
class ItineraryServiceTest {
    @Mock PlaceRepository places;
    @Mock RatingRepository ratings;
    @Mock FavoriteRepository favorites;
    @Mock SavedItineraryRepository saved;
    @Mock ItineraryRepository itineraries;
    @Mock ItineraryDayRepository days;
    @Mock ActivityRepository activities;
    @Mock UserRepository users;
    @Mock ItineraryCategoryRepository categories;
    @Mock CommentRepository comments;
    @Mock MediaAssetRepository mediaAssets;
    ItineraryServiceImpl service;
    User owner;
    Itinerary trip;
    ItineraryDay day;

    @BeforeEach void setUp() {
        service = new ItineraryServiceImpl(itineraries, ratings, days, activities,
                users, places, favorites, saved, comments, null, null, null, categories, mediaAssets);
        owner = User.builder().userId(1).username("owner").status(UserStatus.ACTIVE).build();
        trip = Itinerary.builder().itineraryId(10).user(owner).totalDays(2).status(ItineraryStatus.ACTIVE)
                .visibility(Visibility.PUBLIC).budget(new BigDecimal("100.00")).build();
        day = ItineraryDay.builder().dayId(20).dayNumber(1).itinerary(trip).build();
    }

    private void owned() { when(itineraries.findByIdForUpdate(10)).thenReturn(Optional.of(trip)); }
    private void scopedDay() { owned(); when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day)); }
    private Activity activity(int id, int order) {
        var a = Activity.builder().activityId(id).itineraryDay(day).displayOrder(order).visited(true).build();
        var object = new ContentObject(ContentObjectType.ACTIVITY); object.setObjectId((long) id); a.setContentObject(object);
        return a;
    }

    private void invokeChildMutation(String operation, String username) {
        switch (operation) {
            case "addDay" -> service.addDay(10, null, username);
            case "updateDay" -> service.updateDay(10, 20, null, username);
            case "deleteDay" -> service.deleteDay(10, 20, username);
            case "addActivity" -> service.addActivity(10, 20, CreateActivityRequest.builder().name("Visit").build(), username);
            case "updateActivity" -> service.updateActivity(10, 20, 1, UpdateActivityRequest.builder().name("Visit").build(), username);
            case "deleteActivity" -> service.deleteActivity(10, 20, 1, username);
            case "reorder" -> service.reorderActivities(10, 20, List.of(new ReorderActivityItem(1, 1)), username);
            default -> throw new IllegalArgumentException(operation);
        }
    }

    @Test
    @DisplayName("TC-UNIT-ITN-01: Tạo lịch trình — nguyên đơn trống 401, tài khoản BANNED 403 chặn trước mọi ghi; danh mục dừng hoạt động 400 không lưu; ca hợp lệ mặc định budget 0 + PRIVATE và tạo các ngày độc lập đánh số")
    void createItineraryGuardsAndDefaults() {
        // Bước 1: username null/rỗng -> 401 trước mọi repository
        for (String username : new String[]{null, "", " "}) {
            assertThrows(UnauthorizedException.class,
                    () -> service.createItinerary(new CreateItineraryRequest(), username), "TC-UNIT-ITN-01 bước 1");
        }
        verifyNoInteractions(itineraries, days, activities, users, categories);

        // Bước 2: tài khoản BANNED -> 403 trước cả tra danh mục
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        owner.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.createItinerary(new CreateItineraryRequest(), "owner"),
                "TC-UNIT-ITN-01 bước 2");
        verifyNoInteractions(categories, itineraries, days);
        owner.setStatus(UserStatus.ACTIVE);

        // Bước 3: danh mục inactive -> 400, không lưu lịch trình lẫn ngày
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(ItineraryCategory.builder().active(false).build()));
        var inactiveCategoryRequest = CreateItineraryRequest.builder().title("Trip").location("Hanoi").totalDays(1).categoryId(7L).build();
        assertThrows(BadRequestException.class, () -> service.createItinerary(inactiveCategoryRequest, "owner"),
                "TC-UNIT-ITN-01 bước 3");
        verifyNoInteractions(itineraries, days);

        // Bước 4: ca hợp lệ — budget bị ép về 0 (bỏ qua 999 gửi lên), PRIVATE mặc định, title/location trim, ngày 1..2
        var category = ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.save(any())).thenAnswer(i -> { Itinerary t = i.getArgument(0); t.setItineraryId(10); return t; });
        when(days.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = CreateItineraryRequest.builder().title("  Weekend  ").location("  Hanoi  ")
                .categoryId(7L).totalDays(2).budget(new BigDecimal("999"))
                .coverImage(" https://res.cloudinary.com/demo/image/upload/cover.jpg ").build();
        MediaAsset coverAsset = MediaAsset.builder().uploadedBy(owner).secureUrl("https://res.cloudinary.com/demo/image/upload/cover.jpg")
                .status(MediaAssetStatus.UNATTACHED).build();
        when(mediaAssets.findBySecureUrlForUpdate(coverAsset.getSecureUrl())).thenReturn(List.of(coverAsset));
        var response = service.createItinerary(request, "owner");
        assertEquals(BigDecimal.ZERO, response.getBudget(), "TC-UNIT-ITN-01 bước 4");
        assertEquals("PRIVATE", response.getVisibility());
        assertEquals("Weekend", response.getTitle());
        assertEquals("Hanoi", response.getLocation());
        assertEquals(coverAsset.getSecureUrl(), response.getCoverImage());
        assertEquals(MediaAssetStatus.ATTACHED, coverAsset.getStatus(), "TC-UNIT-ITN-01 bước 4");
        assertEquals(List.of(1, 2), response.getDays().stream().map(d -> d.getDayNumber()).toList());
        var captor = org.mockito.ArgumentCaptor.forClass(ItineraryDay.class);
        verify(days, times(2)).save(captor.capture());
        assertNotSame(captor.getAllValues().get(0), captor.getAllValues().get(1));
        assertSame(captor.getAllValues().get(0).getItinerary(), captor.getAllValues().get(1).getItinerary());
        assertEquals(0, response.getViewCount());
        assertEquals(0, response.getReuseCount());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-02: Xóa lịch trình — người ngoài 403 chặn trước mọi truy vấn con; chủ sở hữu xóa mềm (DELETED + deletedAt + save, không delete cứng); lịch trình đã xóa mềm chặn mutate của chính chủ")
    void deletionSoftOnlyAndGuardsForeignOrDeleted() {
        owned();

        // Bước 1: intruder xóa ngày -> 403, không đụng ngày/hoạt động/bình luận, budget giữ nguyên
        assertThrows(ForbiddenException.class, () -> service.deleteDay(10, 20, "intruder"), "TC-UNIT-ITN-02 bước 1");
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
        verifyNoInteractions(days, activities, comments);

        // Bước 2: chủ xóa -> soft delete đúng bản ghi lịch trình
        service.deleteItinerary(10, "owner");
        assertEquals(ItineraryStatus.DELETED, trip.getStatus(), "TC-UNIT-ITN-02 bước 2");
        assertNotNull(trip.getDeletedAt());
        verify(itineraries).save(trip);
        verify(itineraries, never()).delete(any(Itinerary.class));

        // Bước 3: đã xóa mềm -> addDay trả 404 kể cả chủ, không đụng bảng con
        assertThrows(ResourceNotFoundException.class, () -> service.addDay(10, null, "owner"), "TC-UNIT-ITN-02 bước 3");
        assertThrows(ResourceNotFoundException.class, () -> service.deleteDay(10, 20, "owner"), "TC-UNIT-ITN-02 bước 3");
        verifyNoInteractions(days, activities);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-03: Chốt chặn mutate con — id null/reorder rỗng chặn trước repo; mọi thao tác người ngoài 403 trước khi nạp con; ngày missing 404 trước mọi ghi hoạt động; hoạt động missing không đổi ngày/budget")
    void childMutationGuardsOwnershipAndExistence() {
        // Bước 1: id null, reorder null/rỗng -> 400, không chạm repository
        assertThrows(BadRequestException.class, () -> service.addDay(null, null, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.updateDay(10, null, null, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.deleteDay(null, 20, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.addActivity(10, null, null, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.updateActivity(10, 20, null, null, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.deleteActivity(10, null, 1, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20, null, "owner"), "TC-UNIT-ITN-03 bước 1");
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20, List.of(), "owner"), "TC-UNIT-ITN-03 bước 1");
        verifyNoInteractions(itineraries, days, activities);

        // Bước 2: chủ sở hữu là người khác -> 403 cho cả 7 thao tác, trước khi nạp ngày/con
        owned();
        for (String operation : List.of("addDay", "updateDay", "deleteDay", "addActivity", "updateActivity", "deleteActivity", "reorder")) {
            assertThrows(ForbiddenException.class, () -> invokeChildMutation(operation, "visitor"),
                    "TC-UNIT-ITN-03 bước 2: " + operation);
        }
        verifyNoInteractions(days, activities, places, comments);

        // Bước 3: ngày không thuộc lịch trình -> 404 cho 6 thao tác cần ngày, không đụng hoạt động, không save trip
        for (String operation : List.of("updateDay", "deleteDay", "addActivity", "updateActivity", "deleteActivity", "reorder")) {
            assertThrows(ResourceNotFoundException.class, () -> invokeChildMutation(operation, "owner"),
                    "TC-UNIT-ITN-03 bước 3: " + operation);
        }
        verify(days, times(6)).findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10);
        verifyNoInteractions(activities, places, comments);
        verify(itineraries, never()).save(any());

        // Bước 4: hoạt động missing -> 404, không ghi hoạt động/lịch trình, budget giữ 100.00
        when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        for (String operation : List.of("updateActivity", "deleteActivity")) {
            assertThrows(ResourceNotFoundException.class, () -> invokeChildMutation(operation, "owner"),
                    "TC-UNIT-ITN-03 bước 4: " + operation);
        }
        verify(activities, times(2)).findByActivityIdAndItineraryDay_DayId(1, 20);
        verify(activities, never()).save(any());
        verify(activities, never()).saveAndFlush(any());
        verify(itineraries, never()).save(any());
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-04: Trạng thái đã ghé — chuỗi kiểm tra đăng nhập/tài khoản/lịch trình trước khi chạm bảng con; người ngoài 403 không ghi; chủ bật/tắt visited và cập nhật miss không báo thành công; reset trên PRIVATE/HIDDEN không đổi cost/budget")
    void visitStatusChainOfGuardsAndOwnerToggle() {
        // Bước 1: chuỗi chặn truy cập — 401 vô danh, 400 dayId null, 404 lịch trình missing, 401 user lạ, 403 BANNED, 404 xóa mềm
        assertThrows(UnauthorizedException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, null), "TC-UNIT-ITN-04 bước 1");
        assertThrows(BadRequestException.class, () -> service.updateActivityVisitStatus(10, null, 1, true, "owner"), "TC-UNIT-ITN-04 bước 1");
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"), "TC-UNIT-ITN-04 bước 1");
        owned();
        assertThrows(UnauthorizedException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "missing"), "TC-UNIT-ITN-04 bước 1");
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        owner.setStatus(UserStatus.BANNED);
        assertThrows(ForbiddenException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"), "TC-UNIT-ITN-04 bước 1");
        owner.setStatus(UserStatus.ACTIVE);
        trip.setDeletedAt(LocalDateTime.now());
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"), "TC-UNIT-ITN-04 bước 1");
        trip.setDeletedAt(null);
        verifyNoInteractions(days, activities);

        // Bước 2: ngày missing rồi hoạt động missing -> 404, không ghi visited
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"), "TC-UNIT-ITN-04 bước 2");
        when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "owner"), "TC-UNIT-ITN-04 bước 2");
        verify(activities, never()).updateVisitedStatus(anyInt(), anyBoolean());

        // Bước 3: người không phải chủ -> 403, không ghi visited
        when(users.findByUsername("visitor")).thenReturn(Optional.of(User.builder().userId(2).status(UserStatus.ACTIVE).build()));
        var activity1 = activity(1, 1);
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(activity1));
        assertThrows(ForbiddenException.class, () -> service.updateActivityVisitStatus(10, 20, 1, true, "visitor"), "TC-UNIT-ITN-04 bước 3");
        verify(activities, never()).updateVisitedStatus(anyInt(), anyBoolean());

        // Bước 4: chủ bật visited thành công; lượt cập nhật không match dòng (0 row) phải 404 chứ không báo thành công
        when(activities.updateVisitedStatus(1, true)).thenReturn(1);
        assertTrue(service.updateActivityVisitStatus(10, 20, 1, true, "owner").getVisited(), "TC-UNIT-ITN-04 bước 4");
        assertThrows(ResourceNotFoundException.class, () -> service.updateActivityVisitStatus(10, 20, 1, false, "owner"), "TC-UNIT-ITN-04 bước 4");
        verify(activities).updateVisitedStatus(1, false);

        // Bước 5: reset visited trên lịch trình PRIVATE/HIDDEN — chỉ UPDATE trạng thái, giữ nguyên cost và budget
        trip.setVisibility(Visibility.PRIVATE);
        trip.setStatus(ItineraryStatus.HIDDEN);
        activity1.setCost(new BigDecimal("50000"));
        when(activities.updateVisitedStatus(1, false)).thenReturn(1);
        assertFalse(service.updateActivityVisitStatus(10, 20, 1, false, "owner").getVisited(), "TC-UNIT-ITN-04 bước 5");
        assertEquals(new BigDecimal("50000"), activity1.getCost());
        assertEquals(new BigDecimal("100.00"), trip.getBudget());
        verify(activities, never()).save(any());
        verify(itineraries, never()).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-05: Thêm hoạt động — dữ liệu sai chặn trước mọi ghi: giờ ngược, 12 dạng vị trí sai (catalog+tọa độ, lẻ tọa độ, vượt biên, chuỗi dài, thiếu catalog...), ảnh ngoài hợp đồng upload; ràng buộc DTO name/cost theo @Valid")
    void addActivityRejectsInvalidPayloadBeforeAnyWrite() {
        scopedDay();

        // Bước 1: giờ kết thúc trước giờ bắt đầu -> 400 trước mọi tương tác bảng hoạt động
        var reversed = CreateActivityRequest.builder().name("Walk")
                .startTime(LocalTime.of(10, 0)).endTime(LocalTime.of(9, 0)).build();
        assertThrows(BadRequestException.class, () -> service.addActivity(10, 20, reversed, "owner"), "TC-UNIT-ITN-05 bước 1");
        verifyNoInteractions(activities);
        verify(itineraries, never()).save(any(Itinerary.class));

        // Bước 2: URL ảnh ngoài hợp đồng upload tin cậy -> 400, không lưu
        for (String imageUrl : new String[]{"http://res.cloudinary.com/demo/image/upload/a.jpg",
                "https://evil.test/image/upload/a.jpg", "https://res.cloudinary.com/demo/image/upload/a.jpg?q=1",
                "https://user@res.cloudinary.com/demo/image/upload/a.jpg",
                "https://res.cloudinary.com/demo/image/upload/a.jpg#fragment", "not a valid uri"}) {
            assertThrows(BadRequestException.class, () -> service.addActivity(10, 20,
                    CreateActivityRequest.builder().name("Visit").imageUrl(imageUrl).build(), "owner"),
                    "TC-UNIT-ITN-05 bước 2: " + imageUrl);
        }
        verify(activities, never()).save(any());

        // Bước 3: 12 dạng vị trí sai -> 400 (missingCatalog -> 404), không persist không tính lại budget
        for (String invalid : new String[]{"catalogCoordinates", "latitudeOnly", "longitudeOnly", "latitudeBounds",
                "longitudeBounds", "nameLength", "addressLength", "placeIdLength", "providerLength",
                "customWithoutCoordinates", "missingCatalog", "imageLength"}) {
            var request = CreateActivityRequest.builder().name("Visit")
                    .latitude(BigDecimal.ZERO).longitude(BigDecimal.ZERO).build();
            switch (invalid) {
                case "catalogCoordinates" -> request.setCanonicalPlaceId(7L);
                case "latitudeOnly" -> request.setLongitude(null);
                case "longitudeOnly" -> request.setLatitude(null);
                case "latitudeBounds" -> request.setLatitude(new BigDecimal("91"));
                case "longitudeBounds" -> request.setLongitude(new BigDecimal("181"));
                case "nameLength" -> request.setLocationName("n".repeat(151));
                case "addressLength" -> request.setLocationAddress("a".repeat(256));
                case "placeIdLength" -> request.setPlaceId("p".repeat(101));
                case "providerLength" -> request.setLocationProvider("p".repeat(31));
                case "customWithoutCoordinates" -> {
                    request.setLatitude(null);
                    request.setLongitude(null);
                    request.setLocationName("Museum");
                }
                case "missingCatalog" -> {
                    request.setLatitude(null);
                    request.setLongitude(null);
                    request.setCanonicalPlaceId(7L);
                }
                case "imageLength" -> request.setImageUrl("a".repeat(501));
                default -> throw new IllegalArgumentException(invalid);
            }
            if (invalid.equals("missingCatalog")) {
                assertThrows(ResourceNotFoundException.class, () -> service.addActivity(10, 20, request, "owner"),
                        "TC-UNIT-ITN-05 bước 3: " + invalid);
            } else {
                assertThrows(BadRequestException.class, () -> service.addActivity(10, 20, request, "owner"),
                        "TC-UNIT-ITN-05 bước 3: " + invalid);
            }
            assertEquals(new BigDecimal("100.00"), trip.getBudget(), "TC-UNIT-ITN-05 bước 3: " + invalid);
        }
        verify(activities, never()).save(any());
        verify(activities, never()).sumCostByItineraryId(anyInt());
        verify(itineraries, never()).save(any());

        // Bước 4: @Valid trên controller — tên blank và cost âm bị phạm lỗi bắt buộc; zero cost hợp lệ
        // (ràng buộc DTO, không mô phỏng MVC integration)
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var create = CreateActivityRequest.builder().name(" ").cost(new BigDecimal("-1")).build();
            var update = UpdateActivityRequest.builder().name(" ").cost(new BigDecimal("-1")).build();
            for (Object request : List.of(create, update)) {
                var invalidFields = validator.validate(request).stream()
                        .map(error -> error.getPropertyPath().toString()).collect(java.util.stream.Collectors.toSet());
                assertEquals(Set.of("name", "cost"), invalidFields, "TC-UNIT-ITN-05 bước 4");
            }
            create.setName("Visit");
            create.setCost(BigDecimal.ZERO);
            update.setName("Visit");
            update.setCost(BigDecimal.ZERO);
            assertTrue(validator.validate(create).isEmpty(), "TC-UNIT-ITN-05 bước 4");
            assertTrue(validator.validate(update).isEmpty());
        }
    }

    @Test
    @DisplayName("TC-UNIT-ITN-06: Thêm hoạt động — catalog HIDDEN chặn 400 trước khi ghi; ACTIVE chụp snapshot chuẩn (place_<id>/PLACE_CATALOG); pin tùy chỉnh được trim; activity miễn phí mặc định cost 0 và thứ tự kế tiếp, budget tính lại theo thứ tự ghi")
    void addActivityCatalogCustomPinAndFreeDefaults() {
        scopedDay();

        // Bước 1: địa điểm catalog HIDDEN -> 400, không ghi hoạt động
        var place = Place.builder().placeId(7L).name("Museum").address("Old town").status(PlaceStatus.HIDDEN)
                .latitude(new BigDecimal("21")).longitude(BigDecimal.TEN).build();
        when(places.findById(7L)).thenReturn(Optional.of(place));
        var catalogRequest = CreateActivityRequest.builder().name(" Visit ").canonicalPlaceId(7L).build();
        assertThrows(BadRequestException.class, () -> service.addActivity(10, 20, catalogRequest, "owner"), "TC-UNIT-ITN-06 bước 1");
        verify(activities, never()).save(any());

        // Bước 2: catalog ACTIVE -> snapshot name/address/tọa độ + placeId và provider mặc định của catalog
        place.setStatus(PlaceStatus.ACTIVE);
        when(activities.save(any())).thenAnswer(i -> {
            Activity a = i.getArgument(0);
            if (a.getActivityId() == null) a.setActivityId(30);
            a.getContentObject().setObjectId((long) a.getActivityId());
            return a;
        });
        var catalogResponse = service.addActivity(10, 20, catalogRequest, "owner");
        assertEquals("Museum", catalogResponse.getLocationName(), "TC-UNIT-ITN-06 bước 2");
        assertEquals("Old town", catalogResponse.getLocationAddress());
        assertEquals(new BigDecimal("21"), catalogResponse.getLatitude());
        assertEquals("place_7", catalogResponse.getPlaceId());
        assertEquals("PLACE_CATALOG", catalogResponse.getLocationProvider());

        // Bước 3: pin tùy chỉnh — toàn bộ field chuỗi được trim, tọa độ giữ nguyên quyền tác giả
        var pinRequest = CreateActivityRequest.builder().name("Visit").locationName(" Lake ").locationAddress(" Town ")
                .latitude(BigDecimal.ZERO).longitude(BigDecimal.ZERO).placeId(" external-1 ").locationProvider(" TOMTOM ").build();
        var pinResponse = service.addActivity(10, 20, pinRequest, "owner");
        assertEquals("Lake", pinResponse.getLocationName(), "TC-UNIT-ITN-06 bước 3");
        assertEquals("Town", pinResponse.getLocationAddress());
        assertEquals("external-1", pinResponse.getPlaceId());
        assertEquals("TOMTOM", pinResponse.getLocationProvider());
        assertEquals(BigDecimal.ZERO, pinResponse.getLatitude());

        // Bước 4: hoạt động miễn phí — cost mặc định 0, displayOrder kế tiếp (2), budget đồng bộ theo thứ tự save->flush->sum->save
        clearInvocations(activities, itineraries);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activity(1, 1)));
        doAnswer(invocation -> {
            Activity saved = invocation.getArgument(0);
            saved.setActivityId(2);
            saved.getContentObject().setObjectId(2L);
            return saved;
        }).when(activities).save(any());
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("25000"));
        var freeResponse = service.addActivity(10, 20,
                CreateActivityRequest.builder().name("  Walk  ").description("  Free tour  ").build(), "owner");
        assertEquals("Walk", freeResponse.getName(), "TC-UNIT-ITN-06 bước 4");
        assertEquals("Free tour", freeResponse.getDescription());
        assertEquals(BigDecimal.ZERO, freeResponse.getCost());
        assertEquals(2, freeResponse.getDisplayOrder());
        assertEquals(new BigDecimal("25000"), trip.getBudget());
        var order = inOrder(activities, itineraries);
        order.verify(activities).save(any(Activity.class));
        order.verify(activities).flush();
        order.verify(activities).sumCostByItineraryId(10);
        order.verify(itineraries).save(trip);

        // TC-UNIT-ITN-06 bước 5: ảnh đã upload của chủ lịch trình được gắn khi lưu hoạt động.
        String imageUrl = "https://res.cloudinary.com/demo/image/upload/activity.jpg";
        MediaAsset asset = MediaAsset.builder().uploadedBy(owner).secureUrl(imageUrl)
                .status(MediaAssetStatus.UNATTACHED).build();
        when(mediaAssets.findBySecureUrlForUpdate(imageUrl)).thenReturn(List.of(asset));
        doAnswer(invocation -> {
            Activity savedActivity = invocation.getArgument(0);
            savedActivity.setActivityId(31);
            savedActivity.getContentObject().setObjectId(31L);
            return savedActivity;
        }).when(activities).save(any());
        when(activities.sumCostByItineraryId(10)).thenReturn(BigDecimal.ZERO);

        ActivityResponse response = service.addActivity(10, 20,
                CreateActivityRequest.builder().name("Visit").imageUrl(imageUrl).build(), "owner");

        assertEquals(imageUrl, response.getImageUrl(), "TC-UNIT-ITN-06 bước 5");
        assertEquals(MediaAssetStatus.ATTACHED, asset.getStatus(), "TC-UNIT-ITN-06 bước 5");
        verify(mediaAssets).findBySecureUrlForUpdate(imageUrl);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-07: Sửa hoạt động — cost không gửi được giữ nguyên và budget tính lại; trả phí→miễn phí giữ rồi xóa ảnh; clearLocation gỡ mọi snapshot vị trí; chọn lại catalog bảo toàn snapshot tọa độ đã chốt dù catalog thay đổi, liên kết chỉ ghi một lần")
    void updateActivityBudgetImageAndLocationSnapshots() {
        scopedDay();

        // Bước 1: sửa tên không gửi cost -> giữ 35000, budget recalibrate 70000, save trip
        var existing1 = activity(1, 1);
        existing1.setCost(new BigDecimal("35000"));
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing1));
        when(activities.save(existing1)).thenReturn(existing1);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("70000"));
        var renamed = service.updateActivity(10, 20, 1, UpdateActivityRequest.builder().name("  Museum  ").build(), "owner");
        assertEquals("Museum", renamed.getName(), "TC-UNIT-ITN-07 bước 1");
        assertEquals(new BigDecimal("35000"), renamed.getCost());
        assertEquals(new BigDecimal("70000"), trip.getBudget());
        verify(itineraries).save(trip);

        // Bước 2: trả phí (giữ ảnh cũ khi đổi ảnh mới) rồi chuyển miễn phí (xóa ảnh), flush/save trip mỗi lượt
        clearInvocations(activities, itineraries);
        var existing2 = activity(1, 1);
        existing2.setCost(new BigDecimal("25000"));
        existing2.setImageUrl("https://res.cloudinary.com/demo/image/upload/original.jpg");
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing2));
        when(activities.save(existing2)).thenReturn(existing2);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("30000"), BigDecimal.ZERO);
        String image = "https://res.cloudinary.com/demo/image/upload/new.jpg";
        var paid = UpdateActivityRequest.builder().name(" Museum ").description(" Entry ")
                .cost(new BigDecimal("30000")).imageUrl(image).build();
        assertEquals(image, service.updateActivity(10, 20, 1, paid, "owner").getImageUrl(), "TC-UNIT-ITN-07 bước 2");
        assertEquals(new BigDecimal("30000"), trip.getBudget());
        var free = UpdateActivityRequest.builder().name("Museum").cost(BigDecimal.ZERO).imageUrl(" ").build();
        var freeResponse = service.updateActivity(10, 20, 1, free, "owner");
        assertEquals(BigDecimal.ZERO, freeResponse.getCost());
        assertNull(freeResponse.getImageUrl());
        assertEquals(BigDecimal.ZERO, trip.getBudget());
        verify(activities, times(2)).flush();
        verify(itineraries, times(2)).save(trip);

        // Bước 3: clearLocation gỡ toàn bộ snapshot vĩ độ/kinh độ/tên và liên kết catalog
        var existing3 = activity(1, 1);
        existing3.setLatitude(BigDecimal.ONE);
        existing3.setLongitude(BigDecimal.ONE);
        existing3.setLocationName("Lake");
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(existing3));
        when(activities.save(existing3)).thenReturn(existing3);
        var cleared = service.updateActivity(10, 20, 1,
                UpdateActivityRequest.builder().name("Visit").clearLocation(true).build(), "owner");
        assertNull(cleared.getLatitude(), "TC-UNIT-ITN-07 bước 3");
        assertNull(cleared.getLongitude());
        assertNull(cleared.getLocationName());
        assertNull(existing3.getPlace());

        // Bước 4: luồng catalog-link — add lưu ItineraryPlace đúng một lần; update giữ snapshot tọa độ gốc khi catalog bị ẩn/di dời
        var links = mock(ItineraryPlaceRepository.class);
        service = new ItineraryServiceImpl(itineraries, ratings, days, activities, users, places,
                favorites, saved, comments, links, null, null, categories);
        var catalogPlace = Place.builder().placeId(7L).name("Museum").address("Town")
                .latitude(BigDecimal.ONE).longitude(BigDecimal.TEN).status(PlaceStatus.ACTIVE).build();
        when(places.findById(7L)).thenReturn(Optional.of(catalogPlace));
        when(activities.save(any())).thenAnswer(call -> {
            Activity value = call.getArgument(0);
            value.setActivityId(1);
            value.getContentObject().setObjectId(1L);
            return value;
        });
        service.addActivity(10, 20, CreateActivityRequest.builder().name("Visit").canonicalPlaceId(7L).build(), "owner");
        var capture = org.mockito.ArgumentCaptor.forClass(ItineraryPlace.class);
        verify(links).save(capture.capture());
        assertSame(trip, capture.getValue().getItinerary(), "TC-UNIT-ITN-07 bước 4");
        assertSame(catalogPlace, capture.getValue().getPlace());
        var snapshot = activity(1, 1);
        snapshot.setPlace(catalogPlace);
        snapshot.setLatitude(BigDecimal.ONE);
        snapshot.setLongitude(BigDecimal.TEN);
        snapshot.setLocationName("Original name");
        snapshot.setLocationAddress("Original address");
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(snapshot));
        when(links.existsByItinerary_ItineraryIdAndPlace_PlaceId(10, 7L)).thenReturn(true);
        catalogPlace.setStatus(PlaceStatus.HIDDEN);
        catalogPlace.setLatitude(new BigDecimal("2"));
        var retained = service.updateActivity(10, 20, 1, UpdateActivityRequest.builder().name("Visit")
                .canonicalPlaceId(7L).locationName(" Display name ").locationAddress(" Display address ").build(), "owner");
        assertEquals(BigDecimal.ONE, retained.getLatitude(), "TC-UNIT-ITN-07 bước 4");
        assertEquals(BigDecimal.TEN, retained.getLongitude());
        assertEquals("Display name", retained.getLocationName());
        assertEquals("Display address", retained.getLocationAddress());
        verify(links, times(1)).save(any());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-08: Sắp xếp hoạt động — chặn trước mọi ghi: tập thiếu, thứ tự ngoài [1..n], id trùng, id lạc ngày, vị trí trùng; ca hợp lệ hoán đổi đúng thứ tự và trả trạng thái visited của chủ")
    void reorderValidatesCompleteSetBeforeWriting() {
        scopedDay();

        // Bước 1: chỉ gửi 1/2 hoạt động -> 400, không đổi thứ tự, không ghi
        var pairA1 = activity(1, 1);
        var pairA2 = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(pairA1, pairA2));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 2)), "owner"), "TC-UNIT-ITN-08 bước 1");
        assertEquals(1, pairA1.getDisplayOrder());
        assertEquals(2, pairA2.getDisplayOrder());

        // Bước 2: thứ tự ngoài khoảng 1..2 (0 và 3) -> 400
        for (int order : new int[]{0, 3}) {
            var pairB1 = activity(1, 1);
            var pairB2 = activity(2, 2);
            when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(pairB1, pairB2));
            assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                    List.of(new ReorderActivityItem(1, order), new ReorderActivityItem(2, 2)), "owner"),
                    "TC-UNIT-ITN-08 bước 2: order=" + order);
        }

        // Bước 3: activityId trùng lặp trong danh sách gửi -> 400
        var pairC1 = activity(1, 1);
        var pairC2 = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(pairC1, pairC2));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 1), new ReorderActivityItem(1, 2)), "owner"), "TC-UNIT-ITN-08 bước 3");

        // Bước 4: id lạc ngày (999) -> 400
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(activity(1, 1)));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(999, 1)), "owner"), "TC-UNIT-ITN-08 bước 4");

        // Bước 5: hai vị trí trùng nhau -> 400, thứ tự cặp gốc không biến dạng bán phần
        var pairE1 = activity(1, 1);
        var pairE2 = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(pairE1, pairE2));
        assertThrows(BadRequestException.class, () -> service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 1), new ReorderActivityItem(2, 1)), "owner"), "TC-UNIT-ITN-08 bước 5");
        assertEquals(1, pairE1.getDisplayOrder());
        assertEquals(2, pairE2.getDisplayOrder());
        verify(activities, never()).save(any());
        verify(activities, never()).flush();

        // Bước 6: hoán đổi hợp lệ -> ghi đúng hai hoạt động, flush một lần, visited của chủ giữ nguyên
        clearInvocations(activities);
        var first = activity(1, 1);
        var second = activity(2, 2);
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(first, second));
        var result = service.reorderActivities(10, 20,
                List.of(new ReorderActivityItem(1, 2), new ReorderActivityItem(2, 1)), "owner");
        assertEquals(2, first.getDisplayOrder(), "TC-UNIT-ITN-08 bước 6");
        assertEquals(1, second.getDisplayOrder());
        assertTrue(result.stream().allMatch(a -> a.getVisited()));
        verify(activities).save(first);
        verify(activities).save(second);
        verify(activities).flush();
    }

    @Test
    @DisplayName("TC-UNIT-ITN-09: CRUD ngày & hoạt động — addDay nối tiếp kèm title fallback; updateDay chỉ sửa ngày được chọn; chặn xóa ngày cuối; xóa hoạt động/ ngày đều soft và đánh số lại bản ghi đang hoạt động")
    void dayAndActivityCrudSoftDeletesAndRenumbers() {
        // Bước 1: addDay — nối sau ngày active cuối, title "Ngày 2", totalDays tăng và save trip
        owned();
        trip.setTotalDays(1);
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(days.save(any())).thenAnswer(i -> i.getArgument(0));
        var added = service.addDay(10, null, "owner");
        assertEquals(2, added.getDayNumber(), "TC-UNIT-ITN-09 bước 1");
        assertEquals("Ngày 2", added.getTitle());
        assertEquals(2, trip.getTotalDays());
        verify(itineraries).save(trip);

        // Bước 2: updateDay — trim title, gắn date, trả activities hiện hành; không đụng hoạt động/lịch trình
        clearInvocations(activities, itineraries);
        when(days.findByDayIdAndItinerary_ItineraryIdForUpdate(20, 10)).thenReturn(Optional.of(day));
        var date = java.time.LocalDate.of(2026, 1, 1);
        var updated = service.updateDay(10, 20, UpdateDayRequest.builder().title("  Museum day  ").date(date).build(), "owner");
        assertEquals("Museum day", updated.getTitle(), "TC-UNIT-ITN-09 bước 2");
        assertEquals(date, updated.getDate());
        assertTrue(updated.getActivities().isEmpty());
        verify(activities, never()).save(any());
        verify(itineraries, never()).save(any());

        // Bước 3: xóa ngày cuối cùng -> 400, không xóa mềm, không ghi
        clearInvocations(activities, days, itineraries);
        trip.setTotalDays(1);
        assertThrows(BadRequestException.class, () -> service.deleteDay(10, 20, "owner"), "TC-UNIT-ITN-09 bước 3");
        assertNull(day.getDeletedAt());
        verify(days, never()).saveAndFlush(any());
        verifyNoInteractions(activities);

        // Bước 4: xóa hoạt động — soft delete giữ ContentObject, đánh số lại hoạt động active, budget về 0, không đụng bình luận
        var removed = activity(1, 1);
        var remainingActivity = activity(2, 2);
        when(activities.findByActivityIdAndItineraryDay_DayId(1, 20)).thenReturn(Optional.of(removed));
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(remainingActivity));
        var content = removed.getContentObject();
        service.deleteActivity(10, 20, 1, "owner");
        assertNotNull(removed.getDeletedAt(), "TC-UNIT-ITN-09 bước 4");
        assertSame(content, removed.getContentObject());
        assertEquals(1, remainingActivity.getDisplayOrder());
        assertEquals(BigDecimal.ZERO, trip.getBudget());
        verify(activities).saveAndFlush(removed);
        verifyNoInteractions(comments);
        verify(activities, never()).delete(any(Activity.class));

        // Bước 5: xóa ngày — soft delete giữ hoạt động con, đánh số lại ngày còn lại, totalDays + budget đồng bộ
        trip.setTotalDays(2);
        var remainingDay = ItineraryDay.builder().dayId(21).itinerary(trip).dayNumber(2).build();
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(remainingDay));
        when(days.countByItinerary_ItineraryId(10)).thenReturn(1L);
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("50000"));
        service.deleteDay(10, 20, "owner");
        assertNotNull(day.getDeletedAt(), "TC-UNIT-ITN-09 bước 5");
        assertEquals(1, remainingDay.getDayNumber());
        assertEquals(1, trip.getTotalDays());
        assertEquals(new BigDecimal("50000"), trip.getBudget());
        verify(days).saveAndFlush(day);
        verifyNoInteractions(comments);
        verify(activities, never()).delete(any(Activity.class));
        verify(activities, never()).save(any(Activity.class));
    }

    @Test
    @DisplayName("TC-UNIT-ITN-10: Sao chép lịch trình — bản sao độc lập ngày/hoạt động với ContentObject riêng, reset view/favorite/comment/reuse về 0, PRIVATE, gắn original, giữ snapshot vị trí; nguồn PRIVATE chặn người khác 403 không tăng reuse")
    void cloneCreatesIndependentCopyAndBlocksPrivateSource() {
        var copier = User.builder().userId(2).username("copier").status(UserStatus.ACTIVE).build();
        var category = ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        trip.setCategory(category);
        trip.setTitle("Original trip");
        trip.setViewCount(50);
        trip.setFavoriteCount(12);
        trip.setCommentCount(3);
        var sourceActivity = activity(1, 1);
        sourceActivity.setName("Walk");
        sourceActivity.setLocationName("Lake");
        sourceActivity.setLocationAddress("Hanoi");
        sourceActivity.setLatitude(new BigDecimal("21.028"));
        sourceActivity.setLongitude(new BigDecimal("105.852"));
        sourceActivity.setCost(new BigDecimal("25000"));
        var clonedTrip = new java.util.concurrent.atomic.AtomicReference<Itinerary>();
        var clonedDay = new java.util.concurrent.atomic.AtomicReference<ItineraryDay>();
        var clonedActivity = new java.util.concurrent.atomic.AtomicReference<Activity>();
        when(users.findByUsername("copier")).thenReturn(Optional.of(copier));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(itineraries.incrementReuseCount(10)).thenReturn(1);
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.save(any())).thenAnswer(call -> {
            Itinerary saved = call.getArgument(0);
            saved.setItineraryId(200);
            clonedTrip.set(saved);
            return saved;
        });
        when(itineraries.findById(200)).thenAnswer(call -> Optional.of(clonedTrip.get()));
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(days.save(any())).thenAnswer(call -> {
            ItineraryDay saved = call.getArgument(0);
            saved.setDayId(201);
            clonedDay.set(saved);
            return saved;
        });
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(200))
                .thenAnswer(call -> List.of(clonedDay.get()));
        when(activities.findByItineraryDay_DayIdOrderByDisplayOrderAsc(20)).thenReturn(List.of(sourceActivity));
        when(activities.save(any())).thenAnswer(call -> {
            Activity saved = call.getArgument(0);
            saved.setActivityId(202);
            saved.getContentObject().setObjectId(202L);
            clonedActivity.set(saved);
            return saved;
        });
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(201)))
                .thenAnswer(call -> List.of(clonedActivity.get()));
        when(activities.sumCostByItineraryId(200)).thenReturn(new BigDecimal("25000"));

        // Bước 1: bản sao độc lập — id mới, gắn nguồn, PRIVATE, bộ đếm cộng đồng về 0, budget tính lại
        var result = service.cloneItinerary(10, "copier");
        assertEquals(200, result.getItineraryId(), "TC-UNIT-ITN-10 bước 1");
        assertEquals(10, result.getOriginalItineraryId());
        assertEquals("PRIVATE", result.getVisibility());
        assertEquals("Original trip (Bản sao)", result.getTitle());
        assertEquals(0, result.getViewCount());
        assertEquals(0, result.getFavoriteCount());
        assertEquals(0, result.getCommentCount());
        assertEquals(0, result.getReuseCount());
        assertEquals(new BigDecimal("25000"), result.getBudget());
        assertSame(copier, clonedTrip.get().getUser());
        assertNotSame(day, clonedDay.get());
        assertSame(clonedTrip.get(), clonedDay.get().getItinerary());
        assertNotSame(sourceActivity, clonedActivity.get());
        assertSame(clonedDay.get(), clonedActivity.get().getItineraryDay());
        assertNotSame(sourceActivity.getContentObject(), clonedActivity.get().getContentObject());
        assertFalse(result.getDays().get(0).getActivities().get(0).getVisited());
        assertEquals("Lake", result.getDays().get(0).getActivities().get(0).getLocationName());
        assertEquals(new BigDecimal("21.028"), clonedActivity.get().getLatitude());

        // Bước 2: nguồn không bị chạm — visited, viewCount giữ nguyên; reuse tăng đúng một lần atomic
        assertTrue(sourceActivity.getVisited(), "TC-UNIT-ITN-10 bước 2");
        assertEquals(50, trip.getViewCount());
        verify(itineraries).incrementReuseCount(10);
        verify(comments, never()).save(any(Comment.class));
        verify(comments, never()).deleteByContentObject_ObjectId(any());

        // Bước 3: nguồn PRIVATE — người khác sao chép -> 403, không tăng reuse, không nạp ngày/hoạt động/danh mục
        clearInvocations(itineraries, days, activities, categories);
        trip.setVisibility(Visibility.PRIVATE);
        assertThrows(ForbiddenException.class, () -> service.cloneItinerary(10, "copier"), "TC-UNIT-ITN-10 bước 3");
        verify(itineraries, never()).incrementReuseCount(anyInt());
        verifyNoInteractions(days, activities, categories);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-11: Chi tiết lịch trình — khách xem trả visited=false và đúng một lượt tăng view atomic kèm viewCount mới; chủ xem thấy tiến độ đã ghé của mình mà không cộng view")
    void detailViewerProgressAndAtomicViewCount() {
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(days.findByItinerary_ItineraryIdOrderByDayNumberAsc(10)).thenReturn(List.of(day));
        when(activities.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(List.of(20)))
                .thenReturn(List.of(activity(1, 1)));

        // Bước 1: khách (chưa đăng nhập) — increment đúng một lần, đọc viewCount mới 51, visited ẩn
        when(itineraries.incrementViewCount(10)).thenReturn(1);
        when(itineraries.findViewCountByItineraryId(10)).thenReturn(51);
        var guestView = service.getItineraryDetail(10, null);
        assertEquals(51, guestView.getViewCount(), "TC-UNIT-ITN-11 bước 1");
        assertFalse(guestView.getDays().get(0).getActivities().get(0).getVisited());
        verify(itineraries).incrementViewCount(10);

        // Bước 2: chủ sở hữu — thấy visited=true của mình và không cộng view thêm
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        var ownerView = service.getItineraryDetail(10, "owner");
        assertTrue(ownerView.getDays().get(0).getActivities().get(0).getVisited(), "TC-UNIT-ITN-11 bước 2");
        verify(itineraries, times(1)).incrementViewCount(anyInt());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-12: Khám phá public — chặn bộ lọc sai khoảng trước mọi truy vấn; sort theo allowlist kèm tie-breaker itineraryId ổn định; trang rỗng mặc định size 10 và không truy vấn rating thừa")
    void discoveryFilterSortAndEmptyPage() {
        // Bước 1: 8 bộ lệch khoảng (budget âm/đảo, days 0/đảo, rating ngoài [1,5]) -> 400, không chạm repo
        String[][] invalidFilters = {
                {"-1", null, null, null, null}, {"-1", null, null, null, null}, {"10", "1", null, null, null},
                {null, null, "0", null, null}, {null, null, null, "0", null}, {null, null, "3", "2", null},
                {null, null, null, null, "0.9"}, {null, null, null, null, "5.1"}};
        for (String[] filter : invalidFilters) {
            assertThrows(BadRequestException.class, () -> service.getPublicItineraries(null, null, null,
                    filter[0] == null ? null : new BigDecimal(filter[0]), filter[1] == null ? null : new BigDecimal(filter[1]),
                    filter[2] == null ? null : Integer.valueOf(filter[2]), filter[3] == null ? null : Integer.valueOf(filter[3]),
                    filter[4] == null ? null : Double.valueOf(filter[4]), 0, 10, null),
                    "TC-UNIT-ITN-12 bước 1: " + Arrays.toString(filter));
        }
        verifyNoInteractions(itineraries, ratings);

        // Bước 2: sort allowlist — property được map đúng, luôn kẹp tie-breaker itineraryId; rating map sang ratingCount
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(trip), i.getArgument(1), 1));
        when(ratings.findAverageRatingsByItineraryIds(List.of(10)))
                .thenReturn(Arrays.asList(null, new Object[]{10}, new Object[]{10, null}, new Object[]{10, 4.66}));
        String[][] sortCases = {{"budget", "ASC"}, {"totalDays", "DESC"}, {"viewCount", "ASC"},
                {"favoriteCount", "DESC"}, {"ratingCount", "ASC"}, {"rating", "DESC"}, {"unknown", "DESC"}};
        for (String[] sortCase : sortCases) {
            String property = sortCase[0];
            String direction = sortCase[1];
            var result = service.getPublicItineraries(null, null, null, null, null, null, null, null, -1, 100,
                    property + "," + direction);
            assertEquals(0, result.getPageNumber(), "TC-UNIT-ITN-12 bước 2: " + property);
            assertEquals(50, result.getPageSize());
            assertEquals(4.7, result.getContent().getFirst().getAverageRating());
            assertEquals("owner", result.getContent().getFirst().getCreator().getUsername());
            var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
            verify(itineraries, times(1)).findAll(any(Specification.class), page.capture());
            String expected = property.equals("rating") ? "ratingCount" : property.equals("unknown") ? "createdAt" : property;
            assertEquals(expected, page.getValue().getSort().iterator().next().getProperty());
            assertNotNull(page.getValue().getSort().getOrderFor("itineraryId"));
            clearInvocations(itineraries);
        }

        // Bước 3: từ khóa blank + size 0 -> mặc định 10; trang rỗng không gọi ratings/users/favorites/saved
        clearInvocations(ratings, users, favorites, saved);
        when(itineraries.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> Page.empty(i.getArgument(1)));
        var empty = service.getPublicItineraries(" ", null, null, null, null, null, null, null, 0, 0, " ");
        assertEquals(10, empty.getPageSize(), "TC-UNIT-ITN-12 bước 3");
        assertTrue(empty.getContent().isEmpty());
        verifyNoInteractions(ratings, users, favorites, saved);
    }

    @Test
    @DisplayName("TC-UNIT-ITN-13: Đề xuất — khách vãng lai bỏ qua history cá nhân, sort phổ biến favoriteCount→ratingCount→createdAt→itineraryId với size mặc định 6; người dùng nạp đủ nguồn favorite/saved và fallback khi filter danh mục trả rỗng")
    void recommendationsGuestFallbackAndPersonalSources() {
        // Bước 1: guest (username null) — không tra users/favorites/saved/ratings, sort phổ biến chuẩn
        when(itineraries.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> Page.empty(i.getArgument(1)));
        var guest = service.getRecommendations(null, -1, 0);
        assertEquals(0, guest.getPageNumber(), "TC-UNIT-ITN-13 bước 1");
        assertEquals(6, guest.getPageSize());
        assertTrue(guest.getContent().isEmpty());
        verifyNoInteractions(users, favorites, saved, ratings);
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(itineraries).findAll(any(Specification.class), page.capture());
        assertEquals(List.of("favoriteCount", "ratingCount", "createdAt", "itineraryId"),
                page.getValue().getSort().stream().map(Sort.Order::getProperty).toList());

        // Bước 2: cá nhân — nạp own/favorite/saved làm nguồn ưu tiên; cả lượt filter category lẫn fallback đều rỗng -> 2 lượt findAll
        clearInvocations(itineraries);
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(itineraries.findByUser_UserId(1)).thenReturn(List.of(trip));
        when(favorites.findByUser_UserIdOrderByCreatedAtDesc(1))
                .thenReturn(List.of(Favorite.builder().itinerary(trip).build(), Favorite.builder().build()));
        when(saved.findByUser_UserIdOrderByCreatedAtDesc(1))
                .thenReturn(List.of(SavedItinerary.builder().itinerary(trip).build(), SavedItinerary.builder().build()));
        assertTrue(service.getRecommendations("owner", 0, 100).getContent().isEmpty(), "TC-UNIT-ITN-13 bước 2");
        verify(itineraries, times(2)).findAll(any(Specification.class), any(Pageable.class));
        verify(favorites).findByUser_UserIdOrderByCreatedAtDesc(1);
        verify(saved).findByUser_UserIdOrderByCreatedAtDesc(1);
        // SQL exclusion/filter semantics remain covered by MySQL discovery tests.
    }

    @Test
    @DisplayName("TC-UNIT-ITN-14: Lịch trình của tôi — buộc đăng nhập (401 khi null hoặc user lạ); trang âm/size 0 được kẹp về 0/10 và summary map đủ danh mục với rating mặc định 0")
    void ownItineraryListRequiresAuthenticationAndMapsPage() {
        // Bước 1: chưa xác thực -> 401 trước mọi truy vấn
        assertThrows(UnauthorizedException.class, () -> service.getMyItineraries(null, null, null, 0, 10, null), "TC-UNIT-ITN-14 bước 1");
        assertThrows(UnauthorizedException.class, () -> service.getMyItineraries("missing", null, null, 0, 10, null), "TC-UNIT-ITN-14 bước 1");

        // Bước 2: chủ sở hữu — -1/0 -> 0/10; content map đúng id và averageRating 0 khi chưa có đánh giá
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        trip.setCategory(ItineraryCategory.builder().categoryId(7L).name("Nature").build());
        when(itineraries.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(trip), i.getArgument(1), 1));
        var result = service.getMyItineraries("owner", null, null, -1, 0, null);
        assertEquals(0, result.getPageNumber(), "TC-UNIT-ITN-14 bước 2");
        assertEquals(10, result.getPageSize());
        assertEquals(10, result.getContent().getFirst().getItineraryId());
        assertEquals(0.0, result.getContent().getFirst().getAverageRating());
    }

    @Test
    @DisplayName("TC-UNIT-ITN-15: Cập nhật lịch trình — trim các trường, cover blank thành null, đổi visibility; budget luôn suy ra từ tổng cost hoạt động chứ không nhận số gửi lên; không cộng view và flush hoạt động")
    void itineraryUpdateTrimsFieldsAndDerivesBudget() {
        var category = ItineraryCategory.builder().categoryId(7L).name("Nature").active(true).build();
        trip.setCategory(category);
        when(categories.findByIdForUpdate(7L)).thenReturn(Optional.of(category));
        when(itineraries.findById(10)).thenReturn(Optional.of(trip));
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(activities.sumCostByItineraryId(10)).thenReturn(new BigDecimal("25000"));

        var request = UpdateItineraryRequest.builder().title("  Weekend  ").description("  Details  ").location("  Hanoi  ")
                .categoryId(7L).coverImage("  ").visibility(Visibility.PRIVATE).build();
        var response = service.updateItinerary(10, request, "owner");

        assertEquals("Weekend", response.getTitle(), "TC-UNIT-ITN-15 bước 1");
        assertEquals("Details", response.getDescription());
        assertEquals("Hanoi", response.getLocation());
        assertEquals(new BigDecimal("25000"), response.getBudget());
        assertNull(response.getCoverImage());
        assertEquals("PRIVATE", response.getVisibility());
        verify(itineraries, never()).incrementViewCount(any());
        verify(activities).flush();
    }
}
