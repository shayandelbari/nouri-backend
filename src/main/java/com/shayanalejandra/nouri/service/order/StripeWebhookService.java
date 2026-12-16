package com.shayanalejandra.nouri.service.order;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.exception.BadRequestException;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Handles the events Stripe sends to POST /api/payments/stripe/webhook.
 * This is the only way an order becomes PAID: the app's word isn't trusted, Stripe's signed event is.
 * Events we don't use are accepted and ignored (Stripe only needs a 2xx answer).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StripeWebhookService {

    private final PaymentService paymentService;
    private final TransactionService transactionService;

    /** Checks the signature (400 if wrong), then acts on the event type. */
    public void handleEvent(String payload, String signatureHeader) {
        Event event = paymentService.parseWebhookEvent(payload, signatureHeader);

        switch (event.getType()) {
            case "payment_intent.succeeded" -> {
                PaymentIntent paymentIntent = paymentIntentOf(event);
                String transactionId = paymentIntent.getMetadata().get("transactionId");
                if (transactionId == null) {
                    log.warn("Payment {} has no transactionId in its metadata: not one of our orders",
                            paymentIntent.getId());
                    return;
                }
                transactionService.markPaid(transactionId, paymentIntent.getId(),
                        paymentIntent.getAmount(), paymentIntent.getCurrency());
            }
            //The order stays PENDING_PAYMENT: the client can try another card until the payment timeout
            case "payment_intent.payment_failed" ->
                    log.info("Payment {} failed", paymentIntentOf(event).getId());
            default -> log.debug("Ignored Stripe event {}", event.getType());
        }
    }

    /**
     * Help function: the PaymentIntent inside the event. getObject() is empty when the webhook's API version
     * differs from this library's; deserializeUnsafe() then reads it anyway (PaymentIntent's id, amount,
     * currency and metadata are the same in every version)
     */
    private static PaymentIntent paymentIntentOf(Event event) {
        StripeObject object = event.getDataObjectDeserializer().getObject().orElseGet(() -> {
            try {
                return event.getDataObjectDeserializer().deserializeUnsafe();
            } catch (EventDataObjectDeserializationException e) {
                throw new BadRequestException("Unreadable Stripe event " + event.getId());
            }
        });
        if (!(object instanceof PaymentIntent paymentIntent)) {
            throw new BadRequestException("Stripe event " + event.getId() + " has no payment");
        }
        return paymentIntent;
    }
}
