package com.jaewan.helpdesk.request;

import jakarta.validation.constraints.NotNull;

// openapi VersionBody: 승인·처리 시작·재개·취소. version은 상세 조회에서 받은 값
public record VersionBody(
    @NotNull(message = "버전은 필수입니다.")
    Long version
) {
}
