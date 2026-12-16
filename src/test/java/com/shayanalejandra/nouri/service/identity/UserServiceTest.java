package com.shayanalejandra.nouri.service.identity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.FirestoreAccessException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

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
    private FirebaseAuthService firebaseAuthService;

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

    // -- deleteAccount --

    @Test
    void deleteAccount_deletesUserDocument_thenSignInAccount() {
        userService.deleteAccount(UID);

        InOrder order = inOrder(userRepository, firebaseAuthService);
        order.verify(userRepository).deleteById(UID);
        order.verify(firebaseAuthService).deleteUser(UID);
    }

    @Test
    void deleteAccount_documentDeleteFails_keepsSignInAccount_soTheUserCanRetry() {
        doThrow(new FirestoreAccessException("Firestore call failed", null)).when(userRepository).deleteById(UID);

        assertThatThrownBy(() -> userService.deleteAccount(UID)).isInstanceOf(FirestoreAccessException.class);
        verifyNoInteractions(firebaseAuthService);
    }
}
