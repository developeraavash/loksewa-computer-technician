package np.com.loksewa.technician.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.QuestionRepository;
import np.com.loksewa.technician.model.SyllabusUnit;

public class SyllabusActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_syllabus);

        findViewById(R.id.btnBackSyllabus).setOnClickListener(v -> finish());
        LinearLayout container = findViewById(R.id.containerSyllabusDetails);

        addInfoCard(
                container,
                "Examination Scheme (परीक्षा योजना — Effective 2080/10/22)",
                "• Phase I: Written Examination (200 Marks)\n"
                        + "  - Paper I (Objective MCQs): 100 Marks | Pass: 40 | Time: 45 Mins\n"
                        + "    * Part I (A) General Awareness: 10 Qs × 2 = 20 Marks\n"
                        + "    * Part I (B) Public Management: 10 Qs × 2 = 20 Marks\n"
                        + "    * Part II Job-Based Knowledge: 30 Qs × 2 = 60 Marks\n"
                        + "    * Rules: -20% (-0.40) per wrong answer, Capital A/B/C/D only, No Calculator.\n"
                        + "  - Paper II (Subjective Written): 100 Marks | Pass: 40 | Time: 2 Hrs 15 Mins\n"
                        + "    * Section A (Units 1–6): 6 Short × 5 = 30 + 2 Long × 10 = 20 (50 Marks)\n"
                        + "    * Section B (Units 7–12): 6 Short × 5 = 30 + 2 Long × 10 = 20 (50 Marks)\n\n"
                        + "• Phase II: Practical & Interview (80 Marks)\n"
                        + "  - Practical Exam: 50 Marks | Pass: 25 | Time: 60 Mins\n"
                        + "    * Devanagari Typing (5m/5min), English Typing (5m/5min), Hardware (10m/15min),\n"
                        + "      OS + Networking + Word + Excel + Web + DBMS (6 × 5m = 30m in 35min)\n"
                        + "  - Interview (Oral): 30 Marks");

        QuestionRepository repo = new QuestionRepository(this);
        for (SyllabusUnit unit : repo.getSyllabusUnits()) {
            StringBuilder sb = new StringBuilder();
            sb.append("Paper I Weightage: ")
                    .append(unit.getExamQuestionCount())
                    .append(" MCQs × 2 = ")
                    .append(unit.getExamMarks())
                    .append(" Marks\n\n");
            for (String line : unit.getDetailedSubtopics()) {
                sb.append("• ").append(line).append('\n');
            }
            addInfoCard(container, unit.getBadge() + " — " + unit.getTitle(), sb.toString().trim());
        }
    }

    private void addInfoCard(LinearLayout parent, String title, String body) {
        float d = getResources().getDisplayMetrics().density;
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * d);
        card.setLayoutParams(lp);
        card.setRadius(14 * d);
        card.setCardBackgroundColor(getColor(R.color.card_white));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        inner.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(getColor(R.color.royal_blue_dark));
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(tvTitle.getTypeface(), Typeface.BOLD);
        inner.addView(tvTitle);

        TextView tvBody = new TextView(this);
        tvBody.setPadding(0, Math.round(8 * d), 0, 0);
        tvBody.setText(body);
        tvBody.setLineSpacing(6f, 1f);
        tvBody.setTextColor(getColor(R.color.text_primary));
        tvBody.setTextSize(13f);
        inner.addView(tvBody);

        card.addView(inner);
        parent.addView(card);
    }
}
