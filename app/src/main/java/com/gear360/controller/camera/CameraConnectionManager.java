package com.gear360.controller.camera;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.PatternMatcher;
import android.util.Log;
import androidx.annotation.NonNull;

public class CameraConnectionManager {

    private static final String TAG = "CameraConnection";
    private static final String SSID_PREFIX = "Gear 360";

    private final ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    public interface Callback {
        void onConnected(Network network);
        void onDisconnected();
        void onError(String message);
    }

    public CameraConnectionManager(Context context) {
        connectivityManager = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public void connect(Callback callback) {
        WifiNetworkSpecifier specifier = new WifiNetworkSpecifier.Builder()
                .setSsidPattern(new PatternMatcher(SSID_PREFIX, PatternMatcher.PATTERN_PREFIX))
                .build();

        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .setNetworkSpecifier(specifier)
                .build();

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                Log.i(TAG, "Connected to camera WiFi, network=" + network);
                callback.onConnected(network);
            }

            @Override
            public void onLost(@NonNull Network network) {
                Log.w(TAG, "Camera WiFi lost");
                callback.onDisconnected();
            }

            @Override
            public void onUnavailable() {
                Log.w(TAG, "Camera WiFi unavailable (user cancelled or timeout)");
                callback.onError("WiFi unavailable — did you select the Gear 360 network?");
            }
        };

        try {
            connectivityManager.requestNetwork(request, networkCallback);
        } catch (SecurityException e) {
            callback.onError("Missing WiFi/location permission");
        }
    }

    public void disconnect(Context context) {
        if (networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (IllegalArgumentException ignored) {
            }
            networkCallback = null;
        }
    }
}
