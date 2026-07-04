package com.chatbot.chatbot_backend;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;

@RestController
@RequestMapping("/api/files")
@CrossOrigin(origins = "*")
public class FileController {

    private final Path documentsPath = Paths.get(
            "C:\\Users\\hp\\Desktop\\chatbot-backend\\chatbot-backend\\documents"
    );

    private final Path uploadsPath = Paths.get(
            "C:\\Users\\hp\\Desktop\\chatbot-backend\\chatbot-backend\\uploads"
    );

    @GetMapping("/{filename:.+}")
    public ResponseEntity<Resource> openFile(
            @PathVariable String filename,
            HttpServletRequest request
    ) {

        try {
            String decodedFilename =
                    URLDecoder.decode(filename, StandardCharsets.UTF_8);

            if (decodedFilename.contains("..")
                    || decodedFilename.contains("/")
                    || decodedFilename.contains("\\")) {
                return ResponseEntity.badRequest().build();
            }

            Path filePath = uploadsPath.resolve(decodedFilename).normalize();

            if (!Files.exists(filePath)) {
                filePath = documentsPath.resolve(decodedFilename).normalize();
            }

            if (!Files.exists(filePath)) {
                System.out.println("FILE NOT FOUND: " + decodedFilename);
                return ResponseEntity.notFound().build();
            }

            logPdfAccess(decodedFilename, request);

            Resource resource = new UrlResource(filePath.toUri());

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline()
                                    .filename(decodedFilename, StandardCharsets.UTF_8)
                                    .build()
                                    .toString()
                    )
                    .body(resource);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }

    private void logPdfAccess(
            String documentName,
            HttpServletRequest request
    ) {

        String url =
                "jdbc:sqlserver://DESKTOP-M3IPU9N:1433;" +
                        "databaseName=chatbot_rh;" +
                        "encrypt=true;" +
                        "trustServerCertificate=true";

        String user = "sa";
        String password = "soufianedatabase2026";

        String ipAddress = getClientIp(request);
        String userAgent = request.getHeader("User-Agent");

        if (userAgent != null && userAgent.length() > 1000) {
            userAgent = userAgent.substring(0, 1000);
        }

        String sql = """
            INSERT INTO pdf_access_logs
            (document_name, ip_address, user_agent)
            VALUES (?, ?, ?)
        """;

        try (
                Connection conn = DriverManager.getConnection(url, user, password);
                PreparedStatement stmt = conn.prepareStatement(sql)
        ) {
            stmt.setString(1, documentName);
            stmt.setString(2, ipAddress);
            stmt.setString(3, userAgent);

            stmt.executeUpdate();

            System.out.println("PDF ACCESS LOGGED: " + documentName);

        } catch (Exception e) {
            System.out.println("PDF ACCESS LOG FAILED: " + e.getMessage());
        }
    }

    private String getClientIp(HttpServletRequest request) {

        String forwardedFor = request.getHeader("X-Forwarded-For");

        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }

        return request.getRemoteAddr();
    }
}