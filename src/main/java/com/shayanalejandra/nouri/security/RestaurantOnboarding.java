package com.shayanalejandra.nouri.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Any active RESTAURANT account, with or without a restaurant profile yet; anyone else gets 403.
 * Only for the endpoints that create or read the caller's own profile (onboarding).
 * Everything else uses @RestaurantOnly, which also requires the profile.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasRole('RESTAURANT')")
public @interface RestaurantOnboarding {
}
