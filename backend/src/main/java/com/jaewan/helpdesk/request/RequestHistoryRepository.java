package com.jaewan.helpdesk.request;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RequestHistoryRepository extends JpaRepository<RequestHistory, Long> {

    // 상세 화면의 이력 목록 (최신순, openapi listHistory 기준)
    // 이력마다 처리자·이전/이후 담당자 이름이 필요하다. fetch join이 없으면 이력 N건에 사용자 SELECT가 따로 나간다(N+1).
    // 이전·이후 담당자는 배정 이력에만 있으므로 left join
    @Query("""
        select h from RequestHistory h
        join fetch h.actor
        left join fetch h.fromAssignee
        left join fetch h.toAssignee
        where h.request.id = :requestId
        order by h.id desc
        """)
    List<RequestHistory> findAllWithUsersByRequestId(@Param("requestId") Long requestId);

    // 처리 결과 = 가장 최근 COMPLETED 이력의 content (재요청 후 다시 완료하면 새 결과)
    Optional<RequestHistory> findFirstByRequestIdAndEventTypeOrderByIdDesc(Long requestId, EventType eventType);
}
