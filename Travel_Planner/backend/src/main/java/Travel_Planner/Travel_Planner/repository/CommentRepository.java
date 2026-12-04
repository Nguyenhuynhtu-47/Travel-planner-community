package Travel_Planner.Travel_Planner.repository;

import Travel_Planner.Travel_Planner.model.Comment;
import Travel_Planner.Travel_Planner.model.enums.CommentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Integer> {

    @EntityGraph(attributePaths = {"user", "contentObject", "contentObject.itinerary", "contentObject.activity",
            "parentComment", "parentComment.user", "rootComment"})
    @Query("select c from Comment c where c.contentObject.objectId = :objectId and c.parentComment is null " +
            "and (c.status = :active or (c.status = :deleted and exists " +
            "(select r.commentId from Comment r where r.rootComment.commentId = c.commentId and r.status = :active)))")
    Page<Comment> pageVisibleRoots(@Param("objectId") Long objectId, @Param("active") CommentStatus active,
                                   @Param("deleted") CommentStatus deleted, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "contentObject", "contentObject.itinerary", "contentObject.activity",
            "parentComment", "parentComment.user", "rootComment"})
    @Query("select c from Comment c where c.contentObject.objectId = :objectId " +
            "and c.rootComment.commentId = :rootId and c.commentId <> :rootId and " +
            "(c.status = :active or (c.status = :deleted and exists " +
            "(select r.commentId from Comment r where r.parentComment.commentId = c.commentId and r.status = :active)))")
    Page<Comment> pageThreadReplies(@Param("objectId") Long objectId, @Param("rootId") Integer rootId,
                                    @Param("active") CommentStatus active,
                                    @Param("deleted") CommentStatus deleted, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "contentObject", "contentObject.itinerary", "contentObject.activity",
            "parentComment", "parentComment.user", "rootComment"})
    @Query("select c from Comment c where c.contentObject.objectId = :objectId and c.status = :status")
    Page<Comment> pageActiveByObject(@Param("objectId") Long objectId,
                                     @Param("status") CommentStatus status, Pageable pageable);

    @Query("select c.rootComment.commentId, count(c) from Comment c " +
            "where c.rootComment.commentId in :rootIds and c.status = :status group by c.rootComment.commentId")
    List<Object[]> countActiveRepliesByRootIds(@Param("rootIds") Collection<Integer> rootIds,
                                                @Param("status") CommentStatus status);

    @Query("select c.contentObject.objectId, count(c) from Comment c " +
            "where c.contentObject.objectId in :objectIds and c.status = :status " +
            "group by c.contentObject.objectId")
    List<Object[]> countByObjectIdsAndStatus(@Param("objectIds") Collection<Long> objectIds,
                                              @Param("status") CommentStatus status);

    long countByContentObject_ObjectIdAndStatus(Long objectId, CommentStatus status);

    List<Comment> findByContentObject_ObjectIdOrderByCreatedAtDesc(Long objectId);

    void deleteByContentObject_ObjectId(Long objectId);

    @Query("select count(c) from Comment c where c.contentObject.objectType = " +
            "Travel_Planner.Travel_Planner.model.enums.ContentObjectType.ITINERARY " +
            "and c.contentObject.objectId = :objectId and c.status = :status")
    long countItineraryComments(@Param("objectId") Long objectId, @Param("status") CommentStatus status);
}
