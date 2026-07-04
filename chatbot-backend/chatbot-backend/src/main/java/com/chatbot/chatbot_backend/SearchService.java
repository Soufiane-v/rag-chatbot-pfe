package com.chatbot.chatbot_backend;

import org.springframework.stereotype.Service;

import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SearchService {

    private static final String PYTHON_EXE =
            "C:\\Users\\hp\\AppData\\Local\\Programs\\Python\\Python310\\python.exe";

    private static final String PYTHON_SCRIPT =
            "C:\\Users\\hp\\Desktop\\chatbot-backend\\chatbot-backend\\get_query_embedding.py";

    private static final Map<String, String> TRANSLATIONS = new LinkedHashMap<>();

    static {
        TRANSLATIONS.put("what are the rights of an employee", "ما هي حقوق الموظف");
        TRANSLATIONS.put("quels sont les droits du fonctionnaire", "ما هي حقوق الموظف");
        TRANSLATIONS.put("c'est quoi la nomination", "ما هو التعيين");
        TRANSLATIONS.put("c’est quoi la nomination", "ما هو التعيين");
        TRANSLATIONS.put("what is appointment", "ما هو التعيين");
        TRANSLATIONS.put("c'est quoi la promotion", "ما هي الترقية");
        TRANSLATIONS.put("c’est quoi la promotion", "ما هي الترقية");
        TRANSLATIONS.put("what is promotion", "ما هي الترقية");
        TRANSLATIONS.put("what is tenure", "ما هو الترسيم");
        TRANSLATIONS.put("what is maternity leave", "ما هي رخصة الولادة");
        TRANSLATIONS.put("what is sick leave", "ما هي الرخصة المرضية");

        TRANSLATIONS.put("nomination", "التعيين");
        TRANSLATIONS.put("appointment", "التعيين");
        TRANSLATIONS.put("recrutement", "التوظيف");
        TRANSLATIONS.put("recruitment", "التوظيف");
        TRANSLATIONS.put("promotion", "الترقية");
        TRANSLATIONS.put("mutation", "الانتقال");
        TRANSLATIONS.put("transfer", "الانتقال");
        TRANSLATIONS.put("transfert", "الانتقال");
        TRANSLATIONS.put("formation", "التكوين");
        TRANSLATIONS.put("training", "التكوين");
        TRANSLATIONS.put("congé", "الرخصة");
        TRANSLATIONS.put("conge", "الرخصة");
        TRANSLATIONS.put("leave", "الرخصة");
        TRANSLATIONS.put("sick leave", "رخصة مرضية");
        TRANSLATIONS.put("maternity leave", "رخصة الولادة");
        TRANSLATIONS.put("maladie", "مرضية");
        TRANSLATIONS.put("naissance", "الولادة");
        TRANSLATIONS.put("maternité", "الولادة");
        TRANSLATIONS.put("maternite", "الولادة");
        TRANSLATIONS.put("absence", "الغياب");
        TRANSLATIONS.put("inspection", "التفتيش");
        TRANSLATIONS.put("évaluation", "التقييم");
        TRANSLATIONS.put("evaluation", "التقييم");
        TRANSLATIONS.put("droits", "حقوق");
        TRANSLATIONS.put("droit", "حقوق");
        TRANSLATIONS.put("rights", "حقوق");
        TRANSLATIONS.put("fonctionnaire", "الموظف");
        TRANSLATIONS.put("employee", "الموظف");
        TRANSLATIONS.put("civil servant", "الموظف");
        TRANSLATIONS.put("employé", "الموظف");
        TRANSLATIONS.put("employe", "الموظف");
        TRANSLATIONS.put("correction", "التصحيح");
        TRANSLATIONS.put("indemnité", "التعويض");
        TRANSLATIONS.put("indemnite", "التعويض");
        TRANSLATIONS.put("compensation", "التعويض");
        TRANSLATIONS.put("allowance", "التعويض");
        TRANSLATIONS.put("besoins", "الحاجيات");
        TRANSLATIONS.put("needs", "الحاجيات");
        TRANSLATIONS.put("titularisation", "الترسيم");
        TRANSLATIONS.put("tenure", "الترسيم");
    }

    public List<SearchResult> searchInDatabase(String question) {

        question = translateToArabicKeywords(question);

        String url = "jdbc:sqlserver://DESKTOP-M3IPU9N:1433;databaseName=chatbot_rh;encrypt=true;trustServerCertificate=true";
        String user = "sa";
        String password = "soufianedatabase2026";

        try (Connection conn = DriverManager.getConnection(url, user, password)) {

            String extractedReference = extractReference(question);

            if (extractedReference != null && hasExtraContext(question)) {
                return hybridSearch(conn, question, extractedReference);
            }

            if (extractedReference != null) {
                return exactReferenceSearch(conn, question, extractedReference);
            }

            return hybridSearch(conn, question, null);

        } catch (Exception e) {
            e.printStackTrace();

            return List.of(
                    new SearchResult(
                            question,
                            null,
                            null,
                            null,
                            "وقع مشكل فالسيرفر",
                            0,
                            null
                    )
            );
        }
    }

    private String translateToArabicKeywords(String question) {

        if (question == null || question.isBlank()) {
            return "";
        }

        String q = question.trim().toLowerCase();

        for (Map.Entry<String, String> entry : TRANSLATIONS.entrySet()) {
            String source = entry.getKey();
            String target = entry.getValue();

            if (q.contains(source)) {
                q = q.replace(source, target);
            }
        }

        return q;
    }

    private List<SearchResult> exactReferenceSearch(
            Connection conn,
            String question,
            String extractedReference
    ) throws Exception {

        String sql = """
            SELECT
                d.title,
                d.source_pdf,
                t.reference_label,
                t.section_title,
                t.text_full
            FROM text_units t
            JOIN documents d ON d.id = t.document_id
            WHERE t.reference_label = ?
        """;

        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setString(1, extractedReference);

        ResultSet rs = stmt.executeQuery();
        List<SearchResult> results = new ArrayList<>();

        while (rs.next()) {
            results.add(
                    new SearchResult(
                            question,
                            rs.getString("title"),
                            rs.getString("reference_label"),
                            rs.getString("section_title"),
                            rs.getString("text_full"),
                            500,
                            rs.getString("source_pdf")
                    )
            );
        }

        if (results.isEmpty()) {
            results.add(emptyResult(question));
        }

        return rerankResults(question, results);
    }

    private List<SearchResult> hybridSearch(
            Connection conn,
            String question,
            String extractedReference
    ) throws Exception {

        double[] query = getQueryEmbedding(question);

        if (query.length == 0) {
            return List.of(
                    new SearchResult(
                            question,
                            null,
                            null,
                            null,
                            "semantic search ما خدمش",
                            0,
                            null
                    )
            );
        }

        List<String> keywords = extractKeywords(question);
        List<EmbeddingRow> rows = getAllEmbeddings(conn, extractedReference);

        List<SearchResult> results = new ArrayList<>();

        for (EmbeddingRow r : rows) {

            double[] db = parseEmbedding(r.embedding);

            if (db.length == 0) continue;

            double sim = cosineSimilarity(query, db);

            int semanticScore = (int) (sim * 100);

            int keywordScore = genericKeywordScore(
                    keywords,
                    r.text,
                    r.section,
                    r.title,
                    r.reference
            );

            int bonusScore = calculateGenericBonus(question, r);

            int finalScore = semanticScore + keywordScore + bonusScore;

            results.add(
                    new SearchResult(
                            question,
                            r.title,
                            r.reference,
                            r.section,
                            r.text,
                            finalScore,
                            r.sourcePdf
                    )
            );
        }

        if (results.isEmpty()) {
            return List.of(emptyResult(question));
        }

        return rerankResults(question, results);
    }

    private List<SearchResult> rerankResults(String question, List<SearchResult> results) {

        List<SearchResult> reranked = new ArrayList<>();

        for (SearchResult r : results) {

            int score = r.getScore();

            String fullContent =
                    safeLower(r.getDocumentTitle()) + " " +
                    safeLower(r.getReferenceLabel()) + " " +
                    safeLower(r.getSectionTitle()) + " " +
                    safeLower(r.getTextFull());

            score += calculateKeywordOverlapBonus(question, fullContent);
            score += calculateExactQuestionPhraseBonus(question, fullContent);
            score += calculateImportantPhraseBonus(question, fullContent);
            score += calculateTitleSectionBonus(question, r);
            score += calculateNumberQuestionBonus(question, fullContent);
            score += calculateProcedureQuestionBonus(question, fullContent);
            score += calculateDefinitionQuestionBonus(question, fullContent);
            score += calculateUploadedPdfFreshnessBonus(r);

            if (hasZeroImportantKeywordMatch(question, fullContent)) {
                score -= 80;
            }

            reranked.add(
                    new SearchResult(
                            r.getQuestion(),
                            r.getDocumentTitle(),
                            r.getReferenceLabel(),
                            r.getSectionTitle(),
                            r.getTextFull(),
                            score,
                            r.getSourcePdf()
                    )
            );
        }

        reranked.sort(
                Comparator.comparingInt(SearchResult::getScore).reversed()
        );

        System.out.println("===== SEARCH RESULTS =====");

        for (int i = 0; i < Math.min(10, reranked.size()); i++) {
            SearchResult r = reranked.get(i);

            System.out.println(
                    "SCORE=" + r.getScore()
                            + " | TITLE=" + r.getDocumentTitle()
                            + " | REF=" + r.getReferenceLabel()
                            + " | SECTION=" + r.getSectionTitle()
            );
        }

        return new ArrayList<>(
                reranked.subList(0, Math.min(10, reranked.size()))
        );
    }

    private int calculateExactQuestionPhraseBonus(String question, String content) {

        String q = safeLower(question)
                .replaceAll("[؟?.,،!؛:()\\[\\]\"']", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (q.length() < 8) {
            return 0;
        }

        if (content.contains(q)) {
            return 250;
        }

        return 0;
    }

    private int calculateImportantPhraseBonus(String question, String content) {

        String q = safeLower(question);
        int bonus = 0;

        List<String> phrases = Arrays.asList(
                "جمعيات أمهات وآباء وأولياء",
                "التلميذات والتلاميذ",
                "مؤسسات التربية والتكوين",
                "الأقدمية الاعتبارية",
                "التعليم العالي الخاص",
                "لجنة تنسيق التعليم العالي الخاص",
                "المراكز الجهوية لمهن التربية والتكوين",
                "التأهيل التربوي",
                "الترقية في الرتبة والدرجة",
                "رخصة الولادة",
                "الرخصة المرضية",
                "الحماية القانونية",
                "التعويضات",
                "الحاجيات"
        );

        for (String phrase : phrases) {
            String p = phrase.toLowerCase();

            if (q.contains(p) && content.contains(p)) {
                bonus += 300;
            }
        }

        return bonus;
    }

    private int calculateTitleSectionBonus(String question, SearchResult r) {

        String q = safeLower(question);
        String title = safeLower(r.getDocumentTitle());
        String section = safeLower(r.getSectionTitle());
        String reference = safeLower(r.getReferenceLabel());

        int bonus = 0;

        for (String kw : extractKeywords(q)) {

            if (title.contains(kw)) {
                bonus += 80;
            }

            if (section.contains(kw)) {
                bonus += 70;
            }

            if (reference.contains(kw)) {
                bonus += 70;
            }
        }

        return bonus;
    }

    private int calculateUploadedPdfFreshnessBonus(SearchResult r) {

        String sourcePdf = safeLower(r.getSourcePdf());
        String title = safeLower(r.getDocumentTitle());

        if (sourcePdf.matches(".*\\d{10,}.*") || title.matches(".*\\d{10,}.*")) {
            return 15;
        }

        return 0;
    }

    private int calculateGenericBonus(String question, EmbeddingRow r) {

        String q = safeLower(question);

        String content =
                safeLower(r.title) + " " +
                safeLower(r.reference) + " " +
                safeLower(r.section) + " " +
                safeLower(r.text);

        int bonus = 0;

        if (q.contains("مدة") || q.contains("شحال") || q.contains("كم") || q.contains("سن") || q.contains("أيام") || q.contains("سنة")) {
            if (content.matches(".*\\d+.*")
                    || content.contains("يوم")
                    || content.contains("أيام")
                    || content.contains("سنة")
                    || content.contains("سنوات")
                    || content.contains("شهر")
                    || content.contains("أسبوع")) {
                bonus += 70;
            }
        }

        if (q.contains("كيف") || q.contains("كيفاش") || q.contains("طريقة") || q.contains("مسطرة") || q.contains("طلب") || q.contains("إجراءات")) {
            if (content.contains("يجب")
                    || content.contains("يتعين")
                    || content.contains("يتم")
                    || content.contains("تودع")
                    || content.contains("يرفق")
                    || content.contains("يوجه")
                    || content.contains("تقدم")) {
                bonus += 70;
            }
        }

        if (q.contains("ما هو") || q.contains("ما هي") || q.contains("شنو") || q.contains("تعريف") || q.contains("المقصود")) {
            if (content.contains("يعتبر")
                    || content.contains("يقصد")
                    || content.contains("يعني")
                    || content.contains("هو")
                    || content.contains("هي")
                    || content.contains("تهدف")
                    || content.contains("يحدد")) {
                bonus += 40;
            }
        }

        if ((q.contains("الترقية") || q.contains("ترقية"))
                && (content.contains("الترقية") || content.contains("ترقية"))) {
            bonus += 350;
        }

        if ((q.contains("الترقية") || q.contains("ترقية"))
                && (content.contains("الرتبة") || content.contains("الدرجة"))) {
            bonus += 300;
        }

        if ((q.contains("الترسيم") || q.contains("ترسيم"))
                && (content.contains("الترسيم") || content.contains("ترسيم"))) {
            bonus += 350;
        }

        if ((q.contains("الرخصة") || q.contains("رخصة"))
                && (content.contains("الرخصة") || content.contains("رخصة"))) {
            bonus += 250;
        }

        if ((q.contains("الولادة") || q.contains("ولادة"))
                && (content.contains("الولادة") || content.contains("ولادة"))) {
            bonus += 300;
        }

        if ((q.contains("التعويض") || q.contains("تعويض") || q.contains("التعويضات"))
                && (content.contains("التعويض") || content.contains("تعويض") || content.contains("التعويضات"))) {
            bonus += 350;
        }

        if ((q.contains("التصحيح") || q.contains("تصحيح"))
                && (content.contains("التصحيح") || content.contains("تصحيح"))) {
            bonus += 350;
        }

        if ((q.contains("الحاجيات") || q.contains("حاجيات"))
                && (content.contains("الحاجيات") || content.contains("حاجيات"))) {
            bonus += 350;
        }

        if ((q.contains("الحماية القانونية") || q.contains("حقوق"))
                && (content.contains("الحماية القانونية") || content.contains("حقوق"))) {
            bonus += 250;
        }

        if ((q.contains("جمعيات") || q.contains("آباء") || q.contains("أمهات") || q.contains("أولياء"))
                && (content.contains("جمعيات") || content.contains("آباء") || content.contains("أمهات") || content.contains("أولياء"))) {
            bonus += 350;
        }

        if ((q.contains("التلميذات") || q.contains("التلاميذ"))
                && (content.contains("التلميذات") || content.contains("التلاميذ"))) {
            bonus += 300;
        }

        if ((q.contains("التربية والتكوين") || q.contains("مؤسسات التربية"))
                && (content.contains("التربية والتكوين") || content.contains("مؤسسات التربية"))) {
            bonus += 250;
        }

        return bonus;
    }

    private int calculateKeywordOverlapBonus(String question, String content) {

        List<String> keywords = extractKeywords(question);

        int matched = 0;

        for (String kw : keywords) {
            if (content.contains(kw)) {
                matched++;
            }
        }

        if (keywords.isEmpty()) {
            return 0;
        }

        if (matched == keywords.size()) {
            return 250;
        }

        return matched * 45;
    }

    private int calculateNumberQuestionBonus(String question, String content) {

        String q = safeLower(question);

        if (
                q.contains("مدة")
                        || q.contains("شحال")
                        || q.contains("كم")
                        || q.contains("سن")
                        || q.contains("أيام")
                        || q.contains("سنة")
                        || q.contains("سنوات")
        ) {

            if (
                    content.matches(".*\\d+.*")
                            || content.contains("يوم")
                            || content.contains("أيام")
                            || content.contains("سنة")
                            || content.contains("سنوات")
                            || content.contains("شهر")
                            || content.contains("أسبوع")
            ) {
                return 100;
            }
        }

        return 0;
    }

    private int calculateProcedureQuestionBonus(String question, String content) {

        String q = safeLower(question);

        if (
                q.contains("كيف")
                        || q.contains("كيفاش")
                        || q.contains("طريقة")
                        || q.contains("مسطرة")
                        || q.contains("طلب")
                        || q.contains("إجراءات")
                        || q.contains("فين")
        ) {

            if (
                    content.contains("يجب")
                            || content.contains("يتعين")
                            || content.contains("يتم")
                            || content.contains("تودع")
                            || content.contains("يرفق")
                            || content.contains("يوجه")
                            || content.contains("تقدم")
                            || content.contains("الأكاديمية")
                            || content.contains("المؤسسة")
            ) {
                return 100;
            }
        }

        return 0;
    }

    private int calculateDefinitionQuestionBonus(String question, String content) {

        String q = safeLower(question);

        if (
                q.contains("ما هو")
                        || q.contains("ما هي")
                        || q.contains("شنو")
                        || q.contains("تعريف")
                        || q.contains("المقصود")
        ) {

            if (
                    content.contains("يعتبر")
                            || content.contains("يقصد")
                            || content.contains("هو")
                            || content.contains("هي")
                            || content.contains("تهدف")
                            || content.contains("يحدد")
            ) {
                return 90;
            }
        }

        return 0;
    }

    private boolean hasZeroImportantKeywordMatch(String question, String content) {

        List<String> keywords = extractKeywords(question);

        if (keywords.isEmpty()) {
            return false;
        }

        for (String kw : keywords) {
            if (content.contains(kw)) {
                return false;
            }
        }

        return true;
    }

    private List<EmbeddingRow> getAllEmbeddings(
            Connection conn,
            String extractedReference
    ) throws Exception {

        List<EmbeddingRow> list = new ArrayList<>();

        StringBuilder sql = new StringBuilder("""
            SELECT
                e.embedding_json,
                e.document_title,
                e.reference_label,
                e.section_title,
                COALESCE(t.text_full, e.chunk_text) AS chunk_text,
                d.source_pdf
            FROM embeddings_store_clean e
            LEFT JOIN text_units t ON t.id = e.text_unit_id
            LEFT JOIN documents d ON d.id = t.document_id
            WHERE 1 = 1
        """);

        if (extractedReference != null) {
            sql.append(" AND e.reference_label = ? ");
        }

        PreparedStatement stmt = conn.prepareStatement(sql.toString());

        if (extractedReference != null) {
            stmt.setString(1, extractedReference);
        }

        ResultSet rs = stmt.executeQuery();

        while (rs.next()) {

            list.add(
                    new EmbeddingRow(
                            rs.getString("embedding_json"),
                            rs.getString("document_title"),
                            rs.getString("reference_label"),
                            rs.getString("section_title"),
                            rs.getString("chunk_text"),
                            rs.getString("source_pdf")
                    )
            );
        }

        return list;
    }

    private int genericKeywordScore(
            List<String> keywords,
            String text,
            String section,
            String title,
            String reference
    ) {

        int score = 0;
        int matched = 0;

        String t = safeLower(text);
        String s = safeLower(section);
        String d = safeLower(title);
        String r = safeLower(reference);

        for (String kw : keywords) {

            boolean found = false;

            if (s.contains(kw)) {
                score += 70;
                found = true;
            }

            if (t.contains(kw)) {
                score += 60;
                found = true;
            }

            if (d.contains(kw)) {
                score += 35;
                found = true;
            }

            if (r.contains(kw)) {
                score += 25;
                found = true;
            }

            if (found) {
                matched++;
            }
        }

        if (!keywords.isEmpty()) {

            if (matched == keywords.size()) {
                score += 150;
            }
            else if (matched == 0) {
                score -= 120;
            }
            else {
                score += matched * 30;
            }
        }

        return score;
    }

    private boolean hasExtraContext(String question) {

        String q = safeLower(question);

        q = q.replaceAll("المادة\\s*\\d+", "").trim();

        return q.length() > 2;
    }

    private String extractReference(String question) {

        Pattern pattern = Pattern.compile("المادة\\s*(\\d+)");

        Matcher matcher = pattern.matcher(question);

        if (matcher.find()) {
            return "المادة " + matcher.group(1);
        }

        return null;
    }

    private List<String> extractKeywords(String question) {

        String q = safeLower(question);

        q = q.replaceAll("المادة\\s*\\d+", " ");
        q = q.replaceAll("[؟?.,،!؛:()\\[\\]\"']", " ");

        String[] words = q.split("\\s+");

        List<String> stopWords = Arrays.asList(
                "شنو", "شن", "ما", "هي", "هو", "واش", "كيفاش", "كيف", "كيفية",
                "بغيت", "نعرف", "ديال", "في", "من", "على", "إلى", "الى",
                "عن", "بشأن", "حول", "هذا", "هذه", "هاد", "اللي", "لي",
                "كاين", "كان", "باش", "و", "أو", "او", "ثم", "قد",
                "يتم", "تتم", "حسب", "ماهي", "ماهو", "شكون",
                "c", "est", "quoi", "what", "is", "the", "how", "who"
        );

        List<String> keywords = new ArrayList<>();

        for (String word : words) {

            String w = normalizeWord(word);

            if (w.length() < 2) continue;
            if (stopWords.contains(w)) continue;
            if (w.matches("\\d+")) continue;

            if (!keywords.contains(w)) {
                keywords.add(w);
            }
        }

        return keywords;
    }

    private String normalizeWord(String word) {

        if (word == null) {
            return "";
        }

        return word.trim().toLowerCase();
    }

    private double[] parseEmbedding(String json) {

        if (json == null || json.isEmpty()) {
            return new double[0];
        }

        int start = json.indexOf("[");
        int end = json.lastIndexOf("]");

        if (start == -1 || end == -1 || start >= end) {
            return new double[0];
        }

        json = json.substring(start + 1, end);

        String[] parts = json.split(",");

        double[] vector = new double[parts.length];

        for (int i = 0; i < parts.length; i++) {

            try {
                vector[i] = Double.parseDouble(parts[i].trim());
            }
            catch (Exception e) {
                vector[i] = 0.0;
            }
        }

        return vector;
    }

    private double cosineSimilarity(double[] v1, double[] v2) {

        double dot = 0;
        double normA = 0;
        double normB = 0;

        int len = Math.min(v1.length, v2.length);

        for (int i = 0; i < len; i++) {

            dot += v1[i] * v2[i];
            normA += v1[i] * v1[i];
            normB += v2[i] * v2[i];
        }

        if (normA == 0 || normB == 0) {
            return 0;
        }

        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private double[] getQueryEmbedding(String question) {

        try {

            ProcessBuilder pb = new ProcessBuilder(
                    PYTHON_EXE,
                    PYTHON_SCRIPT,
                    question
            );

            pb.redirectErrorStream(true);

            Process process = pb.start();

            Scanner scanner = new Scanner(
                    process.getInputStream(),
                    "UTF-8"
            );

            StringBuilder output = new StringBuilder();

            while (scanner.hasNextLine()) {
                output.append(scanner.nextLine());
            }

            process.waitFor();

            return parseEmbedding(output.toString());

        } catch (Exception e) {

            e.printStackTrace();

            return new double[0];
        }
    }

    private SearchResult emptyResult(String q) {

        return new SearchResult(
                q,
                null,
                null,
                null,
                "ما لقيتش جواب فالداتا",
                0,
                null
        );
    }

    private String safeLower(String value) {

        return value == null
                ? ""
                : value.toLowerCase().trim();
    }
}

class EmbeddingRow {

    String embedding;
    String title;
    String reference;
    String section;
    String text;
    String sourcePdf;

    public EmbeddingRow(
            String embedding,
            String title,
            String reference,
            String section,
            String text,
            String sourcePdf
    ) {
        this.embedding = embedding;
        this.title = title;
        this.reference = reference;
        this.section = section;
        this.text = text;
        this.sourcePdf = sourcePdf;
    }
}