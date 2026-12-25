package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.CommentStatus;
import Travel_Planner.Travel_Planner.model.enums.ItineraryStatus;
import Travel_Planner.Travel_Planner.model.enums.MediaAssetStatus;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.model.enums.Visibility;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.specification.ItinerarySpecification;
import Travel_Planner.Travel_Planner.service.ItineraryService;
import Travel_Planner.Travel_Planner.service.ItineraryAccessGrantService;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ItineraryServiceImpl implements ItineraryService {

    private final ItineraryRepository itineraryRepository;
    private final RatingRepository ratingRepository;
    private final ItineraryDayRepository itineraryDayRepository;
    private final ActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final PlaceRepository placeRepository;
    private final FavoriteRepository favoriteRepository;
    private final SavedItineraryRepository savedItineraryRepository;
    private final CommentRepository commentRepository;
    private final ItineraryPlaceRepository itineraryPlaceRepository;
    private final FriendshipService blockAccess;
    private final ItineraryAccessGrantService accessGrantService;
    private final ItineraryCategoryRepository itineraryCategoryRepository;
    private final MediaAssetRepository mediaAssetRepository;

    private static final ThreadLocal<Runnable> testFaultInjector = new ThreadLocal<>();

    public static void setTestFaultInjector(Runnable injector) {
        testFaultInjector.set(injector);
    }

    public static void clearTestFaultInjector() {
        testFaultInjector.remove();
    }

    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository,
            ActivityRepository activityRepository,
            UserRepository userRepository,
            PlaceRepository placeRepository,
            FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository,
            CommentRepository commentRepository
    ) {
        this(itineraryRepository, ratingRepository, itineraryDayRepository, activityRepository, userRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository, null);
    }

    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository,
            ActivityRepository activityRepository,
            UserRepository userRepository,
            PlaceRepository placeRepository,
            FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository,
            CommentRepository commentRepository,
            ItineraryPlaceRepository itineraryPlaceRepository,
            FriendshipService blockAccess
    ) {
        this(itineraryRepository, ratingRepository, itineraryDayRepository, activityRepository, userRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository,
                itineraryPlaceRepository, blockAccess, null);
    }

    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository,
            ActivityRepository activityRepository,
            UserRepository userRepository,
            PlaceRepository placeRepository,
            FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository,
            CommentRepository commentRepository,
            ItineraryPlaceRepository itineraryPlaceRepository,
            FriendshipService blockAccess,
            ItineraryAccessGrantService accessGrantService,
            ItineraryCategoryRepository itineraryCategoryRepository
    ) {
        this(itineraryRepository, ratingRepository, itineraryDayRepository, activityRepository, userRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository,
                itineraryPlaceRepository, blockAccess, accessGrantService, itineraryCategoryRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository,
            ActivityRepository activityRepository,
            UserRepository userRepository,
            PlaceRepository placeRepository,
            FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository,
            CommentRepository commentRepository,
            ItineraryPlaceRepository itineraryPlaceRepository,
            FriendshipService blockAccess,
            ItineraryAccessGrantService accessGrantService,
            ItineraryCategoryRepository itineraryCategoryRepository,
            MediaAssetRepository mediaAssetRepository
    ) {
        this.itineraryRepository = itineraryRepository;
        this.ratingRepository = ratingRepository;
        this.itineraryDayRepository = itineraryDayRepository;
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.placeRepository = placeRepository;
        this.favoriteRepository = favoriteRepository;
        this.savedItineraryRepository = savedItineraryRepository;
        this.commentRepository = commentRepository;
        this.itineraryPlaceRepository = itineraryPlaceRepository;
        this.blockAccess = blockAccess;
        this.accessGrantService = accessGrantService;
        this.itineraryCategoryRepository = itineraryCategoryRepository;
        this.mediaAssetRepository = mediaAssetRepository;
    }

    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository,
            ActivityRepository activityRepository,
            UserRepository userRepository,
            PlaceRepository placeRepository,
            FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository,
            CommentRepository commentRepository,
            ItineraryPlaceRepository itineraryPlaceRepository,
            FriendshipService blockAccess,
            ItineraryAccessGrantService accessGrantService
    ) {
        this(itineraryRepository, ratingRepository, itineraryDayRepository, activityRepository, userRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository,
                itineraryPlaceRepository, blockAccess, accessGrantService, null);
    }

    public ItineraryServiceImpl(ItineraryRepository itineraryRepository, RatingRepository ratingRepository,
            ItineraryDayRepository itineraryDayRepository, ActivityRepository activityRepository,
            UserRepository userRepository, PlaceRepository placeRepository, FavoriteRepository favoriteRepository,
            SavedItineraryRepository savedItineraryRepository, CommentRepository commentRepository,
            ItineraryPlaceRepository itineraryPlaceRepository) {
        this(itineraryRepository, ratingRepository, itineraryDayRepository, activityRepository, userRepository,
                placeRepository, favoriteRepository, savedItineraryRepository, commentRepository,
                itineraryPlaceRepository, null);
    }

    private Set<Integer> blockedPeerIds(String username) {
        if (username == null || username.isBlank() || blockAccess == null) return Set.of();
        return userRepository.findByUsername(username)
                .map(user -> blockAccess.blockedPeerIds(user.getUserId())).orElseGet(Set::of);
    }

    private ItineraryCategory requireActiveCategory(Long categoryId) {
        if (categoryId == null || itineraryCategoryRepository == null) {
            throw new BadRequestException("Danh mục lịch trình không hợp lệ");
        }
        ItineraryCategory category = itineraryCategoryRepository.findByIdForUpdate(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Danh mục lịch trình không tồn tại"));
        if (!Boolean.TRUE.equals(category.getActive())) {
            throw new BadRequestException("Danh mục lịch trình đã ngừng hoạt động");
        }
        return category;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ItinerarySummaryResponse> getPublicItineraries(
            String keyword,
            String location,
            Long categoryId,
            BigDecimal minBudget,
            BigDecimal maxBudget,
            Integer minDays,
            Integer maxDays,
            Double minRating,
            int page,
            int size,
            String sort
    ) {
        return getPublicItineraries(keyword, location, categoryId, minBudget, maxBudget, minDays, maxDays,
                minRating, page, size, sort, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ItinerarySummaryResponse> getPublicItineraries(
            String keyword, String location, Long categoryId, BigDecimal minBudget, BigDecimal maxBudget,
            Integer minDays, Integer maxDays, Double minRating, int page, int size, String sort,
            String currentUsername) {
        validateFilters(minBudget, maxBudget, minDays, maxDays, minRating);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = (size <= 0) ? 10 : Math.min(size, 50);

        Sort sortObj = parseSort(sort);
        Pageable pageable = PageRequest.of(normalizedPage, normalizedSize, sortObj);

        Specification<Itinerary> spec = ItinerarySpecification.filter(
                keyword, location, categoryId, minBudget, maxBudget, minDays, maxDays, minRating
        );
        Set<Integer> blockedPeers = blockedPeerIds(currentUsername);
        if (!blockedPeers.isEmpty()) {
            spec = spec.and((root, query, cb) -> cb.not(root.get("user").get("userId").in(blockedPeers)));
        }

        Page<Itinerary> itineraryPage = itineraryRepository.findAll(spec, pageable);

        List<Integer> ids = itineraryPage.getContent().stream()
                .map(Itinerary::getItineraryId)
                .toList();

        Map<Integer, Double> ratingMap = fetchAverageRatings(ids);

        List<ItinerarySummaryResponse> content = itineraryPage.getContent().stream()
                .map(item -> mapToSummaryResponse(item, ratingMap.getOrDefault(item.getItineraryId(), 0.0)))
                .toList();

        return PageResponse.<ItinerarySummaryResponse>builder()
                .content(content)
                .pageNumber(itineraryPage.getNumber())
                .pageSize(itineraryPage.getSize())
                .totalElements(itineraryPage.getTotalElements())
                .totalPages(itineraryPage.getTotalPages())
                .last(itineraryPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ItinerarySummaryResponse> getRecommendations(String currentUsername, int page, int size) {
        int normalizedPage = Math.max(page, 0);
        int normalizedSize = (size <= 0) ? 6 : Math.min(size, 50);

        List<Long> preferredCategoryIds = new ArrayList<>();
        Set<Integer> excludeIds = new HashSet<>();
        Set<Integer> blockedPeers = blockedPeerIds(currentUsername);

        if (currentUsername != null && !currentUsername.isBlank()) {
            userRepository.findByUsername(currentUsername).ifPresent(user -> {
                List<Itinerary> userItins = itineraryRepository.findByUser_UserId(user.getUserId());
                for (Itinerary itin : userItins) {
                    excludeIds.add(itin.getItineraryId());
                    if (itin.getCategory() != null) preferredCategoryIds.add(itin.getCategory().getCategoryId());
                }

                List<Favorite> favorites = favoriteRepository.findByUser_UserIdOrderByCreatedAtDesc(user.getUserId());
                for (Favorite fav : favorites) {
                    if (fav.getItinerary() != null) {
                        excludeIds.add(fav.getItinerary().getItineraryId());
                        if (fav.getItinerary().getCategory() != null) preferredCategoryIds.add(fav.getItinerary().getCategory().getCategoryId());
                    }
                }

                List<SavedItinerary> saved = savedItineraryRepository.findByUser_UserIdOrderByCreatedAtDesc(user.getUserId());
                for (SavedItinerary s : saved) {
                    if (s.getItinerary() != null) {
                        excludeIds.add(s.getItinerary().getItineraryId());
                        if (s.getItinerary().getCategory() != null) preferredCategoryIds.add(s.getItinerary().getCategory().getCategoryId());
                    }
                }
            });
        }

        List<Long> topCategoryIds = preferredCategoryIds.stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();

        Page<Itinerary> itineraryPage = Page.empty();

        if (!topCategoryIds.isEmpty()) {
            Specification<Itinerary> spec = (root, query, cb) -> {
                List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
                predicates.add(cb.equal(root.get("visibility"), Visibility.PUBLIC));
                predicates.add(cb.equal(root.get("status"), ItineraryStatus.ACTIVE));
                predicates.add(cb.isNull(root.get("deletedAt")));
                predicates.add(cb.equal(root.get("user").get("status"), UserStatus.ACTIVE));
                if (!excludeIds.isEmpty()) {
                    predicates.add(cb.not(root.get("itineraryId").in(excludeIds)));
                }
                if (!blockedPeers.isEmpty()) predicates.add(cb.not(root.get("user").get("userId").in(blockedPeers)));
                predicates.add(root.get("category").get("categoryId").in(topCategoryIds));
                return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
            };
            Pageable pageable = PageRequest.of(normalizedPage, normalizedSize,
                    Sort.by(Sort.Direction.DESC, "favoriteCount")
                            .and(Sort.by(Sort.Direction.DESC, "ratingCount"))
                            .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                            .and(Sort.by(Sort.Direction.DESC, "itineraryId")));
            itineraryPage = itineraryRepository.findAll(spec, pageable);
        }

        if (itineraryPage.isEmpty()) {
            Specification<Itinerary> fallbackSpec = (root, query, cb) -> {
                List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
                predicates.add(cb.equal(root.get("visibility"), Visibility.PUBLIC));
                predicates.add(cb.equal(root.get("status"), ItineraryStatus.ACTIVE));
                predicates.add(cb.isNull(root.get("deletedAt")));
                predicates.add(cb.equal(root.get("user").get("status"), UserStatus.ACTIVE));
                if (!excludeIds.isEmpty()) {
                    predicates.add(cb.not(root.get("itineraryId").in(excludeIds)));
                }
                if (!blockedPeers.isEmpty()) predicates.add(cb.not(root.get("user").get("userId").in(blockedPeers)));
                return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
            };
            Pageable pageable = PageRequest.of(normalizedPage, normalizedSize,
                    Sort.by(Sort.Direction.DESC, "favoriteCount")
                            .and(Sort.by(Sort.Direction.DESC, "ratingCount"))
                            .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                            .and(Sort.by(Sort.Direction.DESC, "itineraryId")));
            itineraryPage = itineraryRepository.findAll(fallbackSpec, pageable);
        }

        List<Integer> ids = itineraryPage.getContent().stream()
                .map(Itinerary::getItineraryId)
                .toList();

        Map<Integer, Double> ratingMap = fetchAverageRatings(ids);

        List<ItinerarySummaryResponse> content = itineraryPage.getContent().stream()
                .map(item -> mapToSummaryResponse(item, ratingMap.getOrDefault(item.getItineraryId(), 0.0)))
                .toList();

        return PageResponse.<ItinerarySummaryResponse>builder()
                .content(content)
                .pageNumber(itineraryPage.getNumber())
                .pageSize(itineraryPage.getSize())
                .totalElements(itineraryPage.getTotalElements())
                .totalPages(itineraryPage.getTotalPages())
                .last(itineraryPage.isLast())
                .build();
    }


    private void validateFilters(BigDecimal minBudget, BigDecimal maxBudget, Integer minDays, Integer maxDays, Double minRating) {
        if (minBudget != null && minBudget.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Ngân sách tối thiểu không được nhỏ hơn 0");
        }
        if (maxBudget != null && maxBudget.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Ngân sách tối đa không được nhỏ hơn 0");
        }
        if (minBudget != null && maxBudget != null && minBudget.compareTo(maxBudget) > 0) {
            throw new BadRequestException("Ngân sách tối đa phải lớn hơn hoặc bằng ngân sách tối thiểu");
        }
        if (minDays != null && minDays < 1) {
            throw new BadRequestException("Số ngày tối thiểu phải lớn hơn hoặc bằng 1");
        }
        if (maxDays != null && maxDays < 1) {
            throw new BadRequestException("Số ngày tối đa phải lớn hơn hoặc bằng 1");
        }
        if (minDays != null && maxDays != null && minDays > maxDays) {
            throw new BadRequestException("Số ngày tối đa phải lớn hơn hoặc bằng số ngày tối thiểu");
        }
        if (minRating != null && (minRating < 1.0 || minRating > 5.0)) {
            throw new BadRequestException("Điểm đánh giá tối thiểu phải từ 1.0 đến 5.0");
        }
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "itineraryId"));
        }

        String[] parts = sort.split(",");
        String property = parts[0].trim();
        Sort.Direction direction = Sort.Direction.DESC;

        if (parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc")) {
            direction = Sort.Direction.ASC;
        }

        return switch (property) {
            case "createdAt" -> Sort.by(direction, "createdAt").and(Sort.by(direction, "itineraryId"));
            case "budget" -> Sort.by(direction, "budget").and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(direction, "itineraryId"));
            case "totalDays" -> Sort.by(direction, "totalDays").and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(direction, "itineraryId"));
            case "viewCount" -> Sort.by(direction, "viewCount").and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(direction, "itineraryId"));
            case "favoriteCount" -> Sort.by(direction, "favoriteCount").and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(direction, "itineraryId"));
            case "rating", "ratingCount" -> Sort.by(direction, "ratingCount").and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(direction, "itineraryId"));
            default -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "itineraryId"));
        };
    }

    private Map<Integer, Double> fetchAverageRatings(List<Integer> itineraryIds) {
        Map<Integer, Double> ratingMap = new HashMap<>();
        if (itineraryIds == null || itineraryIds.isEmpty()) {
            return ratingMap;
        }

        List<Object[]> rows = ratingRepository.findAverageRatingsByItineraryIds(itineraryIds);
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] != null) {
                Integer id = (Integer) row[0];
                double avg = ((Number) row[1]).doubleValue();
                double rounded = Math.round(avg * 10.0) / 10.0;
                ratingMap.put(id, rounded);
            }
        }
        return ratingMap;
    }

    private ItinerarySummaryResponse mapToSummaryResponse(Itinerary item, Double averageRating) {
        CreatorSummaryResponse creator = null;
        if (item.getUser() != null) {
            creator = CreatorSummaryResponse.builder()
                    .userId(item.getUser().getUserId())
                    .username(item.getUser().getUsername())
                    .handle(item.getUser().getHandle())
                    .fullName(item.getUser().getFullName())
                    .avatar(item.getUser().getAvatar())
                    .build();
        }

        return ItinerarySummaryResponse.builder()
                .itineraryId(item.getItineraryId())
                .title(item.getTitle())
                .description(item.getDescription())
                .location(item.getLocation())
                .coverImage(item.getCoverImage())
                .totalDays(item.getTotalDays())
                .budget(item.getBudget())
                .categoryId(item.getCategory().getCategoryId())
                .categoryName(item.getCategory().getName())
                .visibility(item.getVisibility() != null ? item.getVisibility().name() : "PUBLIC")
                .status(item.getStatus() != null ? item.getStatus().name() : "ACTIVE")
                .viewCount(item.getViewCount())
                .favoriteCount(item.getFavoriteCount())
                .ratingCount(item.getRatingCount())
                .averageRating(averageRating)
                .createdAt(item.getCreatedAt())
                .creator(creator)
                .build();
    }

    @Override
    @Transactional
    public ItineraryDetailResponse getItineraryDetail(Integer id, String currentUsername) {
        if (id == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }

        Itinerary itinerary = itineraryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa"));

        if (itinerary.getDeletedAt() != null || itinerary.getStatus() == ItineraryStatus.DELETED
                || itinerary.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        if (currentUsername != null && !currentUsername.isBlank() && blockAccess != null) {
            Integer viewerId = userRepository.findByUsername(currentUsername).map(User::getUserId).orElse(null);
            if (viewerId != null && blockAccess.isBlockedBetween(viewerId, itinerary.getUser().getUserId())) {
                throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
            }
        }

        boolean isOwner = currentUsername != null && currentUsername.equals(itinerary.getUser().getUsername());

        if (itinerary.getStatus() != ItineraryStatus.ACTIVE && !isOwner) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        Integer viewerUserId = (currentUsername != null && !currentUsername.isBlank())
                ? userRepository.findByUsername(currentUsername).map(User::getUserId).orElse(null)
                : null;
        boolean hasAccessGrant = viewerUserId != null && accessGrantService != null && accessGrantService.hasActiveGrant(id, viewerUserId);

        if (itinerary.getVisibility() != Visibility.PUBLIC && !isOwner && !hasAccessGrant) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        if (!isOwner) {
            int updatedRows = itineraryRepository.incrementViewCount(id);
            if (updatedRows == 0) {
                throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
            }
            itinerary.setViewCount(itineraryRepository.findViewCountByItineraryId(id));
        }

        Map<Integer, Double> ratingMap = fetchAverageRatings(List.of(itinerary.getItineraryId()));
        Double avgRating = ratingMap.getOrDefault(itinerary.getItineraryId(), 0.0);

        List<ItineraryDay> days = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(id);
        List<Integer> dayIds = days.stream().map(ItineraryDay::getDayId).toList();

        Map<Integer, List<Activity>> activityMap = new HashMap<>();
        if (!dayIds.isEmpty()) {
            List<Activity> activities = activityRepository.findByItineraryDay_DayIdInOrderByDisplayOrderAsc(dayIds);
            for (Activity activity : activities) {
                activityMap.computeIfAbsent(activity.getItineraryDay().getDayId(), k -> new ArrayList<>()).add(activity);
            }
        }
        List<Activity> allActivities = activityMap.values().stream()
                .flatMap(Collection::stream)
                .toList();
        Map<Integer, Integer> activityCommentCounts = fetchActivityCommentCounts(allActivities);
        // Visit progress belongs to the itinerary owner; other viewers receive false.
        List<ItineraryDayResponse> dayResponses = days.stream().map(day -> {
            List<Activity> dayActivities = activityMap.getOrDefault(day.getDayId(), Collections.emptyList());
            List<ActivityResponse> activityResponses = dayActivities.stream()
                    .map(activity -> mapToActivityResponse(activity,
                            activityCommentCounts.getOrDefault(activity.getActivityId(), 0),
                            isOwner && Boolean.TRUE.equals(activity.getVisited())))
                    .toList();
            return ItineraryDayResponse.builder()
                    .dayId(day.getDayId())
                    .dayNumber(day.getDayNumber())
                    .title(day.getTitle())
                    .date(day.getDate())
                    .activities(activityResponses)
                    .build();
        }).toList();

        CreatorSummaryResponse creator = null;
        if (itinerary.getUser() != null) {
            creator = CreatorSummaryResponse.builder()
                    .userId(itinerary.getUser().getUserId())
                    .username(itinerary.getUser().getUsername())
                    .handle(itinerary.getUser().getHandle())
                    .fullName(itinerary.getUser().getFullName())
                    .avatar(itinerary.getUser().getAvatar())
                    .build();
        }

        Boolean isFavorited = false;
        Boolean isSaved = false;
        Integer userRating = null;

        if (currentUsername != null) {
            Optional<User> currentUserOpt = userRepository.findByUsername(currentUsername);
            if (currentUserOpt.isPresent()) {
                Integer currentUserId = currentUserOpt.get().getUserId();
                isFavorited = favoriteRepository.existsByUser_UserIdAndItinerary_ItineraryId(currentUserId, id);
                isSaved = savedItineraryRepository.existsByUser_UserIdAndItinerary_ItineraryId(currentUserId, id);
                userRating = ratingRepository.findByUser_UserIdAndItinerary_ItineraryId(currentUserId, id)
                        .map(Rating::getScore)
                        .orElse(null);
            }
        }

        return ItineraryDetailResponse.builder()
                .itineraryId(itinerary.getItineraryId())
                .title(itinerary.getTitle())
                .description(itinerary.getDescription())
                .location(itinerary.getLocation())
                .coverImage(itinerary.getCoverImage())
                .totalDays(itinerary.getTotalDays())
                .budget(itinerary.getBudget())
                .categoryId(itinerary.getCategory().getCategoryId())
                .categoryName(itinerary.getCategory().getName())
                .categoryIconCode(itinerary.getCategory().getIconCode())
                .visibility(itinerary.getVisibility().name())
                .status(itinerary.getStatus() != null ? itinerary.getStatus().name() : "ACTIVE")
                .viewCount(itinerary.getViewCount())
                .favoriteCount(itinerary.getFavoriteCount())
                .ratingCount(itinerary.getRatingCount())
                .commentCount(itinerary.getCommentCount())
                .reuseCount(itinerary.getReuseCount())
                .originalItineraryId(itinerary.getOriginalItinerary() != null ? itinerary.getOriginalItinerary().getItineraryId() : null)
                .averageRating(avgRating)
                .isFavorited(isFavorited)
                .isSaved(isSaved)
                .userRating(userRating)
                .createdAt(itinerary.getCreatedAt())
                .updatedAt(itinerary.getUpdatedAt())
                .creator(creator)
                .days(dayResponses)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ItinerarySummaryResponse> getMyItineraries(
            String currentUsername,
            String status,
            String visibility,
            int page,
            int size,
            String sort
    ) {
        if (currentUsername == null || currentUsername.isBlank()) {
            throw new UnauthorizedException("Vui lòng đăng nhập để xem danh sách lịch trình");
        }

        User user = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new UnauthorizedException("Người dùng không tồn tại"));

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = (size <= 0) ? 10 : Math.min(size, 50);
        Sort sortObj = parseSort(sort);
        Pageable pageable = PageRequest.of(normalizedPage, normalizedSize, sortObj);

        Specification<Itinerary> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("userId"), user.getUserId()));
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                try {
                    ItineraryStatus st = ItineraryStatus.valueOf(status.toUpperCase());
                    predicates.add(cb.equal(root.get("status"), st));
                } catch (IllegalArgumentException e) {
                    throw new BadRequestException("Trạng thái không hợp lệ: " + status);
                }
            } else {
                // By default, exclude DELETED itineraries
                predicates.add(cb.notEqual(root.get("status"), ItineraryStatus.DELETED));
            }

            if (visibility != null && !visibility.isBlank() && !"ALL".equalsIgnoreCase(visibility)) {
                try {
                    Visibility vis = Visibility.valueOf(visibility.toUpperCase());
                    predicates.add(cb.equal(root.get("visibility"), vis));
                } catch (IllegalArgumentException e) {
                    throw new BadRequestException("Quyền riêng tư không hợp lệ: " + visibility);
                }
            }

            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        Page<Itinerary> itineraryPage = itineraryRepository.findAll(spec, pageable);
        List<Integer> ids = itineraryPage.getContent().stream().map(Itinerary::getItineraryId).toList();
        Map<Integer, Double> ratingMap = fetchAverageRatings(ids);

        List<ItinerarySummaryResponse> content = itineraryPage.getContent().stream()
                .map(item -> mapToSummaryResponse(item, ratingMap.getOrDefault(item.getItineraryId(), 0.0)))
                .toList();

        return PageResponse.<ItinerarySummaryResponse>builder()
                .content(content)
                .pageNumber(itineraryPage.getNumber())
                .pageSize(itineraryPage.getSize())
                .totalElements(itineraryPage.getTotalElements())
                .totalPages(itineraryPage.getTotalPages())
                .last(itineraryPage.isLast())
                .build();
    }

    @Override
    @Transactional
    public ItineraryDetailResponse createItinerary(CreateItineraryRequest request, String currentUsername) {
        if (currentUsername == null || currentUsername.isBlank()) {
            throw new UnauthorizedException("Vui lòng đăng nhập để tạo lịch trình");
        }

        User user = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new UnauthorizedException("Người dùng không tồn tại"));

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Tài khoản của bạn đã bị khóa hoặc không hoạt động");
        }

        Visibility visibility = request.getVisibility() != null ? request.getVisibility() : Visibility.PRIVATE;

        Itinerary itinerary = Itinerary.builder()
                .user(user)
                .title(request.getTitle().trim())
                .description(request.getDescription() != null ? request.getDescription().trim() : null)
                .location(request.getLocation().trim())
                .coverImage(request.getCoverImage() != null && !request.getCoverImage().isBlank() ? request.getCoverImage().trim() : null)
                .totalDays(request.getTotalDays())
                .budget(BigDecimal.ZERO)
                .category(requireActiveCategory(request.getCategoryId()))
                .visibility(visibility)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build();

        itinerary = itineraryRepository.save(itinerary);
        attachOwnedMedia(request.getCoverImage(), user);

        List<ItineraryDay> days = new ArrayList<>();
        for (int i = 1; i <= request.getTotalDays(); i++) {
            ItineraryDay day = ItineraryDay.builder()
                    .itinerary(itinerary)
                    .dayNumber(i)
                    .title("Ngày " + i)
                    .date(null)
                    .build();
            days.add(itineraryDayRepository.save(day));
        }

        List<ItineraryDayResponse> dayResponses = days.stream()
                .map(day -> ItineraryDayResponse.builder()
                        .dayId(day.getDayId())
                        .dayNumber(day.getDayNumber())
                        .title(day.getTitle())
                        .date(day.getDate())
                        .activities(Collections.emptyList())
                        .build())
                .toList();

        CreatorSummaryResponse creator = CreatorSummaryResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .handle(user.getHandle())
                .fullName(user.getFullName())
                .avatar(user.getAvatar())
                .build();

        return ItineraryDetailResponse.builder()
                .itineraryId(itinerary.getItineraryId())
                .title(itinerary.getTitle())
                .description(itinerary.getDescription())
                .location(itinerary.getLocation())
                .coverImage(itinerary.getCoverImage())
                .totalDays(itinerary.getTotalDays())
                .budget(itinerary.getBudget())
                .categoryId(itinerary.getCategory().getCategoryId())
                .categoryName(itinerary.getCategory().getName())
                .categoryIconCode(itinerary.getCategory().getIconCode())
                .visibility(itinerary.getVisibility().name())
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .averageRating(0.0)
                .isFavorited(false)
                .isSaved(false)
                .userRating(null)
                .createdAt(itinerary.getCreatedAt())
                .updatedAt(itinerary.getUpdatedAt())
                .creator(creator)
                .days(dayResponses)
                .build();
    }

    @Override
    @Transactional
    public ItineraryDetailResponse updateItinerary(Integer id, UpdateItineraryRequest request, String currentUsername) {
        if (id == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }
        Itinerary itinerary = findOwnedItinerary(id, currentUsername, "chỉnh sửa");

        itinerary.setTitle(request.getTitle().trim());
        itinerary.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        itinerary.setLocation(request.getLocation().trim());
        String nextCoverImage = request.getCoverImage() != null && !request.getCoverImage().isBlank()
                ? request.getCoverImage().trim() : null;
        if (!Objects.equals(itinerary.getCoverImage(), nextCoverImage)) {
            attachOwnedMedia(nextCoverImage, itinerary.getUser());
        }
        itinerary.setCoverImage(nextCoverImage);
        itinerary.setCategory(requireActiveCategory(request.getCategoryId()));
        if (request.getVisibility() != null) {
            itinerary.setVisibility(request.getVisibility());
        }

        synchronizeItineraryBudget(itinerary);
        return getItineraryDetail(id, currentUsername);
    }

    @Override
    @Transactional
    public void deleteItinerary(Integer id, String currentUsername) {
        if (id == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(id, currentUsername, "xóa");
        itinerary.setStatus(ItineraryStatus.DELETED);
        itinerary.setDeletedAt(LocalDateTime.now());
        itineraryRepository.save(itinerary);
    }

    @Override
    @Transactional
    public ItineraryDetailResponse cloneItinerary(Integer id, String currentUsername) {
        if (id == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }
        if (currentUsername == null || currentUsername.isBlank()) {
            throw new UnauthorizedException("Vui lòng đăng nhập để sao chép lịch trình");
        }

        User currentUser = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new UnauthorizedException("Người dùng không tồn tại"));

        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Tài khoản của bạn đã bị khóa hoặc không hoạt động");
        }

        Itinerary source = itineraryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa"));

        if (source.getDeletedAt() != null || source.getStatus() == ItineraryStatus.DELETED
                || (source.getUser() != null && source.getUser().getStatus() != UserStatus.ACTIVE)) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        boolean isOwner = source.getUser() != null && currentUsername.equals(source.getUser().getUsername());
        boolean hasAccessGrant = accessGrantService != null && accessGrantService.hasActiveGrant(id, currentUser.getUserId());
        if (source.getVisibility() != Visibility.PUBLIC && !isOwner && !hasAccessGrant) {
            throw new ForbiddenException("Bạn không có quyền sao chép lịch trình riêng tư này");
        }

        // Increment reuse count of original itinerary atomically in database
        int updatedRows = itineraryRepository.incrementReuseCount(id);
        if (updatedRows == 0) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        // Build cloned itinerary with metadata and reset community metrics
        String rawTitle = source.getTitle() != null ? source.getTitle() : "Lịch trình";
        String cloneTitle = rawTitle + " (Bản sao)";
        if (cloneTitle.length() > 150) {
            cloneTitle = cloneTitle.substring(0, 150);
        }

        Itinerary clonedItinerary = Itinerary.builder()
                .user(currentUser)
                .originalItinerary(source)
                .title(cloneTitle)
                .description(source.getDescription())
                .location(source.getLocation())
                .coverImage(source.getCoverImage())
                .totalDays(source.getTotalDays())
                .budget(source.getBudget() != null ? source.getBudget() : BigDecimal.ZERO)
                .category(requireActiveCategory(source.getCategory().getCategoryId()))
                .visibility(Visibility.PRIVATE)
                .status(ItineraryStatus.ACTIVE)
                .viewCount(0)
                .favoriteCount(0)
                .ratingCount(0)
                .commentCount(0)
                .reuseCount(0)
                .build();
        clonedItinerary = itineraryRepository.save(clonedItinerary);

        // Deep copy days and activities
        List<ItineraryDay> sourceDays = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(id);
        for (ItineraryDay sourceDay : sourceDays) {
            ItineraryDay clonedDay = ItineraryDay.builder()
                    .itinerary(clonedItinerary)
                    .dayNumber(sourceDay.getDayNumber())
                    .title(sourceDay.getTitle())
                    .date(sourceDay.getDate())
                    .build();
            clonedDay = itineraryDayRepository.save(clonedDay);

            List<Activity> sourceActivities = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(sourceDay.getDayId());
            for (Activity sourceAct : sourceActivities) {
                Activity clonedAct = Activity.builder()
                        .itineraryDay(clonedDay)
                        .place(sourceAct.getPlace())
                        .name(sourceAct.getName())
                        .description(sourceAct.getDescription())
                        .locationName(sourceAct.getLocationName())
                        .locationAddress(sourceAct.getLocationAddress())
                        .latitude(sourceAct.getLatitude())
                        .longitude(sourceAct.getLongitude())
                        .placeId(sourceAct.getPlaceId())
                        .locationProvider(sourceAct.getLocationProvider())
                        .imageUrl(sourceAct.getImageUrl())
                        .startTime(sourceAct.getStartTime())
                        .endTime(sourceAct.getEndTime())
                        .cost(sourceAct.getCost() != null ? sourceAct.getCost() : BigDecimal.ZERO)
                        .displayOrder(sourceAct.getDisplayOrder())
                        .build();
                activityRepository.save(clonedAct);
            }

            Runnable faultHook = testFaultInjector.get();
            if (faultHook != null) {
                faultHook.run();
            }
        }

        synchronizeItineraryBudget(clonedItinerary);

        // Deep copy itinerary-scoped saved places (points to the same canonical Place entities)
        if (itineraryPlaceRepository != null) {
            List<ItineraryPlace> sourcePlaces = itineraryPlaceRepository.findAllByItineraryIdWithPlace(id);
            for (ItineraryPlace sourcePlace : sourcePlaces) {
                ItineraryPlace clonedPlace = ItineraryPlace.builder()
                        .itinerary(clonedItinerary)
                        .place(sourcePlace.getPlace())
                        .savedAt(java.time.LocalDateTime.now())
                        .build();
                itineraryPlaceRepository.save(clonedPlace);
            }
        }

        return getItineraryDetail(clonedItinerary.getItineraryId(), currentUsername);
    }

    @Override
    @Transactional
    public ItineraryDayResponse addDay(Integer itineraryId, CreateDayRequest request, String currentUsername) {
        if (itineraryId == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        List<ItineraryDay> existingDays = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(itineraryId);
        int nextDayNumber = existingDays.isEmpty() ? 1 : existingDays.get(existingDays.size() - 1).getDayNumber() + 1;

        String title = (request != null && request.getTitle() != null && !request.getTitle().isBlank())
                ? request.getTitle().trim()
                : "Ngày " + nextDayNumber;
        LocalDate date = request != null ? request.getDate() : null;

        ItineraryDay newDay = ItineraryDay.builder()
                .itinerary(itinerary)
                .dayNumber(nextDayNumber)
                .title(title)
                .date(date)
                .build();
        newDay = itineraryDayRepository.save(newDay);

        itinerary.setTotalDays(itinerary.getTotalDays() + 1);
        itineraryRepository.save(itinerary);

        return ItineraryDayResponse.builder()
                .dayId(newDay.getDayId())
                .dayNumber(newDay.getDayNumber())
                .title(newDay.getTitle())
                .date(newDay.getDate())
                .activities(Collections.emptyList())
                .build();
    }

    @Override
    @Transactional
    public ItineraryDayResponse updateDay(Integer itineraryId, Integer dayId, UpdateDayRequest request, String currentUsername) {
        if (itineraryId == null || dayId == null) {
            throw new BadRequestException("Mã lịch trình hoặc mã ngày không hợp lệ");
        }
        findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        ItineraryDay day = itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        if (request != null) {
            if (request.getTitle() != null) {
                day.setTitle(request.getTitle().trim());
            }
            day.setDate(request.getDate());
        }
        day = itineraryDayRepository.save(day);

        List<Activity> activities = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(dayId);
        List<ActivityResponse> activityResponses = mapToActivityResponses(activities, currentUsername);

        return ItineraryDayResponse.builder()
                .dayId(day.getDayId())
                .dayNumber(day.getDayNumber())
                .title(day.getTitle())
                .date(day.getDate())
                .activities(activityResponses)
                .build();
    }

    @Override
    @Transactional
    public void deleteDay(Integer itineraryId, Integer dayId, String currentUsername) {
        if (itineraryId == null || dayId == null) {
            throw new BadRequestException("Mã lịch trình hoặc mã ngày không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        ItineraryDay dayToDelete = itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        if (itinerary.getTotalDays() <= 1) {
            throw new BadRequestException("Lịch trình phải có ít nhất 1 ngày. Không thể xóa ngày cuối cùng");
        }

        dayToDelete.setDeletedAt(LocalDateTime.now());
        itineraryDayRepository.saveAndFlush(dayToDelete);
        renumberActiveDays(itineraryId);
        itinerary.setTotalDays(Math.toIntExact(itineraryDayRepository.countByItinerary_ItineraryId(itineraryId)));
        synchronizeItineraryBudget(itinerary);
        itineraryRepository.save(itinerary);
    }

    @Override
    @Transactional
    public ActivityResponse addActivity(Integer itineraryId, Integer dayId, CreateActivityRequest request, String currentUsername) {
        if (itineraryId == null || dayId == null) {
            throw new BadRequestException("Mã lịch trình hoặc mã ngày không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        ItineraryDay day = itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        validateTimes(request.getStartTime(), request.getEndTime());

        List<Activity> existing = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(dayId);
        int nextOrder = existing.isEmpty() ? 1 : existing.get(existing.size() - 1).getDisplayOrder() + 1;

        Activity activity = Activity.builder()
                .itineraryDay(day)
                .name(request.getName().trim())
                .description(request.getDescription() != null ? request.getDescription().trim() : null)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .cost(request.getCost() != null ? request.getCost() : BigDecimal.ZERO)
                .displayOrder(nextOrder)
                .build();

        applyLocation(activity, request.getDestinationId(), request.getCanonicalPlaceId(),
                request.getLocationName(), request.getLocationAddress(), request.getLatitude(),
                request.getLongitude(), request.getPlaceId(), request.getLocationProvider(), false, false);
        activity.setImageUrl(validateActivityImageUrl(request.getImageUrl()));
        attachOwnedMedia(activity.getImageUrl(), itinerary.getUser());

        activity = activityRepository.save(activity);
        synchronizeItineraryBudget(itinerary);
        if (activity.getPlace() != null && itineraryPlaceRepository != null) {
            if (!itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(itineraryId, activity.getPlace().getPlaceId())) {
                itineraryPlaceRepository.save(ItineraryPlace.builder()
                        .itinerary(itinerary)
                        .place(activity.getPlace())
                        .savedAt(LocalDateTime.now())
                        .build());
            }
        }
        return mapToActivityResponses(List.of(activity), currentUsername).get(0);
    }

    @Override
    @Transactional
    public ActivityResponse updateActivity(Integer itineraryId, Integer dayId, Integer activityId, UpdateActivityRequest request, String currentUsername) {
        if (itineraryId == null || dayId == null || activityId == null) {
            throw new BadRequestException("Mã lịch trình, ngày hoặc hoạt động không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        Activity activity = activityRepository.findByActivityIdAndItineraryDay_DayId(activityId, dayId)
                .orElseThrow(() -> new ResourceNotFoundException("Hoạt động không tồn tại hoặc không thuộc ngày này"));

        validateTimes(request.getStartTime(), request.getEndTime());

        activity.setName(request.getName().trim());
        activity.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        activity.setStartTime(request.getStartTime());
        activity.setEndTime(request.getEndTime());
        if (request.getCost() != null) {
            activity.setCost(request.getCost());
        }

        applyLocation(activity, request.getDestinationId(), request.getCanonicalPlaceId(),
                request.getLocationName(), request.getLocationAddress(), request.getLatitude(),
                request.getLongitude(), request.getPlaceId(), request.getLocationProvider(), true, request.isLocationCleared());
        if (request.getImageUrl() != null) {
            String nextImageUrl = validateActivityImageUrl(request.getImageUrl());
            if (!Objects.equals(activity.getImageUrl(), nextImageUrl)) {
                attachOwnedMedia(nextImageUrl, itinerary.getUser());
            }
            activity.setImageUrl(nextImageUrl);
        }

        activity = activityRepository.save(activity);
        synchronizeItineraryBudget(itinerary);
        if (activity.getPlace() != null && itineraryPlaceRepository != null) {
            if (!itineraryPlaceRepository.existsByItinerary_ItineraryIdAndPlace_PlaceId(itineraryId, activity.getPlace().getPlaceId())) {
                itineraryPlaceRepository.save(ItineraryPlace.builder()
                        .itinerary(itinerary)
                        .place(activity.getPlace())
                        .savedAt(LocalDateTime.now())
                        .build());
            }
        }
        return mapToActivityResponses(List.of(activity), currentUsername).get(0);
    }

    @Override
    @Transactional
    public void deleteActivity(Integer itineraryId, Integer dayId, Integer activityId, String currentUsername) {
        if (itineraryId == null || dayId == null || activityId == null) {
            throw new BadRequestException("Mã lịch trình, ngày hoặc hoạt động không hợp lệ");
        }
        Itinerary itinerary = findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        Activity activity = activityRepository.findByActivityIdAndItineraryDay_DayId(activityId, dayId)
                .orElseThrow(() -> new ResourceNotFoundException("Hoạt động không tồn tại hoặc không thuộc ngày này"));
        activity.setDeletedAt(LocalDateTime.now());
        activityRepository.saveAndFlush(activity);
        renumberActiveActivities(dayId);
        synchronizeItineraryBudget(itinerary);
    }

    @Override
    @Transactional
    public List<ActivityResponse> reorderActivities(Integer itineraryId, Integer dayId, List<ReorderActivityItem> items, String currentUsername) {
        if (itineraryId == null || dayId == null) {
            throw new BadRequestException("Mã lịch trình hoặc mã ngày không hợp lệ");
        }
        if (items == null || items.isEmpty()) {
            throw new BadRequestException("Danh sách sắp xếp không được để trống");
        }
        findOwnedItineraryForUpdate(itineraryId, currentUsername, "chỉnh sửa");

        itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));

        List<Activity> currentActivities = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(dayId);
        if (items.size() != currentActivities.size()) {
            throw new BadRequestException("Số lượng hoạt động sắp xếp (" + items.size() + ") không khớp với số hoạt động hiện có (" + currentActivities.size() + ")");
        }

        Map<Integer, Activity> activityMap = new HashMap<>();
        for (Activity act : currentActivities) {
            activityMap.put(act.getActivityId(), act);
        }

        Set<Integer> submittedIds = new HashSet<>();
        Set<Integer> submittedOrders = new HashSet<>();

        for (ReorderActivityItem item : items) {
            if (!activityMap.containsKey(item.getActivityId())) {
                throw new BadRequestException("Hoạt động ID " + item.getActivityId() + " không thuộc ngày này");
            }
            if (!submittedIds.add(item.getActivityId())) {
                throw new BadRequestException("Mã hoạt động bị trùng lặp: " + item.getActivityId());
            }
            if (item.getDisplayOrder() < 1 || item.getDisplayOrder() > currentActivities.size()) {
                throw new BadRequestException("Thứ tự hiển thị không hợp lệ: " + item.getDisplayOrder());
            }
            if (!submittedOrders.add(item.getDisplayOrder())) {
                throw new BadRequestException("Thứ tự hiển thị bị trùng lặp: " + item.getDisplayOrder());
            }
        }

        for (ReorderActivityItem item : items) {
            Activity act = activityMap.get(item.getActivityId());
            act.setDisplayOrder(item.getDisplayOrder());
            activityRepository.save(act);
        }
        activityRepository.flush();

        List<Activity> updated = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(dayId);
        return mapToActivityResponses(updated, currentUsername);
    }

    @Override
    @Transactional
    public ActivityVisitResponse updateActivityVisitStatus(Integer itineraryId, Integer dayId,
                                                           Integer activityId, boolean visited,
                                                           String currentUsername) {
        if (currentUsername == null || currentUsername.isBlank()) {
            throw new UnauthorizedException("Bạn cần đăng nhập để cập nhật trạng thái địa điểm");
        }
        if (itineraryId == null || dayId == null || activityId == null) {
            throw new BadRequestException("Mã lịch trình, ngày hoặc hoạt động không hợp lệ");
        }

        Itinerary itinerary = itineraryRepository.findByIdForUpdate(itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa"));
        User viewer = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new UnauthorizedException("Tài khoản không tồn tại"));
        if (viewer.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Tài khoản của bạn không hoạt động");
        }
        boolean isOwner = itinerary.getUser() != null
                && viewer.getUserId().equals(itinerary.getUser().getUserId());
        if (itinerary.getDeletedAt() != null || itinerary.getStatus() == ItineraryStatus.DELETED
                || itinerary.getUser() == null
                || itinerary.getUser().getStatus() != UserStatus.ACTIVE
                || (itinerary.getStatus() != ItineraryStatus.ACTIVE && !isOwner)
                || (itinerary.getVisibility() != Visibility.PUBLIC && !isOwner
                    && (accessGrantService == null
                        || !accessGrantService.hasActiveGrant(itineraryId, viewer.getUserId())))
                || (blockAccess != null
                    && blockAccess.isBlockedBetween(viewer.getUserId(), itinerary.getUser().getUserId()))) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        itineraryDayRepository.findByDayIdAndItinerary_ItineraryIdForUpdate(dayId, itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Ngày không tồn tại hoặc không thuộc lịch trình này"));
        Activity activity = activityRepository.findByActivityIdAndItineraryDay_DayId(activityId, dayId)
                .orElseThrow(() -> new ResourceNotFoundException("Hoạt động không tồn tại hoặc không thuộc ngày này"));

        if (!isOwner) {
            throw new ForbiddenException("Chỉ chủ sở hữu mới có thể cập nhật trạng thái đã ghé thăm");
        }

        int updatedRows = activityRepository.updateVisitedStatus(activityId, visited);
        if (updatedRows == 0) {
            throw new ResourceNotFoundException("Hoạt động không tồn tại hoặc không thuộc ngày này");
        }
        return ActivityVisitResponse.builder()
                .activityId(activity.getActivityId())
                .visited(visited)
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private Itinerary findOwnedItinerary(Integer itineraryId, String currentUsername, String action) {
        Itinerary itinerary = itineraryRepository.findById(itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa"));
        return validateOwnedItinerary(itinerary, currentUsername, action);
    }

    private Itinerary findOwnedItineraryForUpdate(Integer itineraryId, String currentUsername, String action) {
        if (itineraryId == null) {
            throw new BadRequestException("Mã lịch trình không hợp lệ");
        }
        Itinerary itinerary = itineraryRepository.findByIdForUpdate(itineraryId)
                .orElseThrow(() -> new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa"));
        return validateOwnedItinerary(itinerary, currentUsername, action);
    }

    private Itinerary validateOwnedItinerary(Itinerary itinerary, String currentUsername, String action) {
        if (currentUsername == null || currentUsername.isBlank()) {
            throw new UnauthorizedException("Vui lòng đăng nhập để thực hiện hành động này");
        }

        if (itinerary.getDeletedAt() != null || itinerary.getStatus() == ItineraryStatus.DELETED) {
            throw new ResourceNotFoundException("Lịch trình không tồn tại hoặc đã bị xóa");
        }

        boolean isOwner = itinerary.getUser() != null && currentUsername.equals(itinerary.getUser().getUsername());
        if (!isOwner) {
            throw new ForbiddenException("Bạn không có quyền " + action + " lịch trình này");
        }

        return itinerary;
    }

    private void validateTimes(LocalTime startTime, LocalTime endTime) {
        if (startTime != null && endTime != null && endTime.isBefore(startTime)) {
            throw new BadRequestException("Thời gian kết thúc không thể trước thời gian bắt đầu");
        }
    }

    private void renumberActiveDays(Integer itineraryId) {
        List<ItineraryDay> days = itineraryDayRepository.findByItinerary_ItineraryIdOrderByDayNumberAsc(itineraryId);
        for (int index = 0; index < days.size(); index++) {
            days.get(index).setDayNumber(index + 1);
        }
        itineraryDayRepository.saveAll(days);
        itineraryDayRepository.flush();
    }

    private void renumberActiveActivities(Integer dayId) {
        List<Activity> activities = activityRepository.findByItineraryDay_DayIdOrderByDisplayOrderAsc(dayId);
        for (int index = 0; index < activities.size(); index++) {
            activities.get(index).setDisplayOrder(index + 1);
        }
        activityRepository.saveAll(activities);
        activityRepository.flush();
    }

    private List<ActivityResponse> mapToActivityResponses(List<Activity> activities, String currentUsername) {
        Map<Integer, Integer> commentCounts = fetchActivityCommentCounts(activities);
        return activities.stream()
                .map(activity -> mapToActivityResponse(activity,
                        commentCounts.getOrDefault(activity.getActivityId(), 0),
                        isActivityOwner(activity, currentUsername)
                                && Boolean.TRUE.equals(activity.getVisited())))
                .toList();
    }

    private boolean isActivityOwner(Activity activity, String username) {
        return username != null && !username.isBlank()
                && activity.getItineraryDay() != null
                && activity.getItineraryDay().getItinerary() != null
                && activity.getItineraryDay().getItinerary().getUser() != null
                && username.equals(activity.getItineraryDay().getItinerary().getUser().getUsername());
    }

    private Map<Integer, Integer> fetchActivityCommentCounts(List<Activity> activities) {
        List<Long> objectIds = activities.stream()
                .map(activity -> activity.getContentObject().getObjectId())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (objectIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> countsByObjectId = commentRepository.countByObjectIdsAndStatus(
                        objectIds, CommentStatus.ACTIVE).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> ((Number) row[1]).intValue()));
        return activities.stream().collect(Collectors.toMap(Activity::getActivityId,
                activity -> countsByObjectId.getOrDefault(activity.getContentObject().getObjectId(), 0),
                Integer::sum));
    }

    private ActivityResponse mapToActivityResponse(Activity activity, Integer commentCount, boolean visited) {
        Long canonicalPlaceId = null;
        PlaceResponse placeResponse = null;
        if (activity.getPlace() != null) {
            Place p = activity.getPlace();
            canonicalPlaceId = p.getPlaceId();
            placeResponse = PlaceResponse.builder()
                    .placeId(p.getPlaceId())
                    .name(p.getName())
                    .address(p.getAddress())
                    .description(p.getDescription())
                    .imageUrl(p.getImageUrl())
                    .latitude(p.getLatitude())
                    .longitude(p.getLongitude())
                    .category(p.getCategory())
                    .status(p.getStatus())
                    .build();
        }

        String effectiveName = activity.getLocationName();
        String effectiveAddress = activity.getLocationAddress();

        return ActivityResponse.builder()
                .activityId(activity.getActivityId())
                .name(activity.getName())
                .description(activity.getDescription())
                .startTime(activity.getStartTime())
                .endTime(activity.getEndTime())
                .cost(activity.getCost())
                .displayOrder(activity.getDisplayOrder())
                .commentCount(commentCount)
                .visited(visited)
                .canonicalPlaceId(canonicalPlaceId)
                .place(placeResponse)
                .locationName(effectiveName)
                .locationAddress(effectiveAddress)
                .latitude(activity.getLatitude())
                .longitude(activity.getLongitude())
                .placeId(activity.getPlaceId())
                .locationProvider(activity.getLocationProvider())
                .imageUrl(activity.getImageUrl())
                .build();
    }

    private static final BigDecimal MIN_LATITUDE = new BigDecimal("-90.0");
    private static final BigDecimal MAX_LATITUDE = new BigDecimal("90.0");
    private static final BigDecimal MIN_LONGITUDE = new BigDecimal("-180.0");
    private static final BigDecimal MAX_LONGITUDE = new BigDecimal("180.0");

    private void applyLocation(Activity activity,
                               Integer destinationId,
                               Long canonicalPlaceId,
                               String locationName,
                               String locationAddress,
                               BigDecimal latitude,
                               BigDecimal longitude,
                               String placeId,
                               String locationProvider,
                               boolean isUpdate,
                               boolean isLocationCleared) {
        // 1. Explicit clear of location
        if (isLocationCleared) {
            activity.setPlace(null);
            activity.setLocationName(null);
            activity.setLocationAddress(null);
            activity.setLatitude(null);
            activity.setLongitude(null);
            activity.setPlaceId(null);
            activity.setLocationProvider(null);
            return;
        }

        String trimmedName = trimToNull(locationName);
        String trimmedAddress = trimToNull(locationAddress);
        String trimmedPlaceId = trimToNull(placeId);
        String trimmedProvider = trimToNull(locationProvider);

        // If legacy destinationId provided, map to canonicalPlaceId
        if (canonicalPlaceId == null && destinationId != null) {
            canonicalPlaceId = destinationId.longValue();
        }

        boolean hasCoordinates = (latitude != null || longitude != null);
        boolean hasCatalogSelection = (canonicalPlaceId != null);

        // 1b. Disallow conflicting catalog selection and custom coordinates in request
        if (hasCatalogSelection && hasCoordinates) {
            throw new BadRequestException("Không thể đồng thời chỉ định địa điểm từ danh mục và tọa độ tùy chỉnh");
        }

        // 1c. Custom venue name without coordinates is disallowed
        if (!hasCatalogSelection && (trimmedName != null || trimmedAddress != null) && !hasCoordinates) {
            throw new BadRequestException("Tọa độ latitude và longitude là bắt buộc khi sử dụng địa điểm tùy chỉnh");
        }

        // 2. Validate atomic coordinates: latitude and longitude must both be present or both null
        if ((latitude == null && longitude != null) || (latitude != null && longitude == null)) {
            throw new BadRequestException("Tọa độ latitude và longitude phải được cung cấp đồng thời");
        }

        // 3. Validate coordinate bounds if coordinates are provided
        if (latitude != null && longitude != null) {
            if (latitude.compareTo(MIN_LATITUDE) < 0 || latitude.compareTo(MAX_LATITUDE) > 0) {
                throw new BadRequestException("Tọa độ vĩ độ (latitude) phải nằm trong khoảng từ -90.0 đến 90.0");
            }
            if (longitude.compareTo(MIN_LONGITUDE) < 0 || longitude.compareTo(MAX_LONGITUDE) > 0) {
                throw new BadRequestException("Tọa độ kinh độ (longitude) phải nằm trong khoảng từ -180.0 đến 180.0");
            }
        }

        // 4. Validate string field lengths
        if (trimmedName != null && trimmedName.length() > 150) {
            throw new BadRequestException("Tên địa điểm tùy chỉnh tối đa 150 ký tự");
        }
        if (trimmedAddress != null && trimmedAddress.length() > 255) {
            throw new BadRequestException("Địa chỉ tùy chỉnh tối đa 255 ký tự");
        }
        if (trimmedPlaceId != null && trimmedPlaceId.length() > 100) {
            throw new BadRequestException("Mã địa điểm (placeId) tối đa 100 ký tự");
        }
        if (trimmedProvider != null && trimmedProvider.length() > 30) {
            throw new BadRequestException("Nhà cung cấp vị trí tối đa 30 ký tự");
        }

        // Case A: Coordinates explicitly provided -> authoritative activity location snapshot
        if (latitude != null && longitude != null) {
            activity.setLocationName(trimmedName);
            activity.setLocationAddress(trimmedAddress);
            activity.setLatitude(latitude);
            activity.setLongitude(longitude);
            activity.setPlaceId(trimmedPlaceId);
            activity.setLocationProvider(trimmedProvider != null ? trimmedProvider : "MANUAL_PIN");

            if (canonicalPlaceId != null && placeRepository != null) {
                Place p = placeRepository.findById(canonicalPlaceId).orElse(null);
                activity.setPlace(p);
            } else {
                activity.setPlace(null);
            }
            return;
        }

        // Case B: Catalog selection provided without coordinates -> snapshot from catalog
        if (canonicalPlaceId != null) {
            Place place = null;
            if (placeRepository != null) {
                place = placeRepository.findById(canonicalPlaceId).orElse(null);
            }

            if (place == null) {
                throw new ResourceNotFoundException("Địa điểm không tồn tại");
            }

            // Check availability
            Long currentPlaceId = activity.getPlace() != null ? activity.getPlace().getPlaceId() : null;
            if (place.getStatus() != Travel_Planner.Travel_Planner.model.enums.PlaceStatus.ACTIVE
                    && (currentPlaceId == null || !currentPlaceId.equals(place.getPlaceId()))) {
                throw new BadRequestException("Địa điểm này hiện không khả dụng");
            }

            // If updating an activity already linked to this catalog place with an established snapshot,
            // preserve existing snapshot coordinates to avoid accidental overwrites from catalog changes.
            boolean isSamePlace = (currentPlaceId != null && currentPlaceId.equals(place.getPlaceId()));

            if (isUpdate && isSamePlace && activity.getLatitude() != null && activity.getLongitude() != null) {
                activity.setPlace(place);
                if (trimmedName != null) {
                    activity.setLocationName(trimmedName);
                }
                if (trimmedAddress != null) {
                    activity.setLocationAddress(trimmedAddress);
                }
                return;
            }

            activity.setPlace(place);
            String nameToUse = trimmedName != null ? trimmedName : place.getName();
            String addressToUse = trimmedAddress != null ? trimmedAddress : place.getAddress();
            activity.setLocationName(nameToUse);
            activity.setLocationAddress(addressToUse);
            activity.setLatitude(place.getLatitude());
            activity.setLongitude(place.getLongitude());
            activity.setPlaceId(trimmedPlaceId != null ? trimmedPlaceId : "place_" + place.getPlaceId());
            activity.setLocationProvider(trimmedProvider != null ? trimmedProvider : "PLACE_CATALOG");
            return;
        }

        // Case C: Update request without location changes -> preserve existing activity location snapshot
        boolean hasAnyLocationField = hasCoordinates || trimmedName != null || trimmedAddress != null
                || trimmedPlaceId != null || trimmedProvider != null;
        if (isUpdate && !hasAnyLocationField && !hasCatalogSelection) {
            return;
        }

        // Case D: Creating with no location or updating with empty location
        activity.setPlace(null);
        activity.setLocationName(null);
        activity.setLocationAddress(null);
        activity.setLatitude(null);
        activity.setLongitude(null);
        activity.setPlaceId(null);
        activity.setLocationProvider(null);
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void synchronizeItineraryBudget(Itinerary itinerary) {
        activityRepository.flush();
        BigDecimal totalCost = activityRepository.sumCostByItineraryId(itinerary.getItineraryId());
        itinerary.setBudget(totalCost != null ? totalCost : BigDecimal.ZERO);
        itineraryRepository.save(itinerary);
    }

    private String validateActivityImageUrl(String value) {
        String imageUrl = trimToNull(value);
        if (imageUrl == null) return null;
        if (imageUrl.length() > 500) throw new BadRequestException("Đường dẫn ảnh tối đa 500 ký tự");
        try {
            java.net.URI uri = java.net.URI.create(imageUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !"res.cloudinary.com".equalsIgnoreCase(uri.getHost())
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || !uri.getPath().contains("/image/upload/")) {
                throw new BadRequestException("Ảnh hoạt động phải được tải lên hệ thống lưu trữ ảnh của ứng dụng");
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Đường dẫn ảnh hoạt động không hợp lệ");
        }
        return imageUrl;
    }

    private void attachOwnedMedia(String imageUrl, User owner) {
        if (mediaAssetRepository == null || imageUrl == null || imageUrl.isBlank() || owner == null) return;
        for (MediaAsset asset : mediaAssetRepository.findBySecureUrlForUpdate(imageUrl.trim())) {
            if (asset.getUploadedBy() == null || !Objects.equals(asset.getUploadedBy().getUserId(), owner.getUserId())) continue;
            if (asset.getStatus() == MediaAssetStatus.DELETING || asset.getStatus() == MediaAssetStatus.DELETED) {
                throw new BadRequestException("Ảnh đã hết hạn hoặc đang được xóa; vui lòng tải ảnh lên lại");
            }
            if (asset.getStatus() == MediaAssetStatus.UNATTACHED) {
                asset.setStatus(MediaAssetStatus.ATTACHED);
            }
        }
    }
}
