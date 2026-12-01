package com.jaewan.helpdesk.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    // 로그인 시 부서명까지 한 번에 읽는다 (세션에 담을 LoginUser를 만들 때 지연 로딩이 일어나지 않게)
    @Query("select u from User u join fetch u.department where u.loginId = :loginId")
    Optional<User> findWithDepartmentByLoginId(@Param("loginId") String loginId);
}
