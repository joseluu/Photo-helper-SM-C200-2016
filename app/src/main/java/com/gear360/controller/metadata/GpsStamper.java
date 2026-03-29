package com.gear360.controller.metadata;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import androidx.exifinterface.media.ExifInterface;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.Tasks;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class GpsStamper {

    private static final String TAG = "GpsStamper";
    private static double lastLat = Double.NaN;
    private static double lastLng = Double.NaN;

    /** Stamps the JPEG file with the phone's current GPS coordinates */
    public static void stamp(Context context, File jpegFile) throws IOException {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "No location permission, skipping GPS stamp");
            return;
        }

        FusedLocationProviderClient locationClient = LocationServices.getFusedLocationProviderClient(context);
        try {
            Location location = Tasks.await(locationClient.getLastLocation(), 5, TimeUnit.SECONDS);
            if (location != null) {
                lastLat = location.getLatitude();
                lastLng = location.getLongitude();

                ExifInterface exif = new ExifInterface(jpegFile);
                exif.setLatLong(lastLat, lastLng);

                if (location.hasAltitude()) {
                    double alt = location.getAltitude();
                    exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE,
                            rational(Math.abs(alt)));
                    exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF,
                            alt >= 0 ? "0" : "1");
                }

                exif.saveAttributes();
                Log.i(TAG, "GPS stamped: " + lastLat + ", " + lastLng);
            } else {
                Log.w(TAG, "No last known location available");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to get location", e);
        }
    }

    /** Returns [lat, lng] of last stamped location, or null */
    public static double[] getLastLocation() {
        if (Double.isNaN(lastLat)) return null;
        return new double[]{lastLat, lastLng};
    }

    private static String rational(double value) {
        long numerator = (long) (value * 1000000);
        return numerator + "/1000000";
    }
}
