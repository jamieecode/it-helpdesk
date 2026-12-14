
package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.user.Department;
import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServiceRequestTest {

    private RequestType requestType;
    private User requester;
    private Department department;

    @BeforeEach
    void setUp() {
        requestType = mock(RequestType.class);
        when(requestType.isApprovalRequired()).thenReturn(false);

        requester = mock(User.class);
        department = mock(Department.class);

        when(requester.getDepartment()).thenReturn(department);
    }

    private ServiceRequest createRequest() {
        return ServiceRequest.create(
            requestType,
            requester,
            "테스트 요청",
            "테스트 내용",
            LocalDate.of(2026, 11, 11)
        );
    }

    @Test
    @DisplayName("요청 생성 시 승인 필요 여부에 따라 초기 상태를 설정한다")
    void createSetsInitialStatus() {
        ServiceRequest request = createRequest();

        assertEquals(RequestStatus.RECEIVED, request.getStatus());
        assertFalse(request.isApprovalRequired());
        assertEquals(department, request.getDepartment());
    }

    @Test
    @DisplayName("허용되지 않은 상태에서 보류 처리하면 예외가 발생한다")
    void holdFromAssignedStatus() {
        ServiceRequest request = createRequest();

        User assignee = createAssignee();
        request.assign(assignee);

        BusinessException e = assertThrows(
            BusinessException.class,
            () -> request.hold("보류 사유", LocalDateTime.now())
        );
        assertEquals(ErrorCode.INVALID_STATUS_TRANSITION, e.getErrorCode());

        assertEquals(RequestStatus.ASSIGNED, request.getStatus());
    }

    @Test
    @DisplayName("처리 시작부터 완료까지 구간별 처리 시간이 누적된다")
    void processingTimeIsAccumulated() {
        ServiceRequest request = createRequest();
        request.assign(createAssignee());

        LocalDateTime start = LocalDateTime.of(2026, 11, 11, 10, 0, 0);

        // 첫 번째 처리 구간: 1분 59초 → 1분
        request.start(start);
        request.hold("추가 자료 필요", start.plusSeconds(119));

        assertEquals(1, request.getProcessingMinutes());

        // 두 번째 처리 구간: 59초 → 0분
        request.resume(start.plusMinutes(10));
        request.complete("처리 완료", start.plusMinutes(10).plusSeconds(59));

        assertEquals(1, request.getProcessingMinutes());
        assertEquals(RequestStatus.COMPLETED, request.getStatus());
    }

    @Test
    @DisplayName("완료 후 정확히 7일째에는 재요청할 수 있다")
    void reopenAtSevenDays() {
        ServiceRequest request = createCompletedRequest();

        LocalDateTime completedAt = request.getLastCompletedAt();
        LocalDateTime reopenAt = completedAt.plusDays(7);

        assertDoesNotThrow(
            () -> request.reopen("추가 수정 필요", reopenAt)
        );

        assertEquals(RequestStatus.IN_PROGRESS, request.getStatus());
        assertEquals(completedAt, request.getLastCompletedAt());
    }

    @Test
    @DisplayName("완료 후 7일이 1분 지나면 재요청할 수 없다")
    void cannotReopenAfterSevenDays() {
        ServiceRequest request = createCompletedRequest();

        LocalDateTime reopenAt = request.getLastCompletedAt()
            .plusDays(7)
            .plusMinutes(1);

        BusinessException e = assertThrows(
            BusinessException.class,
            () -> request.reopen("추가 수정 필요", reopenAt)
        );
        assertEquals(ErrorCode.INVALID_STATUS_TRANSITION, e.getErrorCode());

        assertEquals(RequestStatus.COMPLETED, request.getStatus());
    }

    @Test
    @DisplayName("재배정 시 요청 상태는 변경되지 않는다")
    void reassignDoesNotChangeStatus() {
        ServiceRequest request = createRequest();

        User firstAssignee = createAssignee();
        User secondAssignee = createAssignee();

        request.assign(firstAssignee);

        LocalDateTime now = LocalDateTime.now();
        request.start(now);

        request.assign(secondAssignee);

        assertEquals(RequestStatus.IN_PROGRESS, request.getStatus());
        assertEquals(secondAssignee, request.getAssignee());
    }

    @Test
    @DisplayName("비활성 담당자를 배정하면 INVALID_ASSIGNEE 예외가 발생한다")
    void assignDisabledAssignee() {
        ServiceRequest request = createRequest();
        User disabled = mock(User.class);
        when(disabled.isEnabled()).thenReturn(false);
        when(disabled.getRole()).thenReturn(Role.ASSIGNEE);

        BusinessException e = assertThrows(
            BusinessException.class,
            () -> request.assign(disabled)
        );

        assertEquals(ErrorCode.INVALID_ASSIGNEE, e.getErrorCode());
        assertEquals(RequestStatus.RECEIVED, request.getStatus());
    }

    @Test
    @DisplayName("지연: 희망 완료일이 오늘보다 이전인 미완료 요청만. 오늘이 희망 완료일이면 지연이 아니다")
    void overdue() {
        ServiceRequest request = createRequest(); // 희망 완료일 2026-11-11
        LocalDate dueDate = request.getDueDate();

        assertFalse(request.isOverdue(dueDate));
        assertTrue(request.isOverdue(dueDate.plusDays(1)));
    }

    @Test
    @DisplayName("완료·취소된 요청은 희망 완료일이 지나도 지연이 아니다")
    void closedRequestIsNotOverdue() {
        ServiceRequest completed = createCompletedRequest();
        ServiceRequest canceled = createRequest();
        canceled.cancel();

        LocalDate later = completed.getDueDate().plusDays(30);
        assertFalse(completed.isOverdue(later));
        assertFalse(canceled.isOverdue(later));
    }

    @Test
    @DisplayName("댓글은 완료 후 정확히 7일째까지 열려 있고, 반려되면 닫힌다")
    void commentWindow() {
        ServiceRequest completed = createCompletedRequest();
        LocalDateTime completedAt = completed.getLastCompletedAt();

        assertTrue(completed.isCommentOpen(completedAt.plusDays(7)));
        assertFalse(completed.isCommentOpen(completedAt.plusDays(7).plusMinutes(1)));

        ServiceRequest rejected = createRequest();
        rejected.reject("범위 밖 요청");
        assertFalse(rejected.isCommentOpen(LocalDateTime.now()));
    }

    @Test
    @DisplayName("승인 필요 요청은 승인 대기에서만 수정할 수 있다")
    void approvalRequiredEditableOnlyBeforeApproval() {
        when(requestType.isApprovalRequired()).thenReturn(true);
        ServiceRequest request = createRequest();
        assertTrue(request.canEdit());

        request.approve();
        assertFalse(request.canEdit());
    }

    @Test
    @DisplayName("수정하면 바뀐 항목명만 돌려준다")
    void updateReturnsChangedFields() {
        ServiceRequest request = createRequest();

        assertEquals(
            List.of("내용", "희망 완료일"),
            request.update("테스트 요청", "바뀐 내용", LocalDate.of(2026, 11, 20)));
        assertEquals(List.of(), request.update("테스트 요청", "바뀐 내용", LocalDate.of(2026, 11, 20)));
    }

    @Test
    @DisplayName("배정된 뒤에는 수정할 수 없다")
    void cannotUpdateAfterAssign() {
        ServiceRequest request = createRequest();
        request.assign(createAssignee());

        BusinessException e = assertThrows(
            BusinessException.class,
            () -> request.update("새 제목", "새 내용", LocalDate.of(2026, 11, 20)));
        assertEquals(ErrorCode.INVALID_STATUS_TRANSITION, e.getErrorCode());
        assertEquals("테스트 요청", request.getTitle());
    }

    private User createAssignee() {
        User assignee = mock(User.class);

        when(assignee.isEnabled()).thenReturn(true);
        when(assignee.getRole()).thenReturn(Role.ASSIGNEE);

        return assignee;
    }

    private ServiceRequest createCompletedRequest() {
        ServiceRequest request = createRequest();
        request.assign(createAssignee());

        LocalDateTime start = LocalDateTime.of(2026, 11, 1, 10, 0);

        request.start(start);
        request.complete(
            "처리 완료",
            start.plusMinutes(30)
        );

        return request;
    }
}
