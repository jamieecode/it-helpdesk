package com.jaewan.helpdesk.request;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 처리 이력 이벤트. 공식 규칙은 docs/02-테이블-설계.md의 '이력 이벤트' 표
@Getter
@RequiredArgsConstructor
public enum EventType {
    CREATED("등록"),
    UPDATED("수정"),
    APPROVED("승인"),
    REJECTED("반려"),
    ASSIGNED("배정"),
    STARTED("처리 시작"),
    HELD("보류"),
    RESUMED("재개"),
    COMPLETED("완료"),
    REOPENED("재요청"),
    CANCELED("취소");

    private final String displayName;
}
