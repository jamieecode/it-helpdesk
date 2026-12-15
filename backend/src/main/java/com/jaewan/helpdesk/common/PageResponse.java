package com.jaewan.helpdesk.common;

import java.util.List;

// openapi RequestPage 형식의 페이지 응답 (page는 0부터)
public record PageResponse<T>(List<T> content, int page, int size, long totalElements) {
}
