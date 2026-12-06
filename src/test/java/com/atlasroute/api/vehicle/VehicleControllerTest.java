package com.atlasroute.api.vehicle;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
@WebMvcTest(controllers = VehicleController.class)
class VehicleControllerTest {

    private static final String VEHICLES = "/api/v1/vehicles";
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehicleService vehicleService;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUpClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void shouldReturn201WithLocationAndNormalizedPlate() throws Exception {
        // Arrange
        when(vehicleService.create(any())).thenReturn(response(7L, "ABC1D23", true));
        var body = """
                {"plate": " abc-1d23 ", "weightCapacityKg": 1500.5, "volumeCapacityM3": 12.345}
                """;

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/vehicles/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.plate").value("ABC1D23"))
                .andExpect(jsonPath("$.active").value(true));
        var captor = ArgumentCaptor.forClass(VehicleRequest.class);
        verify(vehicleService).create(captor.capture());
        assertThat(captor.getValue().plate()).isEqualTo("ABC1D23");
        assertThat(captor.getValue().weightCapacityKg()).isEqualByComparingTo("1500.5");
    }

    @Test
    void shouldReturn400WithEveryInvalidField() throws Exception {
        // Arrange
        var body = """
                {"plate": "AB-12", "weightCapacityKg": 0, "volumeCapacityM3": 1.2345}
                """;

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors", hasSize(3)))
                .andExpect(jsonPath("$.errors[*].field",
                        containsInAnyOrder("plate", "weightCapacityKg", "volumeCapacityM3")));
        verifyNoInteractions(vehicleService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\u0131BC1234", "\\u00dfB1234", "A-BC1234", "ABC1234-"})
    void shouldReturn400WhenPlateIsNotAsciiPlateFormat(String plate) throws Exception {
        // Arrange
        var body = """
                {"plate": "%s", "weightCapacityKg": 1000, "volumeCapacityM3": 10}
                """.formatted(plate);

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("plate"));
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldReturn400WhenFieldsAreMissing() throws Exception {
        // Arrange
        var body = "{}";

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(3)));
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldReturn400WhenCapacityHasTooManyDigits() throws Exception {
        // Arrange
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": 123456789, "volumeCapacityM3": 1}
                """;

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("weightCapacityKg"));
    }

    @Test
    void shouldReturn409WhenPlateIsTaken() throws Exception {
        // Arrange
        when(vehicleService.create(any())).thenThrow(new ConflictException(VehicleService.PLATE_ALREADY_REGISTERED));
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": 1000, "volumeCapacityM3": 10}
                """;

        // Act
        var result = mockMvc.perform(post(VEHICLES).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Placa já cadastrada."));
    }

    @Test
    void shouldListWithPageSizeAndActiveFilter() throws Exception {
        // Arrange
        when(vehicleService.list(2, 5, true)).thenReturn(
                new PageImpl<>(List.of(response(1L, "ABC1234", true)), PageRequest.of(2, 5), 11));

        // Act
        var result = mockMvc.perform(get(VEHICLES).param("page", "2").param("size", "5").param("active", "true"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].plate").value("ABC1234"))
                .andExpect(jsonPath("$.page.totalElements").value(11));
    }

    @Test
    void shouldListAllWhenActiveIsAbsent() throws Exception {
        // Arrange
        when(vehicleService.list(0, 20, null)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        // Act
        var result = mockMvc.perform(get(VEHICLES));

        // Assert
        result.andExpect(status().isOk());
        verify(vehicleService).list(0, 20, null);
    }

    @Test
    void shouldReturn400WhenSizeIsAboveLimit() throws Exception {
        // Arrange
        var size = "101";

        // Act
        var result = mockMvc.perform(get(VEHICLES).param("size", size));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldReturn400InPortugueseWhenParameterHasWrongType() throws Exception {
        // Arrange
        var invalidActive = "talvez";

        // Act
        var badFilter = mockMvc.perform(get(VEHICLES).param("active", invalidActive));
        var badId = mockMvc.perform(get(VEHICLES + "/abc"));

        // Assert
        badFilter.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors[0].field").value("active"))
                .andExpect(jsonPath("$.errors[0].message").value("valor em formato inválido"))
                .andExpect(jsonPath("$.timestamp").exists());
        badId.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("id"));
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldReturnVehicleById() throws Exception {
        // Arrange
        when(vehicleService.findById(7L)).thenReturn(response(7L, "ABC1234", false));

        // Act
        var result = mockMvc.perform(get(VEHICLES + "/7"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.plate").value("ABC1234"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.weightCapacityKg").value(1000.00));
    }

    @Test
    void shouldReturn404WhenVehicleDoesNotExist() throws Exception {
        // Arrange
        when(vehicleService.findById(99L)).thenThrow(new ResourceNotFoundException("Veículo", 99L));

        // Act
        var result = mockMvc.perform(get(VEHICLES + "/99"));

        // Assert
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Veículo com id 99 não encontrado(a)."));
    }

    @Test
    void shouldUpdateVehicle() throws Exception {
        // Arrange
        when(vehicleService.update(eq(7L), any())).thenReturn(response(7L, "XYZ9A87", true));
        var body = """
                {"plate": "xyz9a87", "weightCapacityKg": 2000, "volumeCapacityM3": 20}
                """;

        // Act
        var result = mockMvc.perform(put(VEHICLES + "/7").contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.plate").value("XYZ9A87"));
    }

    @Test
    void shouldReturn204WhenDeactivating() throws Exception {
        // Arrange
        var route = VEHICLES + "/7";

        // Act
        var result = mockMvc.perform(delete(route));

        // Assert
        result.andExpect(status().isNoContent());
        verify(vehicleService).deactivate(7L);
    }

    @Test
    void shouldReturn404WhenDeactivatingMissingVehicle() throws Exception {
        // Arrange
        doThrow(new ResourceNotFoundException("Veículo", 99L)).when(vehicleService).deactivate(99L);

        // Act
        var result = mockMvc.perform(delete(VEHICLES + "/99"));

        // Assert
        result.andExpect(status().isNotFound());
    }

    @Test
    void shouldActivateVehicle() throws Exception {
        // Arrange
        when(vehicleService.activate(7L)).thenReturn(response(7L, "ABC1234", true));

        // Act
        var result = mockMvc.perform(post(VEHICLES + "/7/activate"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    private static VehicleResponse response(Long id, String plate, boolean active) {
        return new VehicleResponse(id, plate, new BigDecimal("1000.00"), new BigDecimal("10.000"), active, NOW, NOW);
    }
}
