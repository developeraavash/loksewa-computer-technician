package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.ExamSessionStore;
import np.com.loksewa.technician.data.ProgressRepository;
import np.com.loksewa.technician.data.QuestionRepository;
import np.com.loksewa.technician.data.SupabaseAuthClient;
import np.com.loksewa.technician.data.SupabaseSyncClient;
import np.com.loksewa.technician.model.McqQuestion;
import np.com.loksewa.technician.model.SyllabusUnit;

public class MainActivity extends AppCompatActivity {
    private QuestionRepository questionRepository;
    private ProgressRepository progressRepository;
    private SupabaseSyncClient supabaseClient;
    private SupabaseAuthClient authClient;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private TextView tvAccountChip;
    private TextView tvHeroSubtitle;
    private TextView tvStatQuestions;
    private TextView tvStatAccuracy;
    private TextView tvStatBestMock;
    private MaterialButton btnBookmarks;
    private MaterialButton btnMistakes;
    private MaterialButton btnSupabaseSync;
    private LinearLayout containerUnits;

    private String currentSearchQuery = "";
    private int currentCategoryFilter = 0; // 0 = All, 1 = Loaded, 2 = Technical IT, 3 = Part I GK/PM

    private final ActivityResultLauncher<String[]> jsonFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleSelectedJsonUri);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        questionRepository = new QuestionRepository(this);
        progressRepository = new ProgressRepository(this);
        supabaseClient = new SupabaseSyncClient(this);
        authClient = new SupabaseAuthClient(this);

        tvAccountChip = findViewById(R.id.tvAccountChip);
        tvHeroSubtitle = findViewById(R.id.tvHeroSubtitle);
        tvStatQuestions = findViewById(R.id.tvStatQuestions);
        tvStatAccuracy = findViewById(R.id.tvStatAccuracy);
        tvStatBestMock = findViewById(R.id.tvStatBestMock);
        btnBookmarks = findViewById(R.id.btnBookmarks);
        btnMistakes = findViewById(R.id.btnMistakes);
        btnSupabaseSync = findViewById(R.id.btnSupabaseSync);
        containerUnits = findViewById(R.id.containerUnits);

        tvAccountChip.setOnClickListener(v -> onAccountChipClicked());
        findViewById(R.id.cardFullMock).setOnClickListener(v -> startOfficialMockExam());
        btnBookmarks.setOnClickListener(v -> startSavedSet(true));
        btnMistakes.setOnClickListener(v -> startSavedSet(false));

        findViewById(R.id.btnSyllabus).setOnClickListener(v ->
                startActivity(new Intent(this, SyllabusActivity.class)));

        findViewById(R.id.btnTypingCalc).setOnClickListener(v ->
                startActivity(new Intent(this, TypingCalculatorActivity.class)));

        btnSupabaseSync.setOnClickListener(v -> {
            if (supabaseClient.isConfigured()) {
                String[] actions = {
                        "↻ Sync Latest MCQs from Supabase Now",
                        "⚙ Configure Supabase URL / API Key"
                };
                new AlertDialog.Builder(this)
                        .setTitle("Supabase Live Cloud (" + questionRepository.getAllQuestions().size() + " MCQs)")
                        .setItems(actions, (d, which) -> {
                            if (which == 0) {
                                triggerSupabasePull(true);
                            } else {
                                showSupabaseCloudDialog();
                            }
                        })
                        .show();
            } else {
                showSupabaseCloudDialog();
            }
        });
        findViewById(R.id.btnImportJson).setOnClickListener(v -> showImportDialog());

        ChipGroup chipGroup = findViewById(R.id.chipGroupCategory);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipFilterLoaded)) {
                currentCategoryFilter = 1;
            } else if (checkedIds.contains(R.id.chipFilterTech)) {
                currentCategoryFilter = 2;
            } else if (checkedIds.contains(R.id.chipFilterPart1)) {
                currentCategoryFilter = 3;
            } else {
                currentCategoryFilter = 0;
            }
            renderUnitCards();
        });

        EditText etSearch = findViewById(R.id.etSearchUnits);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s.toString().trim().toLowerCase(Locale.US);
                renderUnitCards();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        if (supabaseClient.isConfigured()) {
            triggerSupabasePull(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
        if (supabaseClient.isConfigured()
                && System.currentTimeMillis() - supabaseClient.getLastSyncEpochMs() > 10_000L) {
            triggerSupabasePull(false);
        }
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdownNow();
        super.onDestroy();
    }

    private void onAccountChipClicked() {
        if (!authClient.isLoggedIn()) {
            Intent loginIntent = new Intent(this, LoginActivity.class);
            loginIntent.putExtra(LoginActivity.EXTRA_FORCE_LOGIN, true);
            startActivity(loginIntent);
            return;
        }

        String info = "Name: " + authClient.getDisplayName()
                + "\nEmail: " + authClient.getUserEmail()
                + "\nProvider: " + authClient.getProvider().toUpperCase(Locale.US)
                + "\n\nYour mock exam attempts automatically sync to your Supabase account.";

        new AlertDialog.Builder(this)
                .setTitle("Signed In Account")
                .setMessage(info)
                .setPositiveButton("Close", null)
                .setNegativeButton("Sign Out", (d, w) -> {
                    authClient.signOutAsync();
                    Toast.makeText(this, "Signed out.", Toast.LENGTH_SHORT).show();
                    Intent loginIntent = new Intent(this, LoginActivity.class);
                    loginIntent.putExtra(LoginActivity.EXTRA_FORCE_LOGIN, true);
                    startActivity(loginIntent);
                    finish();
                })
                .show();
    }

    private void refreshDashboard() {
        if (authClient.isLoggedIn()) {
            tvAccountChip.setText("✓ " + authClient.getDisplayName());
            tvHeroSubtitle.setText("Welcome, " + authClient.getUserEmail() + " · 2080/10/22 Syllabus");
        } else {
            tvAccountChip.setText("👤 Sign In");
            tvHeroSubtitle.setText("Non-Gazetted 1st Class · Effective 2080/10/22");
        }

        List<McqQuestion> all = questionRepository.getAllQuestions();
        tvStatQuestions.setText(String.valueOf(all.size()));
        tvStatAccuracy.setText(progressRepository.getAccuracyPercent() + "%");

        float bestMock = progressRepository.getBestMockScore();
        if (bestMock < 0f) {
            tvStatBestMock.setText("--/100");
        } else {
            tvStatBestMock.setText(String.format(Locale.US, "%.1f/100", bestMock));
        }

        btnBookmarks.setText("★ Saved (" + progressRepository.getBookmarks().size() + ")");
        btnMistakes.setText("✗ Mistakes (" + progressRepository.getMistakes().size() + ")");
        btnSupabaseSync.setText(supabaseClient.isConfigured() ? "☁ Supabase Connected" : "☁ Connect Supabase");

        renderUnitCards();
    }

    private void showSupabaseCloudDialog() {
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * d);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, pad, pad, pad);

        EditText etUrl = new EditText(this);
        etUrl.setHint("https://your-project.supabase.co");
        etUrl.setText(supabaseClient.getSupabaseUrl());
        etUrl.setSingleLine(true);
        layout.addView(etUrl);

        EditText etAnonKey = new EditText(this);
        etAnonKey.setHint("Supabase Anon / Publishable API Key");
        etAnonKey.setText(supabaseClient.getSupabaseAnonKey());
        etAnonKey.setMinLines(2);
        layout.addView(etAnonKey);

        EditText etServiceKey = new EditText(this);
        etServiceKey.setHint("(Optional) Service Role Key — only needed for Admin Push/Seed");
        etServiceKey.setMinLines(2);
        layout.addView(etServiceKey);

        new AlertDialog.Builder(this)
                .setTitle("Supabase Cloud Database Sync")
                .setMessage("Sync active MCQs from `public.mcq_questions` or push the bundled syllabus bank directly to your Supabase project.")
                .setView(layout)
                .setPositiveButton("Save & Pull Cloud", (dialog, which) -> {
                    supabaseClient.saveCredentials(
                            etUrl.getText().toString(),
                            etAnonKey.getText().toString());
                    refreshDashboard();
                    triggerSupabasePull(true);
                })
                .setNeutralButton("Seed Local → Supabase", (dialog, which) -> {
                    supabaseClient.saveCredentials(
                            etUrl.getText().toString(),
                            etAnonKey.getText().toString());
                    refreshDashboard();
                    triggerSupabaseSeed(etServiceKey.getText().toString());
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void triggerSupabasePull(boolean showToastFeedback) {
        if (!supabaseClient.isConfigured()) {
            if (showToastFeedback) {
                Toast.makeText(this, "Enter Supabase Project URL and Anon Key first.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (showToastFeedback) {
            Toast.makeText(this, "Syncing MCQs from Supabase...", Toast.LENGTH_SHORT).show();
        }
        ioExecutor.execute(() -> {
            try {
                List<McqQuestion> remote = supabaseClient.fetchAllQuestions();
                int count = questionRepository.saveSupabaseQuestionsToCache(remote);
                runOnUiThread(() -> {
                    refreshDashboard();
                    if (showToastFeedback) {
                        Toast.makeText(
                                this,
                                "Synced " + count + " live MCQs from Supabase!",
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                if (showToastFeedback) {
                    runOnUiThread(() -> Toast.makeText(
                            this,
                            "Supabase sync error: " + e.getMessage(),
                            Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void triggerSupabaseSeed(String writeKeyOverride) {
        Toast.makeText(this, "Uploading syllabus units & MCQs to Supabase...", Toast.LENGTH_SHORT).show();
        final List<SyllabusUnit> units = questionRepository.getSyllabusUnits();
        final List<McqQuestion> allQuestions = questionRepository.getAllQuestions();
        ioExecutor.execute(() -> {
            try {
                int uploaded = supabaseClient.seedBankToSupabase(units, allQuestions, writeKeyOverride);
                runOnUiThread(() -> Toast.makeText(
                        this,
                        "Uploaded " + uploaded + " MCQs + 14 syllabus units to Supabase!",
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(
                        this,
                        "Seed failed: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private void renderUnitCards() {
        containerUnits.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        Set<String> masteredIds = progressRepository.getMastered();

        for (SyllabusUnit unit : questionRepository.getSyllabusUnits()) {
            List<McqQuestion> unitQuestions = questionRepository.getQuestionsByUnit(unit.getId());
            if (!matchesCategoryAndSearch(unit, unitQuestions)) {
                continue;
            }

            View card = inflater.inflate(R.layout.item_unit_card, containerUnits, false);
            TextView tvBadge = card.findViewById(R.id.tvUnitBadge);
            TextView tvCountPill = card.findViewById(R.id.tvUnitCountPill);
            TextView tvWeight = card.findViewById(R.id.tvExamWeight);
            TextView tvTitle = card.findViewById(R.id.tvUnitTitle);
            TextView tvSubtopics = card.findViewById(R.id.tvUnitSubtopics);
            ProgressBar pbMastery = card.findViewById(R.id.pbUnitMastery);
            TextView tvStats = card.findViewById(R.id.tvUnitStats);
            TextView btnRef = card.findViewById(R.id.btnSanfoundryRef);
            MaterialButton btnPractice = card.findViewById(R.id.btnPracticeUnit);

            tvBadge.setText(unit.getBadge());
            tvWeight.setText(unit.getExamQuestionCount() + "×2 = " + unit.getExamMarks() + "M");
            tvTitle.setText(unit.getTitle());
            tvSubtopics.setText(unit.getSubtopicsSummary());

            int qCount = unitQuestions.size();
            if (qCount > 0) {
                tvCountPill.setText(qCount + " MCQs");
                tvCountPill.setBackgroundColor(getColor(R.color.emerald_light));
                tvCountPill.setTextColor(getColor(R.color.emerald));
                btnPractice.setAlpha(1.0f);
                btnPractice.setText("Practice →");
            } else {
                tvCountPill.setText("Syncing Soon");
                tvCountPill.setBackgroundColor(getColor(R.color.amber_light));
                tvCountPill.setTextColor(getColor(R.color.amber));
                btnPractice.setAlpha(0.6f);
                btnPractice.setText("0 Qs");
            }

            int masteredCount = 0;
            for (McqQuestion q : unitQuestions) {
                if (masteredIds.contains(q.getId())) {
                    masteredCount++;
                }
            }
            int progress = unitQuestions.isEmpty() ? 0 : Math.round((masteredCount * 100.0f) / unitQuestions.size());
            pbMastery.setProgress(progress);
            tvStats.setText(masteredCount + "/" + qCount + " Mastered");

            if (unit.getReferenceUrl().contains("sanfoundry.com")) {
                btnRef.setText("Sanfoundry ↗");
            } else {
                btnRef.setText("Official Ref ↗");
            }
            btnRef.setOnClickListener(v -> {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(unit.getReferenceUrl()));
                startActivity(browserIntent);
            });

            View.OnClickListener practiceAction = v -> {
                if (unitQuestions.isEmpty()) {
                    Toast.makeText(this, "Harvesting MCQs for this unit — tap Supabase Sync soon!", Toast.LENGTH_SHORT).show();
                    return;
                }
                List<McqQuestion> copy = new java.util.ArrayList<>(unitQuestions);
                Collections.shuffle(copy);
                ExamSessionStore.startSession(copy, false, unit.getTitle(), unit.getId());
                startActivity(new Intent(this, QuizActivity.class));
            };

            btnPractice.setOnClickListener(practiceAction);
            card.setOnClickListener(practiceAction);

            containerUnits.addView(card);
        }
    }

    private boolean matchesCategoryAndSearch(SyllabusUnit unit, List<McqQuestion> questions) {
        boolean isPart1 = unit.getId().startsWith("P1_");
        if (currentCategoryFilter == 1 && questions.isEmpty()) {
            return false;
        }
        if (currentCategoryFilter == 2 && isPart1) {
            return false;
        }
        if (currentCategoryFilter == 3 && !isPart1) {
            return false;
        }

        if (currentSearchQuery.isEmpty()) {
            return true;
        }
        if (unit.getTitle().toLowerCase(Locale.US).contains(currentSearchQuery)
                || unit.getSubtopicsSummary().toLowerCase(Locale.US).contains(currentSearchQuery)
                || unit.getBadge().toLowerCase(Locale.US).contains(currentSearchQuery)) {
            return true;
        }
        for (McqQuestion q : questions) {
            if (q.getQuestion().toLowerCase(Locale.US).contains(currentSearchQuery)
                    || q.getSubtopicCode().toLowerCase(Locale.US).contains(currentSearchQuery)) {
                return true;
            }
        }
        return false;
    }

    private void startOfficialMockExam() {
        List<McqQuestion> mockSet = questionRepository.buildOfficialMockExam50();
        if (mockSet.isEmpty()) {
            Toast.makeText(this, "Question bank is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        ExamSessionStore.startSession(mockSet, true, "PSC Paper I Mock Exam (50 Qs)", null);
        startActivity(new Intent(this, QuizActivity.class));
    }

    private void startSavedSet(boolean bookmarksMode) {
        Set<String> ids = bookmarksMode ? progressRepository.getBookmarks() : progressRepository.getMistakes();
        List<McqQuestion> list = questionRepository.getQuestionsByIds(ids);
        if (list.isEmpty()) {
            String msg = bookmarksMode
                    ? "No bookmarked MCQs yet. Tap '☆ Save' inside any quiz to bookmark!"
                    : "Zero recorded mistakes! Practice or take a Mock Exam first.";
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            return;
        }
        Collections.shuffle(list);
        ExamSessionStore.startSession(
                list,
                false,
                bookmarksMode ? "Bookmarked MCQs" : "Mistake Revision",
                null);
        startActivity(new Intent(this, QuizActivity.class));
    }

    private void showImportDialog() {
        String[] options = {"Pick .json file from device", "Paste JSON array directly"};
        new AlertDialog.Builder(this)
                .setTitle("Import Custom MCQ Pack")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        jsonFileLauncher.launch(new String[]{"application/json", "text/*"});
                    } else {
                        showPasteJsonDialog();
                    }
                })
                .show();
    }

    private void showPasteJsonDialog() {
        final EditText input = new EditText(this);
        input.setHint("[{\"unitId\":\"U1\",\"subtopicCode\":\"1.1\",\"question\":\"...\",\"options\":[\"a\",\"b\",\"c\",\"d\"],\"correctIndex\":0,\"explanation\":\"...\"}]");
        input.setMinLines(6);
        input.setPadding(36, 28, 36, 28);

        new AlertDialog.Builder(this)
                .setTitle("Paste MCQ JSON Array")
                .setView(input)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        int count = questionRepository.importCustomJsonPack(input.getText().toString());
                        refreshDashboard();
                        Toast.makeText(this, "Imported " + count + " MCQs!", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Invalid JSON: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void handleSelectedJsonUri(Uri uri) {
        if (uri == null) {
            return;
        }
        try (InputStream is = getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            int count = questionRepository.importCustomJsonPack(sb.toString());
            refreshDashboard();
            Toast.makeText(this, "Successfully imported " + count + " MCQs!", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
