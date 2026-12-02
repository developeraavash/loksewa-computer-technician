package np.com.loksewa.technician.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import np.com.loksewa.technician.BuildConfig;
import np.com.loksewa.technician.model.McqQuestion;
import np.com.loksewa.technician.model.SyllabusUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pure-Java PostgREST client for syncing LokSewa syllabus units, MCQs, and user exam telemetry with Supabase.
 */
public class SupabaseSyncClient {
    private static final String PREF_NAME = "loksewa_supabase_config";
    private static final String KEY_URL = "supabase_url";
    private static final String KEY_ANON_KEY = "supabase_anon_key";
    private static final String KEY_LAST_SYNC = "last_sync_epoch";

    private final Context appContext;
    private final SharedPreferences prefs;

    public SupabaseSyncClient(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getSupabaseUrl() {
        String saved = prefs.getString(KEY_URL, "").trim();
        if (!saved.isEmpty()) {
            return trimTrailingSlash(saved);
        }
        return trimTrailingSlash(BuildConfig.SUPABASE_URL != null ? BuildConfig.SUPABASE_URL.trim() : "");
    }

    public String getSupabaseAnonKey() {
        String saved = prefs.getString(KEY_ANON_KEY, "").trim();
        if (!saved.isEmpty()) {
            return saved;
        }
        return BuildConfig.SUPABASE_ANON_KEY != null ? BuildConfig.SUPABASE_ANON_KEY.trim() : "";
    }

    public boolean isConfigured() {
        return !getSupabaseUrl().isEmpty() && !getSupabaseAnonKey().isEmpty();
    }

    public void saveCredentials(String projectUrl, String anonKey) {
        prefs.edit()
                .putString(KEY_URL, trimTrailingSlash(projectUrl.trim()))
                .putString(KEY_ANON_KEY, anonKey.trim())
                .apply();
    }

    public long getLastSyncEpochMs() {
        return prefs.getLong(KEY_LAST_SYNC, 0L);
    }

    /**
     * Pulls all active MCQs from Supabase table `public.mcq_questions` using PostgREST pagination.
     */
    public List<McqQuestion> fetchAllQuestions() throws Exception {
        String baseUrl = getSupabaseUrl();
        String apiKey = getSupabaseAnonKey();
        if (baseUrl.isEmpty() || apiKey.isEmpty()) {
            throw new IllegalStateException("Supabase URL and Anon Key are not configured yet.");
        }

        List<McqQuestion> allFetched = new ArrayList<>();
        int pageSize = 500;
        int offset = 0;

        while (true) {
            String endpoint = baseUrl
                    + "/rest/v1/mcq_questions?select=id,unit_id,subtopic_code,question,options,correct_index,explanation"
                    + "&is_active=eq.true&order=id.asc&limit=" + pageSize + "&offset=" + offset;

            HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("apikey", apiKey);
            if (apiKey.startsWith("eyJ")) {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            }
            conn.setRequestProperty("Accept", "application/json");

            int status = conn.getResponseCode();
            String body = readResponseBody(conn, status >= 200 && status < 300);
            conn.disconnect();

            if (status < 200 || status >= 300) {
                throw new RuntimeException("Supabase HTTP " + status + ": " + body);
            }

            JSONArray arr = new JSONArray(body);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                JSONArray optsArr = obj.getJSONArray("options");
                if (optsArr.length() < 4) {
                    continue;
                }
                String[] opts = new String[4];
                for (int j = 0; j < 4; j++) {
                    opts[j] = optsArr.getString(j);
                }
                allFetched.add(new McqQuestion(
                        obj.getString("id"),
                        obj.optString("unit_id", obj.optString("unitId", "U1")),
                        obj.optString("subtopic_code", obj.optString("subtopicCode", "")),
                        obj.getString("question"),
                        opts,
                        obj.optInt("correct_index", obj.optInt("correctIndex", 0)),
                        obj.optString("explanation", "")));
            }

            if (arr.length() < pageSize) {
                break;
            }
            offset += pageSize;
        }

        prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply();
        return allFetched;
    }

