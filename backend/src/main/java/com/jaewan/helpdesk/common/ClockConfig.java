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

    @Bean
    public Clock clock() {
        return Clock.system(ZONE);
    }

    // JPA Auditing(created_at, updated_at)도 같은 Clock을 쓴다. 지정하지 않으면 JVM 기본 시간대로 찍힌다.
    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(LocalDateTime.now(clock));
    }
}
