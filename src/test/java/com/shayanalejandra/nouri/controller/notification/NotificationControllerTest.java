package com.shayanalejandra.nouri.controller.notification;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.dto.notification.NotificationResponse;
import com.shayanalejandra.nouri.dto.notification.UnreadCountResponse;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/**
 * Controller tests for /api/me/notifications (same setup as CartControllerTest).
 * The tokens have no role (authorities()), like a suspended account: the inbox must still work.
 */
@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {

    private static final String UID = "uid-1";
    private static final String CREATED_AT = "2026-12-16T21:00:00.123456Z";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;
    //Never called, but SecurityConfig needs them to start (see ClientControllerTest)
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ClientRepository clientRepository;
    @MockitoBean
    private RestaurantRepository restaurantRepository;

    @Test
    void getMyNotifications_defaults_firstPageOf20() throws Exception {
        when(notificationService.getMyNotifications(UID, null, 20)).thenReturn(List.of(
                new NotificationResponse("n1", NotificationType.NEW_ORDER, "New order", "2 items",
                        new NotificationResponse.TargetResponse(TargetType.ORDER, "o1"), false,
                        Instant.parse(CREATED_AT))));

        mockMvc.perform(get("/api/me/notifications").with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("NEW_ORDER"))
                .andExpect(jsonPath("$[0].target.type").value("ORDER"))
                .andExpect(jsonPath("$[0].target.id").value("o1"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].createdAt").value(CREATED_AT));
    }

    @Test
    void getMyNotifications_createdAtCanBeSentBackAsBefore() throws Exception {
        mockMvc.perform(get("/api/me/notifications").param("before", CREATED_AT).param("limit", "5")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isOk());
        verify(notificationService).getMyNotifications(UID, Instant.parse(CREATED_AT), 5);
    }

    @Test
    void getMyNotifications_badBefore_is400() throws Exception {
        mockMvc.perform(get("/api/me/notifications").param("before", "yesterday")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(notificationService);
    }

    @Test
    void getMyUnreadCount_isOk() throws Exception {
        when(notificationService.getMyUnreadCount(UID)).thenReturn(new UnreadCountResponse(3));

        mockMvc.perform(get("/api/me/notifications/unread-count")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));
    }

    @Test
    void markRead_is204_usingUidFromToken() throws Exception {
        mockMvc.perform(patch("/api/me/notifications/n1/read")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isNoContent());
        verify(notificationService).markRead("n1", UID);
    }

    @Test
    void markRead_someoneElses_is403() throws Exception {
        doThrow(new ForbiddenException("This notification belongs to someone else"))
                .when(notificationService).markRead("n1", UID);

        mockMvc.perform(patch("/api/me/notifications/n1/read")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isForbidden());
    }

    @Test
    void markAllRead_is204() throws Exception {
        mockMvc.perform(patch("/api/me/notifications/read")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isNoContent());
        verify(notificationService).markAllRead(UID);
    }

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/api/me/notifications"))
                .andExpect(status().isUnauthorized());
    }
}
