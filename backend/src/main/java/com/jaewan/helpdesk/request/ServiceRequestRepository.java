package com.jaewan.helpdesk.request;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 쓰기용. 목록·통계 조회는 request.query의 MyBatis 매퍼가 맡는다.
public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    // 상세 화면에 쓰는 연관(유형, 요청자, 부서, 담당자)을 한 번에 읽는다.
    // 모두 LAZY라서 fetch join 없이 응답을 만들면 연관마다 SELECT가 한 번씩 더 나간다.
    // 담당자는 배정 전에 NULL이므로 left join
    @Query("""
        select r from ServiceRequest r
        join fetch r.type
        join fetch r.requester
        join fetch r.department
        left join fetch r.assignee
        where r.id = :id
        """)
    Optional<ServiceRequest> findDetailById(@Param("id") Long id);
}
