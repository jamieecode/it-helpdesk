package com.jaewan.helpdesk.common;

import java.util.List;
import lombok.Getter;

// 업무 규칙 위반. GlobalExceptionHandler가 ErrorCode의 HTTP 상태로 바꿔 응답한다.
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ErrorResponse.FieldError> errors;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getMessage());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    private BusinessException(ErrorCode errorCode, String message, List<ErrorResponse.FieldError> errors) {
        super(message);
        this.errorCode = errorCode;
        this.errors = List.copyOf(errors);
    }

    /**
     * @Valid로 검사할 수 없는 입력 오류(DB 조회나 '오늘' 기준이 필요한 검사)를 항목별 400으로 돌려준다.
     * 화면은 @Valid 오류와 똑같이 입력칸 아래에 표시한다.
     */
    public static BusinessException invalidField(String field, String reason) {
        return new BusinessException(
            ErrorCode.VALIDATION_FAILED,
            ErrorCode.VALIDATION_FAILED.getMessage(),
            List.of(new ErrorResponse.FieldError(field, reason)));
    }
}
