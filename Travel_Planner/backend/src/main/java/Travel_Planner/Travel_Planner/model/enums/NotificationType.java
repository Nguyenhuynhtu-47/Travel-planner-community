package Travel_Planner.Travel_Planner.model.enums;

/** Notification Center types. Messaging events are intentionally excluded. */
public enum NotificationType {
    FRIEND_REQUEST,
    FRIEND_REQUEST_ACCEPTED,
    NEW_FOLLOWER,
    POST_LIKE,
    POST_COMMENT,
    POST_COMMENT_REPLY,
    ITINERARY_COMMENT,
    ACTIVITY_COMMENT,
    COMMENT_REPLY,
    SYSTEM,
    /** @deprecated Stored rows from the original moderation implementation. */
    @Deprecated
    MODERATION_UPDATE,
    ACCOUNT_SUSPENDED,
    ACCOUNT_RESTORED,
    ACCOUNT_ROLE_CHANGED,
    ACCOUNT_SESSIONS_REVOKED,
    POST_APPROVED,
    POST_REJECTED,
    POST_HIDDEN,
    POST_REMOVED,
    POST_RESTORED,
    POST_PURGED,
    ITINERARY_HIDDEN,
    ITINERARY_RESTORED,
    REPORT_RESOLVED,
    REPORT_DISMISSED;

    public boolean isAdminAction() {
        return switch (this) {
            case ACCOUNT_SUSPENDED, ACCOUNT_RESTORED, ACCOUNT_ROLE_CHANGED, ACCOUNT_SESSIONS_REVOKED,
                    POST_APPROVED, POST_REJECTED, POST_HIDDEN, POST_REMOVED, POST_RESTORED, POST_PURGED,
                    ITINERARY_HIDDEN, ITINERARY_RESTORED,
                    REPORT_RESOLVED, REPORT_DISMISSED -> true;
            default -> false;
        };
    }

    public String apiType() {
        return isAdminAction() || this == MODERATION_UPDATE ? SYSTEM.name() : name();
    }
}
