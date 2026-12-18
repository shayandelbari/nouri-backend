package com.shayanalejandra.nouri.service.catalogue;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Background work on postings. Same pattern as OrderScheduler: it holds no rules, it only calls the service.
 * Runs every postings.job-interval (5 minutes by default), counting from the end of the previous run.
 * That's often enough: carts, checkout and the clients' lists check the expiry date themselves.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PostingScheduler {

    private final PostingService postingService;

    @Scheduled(fixedDelayString = "${postings.job-interval:5m}")
    public void run() {
        int expired = postingService.expirePostings();
        if (expired > 0) {
            log.info("Posting job: {} expired", expired);
        }
    }
}
