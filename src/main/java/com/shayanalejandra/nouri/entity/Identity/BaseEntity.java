package com.shayanalejandra.nouri.entity.Identity;

import lombok.Data;
import lombok.NoArgsConstructor;

import com.google.cloud.firestore.annotation.DocumentId;
import com.google.cloud.firestore.annotation.ServerTimestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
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
