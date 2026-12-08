package com.notclassic.security.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.shared.api.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;

/** Réponses 401 / 403 / 429 au format RFC 7807, émises depuis la chaîne de filtres. */
@Component
@RequiredArgsConstructor
public class ProblemDetailSecurityHandlers {

    private final ObjectMapper objectMapper;

    public AuthenticationEntryPoint entryPoint() {
        return (request, response, ex) -> write(response, HttpStatus.UNAUTHORIZED, "unauthorized",
                "Authentication required.", request.getRequestURI());
    }

    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) -> write(response, HttpStatus.FORBIDDEN, "forbidden",
                "Access denied.", request.getRequestURI());
    }

    public void write(HttpServletResponse response, HttpStatus status, String code, String detail, String instance)
            throws IOException {
        ProblemDetail pd = GlobalExceptionHandler.problem(status, code, detail);
        pd.setInstance(URI.create(instance));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), pd);
    }
}
