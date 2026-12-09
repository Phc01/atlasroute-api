package com.atlasroute.api.order;

import com.atlasroute.api.web.PageLimits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Pedidos", description = "Cadastro de pedidos. Leitura para qualquer perfil, escrita só ADMIN")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra um pedido (nasce PENDING). Só ADMIN")
    @ApiResponse(responseCode = "201", description = "Pedido cadastrado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Cliente não encontrado")
    @ApiResponse(responseCode = "409", description = "Cliente inativo")
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody OrderRequest request) {
        OrderResponse created = orderService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista os pedidos (paginado, sempre ordenado por id)")
    @ApiResponse(responseCode = "200", description = "Página de pedidos")
    @ApiResponse(responseCode = "400", description = "page, size, status ou customerId inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    public PagedModel<OrderResponse> list(
            @Parameter(description = "Página, começando em 0 (máximo " + PageLimits.MAX_PAGE + ")")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "deve ser maior ou igual a 0")
            @Max(value = PageLimits.MAX_PAGE, message = "deve ser no máximo " + PageLimits.MAX_PAGE) int page,
            @Parameter(description = "Itens por página (1 a " + PageLimits.MAX_SIZE + ")")
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "deve ser no mínimo 1")
            @Max(value = PageLimits.MAX_SIZE, message = "deve ser no máximo " + PageLimits.MAX_SIZE) int size,
            @Parameter(description = "Filtra pelo status; ausente: todos")
            @RequestParam(required = false) OrderStatus status,
            @Parameter(description = "Filtra pelo cliente; ausente: todos")
            @RequestParam(required = false) @Positive(message = "deve ser maior que 0") Long customerId) {
        return new PagedModel<>(orderService.list(page, size, status, customerId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um pedido pelo id")
    @ApiResponse(responseCode = "200", description = "Pedido encontrado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "404", description = "Pedido não encontrado")
    public OrderResponse findById(@PathVariable Long id) {
        return orderService.findById(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza cliente, peso, volume e observação de um pedido pendente. Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Pedido atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Pedido ou cliente não encontrado")
    @ApiResponse(responseCode = "409", description = "Pedido não está pendente, cliente inativo ou edição concorrente")
    public OrderResponse update(@PathVariable Long id, @Valid @RequestBody OrderRequest request) {
        return orderService.update(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cancela um pedido pendente (não apaga o registro). Só ADMIN")
    @ApiResponse(responseCode = "200", description = "Pedido cancelado")
    @ApiResponse(responseCode = "401", description = "Sem token ou token inválido")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão")
    @ApiResponse(responseCode = "404", description = "Pedido não encontrado")
    @ApiResponse(responseCode = "409", description = "Pedido já escalado ou entregue, ou edição concorrente")
    public OrderResponse cancel(@PathVariable Long id) {
        return orderService.cancel(id);
    }
}
