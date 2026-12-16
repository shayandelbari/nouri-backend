package com.shayanalejandra.nouri.controller.identity;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.dto.user.MeResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/**
 * Controller tests for /api/me (same setup as CartControllerTest): status codes, and that the uid and email
 * are taken from the token, never from the body.
 */
@WebMvcTest(MeController.class)
@Import(SecurityConfig.class)
class MeControllerTest {

    private static final String UID = "uid-1";
    private static final String EMAIL = "a@b.com";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    //Also never called (jwt() sets the roles itself), but SecurityConfig's UserRoleConverter needs them to start
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ClientRepository clientRepository;
    @MockitoBean
    private RestaurantRepository restaurantRepository;

    @Test
    void createMe_is201_usingUidAndEmailFromToken() throws Exception {
        when(userService.createMe(eq(UID), eq(EMAIL), any(CreateMeRequest.class)))
                .thenReturn(new MeResponse(UID, EMAIL, User.UserRole.CLIENT, User.AccountStatus.ACTIVE, false, null));

        mockMvc.perform(post("/api/me").with(jwt().jwt(token -> token.subject(UID).claim("email", EMAIL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"CLIENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/me"))
                .andExpect(jsonPath("$.role").value("CLIENT"));
    }

    @Test
    void createMe_adminRole_is400() throws Exception {
        //ADMIN isn't a SignupRole, so the JSON can't be read
        mockMvc.perform(post("/api/me").with(jwt().jwt(token -> token.subject(UID).claim("email", EMAIL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ADMIN\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userService);
    }

    @Test
    void createMe_missingRole_is400() throws Exception {
        mockMvc.perform(post("/api/me").with(jwt().jwt(token -> token.subject(UID).claim("email", EMAIL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").value("role is required"));
    }

    @Test
    void createMe_twice_is409() throws Exception {
        when(userService.createMe(eq(UID), eq(EMAIL), any(CreateMeRequest.class)))
                .thenThrow(new ConflictException("An account already exists for this user"));

        mockMvc.perform(post("/api/me").with(jwt().jwt(token -> token.subject(UID).claim("email", EMAIL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"CLIENT\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void getMe_noAccount_is404() throws Exception {
        when(userService.getMe(UID)).thenThrow(new NotFoundException("No account for this user yet"));

        mockMvc.perform(get("/api/me").with(jwt().jwt(token -> token.subject(UID))))
                .andExpect(status().isNotFound());
    }
}
