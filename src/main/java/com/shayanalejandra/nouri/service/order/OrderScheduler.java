package com.shayanalejandra.nouri.service.order;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Background work on orders (the "system" actor in TransactionService's table). Holds no rules itself:
 * each method calls TransactionService. Runs every orders.job-interval (1 minute by default),
 * counting from the end of the previous run (fixedDelay), so two runs never overlap.
 * Turned on by @EnableScheduling in SchedulingConfig.
 *
 * Lombok, gives the class a log object (@Slf4j)
 * The equivalent of manually writing this:
 * import org.slf4j.Logger;
 * import org.slf4j.LoggerFactory;
 * public class OrderService {
 *      private static final Logger log = LoggerFactory.getLogger(OrderService.class);
 * }
 */

@Slf4j
//Component is the same as service, Springboot just creates an instance at startup
@Component
@RequiredArgsConstructor //same use as other classes, writes the constructor
//so spring can inject
public class OrderScheduler {

    private final TransactionService transactionService;

    //@Scheduled(...) indicates to run the function on run() every 1m
    //after the previous one ends
    //read the value from application.yaml, or use 1m if it's missing
    @Scheduled(fixedDelayString = "${orders.job-interval:1m}")
    public void run() {
        //PENDING_PAYMENT older than orders.payment-timeout -> CANCELLED, stock back
        int expired = transactionService.expireUnpaidOrders();
        //PAID past pickupEnd -> NO_SHOW
        int noShows = transactionService.markNoShows();
        //PAID and pickup closes soon -> remind the client (once per order)
        transactionService.remindPickups();
        //CANCELLED + paid + not refunded yet (Stripe was down) -> refund
        //In case something went wrong, is gonna retry the refunds that didn't go through
        int refunds = transactionService.retryMissingRefunds();

        if (expired + noShows + refunds > 0) {
            //It's like a console write line. so just put the things that happens.
            log.info("Order job: {} unpaid cancelled, {} no-shows, {} refunds retried", expired, noShows, refunds);
        }
    }
}
