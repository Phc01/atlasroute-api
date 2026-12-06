package com.atlasroute.api.driver;

import com.atlasroute.api.web.PageLimits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/drivers")
@Tag(name = "Motoristas", description = "Cadastro de motoristas. ADMIN gerencia; DRIVER vê só o próprio cadastro")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra o motorista de um usuário DRIVER. Só ADMIN")
    @ApiResponse(responseCode = "201", description = "Motorista cadastrado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado")
    @ApiResponse(responseCode = "409", description = "Usuário não é DRIVER, já tem cadastro ou CNH repetida")
    public ResponseEntity<DriverResponse> create(@Valid @RequestBody DriverRequest request) {
        DriverResponse created = driverService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/me")
    @Operation(summary = "Cadastro de motorista do usuário dono do token")
    @ApiResponse(responseCode = "200", description = "Cadastro do motorista")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "404", description = "O usuário não tem cadastro de motorista")
    public DriverResponse me(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return driverService.findByUserId(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lista os motoristas (paginado, sempre ordenado por id). Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Página de motoristas")
    @ApiResponse(responseCode = "400", description = "page, size ou active inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    public PagedModel<DriverResponse> list(
            @Parameter(description = "Página, começando em 0 (máximo " + PageLimits.MAX_PAGE + ")")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "deve ser maior ou igual a 0")
            @Max(value = PageLimits.MAX_PAGE, message = "deve ser no máximo " + PageLimits.MAX_PAGE) int page,
            @Parameter(description = "Itens por página (1 a " + PageLimits.MAX_SIZE + ")")
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "deve ser no mínimo 1")
            @Max(value = PageLimits.MAX_SIZE, message = "deve ser no máximo " + PageLimits.MAX_SIZE) int size,
            @Parameter(description = "true: só ativos; false: só inativos; ausente: todos")
            @RequestParam(required = false) Boolean active) {
        return new PagedModel<>(driverService.list(page, size, active));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Busca um motorista pelo id. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Motorista encontrado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Motorista não encontrado")
    public DriverResponse findById(@PathVariable Long id) {
        return driverService.findById(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza nome e CNH (o usuário vinculado não muda). Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Motorista atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Motorista não encontrado")
    @ApiResponse(responseCode = "409", description = "CNH já cadastrada em outro motorista")
    public DriverResponse update(@PathVariable Long id, @Valid @RequestBody DriverUpdateRequest request) {
        return driverService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Inativa o motorista (não apaga o registro). Só ADMIN")
    @ApiResponse(responseCode = "204", description = "Motorista inativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Motorista não encontrado")
    public void deactivate(@PathVariable Long id) {
        driverService.deactivate(id);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reativa um motorista inativo. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Motorista ativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Motorista não encontrado")
    public DriverResponse activate(@PathVariable Long id) {
        return driverService.activate(id);
    }
}
