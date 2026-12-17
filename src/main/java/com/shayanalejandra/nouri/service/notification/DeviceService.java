package com.shayanalejandra.nouri.service.notification;

import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * The devices a user gets push notifications on (users/{uid}.deviceIds).
 * A device id is a Firebase Installation ID (FID): it identifies one install of the app, not a person,
 * so it stays the same when another user signs in on that phone.
 */
@Service
@RequiredArgsConstructor
public class DeviceService {

    //FIDs only use these characters. The old FCM tokens contain a ":", so sending one by mistake is refused
    private static final Pattern DEVICE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final UserRepository userRepository;

    /**
     * Registers the caller's device. The app calls this after every sign-in and app start: repeating it changes nothing.
     * Fails if the id isn't a valid FID (400) or the caller has no account yet (404)
     */
    public void registerDevice(String uid, String deviceId) {
        requireValid(deviceId);
        if (!userRepository.existsById(uid)) {
            throw new NotFoundException("No account for this user yet");
        }
        userRepository.addDevice(uid, deviceId);
    }

    /** Stops push notifications on the caller's device. Not an error if it wasn't registered. 400 if the id isn't valid. */
    public void removeDevice(String uid, String deviceId) {
        requireValid(deviceId);
        userRepository.removeDevice(uid, deviceId);
    }

    /** Help function: 400 unless it looks like a Firebase Installation ID */
    private static void requireValid(String deviceId) {
        if (!DEVICE_ID.matcher(deviceId).matches()) {
            throw new BadRequestException("This isn't a valid Firebase Installation ID");
        }
    }
}
