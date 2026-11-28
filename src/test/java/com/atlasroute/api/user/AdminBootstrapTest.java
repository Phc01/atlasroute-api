package com.atlasroute.api.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AdminBootstrapTest {

    private static final Instant NOW = Instant.parse("2026-11-28T19:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void shouldCreateAdminWhenNoneExists(CapturedOutput output) {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(" Pedro ", " Admin@AtlasRoute.com ", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmail("admin@atlasroute.com")).thenReturn(false);
        when(passwordEncoder.encode("senha-admin-123")).thenReturn("hash-bcrypt");

        // Act
        bootstrap.ensureAdminExists();

        // Assert
        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        var admin = captor.getValue();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getEmail()).isEqualTo("admin@atlasroute.com");
        assertThat(admin.getName()).isEqualTo("Pedro");
        assertThat(admin.getPasswordHash()).isEqualTo("hash-bcrypt");
        assertThat(admin.getCreatedAt()).isEqualTo(NOW);
        assertThat(output).contains("ADMIN inicial criado").doesNotContain("senha-admin-123");
    }

    @Test
    void shouldUseDefaultNameWhenNameIsBlank() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties("", "admin@atlasroute.com", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmail("admin@atlasroute.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hash");

        // Act
        bootstrap.ensureAdminExists();

        // Assert
        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Administrador");
    }

    @Test
    void shouldDoNothingWhenAdminAlreadyExists() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, null, null));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);

        // Act
        bootstrap.ensureAdminExists();

        // Assert
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void shouldFailWhenNoAdminAndCredentialsAreMissing() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, "", ""));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_EMAIL e ADMIN_PASSWORD");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldFailWithoutPromotingWhenEmailBelongsToAnotherUser(CapturedOutput output) {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, "pedro@atlasroute.com", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmail("pedro@atlasroute.com")).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("já pertence a um usuário que não é ADMIN")
                .message().doesNotContain("senha-admin-123");
        verify(userRepository, never()).saveAndFlush(any());
        assertThat(output).doesNotContain("senha-admin-123");
    }

    @Test
    void shouldAcceptAdminCreatedByAnotherInstanceBetweenTheChecks() {
        // Arrange: outra instância cria o ADMIN entre a primeira checagem e a do e-mail
        var bootstrap = bootstrap(new AdminProperties(null, "admin@atlasroute.com", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false, true);
        when(userRepository.existsByEmail("admin@atlasroute.com")).thenReturn(true);

        // Act
        bootstrap.ensureAdminExists();

        // Assert
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void shouldFailWhenEmailExceeds255CharactersAfterNormalization() {
        // Arrange
        var email = "İ".repeat(64) + "@" + "a".repeat(60) + "." + "b".repeat(60) + "." + "c".repeat(60) + ".com";
        var bootstrap = bootstrap(new AdminProperties(null, email, "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_EMAIL deve ter no máximo 255");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldFailWhenEmailIsSetButPasswordIsMissing() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, "admin@atlasroute.com", null));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_PASSWORD");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldMaskPasswordInPropertiesToString() {
        // Arrange
        var properties = new AdminProperties("Admin", "admin@atlasroute.com", "senha-admin-123");

        // Act
        var text = properties.toString();

        // Assert
        assertThat(text).contains("admin@atlasroute.com", "password=***").doesNotContain("senha-admin-123");
    }

    @Test
    void shouldFailWhenPasswordIsTooShortOrTooLong() {
        // Arrange
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        var tooShort = bootstrap(new AdminProperties(null, "admin@atlasroute.com", "curta"));
        var tooLong = bootstrap(new AdminProperties(null, "admin@atlasroute.com", "ç".repeat(40)));

        // Act + Assert
        assertThatThrownBy(tooShort::ensureAdminExists).hasMessageContaining("ADMIN_PASSWORD");
        assertThatThrownBy(tooLong::ensureAdminExists).hasMessageContaining("ADMIN_PASSWORD");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldFailWhenEmailOrNameIsInvalid() {
        // Arrange
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        var invalidEmail = bootstrap(new AdminProperties(null, "nao-e-email", "senha-admin-123"));
        var longName = bootstrap(new AdminProperties("a".repeat(121), "admin@atlasroute.com", "senha-admin-123"));

        // Act + Assert
        assertThatThrownBy(invalidEmail::ensureAdminExists).hasMessageContaining("ADMIN_EMAIL");
        assertThatThrownBy(longName::ensureAdminExists).hasMessageContaining("ADMIN_NAME");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldAcceptAdminCreatedConcurrentlyByAnotherInstance() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, "admin@atlasroute.com", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false, true);
        when(userRepository.existsByEmail("admin@atlasroute.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_users_email"));

        // Act + Assert
        bootstrap.ensureAdminExists();
    }

    @Test
    void shouldRethrowIntegrityViolationWhenNoAdminWasCreated() {
        // Arrange
        var bootstrap = bootstrap(new AdminProperties(null, "admin@atlasroute.com", "senha-admin-123"));
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false, false);
        when(userRepository.existsByEmail("admin@atlasroute.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        var violation = new DataIntegrityViolationException("uk_users_email");
        when(userRepository.saveAndFlush(any())).thenThrow(violation);

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists).isSameAs(violation);
    }

    private AdminBootstrap bootstrap(AdminProperties properties) {
        return new AdminBootstrap(userRepository, passwordEncoder, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
