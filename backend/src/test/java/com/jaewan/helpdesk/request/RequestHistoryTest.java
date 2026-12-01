package com.jaewan.helpdesk.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jaewan.helpdesk.user.Department;
import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RequestHistoryTest {

    private ServiceRequest request;
    private User requester;

    @BeforeEach
    void setUp() {
        RequestType type = mock(RequestType.class);
        requester = mock(User.class);
        when(requester.getDepartment()).thenReturn(mock(Department.class));
        request = ServiceRequest.create(type, requester, "제목", "내용", LocalDate.of(2026, 12, 31));
    }

    @Test
    @DisplayName("등록 이력은 이전 상태가 없고 이후 상태는 요청의 현재 상태다")
    void created() {
        RequestHistory history = RequestHistory.record(request, EventType.CREATED, null, null, requester);

        assertNull(history.getFromStatus());
        assertEquals(RequestStatus.RECEIVED, history.getToStatus());
    }

    @Test
    @DisplayName("등록이 아닌 이력에 이전 상태가 없으면 예외가 발생한다")
    void nonCreatedRequiresFromStatus() {
        assertThrows(IllegalArgumentException.class,
            () -> RequestHistory.record(request, EventType.CANCELED, null, null, requester));
    }

    @Test
    @DisplayName("상태 전이 후 기록하면 이전·이후 상태와 사유가 남는다")
    void heldRecordsTransition() {
        User assignee = assignee();
        request.assign(assignee);
        request.start(LocalDateTime.of(2026, 12, 1, 9, 0));

        RequestStatus before = request.getStatus();
        request.hold("타 부서 회신 대기", LocalDateTime.of(2026, 12, 1, 10, 0));
        RequestHistory history = RequestHistory.record(request, EventType.HELD, before, "타 부서 회신 대기", assignee);

        assertEquals(RequestStatus.IN_PROGRESS, history.getFromStatus());
        assertEquals(RequestStatus.ON_HOLD, history.getToStatus());
        assertEquals("타 부서 회신 대기", history.getContent());
    }

    @Test
    @DisplayName("배정 이력은 record()가 아니라 recordAssignment()로만 남긴다")
    void assignmentMustUseDedicatedFactory() {
        assertThrows(IllegalArgumentException.class,
            () -> RequestHistory.record(request, EventType.ASSIGNED, RequestStatus.RECEIVED, null, requester));
    }

    @Test
    @DisplayName("최초 배정은 이전 담당자가 없고, 재배정은 이전·이후 담당자와 상태가 남는다")
    void assignment() {
        User admin = mock(User.class);
        User first = assignee();
        User second = assignee();

        request.assign(first);
        RequestHistory initial = RequestHistory.recordAssignment(request, RequestStatus.RECEIVED, null, admin);

        assertNull(initial.getFromAssignee());
        assertEquals(first, initial.getToAssignee());
        assertEquals(RequestStatus.ASSIGNED, initial.getToStatus());

        request.assign(second);
        RequestHistory reassigned = RequestHistory.recordAssignment(request, RequestStatus.ASSIGNED, first, admin);

        assertEquals(first, reassigned.getFromAssignee());
        assertEquals(second, reassigned.getToAssignee());
        assertEquals(RequestStatus.ASSIGNED, reassigned.getFromStatus());
        assertEquals(RequestStatus.ASSIGNED, reassigned.getToStatus());
    }

    private User assignee() {
        User user = mock(User.class);
        when(user.isEnabled()).thenReturn(true);
        when(user.getRole()).thenReturn(Role.ASSIGNEE);
        return user;
    }
}
