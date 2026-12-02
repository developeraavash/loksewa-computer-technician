package np.com.loksewa.technician.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import np.com.loksewa.technician.model.McqQuestion;

public final class ExamSessionStore {
    private static List<McqQuestion> activeQuestions = new ArrayList<>();
    private static int[] userChoices = new int[0];
    private static boolean mockExamMode = false;
    private static String sessionTitle = "";
    private static String activeUnitId = null;

    private ExamSessionStore() {}

    public static void startSession(
            List<McqQuestion> questions,
            boolean isMockExam,
            String title,
            String unitId) {
        activeQuestions = new ArrayList<>(questions);
        userChoices = new int[questions.size()];
        Arrays.fill(userChoices, -1);
        mockExamMode = isMockExam;
        sessionTitle = title;
        activeUnitId = unitId;
    }

    public static void resetChoicesForRetake() {
        if (userChoices != null) {
            Arrays.fill(userChoices, -1);
        }
    }

    public static List<McqQuestion> getActiveQuestions() {
        return activeQuestions;
    }

    public static int[] getUserChoices() {
        return userChoices;
    }

    public static boolean isMockExamMode() {
        return mockExamMode;
    }

    public static String getSessionTitle() {
        return sessionTitle;
    }

    public static String getActiveUnitId() {
        return activeUnitId;
    }
}
