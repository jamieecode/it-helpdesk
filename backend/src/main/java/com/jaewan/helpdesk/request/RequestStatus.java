package com.jaewan.helpdesk.request;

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
}