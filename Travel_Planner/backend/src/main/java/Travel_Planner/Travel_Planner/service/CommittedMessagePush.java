package Travel_Planner.Travel_Planner.service;

import java.time.LocalDateTime;

import java.util.List;

public record CommittedMessagePush(String title, String body, String conversationId,
        String collapseKey, List<DevicePushToken> tokens) {
    public record DevicePushToken(Long id, String token, Integer userId, LocalDateTime lastSeenAt) {
        public DevicePushToken(Long id, String token) { this(id, token, null, null); }
    }
}
