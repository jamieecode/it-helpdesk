package com.jaewan.helpdesk.request.query;

// openapi TabCounts: 관리자 대기 탭 옆에 붙는 건수
public record TabCountsResponse(long pendingApproval, long received) {
}
