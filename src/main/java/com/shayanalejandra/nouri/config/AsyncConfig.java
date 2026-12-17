package com.shayanalejandra.nouri.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Turns on @Async methods (PushService.push): they run on a background thread,
 * so the request that triggered them answers without waiting for them.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
