package com.atlasroute.api.driver;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = DriverController.class)
class DriverControllerTest {

    private static final String DRIVERS = "/api/v1/drivers";
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverService driverService;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUpClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void shouldReturn201WithLocationAndTrimmedFields() throws Exception {
        // Arrange
        when(driverService.create(any())).thenReturn(response(9L, true));
        var body = """
                {"userId": 4, "name": "  Ana Souza ", "licenseNumber": " 12345678901 "}
                """;

        // Act
        var result = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/drivers/9"))
                .andExpect(jsonPath("$.userId").value(4))
                .andExpect(jsonPath("$.email").value("ana@atlasroute.com"));
        var captor = ArgumentCaptor.forClass(DriverRequest.class);
        verify(driverService).create(captor.capture());
        assertThat(captor.getValue().name()).isEqualTo("Ana Souza");
        assertThat(captor.getValue().licenseNumber()).isEqualTo("12345678901");
    }

    @Test
    void shouldReturn400WithEveryInvalidField() throws Exception {
        // Arrange
        var body = """
                {"userId": 0, "name": "   ", "licenseNumber": "123"}
                """;

        // Act
        var result = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(3)))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("userId", "name", "licenseNumber")));
        verifyNoInteractions(driverService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"123.456.789-01", "1234567890a", "\\uff112345678901", "123456789012"})
    void shouldReturn400WhenLicenseIsNotElevenAsciiDigits(String license) throws Exception {
        // Arrange
        var body = """
                {"userId": 4, "name": "Ana", "licenseNumber": "%s"}
                """.formatted(license);

        // Act
        var result = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("licenseNumber"));
    }

    @Test
    void shouldReturn400WhenNameIsTooLong() throws Exception {
        // Arrange
        var body = """
                {"userId": 4, "name": "%s", "licenseNumber": "12345678901"}
                """.formatted("a".repeat(121));

        // Act
        var result = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void shouldReturn404And409FromService() throws Exception {
        // Arrange
        when(driverService.create(any()))
                .thenThrow(new ResourceNotFoundException("Usuário", 4L))
                .thenThrow(new ConflictException(DriverService.USER_IS_NOT_DRIVER));
        var body = """
                {"userId": 4, "name": "Ana", "licenseNumber": "12345678901"}
                """;

        // Act
        var notFound = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));
        var conflict = mockMvc.perform(post(DRIVERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        notFound.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Usuário com id 4 não encontrado(a)."));
        conflict.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DriverService.USER_IS_NOT_DRIVER));
    }

    @Test
    void shouldReturnOwnProfileFromTokenSubject() throws Exception {
        // Arrange
        when(driverService.findByUserId(4L)).thenReturn(response(9L, true));

        // Act
        var result = mockMvc.perform(get(DRIVERS + "/me").principal(authenticatedAs("4")));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(9));
        verify(driverService).findByUserId(4L);
    }

    @Test
    void shouldReturn404WhenUserHasNoDriverProfile() throws Exception {
        // Arrange
        when(driverService.findByUserId(5L))
                .thenThrow(new ResourceNotFoundException(DriverService.NO_DRIVER_PROFILE));

        // Act
        var result = mockMvc.perform(get(DRIVERS + "/me").principal(authenticatedAs("5")));

        // Assert
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(DriverService.NO_DRIVER_PROFILE));
    }

    @Test
    void shouldListWithPageSizeAndActiveFilter() throws Exception {
        // Arrange
        when(driverService.list(1, 5, false)).thenReturn(
                new PageImpl<>(List.of(response(9L, false)), PageRequest.of(1, 5), 6));

        // Act
        var result = mockMvc.perform(get(DRIVERS).param("page", "1").param("size", "5").param("active", "false"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].active").value(false))
                .andExpect(jsonPath("$.page.totalElements").value(6));
    }

    @Test
    void shouldReturn400WhenPageParametersAreInvalid() throws Exception {
        // Arrange
        var size = "0";

        // Act
        var badSize = mockMvc.perform(get(DRIVERS).param("size", size));
        var badActive = mockMvc.perform(get(DRIVERS).param("active", "talvez"));
        var badId = mockMvc.perform(get(DRIVERS + "/abc"));

        // Assert
        badSize.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("size"));
        badActive.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("active"));
        badId.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("id"));
        verifyNoInteractions(driverService);
    }

    @Test
    void shouldReturnDriverById() throws Exception {
        // Arrange
        when(driverService.findById(9L)).thenReturn(response(9L, true));

        // Act
        var result = mockMvc.perform(get(DRIVERS + "/9"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.licenseNumber").value("12345678901"));
    }

    @Test
    void shouldUpdateWithoutChangingUser() throws Exception {
        // Arrange
        when(driverService.update(eq(9L), any())).thenReturn(response(9L, true));
        var body = """
                {"userId": 999, "name": "Ana Lima", "licenseNumber": "98765432100"}
                """;

        // Act
        var result = mockMvc.perform(put(DRIVERS + "/9").contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isOk());
        var captor = ArgumentCaptor.forClass(DriverUpdateRequest.class);
        verify(driverService).update(eq(9L), captor.capture());
        assertThat(captor.getValue().name()).isEqualTo("Ana Lima");
        assertThat(captor.getValue().licenseNumber()).isEqualTo("98765432100");
    }

    @Test
    void shouldDeactivateAndActivate() throws Exception {
        // Arrange
        when(driverService.activate(9L)).thenReturn(response(9L, true));

        // Act
        var deactivate = mockMvc.perform(delete(DRIVERS + "/9"));
        var activate = mockMvc.perform(post(DRIVERS + "/9/activate"));

        // Assert
        deactivate.andExpect(status().isNoContent());
        verify(driverService).deactivate(9L);
        activate.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // Sem os filtros, o @AuthenticationPrincipal lê direto do SecurityContextHolder.
    private static JwtAuthenticationToken authenticatedAs(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(subject).build();
        var authentication = new JwtAuthenticationToken(jwt);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return authentication;
    }

    private static DriverResponse response(Long id, boolean active) {
        return new DriverResponse(id, 4L, "ana@atlasroute.com", "Ana Souza", "12345678901", active, NOW, NOW);
    }
}
