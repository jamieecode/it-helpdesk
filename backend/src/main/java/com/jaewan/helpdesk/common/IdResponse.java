package com.jaewan.helpdesk.common;

// 등록 API의 응답 본문 (openapi IdResponse). 상세 주소는 Location 헤더에도 담는다.
public record IdResponse(Long id) {
}
