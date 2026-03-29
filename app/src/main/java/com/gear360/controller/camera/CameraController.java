package com.gear360.controller.camera;

import android.net.Network;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;

/**
 * High-level facade for the camera capture workflow:
 * connect -> startSession -> takePicture -> poll -> download.
 */
public class CameraController {

    private final OscClient oscClient;

    public CameraController(Network network) {
        this.oscClient = new OscClient(network);
    }

    /** Returns a human-readable string with camera model and battery */
    public String getInfo() throws IOException {
        JSONObject info = oscClient.getInfo();
        StringBuilder sb = new StringBuilder();
        sb.append(info.optString("model", "Unknown"));
        sb.append(" (FW ").append(info.optString("firmwareVersion", "?")).append(")");

        try {
            JSONObject state = oscClient.getState();
            JSONObject stateObj = state.getJSONObject("state");
            double battery = stateObj.optDouble("batteryLevel", -1);
            if (battery >= 0) {
                sb.append(" — Battery: ").append((int) (battery * 100)).append("%");
            }
        } catch (Exception ignored) {
        }

        return sb.toString();
    }

    public String startSession() throws IOException {
        return oscClient.startSession();
    }

    /**
     * Takes a picture and waits for stitching to complete.
     * Returns the fileUri of the stitched image on the camera.
     */
    public String takePictureAndWait(String sessionId) throws IOException {
        String commandId = oscClient.takePicture(sessionId);
        JSONObject result = oscClient.waitForCompletion(commandId);
        try {
            return result.getJSONObject("results").getString("fileUri");
        } catch (Exception e) {
            throw new IOException("takePictureAndWait: no fileUri in response: " + result, e);
        }
    }

    /** Downloads the stitched image from the camera to a local file */
    public void downloadImage(String fileUri, File outputFile) throws IOException {
        oscClient.getImage(fileUri, outputFile);
    }
}
