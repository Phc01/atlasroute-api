package com.atlasroute.api.order;

import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.auth.JwtService;
import com.atlasroute.api.customer.Customer;
import com.atlasroute.api.customer.CustomerRepository;
import com.atlasroute.api.error.GlobalExceptionHandler;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
import com.atlasroute.api.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OrderIntegrationTest {

    private static final String ORDERS = "/api/v1/orders";
    private static final String EMAIL_SUFFIX = "@orders-it.atlasroute.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @MockitoSpyBean
    private OrderRepository orderRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    private String admin;
    private String driver;
    private Customer mercado;

    @BeforeEach
    void setUp() {
        cleanUp();
        admin = bearer(user("admin", Role.ADMIN));
        driver = bearer(user("driver", Role.DRIVER));
        mercado = customer("Mercado", true);
    }

    @AfterEach
    void cleanUp() {
        orderRepository.deleteAllInBatch();
        customerRepository.deleteAllInBatch();
        jdbcTemplate.update("delete from users where email like ?", "%" + EMAIL_SUFFIX);
    }

    @Test
    void shouldLetAdminCreateAndDriverReadSameRepresentation() throws Exception {
        // Arrange
        var body = body(mercado.getId(), "1E2", "2.5", "\\u00a0Frágil ");

        // Act
        var created = postOrder(admin, body).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        int id = JsonPath.read(created, "$.id");
        var read = mockMvc.perform(get(ORDERS + "/" + id).header(HttpHeaders.AUTHORIZATION, driver))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(read).isEqualTo(created);
        assertThat(created).contains("\"weightKg\":100.00", "\"volumeM3\":2.500", "\"status\":\"PENDING\"",
                "\"notes\":\"Frágil\"", "\"customerName\":\"Mercado\"");
    }

    @Test
    void shouldRejectUnknownOrInactiveCustomerAndDriverWrites() throws Exception {
        // Arrange
        var inactive = customer("Padaria", false);

        // Act
        var unknown = postOrder(admin, body(Long.MAX_VALUE, "1", "1", null));
        var inactiveResult = postOrder(admin, body(inactive.getId(), "1", "1", null));
        var forbidden = postOrder(driver, body(mercado.getId(), "1", "1", null));

        // Assert
        unknown.andExpect(status().isNotFound());
        inactiveResult.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(OrderService.CUSTOMER_INACTIVE));
        forbidden.andExpect(status().isForbidden());
        assertThat(orderRepository.count()).isZero();
    }

    @Test
    void shouldUpdatePendingOrderAndBlockChangesAfterCancel() throws Exception {
        // Arrange
        var padaria = customer("Padaria", true);
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));

        // Act
        var updated = putOrder(id, body(padaria.getId(), "20.5", "1.25", "Portão azul"));
        var cancelled = postCancel(id);
        var cancelledAgain = postCancel(id);
        var updateAfterCancel = putOrder(id, body(padaria.getId(), "30", "1", null));

        // Assert
        updated.andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Padaria"))
                .andExpect(jsonPath("$.weightKg").value(20.5))
                .andExpect(jsonPath("$.notes").value("Portão azul"));
        cancelled.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"));
        cancelledAgain.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELED"));
        updateAfterCancel.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(OrderService.ONLY_PENDING_CAN_CHANGE));
    }

    @Test
    void shouldReturn409WhenCancellingOrderAlreadyAssigned() throws Exception {
        // Arrange: a etapa 4 é quem vai escalar o pedido; aqui o status muda direto no banco
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));
        jdbcTemplate.update("update orders set status = 'ASSIGNED' where id = ?", id);

        // Act
        var result = postCancel(id);

        // Assert
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(OrderService.ONLY_PENDING_CAN_CANCEL));
    }

    @Test
    void shouldFilterByStatusAndCustomer() throws Exception {
        // Arrange
        var padaria = customer("Padaria", true);
        var first = id(postOrder(admin, body(mercado.getId(), "1", "1", null)));
        var cancelled = id(postOrder(admin, body(mercado.getId(), "1", "1", null)));
        postCancel(cancelled).andExpect(status().isOk());
        id(postOrder(admin, body(padaria.getId(), "1", "1", null)));

        // Act
        var pendingOfMercado = mockMvc.perform(get(ORDERS).param("status", "PENDING")
                .param("customerId", String.valueOf(mercado.getId())).header(HttpHeaders.AUTHORIZATION, driver));
        var cancelledOnly = mockMvc.perform(get(ORDERS).param("status", "CANCELED")
                .header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        pendingOfMercado.andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first));
        cancelledOnly.andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(cancelled));
    }

    @Test
    void shouldRefuseToSaveStaleCopyAfterAnotherRequestCancelledTheOrder() throws Exception {
        // Arrange: a cópia é lida antes do cancelamento e gravada depois, como numa corrida
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));
        var stale = orderRepository.findById((long) id).orElseThrow();
        postCancel(id).andExpect(status().isOk());
        stale.update(stale.getCustomer(), new BigDecimal("99"), BigDecimal.ONE, null, Instant.now());

        // Act + Assert: sem @Version esta gravação devolveria o pedido a PENDING com peso 99
        assertThatThrownBy(() -> orderRepository.saveAndFlush(stale))
                .isInstanceOf(OptimisticLockingFailureException.class);
        var saved = orderRepository.findById((long) id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(saved.getWeightKg()).isEqualByComparingTo("10");
    }

    @Test
    void shouldAnswer409WhenOrderChangesBetweenReadAndWriteOfTheSameRequest() throws Exception {
        // Arrange: outra requisição grava o pedido logo depois de esta ler (a versão sobe no banco)
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));
        doAnswer(invocation -> {
            var loaded = entityManager.find(Order.class, (long) id);
            jdbcTemplate.update("update orders set version = version + 1 where id = ?", id);
            return Optional.of(loaded);
        }).when(orderRepository).findByIdForUpdate((long) id);

        // Act
        var update = putOrder(id, body(mercado.getId(), "20", "1", null));
        var cancel = postCancel(id);

        // Assert
        update.andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflito"))
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.CONCURRENT_UPDATE));
        cancel.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.CONCURRENT_UPDATE));
        var saved = jdbcTemplate.queryForMap("select status, weight_kg from orders where id = ?", id);
        assertThat(saved.get("status")).isEqualTo("PENDING");
        assertThat((BigDecimal) saved.get("weight_kg")).isEqualByComparingTo("10");
    }

    @Test
    void shouldAnswer200ToEveryConcurrentCancelOfTheSameOrder() throws Exception {
        // Arrange: cancelar é idempotente, então quem chega depois também recebe 200
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));
        var statuses = concurrently(6, i -> postCancel(id));

        // Assert
        assertThat(statuses).containsOnly(200);
        assertThat(orderRepository.findById((long) id).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    void shouldNeverLoseCancelWhenCancelAndUpdateRace() throws Exception {
        // Arrange
        var id = id(postOrder(admin, body(mercado.getId(), "10", "1", null)));

        // Act
        var statuses = concurrently(6, i -> i % 2 == 0
                ? postCancel(id)
                : putOrder(id, body(mercado.getId(), String.valueOf(20 + i), "1", null)));

        // Assert: os PUT que chegam depois do cancelamento levam 409, e o pedido termina cancelado
        assertThat(statuses).containsOnly(200, 409);
        var saved = orderRepository.findById((long) id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    void shouldReturn400WhenNotesIsNotText() throws Exception {
        // Arrange
        var number = body(mercado.getId(), "1", "1", null).replace("\"notes\": null", "\"notes\": 123");
        var bool = body(mercado.getId(), "1", "1", null).replace("\"notes\": null", "\"notes\": true");

        // Act
        var numberResult = postOrder(admin, number);
        var boolResult = postOrder(admin, bool);

        // Assert
        numberResult.andExpect(status().isBadRequest());
        boolResult.andExpect(status().isBadRequest());
        assertThat(orderRepository.count()).isZero();
    }

    private List<Integer> concurrently(int threads, ThrowingRequest request) throws Exception {
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            var index = i;
            Callable<Integer> task = () -> {
                start.await();
                return request.perform(index).andReturn().getResponse().getStatus();
            };
            results.add(executor.submit(task));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : results) {
            statuses.add(future.get());
        }
        executor.shutdown();
        return statuses;
    }

    @FunctionalInterface
    private interface ThrowingRequest {
        ResultActions perform(int index) throws Exception;
    }

    private ResultActions postOrder(String token, String body) throws Exception {
        return mockMvc.perform(post(ORDERS).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putOrder(int id, String body) throws Exception {
        return mockMvc.perform(put(ORDERS + "/" + id).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions postCancel(int id) throws Exception {
        return mockMvc.perform(post(ORDERS + "/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, admin));
    }

    private static String body(Long customerId, String weight, String volume, String notes) {
        var notesJson = notes == null ? "null" : "\"" + notes + "\"";
        return """
                {"customerId": %d, "weightKg": %s, "volumeM3": %s, "notes": %s}
                """.formatted(customerId, weight, volume, notesJson);
    }

    private static int id(ResultActions created) throws Exception {
        return JsonPath.read(created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private Customer customer(String name, boolean active) {
        var customer = new Customer(name, "Rua A", BigDecimal.ZERO, BigDecimal.ZERO, Instant.now());
        if (!active) {
            customer.deactivate(Instant.now());
        }
        return customerRepository.saveAndFlush(customer);
    }

    private User user(String name, Role role) {
        return userRepository.saveAndFlush(new User(name, name + EMAIL_SUFFIX, "hash", role, Instant.now()));
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.issue(user).value();
    }
}
