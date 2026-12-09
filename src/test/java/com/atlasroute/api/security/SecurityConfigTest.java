package com.atlasroute.api.security;

import com.atlasroute.api.auth.AuthController;
import com.atlasroute.api.auth.JwtProperties;
import com.atlasroute.api.auth.JwtService;
import com.atlasroute.api.auth.LoginResponse;
import com.atlasroute.api.auth.LoginService;
import com.atlasroute.api.auth.RegistrationService;
import com.atlasroute.api.config.ClockConfig;
import com.atlasroute.api.config.JwtConfig;
import com.atlasroute.api.customer.CustomerController;
import com.atlasroute.api.customer.CustomerResponse;
import com.atlasroute.api.customer.CustomerService;
import com.atlasroute.api.driver.DriverController;
import com.atlasroute.api.driver.DriverResponse;
import com.atlasroute.api.driver.DriverService;
import com.atlasroute.api.order.OrderController;
import com.atlasroute.api.order.OrderResponse;
import com.atlasroute.api.order.OrderService;
import com.atlasroute.api.order.OrderStatus;
import com.atlasroute.api.status.StatusController;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
import com.atlasroute.api.user.UserController;
import com.atlasroute.api.user.UserResponse;
import com.atlasroute.api.user.UserService;
import com.atlasroute.api.vehicle.VehicleController;
import com.atlasroute.api.vehicle.VehicleResponse;
import com.atlasroute.api.vehicle.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regras de acesso com o filtro de segurança real e tokens de verdade (assinados pelo
 * {@link JwtService}). Os services são mocks: aqui só importa quem passa e quem é barrado.
 */
@WebMvcTest(controllers = {UserController.class, StatusController.class, AuthController.class, VehicleController.class,
        DriverController.class, CustomerController.class, OrderController.class})
