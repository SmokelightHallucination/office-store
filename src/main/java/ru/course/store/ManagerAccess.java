package ru.course.store;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class ManagerAccess implements WebMvcConfigurer, HandlerInterceptor {
    private final byte[] credential;

    ManagerAccess(@Value("${MANAGER_TOKEN:}") String token) {
        credential = token.isBlank() ? null : ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)
                || !ManagerController.class.isAssignableFrom(method.getBeanType())) {
            return true;
        }
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session != null && Boolean.TRUE.equals(session.getAttribute(ManagerSession.ROLE))
                && ("GET".equals(request.getMethod()) || "1".equals(request.getHeader("X-Office-Request")))) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (credential != null && header != null
                && MessageDigest.isEqual(credential, header.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setStatus(401);
        return false;
    }
}
