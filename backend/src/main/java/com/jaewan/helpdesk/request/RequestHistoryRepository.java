package com.jaewan.helpdesk.request;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestHistoryRepository extends JpaRepository<RequestHistory, Long> {

    // 상세 화면의 이력 목록 (최신순, openapi listHistory 기준)
    List<RequestHistory> findByRequestIdOrderByIdDesc(Long requestId);
}
