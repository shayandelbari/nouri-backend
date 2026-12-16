package com.shayanalejandra.nouri.controller.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.dto.cart.CartItemRequest;
import com.shayanalejandra.nouri.dto.cart.CartResponse;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.service.order.CartService;
import com.shayanalejandra.nouri.service.order.CheckoutService;

/**
 * Controller tests: @WebMvcTest starts only the web layer (this controller, GlobalExceptionHandler, Spring Security),
 * no Firestore. The services are @MockitoBean mocks, so these tests check HTTP status codes, headers and JSON,
 * not business rules (those are in the service tests).
 * jwt() fakes a verified Firebase token; its subject is the caller's uid.
 */
@WebMvcTest(CartController.class)
@Import(SecurityConfig.class) //our rules (stateless, no CSRF, /api/** needs a token) instead of Spring's defaults
class CartControllerTest {

    private static final String CLIENT = "client-1";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CartService cartService;
    @MockitoBean
    private CheckoutService checkoutService;
    //Never called (jwt() skips token decoding), but SecurityConfig's oauth2ResourceServer needs one to start
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/api/carts/me"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cartService);
    }

    @Test
    void getCart_returnsCartJson() throws Exception {
        when(cartService.getCart(CLIENT)).thenReturn(new CartResponse(CLIENT, "branch-1", List.of(), 0));

        mockMvc.perform(get("/api/carts/me").with(jwt().jwt(token -> token.subject(CLIENT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branchId").value("branch-1"));
    }

    @Test
    void getCart_empty_is404() throws Exception {
        when(cartService.getCart(CLIENT)).thenThrow(new NotFoundException("Your cart is empty"));

        mockMvc.perform(get("/api/carts/me").with(jwt().jwt(token -> token.subject(CLIENT))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Your cart is empty"));
    }

    @Test
    void addItem_invalidBody_is400_withFieldErrors() throws Exception {
        mockMvc.perform(post("/api/carts/me/items").with(jwt().jwt(token -> token.subject(CLIENT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postingId\": \"\", \"quantity\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.postingId").exists())
                .andExpect(jsonPath("$.errors.quantity").exists());
        verifyNoInteractions(cartService);
    }

    @Test
    void addItem_otherBranch_is409() throws Exception {
        when(cartService.addItem(eq(CLIENT), any(CartItemRequest.class)))
                .thenThrow(new ConflictException("Your cart has items from another branch. Empty it before adding this one"));

        mockMvc.perform(post("/api/carts/me/items").with(jwt().jwt(token -> token.subject(CLIENT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postingId\": \"p1\", \"quantity\": 1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void addItem_noProfile_is403() throws Exception {
        when(cartService.addItem(eq(CLIENT), any(CartItemRequest.class)))
                .thenThrow(new ForbiddenException("Create your client profile first"));

        mockMvc.perform(post("/api/carts/me/items").with(jwt().jwt(token -> token.subject(CLIENT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postingId\": \"p1\", \"quantity\": 1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void removeItem_lastItem_is204() throws Exception {
        when(cartService.removeItem(CLIENT, "p1")).thenReturn(null); //null = the cart was deleted

        mockMvc.perform(delete("/api/carts/me/items/p1").with(jwt().jwt(token -> token.subject(CLIENT))))
                .andExpect(status().isNoContent());
    }

    @Test
    void checkout_is201_withLocationOfTheNewOrder() throws Exception {
        when(checkoutService.checkout(CLIENT)).thenReturn(order("order-1"));

        mockMvc.perform(post("/api/carts/me/checkout").with(jwt().jwt(token -> token.subject(CLIENT))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/transactions/order-1"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
    }


    /** Help function: a PENDING_PAYMENT order response with only the fields these tests read */
    private static TransactionResponse order(String id) {
        return new TransactionResponse(id, CLIENT, "restaurant-1", "branch-1", "Resto", "Downtown", List.of(),
                1000, 50, 100, 0, 1150, Transaction.TransactionStatus.PENDING_PAYMENT, "123456",
                null, 0, null, null, null, null, null);
    }
}
