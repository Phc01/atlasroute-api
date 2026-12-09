package com.atlasroute.api.customer;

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
@RequestMapping("/api/v1/customers")
@Tag(name = "Clientes", description = "Cadastro de clientes (pontos de entrega). Leitura para qualquer perfil, escrita só ADMIN")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra um cliente. Só ADMIN")
    @ApiResponse(responseCode = "201", description = "Cliente cadastrado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse created = customerService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista os clientes (paginado, sempre ordenado por id)")
    @ApiResponse(responseCode = "200", description = "Página de clientes")
    @ApiResponse(responseCode = "400", description = "page, size ou active inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    public PagedModel<CustomerResponse> list(
            @Parameter(description = "Página, começando em 0 (máximo " + PageLimits.MAX_PAGE + ")")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "deve ser maior ou igual a 0")
            @Max(value = PageLimits.MAX_PAGE, message = "deve ser no máximo " + PageLimits.MAX_PAGE) int page,
            @Parameter(description = "Itens por página (1 a " + PageLimits.MAX_SIZE + ")")
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "deve ser no mínimo 1")
            @Max(value = PageLimits.MAX_SIZE, message = "deve ser no máximo " + PageLimits.MAX_SIZE) int size,
            @Parameter(description = "true: só ativos; false: só inativos; ausente: todos")
            @RequestParam(required = false) Boolean active) {
        return new PagedModel<>(customerService.list(page, size, active));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um cliente pelo id")
    @ApiResponse(responseCode = "200", description = "Cliente encontrado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    public CustomerResponse findById(@PathVariable Long id) {
        return customerService.findById(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza nome, endereço e coordenadas. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Cliente atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return customerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Inativa o cliente (não apaga o registro). Só ADMIN")
    @ApiResponse(responseCode = "204", description = "Cliente inativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    public void deactivate(@PathVariable Long id) {
        customerService.deactivate(id);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reativa um cliente inativo. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Cliente ativo")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    public CustomerResponse activate(@PathVariable Long id) {
        return customerService.activate(id);
    }
}
