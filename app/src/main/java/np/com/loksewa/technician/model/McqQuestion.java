package np.com.loksewa.technician.model;

public class McqQuestion {
    private final String id;
    private final String unitId;
    private final String subtopicCode;
    private final String question;
    private final String[] options;
    private final int correctIndex;
    private final String explanation;

    public McqQuestion(
            String id,
            String unitId,
            String subtopicCode,
            String question,
            String[] options,
            int correctIndex,
            String explanation) {
        this.id = id;
        this.unitId = unitId;
        this.subtopicCode = subtopicCode;
        this.question = question;
        this.options = options;
        this.correctIndex = correctIndex;
        this.explanation = explanation;
    }

    public String getId() {
        return id;
    }

    public String getUnitId() {
        return unitId;
    }

    public String getSubtopicCode() {
        return subtopicCode;
    }

    public String getQuestion() {
        return question;
    }

    public String[] getOptions() {
        return options;
    }

    public int getCorrectIndex() {
        return correctIndex;
    }

    public String getExplanation() {
        return explanation;
    }

    public char getCorrectLetter() {
        return (char) ('A' + correctIndex);
    }
}
