package np.com.loksewa.technician.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import java.util.List;
import java.util.Locale;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.ExamSessionStore;
import np.com.loksewa.technician.data.ProgressRepository;
import np.com.loksewa.technician.model.McqQuestion;

public class ResultActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        List<McqQuestion> questions = ExamSessionStore.getActiveQuestions();
        int[] choices = ExamSessionStore.getUserChoices();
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

        // Exact PSC Paper I formula: +2 marks per right answer, -20% (-0.40) per wrong answer, 0 for skipped
        double positiveMarks = correct * 2.0;
        double negativeMarks = wrong * 0.40;
        double netMarks = Math.max(0.0, positiveMarks - negativeMarks);
        double maxMarks = questions.size() * 2.0;
        double passThreshold = maxMarks * 0.40; // 40 out of 100
        boolean passed = netMarks >= passThreshold;

        if (ExamSessionStore.isMockExamMode()) {
            double normalized100 = (netMarks / maxMarks) * 100.0;
            new ProgressRepository(this).recordMockScore(normalized100);
            new np.com.loksewa.technician.data.SupabaseSyncClient(this)
                    .recordMockAttemptAsync(normalized100, correct, wrong, skipped);
        }

        TextView tvPassBadge = findViewById(R.id.tvPassBadge);
        TextView tvFinalScore = findViewById(R.id.tvFinalScore);
        TextView tvScoreSubtext = findViewById(R.id.tvScoreSubtext);
        TextView tvCorrect = findViewById(R.id.tvCountCorrect);
        TextView tvWrong = findViewById(R.id.tvCountWrong);
        TextView tvSkipped = findViewById(R.id.tvCountSkipped);

        tvPassBadge.setText(passed ? "PASSED · उत्तीर्ण" : "NEEDS PRACTICE · अनुत्तीर्ण");
        tvPassBadge.setBackgroundColor(getColor(passed ? R.color.emerald : R.color.crimson));

        tvFinalScore.setText(String.format(Locale.US, "%.2f / %.0f", netMarks, maxMarks));
        tvScoreSubtext.setText(String.format(
                Locale.US,
                "%s · Pass Mark: %.1f · PSC -20%% (-0.40) Negative Marking",
                ExamSessionStore.getSessionTitle(),
                passThreshold));

        tvCorrect.setText(String.format(Locale.US, "Correct: %d\n(+%.1f)", correct, positiveMarks));
        tvWrong.setText(String.format(Locale.US, "Wrong: %d\n(-%.2f)", wrong, negativeMarks));
        tvSkipped.setText(String.format(Locale.US, "Skipped: %d\n(0.00)", skipped));

        findViewById(R.id.btnBackHome).setOnClickListener(v -> finish());
        findViewById(R.id.btnRetakeQuiz).setOnClickListener(v -> {
            ExamSessionStore.resetChoicesForRetake();
            startActivity(new Intent(this, QuizActivity.class));
            finish();
        });

        LinearLayout reviewContainer = findViewById(R.id.containerReviewItems);
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(14 * density);

        for (int i = 0; i < questions.size(); i++) {
            McqQuestion q = questions.get(i);
            int userChoice = choices[i];

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Math.round(10 * density);
            card.setLayoutParams(lp);
            card.setRadius(12 * density);
            card.setCardBackgroundColor(getColor(R.color.card_white));

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(pad, pad, pad, pad);

            TextView qTitle = new TextView(this);
            qTitle.setText("Q" + (i + 1) + " [" + q.getSubtopicCode() + "]: " + q.getQuestion());
            qTitle.setTextColor(getColor(R.color.text_primary));
            qTitle.setTextSize(14f);
            qTitle.setTypeface(qTitle.getTypeface(), android.graphics.Typeface.BOLD);
            inner.addView(qTitle);

            TextView ansLine = new TextView(this);
            String userText = userChoice == -1
                    ? "Skipped (0.0)"
                    : ((char) ('A' + userChoice)) + ". " + q.getOptions()[userChoice];
            String correctText = q.getCorrectLetter() + ". " + q.getOptions()[q.getCorrectIndex()];
            ansLine.setPadding(0, Math.round(6 * density), 0, 0);
            ansLine.setText("Your Answer: " + userText + "\nCorrect Answer: " + correctText);
            ansLine.setTextColor(getColor(
                    userChoice == q.getCorrectIndex() ? R.color.emerald : R.color.crimson));
            ansLine.setTextSize(12.5f);
            inner.addView(ansLine);

            TextView expLine = new TextView(this);
            expLine.setPadding(0, Math.round(6 * density), 0, 0);
            expLine.setText("Explanation: " + q.getExplanation());
            expLine.setTextColor(getColor(R.color.text_secondary));
            expLine.setTextSize(12.5f);
            inner.addView(expLine);

            card.addView(inner);
            reviewContainer.addView(card);
        }
    }
}
