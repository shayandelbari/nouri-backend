package com.shayanalejandra.nouri.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Only an active ADMIN account may call this endpoint; anyone else gets 403.
 * Put it on a controller method, or on the class when every endpoint in it is for admins.
 * The role comes from UserRoleConverter (users/{uid}.role, read once per request).
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasRole('ADMIN')")
public @interface AdminOnly {
}
