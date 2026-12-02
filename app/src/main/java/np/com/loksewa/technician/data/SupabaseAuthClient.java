package np.com.loksewa.technician.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import org.json.JSONObject;

/**
 * Pure-Java Supabase Auth (GoTrue) client supporting:
 * 1. Email + Password Sign In & Sign Up (with 6-digit Email OTP verification support)
 * 2. Continue with Google OAuth 2.0 + PKCE (S256) via Android Custom Tabs & Deep Link
 * 3. Session persistence, Guest mode, and Sign Out
 */
public class SupabaseAuthClient {
    public static final String APP_REDIRECT_URI = "loksewa://auth/callback";

    private static final String PREF_NAME = "loksewa_auth_session";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_PROVIDER = "auth_provider";
    private static final String KEY_GUEST_MODE = "guest_mode";
    private static final String KEY_PKCE_VERIFIER = "pkce_code_verifier";

    public enum Status {
        AUTHENTICATED,
        CONFIRMATION_REQUIRED
    }

    public static class AuthResult {
        public final Status status;
        public final String message;

        public AuthResult(Status status, String message) {
            this.status = status;
            this.message = message;
        }
    }

    private final SharedPreferences prefs;
    private final SupabaseSyncClient syncClient;

    public SupabaseAuthClient(Context context) {
        Context appCtx = context.getApplicationContext();
        this.prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        this.syncClient = new SupabaseSyncClient(appCtx);
    }

    public boolean isLoggedIn() {
        return !getAccessToken().isEmpty() && !getUserId().isEmpty();
    }

    public boolean isGuestMode() {
        return prefs.getBoolean(KEY_GUEST_MODE, false);
    }

