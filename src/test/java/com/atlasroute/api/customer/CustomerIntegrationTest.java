package com.atlasroute.api.customer;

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
class CustomerIntegrationTest {

    private static final String CUSTOMERS = "/api/v1/customers";
    private static final String EMAIL_SUFFIX = "@customers-it.atlasroute.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String admin;
    private String driver;

    @BeforeEach
    void setUp() {
        cleanUp();
        admin = bearer(user("admin", Role.ADMIN));
        driver = bearer(user("driver", Role.DRIVER));
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from orders");
        customerRepository.deleteAllInBatch();
        jdbcTemplate.update("delete from users where email like ?", "%" + EMAIL_SUFFIX);
    }

    @Test
    void shouldLetAdminCreateAndDriverReadWithExactCoordinates() throws Exception {
        // Arrange
        var body = body("  Mercado Central ", " Av. Paulista, 1000 ", "-23.561414", "-46.655881");

        // Act
        var id = id(postCustomer(admin, body));
        var read = mockMvc.perform(get(CUSTOMERS + "/" + id).header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        read.andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Mercado Central"))
                .andExpect(jsonPath("$.address").value("Av. Paulista, 1000"))
                .andExpect(jsonPath("$.latitude").value(-23.561414))
                .andExpect(jsonPath("$.longitude").value(-46.655881))
                .andExpect(jsonPath("$.active").value(true));
        var saved = customerRepository.findById((long) id).orElseThrow();
        assertThat(saved.getLatitude()).isEqualByComparingTo("-23.561414");
        assertThat(saved.getLongitude()).isEqualByComparingTo("-46.655881");
    }

    @Test
    void shouldRejectDriverWritesAndInvalidCoordinates() throws Exception {
        // Arrange
        var valid = body("Cliente", "Rua A", "0", "0");
        var outOfRange = body("Cliente", "Rua A", "-91", "0");

        // Act
        var forbidden = postCustomer(driver, valid);
        var invalid = postCustomer(admin, outOfRange);

        // Assert
        forbidden.andExpect(status().isForbidden());
        invalid.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("latitude"));
        assertThat(customerRepository.count()).isZero();
    }

    @Test
    void shouldUpdateDeactivateFilterAndReactivate() throws Exception {
        // Arrange
        var id = id(postCustomer(admin, body("Mercado", "Rua A, 1", "-23.5", "-46.6")));
        id(postCustomer(admin, body("Padaria", "Rua B, 2", "-22.9", "-43.1")));

        // Act
        var updated = mockMvc.perform(put(CUSTOMERS + "/" + id).header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).content(body("Mercado Novo", "Rua C, 3", "-23.6", "-46.7")));
        mockMvc.perform(delete(CUSTOMERS + "/" + id).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());
        var inactive = mockMvc.perform(get(CUSTOMERS + "?active=false").header(HttpHeaders.AUTHORIZATION, driver));
        var activated = mockMvc.perform(post(CUSTOMERS + "/" + id + "/activate").header(HttpHeaders.AUTHORIZATION, admin));

        // Assert
        updated.andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Mercado Novo"))
                .andExpect(jsonPath("$.latitude").value(-23.6));
        inactive.andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id));
        activated.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void shouldReturn404ForUnknownCustomer() throws Exception {
        // Arrange
        var route = CUSTOMERS + "/" + Long.MAX_VALUE;

        // Act
        var read = mockMvc.perform(get(route).header(HttpHeaders.AUTHORIZATION, driver));
        var deactivate = mockMvc.perform(delete(route).header(HttpHeaders.AUTHORIZATION, admin));

        // Assert
        read.andExpect(status().isNotFound());
        deactivate.andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn400NotServerErrorForControlCharactersOrBrokenUnicode() throws Exception {
        // Arrange: o PostgreSQL recusa U+0000 e o driver troca surrogate solto por "?"
        var nul = body("a\\u0000b", "Rua A", "1", "1");
        var loneSurrogate = body("Mercado", "Rua \\ud800", "1", "1");
        var newline = body("Mercado", "Rua A\\n100", "1", "1");

        // Act
        var nulResult = postCustomer(admin, nul);
        var surrogateResult = postCustomer(admin, loneSurrogate);
        var newlineResult = postCustomer(admin, newline);

        // Assert
        nulResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        surrogateResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("address"));
        newlineResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("address"));
        assertThat(customerRepository.count()).isZero();
    }

    @Test
    void shouldReturnSameCoordinatesAndTimestampsOnPostAndGet() throws Exception {
        // Arrange
        var created = postCustomer(admin, body("Mercado", "Rua A", "1.5", "-9E1")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");

        // Act
        var read = mockMvc.perform(get(CUSTOMERS + "/" + id).header(HttpHeaders.AUTHORIZATION, driver))
                .andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(read).isEqualTo(created);
        assertThat(created).contains("\"latitude\":1.500000", "\"longitude\":-90.000000");
    }

    @Test
    void shouldAcceptTrailingZeroBeyondSixDecimalPlaces() throws Exception {
        // Arrange
        var body = body("Mercado", "Rua A", "1.1234560", "0");

        // Act
        var result = postCustomer(admin, body);

        // Assert
        result.andExpect(status().isCreated()).andExpect(jsonPath("$.latitude").value(1.123456));
    }

    @Test
    void shouldReturn400WhenCoordinateIsSentAsText() throws Exception {
        // Arrange
        var body = body("Mercado", "Rua A", "\"-23.5\"", "-46.6");

        // Act
        var result = postCustomer(admin, body);

        // Assert
        result.andExpect(status().isBadRequest());
        assertThat(customerRepository.count()).isZero();
    }

    @Test
    void shouldNormalizeUnicodeSpacesAndRejectInvisibleOrDirectionCharacters() throws Exception {
        // Arrange
        var spaced = body("Mercado\\u00a0Central", "\\u2003Av.\\u00a0Paulista,\\u00a0\\u00a0 1000\\u200b", "0", "0");
        var direction = body("Mercado\\u202eCentral", "Rua A", "0", "0");
        var hangulFiller = body("\\u3164", "Rua A", "0", "0");
        var punctuationOnly = body("...", "Rua A", "0", "0");

        // Act
        var spacedResult = postCustomer(admin, spaced);
        var directionResult = postCustomer(admin, direction);
        var fillerResult = postCustomer(admin, hangulFiller);
        var punctuationResult = postCustomer(admin, punctuationOnly);

        // Assert
        spacedResult.andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mercado Central"))
                .andExpect(jsonPath("$.address").value("Av. Paulista, 1000"));
        directionResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        fillerResult.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"));
        punctuationResult.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("deve ter ao menos uma letra ou número"));
        assertThat(customerRepository.count()).isEqualTo(1);
    }

    private ResultActions postCustomer(String token, String body) throws Exception {
        return mockMvc.perform(post(CUSTOMERS).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(String name, String address, String latitude, String longitude) {
        return """
                {"name": "%s", "address": "%s", "latitude": %s, "longitude": %s}
                """.formatted(name, address, latitude, longitude);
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
