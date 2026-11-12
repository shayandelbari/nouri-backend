package com.shayanalejandra.nouri.entity;

import com.shayanalejandra.nouri.entity.CatalogueAndOffers.Location;
import com.shayanalejandra.nouri.entity.Identity.User;

import java.util.Date;

public class Client extends User {
    private String name;
    private Date dob;
    private String phone;
    private Location location;

}
