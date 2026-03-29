package com.gear360.controller.sync;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Copies a photo into MediaStore (shared Pictures) so that Google Photos
 * (and any other gallery app) can see and auto-back it up.
 *
 * No OAuth or API keys needed — relies on the user's already-configured
 * Google Photos app for cloud sync.
 */
public class MediaStoreSync {

    private static final String TAG = "MediaStoreSync";

    /**
     * Inserts a JPEG file into MediaStore.Images.
     * Returns the content URI, or null on failure.
     */
    public static Uri insertIntoMediaStore(Context context, File jpegFile) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, jpegFile.getName());
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/Gear360");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri itemUri = context.getContentResolver().insert(collection, values);
        if (itemUri == null) {
            Log.e(TAG, "MediaStore insert returned null for " + jpegFile.getName());
            return null;
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(itemUri);
             InputStream in = new FileInputStream(jpegFile)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to copy to MediaStore", e);
            context.getContentResolver().delete(itemUri, null, null);
            return null;
        }

        // Clear IS_PENDING so the file becomes visible
        values.clear();
        values.put(MediaStore.Images.Media.IS_PENDING, 0);
        context.getContentResolver().update(itemUri, values, null, null);

        Log.i(TAG, "Inserted into MediaStore: " + itemUri);
        return itemUri;
    }
}
