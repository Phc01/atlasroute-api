package com.atlasroute.api.vehicle;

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
@RequestMapping("/api/v1/vehicles")
@Tag(name = "Veículos", description = "Cadastro de veículos. Leitura para qualquer perfil, escrita só ADMIN")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra um veículo. Só ADMIN")
    @ApiResponse(responseCode = "201", description = "Veículo cadastrado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "409", description = "Placa já cadastrada")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody VehicleRequest request) {
        VehicleResponse created = vehicleService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista os veículos (paginado, sempre ordenado por id)")
    @ApiResponse(responseCode = "200", description = "Página de veículos")
    @ApiResponse(responseCode = "400", description = "page, size ou active inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    public PagedModel<VehicleResponse> list(
            @Parameter(description = "Página, começando em 0 (máximo " + PageLimits.MAX_PAGE + ")")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "deve ser maior ou igual a 0")
            @Max(value = PageLimits.MAX_PAGE, message = "deve ser no máximo " + PageLimits.MAX_PAGE) int page,
            @Parameter(description = "Itens por página (1 a " + PageLimits.MAX_SIZE + ")")
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "deve ser no mínimo 1")
            @Max(value = PageLimits.MAX_SIZE, message = "deve ser no máximo " + PageLimits.MAX_SIZE) int size,
            @Parameter(description = "true: só ativos; false: só inativos; ausente: todos")
            @RequestParam(required = false) Boolean active) {
        return new PagedModel<>(vehicleService.list(page, size, active));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um veículo pelo id")
    @ApiResponse(responseCode = "200", description = "Veículo encontrado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado")
    public VehicleResponse findById(@PathVariable Long id) {
        return vehicleService.findById(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza placa e capacidades. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Veículo atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado")
    @ApiResponse(responseCode = "409", description = "Placa já cadastrada em outro veículo")
    public VehicleResponse update(@PathVariable Long id, @Valid @RequestBody VehicleRequest request) {
        return vehicleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Inativa o veículo (não apaga o registro). Só ADMIN")
    @ApiResponse(responseCode = "204", description = "Veículo inativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado")
    public void deactivate(@PathVariable Long id) {
        vehicleService.deactivate(id);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reativa um veículo inativo. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Veículo ativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado")
    public VehicleResponse activate(@PathVariable Long id) {
        return vehicleService.activate(id);
    }
}
