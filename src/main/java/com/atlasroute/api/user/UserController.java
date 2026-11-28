package com.atlasroute.api.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Usuários", description = "Dados do usuário logado e listagem (ADMIN)")
public class UserController {

    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_PAGE = Integer.MAX_VALUE / MAX_PAGE_SIZE - 1;

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Dados do usuário dono do token")
    @ApiResponse(responseCode = "200", description = "Usuário logado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    public UserResponse me(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return userService.findById(Long.valueOf(jwt.getSubject()));
    }

    /** Só página e tamanho: a ordenação é sempre por id (ver {@link UserService#list}). */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lista os usuários (paginado, sempre ordenado por id). Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Página de usuários")
    @ApiResponse(responseCode = "400", description = "page ou size fora dos limites")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    public PagedModel<UserResponse> list(
            @Parameter(description = "Página, começando em 0 (máximo " + MAX_PAGE + ")")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "deve ser maior ou igual a 0")
            @Max(value = MAX_PAGE, message = "deve ser no máximo " + MAX_PAGE) int page,
            @Parameter(description = "Itens por página (1 a " + MAX_PAGE_SIZE + ")")
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "deve ser no mínimo 1")
            @Max(value = MAX_PAGE_SIZE, message = "deve ser no máximo " + MAX_PAGE_SIZE) int size) {
        return new PagedModel<>(userService.list(page, size));
    }
}
