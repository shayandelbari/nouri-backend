package com.shayanalejandra.nouri.service.location;

import com.shayanalejandra.nouri.entity.shared.Location;

/**
 * What Google knows about an address. Only the location is stored; the rest is used to name a branch.
 *
 * @param area   the neighbourhood, or the borough or city if Google doesn't give one ("Mile End"). Can be null
 * @param street the number and street ("2000 Rue Sainte-Catherine O"). Can be null
 */
public record Place(Location location, String area, String street) {}
