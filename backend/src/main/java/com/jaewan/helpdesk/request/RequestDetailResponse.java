package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.user.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// openapi RequestDetail
public record RequestDetailResponse(
    Long id,
    RequestTypeResponse type,
    boolean approvalRequired,      // 등록 시점 값
    Requester requester,
    String departmentName,         // 등록 시점 부서
    Assignee assignee,             // 배정 전 null
    String title,
    String content,                // contentVisible=false면 null
    String result,                 // 가장 최근 완료 결과, contentVisible=false면 null
    RequestStatus status,
    boolean overdue,
    LocalDate dueDate,
    LocalDateTime createdAt,
    LocalDateTime lastCompletedAt,
    Long version,                  // 상태 변경 요청 때 그대로 돌려보낸다
    boolean contentVisible,
    boolean commentAllowed,
    List<RequestAction> availableActions
) {

    public record Requester(Long id, String name, String extension) {
    }

    public record Assignee(Long id, String name) {
    }

    static RequestDetailResponse of(ServiceRequest request, RequestAccess access, String result, LocalDateTime now) {
        boolean contentVisible = access.canViewContent();
        User requester = request.getRequester();
        User assignee = request.getAssignee();

        return new RequestDetailResponse(
            request.getId(),
            RequestTypeResponse.from(request.getType()),
            request.isApprovalRequired(),
            new Requester(requester.getId(), requester.getName(), requester.getExtension()),
            request.getDepartment().getName(),
            assignee == null ? null : new Assignee(assignee.getId(), assignee.getName()),
            request.getTitle(),
            contentVisible ? request.getContent() : null,
            contentVisible ? result : null,
            request.getStatus(),
            request.isOverdue(now.toLocalDate()),
            request.getDueDate(),
            request.getCreatedAt(),
            request.getLastCompletedAt(),
            request.getVersion(),
            contentVisible,
            access.canComment(now),
            access.availableActions(now)
        );
    }
}
