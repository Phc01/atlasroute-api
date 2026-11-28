package com.atlasroute.api.user;

import com.atlasroute.api.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "atlasroute.admin.name=Admin Inicial",
        "atlasroute.admin.email=Bootstrap.Admin@AtlasRoute.test",
        "atlasroute.admin.password=senha-do-admin-123"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminBootstrapIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    @AfterEach
    void restoreStartupAdmin() {
        userRepository.deleteAllInBatch();
        adminBootstrap.ensureAdminExists();
    }

    @Test
    void shouldCreateAdminOnStartupThatCanLoginAndListUsers() throws Exception {
        // Arrange
        var body = """
                {"email": "bootstrap.admin@atlasroute.test", "password": "senha-do-admin-123"}
                """;

        // Act
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = JsonPath.<String>read(login, "$.accessToken");
        var result = mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("bootstrap.admin@atlasroute.test"))
                .andExpect(jsonPath("$.content[0].name").value("Admin Inicial"))
                .andExpect(jsonPath("$.content[0].role").value("ADMIN"));
        var hash = jdbcTemplate.queryForObject(
                "select password_hash from users where email = 'bootstrap.admin@atlasroute.test'", String.class);
        assertThat(hash).startsWith("$2").doesNotContain("senha-do-admin-123");
    }

    @Test
    void shouldReturn400InsteadOf500WhenPageOffsetOverflows() throws Exception {
        // Arrange
        var body = """
                {"email": "bootstrap.admin@atlasroute.test", "password": "senha-do-admin-123"}
                """;
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = JsonPath.<String>read(login, "$.accessToken");

        // Act
        var result = mockMvc.perform(get("/api/v1/users?page=2147483647&size=100")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        var firstInvalidPage = mockMvc.perform(get("/api/v1/users?page=21474836&size=100")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        var lastValidPage = mockMvc.perform(get("/api/v1/users?page=21474835&size=100")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // Assert
        result.andExpect(status().isBadRequest());
        firstInvalidPage.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors[0].field").value("page"))
                .andExpect(jsonPath("$.errors[0].message").value("deve ser no máximo 21474835"));
        lastValidPage.andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void shouldNotCreateAnotherAdminWhenRunningAgain() {
        // Arrange
        var before = adminCount();

        // Act
        adminBootstrap.ensureAdminExists();

        // Assert
        assertThat(before).isEqualTo(1);
        assertThat(adminCount()).isEqualTo(1);
    }

    @Test
    void shouldRefuseToStartWhenEmailBelongsToExistingDriver() {
        // Arrange: sem ADMIN no banco e o e-mail configurado já é de um DRIVER, com outra caixa
        userRepository.deleteAllInBatch();
        userRepository.saveAndFlush(new User("Pedro", "pedro@atlasroute.test", "hash", Role.DRIVER, Instant.now()));
        var bootstrap = bootstrapWith(" PEDRO@AtlasRoute.test ");

        // Act + Assert
        assertThatThrownBy(bootstrap::ensureAdminExists)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("já pertence a um usuário que não é ADMIN");
        var role = jdbcTemplate.queryForObject(
                "select role from users where email = 'pedro@atlasroute.test'", String.class);
        assertThat(role).isEqualTo("DRIVER");
        assertThat(adminCount()).isZero();
    }

    @Test
    void shouldCreateOnlyOneAdminWhenInstancesStartConcurrently() throws Exception {
        // Arrange: banco sem ADMIN e quatro "instâncias" subindo ao mesmo tempo com o mesmo e-mail
        userRepository.deleteAllInBatch();
        int instances = 4;
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(instances);
        List<Future<?>> results = new ArrayList<>();
        for (int i = 0; i < instances; i++) {
            var bootstrap = bootstrapWith("concorrente@atlasroute.test");
            results.add(executor.submit(() -> {
                start.await();
                bootstrap.ensureAdminExists();
                return null;
            }));
        }

        // Act
        start.countDown();
        for (Future<?> result : results) {
            result.get();
        }
        executor.shutdown();

        // Assert: nenhuma instância falha e só existe um ADMIN
        assertThat(adminCount()).isEqualTo(1);
    }

    private AdminBootstrap bootstrapWith(String email) {
        var properties = new AdminProperties(null, email, "senha-do-admin-123");
        return new AdminBootstrap(userRepository, passwordEncoder, properties, clock);
    }

    private int adminCount() {
        return jdbcTemplate.queryForObject("select count(*) from users where role = 'ADMIN'", Integer.class);
    }
}
