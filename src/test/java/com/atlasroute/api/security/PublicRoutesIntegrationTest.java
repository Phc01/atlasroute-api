package com.atlasroute.api.security;

import com.atlasroute.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Rotas de infraestrutura com a configuração padrão (sem o perfil dev), como em produção. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PublicRoutesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldNotExposeSwaggerOutsideDevProfile() throws Exception {
        // Arrange
        var docs = "/v3/api-docs";
        var ui = "/swagger-ui/index.html";

        // Act
        var docsResult = mockMvc.perform(get(docs));
        var uiResult = mockMvc.perform(get(ui));

        // Assert: desligado, não só protegido
        docsResult.andExpect(status().isNotFound());
        uiResult.andExpect(status().isNotFound());
    }

    @Test
    void shouldExposeHealthWithoutToken() throws Exception {
        // Arrange
        var health = "/actuator/health";

        // Act
        var result = mockMvc.perform(get(health));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void shouldProtectActuatorEndpointsOtherThanHealth() throws Exception {
        // Arrange
        var info = "/actuator/info";

        // Act
        var result = mockMvc.perform(get(info));

        // Assert
        result.andExpect(status().isUnauthorized());
    }
}
