package com.shayanalejandra.nouri.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

/**
 * The caller's Firebase uid, taken from the verified ID token:
 *   public CartResponse getCart(@CurrentUid String uid)
 * Same as @AuthenticationPrincipal Jwt token + token.getSubject(), in one parameter.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@AuthenticationPrincipal(expression = "subject")
public @interface CurrentUid {
}
