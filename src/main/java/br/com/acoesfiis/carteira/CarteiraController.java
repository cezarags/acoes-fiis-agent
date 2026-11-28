package br.com.acoesfiis.carteira;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * API REST da carteira.
 *
 * <p>Compra e venda são modeladas como sub-recursos ({@code POST /compras},
 * {@code POST /vendas}) e não como {@code PUT /posicoes/{ticker}} com a quantidade
 * final. O cliente diz <i>o que aconteceu</i> (comprei 100 a R$ 10) e o servidor
 * calcula o novo estado; assim a regra do preço médio fica em um só lugar.
 */
@RestController
@RequestMapping("/api/carteiras")
class CarteiraController {

    private final CarteiraService service;

    CarteiraController(CarteiraService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<CarteiraDetalhe> criar(@Valid @RequestBody NovaCarteira requisicao) {
        CarteiraDetalhe carteira = service.criar(requisicao.nome());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}").buildAndExpand(carteira.id()).toUri();
        return ResponseEntity.created(location).body(carteira);
    }

    @GetMapping
    List<CarteiraDetalhe> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    CarteiraDetalhe buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping("/{id}/compras")
    CarteiraDetalhe comprar(@PathVariable Long id, @Valid @RequestBody Compra compra) {
        return service.registrarCompra(id, compra.ticker(), compra.quantidade(), compra.preco());
    }

    @PostMapping("/{id}/vendas")
    CarteiraDetalhe vender(@PathVariable Long id, @Valid @RequestBody Venda venda) {
        return service.registrarVenda(id, venda.ticker(), venda.quantidade());
    }

    record NovaCarteira(@NotBlank @Size(max = 100) String nome) {
    }

    record Compra(
        @NotBlank String ticker,
        @NotNull @Positive Long quantidade,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal preco) {
    }

    record Venda(@NotBlank String ticker, @NotNull @Positive Long quantidade) {
    }
}
