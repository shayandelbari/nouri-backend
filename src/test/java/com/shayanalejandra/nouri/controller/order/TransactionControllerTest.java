package com.shayanalejandra.nouri.controller.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.dto.transaction.CancelRequest;
import com.shayanalejandra.nouri.dto.transaction.PaymentResponse;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.PaymentProviderException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.security.UserRoleConverter;
import com.shayanalejandra.nouri.service.order.TransactionService;

/**
 * Controller tests for orders (see CartControllerTest for how @WebMvcTest works):
 * status codes and JSON of the payment and cancel endpoints. Business rules are in TransactionServiceTest.
 * The endpoints are @ClientOnly / @RestaurantOnly, so the fake tokens carry the role and PROFILE_COMPLETE
 * that UserRoleConverter would add in the real app.
 */
@WebMvcTest(TransactionController.class)
@Import(SecurityConfig.class)
class TransactionControllerTest {

    private static final String CLIENT = "client-1";
    private static final String RESTAURANT = "restaurant-1";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransactionService transactionService;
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
    void startPayment_returnsClientSecret() throws Exception {
        when(transactionService.startPayment("o1", CLIENT))
                .thenReturn(new PaymentResponse("o1", "secret_123", 1150, "cad"));

        mockMvc.perform(post("/api/transactions/o1/payment").with(asClient()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientSecret").value("secret_123"))
                .andExpect(jsonPath("$.amount").value(1150));
    }

    @Test
    void startPayment_stripeDown_is502_withoutStripeDetails() throws Exception {
        when(transactionService.startPayment("o1", CLIENT))
                .thenThrow(new PaymentProviderException("Could not create the payment of order o1", null));

        mockMvc.perform(post("/api/transactions/o1/payment").with(asClient()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("The payment service is not available right now. Please try again."));
    }

    @Test
    void cancel_paidOrder_is409() throws Exception {
        when(transactionService.cancelOrder("o1", CLIENT))
                .thenThrow(new ConflictException("Only unpaid orders can be cancelled"));

        mockMvc.perform(patch("/api/transactions/o1/cancel").with(asClient()))
                .andExpect(status().isConflict());
    }

    @Test
    void restaurantCancel_withoutReason_is400() throws Exception {
        mockMvc.perform(patch("/api/transactions/o1/restaurant-cancel").with(asRestaurant())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
        verifyNoInteractions(transactionService);
    }

    @Test
    void restaurantCancel_returnsCancelledOrder() throws Exception {
        when(transactionService.cancelByRestaurant(eq("o1"), any(CancelRequest.class), eq(RESTAURANT)))
                .thenReturn(order(Transaction.TransactionStatus.CANCELLED));

        mockMvc.perform(patch("/api/transactions/o1/restaurant-cancel").with(asRestaurant())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Out of bread\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }


    /** Help function: an order response with only the fields these tests read */
    private static TransactionResponse order(Transaction.TransactionStatus status) {
        return new TransactionResponse("o1", CLIENT, RESTAURANT, "branch-1", "Resto", "Downtown", List.of(),
                1000, 50, 100, 0, 1150, status, null, null, null, 1150, null, null, null, "Cancelled by the restaurant", null);
    }

    /** A verified token for CLIENT, a client with a finished profile. */
    private static JwtRequestPostProcessor asClient() {
        return jwt().jwt(token -> token.subject(CLIENT)).authorities(
                new SimpleGrantedAuthority("ROLE_CLIENT"), new SimpleGrantedAuthority(UserRoleConverter.PROFILE_COMPLETE));
    }

    /** A verified token for RESTAURANT, a restaurant with a finished profile. */
    private static JwtRequestPostProcessor asRestaurant() {
        return jwt().jwt(token -> token.subject(RESTAURANT)).authorities(
                new SimpleGrantedAuthority("ROLE_RESTAURANT"), new SimpleGrantedAuthority(UserRoleConverter.PROFILE_COMPLETE));
    }
}
