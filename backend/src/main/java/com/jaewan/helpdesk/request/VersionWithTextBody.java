package com.jaewan.helpdesk.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// openapi VersionWithTextBody: 반려·보류·재요청의 사유, 완료의 처리 결과. 화면의 공통 입력 창 하나로 받는다.
public record VersionWithTextBody(
    @NotNull(message = "버전은 필수입니다.")
    Long version,

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 1000, message = "1,000자 이하로 입력해 주세요.")
    String text
) {
}
