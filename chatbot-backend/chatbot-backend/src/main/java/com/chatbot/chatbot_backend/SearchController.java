package com.chatbot.chatbot_backend;

import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/chat")
@CrossOrigin(origins = "*")
public class SearchController {

    private final SearchService searchService;
    private final OllamaService ollamaService;

    private final Map<String, ChatbotAnswer> cache = new HashMap<>();

    public SearchController(SearchService searchService, OllamaService ollamaService) {
        this.searchService = searchService;
        this.ollamaService = ollamaService;
    }

    @PostMapping
    public ChatbotAnswer chat(@RequestBody SearchRequest request) {

        String question = request.getQuestion();

        if (question == null || question.trim().isEmpty()) {
            return new ChatbotAnswer("", "كتب السؤال من فضلك.", "", "");
        }

        String originalQuestion = question.trim();
        String cacheKey = originalQuestion.toLowerCase();

        if (cache.containsKey(cacheKey)) {
            return cache.get(cacheKey);
        }

        List<SearchResult> results = searchService.searchInDatabase(originalQuestion);

        if (results == null || results.isEmpty()) {
            ChatbotAnswer answer = new ChatbotAnswer(
                    originalQuestion,
                    noAnswerByLanguage(originalQuestion),
                    "",
                    ""
            );

            cache.put(cacheKey, answer);
            return answer;
        }

        SearchResult top = results.get(0);
        int topScore = top.getScore();

        String source = cleanSource(top);
        String documentUrl = buildDocumentUrl(top);
        String sectionTitle = cleanValue(top.getSectionTitle());
        String referenceLabel = cleanValue(top.getReferenceLabel());

        String context = buildContext(results);

        System.out.println("========== SEARCH DEBUG ==========");
        System.out.println("ORIGINAL QUESTION = " + originalQuestion);
        System.out.println("TOP SCORE = " + topScore);
        System.out.println("SOURCE = " + source);
        System.out.println("SECTION = " + sectionTitle);
        System.out.println("REFERENCE = " + referenceLabel);
        System.out.println("========== CONTEXT ==========");
        System.out.println(context);
        System.out.println("========== END CONTEXT ==========");

        if (topScore < 20) {
            ChatbotAnswer answer = new ChatbotAnswer(
                    originalQuestion,
                    noAnswerByLanguage(originalQuestion),
                    source,
                    documentUrl,
                    sectionTitle,
                    referenceLabel
            );

            cache.put(cacheKey, answer);
            return answer;
        }

        String aiAnswer;

        try {
            aiAnswer = ollamaService.generateAnswer(originalQuestion, context);
        } catch (Exception e) {
            e.printStackTrace();

            ChatbotAnswer answer = new ChatbotAnswer(
                    originalQuestion,
                    noAnswerByLanguage(originalQuestion),
                    source,
                    documentUrl,
                    sectionTitle,
                    referenceLabel
            );

            cache.put(cacheKey, answer);
            return answer;
        }

        if (!isValidAiAnswer(aiAnswer)) {
            ChatbotAnswer answer = new ChatbotAnswer(
                    originalQuestion,
                    noAnswerByLanguage(originalQuestion),
                    source,
                    documentUrl,
                    sectionTitle,
                    referenceLabel
            );

            cache.put(cacheKey, answer);
            return answer;
        }

        ChatbotAnswer answer = new ChatbotAnswer(
                originalQuestion,
                aiAnswer.trim(),
                source,
                documentUrl,
                sectionTitle,
                referenceLabel
        );

        cache.put(cacheKey, answer);
        return answer;
    }

    private String cleanValue(String value) {
        return value == null ? "" : value.trim();
    }

    private String noAnswerByLanguage(String question) {

        String language = detectLanguage(question);

        if (language.equals("French")) {
            return "Je ne dispose pas d'une réponse confirmée dans les données disponibles.";
        }

        if (language.equals("English")) {
            return "I do not have a confirmed answer in the available data.";
        }

        return "لا أتوفر على جواب مؤكد في المعطيات المتاحة.";
    }

