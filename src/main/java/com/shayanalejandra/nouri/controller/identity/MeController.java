package com.shayanalejandra.nouri.controller.identity;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.dto.user.MeResponse;
import com.shayanalejandra.nouri.service.identity.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * "Me" = the signed-in caller. The uid and email come from the verified Firebase ID token
 * (Spring Security already checked it), so the URL needs no user id.
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final UserService userService;

    /** Called once after Firebase sign-up. 201 Created, 409 if the account already exists. */
    @PostMapping
    public ResponseEntity<MeResponse> createMe(@AuthenticationPrincipal Jwt token,
                                               @Valid @RequestBody CreateMeRequest request) {
        MeResponse me = userService.createMe(token.getSubject(), token.getClaimAsString("email"), request);
        return ResponseEntity.created(URI.create("/api/me")).body(me);
    }

    /** 200 with the account, or 404 if the caller hasn't called POST /api/me yet. */
    @GetMapping
    public MeResponse getMe(@AuthenticationPrincipal Jwt token) {
        return userService.getMe(token.getSubject());
    }
}
