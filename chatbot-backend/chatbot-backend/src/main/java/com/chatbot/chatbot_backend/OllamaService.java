package com.chatbot.chatbot_backend;

import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Service
public class OllamaService {

    private final WebClient webClient;

    private static final String MODEL = "qwen2.5:7b";

    public OllamaService() {
        this.webClient = WebClient.builder()
                .baseUrl("http://localhost:11434")
                .build();
    }

    public String generateAnswer(String question, String context) {

        if (question == null || question.trim().isEmpty()) {
            return "لا أتوفر على جواب مؤكد في المعطيات المتاحة.";
        }

        if (context == null || context.trim().isEmpty()) {
            return noAnswerByLanguage(question);
        }

        String language = detectLanguage(question);
        String noAnswer = noAnswerByLanguage(question);

        String prompt = """
                You are a professional multilingual HR assistant for the Regional Academy of Education and Training.

                The CONTEXT may be written in Arabic.
                Your job is to understand the Arabic CONTEXT and answer the QUESTION in this language only: %s.

                Very important:
                - If the CONTEXT contains relevant information about the QUESTION, answer using that information.
                - If the CONTEXT is Arabic and the QUESTION is French or English, translate the useful information into %s.
                - Do NOT return the no-answer message if the CONTEXT contains related or useful information.
                - For definition questions such as "What is...", "C'est quoi...", or "ما هو...", give a short definition based only on the CONTEXT.
                - If the CONTEXT gives conditions, procedure, rights, duration, or examples related to the topic, summarize them clearly.
                - Only use the no-answer message if the CONTEXT is completely unrelated to the QUESTION.

                Rules:
                - Use ONLY the information in CONTEXT.
                - Do NOT invent unsupported facts.
                - Do NOT mention CONTEXT, SOURCE, Document, Reference, or Section.
                - Do NOT repeat the question.
                - Do NOT explain your reasoning.
                - Do NOT use Chinese.
                - Answer ONLY in %s.
                - Return ONLY the final answer.
                - Keep the answer concise.

                If the CONTEXT is completely unrelated to the QUESTION, answer exactly:
                %s

                QUESTION:
                %s

                CONTEXT:
                %s

                FINAL ANSWER:
                """.formatted(
                language,
                language,
                language,
                noAnswer,
                question,
                context
        );

        Map<String, Object> options = new HashMap<>();
        options.put("temperature", 0.1);
        options.put("top_p", 0.5);
        options.put("num_predict", 220);
        options.put("repeat_penalty", 1.1);
        options.put("num_ctx", 4096);

        Map<String, Object> body = new HashMap<>();
        body.put("model", MODEL);
        body.put("prompt", prompt);
        body.put("stream", false);
        body.put("options", options);

        try {
            Map response = webClient.post()
                    .uri("/api/generate")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofMinutes(5))
                    .block();

            if (response == null || response.get("response") == null) {
                return noAnswer;
            }

            String rawAnswer = response.get("response").toString().trim();

            System.out.println("========== OLLAMA QUESTION ==========");
            System.out.println(question);
            System.out.println("========== OLLAMA ANSWER RAW ==========");
            System.out.println(rawAnswer);

            String answer = cleanModelAnswer(rawAnswer);

            System.out.println("========== OLLAMA ANSWER CLEAN ==========");
            System.out.println(answer);

            if (!isValidAnswer(answer)) {
                return noAnswer;
            }

            return answer;

        } catch (Exception e) {
            e.printStackTrace();
            return noAnswer;
        }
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
                    || q.contains("maternity")
                    || q.contains("sick")
                    || q.contains("transfer")
                    || q.contains("tenure")
                    || q.contains("recruitment")
                    || q.contains("compensation")) {
                return "English";
            }

            return "French";
        }

        return "Arabic";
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

    private String cleanModelAnswer(String answer) {

        if (answer == null) {
            return "";
        }

        String cleaned = answer.trim();

        cleaned = cleaned.replace("<|im_start|>", "");
        cleaned = cleaned.replace("<|im_end|>", "");
        cleaned = cleaned.replace("assistant", "");
        cleaned = cleaned.replace("user", "");
        cleaned = cleaned.replace("FINAL ANSWER:", "");
        cleaned = cleaned.replace("Final Answer:", "");
        cleaned = cleaned.replace("ANSWER:", "");
        cleaned = cleaned.replace("Answer:", "");

        cleaned = cleaned.replaceAll("\\s+", " ").trim();

        cleaned = cleaned.replace(".the", "the");
        cleaned = cleaned.replace(".The", "The");
        cleaned = cleaned.replace(".Le", "Le");
        cleaned = cleaned.replace(".La", "La");
        cleaned = cleaned.replace(".Les", "Les");

        return cleaned;
    }

    private boolean isValidAnswer(String answer) {

        if (answer == null || answer.trim().isEmpty()) {
            return false;
        }

        String a = answer.trim();

        if (a.contains("MATCH")
                || a.contains("留言")
                || a.contains("年度")
                || a.contains("获奖")
                || a.contains("根据")
                || a.contains("请")
                || a.contains("助手")
                || a.contains("CONTEXT")
                || a.contains("SOURCE")
                || a.contains("<|im_start|>")
                || a.contains("<|im_end|>")) {
            return false;
        }

        return a.length() >= 3;
    }
}