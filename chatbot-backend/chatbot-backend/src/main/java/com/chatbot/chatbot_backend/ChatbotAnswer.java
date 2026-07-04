package com.chatbot.chatbot_backend;

public class ChatbotAnswer {

    private String question;
    private String answer;
    private String source;
    private String documentUrl;
    private String sectionTitle;
    private String referenceLabel;

    public ChatbotAnswer(
            String question,
            String answer,
            String source,
            String documentUrl
    ) {
        this.question = question;
        this.answer = answer;
        this.source = source;
        this.documentUrl = documentUrl;
        this.sectionTitle = "";
        this.referenceLabel = "";
    }

    public ChatbotAnswer(
            String question,
            String answer,
            String source,
            String documentUrl,
            String sectionTitle,
            String referenceLabel
    ) {
        this.question = question;
        this.answer = answer;
        this.source = source;
        this.documentUrl = documentUrl;
        this.sectionTitle = sectionTitle;
        this.referenceLabel = referenceLabel;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public String getSource() {
        return source;
    }

    public String getDocumentUrl() {
        return documentUrl;
    }

    public String getSectionTitle() {
        return sectionTitle;
    }

    public String getReferenceLabel() {
        return referenceLabel;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public void setDocumentUrl(String documentUrl) {
        this.documentUrl = documentUrl;
    }

    public void setSectionTitle(String sectionTitle) {
        this.sectionTitle = sectionTitle;
    }

    public void setReferenceLabel(String referenceLabel) {
        this.referenceLabel = referenceLabel;
    }
}