package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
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
import np.com.loksewa.technician.data.ThemePrefs;
import np.com.loksewa.technician.model.McqQuestion;
import np.com.loksewa.technician.model.SyllabusUnit;

public class MainActivity extends AppCompatActivity {
    private QuestionRepository questionRepository;
    private ProgressRepository progressRepository;
    private SupabaseSyncClient supabaseClient;
    private SupabaseAuthClient authClient;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private TextView tvTopBarTitle;
    private TextView tvTopBarMeta;
    private ImageView btnThemeToggle;

    private View viewTabPractice;
    private View viewTabMock;
    private View viewTabRevision;
    private View viewTabAccount;

    private TextView tvHeroBankCount;
    private TextView tvHeroAccuracyLine;
    private TextView[] filterPills;

    private TextView tvStatQuestions;
    private TextView tvStatAccuracy;
    private TextView tvStatBestMock;
    private TextView tvBookmarksCount;
    private TextView tvMistakesCount;
    private TextView tvAvatarInitial;
    private TextView tvProfileName;
    private TextView tvProfileEmail;
    private TextView tvSyncStatusTitle;
    private MaterialButton btnAccountAction;
    private LinearLayout containerUnits;

    private String currentSearchQuery = "";
    private int currentCategoryFilter = 1; // 1 = Active Loaded, 0 = All, 2 = Core IT, 3 = GK/Mgmt
    private int activeTabId = R.id.nav_practice;

