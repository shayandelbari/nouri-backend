package com.shayanalejandra.nouri.service.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.client.ClientRequest;
import com.shayanalejandra.nouri.dto.client.ClientResponse;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.repository.notification.NotificationRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/**
 * Unit tests for the client profile: created once, role-only check on creation (the profile doesn't exist yet),
 * and account deletion (the one place this service checks the role itself, see deleteClientAccount).
 */
@ExtendWith(MockitoExtension.class)
class ClientServiceTest {

    private static final String UID = "client-1";

    @Mock
    private ClientRepository clientRepository;
    @Mock
    private UserService userService;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private CartRepository cartRepository;
    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private ClientService clientService;

    @Test
    void createClientProfile_marksProfileComplete_andDefaultsOptionalFields() {
        //create() returns what it was given, like Firestore returning the stored document
        when(clientRepository.create(eq(UID), any(Client.class))).thenAnswer(invocation -> {
            Client client = invocation.getArgument(1);
            client.setId(UID);
            return client;
        });

        ClientResponse response = clientService.createClientProfile(UID,
                new ClientRequest("Ale", LocalDate.of(2000, 5, 14), null, null, null, null));

        verify(userService).markProfileComplete(UID);
        assertThat(response.dob()).isEqualTo(LocalDate.of(2000, 5, 14));
        assertThat(response.notifyFavorites()).isFalse(); //null in the request = off
        assertThat(response.allergenFilter()).isEmpty();
    }

    @Test
    void createClientProfile_twice_isConflict() {
        when(clientRepository.create(eq(UID), any(Client.class)))
                .thenThrow(new DocumentAlreadyExistsException("clients/client-1 already exists", null));

        assertThatThrownBy(() -> clientService.createClientProfile(UID,
                new ClientRequest("Ale", null, null, null, null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getClientProfile_none_isNotFound() {
        when(clientRepository.findById(UID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> clientService.getClientProfile(UID)).isInstanceOf(NotFoundException.class);
    }

    // -- deleteClientAccount --

    @Test
    void deleteClientAccount_deletesClientData_thenAccountAndSignInLast() {
        when(userService.findAccount(UID)).thenReturn(Optional.of(account(User.UserRole.CLIENT)));
        when(transactionRepository.existsOpenByClientId(UID)).thenReturn(false);

        clientService.deleteClientAccount(UID);

        //inOrder: the account and the Auth sign-in (deleteAccount) must go after everything else
        InOrder order = inOrder(cartRepository, favoriteRepository, notificationRepository, clientRepository,
                userService);
        order.verify(cartRepository).deleteById(UID);
        order.verify(favoriteRepository).deleteAllByClientId(UID);
        order.verify(notificationRepository).deleteAllByRecipientUid(UID);
        order.verify(clientRepository).deleteById(UID);
        order.verify(userService).deleteAccount(UID);
    }

    @Test
    void deleteClientAccount_orderInProgress_isConflict_andDeletesNothing() {
        when(userService.findAccount(UID)).thenReturn(Optional.of(account(User.UserRole.CLIENT)));
        when(transactionRepository.existsOpenByClientId(UID)).thenReturn(true);

        assertThatThrownBy(() -> clientService.deleteClientAccount(UID)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(cartRepository, favoriteRepository, notificationRepository);
        verify(clientRepository, never()).deleteById(anyString());
        verify(userService, never()).deleteAccount(anyString());
    }

    @Test
    void deleteClientAccount_restaurantAccount_isForbidden_andDeletesNothing() {
        when(userService.findAccount(UID)).thenReturn(Optional.of(account(User.UserRole.RESTAURANT)));

        assertThatThrownBy(() -> clientService.deleteClientAccount(UID)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(transactionRepository, cartRepository, favoriteRepository);
        verify(userService, never()).deleteAccount(anyString());
    }

    @Test
    void deleteClientAccount_retryAfterAccountAlreadyDeleted_stillFinishes() {
        //A previous attempt deleted users/{uid} but failed on the Auth account
        when(userService.findAccount(UID)).thenReturn(Optional.empty());
        when(transactionRepository.existsOpenByClientId(UID)).thenReturn(false);

        clientService.deleteClientAccount(UID);

        verify(userService).deleteAccount(UID);
    }

    /** Help function: a stored account with this role */
    private static User account(User.UserRole role) {
        User user = new User(null, "a@b.com", role);
        user.setId(UID);
        return user;
    }
}
