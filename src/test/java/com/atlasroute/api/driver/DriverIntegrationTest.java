package com.atlasroute.api.driver;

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
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DriverIntegrationTest {

    private static final String DRIVERS = "/api/v1/drivers";
    private static final String EMAIL_SUFFIX = "@drivers-it.atlasroute.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String admin;

    @BeforeEach
    void setUp() {
        cleanUp();
        admin = bearer(user("admin", Role.ADMIN));
    }

    @AfterEach
    void cleanUp() {
        driverRepository.deleteAllInBatch();
        jdbcTemplate.update("delete from users where email like ?", "%" + EMAIL_SUFFIX);
    }

    @Test
    void shouldLetAdminCreateDriverAndDriverReadOwnProfile() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);

        // Act
        var created = postDriver(ana.getId(), "  Ana Souza ", "12345678901");
        var me = mockMvc.perform(get(DRIVERS + "/me").header(HttpHeaders.AUTHORIZATION, bearer(ana)));

        // Assert
        created.andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ana Souza"))
                .andExpect(jsonPath("$.email").value("ana" + EMAIL_SUFFIX));
        me.andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(ana.getId()))
                .andExpect(jsonPath("$.licenseNumber").value("12345678901"));
    }

    @Test
    void shouldReturn404OnMeWhenDriverUserHasNoProfile() throws Exception {
        // Arrange
        var bruno = user("bruno", Role.DRIVER);

        // Act
        var me = mockMvc.perform(get(DRIVERS + "/me").header(HttpHeaders.AUTHORIZATION, bearer(bruno)));

        // Assert
        me.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(DriverService.NO_DRIVER_PROFILE));
    }

    @Test
    void shouldRejectUnknownAdminOrAlreadyLinkedUserAndRepeatedLicense() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);
        var carla = user("carla", Role.DRIVER);
        var adminUser = user("outro-admin", Role.ADMIN);
        postDriver(ana.getId(), "Ana", "12345678901").andExpect(status().isCreated());

        // Act
        var unknown = postDriver(Long.MAX_VALUE, "Ninguém", "11111111111");
        var notDriver = postDriver(adminUser.getId(), "Admin", "22222222222");
        var linked = postDriver(ana.getId(), "Ana de novo", "33333333333");
        var repeatedLicense = postDriver(carla.getId(), "Carla", "12345678901");

        // Assert
        unknown.andExpect(status().isNotFound());
        notDriver.andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(DriverService.USER_IS_NOT_DRIVER));
        linked.andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(DriverService.USER_ALREADY_LINKED));
        repeatedLicense.andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DriverService.LICENSE_ALREADY_REGISTERED));
        assertThat(driverRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldAcceptOnlyOneOfConcurrentCreatesForSameUser() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);
        int threads = 4;
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            var license = "1234567890" + i;
            Callable<Integer> task = () -> {
                start.await();
                return postDriver(ana.getId(), "Ana", license).andReturn().getResponse().getStatus();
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
        assertThat(driverRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldAcceptOnlyOneOfConcurrentCreatesWithSameLicenseForDifferentUsers() throws Exception {
        // Arrange
        int threads = 4;
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            var userId = user("concorrente" + i, Role.DRIVER).getId();
            Callable<Integer> task = () -> {
                start.await();
                return postDriver(userId, "Concorrente", "12345678901").andReturn().getResponse().getStatus();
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
        assertThat(driverRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldStillReturnOwnProfileWhenDriverIsInactive() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);
        var anaId = id(postDriver(ana.getId(), "Ana", "12345678901"));
        mockMvc.perform(delete(DRIVERS + "/" + anaId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        // Act
        var me = mockMvc.perform(get(DRIVERS + "/me").header(HttpHeaders.AUTHORIZATION, bearer(ana)));

        // Assert: inativar não bloqueia o usuário; o próprio motorista vê que está inativo
        me.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void shouldUpdateLicenseAndRejectLicenseOfAnotherDriver() throws Exception {
        // Arrange
        var anaId = id(postDriver(user("ana", Role.DRIVER).getId(), "Ana", "12345678901"));
        postDriver(user("carla", Role.DRIVER).getId(), "Carla", "98765432100").andExpect(status().isCreated());

        // Act
        var updated = putDriver(anaId, "Ana Lima", "55555555555");
        var conflict = putDriver(anaId, "Ana Lima", "98765432100");

        // Assert
        updated.andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Lima"))
                .andExpect(jsonPath("$.licenseNumber").value("55555555555"));
        conflict.andExpect(status().isConflict());
    }

    @Test
    void shouldListOnlyForAdminWithActiveFilter() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);
        var anaId = id(postDriver(ana.getId(), "Ana", "12345678901"));
        postDriver(user("carla", Role.DRIVER).getId(), "Carla", "98765432100").andExpect(status().isCreated());
        mockMvc.perform(delete(DRIVERS + "/" + anaId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());

        // Act
        var inactive = mockMvc.perform(get(DRIVERS + "?active=false").header(HttpHeaders.AUTHORIZATION, admin));
        var forbidden = mockMvc.perform(get(DRIVERS).header(HttpHeaders.AUTHORIZATION, bearer(ana)));

        // Assert
        inactive.andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(anaId));
        forbidden.andExpect(status().isForbidden());
    }

    @Test
    void shouldReturn400ForControlCharacterOrInvisibleNameOnCreateAndUpdate() throws Exception {
        // Arrange: U+0000 dava 500 (o PostgreSQL recusa) e NBSP/ZWSP passavam como nome
        var ana = user("ana", Role.DRIVER);
        var anaId = id(postDriver(ana.getId(), "Ana", "12345678901"));
        var carla = user("carla", Role.DRIVER);

        // Act
        var createWithNul = postDriver(carla.getId(), "Carla\\u0000Lima", "98765432100");
        var createInvisible = postDriver(carla.getId(), "\\u00a0\\u200b", "98765432100");
        var updateWithNul = putDriver(anaId, "Ana\\u0000Souza", "12345678901");

        // Assert
        createWithNul.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        createInvisible.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        updateWithNul.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        assertThat(driverRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldNormalizeUnicodeSpacesInName() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);

        // Act
        var created = postDriver(ana.getId(), "\\u00a0Ana\\u00a0\\u00a0Souza\\u200b", "12345678901");

        // Assert
        created.andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Ana Souza"));
    }

    @Test
    void shouldReturn400WhenUserIdIsFractionalOrText() throws Exception {
        // Arrange: com ACCEPT_FLOAT_AS_INT, 9.9 virava o usuário 9
        var ana = user("ana", Role.DRIVER);
        var fractional = """
                {"userId": %s.9, "name": "Ana", "licenseNumber": "12345678901"}
                """.formatted(ana.getId());
        var text = """
                {"userId": "%s", "name": "Ana", "licenseNumber": "12345678901"}
                """.formatted(ana.getId());

        // Act
        var fractionalResult = mockMvc.perform(post(DRIVERS).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(fractional));
        var textResult = mockMvc.perform(post(DRIVERS).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(text));

        // Assert
        fractionalResult.andExpect(status().isBadRequest());
        textResult.andExpect(status().isBadRequest());
        assertThat(driverRepository.count()).isZero();
    }

    @Test
    void shouldReturn400WhenUserIdIsWrittenWithDecimalPointOrExponent() throws Exception {
        // Arrange: campo inteiro só aceita número inteiro no JSON, mesmo quando o valor é exato
        var ana = user("ana", Role.DRIVER);
        var withPoint = """
                {"userId": %s.0, "name": "Ana", "licenseNumber": "12345678901"}
                """.formatted(ana.getId());
        var withExponent = """
                {"userId": %se0, "name": "Ana", "licenseNumber": "12345678901"}
                """.formatted(ana.getId());

        // Act
        var pointResult = mockMvc.perform(post(DRIVERS).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(withPoint));
        var exponentResult = mockMvc.perform(post(DRIVERS).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(withExponent));

        // Assert
        pointResult.andExpect(status().isBadRequest());
        exponentResult.andExpect(status().isBadRequest());
        assertThat(driverRepository.count()).isZero();
    }

    @Test
    void shouldReturnSameTimestampsOnCreateAndRead() throws Exception {
        // Arrange
        var ana = user("ana", Role.DRIVER);
        var created = postDriver(ana.getId(), "Ana", "12345678901").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");

        // Act
        var read = mockMvc.perform(get(DRIVERS + "/" + id).header(HttpHeaders.AUTHORIZATION, admin))
                .andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(read).isEqualTo(created);
    }

    private ResultActions postDriver(Long userId, String name, String license) throws Exception {
        var body = """
                {"userId": %d, "name": "%s", "licenseNumber": "%s"}
                """.formatted(userId, name, license);
        return mockMvc.perform(post(DRIVERS).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putDriver(int id, String name, String license) throws Exception {
        var body = """
                {"name": "%s", "licenseNumber": "%s"}
                """.formatted(name, license);
        return mockMvc.perform(put(DRIVERS + "/" + id).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static int id(ResultActions created) throws Exception {
        return JsonPath.read(created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private User user(String name, Role role) {
        return userRepository.saveAndFlush(new User(name, name + EMAIL_SUFFIX, "hash", role, Instant.now()));
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.issue(user).value();
    }
}
