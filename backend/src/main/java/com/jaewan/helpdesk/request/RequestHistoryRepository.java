package com.jaewan.helpdesk.request;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestHistoryRepository extends JpaRepository<RequestHistory, Long> {

    // 상세 화면의 이력 목록 (최신순, openapi listHistory 기준)
    List<RequestHistory> findByRequestIdOrderByIdDesc(Long requestId);

    // 처리 결과 = 가장 최근 COMPLETED 이력의 content (재요청 후 다시 완료하면 새 결과)
    Optional<RequestHistory> findFirstByRequestIdAndEventTypeOrderByIdDesc(Long requestId, EventType eventType);
}
