package com.shayanalejandra.nouri.controller.order;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.order.StripeWebhookService;

/**
 * Controller tests for the Stripe webhook (see CartControllerTest for how @WebMvcTest works):
 * it's reachable without a Firebase token, and a bad signature is a 400.
 */
@WebMvcTest(StripeWebhookController.class)
@Import(SecurityConfig.class)
class StripeWebhookControllerTest {

    private static final String URL = "/api/payments/stripe/webhook";
    private static final String BODY = "{\"type\":\"payment_intent.succeeded\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StripeWebhookService stripeWebhookService;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    //Never called (jwt() sets the roles itself), but SecurityConfig's UserRoleConverter needs them to start
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ClientRepository clientRepository;
    @MockitoBean
    private RestaurantRepository restaurantRepository;

    @Test
    void noFirebaseToken_isAllowed_andPassesTheRawBodyAndSignature() throws Exception {
        mockMvc.perform(post(URL).header("Stripe-Signature", "t=1,v1=abc")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
        verify(stripeWebhookService).handleEvent(BODY, "t=1,v1=abc");
    }

    @Test
    void badSignature_is400() throws Exception {
        doThrow(new BadRequestException("Invalid Stripe signature"))
                .when(stripeWebhookService).handleEvent(BODY, "wrong");

        mockMvc.perform(post(URL).header("Stripe-Signature", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
    }
}
