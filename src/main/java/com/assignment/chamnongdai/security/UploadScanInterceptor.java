package com.assignment.chamnongdai.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** The optional local scanner takes one filename and exits with zero only for a clean file. */
@Component
public class UploadScanInterceptor implements HandlerInterceptor, WebMvcConfigurer {
    private final String executable;
    private final Semaphore slots = new Semaphore(4);

    public UploadScanInterceptor(@Value("${APP_UPLOAD_SCANNER:}") String executable) {
        this.executable = executable.trim();
        if (!this.executable.isEmpty() && !Path.of(this.executable).isAbsolute())
            throw new IllegalArgumentException("Configure an absolute path for the upload scanner.");
    }

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).order(100);
    }

    @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) throws Exception {
        if (executable.isEmpty() || !(request instanceof MultipartHttpServletRequest multipart)) return true;
        for (var group : multipart.getMultiFileMap().values()) {
            for (MultipartFile upload : group) {
                if (upload.isEmpty()) continue;
                if (!slots.tryAcquire()) {
                    response.sendError(503);
                    return false;
                }
                try {
                    int verdict = scan(upload);
                    if (verdict != 0) {
                        response.sendError(verdict == 1 ? 422 : 503);
                        return false;
                    }
                } catch (IOException e) {
                    response.sendError(503);
                    return false;
                } finally {
                    slots.release();
                }
            }
        }
        return true;
    }

    int scan(MultipartFile upload) throws IOException,InterruptedException {
        Path staging = Files.createTempFile("ceremony-scan-", ".bin");
        try {
            try (var input=upload.getInputStream(); var output=Files.newOutputStream(staging)) { input.transferTo(output); }
            var command = new ProcessBuilder(executable,staging.toString());
            command.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
            command.environment().keySet().removeIf(k->k.startsWith("APP_") || k.startsWith("DB_") ||
                k.startsWith("MFA_") || k.startsWith("SUPER_ADMIN_") || k.startsWith("SPRING_") || k.startsWith("SMTP_"));
            Process scan = command.start();
            try {
                return scan.waitFor(30,TimeUnit.SECONDS) ? scan.exitValue() : -1;
            } finally {
                if (scan.isAlive()) scan.destroyForcibly().waitFor();
            }
        } finally {
            Files.deleteIfExists(staging);
        }
    }
}
