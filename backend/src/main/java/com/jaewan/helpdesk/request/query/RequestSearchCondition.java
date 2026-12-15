package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 목록 화면의 쿼리 파라미터 (탭 + 필터 + 페이지). 엑셀 다운로드도 같은 조건을 쓴다.
 * page·size를 보내지 않으면 0·20. 기간(from·to)은 등록일 기준, 둘 다 포함.
 */
public record RequestSearchCondition(
    @NotNull(message = "탭을 선택해 주세요.")
    RequestTab tab,

    RequestStatus status,

    Long typeId,

    LocalDate from,

    LocalDate to,

    @Size(max = 100, message = "검색어는 100자 이하입니다.")
    String keyword,

    @Min(value = 0, message = "페이지는 0 이상입니다.")
    Integer page,

    @Min(value = 1, message = "페이지 크기는 1 이상입니다.")
    @Max(value = 100, message = "페이지 크기는 100 이하입니다.")
    Integer size
) {

    public static final int DEFAULT_SIZE = 20;

    public RequestSearchCondition {
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
        keyword = keyword == null || keyword.isBlank() ? null : keyword.strip();
    }
}
