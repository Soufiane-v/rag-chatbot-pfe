package com.chatbot.chatbot_backend;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

@RestController
@RequestMapping("/api/upload")
@CrossOrigin(origins = "*")
public class UploadController {

    private static final String UPLOAD_DIR = "uploads";

    private static final String PYTHON_EXE =
            "C:\\Users\\hp\\AppData\\Local\\Programs\\Python\\Python310\\python.exe";

    private static final String INDEX_SCRIPT =
            "index_uploaded_pdf.py";

    private final PdfExtractionService pdfExtractionService;

    public UploadController(PdfExtractionService pdfExtractionService) {
        this.pdfExtractionService = pdfExtractionService;
    }

    @PostMapping
    public ResponseEntity<String> uploadPdf(
            @RequestParam("file") MultipartFile file
    ) {

        try {
            System.out.println("========== UPLOAD START ==========");

            if (file == null || file.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body("Aucun fichier sélectionné.");
            }

            String originalFileName = file.getOriginalFilename();

            if (originalFileName == null ||
                    !originalFileName.toLowerCase().endsWith(".pdf")) {
                return ResponseEntity.badRequest()
                        .body("Veuillez sélectionner un fichier PDF.");
            }

            Path projectPath = Paths.get("").toAbsolutePath();
            Path uploadPath = projectPath.resolve(UPLOAD_DIR);

            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            String safeFileName =
                    System.currentTimeMillis() + "_" +
                            originalFileName.replaceAll("[\\\\/:*?\"<>|]", "_");

            Path filePath = uploadPath.resolve(safeFileName);

            Files.copy(
                    file.getInputStream(),
                    filePath,
                    StandardCopyOption.REPLACE_EXISTING
            );

            String extractedText =
                    pdfExtractionService.extractText(filePath.toString());

            Path textPath = uploadPath.resolve(safeFileName + ".txt");

            Files.writeString(
                    textPath,
                    extractedText == null ? "" : extractedText,
                    StandardCharsets.UTF_8
            );

            System.out.println("PDF saved to: " + filePath);
            System.out.println("Text saved to: " + textPath);

            boolean indexed = runIndexingScript(
                    projectPath,
                    safeFileName,
                    filePath,
                    textPath
            );

            if (!indexed) {
                return ResponseEntity.internalServerError()
                        .body("PDF uploaded, but indexing failed.");
            }

            System.out.println("========== UPLOAD + INDEX DONE ==========");

            return ResponseEntity.ok(
                    "PDF uploaded and indexed successfully: " + safeFileName
            );

        } catch (Exception e) {
            e.printStackTrace();

            return ResponseEntity.internalServerError()
                    .body("Erreur lors de l'upload: " + e.getMessage());
        }
    }

    private boolean runIndexingScript(
            Path projectPath,
            String safeFileName,
            Path filePath,
            Path textPath
    ) {

        try {
            System.out.println("========== INDEXING START ==========");

            ProcessBuilder processBuilder = new ProcessBuilder(
                    PYTHON_EXE,
                    INDEX_SCRIPT,
                    safeFileName,
                    filePath.toString(),
                    textPath.toString()
            );

            processBuilder.directory(projectPath.toFile());
            processBuilder.redirectErrorStream(true);

            processBuilder.environment().put("PYTHONIOENCODING", "utf-8");
            processBuilder.environment().put("PYTHONUTF8", "1");

            Process process = processBuilder.start();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            process.getInputStream(),
                            StandardCharsets.UTF_8
                    )
            )) {
                String line;

                while ((line = reader.readLine()) != null) {
                    System.out.println("[PYTHON] " + line);
                }
            }

            int exitCode = process.waitFor();

            System.out.println("Python exit code: " + exitCode);
            System.out.println("========== INDEXING END ==========");

            return exitCode == 0;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }
}