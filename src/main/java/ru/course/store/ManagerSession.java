package ru.course.store;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/manager/session")
class ManagerSession {
    static final String ROLE = "office.manager";
    private final String password;

    ManagerSession(@Value("${MANAGER_PASSWORD:}") String password) {
        this.password = password;
    }

    record Login(String password) {}

    @PostMapping(consumes = "application/json", headers = "X-Office-Request=1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void login(@RequestBody Login input, HttpServletRequest request) {
        if (password.isBlank() || input.password() == null || !MessageDigest.isEqual(
                password.getBytes(StandardCharsets.UTF_8), input.password().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Проверьте пароль");
        }
        var session = request.getSession();
        request.changeSessionId();
        session.setAttribute(ROLE, true);
        session.setMaxInactiveInterval(1800);
    }

    @DeleteMapping(headers = "X-Office-Request=1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}
