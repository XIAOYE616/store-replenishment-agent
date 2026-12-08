package com.storeops.replenishment;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ReplenishmentApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReplenishmentApplication.class, args);
    }

    @Bean
    Clock storeClock() {
        return Clock.system(ZoneId.of("Asia/Shanghai"));
    }
}
