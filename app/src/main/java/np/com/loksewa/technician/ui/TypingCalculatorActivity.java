package np.com.loksewa.technician.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import java.util.Locale;
import np.com.loksewa.technician.R;

public class TypingCalculatorActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_typing_calculator);

        findViewById(R.id.btnBackTyping).setOnClickListener(v -> finish());

        EditText etDevTotal = findViewById(R.id.etDevTotalWords);
        EditText etDevWrong = findViewById(R.id.etDevWrongWords);
        EditText etEngTotal = findViewById(R.id.etEngTotalWords);
        EditText etEngWrong = findViewById(R.id.etEngWrongWords);
        MaterialCardView cardOutput = findViewById(R.id.cardTypingOutput);
        TextView tvResult = findViewById(R.id.tvTypingResult);

        findViewById(R.id.btnCalculateTyping).setOnClickListener(v -> {
            int devTotal = parseIntSafe(etDevTotal.getText().toString());
            int devWrong = parseIntSafe(etDevWrong.getText().toString());
            int engTotal = parseIntSafe(etEngTotal.getText().toString());
            int engWrong = parseIntSafe(etEngWrong.getText().toString());

            double devWpm = Math.max(0.0, (devTotal - devWrong) / 5.0);
            double engWpm = Math.max(0.0, (engTotal - engWrong) / 5.0);

            double devMarks = computeDevanagariMarks(devWpm);
            double engMarks = computeEnglishMarks(engWpm);
            double totalMarks = devMarks + engMarks;

            String summary = String.format(
                    Locale.US,
                    "Devanagari Correct WPM: %.2f  →  %.2f / 5.00 Marks\n"
                            + "English Correct WPM: %.2f  →  %.2f / 5.00 Marks\n\n"
                            + "TOTAL TYPING SCORE: %.2f / 10.00 Marks\n"
                            + "(Note: Missing punctuation on a word excludes that word per PSC Rule 3.)",
                    devWpm, devMarks, engWpm, engMarks, totalMarks);

            cardOutput.setVisibility(View.VISIBLE);
            tvResult.setText(summary);
        });
    }

    private int parseIntSafe(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    /** Exact PSC Page-15 Table 1: Devanagari Typing Skill Test (3.5 WPM steps up to 35+ WPM = 5.00) */
    private double computeDevanagariMarks(double wpm) {
        if (wpm < 3.5) return 0.00;
        if (wpm < 7.0) return 0.50;
        if (wpm < 10.5) return 1.00;
        if (wpm < 14.0) return 1.50;
        if (wpm < 17.5) return 2.00;
        if (wpm < 21.0) return 2.50;
        if (wpm < 24.5) return 3.00;
        if (wpm < 28.0) return 3.50;
        if (wpm < 31.5) return 4.00;
        if (wpm < 35.0) return 4.50;
        return 5.00;
    }

    /** Exact PSC Page-15 Table 2: English Typing Skill Test (4.0 WPM steps up to 40+ WPM = 5.00) */
    private double computeEnglishMarks(double wpm) {
        if (wpm < 4.0) return 0.00;
        if (wpm < 8.0) return 0.50;
        if (wpm < 12.0) return 1.00;
        if (wpm < 16.0) return 1.50;
        if (wpm < 20.0) return 2.00;
        if (wpm < 24.0) return 2.50;
        if (wpm < 28.0) return 3.00;
        if (wpm < 32.0) return 3.50;
        if (wpm < 36.0) return 4.00;
        if (wpm < 40.0) return 4.50;
        return 5.00;
    }
}