    /**
     * Upserts all syllabus units and bundled MCQs into Supabase (`syllabus_units` + `mcq_questions`).
     */
    public int seedBankToSupabase(
            List<SyllabusUnit> units,
            List<McqQuestion> questions,
            String writeKeyOverride) throws Exception {
        String baseUrl = getSupabaseUrl();
        String key = (writeKeyOverride != null && !writeKeyOverride.trim().isEmpty())
                ? writeKeyOverride.trim()
                : getSupabaseAnonKey();
        if (baseUrl.isEmpty() || key.isEmpty()) {
            throw new IllegalStateException("Supabase URL and API Key are required.");
        }

        JSONArray unitsPayload = new JSONArray();
        int sortOrder = 1;
        for (SyllabusUnit u : units) {
            JSONObject row = new JSONObject();
            row.put("id", u.getId());
            row.put("badge", u.getBadge());
            row.put("title", u.getTitle());
            row.put("exam_question_count", u.getExamQuestionCount());
            row.put("subtopics_summary", u.getSubtopicsSummary());
            row.put("reference_url", u.getReferenceUrl());
            row.put("sort_order", sortOrder++);
            unitsPayload.put(row);
        }
        postUpsertBatch(baseUrl + "/rest/v1/syllabus_units?on_conflict=id", key, unitsPayload);

        int batchSize = 150;
        int uploaded = 0;
        for (int start = 0; start < questions.size(); start += batchSize) {
            int end = Math.min(start + batchSize, questions.size());
            JSONArray batch = new JSONArray();
            for (int i = start; i < end; i++) {
                McqQuestion q = questions.get(i);
                JSONObject row = new JSONObject();
                row.put("id", q.getId());
                row.put("unit_id", q.getUnitId());
                row.put("subtopic_code", q.getSubtopicCode());
                row.put("question", q.getQuestion());
                JSONArray opts = new JSONArray();
                for (String o : q.getOptions()) {
                    opts.put(o);
                }
                row.put("options", opts);
                row.put("correct_index", q.getCorrectIndex());
                row.put("explanation", q.getExplanation());
                row.put("is_active", true);
                batch.put(row);
            }
            postUpsertBatch(baseUrl + "/rest/v1/mcq_questions?on_conflict=id", key, batch);
            uploaded += (end - start);
        }

        prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply();
        return uploaded;
    }

    /**
     * Non-blocking telemetry push for completed Mock Exams to `public.exam_attempts`,
     * automatically attaching `user_id` + JWT when the user is signed in.
     */
    public void recordMockAttemptAsync(
            final double netMarks,
            final int correct,
            final int wrong,
            final int skipped) {
        if (!isConfigured()) {
            return;
        }
        new Thread(() -> {
            try {
                SharedPreferences authPrefs = appContext.getSharedPreferences("loksewa_auth_session", Context.MODE_PRIVATE);
                String accessToken = authPrefs.getString("access_token", "");
                String userId = authPrefs.getString("user_id", "");

                String endpoint = getSupabaseUrl() + "/rest/v1/exam_attempts";
                String key = getSupabaseAnonKey();
                JSONObject payload = new JSONObject();
                payload.put("exam_title", "PSC Computer Technician Paper I Mock");
                payload.put("net_score", netMarks);
                payload.put("correct_count", correct);
                payload.put("wrong_count", wrong);
                payload.put("skipped_count", skipped);
                payload.put("passed", netMarks >= 40.0);
                if (!userId.isEmpty() && !accessToken.isEmpty()) {
                    payload.put("user_id", userId);
                }

                HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setDoOutput(true);
                conn.setRequestProperty("apikey", key);
                if (!accessToken.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + accessToken);
                } else if (key.startsWith("eyJ")) {
                    conn.setRequestProperty("Authorization", "Bearer " + key);
                }
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Prefer", "return=minimal");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }
                conn.getResponseCode();
                conn.disconnect();
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void postUpsertBatch(String url, String apiKey, JSONArray batch) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        conn.setRequestProperty("apikey", apiKey);
        if (apiKey.startsWith("eyJ")) {
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
        }
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");

        byte[] bytes = batch.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }
        int status = conn.getResponseCode();
        String resp = readResponseBody(conn, status >= 200 && status < 300);
        conn.disconnect();

        if (status < 200 || status >= 300) {
            throw new RuntimeException("Supabase Upsert HTTP " + status + ": " + resp);
        }
    }

    private String readResponseBody(HttpURLConnection conn, boolean ok) {
        try (InputStream is = ok ? conn.getInputStream() : conn.getErrorStream()) {
            if (is == null) {
                return "";
            }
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

    private String trimTrailingSlash(String url) {
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }
}
