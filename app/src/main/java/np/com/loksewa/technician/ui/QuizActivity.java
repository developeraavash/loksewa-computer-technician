package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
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
    private TextView tvTimer;
    private ProgressBar pbProgress;
    private TextView tvCounter;
    private TextView tvSubtopic;
    private TextView btnBookmark;
    private TextView tvQuestionText;
    private TextView[] optionViews;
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
        tvTimer = findViewById(R.id.tvTimer);
        pbProgress = findViewById(R.id.pbQuizProgress);
        tvCounter = findViewById(R.id.tvQuestionCounter);
        tvSubtopic = findViewById(R.id.tvSubtopicTag);
        btnBookmark = findViewById(R.id.btnBookmarkToggle);
        tvQuestionText = findViewById(R.id.tvQuestionText);
        optionViews = new TextView[]{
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

        findViewById(R.id.btnBackQuiz).setOnClickListener(v -> confirmExit());
        findViewById(R.id.btnPalette).setOnClickListener(v -> showQuestionPalette());

        for (int i = 0; i < 4; i++) {
            final int choiceIdx = i;
            optionViews[i].setOnClickListener(v -> onOptionClicked(choiceIdx));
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
                renderCurrentQuestion();
            }
        });

        btnNextOrSubmit.setOnClickListener(v -> {
            if (currentIndex < questions.size() - 1) {
                currentIndex++;
                renderCurrentQuestion();
            } else {
                confirmSubmitExam();
            }
        });

        if (isMockExam) {
            tvTimer.setVisibility(View.VISIBLE);
            startCountdownTimer();
        } else {
            tvTimer.setText("Practice");
        }

        renderCurrentQuestion();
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
        tvCounter.setText("Question " + (currentIndex + 1) + " / " + total);
        pbProgress.setProgress(Math.round(((currentIndex + 1) * 100.0f) / total));
        tvSubtopic.setText(q.getSubtopicCode());
        tvQuestionText.setText(q.getQuestion());

        boolean saved = progressRepository.isBookmarked(q.getId());
        btnBookmark.setText(saved ? "★ Saved" : "☆ Save");

        String[] opts = q.getOptions();
        int chosen = userChoices[currentIndex];

        for (int i = 0; i < 4; i++) {
            char capitalLetter = (char) ('A' + i);
            optionViews[i].setText(capitalLetter + ".  " + opts[i]);

            if (isMockExam) {
                optionViews[i].setBackgroundResource(
                        chosen == i ? R.drawable.bg_option_selected : R.drawable.bg_option_default);
            } else if (!practiceLocked[currentIndex]) {
                optionViews[i].setBackgroundResource(R.drawable.bg_option_default);
            } else {
                if (i == q.getCorrectIndex()) {
                    optionViews[i].setBackgroundResource(R.drawable.bg_option_correct);
                } else if (i == chosen) {
                    optionViews[i].setBackgroundResource(R.drawable.bg_option_wrong);
                } else {
                    optionViews[i].setBackgroundResource(R.drawable.bg_option_default);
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
                tvVerdictHeader.setText(isRight
                        ? "✓ Correct! (Answer: " + q.getCorrectLetter() + ")"
                        : "✗ Incorrect — Correct Answer: " + q.getCorrectLetter());
                tvVerdictHeader.setTextColor(getColor(isRight ? R.color.emerald : R.color.crimson));
                tvExplanationBody.setText(q.getExplanation());
            } else {
                cardExplanation.setVisibility(View.GONE);
            }
        }

        btnPrev.setEnabled(currentIndex > 0);
        btnNextOrSubmit.setText(currentIndex == total - 1 ? "Finish & View Score" : "Next Question");
    }

    private void showQuestionPalette() {
        String[] labels = new String[questions.size()];
        for (int i = 0; i < questions.size(); i++) {
            String status;
            if (userChoices[i] == -1) {
                status = "Unanswered";
            } else {
                char letter = (char) ('A' + userChoices[i]);
                status = "Selected " + letter;
            }
            labels[i] = "Q" + (i + 1) + "  ·  " + questions.get(i).getSubtopicCode() + "  [" + status + "]";
        }

        new AlertDialog.Builder(this)
                .setTitle("Jump to Question")
                .setItems(labels, (d, which) -> {
                    currentIndex = which;
                    renderCurrentQuestion();
                })
                .setPositiveButton("Submit Now", (d, w) -> confirmSubmitExam())
                .setNegativeButton("Close", null)
                .show();
    }

    private void confirmSubmitExam() {
        int unanswered = 0;
        for (int choice : userChoices) {
            if (choice == -1) {
                unanswered++;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Submit Paper?")
                .setMessage("Answered: " + (questions.size() - unanswered) + " / " + questions.size()
                        + "\nUnanswered (0 marks): " + unanswered)
                .setPositiveButton("Submit", (d, w) -> finishAndOpenResults())
                .setNegativeButton("Keep Reviewing", null)
                .show();
    }

    private void confirmExit() {
        new AlertDialog.Builder(this)
                .setTitle("Exit Session?")
                .setMessage("Leave current quiz and return to dashboard?")
                .setPositiveButton("Exit", (d, w) -> finish())
                .setNegativeButton("Stay", null)
                .show();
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
