package com.atlasroute.api.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

@Component
public class AdminBootstrap implements ApplicationRunner {

    static final String DEFAULT_NAME = "Administrador";
    static final int MIN_PASSWORD_LENGTH = 8;
    static final int MAX_PASSWORD_BYTES = 72;
    static final int MAX_NAME_LENGTH = 120;
    static final int MAX_EMAIL_LENGTH = 255;

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties properties;
    private final Clock clock;

    public AdminBootstrap(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          AdminProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureAdminExists();
    }

    void ensureAdminExists() {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }

        String name = name();
        String email = requireEmail();
        String password = requirePassword();
        if (userRepository.existsByEmail(email)) {
            if (userRepository.existsByRole(Role.ADMIN)) {
                log.info("ADMIN inicial já foi criado por outra instância.");
                return;
            }
            throw new IllegalStateException("Não há ADMIN e o e-mail de ADMIN_EMAIL (" + email
                    + ") já pertence a um usuário que não é ADMIN. Use outro e-mail ou promova esse usuário no banco.");
        }

        User admin = new User(name, email, passwordEncoder.encode(password), Role.ADMIN, Instant.now(clock));
        try {
            userRepository.saveAndFlush(admin);
        } catch (DataIntegrityViolationException ex) {
            if (userRepository.existsByRole(Role.ADMIN)) {
                log.info("ADMIN inicial já foi criado por outra instância.");
                return;
            }
            throw ex;
        }
        log.info("ADMIN inicial criado com o e-mail {}.", admin.getEmail());
    }

    private String name() {
        String name = properties.name();
        if (name == null || name.isBlank()) {
            return DEFAULT_NAME;
        }
        String stripped = name.strip();
        if (stripped.length() > MAX_NAME_LENGTH) {
            throw new IllegalStateException("ADMIN_NAME deve ter no máximo " + MAX_NAME_LENGTH + " caracteres.");
        }
        return stripped;
    }

    private String requireEmail() {
        String email = properties.email();
        if (email == null || email.isBlank()) {
            throw new IllegalStateException(
                    "Não há usuário ADMIN. Defina ADMIN_EMAIL e ADMIN_PASSWORD para criar o ADMIN inicial.");
        }
        String normalized = User.normalizeEmail(email);
        if (!normalized.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalStateException("ADMIN_EMAIL não é um e-mail válido.");
        }
        if (normalized.length() > MAX_EMAIL_LENGTH) {
            throw new IllegalStateException(
                    "ADMIN_EMAIL deve ter no máximo " + MAX_EMAIL_LENGTH + " caracteres depois de normalizado.");
        }
        return normalized;
    }

    private String requirePassword() {
        String password = properties.password();
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Não há usuário ADMIN. Defina ADMIN_EMAIL e ADMIN_PASSWORD para criar o ADMIN inicial.");
        }
        if (password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalStateException("ADMIN_PASSWORD deve ter no mínimo " + MIN_PASSWORD_LENGTH
                    + " caracteres e no máximo " + MAX_PASSWORD_BYTES + " bytes.");
        }
        return password;
    }
}
