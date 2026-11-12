package com.shayanalejandra.nouri.entity.Identity;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class User extends BaseEntity {
    //id = Firebase Auth uid -> Not sure what this is if base entity already has ID
    private String username;
    private String email;
    private UserRole role;
    private AccountStatus status;
    private List<String> fcmTokens;

    //private List<String> fcmTokens (to be implemented potentially)
    public enum UserRole {
        Admin,
        Client,
        Restaurant
    }

    //I'm guessing if its true=Active, if its false=Inactive, but due to the
    //class diagram, the type is AccountStatus, so I'm implementing an enum
    //private boolean AccountStatus;
    public enum AccountStatus {
        Active,
        Suspended
    }

    public User(String username, String email, UserRole role) {
        this.username = username;
        this.email = email;
        this.role = role;
        this.status = AccountStatus.Active;
    }

    public Boolean hasRole(){
        return false; //Not sure what this would do if it's an enum
        //and a user cant be created without a role as only children classes
        //will be instantiated
    }

    public void suspend(){
        status = AccountStatus.Suspended;
    }

}
