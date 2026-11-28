package com.atlasroute.api.security;

import com.atlasroute.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** No perfil dev o Swagger fica ligado e abre sem token, com o botão "Authorize". */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class SwaggerDevProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldExposeOpenApiWithBearerSchemeInDevProfile() throws Exception {
        // Arrange
        var docs = "/v3/api-docs";

        // Act
        var result = mockMvc.perform(get(docs));

        // Assert: o botão "Authorize" do Swagger vem deste esquema
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    void shouldDocumentPublicOperationsWithoutSecurityRequirement() throws Exception {
        // Arrange
        var docs = "/v3/api-docs";

        // Act
        var result = mockMvc.perform(get(docs));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/status'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/users/me'].get.security").doesNotExist());
    }

    @Test
    void shouldServeSwaggerUiInDevProfile() throws Exception {
        // Arrange
        var ui = "/swagger-ui/index.html";

        // Act
        var result = mockMvc.perform(get(ui));

        // Assert
        result.andExpect(status().isOk()).andExpect(content().string(containsString("Swagger UI")));
    }
}
