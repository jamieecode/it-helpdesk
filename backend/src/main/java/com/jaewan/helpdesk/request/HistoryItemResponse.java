package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.user.User;
import java.time.LocalDateTime;

// openapi HistoryItem
public record HistoryItemResponse(
    Long id,
    EventType eventType,
    RequestStatus fromStatus,
    RequestStatus toStatus,
    String fromAssigneeName,
    String toAssigneeName,
    String content,         // 사유·처리 결과·수정 항목명. 내용을 볼 수 없는 사람에게는 null
    String actorName,
    LocalDateTime createdAt
) {

    static HistoryItemResponse of(RequestHistory history, boolean contentVisible) {
        return new HistoryItemResponse(
            history.getId(),
            history.getEventType(),
            history.getFromStatus(),
            history.getToStatus(),
            nameOf(history.getFromAssignee()),
            nameOf(history.getToAssignee()),
            contentVisible ? history.getContent() : null,
            history.getActor().getName(),
            history.getCreatedAt()
        );
    }

    private static String nameOf(User user) {
        return user == null ? null : user.getName();
    }
}
