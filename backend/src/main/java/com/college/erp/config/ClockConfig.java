package com.college.erp.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One clock for schedule decisions.
 *
 * <p>Publishing decides which dates to generate from "today", so the date has to be injectable:
 * a unit test must be able to pin it instead of asserting against a moving wall clock.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock utcClock() {
        return Clock.systemUTC();
    }
}
