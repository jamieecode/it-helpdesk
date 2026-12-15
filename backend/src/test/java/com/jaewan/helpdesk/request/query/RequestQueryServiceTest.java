package com.jaewan.helpdesk.request.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ClockConfig;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.request.RequestStatus;
import com.jaewan.helpdesk.user.Department;
import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 탭·역할·필터를 SQL 파라미터로 바꾸는 규칙. DB 없이 확인한다.
class RequestQueryServiceTest {

    // 한국 시간 2026-12-14 08:00 = UTC 12-13 23:00. 서버가 UTC여도 '오늘'은 14일이어야 한다.
    private static final Clock CLOCK = Clock.fixed(
        ZonedDateTime.of(2026, 12, 14, 8, 0, 0, 0, ClockConfig.ZONE).toInstant(), ClockConfig.ZONE);

    private final RequestQueryService service = new RequestQueryService(mock(RequestQueryMapper.class), CLOCK);

    @Test
    @DisplayName("MY 탭은 본인 요청만, 상태 조건 없음. '오늘'은 한국 날짜")
    void myTab() {
        RequestListQuery query = service.toQuery(condition(RequestTab.MY, null), user(6L, Role.REQUESTER));

        assertThat(query.requesterId()).isEqualTo(6L);
        assertThat(query.assigneeId()).isNull();
        assertThat(query.tabStatuses()).isNull();
        assertThat(query.today()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(query.openStatuses()).containsExactly(
            RequestStatus.PENDING_APPROVAL, RequestStatus.RECEIVED, RequestStatus.ASSIGNED,
            RequestStatus.IN_PROGRESS, RequestStatus.ON_HOLD);
    }

    @Test
    @DisplayName("나에게 배정됨은 배정됨·처리 중·보류만")
    void assignedToMe() {
        RequestListQuery query = service.toQuery(condition(RequestTab.ASSIGNED_TO_ME, null), user(2L, Role.ASSIGNEE));

        assertThat(query.assigneeId()).isEqualTo(2L);
        assertThat(query.requesterId()).isNull();
        assertThat(query.tabStatuses())
            .containsExactly(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, RequestStatus.ON_HOLD);
    }

    @Test
    @DisplayName("역할에 맞지 않는 탭은 403")
    void tabNotAllowedForRole() {
        assertThatThrownBy(() -> service.toQuery(condition(RequestTab.ALL, null), user(6L, Role.REQUESTER)))
            .isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service.toQuery(condition(RequestTab.RECEIVED, null), user(2L, Role.ASSIGNEE)))
            .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.toQuery(condition(RequestTab.MY, null), user(1L, Role.ADMIN)))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("대기 탭에 상태 필터를 보내면 400 STATUS_FILTER_NOT_ALLOWED")
    void statusFilterOnWaitingTab() {
        assertThatThrownBy(() -> service.toQuery(
                condition(RequestTab.PENDING_APPROVAL, RequestStatus.RECEIVED), user(1L, Role.ADMIN)))
            .isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.STATUS_FILTER_NOT_ALLOWED));
    }

    @Test
    @DisplayName("기간은 [시작일 00:00, 종료일 다음 날 00:00) 범위, offset은 page × size")
    void dateRangeAndOffset() {
        RequestSearchCondition condition = new RequestSearchCondition(
            RequestTab.ALL, null, null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), null, 3, 20);

        RequestListQuery query = service.toQuery(condition, user(1L, Role.ADMIN));

        assertThat(query.createdFrom()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(query.createdBefore()).isEqualTo(LocalDateTime.of(2026, 12, 15, 0, 0));
        assertThat(query.offset()).isEqualTo(60);
        assertThat(query.limit()).isEqualTo(20);
    }

    @Test
    @DisplayName("기본값: page 0, size 20, 빈 검색어는 조건 없음")
    void defaults() {
        RequestSearchCondition condition = new RequestSearchCondition(
            RequestTab.ALL, null, null, null, null, "   ", null, null);

        assertThat(condition.page()).isZero();
        assertThat(condition.size()).isEqualTo(20);
        assertThat(service.toQuery(condition, user(1L, Role.ADMIN)).keywordPattern()).isNull();
    }

    @Test
    @DisplayName("검색어의 %, _, \\는 와일드카드가 아닌 글자로 찾도록 이스케이프한다")
    void keywordEscape() {
        assertThat(RequestQueryService.containsPattern("성적")).isEqualTo("%성적%");
        assertThat(RequestQueryService.containsPattern("100%")).isEqualTo("%100\\%%");
        assertThat(RequestQueryService.containsPattern("A_B")).isEqualTo("%A\\_B%");
        assertThat(RequestQueryService.containsPattern("C:\\temp")).isEqualTo("%C:\\\\temp%");
    }

    private static RequestSearchCondition condition(RequestTab tab, RequestStatus status) {
        return new RequestSearchCondition(tab, status, null, null, null, null, null, null);
    }

    private static LoginUser user(Long id, Role role) {
        Department department = mock(Department.class);
        when(department.getName()).thenReturn("부서");
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        when(user.getDepartment()).thenReturn(department);
        return LoginUser.from(user);
    }
}
