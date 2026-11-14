package com.shayanalejandra.nouri.entity.identity;

import com.shayanalejandra.nouri.entity.BaseEntity;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class User extends BaseEntity {
    //id = Firebase Auth uid: the document is saved as users/{uid}, so BaseEntity.id holds the uid
    private String username;
    private String email;
    private UserRole role;
    private AccountStatus status = AccountStatus.ACTIVE;
    private List<String> fcmTokens = new ArrayList<>();

    public enum UserRole {
        ADMIN,
        CLIENT,
        RESTAURANT
    }

    //I'm guessing if its true=Active, if its false=Inactive, but due to the
    //class diagram, the type is AccountStatus, so I'm implementing an enum
    //private boolean AccountStatus;
    public enum AccountStatus {
        ACTIVE,
        SUSPENDED
    }

    public User(String username, String email, UserRole role) {
        this.username = username;
        this.email = email;
        this.role = role;
        this.status = AccountStatus.ACTIVE;
    }

}
