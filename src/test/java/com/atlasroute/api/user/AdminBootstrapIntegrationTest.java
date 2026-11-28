package com.atlasroute.api.user;

import com.atlasroute.api.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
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
    void shouldNotCreateAnotherAdminWhenRunningAgain() {
        // Arrange
        var before = jdbcTemplate.queryForObject("select count(*) from users where role = 'ADMIN'", Integer.class);

        // Act
        adminBootstrap.ensureAdminExists();

        // Assert
        var after = jdbcTemplate.queryForObject("select count(*) from users where role = 'ADMIN'", Integer.class);
        assertThat(before).isEqualTo(1);
        assertThat(after).isEqualTo(1);
    }
}
