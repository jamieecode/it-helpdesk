package com.jaewan.helpdesk.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

// openapi UpdateRequest. 유형은 받지 않는다 (등록 후 변경 불가)
public record UpdateRequestBody(
    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 200, message = "제목은 200자 이하입니다.")
    String title,

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 10000, message = "내용은 10,000자 이하입니다.")
    String content,

    @NotNull(message = "희망 완료일을 입력해 주세요.")
    LocalDate dueDate,

    @NotNull(message = "버전은 필수입니다.")
    Long version
) {
}
