package com.gear360.controller.capture;

import android.content.Context;
import android.os.Environment;
import android.util.Log;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.gear360.controller.camera.CameraConnectionManager;
import com.gear360.controller.camera.CameraController;
import com.gear360.controller.camera.CameraState;
import com.gear360.controller.metadata.GpsStamper;
import com.gear360.controller.metadata.XmpInjector;
import com.gear360.controller.model.AppDatabase;
import com.gear360.controller.model.PhotoEntry;
import com.gear360.controller.sync.MediaStoreSync;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CaptureViewModel extends ViewModel {

    private static final String TAG = "CaptureViewModel";

    private final MutableLiveData<CameraState> connectionState = new MutableLiveData<>(CameraState.DISCONNECTED);
    private final MutableLiveData<String> cameraInfoText = new MutableLiveData<>();
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<String> progressMessage = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private CameraConnectionManager connectionManager;
    private CameraController cameraController;

    public LiveData<CameraState> getConnectionState() { return connectionState; }
    public LiveData<String> getCameraInfoText() { return cameraInfoText; }
    public LiveData<Boolean> isBusy() { return busy; }
    public LiveData<String> getProgressMessage() { return progressMessage; }

    public void toggleConnection(Context context) {
        if (connectionState.getValue() == CameraState.CONNECTED) {
            disconnect(context);
        } else {
            connect(context);
        }
    }

    private void connect(Context context) {
        connectionState.setValue(CameraState.CONNECTING);

        if (connectionManager == null) {
            connectionManager = new CameraConnectionManager(context);
        }

        connectionManager.connect(new CameraConnectionManager.Callback() {
            @Override
            public void onConnected(android.net.Network network) {
                cameraController = new CameraController(network);
                connectionState.postValue(CameraState.CONNECTED);

                executor.execute(() -> {
                    try {
                        String info = cameraController.getInfo();
                        cameraInfoText.postValue(info);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to get camera info", e);
                    }
                });
            }

            @Override
            public void onDisconnected() {
                connectionState.postValue(CameraState.DISCONNECTED);
                cameraInfoText.postValue(null);
                cameraController = null;
            }

            @Override
            public void onError(String message) {
                connectionState.postValue(CameraState.DISCONNECTED);
                Log.e(TAG, "Connection error: " + message);
            }
        });
    }

    private void disconnect(Context context) {
        if (connectionManager != null) {
            connectionManager.disconnect(context);
        }
        connectionState.setValue(CameraState.DISCONNECTED);
        cameraInfoText.setValue(null);
        cameraController = null;
    }

    public void takePhoto(Context context) {
        if (cameraController == null) return;

        busy.setValue(true);
        progressMessage.setValue("Capturing…");

        executor.execute(() -> {
            try {
                // 1. Start session + take picture + poll + download
                progressMessage.postValue("Starting session…");
                String sessionId = cameraController.startSession();

                progressMessage.postValue("Capturing…");
                String fileUri = cameraController.takePictureAndWait(sessionId);

                progressMessage.postValue("Downloading…");
                File picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                File outputFile = new File(picturesDir, "GEAR360_" + timestamp + ".jpg");
                cameraController.downloadImage(fileUri, outputFile);

                // 2. Stamp GPS
                progressMessage.postValue("Adding GPS…");
                GpsStamper.stamp(context, outputFile);

                // 3. Inject XMP spherical metadata
                progressMessage.postValue("Adding 360° metadata…");
                XmpInjector.inject(outputFile);

                // 4. Generate thumbnail
                File thumbFile = new File(picturesDir, "GEAR360_" + timestamp + "_thumb.jpg");
                generateThumbnail(outputFile, thumbFile);

                // 5. Insert into MediaStore (makes it visible to Google Photos)
                progressMessage.postValue("Adding to gallery…");
                android.net.Uri mediaUri = MediaStoreSync.insertIntoMediaStore(context, outputFile);

                // 6. Insert into Room database (local library)
                PhotoEntry entry = new PhotoEntry();
                entry.localPath = outputFile.getAbsolutePath();
                entry.thumbPath = thumbFile.getAbsolutePath();
                entry.timestamp = System.currentTimeMillis();
                entry.hasXmpMetadata = true;
                entry.inMediaStore = mediaUri != null;

                double[] latLng = GpsStamper.getLastLocation();
                if (latLng != null) {
                    entry.latitude = latLng[0];
                    entry.longitude = latLng[1];
                }

                AppDatabase.getInstance(context).photoDao().insert(entry);

                progressMessage.postValue(null);
                busy.postValue(false);

            } catch (Exception e) {
                Log.e(TAG, "Take photo failed", e);
                progressMessage.postValue("Error: " + e.getMessage());
                busy.postValue(false);
            }
        });
    }

    private void generateThumbnail(File source, File dest) {
        try {
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(), opts);

            int scale = Math.max(1, Math.min(opts.outWidth, opts.outHeight) / 300);
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = scale;

            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(source.getAbsolutePath(), opts);
            if (bmp != null) {
                java.io.FileOutputStream fos = new java.io.FileOutputStream(dest);
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, fos);
                fos.close();
                bmp.recycle();
            }
        } catch (Exception e) {
            Log.e(TAG, "Thumbnail generation failed", e);
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        executor.shutdownNow();
    }
}