    public void setGuestMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_GUEST_MODE, enabled).apply();
    }

    public String getAccessToken() {
        return prefs.getString(KEY_ACCESS_TOKEN, "");
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, "");
    }

    public String getUserEmail() {
        return prefs.getString(KEY_USER_EMAIL, "");
    }

    public String getDisplayName() {
        String name = prefs.getString(KEY_USER_NAME, "").trim();
        if (!name.isEmpty()) {
            return name;
        }
        String email = getUserEmail();
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : "Aspirant";
    }

    public String getProvider() {
        return prefs.getString(KEY_PROVIDER, "email");
    }

    public String getSupabaseDashboardCallbackUrl() {
        return syncClient.getSupabaseUrl() + "/auth/v1/callback";
    }

    public AuthResult signInWithPassword(String email, String password) throws Exception {
        ensureConfigured();
        JSONObject payload = new JSONObject();
        payload.put("email", email.trim());
        payload.put("password", password);

        JSONObject resp = postAuthJson("/auth/v1/token?grant_type=password", payload, null);
        saveSessionFromJson(resp, "email");
        return new AuthResult(Status.AUTHENTICATED, "Signed in as " + getUserEmail());
    }

    public AuthResult signUpWithEmail(String fullName, String email, String password) throws Exception {
        ensureConfigured();
        JSONObject meta = new JSONObject();
        if (fullName != null && !fullName.trim().isEmpty()) {
            meta.put("full_name", fullName.trim());
        }

        JSONObject payload = new JSONObject();
        payload.put("email", email.trim());
        payload.put("password", password);
        payload.put("data", meta);

        JSONObject resp = postAuthJson("/auth/v1/signup", payload, null);
        String accessToken = resp.optString("access_token", "");
        if (!accessToken.isEmpty()) {
            saveSessionFromJson(resp, "email");
            return new AuthResult(Status.AUTHENTICATED, "Account created & signed in!");
        }
        return new AuthResult(
                Status.CONFIRMATION_REQUIRED,
                "Verification code/link sent to " + email.trim()
                        + ". Enter the 6-digit code from your email (or click the email link) to finish signing in.");
    }

    public AuthResult verifyEmailOtp(String email, String tokenCode) throws Exception {
        ensureConfigured();
        JSONObject payload = new JSONObject();
        payload.put("type", "signup");
        payload.put("email", email.trim());
        payload.put("token", tokenCode.trim());

        JSONObject resp = postAuthJson("/auth/v1/verify", payload, null);
        saveSessionFromJson(resp, "email");
        return new AuthResult(Status.AUTHENTICATED, "Email verified! Welcome " + getDisplayName());
    }

    /**
     * Checks Supabase `/auth/v1/settings` to verify if Google OAuth provider is enabled in Dashboard.
     */
    public boolean isGoogleProviderEnabled() {
        try {
            ensureConfigured();
            String url = syncClient.getSupabaseUrl() + "/auth/v1/settings";
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("apikey", syncClient.getSupabaseAnonKey());
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            String body = readBody(conn, code >= 200 && code < 300);
            conn.disconnect();
            if (code >= 200 && code < 300) {
                JSONObject json = new JSONObject(body);
                JSONObject ext = json.optJSONObject("external");
                return ext != null && ext.optBoolean("google", false);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Builds the PKCE-protected Supabase Google OAuth authorize URL.
     */
    public Uri buildGoogleOAuthUri() throws Exception {
        ensureConfigured();
        byte[] randomBytes = new byte[32];
        new SecureRandom().nextBytes(randomBytes);
        String verifier = Base64.encodeToString(
                randomBytes, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);

        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII));
        String challenge = Base64.encodeToString(
                digest, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);

        prefs.edit().putString(KEY_PKCE_VERIFIER, verifier).apply();

        String authorizeUrl = syncClient.getSupabaseUrl()
                + "/auth/v1/authorize?provider=google"
                + "&redirect_to=" + URLEncoder.encode(APP_REDIRECT_URI, "UTF-8")
                + "&code_challenge=" + URLEncoder.encode(challenge, "UTF-8")
                + "&code_challenge_method=S256";
        return Uri.parse(authorizeUrl);
    }

    /**
     * Exchanges either PKCE `?code=...` or implicit `#access_token=...` from `loksewa://auth/callback`.
     */
    public AuthResult handleOAuthDeepLink(Uri uri) throws Exception {
        ensureConfigured();
        if (uri == null) {
            throw new IllegalArgumentException("Empty OAuth callback URI.");
        }

        String errorParam = uri.getQueryParameter("error_description");
        if (errorParam == null) {
            errorParam = uri.getQueryParameter("error");
        }
        if (errorParam != null && !errorParam.isEmpty()) {
            throw new RuntimeException(errorParam);
        }

        String authCode = uri.getQueryParameter("code");
        if (authCode != null && !authCode.isEmpty()) {
            String verifier = prefs.getString(KEY_PKCE_VERIFIER, "");
            JSONObject payload = new JSONObject();
            payload.put("auth_code", authCode);
            payload.put("code_verifier", verifier);
            JSONObject resp = postAuthJson("/auth/v1/token?grant_type=pkce", payload, null);
            saveSessionFromJson(resp, "google");
            return new AuthResult(Status.AUTHENTICATED, "Signed in with Google as " + getUserEmail());
        }

        // Fallback: parse implicit URL fragment (#access_token=...&refresh_token=...)
        String fragment = uri.getFragment();
        if (fragment != null && fragment.contains("access_token=")) {
            Uri fragUri = Uri.parse("loksewa://fragment?" + fragment);
            String accessToken = fragUri.getQueryParameter("access_token");
            String refreshToken = fragUri.getQueryParameter("refresh_token");
            if (accessToken != null && !accessToken.isEmpty()) {
                JSONObject userObj = fetchUserObject(accessToken);
                JSONObject sessionWrapper = new JSONObject();
                sessionWrapper.put("access_token", accessToken);
                sessionWrapper.put("refresh_token", refreshToken != null ? refreshToken : "");
                sessionWrapper.put("user", userObj);
                saveSessionFromJson(sessionWrapper, "google");
                return new AuthResult(Status.AUTHENTICATED, "Signed in with Google as " + getUserEmail());
            }
        }

        throw new RuntimeException("No authorization code or token returned from callback.");
    }

    public void signOutAsync() {
        final String token = getAccessToken();
        prefs.edit()
                .remove(KEY_ACCESS_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_USER_ID)
                .remove(KEY_USER_EMAIL)
                .remove(KEY_USER_NAME)
                .remove(KEY_PROVIDER)
                .putBoolean(KEY_GUEST_MODE, false)
                .apply();

        if (!token.isEmpty() && syncClient.isConfigured()) {
            new Thread(() -> {
                try {
                    postAuthJson("/auth/v1/logout", new JSONObject(), token);
                } catch (Exception ignored) {
                }
            }).start();
        }
    }

    private JSONObject fetchUserObject(String accessToken) throws Exception {
        String url = syncClient.getSupabaseUrl() + "/auth/v1/user";
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("apikey", syncClient.getSupabaseAnonKey());
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        conn.setRequestProperty("Accept", "application/json");

        int status = conn.getResponseCode();
        String body = readBody(conn, status >= 200 && status < 300);
        conn.disconnect();
        if (status < 200 || status >= 300) {
            throw new RuntimeException(extractErrorMessage(body, status));
        }
        return new JSONObject(body);
    }

    private JSONObject postAuthJson(String path, JSONObject payload, String bearerOverride) throws Exception {
        String url = syncClient.getSupabaseUrl() + path;
        String apiKey = syncClient.getSupabaseAnonKey();

        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(15000);
        conn.setDoOutput(true);
        conn.setRequestProperty("apikey", apiKey);
        if (bearerOverride != null && !bearerOverride.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerOverride);
        } else if (apiKey.startsWith("eyJ")) {
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
        }
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");

        byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }

        int status = conn.getResponseCode();
        String body = readBody(conn, status >= 200 && status < 300);
        conn.disconnect();

        if (status < 200 || status >= 300) {
            throw new RuntimeException(extractErrorMessage(body, status));
        }
        return body.isEmpty() ? new JSONObject() : new JSONObject(body);
    }

    private void saveSessionFromJson(JSONObject resp, String fallbackProvider) {
        String accessToken = resp.optString("access_token", "");
        String refreshToken = resp.optString("refresh_token", "");
        JSONObject user = resp.optJSONObject("user");
        if (user == null) {
            user = resp;
        }

        String userId = user.optString("id", "");
        String email = user.optString("email", "");
        String fullName = "";
        JSONObject meta = user.optJSONObject("user_metadata");
        if (meta != null) {
            fullName = meta.optString("full_name", meta.optString("name", ""));
        }
        String provider = fallbackProvider;
        JSONObject appMeta = user.optJSONObject("app_metadata");
        if (appMeta != null) {
            provider = appMeta.optString("provider", fallbackProvider);
        }

        prefs.edit()
                .putString(KEY_ACCESS_TOKEN, accessToken)
                .putString(KEY_REFRESH_TOKEN, refreshToken)
                .putString(KEY_USER_ID, userId)
                .putString(KEY_USER_EMAIL, email)
                .putString(KEY_USER_NAME, fullName)
                .putString(KEY_PROVIDER, provider)
                .putBoolean(KEY_GUEST_MODE, false)
                .apply();
    }

    private void ensureConfigured() {
        if (!syncClient.isConfigured()) {
            throw new IllegalStateException("Supabase project URL and API key are not configured.");
        }
    }

    private String extractErrorMessage(String body, int status) {
        try {
            JSONObject err = new JSONObject(body);
            String msg = err.optString("msg", "");
            if (msg.isEmpty()) msg = err.optString("error_description", "");
            if (msg.isEmpty()) msg = err.optString("message", "");
            if (msg.isEmpty()) msg = err.optString("error", "");
            if (!msg.isEmpty()) {
                return msg;
            }
        } catch (Exception ignored) {
        }
        return "Auth error (HTTP " + status + ")";
    }

    private String readBody(HttpURLConnection conn, boolean ok) {
        try (InputStream is = ok ? conn.getInputStream() : conn.getErrorStream()) {
            if (is == null) return "";
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return e.getMessage() != null ? e.getMessage() : "";
        }
    }
}
