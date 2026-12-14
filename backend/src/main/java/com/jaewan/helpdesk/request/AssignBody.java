package com.jaewan.helpdesk.request;

import jakarta.validation.constraints.NotNull;

// openapi AssignRequest: 최초 배정과 재배정
public record AssignBody(
    @NotNull(message = "버전은 필수입니다.")
    Long version,

    @NotNull(message = "담당자를 선택해 주세요.")
    Long assigneeId
) {
}
