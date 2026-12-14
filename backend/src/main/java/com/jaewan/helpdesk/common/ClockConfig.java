package com.jaewan.helpdesk.common;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;

/**
 * '오늘'과 '지금'은 모두 이 Clock에서 구한다 (SQL의 CURDATE()·NOW()를 쓰지 않는 규칙).
 * 서버(EC2) 기본 시간대가 UTC여도 한국 시간 기준으로 계산되고, 테스트에서는 시각을 고정한 Clock으로 바꿀 수 있다.
 */
@Configuration
public class ClockConfig {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    /**
     * 초 단위로 끊는 시계. 시각 컬럼이 DATETIME(소수 초 없음)이고 MySQL은 소수 초를 버리지 않고 "반올림"한다.
     * 밀리초가 남은 시각을 저장하면 DB 값이 Java 값보다 최대 0.5초 늦어질 수 있다.
     * 그러면 같은 초 안에 재개 → 완료할 때 "종료 시각 < 시작 시각"이 되거나, 완료 직후 재요청 기한 검사가 틀어진다.
     */
    @Bean
    public Clock clock() {
        return Clock.tickSeconds(ZONE);
    }

    // JPA Auditing(created_at, updated_at)도 같은 Clock을 쓴다. 지정하지 않으면 JVM 기본 시간대로 찍힌다.
    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(LocalDateTime.now(clock));
    }
}
