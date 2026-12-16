package com.shayanalejandra.nouri.service.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;

/**
 * Unit tests for UserService: the repositories are Mockito mocks, so nothing touches Firestore.
 * when(...).thenReturn(...) decides what a repository "finds"; verify(...) checks what the service called.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String UID = "uid-1";

    @Mock
    private UserRepository userRepository;
    @Mock
    private ClientRepository clientRepository;
    @Mock
    private RestaurantRepository restaurantRepository;

    //@InjectMocks builds the real UserService and passes the mocks above into its constructor
    @InjectMocks
    private UserService userService;

    // -- createMe / getMe --

    @Test
    void createMe_secondAccountForSameUid_isConflict() {
        when(userRepository.create(eq(UID), any(User.class)))
                .thenThrow(new DocumentAlreadyExistsException("users/uid-1 already exists", null));

        assertThatThrownBy(() -> userService.createMe(UID, "a@b.com",
                new CreateMeRequest(CreateMeRequest.SignupRole.CLIENT)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getMe_noAccount_isNotFound() {
        when(userRepository.findById(UID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getMe(UID)).isInstanceOf(NotFoundException.class);
    }

    // -- requireRole --

    @Test
    void requireRole_noAccount_isForbidden() {
        when(userRepository.findById(UID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.requireRole(UID, User.UserRole.CLIENT))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void requireRole_wrongRole_isForbidden() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.RESTAURANT)));

        assertThatThrownBy(() -> userService.requireRole(UID, User.UserRole.CLIENT))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void requireRole_rightRole_returnsUser_withoutCheckingProfiles() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.CLIENT)));

        assertThat(userService.requireRole(UID, User.UserRole.CLIENT).getRole()).isEqualTo(User.UserRole.CLIENT);
        //Role only: profile creation relies on this, since the profile doesn't exist yet
        verifyNoInteractions(clientRepository, restaurantRepository);
    }

    // -- requireProfile --

    @Test
    void requireProfile_clientWithProfile_returnsUser() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.CLIENT)));
        when(clientRepository.existsById(UID)).thenReturn(true);

        assertThat(userService.requireProfile(UID, User.UserRole.CLIENT).getRole()).isEqualTo(User.UserRole.CLIENT);
        verify(restaurantRepository, never()).existsById(anyString());
    }

    @Test
    void requireProfile_clientWithoutProfile_isForbidden() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.CLIENT)));
        when(clientRepository.existsById(UID)).thenReturn(false);

        assertThatThrownBy(() -> userService.requireProfile(UID, User.UserRole.CLIENT))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("profile");
    }

    @Test
    void requireProfile_restaurantChecksRestaurantsCollection() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.RESTAURANT)));
        when(restaurantRepository.existsById(UID)).thenReturn(false);

        assertThatThrownBy(() -> userService.requireProfile(UID, User.UserRole.RESTAURANT))
                .isInstanceOf(ForbiddenException.class);
        verify(clientRepository, never()).existsById(anyString());
    }

    @Test
    void requireProfile_wrongRole_isForbidden_beforeLookingForProfile() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.RESTAURANT)));

        assertThatThrownBy(() -> userService.requireProfile(UID, User.UserRole.CLIENT))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(clientRepository, restaurantRepository);
    }

    @Test
    void requireProfile_admin_isRefused_adminsUseRequireRole() {
        when(userRepository.findById(UID)).thenReturn(Optional.of(user(User.UserRole.ADMIN)));

        assertThatThrownBy(() -> userService.requireProfile(UID, User.UserRole.ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
    }


    /** Help function: a stored account with this role */
    private static User user(User.UserRole role) {
        User user = new User(null, "a@b.com", role);
        user.setId(UID);
        return user;
    }
}
