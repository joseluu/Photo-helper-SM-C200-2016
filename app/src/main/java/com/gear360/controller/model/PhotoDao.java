package com.gear360.controller.model;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import java.util.List;

@Dao
public interface PhotoDao {

    @Insert
    long insert(PhotoEntry photo);

    @Update
    void update(PhotoEntry photo);

    @Query("SELECT * FROM photos ORDER BY timestamp DESC")
    LiveData<List<PhotoEntry>> getAllLive();
}
