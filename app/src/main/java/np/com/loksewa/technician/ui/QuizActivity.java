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
import android.widget.ImageView;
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
    private static final long MOCK_EXAM_DURATION_MS = 45L * 60L * 1000L;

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
    private ProgressBar pbProgress;
    private ScrollView svQuizContent;

    private TextView tvSubtopic;
    private ImageView btnBookmark;
    private TextView tvQuestionText;
    private TextView tvCodeSnippet;

    private MaterialCardView[] optionCards;
    private TextView[] optionBadges;
    private TextView[] optionTexts;

    private TextView btnClearChoice;
    private MaterialCardView cardExplanation;
    private TextView tvVerdictHeader;
    private TextView tvExplanationBody;
    private MaterialButton btnPrev;
    private MaterialButton btnNextOrSubmit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        np.com.loksewa.technician.data.ThemePrefs.applySavedTheme(this);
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
        pbProgress = findViewById(R.id.pbQuizProgress);
        svQuizContent = findViewById(R.id.svQuizContent);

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

        btnClearChoice = findViewById(R.id.btnClearChoice);
        cardExplanation = findViewById(R.id.cardExplanation);
        tvVerdictHeader = findViewById(R.id.tvVerdictHeader);
        tvExplanationBody = findViewById(R.id.tvExplanationBody);
        btnPrev = findViewById(R.id.btnPrevQuestion);
        btnNextOrSubmit = findViewById(R.id.btnNextOrSubmit);

        tvHeaderTitle.setText(ExamSessionStore.getSessionTitle());

        findViewById(R.id.btnBackQuiz).setOnClickListener(v -> handleExitRequest());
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
            btnBookmark.setImageResource(saved
                    ? R.drawable.ic_bookmark_filled
                    : R.drawable.ic_bookmark_outline);
        });

        btnPrev.setOnClickListener(v -> {
            if (currentIndex > 0) {
                currentIndex--;
                svQuizContent.scrollTo(0, 0);
                animateQuestionTransition(false);
                renderCurrentQuestion();
            }
        });

        btnNextOrSubmit.setOnClickListener(v -> {
            if (currentIndex < questions.size() - 1) {
                currentIndex++;
                svQuizContent.scrollTo(0, 0);
                animateQuestionTransition(true);
                renderCurrentQuestion();
            } else {
                showSessionEndSheet(true);
            }
        });

        if (isMockExam) {
            tvTimer.setVisibility(View.VISIBLE);
            startCountdownTimer();
        } else {
            tvTimer.setVisibility(View.GONE);
        }

        renderCurrentQuestion();
    }

    private void updateLiveHeaderStats() {
        int total = questions.size();
        if (isMockExam) {
            tvLiveSessionStats.setText("Question " + (currentIndex + 1) + " of " + total
                    + " · " + countAnswered() + " answered");
        } else {
            tvLiveSessionStats.setText("Question " + (currentIndex + 1) + " of " + total);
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
                tvTimer.setText(String.format(Locale.US, "%02d:%02d", mins, secs));
            }

            @Override
            public void onFinish() {
                tvTimer.setText("00:00");
                finishAndOpenResults();
            }
        }.start();
    }

    private void animateQuestionTransition(boolean forward) {
        float dx = (forward ? 22f : -22f) * getResources().getDisplayMetrics().density;
        svQuizContent.setAlpha(0.35f);
        svQuizContent.setTranslationX(dx);
        svQuizContent.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(180L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .start();
    }

    private void onOptionClicked(int selectedIndex) {
        if (!isMockExam && practiceLocked[currentIndex]) {
            return;
        }
        MaterialCardView tapped = optionCards[selectedIndex];
        tapped.setScaleX(0.97f);
        tapped.setScaleY(0.97f);
        tapped.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(150L)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f))
                .start();

        userChoices[currentIndex] = selectedIndex;
        if (!isMockExam) {
            practiceLocked[currentIndex] = true;
            McqQuestion q = questions.get(currentIndex);
            progressRepository.recordQuestionOutcome(q.getId(), selectedIndex == q.getCorrectIndex());
        }
        renderCurrentQuestion();

        if (!isMockExam && cardExplanation.getVisibility() == View.VISIBLE) {
            float dy = 12f * getResources().getDisplayMetrics().density;
            cardExplanation.setAlpha(0f);
            cardExplanation.setTranslationY(dy);
            cardExplanation.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(200L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
    }

    private void renderCurrentQuestion() {
        McqQuestion q = questions.get(currentIndex);
        int total = questions.size();
        int targetProgress = Math.round(((currentIndex + 1) * 100.0f) / total);
        android.animation.ObjectAnimator.ofInt(pbProgress, "progress", pbProgress.getProgress(), targetProgress)
                .setDuration(220L)
                .start();
        tvSubtopic.setText(q.getSubtopicCode());

        bindFormattedQuestionStem(q.getQuestion());

        boolean saved = progressRepository.isBookmarked(q.getId());
        btnBookmark.setImageResource(saved
                ? R.drawable.ic_bookmark_filled
                : R.drawable.ic_bookmark_outline);

        String[] opts = q.getOptions();
        int chosen = userChoices[currentIndex];
        float density = getResources().getDisplayMetrics().density;
        int defaultStroke = Math.max(1, Math.round(1.0f * density));
        int activeStroke = Math.round(1.6f * density);

        for (int i = 0; i < 4; i++) {
            char letter = (char) ('A' + i);
            optionTexts[i].setText(cleanDisplayString(opts[i]));

            if (isMockExam) {
                if (chosen == i) {
                    optionCards[i].setCardBackgroundColor(getColor(R.color.indigo_light));
                    optionCards[i].setStrokeColor(getColor(R.color.royal_blue));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_selected);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText(String.valueOf(letter));
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                } else {
                    resetOptionCardDefault(i, letter, defaultStroke);
                }
            } else if (!practiceLocked[currentIndex]) {
                resetOptionCardDefault(i, letter, defaultStroke);
            } else {
                if (i == q.getCorrectIndex()) {
                    optionCards[i].setAlpha(1.0f);
                    optionCards[i].setCardBackgroundColor(getColor(R.color.emerald_light));
                    optionCards[i].setStrokeColor(getColor(R.color.emerald));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_correct);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText(String.valueOf(letter));
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                } else if (i == chosen) {
                    optionCards[i].setAlpha(1.0f);
                    optionCards[i].setCardBackgroundColor(getColor(R.color.crimson_light));
                    optionCards[i].setStrokeColor(getColor(R.color.crimson));
                    optionCards[i].setStrokeWidth(activeStroke);
                    optionBadges[i].setBackgroundResource(R.drawable.bg_letter_wrong);
                    optionBadges[i].setTextColor(getColor(R.color.white));
                    optionBadges[i].setText(String.valueOf(letter));
                    optionTexts[i].setTypeface(null, Typeface.BOLD);
                } else {
                    resetOptionCardDefault(i, letter, defaultStroke);
                    optionCards[i].setAlpha(0.65f);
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
                cardExplanation.setStrokeColor(getColor(R.color.border_subtle));
                tvVerdictHeader.setText(isRight
                        ? "Correct · Option " + q.getCorrectLetter()
                        : "Incorrect · Answer is Option " + q.getCorrectLetter());
                tvVerdictHeader.setTextColor(getColor(isRight ? R.color.emerald : R.color.crimson));
                String exp = q.getExplanation();
                tvExplanationBody.setText((exp == null || exp.trim().isEmpty())
                        ? "Correct answer: " + opts[q.getCorrectIndex()]
                        : exp.trim());
            } else {
                cardExplanation.setVisibility(View.GONE);
            }
        }

        updateLiveHeaderStats();
        btnPrev.setEnabled(currentIndex > 0);
        btnNextOrSubmit.setText(currentIndex == total - 1 ? "Finish" : "Next");
    }

    private void resetOptionCardDefault(int i, char letter, int strokePx) {
        optionCards[i].setAlpha(1.0f);
        optionCards[i].setCardBackgroundColor(getColor(R.color.card_white));
        optionCards[i].setStrokeColor(getColor(R.color.border_subtle));
        optionCards[i].setStrokeWidth(strokePx);
        optionBadges[i].setBackgroundResource(R.drawable.bg_letter_default);
        optionBadges[i].setTextColor(getColor(R.color.text_secondary));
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
                        || upper.startsWith("DECLARE ")
                        || upper.startsWith("BEGIN")
                        || upper.startsWith("PUBLIC ")
                        || upper.startsWith("WHILE")
                        || t.endsWith(";")
                        || t.equals("{")
                        || t.equals("}");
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
        View bsContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bsContainer != null) {
            bsContainer.setBackground(new ColorDrawable(Color.TRANSPARENT));
        }

        int total = questions.size();
        int answered = countAnswered();
        int remaining = total - answered;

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
            tvTitle.setText(fromFinishButton ? "Submit Mock Exam?" : "Leave Mock Exam?");
            tvSub.setText("Unanswered questions carry 0 marks. Wrong answers deduct 0.40 marks.");
            tvS1Val.setText(String.valueOf(answered));
            tvS1Lbl.setText("Answered");
            tvS2Val.setText(String.valueOf(remaining));
            tvS2Val.setTextColor(getColor(R.color.amber));
            tvS2Lbl.setText("Remaining");
            tvS3Val.setText(tvTimer.getText().toString());
            tvS3Lbl.setText("Time Left");

            btnFinish.setText("Submit Exam");
            btnDashboard.setText("Discard & Exit");
            btnDashboard.setVisibility(fromFinishButton ? View.GONE : View.VISIBLE);
            btnStay.setText("Keep Solving");
        } else {
            int correct = 0;
            for (int i = 0; i < total; i++) {
                if (practiceLocked[i] && userChoices[i] == questions.get(i).getCorrectIndex()) {
                    correct++;
                }
            }
            tvTitle.setText(fromFinishButton ? "Finish Practice?" : "End Practice Session?");
            tvSub.setText("Your answered questions are already saved to your progress.");
            tvS1Val.setText(String.valueOf(answered));
            tvS1Lbl.setText("Attempted");
            tvS2Val.setText(String.valueOf(correct));
            tvS2Val.setTextColor(getColor(R.color.emerald));
            tvS2Lbl.setText("Correct");
            tvS3Val.setText(String.valueOf(remaining));
            tvS3Lbl.setText("Remaining");

            btnFinish.setText("View Summary");
            btnDashboard.setText("Exit to Chapters");
            btnStay.setText("Continue");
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
        View bsContainer = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bsContainer != null) {
            bsContainer.setBackground(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvSummary = view.findViewById(R.id.tvGridSummary);
        GridLayout grid = view.findViewById(R.id.gridQuestions);
        MaterialButton btnSubmit = view.findViewById(R.id.btnGridSubmit);

        tvSummary.setText(countAnswered() + " / " + questions.size() + " answered");

        float d = getResources().getDisplayMetrics().density;
        int cellHeight = Math.round(42 * d);
        int margin = Math.round(4 * d);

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
                tile.setBackgroundResource(R.drawable.bg_unit_squircle);
                tile.setTextColor(getColor(R.color.royal_blue));
            } else {
                tile.setBackgroundResource(R.drawable.bg_letter_default);
                tile.setTextColor(getColor(R.color.text_secondary));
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
