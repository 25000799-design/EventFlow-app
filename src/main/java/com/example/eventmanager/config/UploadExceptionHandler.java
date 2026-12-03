package com.example.eventmanager.config;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Oversized uploads return a friendly redirect + toast instead of Spring's
 * raw 413 error page. Registered via ControllerAdvice so it also catches
 * exceptions raised during multipart parsing, before the controller runs.
 */
@ControllerAdvice
public class UploadExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUpload(MaxUploadSizeExceededException e, WebRequest req) {
        String referer = req.getHeader("Referer");
        if (referer != null) {
            int idx = referer.indexOf("/groups/");
            if (idx >= 0) {
                String rest = referer.substring(idx + 8);
                String groupId = rest.split("[^0-9]")[0];
                if (!groupId.isBlank()) {
                    String msg = URLEncoder.encode(
                            "File exceeds the 10 MB limit — not uploaded.", StandardCharsets.UTF_8);
                    return "redirect:/groups/" + groupId + "?toast=" + msg;
                }
            }
        }
        return "redirect:/";
    }
}
