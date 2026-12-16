package com.shayanalejandra.nouri.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Only an active RESTAURANT account that has created its restaurant profile may call this endpoint; anyone else gets 403.
 * Put it on a controller method, or on the class when every endpoint in it is for restaurants.
 * For the profile endpoints themselves (before the profile exists) use @RestaurantOnboarding.
 * Role and profile come from UserRoleConverter.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasRole('RESTAURANT') and hasAuthority('" + UserRoleConverter.PROFILE_COMPLETE + "')")
public @interface RestaurantOnly {
}
