package com.atlasroute.api.vehicle;

import com.atlasroute.api.TestcontainersConfiguration;
import com.atlasroute.api.auth.JwtService;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VehicleIntegrationTest {

    private static final String VEHICLES = "/api/v1/vehicles";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private VehicleRepository vehicleRepository;

    private String admin;
    private String driver;

    @BeforeEach
    void setUp() {
        vehicleRepository.deleteAllInBatch();
        admin = token("frota-admin@atlasroute.test", Role.ADMIN);
        driver = token("frota-driver@atlasroute.test", Role.DRIVER);
    }

    @AfterEach
    void cleanUp() {
        vehicleRepository.deleteAllInBatch();
        userRepository.findByEmail("frota-admin@atlasroute.test").ifPresent(userRepository::delete);
        userRepository.findByEmail("frota-driver@atlasroute.test").ifPresent(userRepository::delete);
    }

    @Test
    void shouldLetAdminCreateAndDriverRead() throws Exception {
        // Arrange
        var id = create(" abc-1d23 ", 201);

        // Act
        var read = mockMvc.perform(get(VEHICLES + "/" + id).header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        read.andExpect(status().isOk())
                .andExpect(jsonPath("$.plate").value("ABC1D23"))
                .andExpect(jsonPath("$.weightCapacityKg").value(1000.0))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void shouldReturn403ToDriverEvenWithInvalidBodyOrId() throws Exception {
        // Arrange
        var invalidBody = "{\"plate\": \"x\"}";

        // Act
        var create = mockMvc.perform(post(VEHICLES).header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody));
        var deactivate = mockMvc.perform(delete(VEHICLES + "/abc").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        create.andExpect(status().isForbidden());
        deactivate.andExpect(status().isForbidden());
        assertThat(vehicleRepository.count()).isZero();
    }

    @Test
    void shouldReturn409WhenUniqueConstraintCatchesDuplicatePlate() throws Exception {
        // Arrange
        create("ABC1234", 201);
        doReturn(false).when(vehicleRepository).existsByPlate(anyString());

        // Act
        var duplicate = postVehicle("abc-1234");

        // Assert
        duplicate.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(VehicleService.PLATE_ALREADY_REGISTERED));
        assertThat(vehicleRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldAcceptOnlyOneOfConcurrentCreatesWithSamePlate() throws Exception {
        // Arrange
        int threads = 4;
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                start.await();
                return postVehicle("XYZ9A87").andReturn().getResponse().getStatus();
            };
            results.add(executor.submit(task));
        }

        // Act
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : results) {
            statuses.add(future.get());
        }
        executor.shutdown();

        // Assert
        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses).filteredOn(code -> code == 201).hasSize(1);
        assertThat(vehicleRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldReturn409WhenUpdatingToPlateOfAnotherVehicleEvenIfInactive() throws Exception {
        // Arrange
        var inactiveId = create("AAA1111", 201);
        var otherId = create("BBB2222", 201);
        mockMvc.perform(delete(VEHICLES + "/" + inactiveId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        // Act
        var update = mockMvc.perform(put(VEHICLES + "/" + otherId).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body("aaa-1111")));

        // Assert
        update.andExpect(status().isConflict());
    }

    @Test
    void shouldFilterByActiveAndPaginateOrderedById() throws Exception {
        // Arrange
        var first = create("AAA1111", 201);
        var second = create("BBB2222", 201);
        var third = create("CCC3333", 201);
        mockMvc.perform(delete(VEHICLES + "/" + second).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        // Act
        var active = list("?active=true");
        var inactive = list("?active=false");
        var secondPage = list("?page=1&size=2");

        // Assert
        active.andExpect(jsonPath("$.content[*].id").value(contains(first, third)));
        inactive.andExpect(jsonPath("$.content[*].id").value(contains(second)))
                .andExpect(jsonPath("$.content[0].active").value(false));
        secondPage.andExpect(jsonPath("$.content[*].id").value(contains(third)))
                .andExpect(jsonPath("$.page.totalElements").value(3));
    }

    @Test
    void shouldReactivateInactiveVehicle() throws Exception {
        // Arrange
        var id = create("ABC1234", 201);
        mockMvc.perform(delete(VEHICLES + "/" + id).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        // Act
        var activate = mockMvc.perform(post(VEHICLES + "/" + id + "/activate").header(HttpHeaders.AUTHORIZATION, admin));

        // Assert
        activate.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void shouldReturnSameCapacitiesAndTimestampsOnWritesAndRead() throws Exception {
        // Arrange: antes o POST devolvia 1E+3 e 100.5, e o GET 1000.00 e 100.50
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": 1E3, "volumeCapacityM3": 100.5}
                """;
        var created = mockMvc.perform(post(VEHICLES).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");
        var updateBody = """
                {"plate": "ABC1234", "weightCapacityKg": 2000.10, "volumeCapacityM3": 7}
                """;

        // Act
        var readAfterCreate = read(id);
        var updated = mockMvc.perform(put(VEHICLES + "/" + id).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(updateBody)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var readAfterUpdate = read(id);

        // Assert
        assertThat(readAfterCreate).isEqualTo(created);
        assertThat(created).contains("\"weightCapacityKg\":1000.00", "\"volumeCapacityM3\":100.500");
        assertThat(readAfterUpdate).isEqualTo(updated);
        assertThat(updated).contains("\"weightCapacityKg\":2000.10", "\"volumeCapacityM3\":7.000");
    }

    @Test
    void shouldReturn400WhenCapacityIsSentAsText() throws Exception {
        // Arrange
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": "1000", "volumeCapacityM3": 10}
                """;

        // Act
        var result = mockMvc.perform(post(VEHICLES).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isBadRequest());
        assertThat(vehicleRepository.count()).isZero();
    }

    private String read(int id) throws Exception {
        return mockMvc.perform(get(VEHICLES + "/" + id).header(HttpHeaders.AUTHORIZATION, driver))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private int create(String plate, int expectedStatus) throws Exception {
        var json = postVehicle(plate).andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private ResultActions postVehicle(String plate) throws Exception {
        return mockMvc.perform(post(VEHICLES).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body(plate)));
    }

    private ResultActions list(String query) throws Exception {
        return mockMvc.perform(get(VEHICLES + query).header(HttpHeaders.AUTHORIZATION, driver))
                .andExpect(status().isOk());
    }

    private static String body(String plate) {
        return """
                {"plate": "%s", "weightCapacityKg": 1000, "volumeCapacityM3": 10.5}
                """.formatted(plate);
    }

    private String token(String email, Role role) {
        var user = userRepository.findByEmail(email)
                .orElseGet(() -> userRepository.saveAndFlush(new User("Frota", email, "hash", role, Instant.now())));
        return "Bearer " + jwtService.issue(user).value();
    }
}
