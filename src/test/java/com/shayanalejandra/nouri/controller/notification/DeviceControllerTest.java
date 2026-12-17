package com.shayanalejandra.nouri.controller.notification;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.notification.DeviceService;

/** Controller tests for /api/me/devices (same setup as NotificationControllerTest). */
@WebMvcTest(DeviceController.class)
@Import(SecurityConfig.class)
class DeviceControllerTest {

    private static final String UID = "uid-1";
    private static final String DEVICE = "cXyZ_12-abcDEF34567890";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeviceService deviceService;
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
    void registerDevice_is204_usingUidFromToken() throws Exception {
        mockMvc.perform(put("/api/me/devices/" + DEVICE)
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isNoContent());
        verify(deviceService).registerDevice(UID, DEVICE);
    }

    @Test
    void registerDevice_invalidId_is400() throws Exception {
        doThrow(new BadRequestException("This isn't a valid Firebase Installation ID"))
                .when(deviceService).registerDevice(UID, "a:b");

        mockMvc.perform(put("/api/me/devices/a:b")
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void removeDevice_is204() throws Exception {
        mockMvc.perform(delete("/api/me/devices/" + DEVICE)
                        .with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isNoContent());
        verify(deviceService).removeDevice(UID, DEVICE);
    }

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(put("/api/me/devices/" + DEVICE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(deviceService);
    }
}
