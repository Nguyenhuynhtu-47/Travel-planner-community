package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.dto.request.*;
import Travel_Planner.Travel_Planner.dto.response.*;
import Travel_Planner.Travel_Planner.dto.audit.AuditCommand;
import Travel_Planner.Travel_Planner.dto.audit.PostAuditSnapshot;
import Travel_Planner.Travel_Planner.dto.audit.ReportAuditSnapshot;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.PostService;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.AuditLogService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PostServiceImpl implements PostService {

    private static final Logger logger = LoggerFactory.getLogger(PostServiceImpl.class);

    private final PostRepository postRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final PostMediaRepository postMediaRepository;
    private final PostLikeRepository postLikeRepository;
    private final CommentRepository commentRepository;
    private final PostReportRepository postReportRepository;
    private final UserRepository userRepository;
    private final ItineraryRepository itineraryRepository;
    private final FriendshipRepository friendshipRepository;
    private final FriendshipService blockAccess;
    private final SocialNotificationService socialNotifications;
    private final AuditLogService auditLogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MessageRepository messageRepository;

    @org.springframework.beans.factory.annotation.Autowired
    public PostServiceImpl(
            PostRepository postRepository,
            MediaAssetRepository mediaAssetRepository,
            PostMediaRepository postMediaRepository,
            PostLikeRepository postLikeRepository,
            CommentRepository commentRepository,
            PostReportRepository postReportRepository,
            UserRepository userRepository,
            ItineraryRepository itineraryRepository,
            FriendshipRepository friendshipRepository,
            FriendshipService blockAccess,
            SocialNotificationService socialNotifications,
            AuditLogService auditLogService) {
        this.postRepository = postRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.postMediaRepository = postMediaRepository;
        this.postLikeRepository = postLikeRepository;
        this.commentRepository = commentRepository;
        this.postReportRepository = postReportRepository;
        this.userRepository = userRepository;
        this.itineraryRepository = itineraryRepository;
        this.friendshipRepository = friendshipRepository;
        this.blockAccess = blockAccess;
        this.socialNotifications = socialNotifications;
        this.auditLogService = auditLogService;
    }

    public PostServiceImpl(
            PostRepository postRepository,
            MediaAssetRepository mediaAssetRepository,
            PostMediaRepository postMediaRepository,
            PostLikeRepository postLikeRepository,
            CommentRepository commentRepository,
            PostReportRepository postReportRepository,
            UserRepository userRepository,
            ItineraryRepository itineraryRepository,
            FriendshipRepository friendshipRepository,
            FriendshipService blockAccess,
            SocialNotificationService socialNotifications) {
        this(postRepository, mediaAssetRepository, postMediaRepository, postLikeRepository, commentRepository,
                postReportRepository, userRepository, itineraryRepository, friendshipRepository, blockAccess,
                socialNotifications, null);
    }

    public PostServiceImpl(PostRepository postRepository, MediaAssetRepository mediaAssetRepository,
            PostMediaRepository postMediaRepository, PostLikeRepository postLikeRepository,
            CommentRepository commentRepository, PostReportRepository postReportRepository,
            UserRepository userRepository, ItineraryRepository itineraryRepository,
            FriendshipRepository friendshipRepository, FriendshipService blockAccess) {
        this(postRepository, mediaAssetRepository, postMediaRepository, postLikeRepository, commentRepository,
                postReportRepository, userRepository, itineraryRepository, friendshipRepository, blockAccess, null);
    }

    public void setMessageRepository(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    private Map<Long, Integer> getShareCountsForPosts(List<Long> postIds) {
        Map<Long, Integer> counts = new HashMap<>();
        if (messageRepository != null && postIds != null && !postIds.isEmpty()) {
            try {
                for (Object[] row : messageRepository.countSharesByPostIds(postIds)) {
                    if (row != null && row.length >= 2 && row[0] != null && row[1] != null) {
                        counts.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
                    }
                }
            } catch (Exception e) {
                logger.warn("Could not query share counts from messages: {}", e.getMessage());
            }
        }
        return counts;
    }

    private int resolveShareCount(Post post, Map<Long, Integer> batchCounts) {
        int entityCount = post.getShareCount() != null ? post.getShareCount() : 0;
        int msgCount = 0;
        if (batchCounts != null && batchCounts.containsKey(post.getPostId())) {
            msgCount = batchCounts.get(post.getPostId());
        } else if (messageRepository != null) {
            try {
                msgCount = (int) messageRepository.countSharesByPostId(post.getPostId());
            } catch (Exception e) {
                logger.warn("Could not query share count for post {}: {}", post.getPostId(), e.getMessage());
            }
        }
        return Math.max(entityCount, msgCount);
    }

    public PostServiceImpl(PostRepository postRepository, MediaAssetRepository mediaAssetRepository,
            PostMediaRepository postMediaRepository, PostLikeRepository postLikeRepository,
            CommentRepository commentRepository, PostReportRepository postReportRepository,
            UserRepository userRepository, ItineraryRepository itineraryRepository,
            FriendshipRepository friendshipRepository) {
        this(postRepository, mediaAssetRepository, postMediaRepository, postLikeRepository, commentRepository,
                postReportRepository, userRepository, itineraryRepository, friendshipRepository, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> getPublicFeed(int page, int size, String viewerUsername) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        int pageSize = Math.min(size, 50);
        Pageable pageable = PageRequest.of(page, pageSize);

        User viewer = resolveOptionalUser(viewerUsername);
        Integer viewerId = viewer != null ? viewer.getUserId() : null;

        // Query 1: Paginated posts with author and itinerary
        Page<Post> postsPage = blockAccess == null
                ? postRepository.findPublicFeed(pageable)
                : postRepository.findPublicFeedVisibleTo(viewerId, pageable);
        List<Post> posts = postsPage.getContent();
        if (posts.isEmpty()) {
            return PageResponse.from(postsPage.map(p -> null));
        }

        List<Long> postIds = posts.stream().map(Post::getPostId).toList();

        // Query 2: Batch fetch media assets
        Map<Long, List<String>> mediaUrlsByPost = new HashMap<>();
        Map<Long, List<Long>> mediaAssetIdsByPost = new HashMap<>();
        List<PostMedia> postMediaList = postMediaRepository.findByPostIdsWithAsset(postIds);
        for (PostMedia pm : postMediaList) {
            Long postId = pm.getPost().getPostId();
            mediaUrlsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getSecureUrl());
            mediaAssetIdsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getMediaAssetId());
        }

        // Query 3: Viewer like states
        Set<Long> likedPostIds = Collections.emptySet();
        if (viewerId != null) {
            likedPostIds = new HashSet<>(postLikeRepository.findLikedPostIds(postIds, viewerId));
        }

        Set<Long> finalLikedPostIds = likedPostIds;
        Map<Long, Integer> shareCountsByPost = getShareCountsForPosts(postIds);
        List<PostResponse> responseList = posts.stream().map(post -> {
            List<String> urls = mediaUrlsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            List<Long> assetIds = mediaAssetIdsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            boolean liked = finalLikedPostIds.contains(post.getPostId());
            int shareCount = resolveShareCount(post, shareCountsByPost);
            return toPostResponse(post, urls, assetIds, liked, viewerId, shareCount);
        }).toList();

        return PageResponse.<PostResponse>builder()
                .content(responseList)
                .pageNumber(postsPage.getNumber())
                .pageSize(postsPage.getSize())
                .totalElements(postsPage.getTotalElements())
                .totalPages(postsPage.getTotalPages())
                .last(postsPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> getFollowingFeed(int page, int size, String viewerUsername) {
        User viewer = getActiveUser(viewerUsername);
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        int pageSize = Math.min(size, 50);
        Pageable pageable = PageRequest.of(page, pageSize);

        Page<Post> postsPage = blockAccess == null
                ? postRepository.findFollowingFeed(viewer.getUserId(), pageable)
                : postRepository.findFollowingFeedVisibleTo(viewer.getUserId(), pageable);
        List<Post> posts = postsPage.getContent();
        if (posts.isEmpty()) {
            return PageResponse.from(postsPage.map(p -> null));
        }

        List<Long> postIds = posts.stream().map(Post::getPostId).toList();

        Map<Long, List<String>> mediaUrlsByPost = new HashMap<>();
        Map<Long, List<Long>> mediaAssetIdsByPost = new HashMap<>();
        List<PostMedia> postMediaList = postMediaRepository.findByPostIdsWithAsset(postIds);
        for (PostMedia pm : postMediaList) {
            Long postId = pm.getPost().getPostId();
            mediaUrlsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getSecureUrl());
            mediaAssetIdsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getMediaAssetId());
        }

        Set<Long> likedPostIds = new HashSet<>(postLikeRepository.findLikedPostIds(postIds, viewer.getUserId()));

        Map<Long, Integer> shareCountsByPost = getShareCountsForPosts(postIds);
        List<PostResponse> responseList = posts.stream().map(post -> {
            List<String> urls = mediaUrlsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            List<Long> assetIds = mediaAssetIdsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            boolean liked = likedPostIds.contains(post.getPostId());
            int shareCount = resolveShareCount(post, shareCountsByPost);
            return toPostResponse(post, urls, assetIds, liked, viewer.getUserId(), shareCount);
        }).toList();

        return PageResponse.<PostResponse>builder()
                .content(responseList)
                .pageNumber(postsPage.getNumber())
                .pageSize(postsPage.getSize())
                .totalElements(postsPage.getTotalElements())
                .totalPages(postsPage.getTotalPages())
                .last(postsPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> getUserPosts(Integer targetUserId, int page, int size, String viewerUsername) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        int pageSize = Math.min(size, 50);
        Pageable pageable = PageRequest.of(page, pageSize);

        User viewer = resolveOptionalUser(viewerUsername);
        Integer viewerId = viewer != null ? viewer.getUserId() : null;

        Integer effectiveUserId = targetUserId != null ? targetUserId : viewerId;
        if (effectiveUserId == null) {
            throw new BadRequestException("Không thể xác định người dùng");
        }

        userRepository.findById(effectiveUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Người dùng không tồn tại"));

        if (blockAccess != null && viewerId != null && !viewerId.equals(effectiveUserId)) {
            if (blockAccess.isBlockedBetween(viewerId, effectiveUserId)) {
                throw new ForbiddenException("Không thể xem bài viết của người dùng này");
            }
        }

        boolean isSelf = viewerId != null && viewerId.equals(effectiveUserId);
        boolean isFriend = false;
        if (viewerId != null && !isSelf) {
            int lowId = Math.min(viewerId, effectiveUserId);
            int highId = Math.max(viewerId, effectiveUserId);
            isFriend = friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(lowId, highId)
                    .map(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                    .orElse(false);
        }

        Page<Post> postsPage;
        if (isSelf) {
            postsPage = postRepository.findUserPostsAll(effectiveUserId, pageable);
        } else if (isFriend) {
            postsPage = postRepository.findUserPostsForFriend(effectiveUserId, pageable);
        } else {
            postsPage = postRepository.findUserPostsPublicOnly(effectiveUserId, pageable);
        }

        List<Post> posts = postsPage.getContent();
        if (posts.isEmpty()) {
            return PageResponse.from(postsPage.map(p -> null));
        }

        List<Long> postIds = posts.stream().map(Post::getPostId).toList();

        Map<Long, List<String>> mediaUrlsByPost = new HashMap<>();
        Map<Long, List<Long>> mediaAssetIdsByPost = new HashMap<>();
        List<PostMedia> postMediaList = postMediaRepository.findByPostIdsWithAsset(postIds);
        for (PostMedia pm : postMediaList) {
            Long pid = pm.getPost().getPostId();
            mediaUrlsByPost.computeIfAbsent(pid, k -> new ArrayList<>()).add(pm.getMediaAsset().getSecureUrl());
            mediaAssetIdsByPost.computeIfAbsent(pid, k -> new ArrayList<>()).add(pm.getMediaAsset().getMediaAssetId());
        }

        Set<Long> likedPostIds = Collections.emptySet();
        if (viewerId != null) {
            likedPostIds = new HashSet<>(postLikeRepository.findLikedPostIds(postIds, viewerId));
        }

        Set<Long> finalLikedPostIds = likedPostIds;
        Map<Long, Integer> shareCountsByPost = getShareCountsForPosts(postIds);
        List<PostResponse> responseList = posts.stream().map(post -> {
            List<String> urls = mediaUrlsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            List<Long> assetIds = mediaAssetIdsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            boolean liked = finalLikedPostIds.contains(post.getPostId());
            int shareCount = resolveShareCount(post, shareCountsByPost);
            return toPostResponse(post, urls, assetIds, liked, viewerId, shareCount);
        }).toList();

        return PageResponse.<PostResponse>builder()
                .content(responseList)
                .pageNumber(postsPage.getNumber())
                .pageSize(postsPage.getSize())
                .totalElements(postsPage.getTotalElements())
                .totalPages(postsPage.getTotalPages())
                .last(postsPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PostResponse getPostById(Long postId, String viewerUsername) {
        User viewer = resolveOptionalUser(viewerUsername);
        Post post = getAuthorizedPost(postId, viewer);

        List<PostMedia> postMediaList = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        List<String> urls = postMediaList.stream().map(pm -> pm.getMediaAsset().getSecureUrl()).toList();
        List<Long> assetIds = postMediaList.stream().map(pm -> pm.getMediaAsset().getMediaAssetId()).toList();

        boolean liked = false;
        Integer viewerId = null;
        if (viewer != null) {
            viewerId = viewer.getUserId();
            liked = postLikeRepository.existsByPost_PostIdAndUser_UserId(postId, viewerId);
        }

        return toPostResponse(post, urls, assetIds, liked, viewerId);
    }

    @Override
    @Transactional
    public PostResponse createPost(CreatePostRequest request, String authorUsername) {
        User author = getActiveUser(authorUsername);

        if ((request.getContent() == null || request.getContent().trim().isEmpty())
                && (request.getMediaAssetIds() == null || request.getMediaAssetIds().isEmpty())
                && request.getItineraryId() == null) {
            throw new BadRequestException("Bài viết phải có ít nhất nội dung văn bản, ảnh hoặc lịch trình");
        }

        // Validate attached itinerary if present
        Itinerary itinerary = null;
        if (request.getItineraryId() != null) {
            itinerary = itineraryRepository.findById(request.getItineraryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch trình"));
            if (itinerary.getDeletedAt() != null || itinerary.getVisibility() != Visibility.PUBLIC
                    || itinerary.getStatus() != ItineraryStatus.ACTIVE
                    || itinerary.getUser() == null
                    || itinerary.getUser().getStatus() != UserStatus.ACTIVE) {
                throw new BadRequestException("Chỉ được đính kèm lịch trình công khai và đang hoạt động");
            }
        }

        // Validate and lock media assets if present
        List<MediaAsset> lockedAssets = new ArrayList<>();
        if (request.getMediaAssetIds() != null && !request.getMediaAssetIds().isEmpty()) {
            List<Long> assetIds = request.getMediaAssetIds();
            Set<Long> uniqueIds = new HashSet<>(assetIds);
            if (uniqueIds.size() != assetIds.size()) {
                throw new BadRequestException("Danh sách ảnh chứa định danh trùng lặp");
            }
            if (assetIds.size() > 5) {
                throw new BadRequestException("Vượt quá giới hạn tối đa 5 ảnh");
            }

            List<Long> sortedIds = assetIds.stream().sorted().toList();
            List<MediaAsset> foundAssets = mediaAssetRepository.findByIdsForUpdate(sortedIds);
            if (foundAssets.size() != sortedIds.size()) {
                throw new ResourceNotFoundException("Tệp phương tiện không tồn tại");
            }

            Map<Long, MediaAsset> assetMap = foundAssets.stream()
                    .collect(Collectors.toMap(MediaAsset::getMediaAssetId, a -> a));

            for (Long id : assetIds) {
                MediaAsset a = assetMap.get(id);
                if (a == null || !a.getUploadedBy().getUserId().equals(author.getUserId())) {
                    throw new ResourceNotFoundException("Tệp phương tiện không tồn tại hoặc bạn không có quyền truy cập");
                }
                if (a.getStatus() == MediaAssetStatus.ATTACHED) {
                    throw new ConflictException("Tệp phương tiện đã được sử dụng trong bài viết khác");
                }
                if (a.getStatus() == MediaAssetStatus.DELETING || a.getStatus() == MediaAssetStatus.DELETED) {
                    throw new ConflictException("Tệp phương tiện đang được xóa hoặc không còn khả dụng");
                }
                lockedAssets.add(a);
            }
        }

        PostVisibility visibility = request.getVisibility() != null ? request.getVisibility() : PostVisibility.PUBLIC;

        Post post = Post.builder()
                .author(author)
                .itinerary(itinerary)
                .content(request.getContent() != null ? request.getContent().trim() : "")
                .visibility(visibility)
                .status(PostStatus.PENDING)
                .likeCount(0)
                .commentCount(0)
                .build();

        post = postRepository.save(post);

        List<String> mediaUrls = new ArrayList<>();
        List<Long> mediaAssetIds = new ArrayList<>();

        for (int i = 0; i < lockedAssets.size(); i++) {
            MediaAsset asset = lockedAssets.get(i);
            asset.setStatus(MediaAssetStatus.ATTACHED);
            asset.setUpdatedAt(LocalDateTime.now());
            mediaAssetRepository.save(asset);

            PostMedia pm = PostMedia.builder()
                    .post(post)
                    .mediaAsset(asset)
                    .displayOrder(i)
                    .build();
            postMediaRepository.save(pm);

            mediaUrls.add(asset.getSecureUrl());
            mediaAssetIds.add(asset.getMediaAssetId());
        }

        return toPostResponse(post, mediaUrls, mediaAssetIds, false, author.getUserId());
    }

    @Override
    @Transactional
    public PostResponse updatePost(Long postId, UpdatePostRequest request, String authorUsername) {
        User author = getActiveUser(authorUsername);
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        if (!post.getAuthor().getUserId().equals(author.getUserId())) {
            throw new ForbiddenException("Bạn không có quyền chỉnh sửa bài viết này");
        }
        if (post.getStatus() != PostStatus.ACTIVE
                && post.getStatus() != PostStatus.PENDING
                && post.getStatus() != PostStatus.REJECTED) {
            throw new ResourceNotFoundException("Bài viết không tồn tại hoặc đã bị xóa");
        }
        // Any owner edit must return the post to moderation before it can be public again.
        post.setStatus(PostStatus.PENDING);
        post.setModeratedAt(null);
        post.setModeratedBy(null);
        post.setModerationReason(null);

        if (request.getContent() != null) {
            post.setContent(request.getContent().trim());
        }
        if (request.getVisibility() != null) {
            post.setVisibility(request.getVisibility());
        }

        // Itinerary attachment updates
        if (Boolean.TRUE.equals(request.getDetachItinerary()) || (request.getItineraryId() != null && request.getItineraryId() <= 0)) {
            post.setItinerary(null);
        } else if (request.getItineraryId() != null) {
            Itinerary itinerary = itineraryRepository.findById(request.getItineraryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch trình"));
            if (itinerary.getDeletedAt() != null || itinerary.getVisibility() != Visibility.PUBLIC
                    || itinerary.getStatus() != ItineraryStatus.ACTIVE
                    || itinerary.getUser() == null
                    || itinerary.getUser().getStatus() != UserStatus.ACTIVE) {
                throw new BadRequestException("Chỉ được đính kèm lịch trình công khai và đang hoạt động");
            }
            post.setItinerary(itinerary);
        }

        // Media assets update
        List<PostMedia> currentPostMedia = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        Map<Long, PostMedia> currentPmMap = currentPostMedia.stream()
                .collect(Collectors.toMap(pm -> pm.getMediaAsset().getMediaAssetId(), pm -> pm));
        Set<Long> currentAssetIds = currentPmMap.keySet();

        if (request.getMediaAssetIds() != null) {
            List<Long> newAssetIds = request.getMediaAssetIds();
            Set<Long> uniqueIds = new HashSet<>(newAssetIds);
            if (uniqueIds.size() != newAssetIds.size()) {
                throw new BadRequestException("Danh sách ảnh chứa định danh trùng lặp");
            }
            if (newAssetIds.size() > 5) {
                throw new BadRequestException("Vượt quá giới hạn tối đa 5 ảnh");
            }

            // Identify which assets are newly added
            List<Long> newlyAddedIds = newAssetIds.stream()
                    .filter(id -> !currentAssetIds.contains(id))
                    .sorted()
                    .toList();

            Map<Long, MediaAsset> newAssetsMap = new HashMap<>();
            if (!newlyAddedIds.isEmpty()) {
                List<MediaAsset> found = mediaAssetRepository.findByIdsForUpdate(newlyAddedIds);
                if (found.size() != newlyAddedIds.size()) {
                    throw new ResourceNotFoundException("Tệp phương tiện không tồn tại");
                }
                for (MediaAsset a : found) {
                    if (!a.getUploadedBy().getUserId().equals(author.getUserId())) {
                        throw new ResourceNotFoundException("Tệp phương tiện không tồn tại hoặc bạn không có quyền truy cập");
                    }
                    if (a.getStatus() == MediaAssetStatus.ATTACHED) {
                        throw new ConflictException("Tệp phương tiện đã được sử dụng trong bài viết khác");
                    }
                    if (a.getStatus() == MediaAssetStatus.DELETING || a.getStatus() == MediaAssetStatus.DELETED) {
                        throw new ConflictException("Tệp phương tiện đang được xóa hoặc không còn khả dụng");
                    }
                    newAssetsMap.put(a.getMediaAssetId(), a);
                }
            }

            // Free and delete removed assets
            for (PostMedia pm : currentPostMedia) {
                Long assetId = pm.getMediaAsset().getMediaAssetId();
                if (!uniqueIds.contains(assetId)) {
                    MediaAsset removedAsset = pm.getMediaAsset();
                    if (removedAsset != null) {
                        removedAsset.setStatus(MediaAssetStatus.UNATTACHED);
                        removedAsset.setUpdatedAt(LocalDateTime.now());
                        mediaAssetRepository.save(removedAsset);
                    }
                    postMediaRepository.delete(pm);
                }
            }

            // Update existing or insert new mappings in requested order
            for (int i = 0; i < newAssetIds.size(); i++) {
                Long id = newAssetIds.get(i);
                PostMedia existingPm = currentPmMap.get(id);
                if (existingPm != null) {
                    if (!Integer.valueOf(i).equals(existingPm.getDisplayOrder())) {
                        existingPm.setDisplayOrder(i);
                        postMediaRepository.save(existingPm);
                    }
                } else {
                    MediaAsset newAsset = newAssetsMap.get(id);
                    if (newAsset != null) {
                        newAsset.setStatus(MediaAssetStatus.ATTACHED);
                        newAsset.setUpdatedAt(LocalDateTime.now());
                        mediaAssetRepository.save(newAsset);

                        PostMedia newPm = PostMedia.builder()
                                .post(post)
                                .mediaAsset(newAsset)
                                .displayOrder(i)
                                .build();
                        postMediaRepository.save(newPm);
                    }
                }
            }
        }

        // Validate overall post validity
        List<PostMedia> finalPostMedia = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        boolean hasContent = post.getContent() != null && !post.getContent().trim().isEmpty();
        boolean hasMedia = !finalPostMedia.isEmpty();
        boolean hasItinerary = post.getItinerary() != null;
        if (!hasContent && !hasMedia && !hasItinerary) {
            throw new BadRequestException("Bài viết phải có ít nhất nội dung văn bản, ảnh hoặc lịch trình");
        }

        post.setUpdatedAt(LocalDateTime.now());
        post = postRepository.save(post);

        List<String> urls = finalPostMedia.stream().map(pm -> pm.getMediaAsset().getSecureUrl()).toList();
        List<Long> assetIds = finalPostMedia.stream().map(pm -> pm.getMediaAsset().getMediaAssetId()).toList();
        boolean liked = postLikeRepository.existsByPost_PostIdAndUser_UserId(postId, author.getUserId());

        return toPostResponse(post, urls, assetIds, liked, author.getUserId());
    }

    @Override
    @Transactional
    public void deletePost(Long postId, String actorUsername) {
        User actor = getActiveUser(actorUsername);
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        boolean isAuthor = post.getAuthor().getUserId().equals(actor.getUserId());
        boolean isAdmin = actor.getRole() == Role.ADMIN;
        if (!isAuthor && !isAdmin) {
            throw new ForbiddenException("Bạn không có quyền xóa bài viết này");
        }

        // Soft delete: keep attached media to allow restoration
        post.setStatus(PostStatus.DELETED);
        post.setDeletedAt(LocalDateTime.now());
        postRepository.save(post);
    }

    @Override
    @Transactional
    public void likePost(Long postId, String actorUsername) {
        User actor = getActiveUser(actorUsername);
        postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
        Post post = getAuthorizedPost(postId, actor);

        if (!postLikeRepository.existsByPost_PostIdAndUser_UserId(postId, actor.getUserId())) {
            PostLike like = PostLike.builder()
                    .post(post)
                    .user(actor)
                    .build();
            postLikeRepository.save(like);
            postRepository.incrementLikeCount(postId);
            if (socialNotifications != null) socialNotifications.postLiked(post, actor);
        }
    }

    @Override
    @Transactional
    public void unlikePost(Long postId, String actorUsername) {
        User actor = getActiveUser(actorUsername);
        postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
        Post post = getAuthorizedPost(postId, actor);

        if (postLikeRepository.existsByPost_PostIdAndUser_UserId(postId, actor.getUserId())) {
            postLikeRepository.deleteByPost_PostIdAndUser_UserId(postId, actor.getUserId());
            postRepository.decrementLikeCount(postId);
            if (socialNotifications != null) socialNotifications.postUnliked(post, actor);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostCommentResponse> getComments(Long postId, int page, int size, String viewerUsername) {
        User viewer = resolveOptionalUser(viewerUsername);
        getAuthorizedPost(postId, viewer);

        Pageable pageable = commentPageable(page, size);
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
        Long objectId = post.getContentObject().getObjectId();
        Page<Comment> commentsPage = commentRepository.pageActiveByObject(objectId, CommentStatus.ACTIVE, pageable);
        List<Integer> rootIds = commentsPage.getContent().stream()
                .filter(comment -> comment.getParentComment() == null)
                .map(Comment::getCommentId)
                .toList();
        Map<Integer, Integer> replyCounts = countRepliesByRootIds(rootIds);
        Integer viewerId = viewer == null ? null : viewer.getUserId();
        List<PostCommentResponse> content = commentsPage.getContent().stream()
                .map(comment -> toPostCommentResponse(comment, postId, viewerId,
                        comment.getParentComment() == null
                                ? replyCounts.getOrDefault(comment.getCommentId(), 0)
                                : 0))
                .toList();
        return toPageResponse(commentsPage, content);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostCommentResponse> getCommentRoots(Long postId, int page, int size, String viewerUsername) {
        User viewer = resolveOptionalUser(viewerUsername);
        getAuthorizedPost(postId, viewer);

        Pageable pageable = commentPageable(page, size);
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
        Long objectId = post.getContentObject().getObjectId();
        Page<Comment> commentsPage = commentRepository.pageVisibleRoots(
                objectId, CommentStatus.ACTIVE, CommentStatus.DELETED, pageable);
        List<Integer> rootIds = commentsPage.getContent().stream().map(Comment::getCommentId).toList();
        Map<Integer, Integer> replyCounts = countRepliesByRootIds(rootIds);
        Integer viewerId = viewer == null ? null : viewer.getUserId();
        List<PostCommentResponse> content = commentsPage.getContent().stream()
                .map(comment -> toPostCommentResponse(comment, postId, viewerId,
                        replyCounts.getOrDefault(comment.getCommentId(), 0)))
                .toList();

        return toPageResponse(commentsPage, content);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostCommentResponse> getCommentReplies(
            Long postId, Long rootCommentId, int page, int size, String viewerUsername) {
        User viewer = resolveOptionalUser(viewerUsername);
        getAuthorizedPost(postId, viewer);
        Pageable pageable = commentPageable(page, size);

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
        Integer rootId = Math.toIntExact(rootCommentId);
        Comment root = commentRepository.findById(rootId)
                .filter(comment -> comment.getContentObject().getObjectId().equals(post.getContentObject().getObjectId())
                        && comment.getParentComment() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy luồng bình luận"));

        Page<Comment> replies = commentRepository.pageThreadReplies(post.getContentObject().getObjectId(),
                rootId, CommentStatus.ACTIVE, CommentStatus.DELETED, pageable);
        if (root.getStatus() != CommentStatus.ACTIVE && replies.getTotalElements() == 0) {
            throw new ResourceNotFoundException("Không tìm thấy luồng bình luận");
        }

        Integer viewerId = viewer == null ? null : viewer.getUserId();
        List<PostCommentResponse> content = replies.getContent().stream()
                .map(comment -> toPostCommentResponse(comment, postId, viewerId, 0))
                .toList();
        return toPageResponse(replies, content);
    }

    private Pageable commentPageable(int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        return PageRequest.of(page, Math.min(size, 50));
    }

    private Map<Integer, Integer> countRepliesByRootIds(List<Integer> rootIds) {
        if (rootIds.isEmpty()) return Collections.emptyMap();
        return commentRepository.countActiveRepliesByRootIds(rootIds, CommentStatus.ACTIVE).stream()
                .collect(Collectors.toMap(row -> (Integer) row[0], row -> ((Number) row[1]).intValue()));
    }

    private PostCommentResponse toPostCommentResponse(Comment comment, Long postId,
            Integer viewerId, int replyCount) {
        User author = comment.getUser();
        PostAuthorResponse authorResponse = toPostAuthorResponse(author);
        Comment parent = comment.getParentComment();
        boolean deleted = comment.getStatus() == CommentStatus.DELETED;
        Long rootCommentId = comment.getRootComment() == null
                ? (parent == null ? null : Long.valueOf(parent.getCommentId()))
                : Long.valueOf(comment.getRootComment().getCommentId());
        return PostCommentResponse.builder()
                .commentId(comment.getCommentId().longValue())
                .postId(postId)
                .content(deleted ? "Bình luận đã bị xóa" : comment.getContent())
                .author(authorResponse)
                .isOwner(viewerId != null && viewerId.equals(author.getUserId()))
                .parentCommentId(parent == null ? null : parent.getCommentId().longValue())
                .rootCommentId(rootCommentId)
                .replyToUser(parent == null ? null : toPostAuthorResponse(parent.getUser()))
                .replyCount(replyCount)
                .deleted(deleted)
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }

    private PostAuthorResponse toPostAuthorResponse(User user) {
        return PostAuthorResponse.builder()
                .userId(user.getUserId())
                .handle(user.getHandle())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .avatar(user.getAvatar())
                .build();
    }

    private PageResponse<PostCommentResponse> toPageResponse(
            Page<Comment> page, List<PostCommentResponse> content) {
        return PageResponse.<PostCommentResponse>builder()
                .content(content)
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Override
    @Transactional
    public PostCommentResponse addComment(Long postId, CreatePostCommentRequest request, String authorUsername) {
        User author = getActiveUser(authorUsername);
        Post post = getAuthorizedPost(postId, author);

        Comment parentComment = null;
        Comment rootComment = null;
        PostAuthorResponse replyToUser = null;

        if (request.getParentCommentId() != null) {
            parentComment = commentRepository.findById(Math.toIntExact(request.getParentCommentId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Bình luận gốc không tồn tại"));
            if (!parentComment.getContentObject().getObjectId().equals(post.getContentObject().getObjectId())) {
                throw new BadRequestException("Bình luận gốc không thuộc bài viết này");
            }
            if (parentComment.getStatus() != CommentStatus.ACTIVE) {
                throw new BadRequestException("Không thể trả lời bình luận đã bị xóa hoặc ẩn");
            }

            rootComment = parentComment.getRootComment() == null ? parentComment : parentComment.getRootComment();

            User pu = parentComment.getUser();
            replyToUser = PostAuthorResponse.builder()
                    .userId(pu.getUserId())
                    .handle(pu.getHandle())
                    .username(pu.getUsername())
                    .fullName(pu.getFullName())
                    .avatar(pu.getAvatar())
                    .build();
        }

        Comment comment = Comment.builder()
                .contentObject(post.getContentObject())
                .user(author)
                .parentComment(parentComment)
                .rootComment(rootComment)
                .content(request.getContent().trim())
                .status(CommentStatus.ACTIVE)
                .build();

        comment = commentRepository.save(comment);
        postRepository.incrementCommentCount(postId);
        if (socialNotifications != null) socialNotifications.postComment(comment);

        PostAuthorResponse authorResponse = PostAuthorResponse.builder()
                .userId(author.getUserId())
                .handle(author.getHandle())
                .username(author.getUsername())
                .fullName(author.getFullName())
                .avatar(author.getAvatar())
                .build();

        return PostCommentResponse.builder()
                .commentId(comment.getCommentId().longValue())
                .postId(postId)
                .content(comment.getContent())
                .author(authorResponse)
                .isOwner(true)
                .parentCommentId(parentComment != null ? parentComment.getCommentId().longValue() : null)
                .rootCommentId(rootComment != null ? rootComment.getCommentId().longValue() : null)
                .replyToUser(replyToUser)
                .replyCount(0)
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional
    public PostCommentResponse updateComment(Long postId, Long commentId, UpdatePostCommentRequest request, String authorUsername) {
        User author = getActiveUser(authorUsername);
        Post post = getAuthorizedPost(postId, author);

        Comment comment = commentRepository.findById(Math.toIntExact(commentId))
                .orElseThrow(() -> new ResourceNotFoundException("Bình luận không tồn tại"));

        if (!comment.getContentObject().getObjectId().equals(post.getContentObject().getObjectId())) {
            throw new ResourceNotFoundException("Bình luận không thuộc bài viết này");
        }

        if (!comment.getUser().getUserId().equals(author.getUserId())) {
            throw new ForbiddenException("Bạn không có quyền chỉnh sửa bình luận này");
        }
        if (comment.getStatus() != CommentStatus.ACTIVE) {
            throw new ResourceNotFoundException("Bình luận không tồn tại hoặc đã bị xóa");
        }

        comment.setContent(request.getContent().trim());
        comment.setUpdatedAt(LocalDateTime.now());
        comment = commentRepository.save(comment);

        PostAuthorResponse authorResponse = PostAuthorResponse.builder()
                .userId(author.getUserId())
                .handle(author.getHandle())
                .username(author.getUsername())
                .fullName(author.getFullName())
                .avatar(author.getAvatar())
                .build();

        return PostCommentResponse.builder()
                .commentId(comment.getCommentId().longValue())
                .postId(postId)
                .content(comment.getContent())
                .author(authorResponse)
                .isOwner(true)
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional
    public void deleteComment(Long postId, Long commentId, String actorUsername) {
        User actor = getActiveUser(actorUsername);
        Post post = getAuthorizedPost(postId, actor);

        Comment comment = commentRepository.findById(Math.toIntExact(commentId))
                .orElseThrow(() -> new ResourceNotFoundException("Bình luận không tồn tại"));

        if (!comment.getContentObject().getObjectId().equals(post.getContentObject().getObjectId())) {
            throw new ResourceNotFoundException("Bình luận không thuộc bài viết này");
        }

        boolean isCommentAuthor = comment.getUser().getUserId().equals(actor.getUserId());
        boolean isPostAuthor = post.getAuthor().getUserId().equals(actor.getUserId());
        boolean isAdmin = actor.getRole() == Role.ADMIN;

        if (!isCommentAuthor && !isPostAuthor && !isAdmin) {
            throw new ForbiddenException("Bạn không có quyền xóa bình luận này");
        }

        if (comment.getStatus() != CommentStatus.ACTIVE) return;
        comment.setStatus(CommentStatus.DELETED);
        comment.setUpdatedAt(LocalDateTime.now());
        commentRepository.save(comment);
        postRepository.decrementCommentCount(postId);
    }

    @Override
    @Transactional
    public PostReportResponse reportPost(Long postId, CreatePostReportRequest request, String reporterUsername) {
        User reporter = getActiveUser(reporterUsername);
        Post post = getAuthorizedPost(postId, reporter);

        if (post.getAuthor().getUserId().equals(reporter.getUserId())) {
            throw new BadRequestException("Bạn không thể tự báo cáo bài viết của chính mình");
        }

        PostReport report = PostReport.builder()
                .post(post)
                .reporter(reporter)
                .reason(request.getReason().trim())
                .details(request.getDetails() != null ? request.getDetails().trim() : null)
                .status(ReportStatus.PENDING)
                .build();

        report = postReportRepository.save(report);

        PostAuthorResponse reporterResponse = PostAuthorResponse.builder()
                .userId(reporter.getUserId())
                .handle(reporter.getHandle())
                .username(reporter.getUsername())
                .fullName(reporter.getFullName())
                .avatar(reporter.getAvatar())
                .build();

        return PostReportResponse.builder()
                .reportId(report.getReportId())
                .postId(postId)
                .reporter(reporterResponse)
                .reason(report.getReason())
                .details(report.getDetails())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .build();
    }

    // ==================== ADMIN MODERATION ====================

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostResponse> getAdminPosts(PostStatus status, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, 50), Sort.by(Sort.Direction.DESC, "createdAt", "postId"));
        Page<Post> postsPage = status != null ? postRepository.findByStatus(status, pageable) : postRepository.findAll(pageable);

        List<Post> posts = postsPage.getContent();
        if (posts.isEmpty()) {
            return PageResponse.from(postsPage.map(p -> null));
        }

        List<Long> postIds = posts.stream().map(Post::getPostId).toList();
        Map<Long, List<String>> mediaUrlsByPost = new HashMap<>();
        Map<Long, List<Long>> mediaAssetIdsByPost = new HashMap<>();
        List<PostMedia> postMediaList = postMediaRepository.findByPostIdsWithAsset(postIds);
        for (PostMedia pm : postMediaList) {
            Long postId = pm.getPost().getPostId();
            mediaUrlsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getSecureUrl());
            mediaAssetIdsByPost.computeIfAbsent(postId, k -> new ArrayList<>()).add(pm.getMediaAsset().getMediaAssetId());
        }

        Map<Long, Integer> shareCountsByPost = getShareCountsForPosts(postIds);
        List<PostResponse> content = posts.stream().map(post -> {
            List<String> urls = mediaUrlsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            List<Long> assetIds = mediaAssetIdsByPost.getOrDefault(post.getPostId(), Collections.emptyList());
            int shareCount = resolveShareCount(post, shareCountsByPost);
            return toPostResponse(post, urls, assetIds, false, null, shareCount);
        }).toList();

        return PageResponse.<PostResponse>builder()
                .content(content)
                .pageNumber(postsPage.getNumber())
                .pageSize(postsPage.getSize())
                .totalElements(postsPage.getTotalElements())
                .totalPages(postsPage.getTotalPages())
                .last(postsPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PostResponse getAdminPostById(Long postId, String adminUsername) {
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền xem chi tiết bài viết quản trị");
        }

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        List<PostMedia> postMediaList = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        List<String> urls = postMediaList.stream().map(pm -> pm.getMediaAsset().getSecureUrl()).toList();
        List<Long> assetIds = postMediaList.stream().map(pm -> pm.getMediaAsset().getMediaAssetId()).toList();

        return toPostResponse(post, urls, assetIds, false, admin.getUserId());
    }

    @Override
    @Transactional
    public PostResponse moderatePost(Long postId, ModeratePostRequest request, String adminUsername) {
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền kiểm duyệt bài viết");
        }

        Post post = postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        post = applyPostModeration(post, request.getStatus(), request.getModerationReason(), admin);

        List<PostMedia> postMediaList = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        List<String> urls = postMediaList.stream().map(pm -> pm.getMediaAsset().getSecureUrl()).toList();
        List<Long> assetIds = postMediaList.stream().map(pm -> pm.getMediaAsset().getMediaAssetId()).toList();

        return toPostResponse(post, urls, assetIds, false, admin.getUserId());
    }

    @Override
    @Transactional
    public void purgePost(Long postId, String adminUsername) {
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền xóa vĩnh viễn bài viết");
        }

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        if (socialNotifications != null) {
            socialNotifications.postPurged(post, admin);
        }

        // Ordering Invariant (Section 3.7.4):
        // 1. Find attached media assets and set status to DELETING
        List<PostMedia> mediaList = postMediaRepository.findByPost_PostIdOrderByDisplayOrderAsc(postId);
        for (PostMedia pm : mediaList) {
            MediaAsset asset = pm.getMediaAsset();
            asset.setStatus(MediaAssetStatus.DELETING);
            asset.setUpdatedAt(LocalDateTime.now());
            mediaAssetRepository.save(asset);
        }

        // 2. Delete relations
        postLikeRepository.deleteByPost_PostId(postId);
        commentRepository.deleteByContentObject_ObjectId(post.getContentObject().getObjectId());
        postMediaRepository.deleteByPost_PostId(postId);

        // 3. Delete post
        postRepository.delete(post);
        logger.info("Admin {} hard-purged post id={}, marked {} media assets as DELETING", admin.getUsername(), postId, mediaList.size());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PostReportResponse> getAdminReports(ReportStatus status, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, 50), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PostReport> reportsPage = status != null ? postReportRepository.findByStatus(status, pageable) : postReportRepository.findAll(pageable);

        List<PostReportResponse> content = reportsPage.getContent().stream().map(r -> {
            PostAuthorResponse reporter = PostAuthorResponse.builder()
                    .userId(r.getReporter().getUserId())
                    .handle(r.getReporter().getHandle())
                    .username(r.getReporter().getUsername())
                    .fullName(r.getReporter().getFullName())
                    .avatar(r.getReporter().getAvatar())
                    .build();

            PostAuthorResponse resolver = null;
            if (r.getResolvedBy() != null) {
                resolver = PostAuthorResponse.builder()
                        .userId(r.getResolvedBy().getUserId())
                        .handle(r.getResolvedBy().getHandle())
                        .username(r.getResolvedBy().getUsername())
                        .fullName(r.getResolvedBy().getFullName())
                        .avatar(r.getResolvedBy().getAvatar())
                        .build();
            }

            return PostReportResponse.builder()
                    .reportId(r.getReportId())
                    .postId(r.getPost().getPostId())
                    .reporter(reporter)
                    .reason(r.getReason())
                    .details(r.getDetails())
                    .status(r.getStatus())
                    .createdAt(r.getCreatedAt())
                    .resolvedAt(r.getResolvedAt())
                    .resolvedBy(resolver)
                    .build();
        }).toList();

        return PageResponse.<PostReportResponse>builder()
                .content(content)
                .pageNumber(reportsPage.getNumber())
                .pageSize(reportsPage.getSize())
                .totalElements(reportsPage.getTotalElements())
                .totalPages(reportsPage.getTotalPages())
                .last(reportsPage.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PostReportResponse getAdminReportById(Long reportId, String adminUsername) {
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền xem chi tiết báo cáo");
        }

        PostReport report = postReportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Báo cáo không tồn tại"));

        PostAuthorResponse reporter = PostAuthorResponse.builder()
                .userId(report.getReporter().getUserId())
                .handle(report.getReporter().getHandle())
                .username(report.getReporter().getUsername())
                .fullName(report.getReporter().getFullName())
                .avatar(report.getReporter().getAvatar())
                .build();

        PostAuthorResponse resolver = null;
        if (report.getResolvedBy() != null) {
            resolver = PostAuthorResponse.builder()
                    .userId(report.getResolvedBy().getUserId())
                    .handle(report.getResolvedBy().getHandle())
                    .username(report.getResolvedBy().getUsername())
                    .fullName(report.getResolvedBy().getFullName())
                    .avatar(report.getResolvedBy().getAvatar())
                    .build();
        }

        return PostReportResponse.builder()
                .reportId(report.getReportId())
                .postId(report.getPost().getPostId())
                .reporter(reporter)
                .reason(report.getReason())
                .details(report.getDetails())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .resolvedAt(report.getResolvedAt())
                .resolvedBy(resolver)
                .build();
    }

    @Override
    @Transactional
    public PostReportResponse resolveReport(Long reportId, ReportStatus resolution, String adminUsername) {
        return resolveReport(reportId, resolution, null, adminUsername);
    }

    @Override
    @Transactional
    public PostReportResponse resolveReport(Long reportId, ReportStatus resolution,
            String moderationReason, String adminUsername) {
        if (resolution != ReportStatus.RESOLVED && resolution != ReportStatus.DISMISSED) {
            throw new BadRequestException("Trạng thái xử lý phải là RESOLVED hoặc DISMISSED.");
        }
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền xử lý báo cáo");
        }

        PostReport report = postReportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Báo cáo không tồn tại"));

        if (report.getStatus() != ReportStatus.PENDING) {
            throw new BadRequestException("Báo cáo này đã được xử lý.");
        }

        ReportAuditSnapshot reportBefore = ReportAuditSnapshot.from(report);
        if (resolution == ReportStatus.RESOLVED) {
            Post post = postRepository.findByIdForUpdate(report.getPost().getPostId())
                    .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));
            applyPostModeration(post, PostStatus.HIDDEN, moderationReason, admin);
        }

        report.setStatus(resolution);
        report.setResolvedAt(LocalDateTime.now());
        report.setResolvedBy(admin);
        report = postReportRepository.save(report);
        logStrictAudit(AuditActionType.REPORT_RESOLVE, AuditTargetType.POST_REPORT,
                report.getReportId().toString(), moderationReason != null && !moderationReason.isBlank()
                        ? moderationReason.trim() : report.getReason(),
                reportBefore, ReportAuditSnapshot.from(report), admin);
        if (socialNotifications != null) {
            socialNotifications.reportResolved(report, admin);
        }

        PostAuthorResponse reporter = PostAuthorResponse.builder()
                .userId(report.getReporter().getUserId())
                .handle(report.getReporter().getHandle())
                .username(report.getReporter().getUsername())
                .fullName(report.getReporter().getFullName())
                .avatar(report.getReporter().getAvatar())
                .build();

        PostAuthorResponse resolver = PostAuthorResponse.builder()
                .userId(admin.getUserId())
                .handle(admin.getHandle())
                .username(admin.getUsername())
                .fullName(admin.getFullName())
                .avatar(admin.getAvatar())
                .build();

        return PostReportResponse.builder()
                .reportId(report.getReportId())
                .postId(report.getPost().getPostId())
                .reporter(reporter)
                .reason(report.getReason())
                .details(report.getDetails())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .resolvedAt(report.getResolvedAt())
                .resolvedBy(resolver)
                .build();
    }

    private Post applyPostModeration(Post post, PostStatus targetStatus, String reason, User admin) {
        PostStatus previousStatus = post.getStatus();
        if (previousStatus == targetStatus) {
            return post;
        }

        PostAuditSnapshot before = PostAuditSnapshot.from(post);
        String normalizedReason = reason != null && !reason.isBlank() ? reason.trim() : null;
        post.setStatus(targetStatus);
        post.setModeratedAt(LocalDateTime.now());
        post.setModeratedBy(admin);
        post.setModerationReason(normalizedReason);
        post = postRepository.save(post);

        logStrictAudit(AuditActionType.POST_MODERATE, AuditTargetType.POST,
                post.getPostId().toString(), normalizedReason, before, PostAuditSnapshot.from(post), admin);
        if (socialNotifications != null) {
            socialNotifications.postModerationTransition(
                    post, admin, previousStatus, targetStatus, normalizedReason);
        }
        return post;
    }

    private void logStrictAudit(AuditActionType action, AuditTargetType targetType, String targetId,
            String reason, Object beforeSnapshot, Object afterSnapshot, User admin) {
        if (auditLogService == null) {
            return;
        }
        auditLogService.logStrictAction(AuditCommand.builder()
                .actionType(action)
                .targetType(targetType)
                .targetId(targetId)
                .reason(reason)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .expectedActorUsername(admin.getUsername())
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MediaAssetResponse> getAdminMediaAssets(MediaAssetStatus status, boolean deadLetterOnly, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Thông tin phân trang không hợp lệ");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, 50), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<MediaAsset> pageResult;
        if (deadLetterOnly) {
            pageResult = mediaAssetRepository.findByDeadLetteredAtIsNotNull(pageable);
        } else if (status != null) {
            pageResult = mediaAssetRepository.findByStatus(status, pageable);
        } else {
            pageResult = mediaAssetRepository.findAll(pageable);
        }

        List<MediaAssetResponse> content = pageResult.getContent().stream().map(a -> MediaAssetResponse.builder()
                .mediaAssetId(a.getMediaAssetId())
                .uploadedByUserId(a.getUploadedBy().getUserId())
                .uploadedByUsername(a.getUploadedBy().getUsername())
                .cloudinaryPublicId(a.getCloudinaryPublicId())
                .secureUrl(a.getSecureUrl())
                .mediaType(a.getMediaType())
                .status(a.getStatus())
                .claimToken(a.getClaimToken())
                .lockedAt(a.getLockedAt())
                .lockedBy(a.getLockedBy())
                .retryCount(a.getRetryCount())
                .nextRetryAt(a.getNextRetryAt())
                .deadLetteredAt(a.getDeadLetteredAt())
                .lastError(a.getLastError())
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt())
                .build()).toList();

        return PageResponse.<MediaAssetResponse>builder()
                .content(content)
                .pageNumber(pageResult.getNumber())
                .pageSize(pageResult.getSize())
                .totalElements(pageResult.getTotalElements())
                .totalPages(pageResult.getTotalPages())
                .last(pageResult.isLast())
                .build();
    }

    @Override
    @Transactional
    public void retryMediaAsset(Long mediaAssetId, String adminUsername) {
        User admin = getActiveUser(adminUsername);
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Chỉ quản trị viên mới có quyền kích hoạt retry media");
        }

        MediaAsset asset = mediaAssetRepository.findByIdsForUpdate(List.of(mediaAssetId)).stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Tệp phương tiện không tồn tại"));
        if (asset.getStatus() != MediaAssetStatus.DELETING) {
            throw new ConflictException("Chỉ có thể thử lại xóa media đang ở trạng thái DELETING");
        }

        asset.setDeadLetteredAt(null);
        asset.setRetryCount(0);
        asset.setNextRetryAt(LocalDateTime.now());
        asset.setLastError(null);
        asset.setClaimToken(null);
        asset.setLockedAt(null);
        asset.setLockedBy(null);
        asset.setUpdatedAt(LocalDateTime.now());
        mediaAssetRepository.save(asset);
        logger.info("Admin {} reset retry on media asset id={}", admin.getUsername(), mediaAssetId);
    }

    // ==================== HELPER METHODS ====================

    private User getActiveUser(String username) {
        if (username == null || username.isBlank()) {
            throw new UnauthorizedException("Bạn cần đăng nhập");
        }
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedException("Phiên đăng nhập không hợp lệ"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Tài khoản của bạn đang tạm khóa hoặc chưa được kích hoạt");
        }
        return user;
    }

    private User resolveOptionalUser(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return userRepository.findByUsername(username).orElse(null);
    }

    private Post getAuthorizedPost(Long postId, User viewer) {
        Post post = postRepository.findByIdWithDetails(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Bài viết không tồn tại"));

        if (post.getStatus() != PostStatus.ACTIVE) {
            throw new ResourceNotFoundException("Bài viết không tồn tại");
        }
        if (post.getAuthor().getStatus() != UserStatus.ACTIVE) {
            throw new ResourceNotFoundException("Bài viết không tồn tại");
        }
        if (viewer != null && blockAccess != null
                && blockAccess.isBlockedBetween(viewer.getUserId(), post.getAuthor().getUserId())) {
            throw new ResourceNotFoundException("Bài viết không tồn tại");
        }

        if (post.getVisibility() == PostVisibility.PRIVATE) {
            if (viewer == null || !viewer.getUserId().equals(post.getAuthor().getUserId())) {
                throw new ResourceNotFoundException("Bài viết không tồn tại");
            }
        } else if (post.getVisibility() == PostVisibility.FRIENDS) {
            if (viewer == null) {
                throw new ForbiddenException("Bài viết này chỉ dành cho bạn bè");
            }
            if (!viewer.getUserId().equals(post.getAuthor().getUserId())) {
                Integer lowId = Math.min(viewer.getUserId(), post.getAuthor().getUserId());
                Integer highId = Math.max(viewer.getUserId(), post.getAuthor().getUserId());
                boolean isFriend = friendshipRepository.findByUserLow_UserIdAndUserHigh_UserId(lowId, highId)
                        .map(f -> f.getStatus() == FriendshipStatus.ACCEPTED).orElse(false);
                if (!isFriend) {
                    throw new ForbiddenException("Bài viết này chỉ dành cho bạn bè");
                }
            }
        }
        return post;
    }

    private PostResponse toPostResponse(Post post, List<String> mediaUrls, List<Long> mediaAssetIds, boolean isLikedByMe, Integer viewerUserId) {
        return toPostResponse(post, mediaUrls, mediaAssetIds, isLikedByMe, viewerUserId, null);
    }

    private PostResponse toPostResponse(Post post, List<String> mediaUrls, List<Long> mediaAssetIds, boolean isLikedByMe, Integer viewerUserId, Integer explicitShareCount) {
        PostAuthorResponse authorResponse = PostAuthorResponse.builder()
                .userId(post.getAuthor().getUserId())
                .handle(post.getAuthor().getHandle())
                .username(post.getAuthor().getUsername())
                .fullName(post.getAuthor().getFullName())
                .avatar(post.getAuthor().getAvatar())
                .build();

        PostItineraryAttachmentResult itineraryResult = resolveItineraryAttachment(post.getItinerary());
        boolean isOwner = viewerUserId != null && viewerUserId.equals(post.getAuthor().getUserId());

        int shareCount = explicitShareCount != null ? explicitShareCount : resolveShareCount(post, null);

        return PostResponse.builder()
                .postId(post.getPostId())
                .content(post.getContent())
                .author(authorResponse)
                .mediaUrls(mediaUrls != null ? mediaUrls : Collections.emptyList())
                .mediaAssetIds(mediaAssetIds != null ? mediaAssetIds : Collections.emptyList())
                .itinerary(itineraryResult.response())
                .itineraryUnavailable(itineraryResult.unavailable())
                .itineraryUnavailableReason(itineraryResult.unavailableReason())
                .visibility(post.getVisibility())
                .status(post.getStatus())
                .likeCount(post.getLikeCount() != null ? post.getLikeCount() : 0)
                .commentCount(post.getCommentCount() != null ? post.getCommentCount() : 0)
                .shareCount(shareCount)
                .isLikedByMe(isLikedByMe)
                .isOwner(isOwner)
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .moderatedAt(post.getModeratedAt())
                .moderationReason(post.getModerationReason())
                .build();
    }

    private PostItineraryAttachmentResult resolveItineraryAttachment(Itinerary itinerary) {
        if (itinerary == null) {
            return new PostItineraryAttachmentResult(null, false, null);
        }

        // Section 6.1 Independent Identity Principle & Privacy Check
        if (itinerary.getVisibility() == Visibility.PUBLIC
                && itinerary.getDeletedAt() == null
                && itinerary.getStatus() == ItineraryStatus.ACTIVE
                && itinerary.getUser() != null
                && itinerary.getUser().getStatus() == UserStatus.ACTIVE) {

            User owner = itinerary.getUser();
            PostAuthorResponse ownerResponse = PostAuthorResponse.builder()
                    .userId(owner.getUserId())
                    .handle(owner.getHandle())
                    .username(owner.getUsername())
                    .fullName(owner.getFullName())
                    .avatar(owner.getAvatar())
                    .build();

            PostItineraryAttachmentResponse dto = PostItineraryAttachmentResponse.builder()
                    .itineraryId(itinerary.getItineraryId())
                    .title(itinerary.getTitle())
                    .coverImage(itinerary.getCoverImage())
                    .totalDays(itinerary.getTotalDays())
                    .budget(itinerary.getBudget())
                    .location(itinerary.getLocation())
                    .averageRating(null)
                    .owner(ownerResponse)
                    .build();

            return new PostItineraryAttachmentResult(dto, false, null);
        } else {
            logger.info("Attached itinerary id={} is unavailable to public viewers (visibility={}, status={}, ownerStatus={})",
                    itinerary.getItineraryId(),
                    itinerary.getVisibility(),
                    itinerary.getStatus(),
                    itinerary.getUser() != null ? itinerary.getUser().getStatus() : "null");
            // Section 6.2 Generic Reason Code: Airtight privacy, zero metadata leaked
            return new PostItineraryAttachmentResult(null, true, "UNAVAILABLE");
        }
    }

    private record PostItineraryAttachmentResult(
            PostItineraryAttachmentResponse response,
            boolean unavailable,
            String unavailableReason) {
    }
}

