package com.atlasroute.api.order;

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
@WebMvcTest(controllers = OrderController.class)
class OrderControllerTest {

    private static final String ORDERS = "/api/v1/orders";
    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUpClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void shouldReturn201WithLocationAndNormalizedNotes() throws Exception {
        // Arrange
        when(orderService.create(any())).thenReturn(response(9L, OrderStatus.PENDING));
        var body = """
                {"customerId": 4, "weightKg": 150.50, "volumeM3": 2.000, "notes": "\\u00a0Entregar\\u00a0 após 14h "}
                """;

        // Act
        var result = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/orders/9"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.customerName").value("Mercado"));
        var captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderService).create(captor.capture());
        assertThat(captor.getValue().notes()).isEqualTo("Entregar após 14h");
        assertThat(captor.getValue().weightKg()).isEqualByComparingTo("150.5");
    }

    @Test
    void shouldTreatBlankNotesAsAbsent() throws Exception {
        // Arrange
        when(orderService.create(any())).thenReturn(response(9L, OrderStatus.PENDING));
        var body = """
                {"customerId": 4, "weightKg": 1, "volumeM3": 1, "notes": "  \\u200b "}
                """;

        // Act
        var result = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated());
        var captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderService).create(captor.capture());
        assertThat(captor.getValue().notes()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"🚚", "!!", "***"})
    void shouldAcceptNotesWithoutLettersBecauseItIsFreeText(String notes) throws Exception {
        // Arrange
        when(orderService.create(any())).thenReturn(response(9L, OrderStatus.PENDING));
        var body = """
                {"customerId": 4, "weightKg": 1, "volumeM3": 1, "notes": "%s"}
                """.formatted(notes);

        // Act
        var result = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated());
    }

    @Test
    void shouldReturn400WithEveryInvalidField() throws Exception {
        // Arrange
        var body = """
                {"customerId": 0, "weightKg": 0, "volumeM3": 1.2345, "notes": "linha 1\\nlinha 2"}
                """;

        // Act
        var result = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(4)))
                .andExpect(jsonPath("$.errors[*].field",
                        containsInAnyOrder("customerId", "weightKg", "volumeM3", "notes")));
        verifyNoInteractions(orderService);
    }

    @Test
    void shouldReturn400WhenRequiredFieldsAreMissingOrNotesTooLong() throws Exception {
        // Arrange
        var missing = "{}";
        var longNotes = """
                {"customerId": 4, "weightKg": 1, "volumeM3": 1, "notes": "%s"}
                """.formatted("a".repeat(501));

        // Act
        var missingResult = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(missing));
        var longResult = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(longNotes));

        // Assert
        missingResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors", hasSize(3)));
        longResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("notes"));
        verifyNoInteractions(orderService);
    }

    @Test
    void shouldReturn404And409FromService() throws Exception {
        // Arrange
        when(orderService.create(any()))
                .thenThrow(new ResourceNotFoundException("Cliente", 4L))
                .thenThrow(new ConflictException(OrderService.CUSTOMER_INACTIVE));
        var body = """
                {"customerId": 4, "weightKg": 1, "volumeM3": 1}
                """;

        // Act
        var notFound = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));
        var conflict = mockMvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        notFound.andExpect(status().isNotFound());
        conflict.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(OrderService.CUSTOMER_INACTIVE));
    }

    @Test
    void shouldListWithStatusAndCustomerFilters() throws Exception {
        // Arrange
        when(orderService.list(1, 5, OrderStatus.CANCELED, 4L)).thenReturn(
                new PageImpl<>(List.of(response(9L, OrderStatus.CANCELED)), PageRequest.of(1, 5), 6));

        // Act
        var result = mockMvc.perform(get(ORDERS).param("page", "1").param("size", "5")
                .param("status", "CANCELED").param("customerId", "4"));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("CANCELED"))
                .andExpect(jsonPath("$.page.totalElements").value(6));
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=SHIPPED", "status=pending", "customerId=0", "customerId=abc", "size=101"})
    void shouldReturn400WhenFilterIsInvalid(String query) throws Exception {
        // Arrange
        var parts = query.split("=");

        // Act
        var result = mockMvc.perform(get(ORDERS).param(parts[0], parts[1]));

        // Assert
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(parts[0]));
        verifyNoInteractions(orderService);
    }

    @Test
    void shouldReturnOrderByIdAndUpdateIt() throws Exception {
        // Arrange
        when(orderService.findById(9L)).thenReturn(response(9L, OrderStatus.PENDING));
        when(orderService.update(eq(9L), any())).thenReturn(response(9L, OrderStatus.PENDING));
        var body = """
                {"customerId": 4, "weightKg": 200, "volumeM3": 3}
                """;

        // Act
        var found = mockMvc.perform(get(ORDERS + "/9"));
        var updated = mockMvc.perform(put(ORDERS + "/9").contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        found.andExpect(status().isOk()).andExpect(jsonPath("$.weightKg").value(150.50));
        updated.andExpect(status().isOk());
    }

    @Test
    void shouldCancelAndReturn409WhenOrderIsNotPending() throws Exception {
        // Arrange
        when(orderService.cancel(9L)).thenReturn(response(9L, OrderStatus.CANCELED));
        when(orderService.cancel(10L)).thenThrow(new ConflictException(OrderService.ONLY_PENDING_CAN_CANCEL));

        // Act
        var cancelled = mockMvc.perform(post(ORDERS + "/9/cancel"));
        var conflict = mockMvc.perform(post(ORDERS + "/10/cancel"));

        // Assert
        cancelled.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"));
        conflict.andExpect(status().isConflict());
    }

    @Test
    void shouldNotExposeDelete() throws Exception {
        // Arrange
        var route = ORDERS + "/9";

        // Act
        var result = mockMvc.perform(delete(route));

        // Assert: pedido é histórico; cancelar faz o papel do DELETE
        result.andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(orderService);
    }

    private static OrderResponse response(Long id, OrderStatus status) {
        return new OrderResponse(id, 4L, "Mercado", new BigDecimal("150.50"), new BigDecimal("2.000"), status, null,
                NOW, NOW);
    }
}
