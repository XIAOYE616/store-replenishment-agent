package com.storeops.replenishment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
class FixedStoreClock {

    @Bean
    @Primary
    Clock testClock() {
        return Clock.fixed(Instant.parse("2026-12-08T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    }
}
