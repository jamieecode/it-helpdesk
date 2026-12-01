package com.jaewan.helpdesk.request;

import org.springframework.data.jpa.repository.JpaRepository;

// 쓰기용. 목록·통계 조회는 request.query의 MyBatis 매퍼가 맡는다.
public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {
}
