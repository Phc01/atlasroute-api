package com.atlasroute.api.auth;

import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fluxo completo de autenticação, de ponta a ponta, como um cliente faria: tudo por HTTP,
 * com filtro de segurança, BCrypt, JWT e PostgreSQL reais (Testcontainers).
 *
 * <p>A única exceção é promover um usuário a ADMIN: a API não tem essa operação (todo cadastro
 * nasce DRIVER), então o teste altera {@code users.role} direto no banco, como seria feito hoje.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "senha-forte-123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * Limpa antes e depois: as outras classes de integração com a mesma configuração usam o
     * mesmo banco (o Spring reaproveita o contexto), e este teste conta usuários.
     */
    @BeforeEach
    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void shouldRegisterLoginAndAccessProtectedRoute() throws Exception {
        // Arrange
        var registered = register("Pedro", "pedro@atlasroute.com");
        var userId = ((Number) JsonPath.read(registered, "$.id")).longValue();

        // Act
        var token = login("pedro@atlasroute.com");
        var me = mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // Assert
        me.andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value("pedro@atlasroute.com"))
                .andExpect(jsonPath("$.role").value("DRIVER"))
                .andExpect(jsonPath("$.password").doesNotExist());
        var hash = jdbcTemplate.queryForObject("select password_hash from users where id = ?", String.class, userId);
        assertThat(hash).startsWith("$2a$10$").doesNotContain(PASSWORD);
    }

    @Test
    void shouldReturn401OnProtectedRouteWithoutToken() throws Exception {
        // Arrange
        register("Pedro", "pedro@atlasroute.com");

        // Act
        var result = mockMvc.perform(get("/api/v1/users/me"));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Não autorizado"));
    }

    @Test
    void shouldReturn403WhenDriverCallsAdminRoute() throws Exception {
        // Arrange
        register("Pedro", "pedro@atlasroute.com");
        var driverToken = login("pedro@atlasroute.com");

        // Act
        var result = listUsers(driverToken);

        // Assert
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }

    @Test
    void shouldGrantAdminRouteOnlyAfterNewLoginWhenUserIsPromoted() throws Exception {
        // Arrange
        register("Ana", "ana@atlasroute.com");
        register("Pedro", "pedro@atlasroute.com");
        var tokenBeforePromotion = login("ana@atlasroute.com");
        jdbcTemplate.update("update users set role = 'ADMIN' where email = ?", "ana@atlasroute.com");

        // Act
        var withOldToken = listUsers(tokenBeforePromotion);
        var withNewToken = listUsers(login("ana@atlasroute.com"));

        // Assert: o perfil vai dentro do token, então só um login novo traz o ADMIN
        withOldToken.andExpect(status().isForbidden());
        withNewToken.andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].email").value("ana@atlasroute.com"))
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    private String register(String name, String email) throws Exception {
        var body = """
                {"name": "%s", "email": "%s", "password": "%s"}
                """.formatted(name, email, PASSWORD);
        return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String login(String email) throws Exception {
        var body = """
                {"email": "%s", "password": "%s"}
                """.formatted(email, PASSWORD);
        var json = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions listUsers(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
