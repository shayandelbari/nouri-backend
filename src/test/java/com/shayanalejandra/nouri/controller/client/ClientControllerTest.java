package com.shayanalejandra.nouri.controller.client;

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
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.exception.AuthProviderException;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.security.UserRoleConverter;
import com.shayanalejandra.nouri.service.client.ClientService;

/**
 * Controller tests for /api/clients/me (same setup as CartControllerTest): status codes,
 * and that the uid comes from the token.
 * DELETE has no role annotation (see ClientController.deleteClientAccount), so its tests use a token
 * with no role at all, like a retry after users/{uid} was already deleted.
 */
@WebMvcTest(ClientController.class)
@Import(SecurityConfig.class)
class ClientControllerTest {

    private static final String UID = "client-1";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClientService clientService;
    //Never called (jwt() skips token decoding), but SecurityConfig's oauth2ResourceServer needs one to start
    @MockitoBean
    private JwtDecoder jwtDecoder;
    //Also never called (jwt() sets the roles itself), but SecurityConfig's UserRoleConverter needs them to start
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ClientRepository clientRepository;
    @MockitoBean
    private RestaurantRepository restaurantRepository;

    // -- PUT (@ClientOnly) --

    @Test
    void updateClientProfile_clientWithoutProfile_is403() throws Exception {
        mockMvc.perform(put("/api/clients/me")
                        .with(jwt().jwt(token -> token.subject(UID))
                                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ale\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(clientService);
    }

    // -- DELETE (no role annotation) --

    @Test
    void deleteClientAccount_is204_usingUidFromToken() throws Exception {
        mockMvc.perform(delete("/api/clients/me").with(jwt().jwt(token -> token.subject(UID))
                        .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"),
                                new SimpleGrantedAuthority(UserRoleConverter.PROFILE_COMPLETE))))
                .andExpect(status().isNoContent());
        verify(clientService).deleteClientAccount(UID);
    }

    @Test
    void deleteClientAccount_callerWithNoRole_stillReachesService_soARetryCanFinish() throws Exception {
        //No authorities: what UserRoleConverter gives when users/{uid} is already gone
        mockMvc.perform(delete("/api/clients/me").with(jwt().jwt(token -> token.subject(UID)).authorities()))
                .andExpect(status().isNoContent());
        verify(clientService).deleteClientAccount(UID);
    }

    @Test
    void deleteClientAccount_notAClient_is403() throws Exception {
        //The role check is in the service for this endpoint
        doThrow(new ForbiddenException("Only a CLIENT account can be deleted here"))
                .when(clientService).deleteClientAccount(UID);

        mockMvc.perform(delete("/api/clients/me").with(jwt().jwt(token -> token.subject(UID))
                        .authorities(new SimpleGrantedAuthority("ROLE_RESTAURANT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteClientAccount_orderInProgress_is409() throws Exception {
        doThrow(new ConflictException("You have an order in progress"))
                .when(clientService).deleteClientAccount(UID);

        mockMvc.perform(delete("/api/clients/me").with(jwt().jwt(token -> token.subject(UID))))
                .andExpect(status().isConflict());
    }

    @Test
    void deleteClientAccount_firebaseAuthDown_is502() throws Exception {
        doThrow(new AuthProviderException("Could not delete the Firebase Auth account", null))
                .when(clientService).deleteClientAccount(UID);

        mockMvc.perform(delete("/api/clients/me").with(jwt().jwt(token -> token.subject(UID))))
                .andExpect(status().isBadGateway());
    }

    @Test
    void deleteClientAccount_noToken_is401() throws Exception {
        mockMvc.perform(delete("/api/clients/me"))
                .andExpect(status().isUnauthorized());
    }
}
