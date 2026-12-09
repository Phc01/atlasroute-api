package com.atlasroute.api.customer;

import com.atlasroute.api.error.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
@WebMvcTest(controllers = CustomerController.class)
class CustomerControllerTest {

    private static final String CUSTOMERS = "/api/v1/customers";
    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUpClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void shouldReturn201WithLocationAndTrimmedFields() throws Exception {
        // Arrange
        when(customerService.create(any())).thenReturn(response(4L, true));
        var body = """
                {"name": "  Mercado Central ", "address": " Rua A, 100 ", "latitude": -23.550520, "longitude": -46.633308}
                """;

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/customers/4"))
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.latitude").value(-23.550520));
        var captor = ArgumentCaptor.forClass(CustomerRequest.class);
        verify(customerService).create(captor.capture());
        assertThat(captor.getValue().name()).isEqualTo("Mercado Central");
        assertThat(captor.getValue().address()).isEqualTo("Rua A, 100");
        assertThat(captor.getValue().latitude()).isEqualByComparingTo("-23.550520");
    }

    @Test
    void shouldReturn400WithEveryInvalidField() throws Exception {
        // Arrange
        var body = """
                {"name": "   ", "address": "", "latitude": 91, "longitude": -181}
                """;

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.errors", hasSize(4)))
                .andExpect(jsonPath("$.errors[*].field",
                        containsInAnyOrder("name", "address", "latitude", "longitude")));
        verifyNoInteractions(customerService);
    }

    @Test
    void shouldReturn400WhenFieldsAreMissing() throws Exception {
        // Arrange
        var body = "{}";

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors", hasSize(4)));
        verifyNoInteractions(customerService);
    }

    @ParameterizedTest
    @CsvSource({"90.000001, 0, latitude", "-90.1, 0, latitude", "0, 180.5, longitude", "0, -180.000001, longitude",
            "-23.5505201, 0, latitude", "0, -46.6333081, longitude",
            "100, 0, latitude", "-100, 0, latitude", "0, 1000, longitude", "0, -1000, longitude", "1e3, 0, latitude"})
    void shouldReturn400WhenCoordinateIsOutOfRangeOrTooPrecise(String latitude, String longitude, String field)
            throws Exception {
        // Arrange
        var body = """
                {"name": "Cliente", "address": "Rua A", "latitude": %s, "longitude": %s}
                """.formatted(latitude, longitude);

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verifyNoInteractions(customerService);
    }

    @ParameterizedTest
    @CsvSource({"90, 180", "-90, -180", "0, 0"})
    void shouldAcceptCoordinateLimits(String latitude, String longitude) throws Exception {
        // Arrange
        when(customerService.create(any())).thenReturn(response(4L, true));
        var body = """
                {"name": "Cliente", "address": "Rua A", "latitude": %s, "longitude": %s}
                """.formatted(latitude, longitude);

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated());
    }

    @Test
    void shouldReturn400WhenNameOrAddressIsTooLong() throws Exception {
        // Arrange
        var body = """
                {"name": "%s", "address": "%s", "latitude": 0, "longitude": 0}
                """.formatted("a".repeat(121), "b".repeat(256));

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "address")));
    }

    @Test
    void shouldReturn400WhenCoordinateIsNotANumber() throws Exception {
        // Arrange
        var body = """
                {"name": "Cliente", "address": "Rua A", "latitude": "norte", "longitude": 0}
                """;

        // Act
        var result = mockMvc.perform(post(CUSTOMERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest());
        verifyNoInteractions(customerService);
    }

    @Test
    void shouldListWithPageSizeAndActiveFilter() throws Exception {
        // Arrange
        when(customerService.list(2, 5, true)).thenReturn(
                new PageImpl<>(List.of(response(1L, true)), PageRequest.of(2, 5), 11));

        // Act
        var result = mockMvc.perform(get(CUSTOMERS).param("page", "2").param("size", "5").param("active", "true"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Mercado Central"))
                .andExpect(jsonPath("$.page.totalElements").value(11));
    }

    @Test
    void shouldReturn400WhenPageParametersAreInvalid() throws Exception {
        // Arrange
        var size = "101";

        // Act
        var badSize = mockMvc.perform(get(CUSTOMERS).param("size", size));
        var badActive = mockMvc.perform(get(CUSTOMERS).param("active", "talvez"));
        var badId = mockMvc.perform(get(CUSTOMERS + "/abc"));

        // Assert
        badSize.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("size"));
        badActive.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("active"));
        badId.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("id"));
        verifyNoInteractions(customerService);
    }

    @Test
    void shouldReturnCustomerByIdAnd404WhenMissing() throws Exception {
        // Arrange
        when(customerService.findById(4L)).thenReturn(response(4L, false));
        when(customerService.findById(99L)).thenThrow(new ResourceNotFoundException("Cliente", 99L));

        // Act
        var found = mockMvc.perform(get(CUSTOMERS + "/4"));
        var missing = mockMvc.perform(get(CUSTOMERS + "/99"));

        // Assert
        found.andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value("Rua A, 100"))
                .andExpect(jsonPath("$.active").value(false));
        missing.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Cliente com id 99 não encontrado(a)."));
    }

    @Test
    void shouldUpdateCustomer() throws Exception {
        // Arrange
        when(customerService.update(eq(4L), any())).thenReturn(response(4L, true));
        var body = """
                {"name": "Mercado Central", "address": "Rua A, 100", "latitude": -23.5, "longitude": -46.6}
                """;

        // Act
        var result = mockMvc.perform(put(CUSTOMERS + "/4").contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isOk());
        verify(customerService).update(eq(4L), any());
    }

    @Test
    void shouldDeactivateActivateAndReturn404WhenMissing() throws Exception {
        // Arrange
        when(customerService.activate(4L)).thenReturn(response(4L, true));
        doThrow(new ResourceNotFoundException("Cliente", 99L)).when(customerService).deactivate(99L);

        // Act
        var deactivate = mockMvc.perform(delete(CUSTOMERS + "/4"));
        var activate = mockMvc.perform(post(CUSTOMERS + "/4/activate"));
        var missing = mockMvc.perform(delete(CUSTOMERS + "/99"));

        // Assert
        deactivate.andExpect(status().isNoContent());
        verify(customerService).deactivate(4L);
        activate.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        missing.andExpect(status().isNotFound());
    }

    private static CustomerResponse response(Long id, boolean active) {
        return new CustomerResponse(id, "Mercado Central", "Rua A, 100", new BigDecimal("-23.550520"),
                new BigDecimal("-46.633308"), active, NOW, NOW);
    }
}
