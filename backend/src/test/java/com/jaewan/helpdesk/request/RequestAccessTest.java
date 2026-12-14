package com.jaewan.helpdesk.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jaewan.helpdesk.user.Department;
import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

// 기획서 '사용자와 권한'·'역할별 버튼' 표를 요청 단위로 검증한다. Spring·DB 없이 돈다.
class RequestAccessTest {

    private static final Long REQUESTER_ID = 6L;
    private static final Long OTHER_REQUESTER_ID = 7L;
    private static final Long ADMIN_ID = 1L;
    private static final Long ASSIGNEE_ID = 2L;
    private static final Long OTHER_ASSIGNEE_ID = 3L;

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    @Nested
    @DisplayName("열람 범위")
    class View {

        @Test
        @DisplayName("요청자는 본인 요청만 볼 수 있다")
        void requesterSeesOnlyOwn() {
            ServiceRequest request = newRequest(false);

            assertThat(access(request, REQUESTER_ID, Role.REQUESTER).canView()).isTrue();
            assertThat(access(request, OTHER_REQUESTER_ID, Role.REQUESTER).canView()).isFalse();
        }

        @Test
        @DisplayName("담당자·관리자는 배정과 관계없이 모든 요청을 볼 수 있다")
        void staffSeesAll() {
            ServiceRequest request = newRequest(false);

            assertThat(access(request, OTHER_ASSIGNEE_ID, Role.ASSIGNEE).canView()).isTrue();
            assertThat(access(request, ADMIN_ID, Role.ADMIN).canView()).isTrue();
        }

        @Test
        @DisplayName("승인 필요 요청의 내용은 배정되지 않은 담당자에게 숨기고 댓글도 막는다")
        void approvalRequiredContentHiddenFromOtherAssignee() {
            ServiceRequest request = newRequest(true);
            request.approve();
            request.assign(assignee(ASSIGNEE_ID));

            RequestAccess other = access(request, OTHER_ASSIGNEE_ID, Role.ASSIGNEE);
            assertThat(other.canView()).isTrue();
            assertThat(other.canViewContent()).isFalse();
            assertThat(other.canComment(NOW)).isFalse();

            assertThat(access(request, ASSIGNEE_ID, Role.ASSIGNEE).canViewContent()).isTrue();
            assertThat(access(request, REQUESTER_ID, Role.REQUESTER).canViewContent()).isTrue();
            assertThat(access(request, ADMIN_ID, Role.ADMIN).canViewContent()).isTrue();
        }

        @Test
        @DisplayName("승인 필요가 아닌 요청은 모든 담당자가 내용을 본다")
        void normalContentVisibleToAllAssignees() {
            ServiceRequest request = newRequest(false);

            assertThat(access(request, OTHER_ASSIGNEE_ID, Role.ASSIGNEE).canViewContent()).isTrue();
        }

        @Test
        @DisplayName("볼 수 없는 요청은 내용도 볼 수 없다")
        void cannotViewContentWithoutView() {
            ServiceRequest request = newRequest(false);

            assertThat(access(request, OTHER_REQUESTER_ID, Role.REQUESTER).canViewContent()).isFalse();
        }
    }

    @Nested
    @DisplayName("버튼 (availableActions)")
    class Actions {

