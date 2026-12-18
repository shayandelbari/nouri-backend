package com.shayanalejandra.nouri.service.notification;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Background work on notifications: deletes the old ones. Holds no rules itself (same idea as OrderScheduler).
 * Runs one minute after the server starts, then every 24 hours. Not at a fixed hour (cron): a server that is
 * switched off at that hour would never clean up.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private final NotificationService notificationService;

    @Scheduled(initialDelayString = "1m", fixedDelayString = "24h")
    public void run() {
        int deleted = notificationService.deleteExpired();
        if (deleted > 0) {
            log.info("Notification job: {} expired notifications deleted", deleted);
        }
    }
}
