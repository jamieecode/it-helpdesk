package com.jaewan.helpdesk.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// 오류 코드 목록의 기준은 docs/api/openapi.yaml (description과 components.responses)
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 400
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요."),
    STATUS_FILTER_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "이 탭에서는 상태 필터를 쓸 수 없습니다."),
    INVALID_ASSIGNEE(HttpStatus.BAD_REQUEST, "활성화된 담당자만 배정할 수 있습니다."),
    TOO_MANY_ROWS(HttpStatus.BAD_REQUEST, "조건을 좁혀 주세요."),

    // 401
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    ACCOUNT_DISABLED(HttpStatus.UNAUTHORIZED, "사용할 수 없는 계정입니다."),

    // 403
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),

    // 404
    NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),

    // 409
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "현재 상태에서는 할 수 없는 작업입니다."),
    VERSION_CONFLICT(HttpStatus.CONFLICT, "다른 사용자가 먼저 변경했습니다. 화면을 새로고침해 주세요."),
    COMMENT_CLOSED(HttpStatus.CONFLICT, "댓글을 작성할 수 없는 요청입니다."),

    // 500 (openapi에는 없음. 예상하지 못한 오류도 같은 형식으로 응답하려고 둔다)
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;
}
