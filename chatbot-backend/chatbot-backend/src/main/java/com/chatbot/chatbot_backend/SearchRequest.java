package com.chatbot.chatbot_backend;

public class SearchRequest {

    private String question;

    public SearchRequest() {
    }

    public SearchRequest(String question) {
        this.question = question;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}