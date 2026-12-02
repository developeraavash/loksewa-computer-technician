package np.com.loksewa.technician.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public class ProgressRepository {
    private static final String PREF_NAME = "loksewa_progress_prefs";
    private static final String KEY_BOOKMARKS = "bookmarks";
    private static final String KEY_MISTAKES = "mistakes";
    private static final String KEY_MASTERED = "mastered";
    private static final String KEY_TOTAL_ATTEMPTED = "total_attempted";
    private static final String KEY_TOTAL_CORRECT = "total_correct";
    private static final String KEY_BEST_MOCK = "best_mock_score";

    private final SharedPreferences prefs;

    public ProgressRepository(Context context) {
        this.prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public Set<String> getBookmarks() {
        return new HashSet<>(prefs.getStringSet(KEY_BOOKMARKS, new HashSet<>()));
    }

    public boolean isBookmarked(String questionId) {
        return getBookmarks().contains(questionId);
    }

    public boolean toggleBookmark(String questionId) {
        Set<String> set = getBookmarks();
        boolean added;
        if (set.contains(questionId)) {
            set.remove(questionId);
            added = false;
        } else {
            set.add(questionId);
            added = true;
        }
        prefs.edit().putStringSet(KEY_BOOKMARKS, set).apply();
        return added;
    }

    public Set<String> getMistakes() {
        return new HashSet<>(prefs.getStringSet(KEY_MISTAKES, new HashSet<>()));
    }

    public Set<String> getMastered() {
        return new HashSet<>(prefs.getStringSet(KEY_MASTERED, new HashSet<>()));
    }

    public void recordQuestionOutcome(String questionId, boolean isCorrect) {
        Set<String> mistakes = getMistakes();
        Set<String> mastered = getMastered();
        int attempted = prefs.getInt(KEY_TOTAL_ATTEMPTED, 0) + 1;
        int correct = prefs.getInt(KEY_TOTAL_CORRECT, 0) + (isCorrect ? 1 : 0);

        if (isCorrect) {
            mastered.add(questionId);
            mistakes.remove(questionId);
        } else {
            mistakes.add(questionId);
        }

        prefs.edit()
                .putStringSet(KEY_MISTAKES, mistakes)
                .putStringSet(KEY_MASTERED, mastered)
                .putInt(KEY_TOTAL_ATTEMPTED, attempted)
                .putInt(KEY_TOTAL_CORRECT, correct)
                .apply();
    }

    public int getAccuracyPercent() {
        int attempted = prefs.getInt(KEY_TOTAL_ATTEMPTED, 0);
        if (attempted == 0) {
            return 0;
        }
        int correct = prefs.getInt(KEY_TOTAL_CORRECT, 0);
        return Math.round((correct * 100.0f) / attempted);
    }

    public void recordMockScore(double scoreOutOf100) {
        float currentBest = prefs.getFloat(KEY_BEST_MOCK, -1.0f);
        if ((float) scoreOutOf100 > currentBest) {
            prefs.edit().putFloat(KEY_BEST_MOCK, (float) scoreOutOf100).apply();
        }
    }

    public float getBestMockScore() {
        return prefs.getFloat(KEY_BEST_MOCK, -1.0f);
    }
}
