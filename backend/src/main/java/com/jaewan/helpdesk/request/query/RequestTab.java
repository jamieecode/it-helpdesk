package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import com.jaewan.helpdesk.user.Role;
import java.util.List;
import java.util.Set;

/**
 * 요청 목록 탭. 탭은 "상태·사람 조건이 미리 걸린 목록"이다 (openapi listRequests).
 * 역할에 맞지 않는 탭은 403, 대기 탭에 상태 필터를 보내면 400 STATUS_FILTER_NOT_ALLOWED.
 */
public enum RequestTab {

    // 요청자 전용, 내 요청 전체
    MY(Set.of(Role.REQUESTER), null, true),
    // 담당자 전용, 나에게 배정된 배정됨·처리 중·보류
    ASSIGNED_TO_ME(Set.of(Role.ASSIGNEE), RequestStatus.heldByAssigneeStatuses(), true),
    // 관리자 대기 탭. 상태가 이미 정해져 있으므로 상태 필터는 쓸 수 없다
    PENDING_APPROVAL(Set.of(Role.ADMIN), List.of(RequestStatus.PENDING_APPROVAL), false),
    RECEIVED(Set.of(Role.ADMIN), List.of(RequestStatus.RECEIVED), false),
    // 담당자·관리자 전체
    ALL(Set.of(Role.ASSIGNEE, Role.ADMIN), null, true);

    private final Set<Role> allowedRoles;
    private final List<RequestStatus> statuses;   // null이면 상태 조건 없음
    private final boolean statusFilterAllowed;

    RequestTab(Set<Role> allowedRoles, List<RequestStatus> statuses, boolean statusFilterAllowed) {
        this.allowedRoles = allowedRoles;
        this.statuses = statuses;
        this.statusFilterAllowed = statusFilterAllowed;
    }

    public boolean isAllowedFor(Role role) {
        return allowedRoles.contains(role);
    }

    public List<RequestStatus> statuses() {
        return statuses;
    }

    public boolean isStatusFilterAllowed() {
        return statusFilterAllowed;
    }
}
