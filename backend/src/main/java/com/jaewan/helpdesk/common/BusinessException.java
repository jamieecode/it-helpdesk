package com.jaewan.helpdesk.common;

import lombok.Getter;

// 업무 규칙 위반. GlobalExceptionHandler가 ErrorCode의 HTTP 상태로 바꿔 응답한다.
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getMessage());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
