package com.shayanalejandra.nouri.controller.client;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.client.ClientRequest;
import com.shayanalejandra.nouri.dto.client.ClientResponse;
import com.shayanalejandra.nouri.security.ClientOnboarding;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.service.client.ClientService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The signed-in client's own profile. "me" = the caller: the uid comes from the verified token,
 * so the URL needs no id and nobody can read or change someone else's profile.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/clients/me")
@RequiredArgsConstructor
public class ClientController {

    private final ClientService clientService;

    /** 201 Created. 403 if the caller isn't a CLIENT account, 409 if the profile already exists. */
    @ClientOnboarding
    @PostMapping
    public ResponseEntity<ClientResponse> createClientProfile(@CurrentUid String uid,
                                                              @Valid @RequestBody ClientRequest request) {
        ClientResponse created = clientService.createClientProfile(uid, request);
        return ResponseEntity.created(URI.create("/api/clients/me")).body(created);
    }

    /** 404 if the caller hasn't created a profile yet. */
    @ClientOnboarding
    @GetMapping
    public ClientResponse getClientProfile(@CurrentUid String uid) {
        return clientService.getClientProfile(uid);
    }

    /** Replaces the editable fields. */
    @ClientOnly
    @PutMapping
    public ClientResponse updateClientProfile(@CurrentUid String uid,
                                              @Valid @RequestBody ClientRequest request) {
        return clientService.updateClientProfile(uid, request);
    }
}
