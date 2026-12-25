package com.zeus.openchat;

import android.os.Handler;
import android.os.Looper;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GetTokenResult;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional Firebase-owner API client. It is deliberately dormant until an HTTPS
 * API base URL is supplied at build time. No server execution token or provider
 * secret is stored in the Android application.
 */
final class SailorApiClient {
    interface Callback {
        void onSuccess(JSONObject response);
        void onError(String message);
    }

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final String baseUrl;

    SailorApiClient() {
        this(BuildConfig.SAILOR_API_BASE_URL);
    }

    SailorApiClient(String configuredBaseUrl) {
        this.baseUrl = normalizeBaseUrl(configuredBaseUrl);
    }

    boolean isConfigured() {
        return !baseUrl.isEmpty();
    }

    static String normalizeBaseUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        try {
            URI uri = URI.create(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().trim().isEmpty()
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null
                    || uri.getPort() == 0
                    || uri.getPort() > 65535) {
                return "";
            }
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (path.contains("..") || path.contains("\\\\")) return "";
            while (path.endsWith("/") && !path.isEmpty()) path = path.substring(0, path.length() - 1);
            return "https://" + uri.getRawAuthority() + path;
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    void getSession(FirebaseUser user, Callback callback) {
        request(user, "GET", "/sailor/v1/mobile/session", null, callback);
    }

    void getApplications(FirebaseUser user, Callback callback) {
        request(user, "GET", "/sailor/v1/mobile/applications", null, callback);
    }

    void upsertApplication(FirebaseUser user, JSONObject application, Callback callback) {
        request(user, "POST", "/sailor/v1/mobile/applications/upsert", application, callback);
    }

    void getMemories(FirebaseUser user, String category, Callback callback) {
        String path = "/sailor/v1/mobile/memory";
        if (category != null && !category.trim().isEmpty()) {
            try {
                path += "?category=" + URLEncoder.encode(category.trim(), "UTF-8");
            } catch (Exception error) {
                postError(callback, "Invalid memory category.");
                return;
            }
        }
        request(user, "GET", path, null, callback);
    }

    void upsertMemory(FirebaseUser user, JSONObject memory, Callback callback) {
        request(user, "POST", "/sailor/v1/mobile/memory/upsert", memory, callback);
    }

    void respond(FirebaseUser user, String prompt, String taskType, Callback callback) {
        try {
            JSONObject body = new JSONObject();
            body.put("prompt", prompt);
            if (taskType != null && !taskType.trim().isEmpty()) body.put("task_type", taskType.trim());
            request(user, "POST", "/sailor/v1/mobile/ai/respond", body, callback);
        } catch (Exception error) {
            postError(callback, "Could not prepare the AI request.");
        }
    }

    private void request(FirebaseUser user, String method, String path, JSONObject body, Callback callback) {
        if (!isConfigured()) {
            postError(callback, "Backend is not configured. Offline records remain available on this phone.");
            return;
        }
        if (user == null || !validPath(path)) {
            postError(callback, "A signed-in Firebase user and a valid API path are required.");
            return;
        }

        user.getIdToken(false).addOnSuccessListener((GetTokenResult tokenResult) -> {
            String idToken = tokenResult == null ? null : tokenResult.getToken();
            if (idToken == null || idToken.trim().isEmpty()) {
                postError(callback, "Firebase did not provide an ID token.");
                return;
            }
            NETWORK.execute(() -> performRequest(method, path, body, idToken, callback));
        }).addOnFailureListener(error -> postError(callback, "Could not obtain a Firebase ID token."));
    }

    private static boolean validPath(String path) {
        return path != null && path.startsWith("/sailor/v1/mobile/")
                && !path.contains("..") && !path.contains("\\\\")
                && !path.contains("#") && !path.contains(" ");
    }

    private void performRequest(String method, String path, JSONObject body, String idToken, Callback callback) {
        HttpURLConnection connection = null;
        try {
            URI base = URI.create(baseUrl);
            String urlPath = (base.getRawPath() == null ? "" : base.getRawPath()) + path;
            URI endpoint = new URI("https", base.getRawAuthority(), urlPath,
                    path.contains("?") ? path.substring(path.indexOf('?') + 1) : null, null);
            connection = (HttpURLConnection) endpoint.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod(method);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + idToken);
            connection.setRequestProperty("Cache-Control", "no-store");
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String payload = stream == null ? "" : readLimited(stream);
            if (status < 200 || status >= 300) {
                postError(callback, "Backend request failed (HTTP " + status + ").");
                return;
            }
            JSONObject json = payload.isEmpty() ? new JSONObject() : new JSONObject(payload);
            MAIN.post(() -> callback.onSuccess(json));
        } catch (Exception error) {
            postError(callback, "Backend unavailable. Your local pipeline is unchanged.");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readLimited(InputStream input) throws Exception {
        try (InputStream in = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) throw new IllegalStateException("Response too large");
                output.write(buffer, 0, read);
            }
            return output.toString("UTF-8");
        }
    }

    private static void postError(Callback callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }
}
