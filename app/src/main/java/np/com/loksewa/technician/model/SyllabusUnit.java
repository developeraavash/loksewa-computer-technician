package np.com.loksewa.technician.model;

import java.util.List;

public class SyllabusUnit {
    private final String id;
    private final String badge;
    private final String title;
    private final int examQuestionCount;
    private final String subtopicsSummary;
    private final List<String> detailedSubtopics;
    private final String referenceUrl;

    public SyllabusUnit(
            String id,
            String badge,
            String title,
            int examQuestionCount,
            String subtopicsSummary,
            List<String> detailedSubtopics,
            String referenceUrl) {
        this.id = id;
        this.badge = badge;
        this.title = title;
        this.examQuestionCount = examQuestionCount;
        this.subtopicsSummary = subtopicsSummary;
        this.detailedSubtopics = detailedSubtopics;
        this.referenceUrl = referenceUrl;
    }

    public String getId() {
        return id;
    }

    public String getBadge() {
        return badge;
    }

    public String getTitle() {
        return title;
    }

    public int getExamQuestionCount() {
        return examQuestionCount;
    }

    public int getExamMarks() {
        return examQuestionCount * 2;
    }

    public String getSubtopicsSummary() {
        return subtopicsSummary;
    }

    public List<String> getDetailedSubtopics() {
        return detailedSubtopics;
    }

    public String getReferenceUrl() {
        return referenceUrl;
    }
}
