package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.common.PageResponse;
import com.jaewan.helpdesk.request.RequestStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 목록 조회 (MyBatis). 쓰기는 JPA, 목록·통계·엑셀 조회는 MyBatis로 나눈다.
 * 탭과 역할을 해석해 SQL 파라미터(RequestListQuery)로 바꾸는 일까지가 서비스의 몫이고, SQL은 받은 조건만 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestQueryService {

    private final RequestQueryMapper requestQueryMapper;
    private final Clock clock;

    public PageResponse<RequestSummaryResponse> search(RequestSearchCondition condition, LoginUser loginUser) {
        RequestListQuery query = toQuery(condition, loginUser);
        long total = requestQueryMapper.count(query);
        // 건수가 0이거나 마지막 페이지를 넘으면 목록 쿼리를 생략한다.
        List<RequestSummaryResponse> content = total > query.offset()
            ? requestQueryMapper.findPage(query)
            : List.of();
        return new PageResponse<>(content, condition.page(), condition.size(), total);
    }

    public TabCountsResponse countWaitingTabs() {
        Map<RequestStatus, Long> counts = requestQueryMapper
            .countByStatus(List.of(RequestStatus.PENDING_APPROVAL, RequestStatus.RECEIVED)).stream()
            .collect(Collectors.toMap(StatusCount::getStatus, StatusCount::getCount));
        // GROUP BY 결과에는 0건인 상태의 행이 없다.
        return new TabCountsResponse(
            counts.getOrDefault(RequestStatus.PENDING_APPROVAL, 0L),
            counts.getOrDefault(RequestStatus.RECEIVED, 0L));
    }

    RequestListQuery toQuery(RequestSearchCondition condition, LoginUser loginUser) {
        RequestTab tab = condition.tab();
        // 역할 확인은 탭 단위라서 @PreAuthorize가 아니라 여기서 한다 (요청자가 ALL 탭을 부르면 403)
        if (!tab.isAllowedFor(loginUser.getRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (condition.status() != null && !tab.isStatusFilterAllowed()) {
            throw new BusinessException(ErrorCode.STATUS_FILTER_NOT_ALLOWED);
        }

        LocalDate today = LocalDate.now(clock);
        return new RequestListQuery(
            tab == RequestTab.MY ? loginUser.getId() : null,
            tab == RequestTab.ASSIGNED_TO_ME ? loginUser.getId() : null,
            tab.statuses(),
            condition.status(),
            condition.typeId(),
            mapOrNull(condition.from(), LocalDate::atStartOfDay),
            mapOrNull(condition.to(), to -> to.plusDays(1).atStartOfDay()),
            condition.keyword() == null ? null : containsPattern(condition.keyword()),
            today,
            RequestStatus.openStatuses(),
            (long) condition.page() * condition.size(),
            condition.size());
    }

    /**
     * 제목 부분 검색용 LIKE 패턴. 사용자가 입력한 %와 _를 와일드카드가 아닌 글자로 찾도록 이스케이프한다.
     * 이스케이프하지 않으면 "100%"는 "100"으로 시작하는 모든 제목과, "A_B"는 "AXB"와도 맞는다.
     * MySQL의 기본 이스케이프 문자는 역슬래시라서 역슬래시 자체도 먼저 이스케이프한다.
     */
    static String containsPattern(String keyword) {
        String escaped = keyword
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static <T> LocalDateTime mapOrNull(T value, Function<T, LocalDateTime> mapper) {
        return value == null ? null : mapper.apply(value);
    }
}
