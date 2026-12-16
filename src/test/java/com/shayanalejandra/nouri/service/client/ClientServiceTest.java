package com.shayanalejandra.nouri.service.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.client.ClientRequest;
import com.shayanalejandra.nouri.dto.client.ClientResponse;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/** Unit tests for the client profile: created once, role-only check on creation (the profile doesn't exist yet). */
@ExtendWith(MockitoExtension.class)
class ClientServiceTest {

    private static final String UID = "client-1";

    @Mock
    private ClientRepository clientRepository;
    @Mock
    private UserService userService;

    @InjectMocks
    private ClientService clientService;

    @Test
    void createClientProfile_checksRoleOnly_andDefaultsOptionalFields() {
        //create() returns what it was given, like Firestore returning the stored document
        when(clientRepository.create(eq(UID), any(Client.class))).thenAnswer(invocation -> {
            Client client = invocation.getArgument(1);
            client.setId(UID);
            return client;
        });

        ClientResponse response = clientService.createClientProfile(UID,
                new ClientRequest("Ale", LocalDate.of(2000, 5, 14), null, null, null, null));

        verify(userService).requireRole(UID, User.UserRole.CLIENT);
        verify(userService, never()).requireProfile(anyString(), any());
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
}
