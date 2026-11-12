package com.shayanalejandra.nouri.entity.Identity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.IgnoreExtraProperties;

import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;
import java.sql.Timestamp;

//All classes inherit from it to get an ID
@Data
@NoArgsConstructor
@IgnoreExtraProperties
public abstract class BaseEntity {
    @DocumentId
    private String id;
    @ServerTimestamp
    private Timestamp createdAt;
    private Timestamp updatedAt;

}
