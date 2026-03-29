package com.gear360.controller.camera;

import android.net.Network;
import android.util.Log;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/**
 * Low-level HTTP client for OSC API V1 on Samsung Gear 360 SM-C200.
 * All requests are routed through the camera's WiFi network.
 *
 * CRITICAL: Send only the exact minimal JSON payloads.
 * The camera crashes on unexpected arguments.
 */
public class OscClient {

    private static final String TAG = "OscClient";
    private static final String BASE_URL = "http://192.168.107.1";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient client;

    public OscClient(Network network) {
        this.client = new OkHttpClient.Builder()
                .socketFactory(network.getSocketFactory())
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
    }

    /** GET /osc/info — returns camera model, firmware, serial number */
    public JSONObject getInfo() throws IOException {
        Request request = new Request.Builder()
                .url(BASE_URL + "/osc/info")
                .get()
                .build();

        try (Response response = client.newCall(request).execute()) {
            return new JSONObject(response.body().string());
        } catch (Exception e) {
            throw new IOException("getInfo failed", e);
        }
    }

    /** POST /osc/state — returns battery level etc. */
    public JSONObject getState() throws IOException {
        Request request = new Request.Builder()
                .url(BASE_URL + "/osc/state")
                .post(RequestBody.create("", null))
                .build();

        try (Response response = client.newCall(request).execute()) {
            return new JSONObject(response.body().string());
        } catch (Exception e) {
            throw new IOException("getState failed", e);
        }
    }

    /** camera.startSession — returns sessionId */
    public String startSession() throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("name", "camera.startSession");
            body.put("parameters", new JSONObject());
        } catch (Exception e) {
            throw new IOException("JSON build error", e);
        }

        JSONObject result = executeCommand(body);
        try {
            return result.getJSONObject("results").getString("sessionId");
        } catch (Exception e) {
            throw new IOException("startSession: unexpected response: " + result, e);
        }
    }

    /** camera.takePicture — returns command id for status polling */
    public String takePicture(String sessionId) throws IOException {
        JSONObject params = new JSONObject();
        JSONObject body = new JSONObject();
        try {
            params.put("sessionId", sessionId);
            body.put("name", "camera.takePicture");
            body.put("parameters", params);
        } catch (Exception e) {
            throw new IOException("JSON build error", e);
        }

        JSONObject result = executeCommand(body);
        try {
            return result.getString("id");
        } catch (Exception e) {
            throw new IOException("takePicture: unexpected response: " + result, e);
        }
    }

    /** Poll /osc/commands/status until state=="done", return the full response */
    public JSONObject waitForCompletion(String commandId) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("id", commandId);
        } catch (Exception e) {
            throw new IOException("JSON build error", e);
        }

        while (true) {
            Request request = new Request.Builder()
                    .url(BASE_URL + "/osc/commands/status")
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();

            try (Response response = client.newCall(request).execute()) {
                JSONObject result = new JSONObject(response.body().string());
                String state = result.getString("state");
                Log.d(TAG, "Command " + commandId + " state: " + state);

                if ("done".equals(state)) {
                    return result;
                }
                if ("error".equals(state)) {
                    throw new IOException("Command failed: " + result.optJSONObject("error"));
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("waitForCompletion failed", e);
            }

            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for command");
            }
        }
    }

    /** camera.getImage — download JPEG to file */
    public void getImage(String fileUri, File outputFile) throws IOException {
        JSONObject params = new JSONObject();
        JSONObject body = new JSONObject();
        try {
            params.put("fileUri", fileUri);
            body.put("name", "camera.getImage");
            body.put("parameters", params);
        } catch (Exception e) {
            throw new IOException("JSON build error", e);
        }

        Request request = new Request.Builder()
                .url(BASE_URL + "/osc/commands/execute")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("getImage HTTP " + response.code());
            }
            InputStream in = response.body().byteStream();
            FileOutputStream out = new FileOutputStream(outputFile);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.close();
            Log.i(TAG, "Downloaded " + outputFile.length() + " bytes to " + outputFile);
        }
    }

    private JSONObject executeCommand(JSONObject body) throws IOException {
        Request request = new Request.Builder()
                .url(BASE_URL + "/osc/commands/execute")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {
            return new JSONObject(response.body().string());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("executeCommand failed", e);
        }
    }
}
