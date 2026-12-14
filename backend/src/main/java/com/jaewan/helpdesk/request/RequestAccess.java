package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 한 사용자가 한 요청에 대해 할 수 있는 일 (요청 단위 권한).
 * 역할만으로는 부족한 조건, 즉 "본인 요청인가", "배정된 담당자 본인인가"를 여기서 본다.
 * 상태 조건은 ServiceRequest의 can...() 메서드를 그대로 쓴다.
 * 그래서 화면 버튼(availableActions)과 실제 변경 API의 검사가 같은 규칙을 따른다.
 * Spring에 의존하지 않아서 순수 단위 테스트로 규칙 표 전체를 검증할 수 있다.
 */
public final class RequestAccess {

    private final ServiceRequest request;
    private final Long userId;
    private final Role role;

    private RequestAccess(ServiceRequest request, Long userId, Role role) {
        this.request = Objects.requireNonNull(request, "요청은 필수입니다.");
        this.userId = Objects.requireNonNull(userId, "사용자 ID는 필수입니다.");
        this.role = Objects.requireNonNull(role, "역할은 필수입니다.");
    }

    public static RequestAccess of(ServiceRequest request, Long userId, Role role) {
        return new RequestAccess(request, userId, role);
    }

    // 요청자 본인. getId()는 지연 로딩 프록시여도 DB 조회 없이 ID만 돌려준다.
    public boolean isOwnRequester() {
        return role == Role.REQUESTER && userId.equals(request.getRequester().getId());
    }

    // 배정된 담당자 본인
    public boolean isAssignedAssignee() {
        User assignee = request.getAssignee();
        return role == Role.ASSIGNEE && assignee != null && userId.equals(assignee.getId());
    }

    // 요청자는 본인 요청만, 담당자·관리자는 전체
    public boolean canView() {
        return role != Role.REQUESTER || isOwnRequester();
    }

    // 승인 필요 요청의 내용·처리 결과·댓글은 요청자 본인, 배정 담당자, 관리자만
    public boolean canViewContent() {
        if (!canView()) {
            return false;
        }
        return !request.isApprovalRequired()
            || role == Role.ADMIN
            || isOwnRequester()
            || isAssignedAssignee();
    }

    // 내용을 볼 수 있는 사람만, 그리고 댓글이 열려 있는 요청에만
    public boolean canComment(LocalDateTime now) {
        return canViewContent() && request.isCommentOpen(now);
    }

    /**
     * 이 동작을 할 "사람"인가 (상태는 보지 않는다). 아니면 403.
     * 요청자 동작은 본인 요청의 요청자, 처리 동작은 배정된 담당자 본인, 승인·반려·배정은 관리자.
     * 관리자도 처리 시작·보류·재개·완료는 하지 않는다 (처리 책임을 분명히 하려고).
     */
    public boolean isActor(RequestAction action) {
        return switch (action) {
            case EDIT, CANCEL, REOPEN -> isOwnRequester();
            case START, HOLD, RESUME, COMPLETE -> isAssignedAssignee();
            case APPROVE, REJECT, ASSIGN, REASSIGN -> role == Role.ADMIN;
        };
    }

    // 상세 화면 버튼 = 할 사람이고(isActor) 지금 상태에서 허용되는(ServiceRequest.can...) 동작
    public List<RequestAction> availableActions(LocalDateTime now) {
        return Arrays.stream(RequestAction.values())
            .filter(action -> isActor(action) && isAllowedByStatus(action, now))
            .toList();
    }

    private boolean isAllowedByStatus(RequestAction action, LocalDateTime now) {
        return switch (action) {
            case EDIT -> request.canEdit();
            case CANCEL -> request.canCancel();
            case REOPEN -> request.canReopen(now);
            case APPROVE -> request.canApprove();
            case REJECT -> request.canReject();
            case ASSIGN -> request.canAssign();
            case REASSIGN -> request.canReassign();
            case START -> request.canStart();
            case HOLD -> request.canHold();
            case RESUME -> request.canResume();
            case COMPLETE -> request.canComplete();
        };
    }
}
