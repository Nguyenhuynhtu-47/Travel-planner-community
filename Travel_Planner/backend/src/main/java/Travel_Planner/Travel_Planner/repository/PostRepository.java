package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.Post;
import Travel_Planner.Travel_Planner.model.enums.PostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface PostRepository extends JpaRepository<Post, Long> {
    @Query("select p from Post p join fetch p.author join fetch p.contentObject "
            + "where p.contentObject.objectId in :objectIds and p.deletedAt is null "
            + "and p.status = Travel_Planner.Travel_Planner.model.enums.PostStatus.ACTIVE "
            + "and p.author.status = Travel_Planner.Travel_Planner.model.enums.UserStatus.ACTIVE "
            + "and (p.author.userId = :viewerId or p.visibility = Travel_Planner.Travel_Planner.model.enums.PostVisibility.PUBLIC "
            + "or (p.visibility = Travel_Planner.Travel_Planner.model.enums.PostVisibility.FRIENDS "
            + "and exists (select f from Friendship f where f.status = Travel_Planner.Travel_Planner.model.enums.FriendshipStatus.ACCEPTED "
            + "and ((f.userLow = p.author and f.userHigh.userId = :viewerId) "
            + "or (f.userHigh = p.author and f.userLow.userId = :viewerId))))) "
            + "and not exists (select b from UserBlock b where "
            + "(b.blocker = p.author and b.blockedUser.userId = :viewerId) "
            + "or (b.blockedUser = p.author and b.blocker.userId = :viewerId))")
    List<Post> findSharedPostsVisibleTo(@Param("objectIds") java.util.Collection<Long> objectIds,
                                      @Param("viewerId") Integer viewerId);


    java.util.Optional<Post> findByContentObject_ObjectId(Long objectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Post p WHERE p.postId = :postId")
    Optional<Post> findByIdForUpdate(@Param("postId") Long postId);

    @Query(value = "SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.status = 'ACTIVE' AND p.visibility = 'PUBLIC' AND a.status = 'ACTIVE' " +
            "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p " +
            "WHERE p.status = 'ACTIVE' AND p.visibility = 'PUBLIC' AND p.author.status = 'ACTIVE'")
    Page<Post> findPublicFeed(Pageable pageable);

    @Query(value = "SELECT p FROM Post p JOIN FETCH p.author a LEFT JOIN FETCH p.itinerary i LEFT JOIN FETCH i.user iu "
            + "WHERE p.status = 'ACTIVE' AND p.visibility = 'PUBLIC' AND a.status = 'ACTIVE' "
            + "AND (:viewerId is null OR NOT EXISTS (select b from UserBlock b where "
            + "(b.blocker.userId = :viewerId and b.blockedUser.userId = a.userId) "
            + "or (b.blockedUser.userId = :viewerId and b.blocker.userId = a.userId))) "
            + "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p WHERE p.status = 'ACTIVE' AND p.visibility = 'PUBLIC' "
            + "AND p.author.status = 'ACTIVE' AND (:viewerId is null OR NOT EXISTS (select b from UserBlock b where "
            + "(b.blocker.userId = :viewerId and b.blockedUser.userId = p.author.userId) "
            + "or (b.blockedUser.userId = :viewerId and b.blocker.userId = p.author.userId)))")
    Page<Post> findPublicFeedVisibleTo(@Param("viewerId") Integer viewerId, Pageable pageable);

    @Query(value = "SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.status = 'ACTIVE' AND a.status = 'ACTIVE' AND (" +
            "   p.author.userId = :viewerId " +
            "   OR (p.visibility = 'PUBLIC' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId)) " +
            "   OR (p.visibility = 'FRIENDS' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId) " +
            "       AND EXISTS (SELECT 1 FROM Friendship fs WHERE fs.status = 'ACCEPTED' AND ((fs.userLow.userId = :viewerId AND fs.userHigh.userId = p.author.userId) OR (fs.userHigh.userId = :viewerId AND fs.userLow.userId = p.author.userId))))" +
            ") " +
            "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p " +
            "WHERE p.status = 'ACTIVE' AND p.author.status = 'ACTIVE' AND (" +
            "   p.author.userId = :viewerId " +
            "   OR (p.visibility = 'PUBLIC' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId)) " +
            "   OR (p.visibility = 'FRIENDS' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId) " +
            "       AND EXISTS (SELECT 1 FROM Friendship fs WHERE fs.status = 'ACCEPTED' AND ((fs.userLow.userId = :viewerId AND fs.userHigh.userId = p.author.userId) OR (fs.userHigh.userId = :viewerId AND fs.userLow.userId = p.author.userId))))" +
            ")")
    Page<Post> findFollowingFeed(@Param("viewerId") Integer viewerId, Pageable pageable);

    @Query(value = "SELECT p FROM Post p JOIN FETCH p.author a LEFT JOIN FETCH p.itinerary i LEFT JOIN FETCH i.user iu "
            + "WHERE p.status = 'ACTIVE' AND a.status = 'ACTIVE' AND (p.author.userId = :viewerId "
            + "OR (p.visibility = 'PUBLIC' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId)) "
            + "OR (p.visibility = 'FRIENDS' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId) "
            + "AND EXISTS (SELECT 1 FROM Friendship fs WHERE fs.status = 'ACCEPTED' AND ((fs.userLow.userId = :viewerId AND fs.userHigh.userId = p.author.userId) OR (fs.userHigh.userId = :viewerId AND fs.userLow.userId = p.author.userId))))) "
            + "AND NOT EXISTS (select b from UserBlock b where (b.blocker.userId = :viewerId and b.blockedUser.userId = a.userId) "
            + "or (b.blockedUser.userId = :viewerId and b.blocker.userId = a.userId)) ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p WHERE p.status = 'ACTIVE' AND p.author.status = 'ACTIVE' "
            + "AND (p.author.userId = :viewerId OR (p.visibility = 'PUBLIC' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId)) "
            + "OR (p.visibility = 'FRIENDS' AND p.author.userId IN (SELECT f.following.userId FROM Follow f WHERE f.follower.userId = :viewerId) "
            + "AND EXISTS (SELECT 1 FROM Friendship fs WHERE fs.status = 'ACCEPTED' AND ((fs.userLow.userId = :viewerId AND fs.userHigh.userId = p.author.userId) OR (fs.userHigh.userId = :viewerId AND fs.userLow.userId = p.author.userId))))) "
            + "AND NOT EXISTS (select b from UserBlock b where (b.blocker.userId = :viewerId and b.blockedUser.userId = p.author.userId) "
            + "or (b.blockedUser.userId = :viewerId and b.blocker.userId = p.author.userId))")
    Page<Post> findFollowingFeedVisibleTo(@Param("viewerId") Integer viewerId, Pageable pageable);

    @Query("SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.postId = :postId")
    Optional<Post> findByIdWithDetails(@Param("postId") Long postId);

    @Modifying
    @Query("UPDATE Post p SET p.likeCount = p.likeCount + 1 WHERE p.postId = :postId")
    int incrementLikeCount(@Param("postId") Long postId);

    @Modifying
    @Query("UPDATE Post p SET p.likeCount = CASE WHEN p.likeCount > 0 THEN p.likeCount - 1 ELSE 0 END WHERE p.postId = :postId")
    int decrementLikeCount(@Param("postId") Long postId);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount + 1 WHERE p.postId = :postId")
    int incrementCommentCount(@Param("postId") Long postId);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = CASE WHEN p.commentCount > 0 THEN p.commentCount - 1 ELSE 0 END WHERE p.postId = :postId")
    int decrementCommentCount(@Param("postId") Long postId);

    @Modifying
    @Query("UPDATE Post p SET p.shareCount = COALESCE(p.shareCount, 0) + :delta WHERE p.postId = :postId")
    int incrementShareCount(@Param("postId") Long postId, @Param("delta") int delta);

    @Query(value = "SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.author.userId = :userId AND p.status NOT IN ('DELETED', 'HIDDEN') " +
            "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p " +
            "WHERE p.author.userId = :userId AND p.status NOT IN ('DELETED', 'HIDDEN')")
    Page<Post> findUserPostsAll(@Param("userId") Integer userId, Pageable pageable);

    @Query(value = "SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.author.userId = :userId AND p.status = 'ACTIVE' AND p.visibility IN ('PUBLIC', 'FRIENDS') " +
            "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p " +
            "WHERE p.author.userId = :userId AND p.status = 'ACTIVE' AND p.visibility IN ('PUBLIC', 'FRIENDS')")
    Page<Post> findUserPostsForFriend(@Param("userId") Integer userId, Pageable pageable);

    @Query(value = "SELECT p FROM Post p " +
            "JOIN FETCH p.author a " +
            "LEFT JOIN FETCH p.itinerary i " +
            "LEFT JOIN FETCH i.user iu " +
            "WHERE p.author.userId = :userId AND p.status = 'ACTIVE' AND p.visibility = 'PUBLIC' " +
            "ORDER BY p.createdAt DESC, p.postId DESC",
            countQuery = "SELECT count(p) FROM Post p " +
            "WHERE p.author.userId = :userId AND p.status = 'ACTIVE' AND p.visibility = 'PUBLIC'")
    Page<Post> findUserPostsPublicOnly(@Param("userId") Integer userId, Pageable pageable);

    Page<Post> findByStatus(PostStatus status, Pageable pageable);

    long countByAuthor_UserId(Integer userId);
}

