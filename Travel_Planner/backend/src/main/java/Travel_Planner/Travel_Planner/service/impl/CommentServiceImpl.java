package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.dto.request.CreateCommentRequest;
import Travel_Planner.Travel_Planner.dto.response.CommentResponse;
import Travel_Planner.Travel_Planner.dto.response.CreatorSummaryResponse;
import Travel_Planner.Travel_Planner.dto.response.PageResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.service.CommentService;
import Travel_Planner.Travel_Planner.service.FriendshipService;
import Travel_Planner.Travel_Planner.service.SocialNotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class CommentServiceImpl implements CommentService {
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final CommentRepository comments;
    private final ItineraryRepository itineraries;
    private final ActivityRepository activities;
    private final UserRepository users;
    private final FriendshipService friendshipService;
    private final SocialNotificationService socialNotifications;

    @Autowired
    public CommentServiceImpl(CommentRepository comments, ItineraryRepository itineraries,
                              ActivityRepository activities, UserRepository users, FriendshipService friendshipService,
                              SocialNotificationService socialNotifications) {
        this.comments = comments;
        this.itineraries = itineraries;
        this.activities = activities;
        this.users = users;
        this.friendshipService = friendshipService;
        this.socialNotifications = socialNotifications;
    }

    public CommentServiceImpl(CommentRepository comments, ItineraryRepository itineraries,
                              ActivityRepository activities, UserRepository users, FriendshipService friendshipService) {
        this(comments, itineraries, activities, users, friendshipService, null);
    }

    public CommentServiceImpl(CommentRepository comments, ItineraryRepository itineraries,
                              ActivityRepository activities, UserRepository users) {
        this(comments, itineraries, activities, users, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getComments(Integer itineraryId, int page, int size) {
        return getComments(itineraryId, page, size, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getComments(Integer itineraryId, int page, int size, String viewerUsername) {
        Itinerary itinerary = requireVisibleItinerary(requirePublicItinerary(itineraryId), viewerUsername);
        return toRootPage(comments.pageVisibleRoots(itinerary.getContentObject().getObjectId(),
                CommentStatus.ACTIVE, CommentStatus.DELETED, pageRequest(page, size, Sort.Direction.DESC)));
    }

    @Override
    @Transactional
    public CommentResponse createComment(Integer itineraryId, CreateCommentRequest request, String username) {
        Itinerary itinerary = requireVisibleItinerary(requirePublicItinerary(itineraryId), username);
        User author = requireActiveUser(username);
        Comment comment = new Comment();
        comment.setUser(author);
        comment.setContentObject(itinerary.getContentObject());
        comment.setContent(validateContent(request));
        comment.setStatus(CommentStatus.ACTIVE);
        comment = comments.save(comment);
        if (itineraries.incrementCommentCount(itineraryId) == 0) {
            throw new ResourceNotFoundException("Không tìm thấy lịch trình công khai");
        }
        if (socialNotifications != null) socialNotifications.itineraryComment(comment);
        return toResponse(comment);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getActivityComments(Integer activityId, int page, int size) {
        return getActivityComments(activityId, page, size, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getActivityComments(Integer activityId, int page, int size,
                                                              String viewerUsername) {
        Activity activity = requireVisibleActivity(requirePublicActivity(activityId), viewerUsername);
        return toRootPage(comments.pageVisibleRoots(activity.getContentObject().getObjectId(),
                CommentStatus.ACTIVE, CommentStatus.DELETED, pageRequest(page, size, Sort.Direction.DESC)));
    }

    @Override
    @Transactional
    public CommentResponse createActivityComment(Integer activityId, CreateCommentRequest request, String username) {
        Activity activity = requireVisibleActivity(requirePublicActivity(activityId), username);
        User author = requireActiveUser(username);
        Comment comment = new Comment();
        comment.setUser(author);
        comment.setContentObject(activity.getContentObject());
        comment.setContent(validateContent(request));
        comment.setStatus(CommentStatus.ACTIVE);
        comment = comments.save(comment);
        if (socialNotifications != null) socialNotifications.itineraryComment(comment);
        return toResponse(comment);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getReplies(Integer commentId, int page, int size) {
        return getReplies(commentId, page, size, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getReplies(Integer commentId, int page, int size, String viewerUsername) {
        Comment parent = findComment(commentId);
        Itinerary itinerary = requireVisibleItinerary(requireTargetExists(parent), viewerUsername);
        Comment root = resolveRoot(parent);
        return PageResponse.from(comments.pageThreadReplies(parent.getContentObject().getObjectId(),
                root.getCommentId(), CommentStatus.ACTIVE, CommentStatus.DELETED,
                pageRequest(page, size, Sort.Direction.ASC)).map(this::toResponse));
    }

    @Override
    @Transactional
    public CommentResponse createReply(Integer commentId, CreateCommentRequest request, String username) {
        Comment parent = findComment(commentId);
        Itinerary itinerary = requireVisibleItinerary(requireTargetExists(parent), username);
        if (parent.getStatus() != CommentStatus.ACTIVE) {
            throw new ResourceNotFoundException("Không tìm thấy bình luận");
        }
        User author = requireActiveUser(username);
        Comment root = resolveRoot(parent);
        Comment reply = new Comment();
        reply.setUser(author);
        reply.setContentObject(parent.getContentObject());
        reply.setParentComment(parent);
        reply.setRootComment(root);
        reply.setContent(validateContent(request));
        reply.setStatus(CommentStatus.ACTIVE);
        reply = comments.save(reply);
        if (parent.getContentObject().getObjectType() == ContentObjectType.ITINERARY) {
            if (itineraries.incrementCommentCount(itinerary.getItineraryId()) == 0) {
                throw new ResourceNotFoundException("Không tìm thấy lịch trình công khai");
            }
        }
        if (socialNotifications != null) socialNotifications.itineraryComment(reply);
        return toResponse(reply);
    }

    @Override
    @Transactional
    public CommentResponse updateComment(Integer commentId, CreateCommentRequest request, String username) {
        Comment comment = findComment(commentId);
        requireVisibleItinerary(requireTargetExists(comment), username);
        User actor = requireActiveUser(username);
        if (!comment.getUser().getUserId().equals(actor.getUserId()) && actor.getRole() != Role.ADMIN) {
            throw new UnauthorizedException("Bạn không có quyền sửa bình luận này");
        }
        if (comment.getStatus() != CommentStatus.ACTIVE) {
            throw new ResourceNotFoundException("Không tìm thấy bình luận");
        }
        comment.setContent(validateContent(request));
        return toResponse(comments.save(comment));
    }

    @Override
    @Transactional
    public void deleteComment(Integer commentId, String username) {
        Comment comment = findComment(commentId);
        Itinerary itinerary = requireVisibleItinerary(requireTargetExists(comment), username);
        User actor = requireActiveUser(username);
        if (!comment.getUser().getUserId().equals(actor.getUserId()) && actor.getRole() != Role.ADMIN) {
            throw new UnauthorizedException("Bạn không có quyền xóa bình luận này");
        }
        if (comment.getStatus() != CommentStatus.ACTIVE) return;
        comment.setStatus(CommentStatus.DELETED);
        comment.setContent("");
        comments.save(comment);
        if (comment.getContentObject().getObjectType() == ContentObjectType.ITINERARY) {
            itineraries.decrementCommentCount(itinerary.getItineraryId());
        }
    }

    private Itinerary requirePublicItinerary(Integer id) {
        Itinerary itinerary = itineraries.findByIdWithUser(id)
                .filter(value -> value.getDeletedAt() == null && value.getStatus() == ItineraryStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch trình công khai"));
        if (itinerary.getVisibility() != Visibility.PUBLIC || itinerary.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new ResourceNotFoundException("Không tìm thấy lịch trình công khai");
        }
        return itinerary;
    }

    private Activity requirePublicActivity(Integer id) {
        Activity activity = activities.findById(id)
                .filter(value -> value.getDeletedAt() == null && value.getItineraryDay() != null
                        && value.getItineraryDay().getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hoạt động"));
        requirePublicItinerary(activity.getItineraryDay().getItinerary().getItineraryId());
        return activity;
    }

    private Activity requireVisibleActivity(Activity activity, String viewerUsername) {
        requireVisibleItinerary(activity.getItineraryDay().getItinerary(), viewerUsername);
        return activity;
    }

    private Itinerary requireVisibleItinerary(Itinerary itinerary, String viewerUsername) {
        if (itinerary.getDeletedAt() != null || itinerary.getStatus() != ItineraryStatus.ACTIVE
                || itinerary.getVisibility() != Visibility.PUBLIC
                || itinerary.getUser() == null || itinerary.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new ResourceNotFoundException("Không tìm thấy lịch trình công khai");
        }
        if (friendshipService != null && viewerUsername != null && !viewerUsername.isBlank()) {
            User viewer = requireActiveUser(viewerUsername);
            if (friendshipService.isBlockedBetween(viewer.getUserId(), itinerary.getUser().getUserId())) {
                throw new ResourceNotFoundException("Không tìm thấy lịch trình công khai");
            }
        }
        return itinerary;
    }

    private Itinerary requireTargetExists(Comment comment) {
        ContentObject object = comment.getContentObject();
        if (object == null) throw new ResourceNotFoundException("Không tìm thấy nội dung bình luận");
        if (object.getObjectType() == ContentObjectType.ITINERARY) {
            return itineraries.findById(object.getItinerary().getItineraryId())
                    .filter(value -> value.getDeletedAt() == null)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch trình bình luận"));
        }
        if (object.getObjectType() == ContentObjectType.ACTIVITY) {
            Activity activity = object.getActivity();
            if (activity == null || activity.getDeletedAt() != null || activity.getItineraryDay() == null
                    || activity.getItineraryDay().getDeletedAt() != null) {
                throw new ResourceNotFoundException("Không tìm thấy hoạt động bình luận");
            }
            Itinerary itinerary = activity.getItineraryDay().getItinerary();
            if (itinerary == null || itinerary.getDeletedAt() != null) {
                throw new ResourceNotFoundException("Không tìm thấy lịch trình của hoạt động");
            }
            return itinerary;
        }
        throw new ResourceNotFoundException("Không tìm thấy bình luận lịch trình hoặc hoạt động");
    }

    private User requireActiveUser(String username) {
        if (username == null || username.isBlank()) throw new UnauthorizedException("Bạn cần đăng nhập");
        User user = users.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedException("Phiên đăng nhập không hợp lệ"));
        if (user.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException("Tài khoản không hoạt động");
        return user;
    }

    private Comment findComment(Integer id) {
        return comments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bình luận"));
    }

    private Comment resolveRoot(Comment comment) {
        Comment cursor = comment;
        Set<Integer> visited = new HashSet<>();
        Long objectId = comment.getContentObject().getObjectId();
        while (cursor.getParentComment() != null) {
            if (cursor.getCommentId() != null && !visited.add(cursor.getCommentId())) {
                throw new BadRequestException("Chuỗi trả lời không hợp lệ");
            }
            cursor = cursor.getParentComment();
            if (!Objects.equals(objectId, cursor.getContentObject().getObjectId())) {
                throw new BadRequestException("Bình luận cha không thuộc cùng nội dung");
            }
            if (visited.size() > 1000) throw new BadRequestException("Chuỗi trả lời vượt giới hạn an toàn");
        }
        return cursor;
    }

    private PageRequest pageRequest(int page, int size, Sort.Direction direction) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize,
                Sort.by(direction, "createdAt").and(Sort.by(direction, "commentId")));
    }

    private String validateContent(CreateCommentRequest request) {
        if (request == null || request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new BadRequestException("Nội dung bình luận không được để trống");
        }
        String content = request.getContent().trim();
        if (content.length() > 2000) throw new BadRequestException("Bình luận không được vượt quá 2000 ký tự");
        return content;
    }

    private CommentResponse toResponse(Comment comment) {
        CreatorSummaryResponse creator = creator(comment.getUser());
        Comment parent = comment.getParentComment();
        String content = comment.getStatus() == CommentStatus.DELETED ? "Bình luận đã bị xóa" : comment.getContent();
        Integer rootId = comment.getRootComment() == null
                ? comment.getCommentId() : comment.getRootComment().getCommentId();
        ContentObject object = comment.getContentObject();
        boolean activity = object.getObjectType() == ContentObjectType.ACTIVITY;
        Integer targetId = activity ? object.getActivity().getActivityId() : object.getItinerary().getItineraryId();
        return CommentResponse.builder().commentId(comment.getCommentId()).content(content).creator(creator)
                .createdAt(comment.getCreatedAt()).updatedAt(comment.getUpdatedAt())
                .parentCommentId(parent == null ? null : parent.getCommentId()).rootCommentId(rootId)
                .replyCount(0).deleted(comment.getStatus() == CommentStatus.DELETED)
                .replyToCreator(parent == null ? null : creator(parent.getUser()))
                .targetType(activity ? "ACTIVITY" : "ITINERARY").targetId(targetId).build();
    }

    private PageResponse<CommentResponse> toRootPage(Page<Comment> page) {
        List<Integer> rootIds = page.getContent().stream().map(Comment::getCommentId).toList();
        Map<Integer, Integer> counts = new HashMap<>();
        if (!rootIds.isEmpty()) comments.countActiveRepliesByRootIds(rootIds, CommentStatus.ACTIVE)
                .forEach(row -> counts.put((Integer) row[0], ((Number) row[1]).intValue()));
        return PageResponse.from(page.map(comment -> {
            CommentResponse response = toResponse(comment);
            response.setReplyCount(counts.getOrDefault(comment.getCommentId(), 0));
            return response;
        }));
    }

    private CreatorSummaryResponse creator(User user) {
        return CreatorSummaryResponse.builder().userId(user.getUserId()).username(user.getUsername())
                .handle(user.getHandle()).fullName(user.getFullName()).avatar(user.getAvatar()).build();
    }
}
