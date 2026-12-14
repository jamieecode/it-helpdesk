package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

    // 기획서 '역할별 버튼' 기준. 관리자도 처리 시작·보류·재개·완료는 하지 않는다.
    public List<RequestAction> availableActions(LocalDateTime now) {
        List<RequestAction> actions = new ArrayList<>();
        switch (role) {
            case REQUESTER -> {
                if (isOwnRequester()) {
                    addIf(actions, RequestAction.EDIT, request.canEdit());
                    addIf(actions, RequestAction.CANCEL, request.canCancel());
                    addIf(actions, RequestAction.REOPEN, request.canReopen(now));
                }
            }
            case ASSIGNEE -> {
                if (isAssignedAssignee()) {
                    addIf(actions, RequestAction.START, request.canStart());
                    addIf(actions, RequestAction.HOLD, request.canHold());
                    addIf(actions, RequestAction.RESUME, request.canResume());
                    addIf(actions, RequestAction.COMPLETE, request.canComplete());
                }
            }
            case ADMIN -> {
                addIf(actions, RequestAction.APPROVE, request.canApprove());
                addIf(actions, RequestAction.REJECT, request.canReject());
                addIf(actions, RequestAction.ASSIGN, request.canAssign());
                addIf(actions, RequestAction.REASSIGN, request.canReassign());
            }
        }
        return List.copyOf(actions);
    }

    private static void addIf(List<RequestAction> actions, RequestAction action, boolean condition) {
        if (condition) {
            actions.add(action);
        }
    }
}
