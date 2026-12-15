package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 매퍼에 넘기는 SQL 파라미터. 탭·역할·'오늘'을 서비스가 해석해서 SQL이 그대로 쓸 값만 담는다.
 * null인 조건은 XML의 <if>에서 빠진다.
 */
public record RequestListQuery(
    Long requesterId,                  // MY 탭: 본인 요청만
    Long assigneeId,                   // ASSIGNED_TO_ME 탭: 나에게 배정된 것만
    List<RequestStatus> tabStatuses,   // 탭이 정한 상태 (대기 탭, 나에게 배정됨)
    RequestStatus status,              // 상태 필터
    Long typeId,
    LocalDateTime createdFrom,         // 등록일 시작 00:00 (포함)
    LocalDateTime createdBefore,       // 등록일 종료 다음 날 00:00 (미포함)
    String keywordPattern,             // LIKE 패턴, % _ \ 이스케이프 완료
    LocalDate today,                   // 지연 계산 기준. SQL의 CURDATE()를 쓰지 않는다
    List<RequestStatus> openStatuses,  // 지연 계산의 미완료 5개
    long offset,                       // page * size. long이라 큰 page 번호에도 넘치지 않는다
    int limit
) {
}
