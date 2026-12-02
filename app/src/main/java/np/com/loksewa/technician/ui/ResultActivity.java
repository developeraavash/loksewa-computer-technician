package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.chip.ChipGroup;
import java.util.List;
import java.util.Locale;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.ExamSessionStore;
import np.com.loksewa.technician.data.ProgressRepository;
import np.com.loksewa.technician.data.SupabaseSyncClient;
import np.com.loksewa.technician.model.McqQuestion;

public class ResultActivity extends AppCompatActivity {
    private List<McqQuestion> questions;
    private int[] choices;
    private LinearLayout reviewContainer;
    private int currentFilter = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        np.com.loksewa.technician.data.ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        questions = ExamSessionStore.getActiveQuestions();
        choices = ExamSessionStore.getUserChoices();
        if (questions == null || questions.isEmpty()) {
            finish();
            return;
        }

        int correct = 0;
        int wrong = 0;
        int skipped = 0;

        for (int i = 0; i < questions.size(); i++) {
            int c = choices[i];
            if (c == -1) {
                skipped++;
            } else if (c == questions.get(i).getCorrectIndex()) {
                correct++;
            } else {
                wrong++;
            }
        }

        double positiveMarks = correct * 2.0;
        double negativeMarks = wrong * 0.40;
        double netMarks = Math.max(0.0, positiveMarks - negativeMarks);
        double maxMarks = questions.size() * 2.0;
        double passThreshold = maxMarks * 0.40;
        boolean passed = netMarks >= passThreshold;

        if (ExamSessionStore.isMockExamMode()) {
            double normalized100 = (netMarks / maxMarks) * 100.0;
            new ProgressRepository(this).recordMockScore(normalized100);
            new SupabaseSyncClient(this)
                    .recordMockAttemptAsync(normalized100, correct, wrong, skipped);
        }

        TextView tvPassBadge = findViewById(R.id.tvPassBadge);
        TextView tvFinalScore = findViewById(R.id.tvFinalScore);
        TextView tvScoreSubtext = findViewById(R.id.tvScoreSubtext);
        TextView tvCorrect = findViewById(R.id.tvCountCorrect);
        TextView tvWrong = findViewById(R.id.tvCountWrong);
        TextView tvSkipped = findViewById(R.id.tvCountSkipped);
        reviewContainer = findViewById(R.id.containerReviewItems);

        tvPassBadge.setText(passed ? "Passed" : "Needs Practice");
        tvPassBadge.setBackgroundResource(passed ? R.drawable.bg_pill_emerald : R.drawable.bg_pill_crimson);
        tvPassBadge.setTextColor(getColor(passed ? R.color.emerald : R.color.crimson));

        tvFinalScore.setText(String.format(Locale.US, "%.2f / %.0f", netMarks, maxMarks));
        tvScoreSubtext.setText(String.format(
                Locale.US,
                "%s · Pass mark %.1f",
                ExamSessionStore.getSessionTitle(),
                passThreshold));

        tvCorrect.setText(String.format(Locale.US, "%d Correct\n+%.1f", correct, positiveMarks));
        tvWrong.setText(String.format(Locale.US, "%d Wrong\n-%.2f", wrong, negativeMarks));
        tvSkipped.setText(String.format(Locale.US, "%d Skipped\n0.00", skipped));

        findViewById(R.id.btnBackHomeTop).setOnClickListener(v -> finish());
        findViewById(R.id.btnBackHome).setOnClickListener(v -> finish());
        findViewById(R.id.btnRetakeQuiz).setOnClickListener(v -> {
            ExamSessionStore.resetChoicesForRetake();
            startActivity(new Intent(this, QuizActivity.class));
            finish();
        });

        ChipGroup chipGroup = findViewById(R.id.chipGroupReviewFilter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipRevWrong)) {
                currentFilter = 1;
            } else if (checkedIds.contains(R.id.chipRevSkipped)) {
                currentFilter = 2;
            } else if (checkedIds.contains(R.id.chipRevCorrect)) {
                currentFilter = 3;
            } else {
                currentFilter = 0;
            }
            renderReviewCards();
        });

        renderReviewCards();
    }

    private void renderReviewCards() {
        reviewContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < questions.size(); i++) {
            McqQuestion q = questions.get(i);
            int userChoice = choices[i];
            boolean isSkipped = userChoice == -1;
            boolean isCorrect = userChoice == q.getCorrectIndex();

            if (currentFilter == 1 && (isSkipped || isCorrect)) continue;
            if (currentFilter == 2 && !isSkipped) continue;
            if (currentFilter == 3 && !isCorrect) continue;

            View card = inflater.inflate(R.layout.item_review_card, reviewContainer, false);
            TextView tvQNum = card.findViewById(R.id.tvReviewQNum);
            TextView tvSubtopic = card.findViewById(R.id.tvReviewSubtopic);
            TextView tvVerdictPill = card.findViewById(R.id.tvReviewVerdictPill);
            TextView tvQuestion = card.findViewById(R.id.tvReviewQuestion);
            TextView tvUserAns = card.findViewById(R.id.tvReviewUserAnswer);
            TextView tvCorrectAns = card.findViewById(R.id.tvReviewCorrectAnswer);
            TextView tvExp = card.findViewById(R.id.tvReviewExplanation);

            tvQNum.setText("Q" + (i + 1));
            tvSubtopic.setText(q.getSubtopicCode());
            tvQuestion.setText(QuizActivity.cleanDisplayString(q.getQuestion()));

            if (isCorrect) {
                tvVerdictPill.setText("+2.00");
                tvVerdictPill.setBackgroundResource(R.drawable.bg_pill_emerald);
                tvVerdictPill.setTextColor(getColor(R.color.emerald));
                tvUserAns.setVisibility(View.GONE);
            } else if (isSkipped) {
                tvVerdictPill.setText("Skipped");
                tvVerdictPill.setBackgroundResource(R.drawable.bg_pill_amber);
                tvVerdictPill.setTextColor(getColor(R.color.amber));
                tvUserAns.setVisibility(View.VISIBLE);
                tvUserAns.setBackgroundResource(R.drawable.bg_search_clean);
                tvUserAns.setTextColor(getColor(R.color.text_muted));
                tvUserAns.setText("Not answered");
            } else {
                tvVerdictPill.setText("-0.40");
                tvVerdictPill.setBackgroundResource(R.drawable.bg_pill_crimson);
                tvVerdictPill.setTextColor(getColor(R.color.crimson));
                tvUserAns.setVisibility(View.VISIBLE);
                tvUserAns.setBackgroundResource(R.drawable.bg_option_wrong);
                tvUserAns.setTextColor(getColor(R.color.crimson_dark));
                char uLet = (char) ('A' + userChoice);
                tvUserAns.setText("Your answer: " + uLet + ". " + QuizActivity.cleanDisplayString(q.getOptions()[userChoice]));
            }

            tvCorrectAns.setText("Correct: " + q.getCorrectLetter() + ". "
                    + QuizActivity.cleanDisplayString(q.getOptions()[q.getCorrectIndex()]));

            String exp = q.getExplanation();
            if (exp != null && !exp.trim().isEmpty()) {
                tvExp.setVisibility(View.VISIBLE);
                tvExp.setText(exp.trim());
            } else {
                tvExp.setVisibility(View.GONE);
            }

            reviewContainer.addView(card);
        }
    }
}
