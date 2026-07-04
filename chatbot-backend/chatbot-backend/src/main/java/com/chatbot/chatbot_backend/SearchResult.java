package com.chatbot.chatbot_backend;

public class SearchResult {

    private String question;
    private String documentTitle;
    private String referenceLabel;
    private String sectionTitle;
    private String textFull;
    private int score;
    private String sourcePdf;

    public SearchResult(
            String question,
            String documentTitle,
            String referenceLabel,
            String sectionTitle,
            String textFull,
            int score
    ) {
        this.question = question;
        this.documentTitle = documentTitle;
        this.referenceLabel = referenceLabel;
        this.sectionTitle = sectionTitle;
        this.textFull = textFull;
        this.score = score;
        this.sourcePdf = null;
    }

    public SearchResult(
            String question,
            String documentTitle,
            String referenceLabel,
            String sectionTitle,
            String textFull,
            int score,
            String sourcePdf
    ) {
        this.question = question;
        this.documentTitle = documentTitle;
        this.referenceLabel = referenceLabel;
        this.sectionTitle = sectionTitle;
        this.textFull = textFull;
        this.score = score;
        this.sourcePdf = sourcePdf;
    }

    public String getQuestion() {
        return question;
    }

    public String getDocumentTitle() {
        return documentTitle;
    }

    public String getReferenceLabel() {
        return referenceLabel;
    }

    public String getSectionTitle() {
        return sectionTitle;
    }

    public String getTextFull() {
        return textFull;
    }

    public int getScore() {
        return score;
    }

    public String getSourcePdf() {
        return sourcePdf;
    }
}