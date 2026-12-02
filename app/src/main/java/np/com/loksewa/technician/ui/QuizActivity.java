package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import java.util.List;
import java.util.Locale;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.ExamSessionStore;
import np.com.loksewa.technician.data.ProgressRepository;
import np.com.loksewa.technician.model.McqQuestion;

public class QuizActivity extends AppCompatActivity {
    private static final long MOCK_EXAM_DURATION_MS = 45L * 60L * 1000L; // 45 minutes per PSC syllabus

    private List<McqQuestion> questions;
    private int[] userChoices;
    private boolean[] practiceLocked;
    private boolean isMockExam;
    private int currentIndex = 0;

    private ProgressRepository progressRepository;
    private CountDownTimer examTimer;

    private TextView tvHeaderTitle;
    private TextView tvLiveSessionStats;
    private TextView tvTimer;
    private HorizontalScrollView hsvQuestionStrip;
    private LinearLayout llQuestionStrip;
    private TextView[] stripChips;
    private ProgressBar pbProgress;
    private ScrollView svQuizContent;

    private TextView tvCounter;
    private TextView tvSubtopic;
    private TextView btnBookmark;
    private TextView tvQuestionText;
    private TextView tvCodeSnippet;

    private MaterialCardView[] optionCards;
    private TextView[] optionBadges;
    private TextView[] optionTexts;
    private TextView[] optionTags;