@Import({SecurityConfig.class, ProblemDetailSecurityHandler.class, JwtConfig.class, ClockConfig.class, JwtService.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private RegistrationService registrationService;

    @MockitoBean
    private LoginService loginService;

    @MockitoBean
    private VehicleService vehicleService;

    @MockitoBean
    private DriverService driverService;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private OrderService orderService;

    @Test
    void shouldAllowPublicRoutesWithoutToken() throws Exception {
        // Arrange
        when(loginService.login(any())).thenReturn(LoginResponse.bearer("jwt", 3600));
        var loginBody = """
                {"email": "pedro@atlasroute.com", "password": "senha-forte-123"}
                """;

        // Act
        var status = mockMvc.perform(get("/api/v1/status"));
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody));

        // Assert: POST público funciona sem token de CSRF (API stateless)
        status.andExpect(status().isOk());
        login.andExpect(status().isOk());
    }

    @Test
    void shouldReturn401ProblemDetailWithoutToken() throws Exception {
        // Arrange
        var route = "/api/v1/users/me";

        // Act
        var result = mockMvc.perform(get(route));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Não autorizado"))
                .andExpect(jsonPath("$.instance").value(route))
                .andExpect(jsonPath("$.timestamp").exists());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldReturn401WhenTokenIsInvalid() throws Exception {
        // Arrange
        var garbage = "Bearer isso.nao.e-um-jwt";

        // Act
        var result = mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, garbage));

        // Assert
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Não autorizado"));
    }

    @Test
    void shouldReturn401WithInvalidTokenErrorWhenTokenIsExpired() throws Exception {
        // Arrange
        var expired = expiredToken();

        // Act
        var result = mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired));

        // Assert: RFC 6750, o cliente sabe que precisa logar de novo
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
                .andExpect(jsonPath("$.detail").value(ProblemDetailSecurityHandler.INVALID_TOKEN));
        verifyNoInteractions(userService);
    }

    @Test
    void shouldIgnoreExpiredOrInvalidTokenOnPublicRoutes() throws Exception {
        // Arrange: o Swagger manda o token antigo em toda chamada depois do "Authorize"
        when(loginService.login(any())).thenReturn(LoginResponse.bearer("jwt-novo", 3600));
        when(registrationService.register(any()))
                .thenReturn(new UserResponse(9L, "Ana", "ana@atlasroute.com", Role.DRIVER));
        var loginBody = """
                {"email": "pedro@atlasroute.com", "password": "senha-forte-123"}
                """;
        var registerBody = """
                {"name": "Ana", "email": "ana@atlasroute.com", "password": "senha-forte-123"}
                """;

        // Act
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken()).content(loginBody));
        var register = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer lixo").content(registerBody));
        var status = mockMvc.perform(get("/api/v1/status").header(HttpHeaders.AUTHORIZATION, "Bearer lixo"));

        // Assert
        login.andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").value("jwt-novo"));
        register.andExpect(status().isCreated());
        status.andExpect(status().isOk());
    }

    @Test
    void shouldReturn403WhenTokenHasNoRoleOrUnknownRole() throws Exception {
        // Arrange: tokens válidos (assinados por nós), mas sem perfil ou com um perfil que não existe
        var noRole = "Bearer " + tokenWithClaims(7L, null);
        var unknownRole = "Bearer " + tokenWithClaims(7L, "SUPERUSER");

        // Act
        var first = mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, noRole));
        var second = mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, unknownRole));

        // Assert
        first.andExpect(status().isForbidden());
        second.andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldReturn401WhenSignedTokenHasMissingOrNonNumericSubject() throws Exception {
        // Arrange
        var tokens = new String[] {
                tokenWithSubject(null, "DRIVER"),
                tokenWithSubject("abc", "DRIVER"),
                tokenWithSubject("-1", "ADMIN"),
                tokenWithSubject("0", "ADMIN"),
                tokenWithSubject("9999999999999999999", "ADMIN"),
                tokenWithSubject(" 7", "ADMIN")
        };

        // Act + Assert
        for (var token : tokens) {
            mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""));
        }
        verifyNoInteractions(userService);
    }

    @Test
    void shouldReturn401WithoutTokenAnd404WithTokenOnUnknownRoute() throws Exception {
        // Arrange: sem token não se revela se a rota existe
        var route = "/api/v1/rota-que-nao-existe";

        // Act
        var anonymous = mockMvc.perform(get(route));
        var authenticated = mockMvc.perform(get(route).header(HttpHeaders.AUTHORIZATION, bearer(7L, Role.DRIVER)));

        // Assert
        anonymous.andExpect(status().isUnauthorized());
        authenticated.andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Rota não encontrada."));
    }

    @Test
    void shouldIgnoreSortParameterAndRejectPageSizeAboveLimit() throws Exception {
        // Arrange
        var admin = bearer(1L, Role.ADMIN);
        when(userService.list(anyInt(), anyInt())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));

        // Act
        var sorted = mockMvc.perform(get("/api/v1/users?page=0&size=5&sort=passwordHash,desc")
                .header(HttpHeaders.AUTHORIZATION, admin));
        var tooBig = mockMvc.perform(get("/api/v1/users?size=1000").header(HttpHeaders.AUTHORIZATION, admin));

        // Assert: o "sort" não chega ao service (que sempre ordena por id) e size > 100 é 400
        sorted.andExpect(status().isOk());
        verify(userService).list(0, 5);
        tooBig.andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnOwnDataWithValidToken() throws Exception {
        // Arrange
        when(userService.findById(7L)).thenReturn(new UserResponse(7L, "Pedro", "pedro@atlasroute.com", Role.DRIVER));

        // Act
        var result = mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(7L, Role.DRIVER)));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.role").value("DRIVER"));
    }

    @Test
    void shouldReturn403ProblemDetailWhenDriverListsUsers() throws Exception {
        // Arrange
        var driverToken = bearer(7L, Role.DRIVER);

        // Act
        var result = mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, driverToken));

        // Assert: o @PreAuthorize nega e o handler devolve 403, não 500
        result.andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Acesso negado"))
                .andExpect(jsonPath("$.detail").value(ProblemDetailSecurityHandler.FORBIDDEN));
        verifyNoInteractions(userService);
    }

    @Test
    void shouldListUsersWhenAdmin() throws Exception {
        // Arrange
        when(userService.list(anyInt(), anyInt())).thenReturn(new PageImpl<>(
                List.of(new UserResponse(1L, "Admin", "admin@atlasroute.com", Role.ADMIN)),
                PageRequest.of(0, 20), 1));

        // Act
        var result = mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(1L, Role.ADMIN)));

        // Assert
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("admin@atlasroute.com"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void shouldLetDriverReadVehicles() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        when(vehicleService.list(0, 20, null)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(vehicleService.findById(1L)).thenReturn(vehicle());

        // Act
        var list = mockMvc.perform(get("/api/v1/vehicles").header(HttpHeaders.AUTHORIZATION, driver));
        var one = mockMvc.perform(get("/api/v1/vehicles/1").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        list.andExpect(status().isOk());
        one.andExpect(status().isOk()).andExpect(jsonPath("$.plate").value("ABC1234"));
    }

    @Test
    void shouldReturn403WhenDriverWritesVehicles() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": 1000, "volumeCapacityM3": 10}
                """;

        // Act
        var create = mockMvc.perform(post("/api/v1/vehicles").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(body));
        var update = mockMvc.perform(put("/api/v1/vehicles/1").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(body));
        var deactivate = mockMvc.perform(delete("/api/v1/vehicles/1").header(HttpHeaders.AUTHORIZATION, driver));
        var activate = mockMvc.perform(post("/api/v1/vehicles/1/activate").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        create.andExpect(status().isForbidden()).andExpect(jsonPath("$.title").value("Acesso negado"));
        update.andExpect(status().isForbidden());
        deactivate.andExpect(status().isForbidden());
        activate.andExpect(status().isForbidden());
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldReturn403BeforeValidationWhenDriverWritesVehicles() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        var invalidBody = "{\"plate\": \"x\"}";

        // Act
        var create = mockMvc.perform(post("/api/v1/vehicles").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody));
        var withoutBody = mockMvc.perform(put("/api/v1/vehicles/1").header(HttpHeaders.AUTHORIZATION, driver));
        var invalidId = mockMvc.perform(delete("/api/v1/vehicles/abc").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        create.andExpect(status().isForbidden()).andExpect(jsonPath("$.title").value("Acesso negado"));
        withoutBody.andExpect(status().isForbidden());
        invalidId.andExpect(status().isForbidden());
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldLetAdminCreateVehicle() throws Exception {
        // Arrange
        when(vehicleService.create(any())).thenReturn(vehicle());
        var body = """
                {"plate": "ABC1234", "weightCapacityKg": 1000, "volumeCapacityM3": 10}
                """;

        // Act
        var result = mockMvc.perform(post("/api/v1/vehicles").header(HttpHeaders.AUTHORIZATION, bearer(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated());
    }

    @Test
    void shouldReturn401OnVehiclesWithoutToken() throws Exception {
        // Arrange
        var route = "/api/v1/vehicles";

        // Act
        var result = mockMvc.perform(get(route));

        // Assert
        result.andExpect(status().isUnauthorized());
        verifyNoInteractions(vehicleService);
    }

    @Test
    void shouldLetDriverReadOwnDriverProfile() throws Exception {
        // Arrange
        when(driverService.findByUserId(7L)).thenReturn(driver());

        // Act
        var result = mockMvc.perform(get("/api/v1/drivers/me").header(HttpHeaders.AUTHORIZATION, bearer(7L, Role.DRIVER)));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(7));
    }

    @Test
    void shouldAllowHeadOnOwnDriverProfile() throws Exception {
        // Arrange
        when(driverService.findByUserId(7L)).thenReturn(driver());

        // Act
        var result = mockMvc.perform(head("/api/v1/drivers/me").header(HttpHeaders.AUTHORIZATION, bearer(7L, Role.DRIVER)));

        // Assert
        result.andExpect(status().isOk());
    }

    @Test
    void shouldReturn403WhenDriverAccessesOtherDriverRoutes() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        var invalidBody = "{\"userId\": 0}";

        // Act
        var list = mockMvc.perform(get("/api/v1/drivers").header(HttpHeaders.AUTHORIZATION, driver));
        var invalidPage = mockMvc.perform(get("/api/v1/drivers?size=1000").header(HttpHeaders.AUTHORIZATION, driver));
        var byId = mockMvc.perform(get("/api/v1/drivers/1").header(HttpHeaders.AUTHORIZATION, driver));
        var create = mockMvc.perform(post("/api/v1/drivers").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody));
        var update = mockMvc.perform(put("/api/v1/drivers/1").header(HttpHeaders.AUTHORIZATION, driver));
        var deactivate = mockMvc.perform(delete("/api/v1/drivers/abc").header(HttpHeaders.AUTHORIZATION, driver));
        var activate = mockMvc.perform(post("/api/v1/drivers/1/activate").header(HttpHeaders.AUTHORIZATION, driver));
        var updateMe = mockMvc.perform(put("/api/v1/drivers/me").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        list.andExpect(status().isForbidden()).andExpect(jsonPath("$.title").value("Acesso negado"));
        invalidPage.andExpect(status().isForbidden());
        byId.andExpect(status().isForbidden());
        create.andExpect(status().isForbidden());
        update.andExpect(status().isForbidden());
        deactivate.andExpect(status().isForbidden());
        activate.andExpect(status().isForbidden());
        updateMe.andExpect(status().isForbidden());
        verifyNoInteractions(driverService);
    }

    @Test
    void shouldLetAdminListDrivers() throws Exception {
        // Arrange
        when(driverService.list(0, 20, null)).thenReturn(new PageImpl<>(List.of(driver()), PageRequest.of(0, 20), 1));

        // Act
        var result = mockMvc.perform(get("/api/v1/drivers").header(HttpHeaders.AUTHORIZATION, bearer(1L, Role.ADMIN)));

        // Assert
        result.andExpect(status().isOk()).andExpect(jsonPath("$.content[0].licenseNumber").value("12345678901"));
    }

    @Test
    void shouldReturn401OnDriverRoutesWithoutToken() throws Exception {
        // Arrange
        var me = "/api/v1/drivers/me";

        // Act
        var ownProfile = mockMvc.perform(get(me));
        var list = mockMvc.perform(get("/api/v1/drivers"));

        // Assert
        ownProfile.andExpect(status().isUnauthorized());
        list.andExpect(status().isUnauthorized());
        verifyNoInteractions(driverService);
    }

    @Test
    void shouldLetDriverReadCustomers() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        when(customerService.list(0, 20, null)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(customerService.findById(4L)).thenReturn(customer());

        // Act
        var list = mockMvc.perform(get("/api/v1/customers").header(HttpHeaders.AUTHORIZATION, driver));
        var one = mockMvc.perform(get("/api/v1/customers/4").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        list.andExpect(status().isOk());
        one.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Mercado Central"));
    }

    @Test
    void shouldReturn403BeforeValidationWhenDriverWritesCustomers() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        var invalidBody = "{\"latitude\": 500}";

        // Act
        var create = mockMvc.perform(post("/api/v1/customers").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody));
        var update = mockMvc.perform(put("/api/v1/customers/4").header(HttpHeaders.AUTHORIZATION, driver));
        var deactivate = mockMvc.perform(delete("/api/v1/customers/abc").header(HttpHeaders.AUTHORIZATION, driver));
        var activate = mockMvc.perform(post("/api/v1/customers/4/activate").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        create.andExpect(status().isForbidden()).andExpect(jsonPath("$.title").value("Acesso negado"));
        update.andExpect(status().isForbidden());
        deactivate.andExpect(status().isForbidden());
        activate.andExpect(status().isForbidden());
        verifyNoInteractions(customerService);
    }

    @Test
    void shouldLetAdminCreateCustomer() throws Exception {
        // Arrange
        when(customerService.create(any())).thenReturn(customer());
        var body = """
                {"name": "Mercado Central", "address": "Rua A, 100", "latitude": -23.5, "longitude": -46.6}
                """;

        // Act
        var result = mockMvc.perform(post("/api/v1/customers").header(HttpHeaders.AUTHORIZATION, bearer(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(body));

        // Assert
        result.andExpect(status().isCreated());
    }

    @Test
    void shouldReturn401OnCustomersWithoutToken() throws Exception {
        // Arrange
        var route = "/api/v1/customers";

        // Act
        var list = mockMvc.perform(get(route));
        var create = mockMvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{}"));

        // Assert
        list.andExpect(status().isUnauthorized());
        create.andExpect(status().isUnauthorized());
        verifyNoInteractions(customerService);
    }

    @Test
    void shouldLetDriverReadOrders() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        when(orderService.list(0, 20, null, null)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(orderService.findById(9L)).thenReturn(order());

        // Act
        var list = mockMvc.perform(get("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, driver));
        var one = mockMvc.perform(get("/api/v1/orders/9").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        list.andExpect(status().isOk());
        one.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldReturn403BeforeValidationWhenDriverWritesOrders() throws Exception {
        // Arrange
        var driver = bearer(7L, Role.DRIVER);
        var invalidBody = "{\"weightKg\": -1}";

        // Act
        var create = mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, driver)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody));
        var update = mockMvc.perform(put("/api/v1/orders/9").header(HttpHeaders.AUTHORIZATION, driver));
        var cancel = mockMvc.perform(post("/api/v1/orders/abc/cancel").header(HttpHeaders.AUTHORIZATION, driver));
        var delete = mockMvc.perform(delete("/api/v1/orders/9").header(HttpHeaders.AUTHORIZATION, driver));

        // Assert
        create.andExpect(status().isForbidden()).andExpect(jsonPath("$.title").value("Acesso negado"));
        update.andExpect(status().isForbidden());
        cancel.andExpect(status().isForbidden());
        delete.andExpect(status().isForbidden());
        verifyNoInteractions(orderService);
    }

    @Test
    void shouldLetAdminCreateAndCancelOrder() throws Exception {
        // Arrange
        var adminToken = bearer(1L, Role.ADMIN);
        when(orderService.create(any())).thenReturn(order());
        when(orderService.cancel(9L)).thenReturn(order());
        var body = """
                {"customerId": 4, "weightKg": 10, "volumeM3": 1}
                """;

        // Act
        var create = mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(body));
        var cancel = mockMvc.perform(post("/api/v1/orders/9/cancel").header(HttpHeaders.AUTHORIZATION, adminToken));

        // Assert
        create.andExpect(status().isCreated());
        cancel.andExpect(status().isOk());
    }

    @Test
    void shouldReturn401OnOrdersWithoutToken() throws Exception {
        // Arrange
        var route = "/api/v1/orders";

        // Act
        var list = mockMvc.perform(get(route));
        var cancel = mockMvc.perform(post(route + "/9/cancel"));

        // Assert
        list.andExpect(status().isUnauthorized());
        cancel.andExpect(status().isUnauthorized());
        verifyNoInteractions(orderService);
    }

    private static OrderResponse order() {
        var now = Instant.parse("2026-12-09T12:00:00Z");
        return new OrderResponse(9L, 4L, "Mercado", new BigDecimal("10.00"), new BigDecimal("1.000"),
                OrderStatus.PENDING, null, now, now);
    }

    private static CustomerResponse customer() {
        var now = Instant.parse("2026-12-08T12:00:00Z");
        return new CustomerResponse(4L, "Mercado Central", "Rua A, 100", new BigDecimal("-23.500000"),
                new BigDecimal("-46.600000"), true, now, now);
    }

    private static DriverResponse driver() {
        var now = Instant.parse("2026-12-06T12:00:00Z");
        return new DriverResponse(3L, 7L, "pedro@atlasroute.com", "Pedro", "12345678901", true, now, now);
    }

    private static VehicleResponse vehicle() {
        var now = Instant.parse("2026-12-06T12:00:00Z");
        return new VehicleResponse(1L, "ABC1234", new BigDecimal("1000.00"), new BigDecimal("10.000"), true, now, now);
    }

    private String bearer(Long id, Role role) {
        return "Bearer " + jwtService.issue(user(id, role)).value();
    }

    /** Token emitido 2 horas atrás, com validade de 1 hora. */
    private String expiredToken() {
        var twoHoursAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        return new JwtService(jwtEncoder, jwtDecoder, jwtProperties, twoHoursAgo).issue(user(7L, Role.ADMIN)).value();
    }

    /** Token válido e assinado com a nossa chave, com o claim role ausente (null) ou arbitrário. */
    private String tokenWithClaims(Long id, String role) {
        return tokenWithSubject(String.valueOf(id), role);
    }

    private String tokenWithSubject(String subject, String role) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofHours(1)));
        if (subject != null) {
            claims.subject(subject);
        }
        if (role != null) {
            claims.claim(JwtService.CLAIM_ROLE, role);
        }
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static User user(Long id, Role role) {
        var user = new User("Pedro", "pedro@atlasroute.com", "hash", role, Instant.now());
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
