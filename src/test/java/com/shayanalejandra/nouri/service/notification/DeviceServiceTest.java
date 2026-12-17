package com.shayanalejandra.nouri.service.notification;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

/** Unit tests for device registration: only valid ids, only for existing accounts. */
@ExtendWith(MockitoExtension.class)
class DeviceServiceTest {

    private static final String UID = "uid-1";
    private static final String DEVICE = "cXyZ_12-abcDEF34567890";

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DeviceService deviceService;

    @Test
    void registerDevice_addsIt() {
        when(userRepository.existsById(UID)).thenReturn(true);

        deviceService.registerDevice(UID, DEVICE);

        verify(userRepository).addDevice(UID, DEVICE);
    }

    @Test
    void registerDevice_noAccount_isNotFound() {
        when(userRepository.existsById(UID)).thenReturn(false);

        assertThatThrownBy(() -> deviceService.registerDevice(UID, DEVICE)).isInstanceOf(NotFoundException.class);
        verify(userRepository, never()).addDevice(anyString(), anyString());
    }

    @Test
    void registerDevice_oldFcmToken_isBadRequest() {
        assertThatThrownBy(() -> deviceService.registerDevice(UID, "cXyZ:APA91bExample"))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void removeDevice_removesIt() {
        deviceService.removeDevice(UID, DEVICE);

        verify(userRepository).removeDevice(UID, DEVICE);
    }
}
