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
}