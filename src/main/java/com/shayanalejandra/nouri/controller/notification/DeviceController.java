package com.shayanalejandra.nouri.controller.notification;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.service.notification.DeviceService;

import lombok.RequiredArgsConstructor;

/**
 * The devices the signed-in caller gets push notifications on. Used by the Android app.
 * No role annotation: the same for every role (see NotificationController).
 * No request body: the device id (Firebase Installation ID) is in the URL.
 */
@RestController
@RequestMapping("/api/me/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    /** 204 No Content. PUT, not POST: sending it again has the same result. 404 before POST /api/me. */
    @PutMapping("/{deviceId}")
    public ResponseEntity<Void> registerDevice(@CurrentUid String uid, @PathVariable String deviceId) {
        deviceService.registerDevice(uid, deviceId);
        return ResponseEntity.noContent().build();
    }

    /** 204 No Content, also if it wasn't registered. Call it before signing out: it needs the token. */
    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Void> removeDevice(@CurrentUid String uid, @PathVariable String deviceId) {
        deviceService.removeDevice(uid, deviceId);
        return ResponseEntity.noContent().build();
    }
}
