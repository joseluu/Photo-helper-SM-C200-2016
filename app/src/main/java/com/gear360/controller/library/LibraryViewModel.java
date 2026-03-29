package com.gear360.controller.library;

import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.gear360.controller.model.AppDatabase;
import com.gear360.controller.model.PhotoEntry;
import java.util.List;

public class LibraryViewModel extends AndroidViewModel {

    private final LiveData<List<PhotoEntry>> photos;

    public LibraryViewModel(Application application) {
        super(application);
        photos = AppDatabase.getInstance(application).photoDao().getAllLive();
    }

    public LiveData<List<PhotoEntry>> getPhotos() {
        return photos;
    }
}
