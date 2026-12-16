package com.shayanalejandra.nouri.controller.order;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.service.order.StripeWebhookService;

import lombok.RequiredArgsConstructor;

/**
 * Stripe calls this when a payment succeeds or fails. It has no Firebase token (SecurityConfig lets it through);
 * instead every call is signed by Stripe, and the signature is checked before anything is read (400 if wrong).
 * The body is taken as the raw String: the signature is computed on the exact bytes Stripe sent,
 * so it must not be parsed into an object first.
 * Register this URL in the Stripe dashboard (or "stripe listen --forward-to localhost:8080/api/payments/stripe/webhook").
 */
@RestController
@RequestMapping("/api/payments/stripe")
@RequiredArgsConstructor
public class StripeWebhookController {

    private final StripeWebhookService stripeWebhookService;

    /** 200 once handled (or ignored). Any other answer makes Stripe send the event again later. */
    @PostMapping("/webhook")
    public ResponseEntity<Void> handleWebhook(@RequestBody String payload,
                                              @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        stripeWebhookService.handleEvent(payload, signature);
        return ResponseEntity.ok().build();
    }
}
