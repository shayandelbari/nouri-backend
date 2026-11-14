package com.shayanalejandra.nouri.entity;

import lombok.Data;
import lombok.NoArgsConstructor;

import com.google.cloud.firestore.annotation.DocumentId;
import com.google.cloud.firestore.annotation.ServerTimestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.google.cloud.Timestamp;

//All classes inherit from it to get an ID
// createdAt: Firestore fills it on the first save (it's null then) and keeps it after.
// updatedAt: Firestore only fills @ServerTimestamp fields that are null, so the repository
// must set updatedAt to null right before every save to refresh it.
@Data
@NoArgsConstructor
@IgnoreExtraProperties
public abstract class BaseEntity {
    @DocumentId
    private String id;
    @ServerTimestamp
    private Timestamp createdAt;
    @ServerTimestamp
    private Timestamp updatedAt;

}