    private String detectLanguage(String question) {

        if (question == null) {
            return "Arabic";
        }

        String q = question.toLowerCase();

        if (q.matches(".*[a-zA-Z].*")) {

            if (q.contains("what")
                    || q.contains("how")
                    || q.contains("where")
                    || q.contains("when")
                    || q.contains("why")
                    || q.contains("who")
                    || q.contains("which")
                    || q.contains("rights")
                    || q.contains("employee")
                    || q.contains("appointment")
                    || q.contains("promotion")
                    || q.contains("leave")
                    || q.contains("training")
                    || q.contains("tenure")
                    || q.contains("maternity")
                    || q.contains("sick")
                    || q.contains("transfer")
                    || q.contains("recruitment")
                    || q.contains("compensation")) {
                return "English";
            }

            return "French";
        }

        return "Arabic";
    }

    private boolean isValidAiAnswer(String aiAnswer) {

        if (aiAnswer == null) {
            return false;
        }

        String answer = aiAnswer.trim();

        if (answer.isEmpty()) {
            return false;
        }

        if (answer.length() < 3) {
            return false;
        }

        if (answer.contains("وقع مشكل أثناء الاتصال")) {
            return false;
        }

        if (answer.contains("ما قدرتش نولد جواب")) {
            return false;
        }

        return !(answer.contains("MATCH")
                || answer.contains("留言")
                || answer.contains("年度")
                || answer.contains("获奖")
                || answer.contains("根据")
                || answer.contains("请")
                || answer.contains("助手")
                || answer.contains("<|im_start|>")
                || answer.contains("<|im_end|>"));
    }

    private String buildContext(List<SearchResult> results) {

        StringBuilder context = new StringBuilder();

        int limit = Math.min(3, results.size());

        for (int i = 0; i < limit; i++) {

            SearchResult r = results.get(i);
            String text = cleanText(r.getTextFull());

            if (text.length() > 500) {
                text = text.substring(0, 500);
            }

            context.append("SOURCE ").append(i + 1).append(":\n");

            if (r.getReferenceLabel() != null && !r.getReferenceLabel().isBlank()) {
                context.append("Reference: ").append(r.getReferenceLabel()).append("\n");
            }

            if (r.getSectionTitle() != null && !r.getSectionTitle().isBlank()) {
                context.append("Section: ").append(r.getSectionTitle()).append("\n");
            }

            context.append("Text: ").append(text).append("\n\n");
        }

        return context.toString();
    }

    private String cleanText(String text) {

        if (text == null) {
            return "";
        }

        String[] lines = text.split("\\n");

        StringBuilder cleaned = new StringBuilder();
        String previousLine = "";

        for (String line : lines) {

            line = line.trim();

            line = line.replace("عنوان الوثيقة:", "").trim();
            line = line.replace("المرجع:", "").trim();
            line = line.replace("العنوان الفرعي:", "").trim();
            line = line.replace("النص:", "").trim();

            if (line.isBlank()) {
                continue;
            }

            if (line.equalsIgnoreCase(previousLine)) {
                continue;
            }

            cleaned.append(line).append(" ");
            previousLine = line;
        }

        return cleaned.toString().trim();
    }

    private String cleanSource(SearchResult result) {

        String title = result.getDocumentTitle();
        String section = result.getSectionTitle();
        String reference = result.getReferenceLabel();

        title = cleanDisplayTitle(title);

        if (title == null || title.isBlank() || title.toLowerCase().startsWith("document_")) {

            if (section != null && !section.isBlank()) {
                return section;
            }

            if (reference != null && !reference.isBlank()) {
                return reference;
            }

            return "";
        }

        return title;
    }

    private String cleanDisplayTitle(String title) {

        if (title == null) {
            return "";
        }

        String cleaned = title.trim();

        cleaned = cleaned.replaceAll("^\\d+_", "");

        if (cleaned.toLowerCase().endsWith(".pdf")) {
            cleaned = cleaned.substring(0, cleaned.length() - 4);
        }

        cleaned = cleaned.replace("_", " ");

        cleaned = cleaned.replaceAll("\\s+", " ").trim();

        return cleaned;
    }

    private String buildDocumentUrl(SearchResult result) {

        String pdf = result.getSourcePdf();

        if (pdf == null || pdf.isBlank()) {
            return "";
        }

        String encoded = URLEncoder.encode(pdf, StandardCharsets.UTF_8)
                .replace("+", "%20");

        return "http://localhost:8080/api/files/" + encoded;
    }
}