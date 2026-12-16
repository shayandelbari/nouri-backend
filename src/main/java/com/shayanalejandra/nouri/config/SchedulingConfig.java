package com.shayanalejandra.nouri.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on @Scheduled methods (OrderScheduler: unpaid timeouts, no-shows, refund retries)
 * and binds the order time limits they use (OrderProperties).
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(OrderProperties.class)
public class SchedulingConfig {
}