    private TextView btnClearChoice;
    private MaterialCardView cardExplanation;
    private TextView tvVerdictHeader;
    private TextView tvExplanationBody;
    private MaterialButton btnPrev;
    private MaterialButton btnNextOrSubmit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);

        questions = ExamSessionStore.getActiveQuestions();
        userChoices = ExamSessionStore.getUserChoices();
        isMockExam = ExamSessionStore.isMockExamMode();
        if (questions == null || questions.isEmpty()) {
            finish();
            return;
        }
        practiceLocked = new boolean[questions.size()];
        progressRepository = new ProgressRepository(this);

        tvHeaderTitle = findViewById(R.id.tvQuizHeaderTitle);
        tvLiveSessionStats = findViewById(R.id.tvLiveSessionStats);
        tvTimer = findViewById(R.id.tvTimer);
        hsvQuestionStrip = findViewById(R.id.hsvQuestionStrip);
        llQuestionStrip = findViewById(R.id.llQuestionStrip);
        pbProgress = findViewById(R.id.pbQuizProgress);
        svQuizContent = findViewById(R.id.svQuizContent);

        tvCounter = findViewById(R.id.tvQuestionCounter);
        tvSubtopic = findViewById(R.id.tvSubtopicTag);
        btnBookmark = findViewById(R.id.btnBookmarkToggle);
        tvQuestionText = findViewById(R.id.tvQuestionText);
        tvCodeSnippet = findViewById(R.id.tvCodeSnippet);

        optionCards = new MaterialCardView[]{
                findViewById(R.id.cardOptA),
                findViewById(R.id.cardOptB),
                findViewById(R.id.cardOptC),
                findViewById(R.id.cardOptD)
        };
        optionBadges = new TextView[]{
                findViewById(R.id.tvBadgeA),
                findViewById(R.id.tvBadgeB),
                findViewById(R.id.tvBadgeC),
                findViewById(R.id.tvBadgeD)
        };
        optionTexts = new TextView[]{
                findViewById(R.id.tvOptionA),
                findViewById(R.id.tvOptionB),
                findViewById(R.id.tvOptionC),
                findViewById(R.id.tvOptionD)
        };
        optionTags = new TextView[]{
                findViewById(R.id.tvTagA),
                findViewById(R.id.tvTagB),
                findViewById(R.id.tvTagC),
                findViewById(R.id.tvTagD)
        };

        btnClearChoice = findViewById(R.id.btnClearChoice);
        cardExplanation = findViewById(R.id.cardExplanation);
        tvVerdictHeader = findViewById(R.id.tvVerdictHeader);
        tvExplanationBody = findViewById(R.id.tvExplanationBody);
        btnPrev = findViewById(R.id.btnPrevQuestion);
        btnNextOrSubmit = findViewById(R.id.btnNextOrSubmit);

        tvHeaderTitle.setText(ExamSessionStore.getSessionTitle());

        TextView btnBack = findViewById(R.id.btnBackQuiz);
        btnBack.setText(isMockExam ? "← Exit" : "← Back");
        btnBack.setOnClickListener(v -> handleExitRequest());
        findViewById(R.id.btnPalette).setOnClickListener(v -> showQuestionGridSheet());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleExitRequest();
            }
        });

        for (int i = 0; i < 4; i++) {
            final int choiceIdx = i;
            optionCards[i].setOnClickListener(v -> onOptionClicked(choiceIdx));
        }

        btnClearChoice.setOnClickListener(v -> {
            if (isMockExam) {
                userChoices[currentIndex] = -1;
                renderCurrentQuestion();
            }
        });

        btnBookmark.setOnClickListener(v -> {
            McqQuestion q = questions.get(currentIndex);
            boolean saved = progressRepository.toggleBookmark(q.getId());
            btnBookmark.setText(saved ? "★ Saved" : "☆ Save");
        });

        btnPrev.setOnClickListener(v -> {
            if (currentIndex > 0) {
                currentIndex--;
                svQuizContent.scrollTo(0, 0);
                renderCurrentQuestion();
            }
        });

        btnNextOrSubmit.setOnClickListener(v -> {
            if (currentIndex < questions.size() - 1) {
                currentIndex++;
                svQuizContent.scrollTo(0, 0);
                renderCurrentQuestion();
            } else {
                showSessionEndSheet(true);
            }
        });

        buildQuestionNumberStrip();

        if (isMockExam) {
            tvTimer.setVisibility(View.VISIBLE);
            startCountdownTimer();
        } else {
            tvTimer.setText("Practice");
            tvTimer.setTextColor(getColor(R.color.sky_light));
        }

        renderCurrentQuestion();
    }

    private void buildQuestionNumberStrip() {
        llQuestionStrip.removeAllViews();
        stripChips = new TextView[questions.size()];
        float d = getResources().getDisplayMetrics().density;
        int heightPx = Math.round(30 * d);
        int minWidthPx = Math.round(34 * d);
        int padH = Math.round(9 * d);
        int gapPx = Math.round(6 * d);

        for (int i = 0; i < questions.size(); i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, heightPx);
            if (i > 0) {
                lp.setMarginStart(gapPx);
            }
            chip.setLayoutParams(lp);
            chip.setMinWidth(minWidthPx);
            chip.setPadding(padH, 0, padH, 0);
            chip.setGravity(Gravity.CENTER);
            chip.setText(String.valueOf(i + 1));
            chip.setTextSize(11.5f);
            chip.setTypeface(chip.getTypeface(), Typeface.BOLD);
            chip.setOnClickListener(v -> {
                currentIndex = idx;
                svQuizContent.scrollTo(0, 0);
                renderCurrentQuestion();
            });
            stripChips[i] = chip;
            llQuestionStrip.addView(chip);
        }
    }

    private void updateQuestionStripStyles() {
        for (int i = 0; i < questions.size(); i++) {
            TextView chip = stripChips[i];
            if (i == currentIndex) {
                chip.setBackgroundResource(R.drawable.bg_letter_selected);
                chip.setTextColor(getColor(R.color.white));
            } else if (!isMockExam && practiceLocked[i]) {
                boolean right = userChoices[i] == questions.get(i).getCorrectIndex();
                chip.setBackgroundResource(right ? R.drawable.bg_letter_correct : R.drawable.bg_letter_wrong);
                chip.setTextColor(getColor(R.color.white));
            } else if (userChoices[i] != -1) {
                chip.setBackgroundResource(R.drawable.bg_badge_pill);
                chip.setTextColor(getColor(R.color.royal_blue_dark));
            } else {
                chip.setBackgroundResource(R.drawable.bg_stat_tile);
                chip.setTextColor(getColor(R.color.sky_light));
            }
        }

        final View activeChip = stripChips[currentIndex];
        hsvQuestionStrip.post(() -> {
            int scrollX = activeChip.getLeft() - (hsvQuestionStrip.getWidth() / 2) + (activeChip.getWidth() / 2);
            hsvQuestionStrip.smoothScrollTo(Math.max(0, scrollX), 0);
        });
    }

    private void updateLiveHeaderStats() {
        if (isMockExam) {
            int answered = countAnswered();
            tvLiveSessionStats.setText("Answered " + answered + "/" + questions.size() + " · -20% Neg. Marking");
        } else {
            int right = 0;
            int wrong = 0;
            for (int i = 0; i < questions.size(); i++) {
                if (practiceLocked[i]) {
                    if (userChoices[i] == questions.get(i).getCorrectIndex()) {
                        right++;
                    } else {
                        wrong++;
                    }
                }
            }
            tvLiveSessionStats.setText("✓ " + right + " Correct   ·   ✗ " + wrong + " Wrong");
        }
    }

    private int countAnswered() {
        int answered = 0;
        for (int c : userChoices) {
            if (c != -1) answered++;
        }
        return answered;
    }

    private void startCountdownTimer() {
        examTimer = new CountDownTimer(MOCK_EXAM_DURATION_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long totalSec = millisUntilFinished / 1000L;
                long mins = totalSec / 60L;
                long secs = totalSec % 60L;
                tvTimer.setText(String.format(Locale.US, "⏱ %02d:%02d", mins, secs));
            }

            @Override
            public void onFinish() {
                tvTimer.setText("⏱ 00:00");
                finishAndOpenResults();
            }
        }.start();
    }

    private void onOptionClicked(int selectedIndex) {
        if (!isMockExam && practiceLocked[currentIndex]) {
            return;
        }
        userChoices[currentIndex] = selectedIndex;
        if (!isMockExam) {
            practiceLocked[currentIndex] = true;
            McqQuestion q = questions.get(currentIndex);
            progressRepository.recordQuestionOutcome(q.getId(), selectedIndex == q.getCorrectIndex());
        }
        renderCurrentQuestion();
    }

    private void renderCurrentQuestion() {
        McqQuestion q = questions.get(currentIndex);
        int total = questions.size();
        tvCounter.setText("Q. " + (currentIndex + 1) + " / " + total);
        pbProgress.setProgress(Math.round(((currentIndex + 1) * 100.0f) / total));
        tvSubtopic.setText(q.getSubtopicCode());

        bindFormattedQuestionStem(q.getQuestion());

        boolean saved = progressRepository.isBookmarked(q.getId());
        btnBookmark.setText(saved ? "★ Saved" : "☆ Save");

        String[] opts = q.getOptions();
        int chosen = userChoices[currentIndex];
        float density = getResources().getDisplayMetrics().density;
        int defaultStroke = Math.max(1, Math.round(1.2f * density));
        int activeStroke = Math.round(2.0f * density);

        for (int i = 0; i < 4; i++) {
            char letter = (char) ('A' + i);
            optionTexts[i].setText(cleanDisplayString(opts[i]));
            optionTags[i].setVisibility(View.GONE);

            if (isMockExam) {
                if (chosen == i) {
                    optionCards[i].setCardBackgroundColor(getColor(R.color.indigo_light));
                    optionCards[i].setStrokeColor(getColor(R.color.royal_blue));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_selected);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText(String.valueOf(letter));
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                    optionTags[i].setText("Selected");
                    optionTags[i].setBackgroundResource(R.drawable.bg_badge_pill);
                    optionTags[i].setTextColor(getColor(R.color.royal_blue_dark));
                    optionTags[i].setVisibility(View.VISIBLE);
                } else {
                    resetOptionCardDefault(i, letter, defaultStroke);
                }
            } else if (!practiceLocked[currentIndex]) {
                resetOptionCardDefault(i, letter, defaultStroke);
            } else {
                if (i == q.getCorrectIndex()) {
                    optionCards[i].setCardBackgroundColor(getColor(R.color.emerald_light));
                    optionCards[i].setStrokeColor(getColor(R.color.emerald));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_correct);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText("✓");
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                    optionTags[i].setText("Correct");
                    optionTags[i].setBackgroundResource(R.drawable.bg_pill_emerald_solid);
                    optionTags[i].setTextColor(getColor(R.color.white));
                    optionTags[i].setVisibility(View.VISIBLE);
                } else if (i == chosen) {
                    optionCards[i].setCardBackgroundColor(getColor(R.color.crimson_light));
                    optionCards[i].setStrokeColor(getColor(R.color.crimson));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_wrong);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText("✗");
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                    optionTags[i].setText("Your Pick");
                    optionTags[i].setBackgroundResource(R.drawable.bg_pill_crimson_solid);
                    optionTags[i].setTextColor(getColor(R.color.white));
                    optionTags[i].setVisibility(View.VISIBLE);
                } else {
                    resetOptionCardDefault(i, letter, defaultStroke);
                    optionCards[i].setAlpha(0.75f);
                }
            }
        }

        if (isMockExam) {
            btnClearChoice.setVisibility(chosen != -1 ? View.VISIBLE : View.GONE);
            cardExplanation.setVisibility(View.GONE);
        } else {
            btnClearChoice.setVisibility(View.GONE);
            if (practiceLocked[currentIndex]) {
                cardExplanation.setVisibility(View.VISIBLE);
                boolean isRight = chosen == q.getCorrectIndex();
                cardExplanation.setStrokeColor(getColor(isRight ? R.color.emerald : R.color.crimson));
                tvVerdictHeader.setText(isRight
                        ? "✓ Spot On! (+2.00 Marks) · Answer: Option " + q.getCorrectLetter()
                        : "✗ Incorrect (-0.40 Marks) · Correct Option: " + q.getCorrectLetter());
                tvVerdictHeader.setTextColor(getColor(isRight ? R.color.emerald : R.color.crimson));
                String exp = q.getExplanation();
                tvExplanationBody.setText((exp == null || exp.trim().isEmpty())
                        ? "Correct option is " + q.getCorrectLetter() + ": " + opts[q.getCorrectIndex()]
                        : exp.trim());
            } else {
                cardExplanation.setVisibility(View.GONE);
            }
        }

        updateQuestionStripStyles();
        updateLiveHeaderStats();

        btnPrev.setEnabled(currentIndex > 0);
        btnNextOrSubmit.setText(currentIndex == total - 1 ? "Finish & View Score ✓" : "Next Question →");
    }

    private void resetOptionCardDefault(int i, char letter, int strokePx) {
        optionCards[i].setAlpha(1.0f);
        optionCards[i].setCardBackgroundColor(getColor(R.color.card_white));
        optionCards[i].setStrokeColor(getColor(R.color.border_subtle));
        optionCards[i].setStrokeWidth(strokePx);
        optionBadges[i].setBackgroundResource(R.drawable.bg_letter_default);
        optionBadges[i].setTextColor(getColor(R.color.text_primary));
        optionBadges[i].setText(String.valueOf(letter));
        optionTexts[i].setTypeface(null, Typeface.NORMAL);
    }

    private void bindFormattedQuestionStem(String rawQuestion) {
        String cleaned = cleanDisplayString(rawQuestion);
        if (cleaned.contains("\n")) {
            String[] lines = cleaned.split("\n");
            StringBuilder codePart = new StringBuilder();
            StringBuilder prosePart = new StringBuilder();
            for (String line : lines) {
                String t = line.trim();
                String upper = t.toUpperCase(Locale.US);
                boolean looksLikeCode = upper.startsWith("SELECT ")
                        || upper.startsWith("FROM ")
                        || upper.startsWith("WHERE ")
                        || upper.startsWith("ORDER BY ")
                        || upper.startsWith("CREATE ")
                        || upper.startsWith("INSERT ")
                        || upper.startsWith("FOREIGN KEY")
                        || upper.startsWith("CONSTRAINT ")
                        || upper.startsWith("TRANSACTION")
                        || upper.startsWith("COMMIT")
                        || upper.startsWith("ROLLBACK")
                        || t.endsWith(";");
                if (looksLikeCode) {
                    if (codePart.length() > 0) codePart.append('\n');
                    codePart.append(t);
                } else {
                    if (prosePart.length() > 0) prosePart.append(' ');
                    prosePart.append(t);
                }
            }
            if (codePart.length() > 0 && prosePart.length() > 0) {
                tvQuestionText.setText(prosePart.toString());
                tvCodeSnippet.setText(codePart.toString());
                tvCodeSnippet.setVisibility(View.VISIBLE);
                return;
            }
        }
        tvQuestionText.setText(cleaned);
        tvCodeSnippet.setVisibility(View.GONE);
    }

    public static String cleanDisplayString(String text) {
        if (text == null) return "";
        return text.replaceAll("_{4,}", "______").trim();
    }

    /**
     * Smooth, non-intrusive exit behavior:
     * - In Practice Mode with 0 answers: exits straight back to Dashboard immediately.
     * - Otherwise: opens a modern rounded Bottom Sheet with live stats & 1-tap actions.
     */
    private void handleExitRequest() {
        int answered = countAnswered();
        if (!isMockExam && answered == 0) {
            finish();
            return;
        }
        showSessionEndSheet(false);
    }

    private void showSessionEndSheet(boolean fromFinishButton) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_exit_session, null);
        sheet.setContentView(view);
        if (sheet.getWindow() != null) {
            sheet.getWindow().findViewById(com.google.android.material.R.id.design_bottom_sheet)
                    .setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        int total = questions.size();
        int answered = countAnswered();
        int remaining = total - answered;

        TextView tvBadge = view.findViewById(R.id.tvSheetBadge);
        TextView tvTitle = view.findViewById(R.id.tvSheetTitle);
        TextView tvSub = view.findViewById(R.id.tvSheetSubtitle);
        TextView tvS1Val = view.findViewById(R.id.tvSheetStat1Value);
        TextView tvS1Lbl = view.findViewById(R.id.tvSheetStat1Label);
        TextView tvS2Val = view.findViewById(R.id.tvSheetStat2Value);
        TextView tvS2Lbl = view.findViewById(R.id.tvSheetStat2Label);
        TextView tvS3Val = view.findViewById(R.id.tvSheetStat3Value);
        TextView tvS3Lbl = view.findViewById(R.id.tvSheetStat3Label);

        MaterialButton btnFinish = view.findViewById(R.id.btnSheetFinishScore);
        MaterialButton btnDashboard = view.findViewById(R.id.btnSheetExitDashboard);
        MaterialButton btnStay = view.findViewById(R.id.btnSheetStay);

        if (isMockExam) {
            tvBadge.setText(fromFinishButton ? "SUBMIT PAPER I MOCK" : "PAUSE / EXIT MOCK EXAM");
            tvTitle.setText(fromFinishButton ? "Ready to submit your Mock Paper?" : "Leave active Mock Exam?");
            tvSub.setText("PSC scoring applies +2.00 per right answer, -0.40 per wrong, and 0.00 for unanswered.");
            tvS1Val.setText(String.valueOf(answered));
            tvS1Lbl.setText("Answered");
            tvS2Val.setText(String.valueOf(remaining));
            tvS2Val.setTextColor(getColor(R.color.amber));
            tvS2Lbl.setText("Unanswered");
            tvS3Val.setText(tvTimer.getText().toString().replace("⏱ ", ""));
            tvS3Lbl.setText("Time Left");

            btnFinish.setText("Submit & View Official Score");
            btnDashboard.setText("Discard & Return to Dashboard");
            btnDashboard.setVisibility(fromFinishButton ? View.GONE : View.VISIBLE);
            btnStay.setText("Keep Solving Exam");
        } else {
            int correct = 0;
            for (int i = 0; i < total; i++) {
                if (practiceLocked[i] && userChoices[i] == questions.get(i).getCorrectIndex()) {
                    correct++;
                }
            }
            tvBadge.setText("PRACTICE PROGRESS SAVED");
            tvTitle.setText(fromFinishButton ? "Complete Practice Set?" : "Wrap up practice for now?");
            tvSub.setText("Every answered question is already saved to your unit mastery & mistake bank.");
            tvS1Val.setText(String.valueOf(answered));
            tvS1Lbl.setText("Attempted");
            tvS2Val.setText(String.valueOf(correct));
            tvS2Lbl.setText("Correct");
            tvS3Val.setText(String.valueOf(remaining));
            tvS3Lbl.setText("Remaining");

            btnFinish.setText("View Session Scorecard");
            btnDashboard.setText("Return to Dashboard");
            btnStay.setText("Continue Practicing");
        }

        btnFinish.setOnClickListener(v -> {
            sheet.dismiss();
            finishAndOpenResults();
        });
        btnDashboard.setOnClickListener(v -> {
            sheet.dismiss();
            if (examTimer != null) examTimer.cancel();
            finish();
        });
        btnStay.setOnClickListener(v -> sheet.dismiss());

        sheet.show();
    }

    private void showQuestionGridSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_question_grid, null);
        sheet.setContentView(view);
        if (sheet.getWindow() != null) {
            sheet.getWindow().findViewById(com.google.android.material.R.id.design_bottom_sheet)
                    .setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvSummary = view.findViewById(R.id.tvGridSummary);
        GridLayout grid = view.findViewById(R.id.gridQuestions);
        MaterialButton btnSubmit = view.findViewById(R.id.btnGridSubmit);

        tvSummary.setText(countAnswered() + " / " + questions.size() + " Answered");

        float d = getResources().getDisplayMetrics().density;
        int cellHeight = Math.round(44 * d);
        int margin = Math.round(5 * d);

        for (int i = 0; i < questions.size(); i++) {
            final int idx = i;
            TextView tile = new TextView(this);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = cellHeight;
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(margin, margin, margin, margin);
            tile.setLayoutParams(params);
            tile.setGravity(Gravity.CENTER);
            tile.setText(String.valueOf(i + 1));
            tile.setTextSize(13f);
            tile.setTypeface(null, Typeface.BOLD);

            if (i == currentIndex) {
                tile.setBackgroundResource(R.drawable.bg_letter_selected);
                tile.setTextColor(getColor(R.color.white));
            } else if (!isMockExam && practiceLocked[i]) {
                boolean right = userChoices[i] == questions.get(i).getCorrectIndex();
                tile.setBackgroundResource(right ? R.drawable.bg_letter_correct : R.drawable.bg_letter_wrong);
                tile.setTextColor(getColor(R.color.white));
            } else if (userChoices[i] != -1) {
                tile.setBackgroundResource(R.drawable.bg_badge_pill);
                tile.setTextColor(getColor(R.color.royal_blue_dark));
            } else {
                tile.setBackgroundResource(R.drawable.bg_letter_default);
                tile.setTextColor(getColor(R.color.text_primary));
            }

            tile.setOnClickListener(v -> {
                sheet.dismiss();
                currentIndex = idx;
                svQuizContent.scrollTo(0, 0);
                renderCurrentQuestion();
            });
            grid.addView(tile);
        }

        btnSubmit.setOnClickListener(v -> {
            sheet.dismiss();
            showSessionEndSheet(true);
        });

        sheet.show();
    }

    private void finishAndOpenResults() {
        if (examTimer != null) {
            examTimer.cancel();
        }
        if (isMockExam) {
            for (int i = 0; i < questions.size(); i++) {
                if (userChoices[i] != -1) {
                    progressRepository.recordQuestionOutcome(
                            questions.get(i).getId(),
                            userChoices[i] == questions.get(i).getCorrectIndex());
                }
            }
        }
        startActivity(new Intent(this, ResultActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        if (examTimer != null) {
            examTimer.cancel();
        }
        super.onDestroy();
    }
}
