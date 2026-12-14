package com.jaewan.helpdesk.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClockConfigTest {

    @Test
    @DisplayName("'지금'은 한국 시간, 소수 초 없음 (DATETIME 반올림으로 DB 값이 Java 값보다 늦어지지 않게)")
    void secondsPrecisionInSeoul() {
        ClockConfig config = new ClockConfig();
        Clock clock = config.clock();

        assertThat(clock.getZone()).isEqualTo(ClockConfig.ZONE);
        assertThat(LocalDateTime.now(clock).getNano()).isZero();
        assertThat(config.auditingDateTimeProvider(clock).getNow())
            .hasValueSatisfying(now -> assertThat(((LocalDateTime) now).getNano()).isZero());
    }
}
