package com.shayanalejandra.nouri.controller.storage;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;

import com.shayanalejandra.nouri.config.SecurityConfig;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.storage.StorageService;

/**
 * Controller tests for POST /api/images (same setup as ClientControllerTest): status codes,
 * who may upload, and that the uid comes from the token.
 */
@WebMvcTest(ImageController.class)
@Import(SecurityConfig.class)
class ImageControllerTest {

    private static final String UID = "restaurant-1";
    private static final MockMultipartFile FILE =
            new MockMultipartFile("file", "logo.png", "image/png", new byte[]{1, 2, 3});

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StorageService storageService;
    //Never called (jwt() skips token decoding and sets the roles itself), but SecurityConfig needs them to start
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ClientRepository clientRepository;
    @MockitoBean
    private RestaurantRepository restaurantRepository;

    @Test
    void uploadImage_restaurantWithoutProfileYet_is201_withPathAndUrl() throws Exception {
        //@RestaurantOnboarding: no PROFILE_COMPLETE needed, the logo comes before the profile
        when(storageService.uploadImage(eq(UID), any(MultipartFile.class)))
                .thenReturn(new Image("images/restaurant-1/a.png", "https://example.test/a.png"));

        mockMvc.perform(multipart("/api/images").file(FILE)
                        .with(jwt().jwt(token -> token.subject(UID))
                                .authorities(new SimpleGrantedAuthority("ROLE_RESTAURANT"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imagePath").value("images/restaurant-1/a.png"))
                .andExpect(jsonPath("$.url").value("https://example.test/a.png"));
    }

    @Test
    void uploadImage_notAnImage_is400() throws Exception {
        when(storageService.uploadImage(eq(UID), any(MultipartFile.class)))
                .thenThrow(new BadRequestException("Only JPG, PNG or WEBP images are accepted"));

        mockMvc.perform(multipart("/api/images").file(FILE)
                        .with(jwt().jwt(token -> token.subject(UID))
                                .authorities(new SimpleGrantedAuthority("ROLE_RESTAURANT"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadImage_client_is403() throws Exception {
        mockMvc.perform(multipart("/api/images").file(FILE)
                        .with(jwt().jwt(token -> token.subject(UID))
                                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(storageService);
    }

    @Test
    void uploadImage_noToken_is401() throws Exception {
        mockMvc.perform(multipart("/api/images").file(FILE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(storageService);
    }
}