    private final ActivityResultLauncher<String[]> jsonFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleSelectedJsonUri);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        questionRepository = new QuestionRepository(this);
        progressRepository = new ProgressRepository(this);
        supabaseClient = new SupabaseSyncClient(this);
        authClient = new SupabaseAuthClient(this);

        tvTopBarTitle = findViewById(R.id.tvTopBarTitle);
        tvTopBarMeta = findViewById(R.id.tvTopBarMeta);
        btnThemeToggle = findViewById(R.id.btnThemeToggle);

        viewTabPractice = findViewById(R.id.viewTabPractice);
        viewTabMock = findViewById(R.id.viewTabMock);
        viewTabRevision = findViewById(R.id.viewTabRevision);
        viewTabAccount = findViewById(R.id.viewTabAccount);

        tvHeroBankCount = findViewById(R.id.tvHeroBankCount);
        tvHeroAccuracyLine = findViewById(R.id.tvHeroAccuracyLine);

        tvStatQuestions = findViewById(R.id.tvStatQuestions);
        tvStatAccuracy = findViewById(R.id.tvStatAccuracy);
        tvStatBestMock = findViewById(R.id.tvStatBestMock);
        tvBookmarksCount = findViewById(R.id.tvBookmarksCount);
        tvMistakesCount = findViewById(R.id.tvMistakesCount);
        tvAvatarInitial = findViewById(R.id.tvAvatarInitial);
        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvSyncStatusTitle = findViewById(R.id.tvSyncStatusTitle);
        btnAccountAction = findViewById(R.id.btnAccountAction);
        containerUnits = findViewById(R.id.containerUnits);

        updateThemeIcon();
        btnThemeToggle.setOnClickListener(v -> {
            ThemePrefs.toggleTheme(this);
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            switchTab(item.getItemId());
            return true;
        });

        findViewById(R.id.cardHeroQuickMock).setOnClickListener(v -> startOfficialMockExam());
        findViewById(R.id.cardFullMock).setOnClickListener(v -> startOfficialMockExam());
        findViewById(R.id.rowBookmarks).setOnClickListener(v -> startSavedSet(true));
        findViewById(R.id.rowMistakes).setOnClickListener(v -> startSavedSet(false));
        findViewById(R.id.btnSyllabus).setOnClickListener(v -> {
            startActivity(new Intent(this, SyllabusActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });
        findViewById(R.id.btnTypingCalc).setOnClickListener(v -> {
            startActivity(new Intent(this, TypingCalculatorActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        btnAccountAction.setOnClickListener(v -> onAccountActionClicked());

        findViewById(R.id.rowSupabaseSync).setOnClickListener(v -> {
            if (supabaseClient.isConfigured()) {
                String[] actions = {
                        "Sync latest questions now",
                        "Configure Supabase URL / Key"
                };
                new AlertDialog.Builder(this)
                        .setTitle("Cloud Question Sync")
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

        TextView pillLoaded = findViewById(R.id.pillFilterLoaded);
        TextView pillAll = findViewById(R.id.pillFilterAll);
        TextView pillTech = findViewById(R.id.pillFilterTech);
        TextView pillPart1 = findViewById(R.id.pillFilterPart1);
        filterPills = new TextView[]{pillAll, pillLoaded, pillTech, pillPart1};

        pillLoaded.setOnClickListener(v -> selectFilterPill(1));
        pillAll.setOnClickListener(v -> selectFilterPill(0));
        pillTech.setOnClickListener(v -> selectFilterPill(2));
        pillPart1.setOnClickListener(v -> selectFilterPill(3));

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

    private void updateThemeIcon() {
        boolean dark = ThemePrefs.isDarkMode(this);
        btnThemeToggle.setImageResource(dark ? R.drawable.ic_sun : R.drawable.ic_moon);
    }

    private void selectFilterPill(int filterMode) {
        currentCategoryFilter = filterMode;
        for (int i = 0; i < filterPills.length; i++) {
            boolean active = (i == filterMode);
            filterPills[i].setBackgroundResource(active
                    ? R.drawable.bg_filter_active
                    : R.drawable.bg_filter_inactive);
            filterPills[i].setTextColor(getColor(active ? R.color.white : R.color.text_secondary));
        }
        renderUnitCards();
    }

    private void switchTab(int itemId) {
        if (activeTabId == itemId) {
            return;
        }
        activeTabId = itemId;
        viewTabPractice.setVisibility(itemId == R.id.nav_practice ? View.VISIBLE : View.GONE);
        viewTabMock.setVisibility(itemId == R.id.nav_mock ? View.VISIBLE : View.GONE);
        viewTabRevision.setVisibility(itemId == R.id.nav_revision ? View.VISIBLE : View.GONE);
        viewTabAccount.setVisibility(itemId == R.id.nav_account ? View.VISIBLE : View.GONE);

        View activeView = itemId == R.id.nav_practice ? viewTabPractice
                : itemId == R.id.nav_mock ? viewTabMock
                : itemId == R.id.nav_revision ? viewTabRevision
                : viewTabAccount;

        float dy = 14f * getResources().getDisplayMetrics().density;
        activeView.setAlpha(0f);
        activeView.setTranslationY(dy);
        activeView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        updateTopBarForActiveTab();
    }

    private void updateTopBarForActiveTab() {
        if (activeTabId == R.id.nav_practice) {
            tvTopBarTitle.setText("LokSewa Pro");
            tvTopBarMeta.setText("Computer Technician · Paper I");
        } else if (activeTabId == R.id.nav_mock) {
            tvTopBarTitle.setText("Mock Simulator");
            tvTopBarMeta.setText("Official 45m · 100 Marks");
        } else if (activeTabId == R.id.nav_revision) {
            tvTopBarTitle.setText("Revision Hub");
            tvTopBarMeta.setText(progressRepository.getMastered().size() + " questions mastered");
        } else {
            tvTopBarTitle.setText("Account & Sync");
            tvTopBarMeta.setText(supabaseClient.isConfigured() ? "Supabase Connected" : "Local Mode");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateThemeIcon();
        refreshDashboard();
        if (supabaseClient.isConfigured()
                && System.currentTimeMillis() - supabaseClient.getLastSyncEpochMs() > 15_000L) {
            triggerSupabasePull(false);
        }
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdownNow();
        super.onDestroy();
    }

    private void onAccountActionClicked() {
        if (!authClient.isLoggedIn()) {
            Intent loginIntent = new Intent(this, LoginActivity.class);
            loginIntent.putExtra(LoginActivity.EXTRA_FORCE_LOGIN, true);
            startActivity(loginIntent);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Sign out?")
                .setMessage("Signed in as " + authClient.getUserEmail())
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign Out", (d, w) -> {
                    authClient.signOutAsync();
                    Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show();
                    Intent loginIntent = new Intent(this, LoginActivity.class);
                    loginIntent.putExtra(LoginActivity.EXTRA_FORCE_LOGIN, true);
                    startActivity(loginIntent);
                    finish();
                })
                .show();
    }

    private void refreshDashboard() {
        if (authClient.isLoggedIn()) {
            String name = authClient.getDisplayName();
            String email = authClient.getUserEmail();
            String initial = (name != null && !name.trim().isEmpty())
                    ? name.trim().substring(0, 1).toUpperCase(Locale.US)
                    : "U";
            tvAvatarInitial.setText(initial);
            tvProfileName.setText(name);
            tvProfileEmail.setText(email);
            btnAccountAction.setText("Sign Out");
        } else {
            tvAvatarInitial.setText("G");
            tvProfileName.setText("Guest Learner");
            tvProfileEmail.setText("Sign in to sync exam history");
            btnAccountAction.setText("Sign In");
        }

        int totalQs = questionRepository.getAllQuestions().size();
        String formattedTotal = NumberFormat.getIntegerInstance(Locale.US).format(totalQs);
        int accuracy = progressRepository.getAccuracyPercent();
        int masteredTotal = progressRepository.getMastered().size();

        tvHeroBankCount.setText(formattedTotal + " MCQs");
        tvHeroAccuracyLine.setText(accuracy + "% accuracy · " + masteredTotal + " mastered");

        tvSyncStatusTitle.setText(supabaseClient.isConfigured()
                ? "Cloud Question Sync · Live"
                : "Cloud Question Sync");
        tvStatQuestions.setText(formattedTotal + " verified LokSewa syllabus questions");
        tvStatAccuracy.setText(accuracy + "%");

        float bestMock = progressRepository.getBestMockScore();
        if (bestMock < 0f) {
            tvStatBestMock.setText("Not taken");
        } else {
            tvStatBestMock.setText(String.format(Locale.US, "%.1f / 100", bestMock));
        }

        int savedCount = progressRepository.getBookmarks().size();
        int mistakeCount = progressRepository.getMistakes().size();
        tvBookmarksCount.setText(savedCount == 1
                ? "1 question saved for review"
                : savedCount + " questions saved for review");
        tvMistakesCount.setText(mistakeCount == 1
                ? "1 missed question to retry"
                : mistakeCount + " missed questions to retry");

        updateTopBarForActiveTab();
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
        etAnonKey.setHint("Supabase Publishable / Anon Key");
        etAnonKey.setText(supabaseClient.getSupabaseAnonKey());
        etAnonKey.setMinLines(2);
        layout.addView(etAnonKey);

        new AlertDialog.Builder(this)
                .setTitle("Supabase Cloud Settings")
                .setView(layout)
                .setPositiveButton("Save & Sync", (dialog, which) -> {
                    supabaseClient.saveCredentials(
                            etUrl.getText().toString(),
                            etAnonKey.getText().toString());
                    refreshDashboard();
                    triggerSupabasePull(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void triggerSupabasePull(boolean showToastFeedback) {
        if (!supabaseClient.isConfigured()) {
            return;
        }
        if (showToastFeedback) {
            Toast.makeText(this, "Syncing questions...", Toast.LENGTH_SHORT).show();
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
                                "Synced " + count + " questions",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (showToastFeedback) {
                    runOnUiThread(() -> Toast.makeText(
                            this,
                            "Sync failed: " + e.getMessage(),
                            Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void bindUnitVisualTheme(
            String unitId,
            boolean hasQuestions,
            FrameLayout box,
            ImageView icon,
            TextView badge) {
        if (!hasQuestions) {
            box.setBackgroundResource(R.drawable.bg_unit_squircle_muted);
            icon.setImageResource(R.drawable.ic_subj_office);
            badge.setTextColor(getColor(R.color.text_muted));
            return;
        }
        switch (unitId) {
            case "U2":
                box.setBackgroundResource(R.drawable.bg_squircle_amber);
                icon.setImageResource(R.drawable.ic_subj_hardware);
                badge.setTextColor(getColor(R.color.subj_amber));
                break;
            case "U3":
                box.setBackgroundResource(R.drawable.bg_squircle_cyan);
                icon.setImageResource(R.drawable.ic_subj_os);
                badge.setTextColor(getColor(R.color.subj_cyan));
                break;
            case "U4":
                box.setBackgroundResource(R.drawable.bg_squircle_cyan);
                icon.setImageResource(R.drawable.ic_subj_network);
                badge.setTextColor(getColor(R.color.subj_cyan));
                break;
            case "U6":
                box.setBackgroundResource(R.drawable.bg_squircle_emerald);
                icon.setImageResource(R.drawable.ic_subj_db);
                badge.setTextColor(getColor(R.color.subj_emerald));
                break;
            case "U7":
                box.setBackgroundResource(R.drawable.bg_squircle_amber);
                icon.setImageResource(R.drawable.ic_subj_office);
                badge.setTextColor(getColor(R.color.subj_amber));
                break;
            case "U8":
            case "U9":
            case "U11":
                box.setBackgroundResource(R.drawable.bg_unit_squircle);
                icon.setImageResource(R.drawable.ic_subj_code);
                badge.setTextColor(getColor(R.color.subj_indigo));
                break;
            case "U10":
                box.setBackgroundResource(R.drawable.bg_squircle_rose);
                icon.setImageResource(R.drawable.ic_subj_shield);
                badge.setTextColor(getColor(R.color.subj_rose));
                break;
            default:
                box.setBackgroundResource(R.drawable.bg_unit_squircle);
                icon.setImageResource(R.drawable.ic_subj_cpu);
                badge.setTextColor(getColor(R.color.subj_indigo));
                break;
        }
    }

    private String formatUnitLabel(String unitId) {
        if ("P1_GA".equals(unitId)) return "PART I · GK";
        if ("P1_PM".equals(unitId)) return "PART I · MGMT";
        if (unitId.startsWith("U") && unitId.length() == 2) {
            return "UNIT 0" + unitId.substring(1);
        }
        if (unitId.startsWith("U")) {
            return "UNIT " + unitId.substring(1);
        }
        return unitId;
    }

    private void renderUnitCards() {
        containerUnits.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        Set<String> masteredIds = progressRepository.getMastered();

        List<SyllabusUnit> allUnits = questionRepository.getSyllabusUnits();
        int activeUnitCount = 0;
        for (SyllabusUnit u : allUnits) {
            if (!questionRepository.getQuestionsByUnit(u.getId()).isEmpty()) {
                activeUnitCount++;
            }
        }
        if (filterPills != null && filterPills.length >= 2) {
            filterPills[0].setText("Full Syllabus (" + allUnits.size() + ")");
            filterPills[1].setText("Active Units (" + activeUnitCount + ")");
        }

        for (SyllabusUnit unit : allUnits) {
            List<McqQuestion> unitQuestions = questionRepository.getQuestionsByUnit(unit.getId());
            if (!matchesCategoryAndSearch(unit, unitQuestions)) {
                continue;
            }

            View card = inflater.inflate(R.layout.item_unit_card, containerUnits, false);
            FrameLayout flIconBox = card.findViewById(R.id.flUnitIconBox);
            ImageView ivIcon = card.findViewById(R.id.ivUnitIcon);
            TextView tvBadge = card.findViewById(R.id.tvUnitBadge);
            TextView tvMarksTag = card.findViewById(R.id.tvUnitMarksTag);
            TextView tvTitle = card.findViewById(R.id.tvUnitTitle);
            TextView tvSubtopics = card.findViewById(R.id.tvUnitSubtopics);
            ProgressBar pbMastery = card.findViewById(R.id.pbUnitMastery);

            tvBadge.setText(formatUnitLabel(unit.getId()));
            tvMarksTag.setText("· " + unit.getExamMarks() + " MARKS");
            tvTitle.setText(unit.getTitle());

            int qCount = unitQuestions.size();
            bindUnitVisualTheme(unit.getId(), qCount > 0, flIconBox, ivIcon, tvBadge);

            int masteredCount = 0;
            for (McqQuestion q : unitQuestions) {
                if (masteredIds.contains(q.getId())) {
                    masteredCount++;
                }
            }

            if (qCount > 0) {
                if (masteredCount > 0) {
                    tvSubtopics.setText(masteredCount + " / " + qCount + " mastered");
                    int progress = Math.round((masteredCount * 100.0f) / qCount);
                    pbMastery.setProgress(progress);
                    pbMastery.setVisibility(View.VISIBLE);
                } else {
                    tvSubtopics.setText(qCount + " verified questions");
                    pbMastery.setVisibility(View.GONE);
                }
            } else {
                tvSubtopics.setText("Nepal statute module · Coming soon");
                pbMastery.setVisibility(View.GONE);
            }

            card.setOnClickListener(v -> {
                if (unitQuestions.isEmpty()) {
                    Toast.makeText(this, "Questions for this Nepal-specific unit will be added soon.", Toast.LENGTH_SHORT).show();
                    return;
                }
                v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(70L).withEndAction(() -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(85L).start();
                    List<McqQuestion> copy = new java.util.ArrayList<>(unitQuestions);
                    Collections.shuffle(copy);
                    ExamSessionStore.startSession(copy, false, unit.getTitle(), unit.getId());
                    startActivity(new Intent(this, QuizActivity.class));
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                }).start();
            });

            int childIdx = containerUnits.getChildCount();
            if (childIdx < 8 && currentSearchQuery.isEmpty()) {
                float dy = 12f * getResources().getDisplayMetrics().density;
                card.setAlpha(0f);
                card.setTranslationY(dy);
                card.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(childIdx * 20L)
                        .setDuration(190L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }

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
                || unit.getId().toLowerCase(Locale.US).contains(currentSearchQuery)) {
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
        ExamSessionStore.startSession(mockSet, true, "Paper I Mock Exam", null);
        startActivity(new Intent(this, QuizActivity.class));
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    private void startSavedSet(boolean bookmarksMode) {
        Set<String> ids = bookmarksMode ? progressRepository.getBookmarks() : progressRepository.getMistakes();
        List<McqQuestion> list = questionRepository.getQuestionsByIds(ids);
        if (list.isEmpty()) {
            String msg = bookmarksMode
                    ? "No saved questions yet. Tap the bookmark icon inside any question to save it."
                    : "No mistakes recorded yet.";
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            return;
        }
        Collections.shuffle(list);
        ExamSessionStore.startSession(
                list,
                false,
                bookmarksMode ? "Saved Questions" : "Mistake Revision",
                null);
        startActivity(new Intent(this, QuizActivity.class));
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    private void showImportDialog() {
        String[] options = {"Choose .json file", "Paste JSON array"};
        new AlertDialog.Builder(this)
                .setTitle("Import Questions")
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
                .setTitle("Paste JSON Array")
                .setView(input)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        int count = questionRepository.importCustomJsonPack(input.getText().toString());
                        refreshDashboard();
                        Toast.makeText(this, "Imported " + count + " questions", Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, "Imported " + count + " questions", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
