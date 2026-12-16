package com.shayanalejandra.nouri.service.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.exception.BadRequestException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.PaymentIntent;

/**
 * Unit tests for the Stripe webhook: a bad signature changes nothing, payment_intent.succeeded marks the order paid,
 * other events are ignored. The Event is a mock: building a signed one would need Stripe's secret.
 */
@ExtendWith(MockitoExtension.class)
class StripeWebhookServiceTest {

    @Mock
    private PaymentService paymentService;
    @Mock
    private TransactionService transactionService;

    @InjectMocks
    private StripeWebhookService stripeWebhookService;

    @Test
    void badSignature_isBadRequest_andChangesNothing() {
        when(paymentService.parseWebhookEvent("{}", "bad"))
                .thenThrow(new BadRequestException("Invalid Stripe signature"));

        assertThatThrownBy(() -> stripeWebhookService.handleEvent("{}", "bad")).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(transactionService);
    }

    @Test
    void paymentSucceeded_marksTheOrderPaid() {
        stubEvent("payment_intent.succeeded", paymentIntent(Map.of("transactionId", "o1")));

        stripeWebhookService.handleEvent("{}", "sig");

        verify(transactionService).markPaid("o1", "pi_123", 1150L, "cad");
    }

    @Test
    void paymentSucceeded_withoutOurMetadata_isIgnored() {
        stubEvent("payment_intent.succeeded", paymentIntent(Map.of()));

        stripeWebhookService.handleEvent("{}", "sig");

        verify(transactionService, never()).markPaid(anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void otherEvents_areIgnored() {
        Event event = mock(Event.class);
        when(event.getType()).thenReturn("customer.created");
        when(paymentService.parseWebhookEvent("{}", "sig")).thenReturn(event);

        stripeWebhookService.handleEvent("{}", "sig");

        verifyNoInteractions(transactionService);
    }


    /** Help function: a verified event of this type carrying this PaymentIntent */
    private void stubEvent(String type, PaymentIntent paymentIntent) {
        Event event = mock(Event.class);
        EventDataObjectDeserializer deserializer = mock(EventDataObjectDeserializer.class);
        when(event.getType()).thenReturn(type);
        when(event.getDataObjectDeserializer()).thenReturn(deserializer);
        when(deserializer.getObject()).thenReturn(Optional.of(paymentIntent));
        when(paymentService.parseWebhookEvent("{}", "sig")).thenReturn(event);
    }

    /** Help function: PaymentIntent pi_123 for 11.50 CAD with this metadata */
    private static PaymentIntent paymentIntent(Map<String, String> metadata) {
        PaymentIntent paymentIntent = new PaymentIntent();
        paymentIntent.setId("pi_123");
        paymentIntent.setAmount(1150L);
        paymentIntent.setCurrency("cad");
        paymentIntent.setMetadata(new HashMap<>(metadata));
        return paymentIntent;
    }
}
