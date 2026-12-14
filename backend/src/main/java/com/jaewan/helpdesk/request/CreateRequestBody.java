package com.jaewan.helpdesk.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

// openapi CreateRequest. 입력 모양만 검사한다.
// "희망 완료일은 오늘 이후"와 "있는 유형인가"는 오늘 날짜(Clock)와 DB가 필요해서 서비스에서 검사한다.
public record CreateRequestBody(
    @NotNull(message = "요청 유형을 선택해 주세요.")
    Long typeId,

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 200, message = "제목은 200자 이하입니다.")
    String title,

    @NotBlank(message = "내용을 입력해 주세요.")
    @Size(max = 10000, message = "내용은 10,000자 이하입니다.")
    String content,

    @NotNull(message = "희망 완료일을 입력해 주세요.")
    LocalDate dueDate
) {
}