        @Test
        @DisplayName("접수 대기: 요청자는 수정·취소, 관리자는 반려·배정")
        void received() {
            ServiceRequest request = newRequest(false);

            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER))
                .containsExactly(RequestAction.EDIT, RequestAction.CANCEL);
            assertThat(actions(request, ADMIN_ID, Role.ADMIN))
                .containsExactly(RequestAction.REJECT, RequestAction.ASSIGN);
            assertThat(actions(request, ASSIGNEE_ID, Role.ASSIGNEE)).isEmpty();
        }

        @Test
        @DisplayName("승인 대기: 요청자는 수정·취소, 관리자는 승인·반려")
        void pendingApproval() {
            ServiceRequest request = newRequest(true);

            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER))
                .containsExactly(RequestAction.EDIT, RequestAction.CANCEL);
            assertThat(actions(request, ADMIN_ID, Role.ADMIN))
                .containsExactly(RequestAction.APPROVE, RequestAction.REJECT);
        }

        @Test
        @DisplayName("승인 필요 요청은 승인 후(접수 대기) 수정할 수 없다")
        void approvalRequiredNotEditableAfterApproval() {
            ServiceRequest request = newRequest(true);
            request.approve();

            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER))
                .containsExactly(RequestAction.CANCEL);
        }

        @Test
        @DisplayName("배정됨: 배정된 담당자만 처리 시작, 요청자는 취소만, 관리자는 담당자 변경")
        void assigned() {
            ServiceRequest request = newRequest(false);
            request.assign(assignee(ASSIGNEE_ID));

            assertThat(actions(request, ASSIGNEE_ID, Role.ASSIGNEE)).containsExactly(RequestAction.START);
            assertThat(actions(request, OTHER_ASSIGNEE_ID, Role.ASSIGNEE)).isEmpty();
            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER)).containsExactly(RequestAction.CANCEL);
            assertThat(actions(request, ADMIN_ID, Role.ADMIN)).containsExactly(RequestAction.REASSIGN);
        }

        @Test
        @DisplayName("처리 중: 담당자는 보류·완료, 요청자는 아무것도 못 하고(취소 불가), 관리자도 처리는 대신하지 않는다")
        void inProgress() {
            ServiceRequest request = newRequest(false);
            request.assign(assignee(ASSIGNEE_ID));
            request.start(NOW.minusHours(1));

            assertThat(actions(request, ASSIGNEE_ID, Role.ASSIGNEE))
                .containsExactly(RequestAction.HOLD, RequestAction.COMPLETE);
            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER)).isEmpty();
            assertThat(actions(request, ADMIN_ID, Role.ADMIN)).containsExactly(RequestAction.REASSIGN);
        }

        @Test
        @DisplayName("보류: 담당자는 재개")
        void onHold() {
            ServiceRequest request = newRequest(false);
            request.assign(assignee(ASSIGNEE_ID));
            request.start(NOW.minusHours(2));
            request.hold("회신 대기", NOW.minusHours(1));

            assertThat(actions(request, ASSIGNEE_ID, Role.ASSIGNEE)).containsExactly(RequestAction.RESUME);
        }

        @Test
        @DisplayName("완료 후 7일 이내: 요청자는 재요청하고 댓글을 달 수 있다. 7일이 지나면 둘 다 막힌다")
        void completed() {
            ServiceRequest request = completedAt(NOW.minusDays(1));
            RequestAccess requester = access(request, REQUESTER_ID, Role.REQUESTER);

            assertThat(requester.availableActions(NOW)).containsExactly(RequestAction.REOPEN);
            assertThat(requester.canComment(NOW)).isTrue();

            LocalDateTime afterWindow = request.getLastCompletedAt().plusDays(7).plusMinutes(1);
            assertThat(requester.availableActions(afterWindow)).isEmpty();
            assertThat(requester.canComment(afterWindow)).isFalse();
        }

        @Test
        @DisplayName("다른 사람의 요청에는 요청자 버튼이 없다")
        void otherRequesterHasNoActions() {
            ServiceRequest request = newRequest(false);

            assertThat(actions(request, OTHER_REQUESTER_ID, Role.REQUESTER)).isEmpty();
        }

        @Test
        @DisplayName("취소된 요청은 버튼이 없고 댓글도 막힌다")
        void canceled() {
            ServiceRequest request = newRequest(false);
            request.cancel();

            assertThat(actions(request, REQUESTER_ID, Role.REQUESTER)).isEmpty();
            assertThat(actions(request, ADMIN_ID, Role.ADMIN)).isEmpty();
            assertThat(access(request, REQUESTER_ID, Role.REQUESTER).canComment(NOW)).isFalse();
        }
    }

    @Nested
    @DisplayName("할 사람인가 (isActor, 상태와 무관)")
    class Actor {

        @Test
        @DisplayName("처리 동작은 배정된 담당자 본인만. 관리자도 대신하지 않는다")
        void processingOnlyByAssignedAssignee() {
            ServiceRequest request = newRequest(false);
            request.assign(assignee(ASSIGNEE_ID));

            assertThat(access(request, ASSIGNEE_ID, Role.ASSIGNEE).isActor(RequestAction.START)).isTrue();
            assertThat(access(request, OTHER_ASSIGNEE_ID, Role.ASSIGNEE).isActor(RequestAction.START)).isFalse();
            assertThat(access(request, ADMIN_ID, Role.ADMIN).isActor(RequestAction.COMPLETE)).isFalse();
        }

        @Test
        @DisplayName("요청자 동작은 본인 요청만, 승인·배정은 관리자만")
        void requesterAndAdminActions() {
            ServiceRequest request = newRequest(false);

            assertThat(access(request, REQUESTER_ID, Role.REQUESTER).isActor(RequestAction.CANCEL)).isTrue();
            assertThat(access(request, OTHER_REQUESTER_ID, Role.REQUESTER).isActor(RequestAction.CANCEL)).isFalse();
            assertThat(access(request, ADMIN_ID, Role.ADMIN).isActor(RequestAction.ASSIGN)).isTrue();
            assertThat(access(request, ASSIGNEE_ID, Role.ASSIGNEE).isActor(RequestAction.ASSIGN)).isFalse();
        }
    }

    private static RequestAccess access(ServiceRequest request, Long userId, Role role) {
        return RequestAccess.of(request, userId, role);
    }

    private static List<RequestAction> actions(ServiceRequest request, Long userId, Role role) {
        return access(request, userId, role).availableActions(NOW);
    }

    private static ServiceRequest newRequest(boolean approvalRequired) {
        RequestType type = mock(RequestType.class);
        when(type.isApprovalRequired()).thenReturn(approvalRequired);

        User requester = mock(User.class);
        when(requester.getId()).thenReturn(REQUESTER_ID);
        when(requester.getDepartment()).thenReturn(mock(Department.class));

        return ServiceRequest.create(type, requester, "제목", "내용", LocalDate.of(2026, 12, 31));
    }

    private static ServiceRequest completedAt(LocalDateTime completedAt) {
        ServiceRequest request = newRequest(false);
        request.assign(assignee(ASSIGNEE_ID));
        request.start(completedAt.minusHours(1));
        request.complete("처리 결과", completedAt);
        return request;
    }

    private static User assignee(Long id) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.isEnabled()).thenReturn(true);
        when(user.getRole()).thenReturn(Role.ASSIGNEE);
        return user;
    }
}
