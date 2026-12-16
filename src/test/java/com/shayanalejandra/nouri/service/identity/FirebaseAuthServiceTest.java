package com.shayanalejandra.nouri.service.identity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.shayanalejandra.nouri.exception.AuthProviderException;

/** Unit tests for FirebaseAuthService: FirebaseAuth is a Mockito mock, so nothing reaches Firebase. */
@ExtendWith(MockitoExtension.class)
class FirebaseAuthServiceTest {

    private static final String UID = "uid-1";

    @Mock
    private FirebaseAuth firebaseAuth;

    @InjectMocks
    private FirebaseAuthService firebaseAuthService;

    @Test
    void deleteUser_deletesTheSignInAccount() throws Exception {
        firebaseAuthService.deleteUser(UID);

        verify(firebaseAuth).deleteUser(UID);
    }

    @Test
    void deleteUser_alreadyDeleted_isIgnored_soRetriesSucceed() throws Exception {
        doThrow(authError(AuthErrorCode.USER_NOT_FOUND)).when(firebaseAuth).deleteUser(UID);

        assertThatCode(() -> firebaseAuthService.deleteUser(UID)).doesNotThrowAnyException();
    }

    @Test
    void deleteUser_otherFirebaseError_isAuthProviderException() throws Exception {
        //null AuthErrorCode = an error that isn't about the account itself (network, permissions...)
        doThrow(authError(null)).when(firebaseAuth).deleteUser(UID);

        assertThatThrownBy(() -> firebaseAuthService.deleteUser(UID)).isInstanceOf(AuthProviderException.class);
    }

    /** Help function: a FirebaseAuthException with this AuthErrorCode (mocked: its constructor needs HTTP details) */
    private static FirebaseAuthException authError(AuthErrorCode code) {
        FirebaseAuthException error = mock(FirebaseAuthException.class);
        when(error.getAuthErrorCode()).thenReturn(code);
        return error;
    }
}
