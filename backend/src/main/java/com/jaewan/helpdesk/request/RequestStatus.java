package com.jaewan.helpdesk.request;

import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum RequestStatus {
    PENDING_APPROVAL("승인 대기"),
    RECEIVED("접수 대기"),
    ASSIGNED("배정됨"),
    IN_PROGRESS("처리 중"),
    ON_HOLD("보류"),
    COMPLETED("완료"),
    REJECTED("반려"),
    CANCELED("취소");

    private final String displayName;

    // 미완료 5개 (지연 판단 대상). 완료·반려·취소는 제외
    public boolean isOpen() {
        return switch (this) {
            case PENDING_APPROVAL, RECEIVED, ASSIGNED, IN_PROGRESS, ON_HOLD -> true;
            case COMPLETED, REJECTED, CANCELED -> false;
        };
    }

    // 담당자가 맡고 있는 상태: '나에게 배정됨' 탭, 배정 드롭다운의 처리 중 건수
    public boolean isHeldByAssignee() {
        return this == ASSIGNED || this == IN_PROGRESS || this == ON_HOLD;
    }

    // SQL에는 상태 문자열을 직접 쓰지 않고 이 목록을 파라미터로 넘긴다 (status IN (...), NOT IN 금지).
    // 규칙이 Java 한 곳에만 있어서 SQL과 엔티티가 서로 다른 기준을 쓰는 일이 없다.
    public static List<RequestStatus> openStatuses() {
        return Arrays.stream(values()).filter(RequestStatus::isOpen).toList();
    }

    public static List<RequestStatus> heldByAssigneeStatuses() {
        return Arrays.stream(values()).filter(RequestStatus::isHeldByAssignee).toList();
    }
}
