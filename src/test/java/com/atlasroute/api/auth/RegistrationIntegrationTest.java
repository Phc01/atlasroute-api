package com.atlasroute.api.auth;

import com.atlasroute.api.user.UserResponse;
import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cadastro de ponta a ponta: HTTP → service → BCrypt → PostgreSQL real (Testcontainers).
 * Sem @Transactional no teste: o service não abre transação própria e cada thread precisa
 * ver o que as outras gravaram, então a limpeza é manual no @AfterEach.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void shouldReturn400WhenEmailExceeds255CharactersOnlyAfterLowercase() throws Exception {
        // Arrange
        var local = "İ".repeat(64);
        var domain = "a".repeat(60) + "." + "b".repeat(60) + "." + "c".repeat(60) + ".com";
        var email = local + "@" + domain;
        var body = """
                {"name": "Pedro", "email": "%s", "password": "senha-forte-123"}
                """.formatted(email);

        // Act
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        // Assert
        assertThat(email.length()).isLessThanOrEqualTo(255);
        assertThat(email.toLowerCase(java.util.Locale.ROOT).length()).isGreaterThan(255);
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));
        assertThat(userRepository.count()).isZero();
    }

    @Test
    void shouldStripUnicodeSpacesAroundEmailBeforeSaving() throws Exception {
        // Arrange
        var body = """
                {"name": "Ana", "email": "\\u3000Ana@AtlasRoute.com\\u2003", "password": "senha-forte-123"}
                """;

        // Act
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ana@atlasroute.com"));
        assertThat(userRepository.findByEmail("ana@atlasroute.com")).isPresent();
    }

    @Test
    void shouldRegisterEmailWithDottedCapitalIThatStillFitsAfterLowercase() throws Exception {
        // Arrange
        var email = "İana@atlasroute.com";
        var body = """
                {"name": "Ana", "email": "%s", "password": "senha-forte-123"}
                """.formatted(email);

        // Act
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        // Assert
        var expected = email.toLowerCase(java.util.Locale.ROOT);
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(expected));
        assertThat(userRepository.findByEmail(expected)).isPresent();
    }

    @Test
    void shouldRegisterAndStoreBcryptHashInDatabase() throws Exception {
        // Arrange
        var body = """
                {"name": "Pedro", "email": " Pedro@AtlasRoute.com ", "password": "senha-forte-123"}
                """;

        // Act
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("pedro@atlasroute.com"))
                .andExpect(jsonPath("$.role").value("DRIVER"));
        var saved = userRepository.findByEmail("pedro@atlasroute.com").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2a$10$").isNotEqualTo("senha-forte-123");
        assertThat(saved.getRole()).isEqualTo(Role.DRIVER);
    }

    @Test
    void shouldAcceptOnlyOneOfConcurrentRegistrationsWithSameEmail() throws Exception {
        // Arrange: as threads esperam o mesmo sinal para chamar o service ao mesmo tempo
        int threads = 4;
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(threads);
        List<Future<UserResponse>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            var request = new RegisterRequest("Pedro " + i, "PEDRO@atlasroute.com", "senha-forte-123");
            Callable<UserResponse> task = () -> {
                start.await();
                return registrationService.register(request);
            };
            results.add(executor.submit(task));
        }

        // Act
        start.countDown();
        int succeeded = 0;
        int conflicts = 0;
        for (Future<UserResponse> future : results) {
            try {
                future.get();
                succeeded++;
            } catch (ExecutionException ex) {
                assertThat(ex.getCause()).isInstanceOf(ConflictException.class);
                conflicts++;
            }
        }
        executor.shutdown();

        // Assert: exatamente um cadastro; os outros recebem 409, nunca 500
        assertThat(succeeded).isEqualTo(1);
        assertThat(conflicts).isEqualTo(threads - 1);
        assertThat(userRepository.count()).isEqualTo(1);
    }
}
