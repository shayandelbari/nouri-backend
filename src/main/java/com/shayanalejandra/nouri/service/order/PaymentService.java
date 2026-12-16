package com.shayanalejandra.nouri.service.order;

import java.util.Set;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.config.StripeProperties;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.PaymentProviderException;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;

import lombok.RequiredArgsConstructor;

/**
 * The only class that talks to Stripe. It holds no order rules: TransactionService decides
 * when to charge, cancel or refund, and calls these methods (the same way services call repositories).
 * Every StripeException becomes a PaymentProviderException (502), so callers don't need try/catch.
 *
 * Stripe words used here:
 * - PaymentIntent: one payment attempt for one order. The app confirms it with its clientSecret,
 *   then Stripe tells us the result through the webhook (StripeWebhookService).
 * - Idempotency key: if the same request is sent twice with the same key (retry, double click),
 *   Stripe does it once and returns the first result. So an order can never get two payments or two refunds.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    //A PaymentIntent in these statuses has (or is about to have) the money: it can't be cancelled anymore
    private static final Set<String> NOT_CANCELLABLE = Set.of("succeeded", "processing");

    //Stripe's library (from dependencies)
    private final StripeClient stripeClient;
    //Holds keys, webhook secret and currency.
    private final StripeProperties stripeProperties;

    /**
     * Creates the PaymentIntent for an order's total. The order id goes in the metadata,
     * so the webhook knows which order was paid. Same order = same idempotency key = same PaymentIntent.
     */
    public PaymentIntent createPaymentIntent(Transaction transaction) {
        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(transaction.getTotal()) //cents
                .setCurrency(stripeProperties.currency())
                //Lets Stripe offer the payment methods turned on in the dashboard (cards, Apple/Google Pay...)
                .setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                        .setEnabled(true).build())
                .putMetadata("transactionId", transaction.getId())
                .putMetadata("clientId", transaction.getClientId())
                .build();
        try {
            return stripeClient.v1().paymentIntents().create(params,
                    idempotencyKey("payment-intent-" + transaction.getId()));
        } catch (StripeException e) {
            throw new PaymentProviderException("Could not create the payment of order " + transaction.getId(), e);
        }
    }

    /** The PaymentIntent as Stripe has it now (status, clientSecret...). */
    public PaymentIntent retrievePaymentIntent(String paymentIntentId) {
        try {
            return stripeClient.v1().paymentIntents().retrieve(paymentIntentId);
        } catch (StripeException e) {
            throw new PaymentProviderException("Could not read payment " + paymentIntentId, e);
        }
    }

    /**
     * Cancels a payment that hasn't gone through, so the client can't pay for a cancelled order.
     * Returns false if it's too late: the money is already captured or being processed
     * (the webhook will then report it, and the order is handled there).
     */
    public boolean cancelPaymentIntent(String paymentIntentId) {
        PaymentIntent paymentIntent = retrievePaymentIntent(paymentIntentId);
        if (NOT_CANCELLABLE.contains(paymentIntent.getStatus())) {
            return false;
        }
        if ("canceled".equals(paymentIntent.getStatus())) {
            return true; //already done (e.g. a retry)
        }
        try {
            stripeClient.v1().paymentIntents().cancel(paymentIntentId);
            return true;
        } catch (StripeException e) {
            throw new PaymentProviderException("Could not cancel payment " + paymentIntentId, e);
        }
    }

    /**
     * Gives money back to the client's card. amount in cents (partial refunds allowed).
     * refundKey must be unique per refund (e.g. "cancel-{orderId}"): a retry with the same key never refunds twice.
     */
    public Refund refund(String paymentIntentId, long amount, String refundKey) {
        RefundCreateParams params = RefundCreateParams.builder()
                .setPaymentIntent(paymentIntentId)
                .setAmount(amount)
                .setReason(RefundCreateParams.Reason.REQUESTED_BY_CUSTOMER)
                .build();
        try {
            return stripeClient.v1().refunds().create(params, idempotencyKey(refundKey));
        } catch (StripeException e) {
            throw new PaymentProviderException("Could not refund payment " + paymentIntentId, e);
        }
    }

    /**
     * Checks that a webhook call really comes from Stripe (its Stripe-Signature header is signed with
     * our webhook secret) and reads the event. 400 if the signature is missing or wrong.
     */
    public Event parseWebhookEvent(String payload, String signatureHeader) {
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new BadRequestException("Missing Stripe-Signature header");
        }
        try {
            return stripeClient.constructEvent(payload, signatureHeader, stripeProperties.webhookSecret());
        } catch (SignatureVerificationException e) {
            throw new BadRequestException("Invalid Stripe signature");
        }
    }

    /** Help function: request options carrying an idempotency key */
    private static RequestOptions idempotencyKey(String key) {
        return RequestOptions.builder().setIdempotencyKey(key).build();
    }
}
