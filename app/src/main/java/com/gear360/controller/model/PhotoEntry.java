package com.gear360.controller.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "photos")
public class PhotoEntry {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String localPath;
    public String thumbPath;
    public double latitude;
    public double longitude;
    public long timestamp;
    public boolean hasXmpMetadata;
    public boolean inMediaStore;
}
