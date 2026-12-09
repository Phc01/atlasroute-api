package com.atlasroute.api.security;

import com.atlasroute.api.auth.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Regras de acesso da API.
 *
 * <ul>
 *   <li>Públicas: cadastro e login, Swagger, health e status. Nelas o header Authorization
 *       é ignorado (um token vencido não atrapalha o login).</li>
 *   <li>Todo o resto exige {@code Authorization: Bearer <jwt>}; o JWT é validado pelo
 *       {@code JwtDecoder} do {@code JwtConfig} (assinatura, expiração e emissor).</li>
 *   <li>O claim {@code role} vira a authority {@code ROLE_ADMIN}/{@code ROLE_DRIVER}, então
 *       {@code @PreAuthorize("hasRole('ADMIN')")} funciona nos controllers.</li>
 * </ul>
 *
 * <p>Stateless: sem sessão, sem CSRF (não há cookie de autenticação para ser explorado),
 * sem login por formulário nem HTTP Basic.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Rotas sem token. Cadastro e login listados um a um: uma rota futura em /api/v1/auth
     * (trocar senha, refresh) não fica pública por acidente.
     */
    static final String[] PUBLIC_ROUTES = {
            "/api/v1/auth/register", "/api/v1/auth/login",
            "/api/v1/status",
            "/actuator/health", "/actuator/health/**",
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
            "/error"
    };

    static final String[] ADMIN_WRITE_ROUTES = {
            "/api/v1/vehicles", "/api/v1/vehicles/**",
            "/api/v1/customers", "/api/v1/customers/**",
            "/api/v1/orders", "/api/v1/orders/**"
    };

    static final String[] AUTHENTICATED_READ_ROUTES = {
            "/api/v1/drivers/me"
    };

    static final String[] ADMIN_ROUTES = {
            "/api/v1/drivers", "/api/v1/drivers/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ProblemDetailSecurityHandler problemHandler) throws Exception {
        RequestMatcher publicRoutes = new OrRequestMatcher(Arrays.stream(PUBLIC_ROUTES)
                .map(pattern -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(pattern))
                .toList());
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(publicRoutes).permitAll()
                        .requestMatchers(HttpMethod.GET, AUTHENTICATED_READ_ROUTES).authenticated()
                        .requestMatchers(HttpMethod.HEAD, AUTHENTICATED_READ_ROUTES).authenticated()
                        .requestMatchers(ADMIN_ROUTES).hasRole("ADMIN")
                        .requestMatchers(adminWrites()).hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(ignoringPublicRoutes(publicRoutes))
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .build();
    }

    static RequestMatcher adminWrites() {
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        return new OrRequestMatcher(Arrays.stream(ADMIN_WRITE_ROUTES)
                .flatMap(pattern -> Stream.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)
                        .map(method -> (RequestMatcher) paths.matcher(method, pattern)))
                .toList());
    }

    /**
     * Nas rotas públicas o header Authorization é ignorado. Sem isso, um token vencido mandado
     * junto (o Swagger manda em toda chamada depois do "Authorize") daria 401 até no login.
     */
    static BearerTokenResolver ignoringPublicRoutes(RequestMatcher publicRoutes) {
        DefaultBearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
        return request -> publicRoutes.matches(request) ? null : defaultResolver.resolve(request);
    }

    /** Lê o perfil do claim {@code role} (o padrão do Spring leria {@code scope} com prefixo SCOPE_). */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(JwtService.CLAIM_ROLE);
        authorities.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
