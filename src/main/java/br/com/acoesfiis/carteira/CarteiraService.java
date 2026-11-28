package br.com.acoesfiis.carteira;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.RecursoNaoEncontradoException;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso da carteira.
 *
 * <p>Repare que este serviço depende de {@link AtivoService} (a API pública do módulo
 * {@code ativo}), e não de {@code AtivoRepository}. É isso que mantém a fronteira entre
 * os módulos: o compilador nem deixaria, porque o repositório é package-private.
 *
 * <p>Não há chamada a {@code save()} nas compras e vendas: a carteira foi carregada
 * dentro da transação, então o Hibernate detecta as alterações (dirty checking) e grava
 * tudo no commit.
 */
@Service
@Transactional(readOnly = true)
public class CarteiraService {

    private final CarteiraRepository repository;
    private final AtivoService ativoService;

    CarteiraService(CarteiraRepository repository, AtivoService ativoService) {
        this.repository = repository;
        this.ativoService = ativoService;
    }

    @Transactional
    public CarteiraDetalhe criar(String nome) {
        String nomeLimpo = nome.strip();
        if (repository.existsByNome(nomeLimpo)) {
            throw new ConflitoException("Já existe uma carteira chamada '%s'.".formatted(nomeLimpo));
        }
        return detalhar(repository.save(new Carteira(nomeLimpo)));
    }

    public List<CarteiraDetalhe> listar() {
        return repository.findAllByOrderByNomeAsc().stream().map(this::detalhar).toList();
    }

    public CarteiraDetalhe buscar(Long id) {
        return detalhar(carregar(id));
    }

    @Transactional
    public CarteiraDetalhe registrarCompra(Long carteiraId, String ticker, long quantidade, BigDecimal preco) {
        Carteira carteira = carregar(carteiraId);
        AtivoResumo ativo = ativoService.buscarPorTicker(ticker);
        carteira.registrarCompra(ativo.id(), quantidade, preco);
        // flush antecipado: gera os ids das posições novas e dispara constraints do banco
        // aqui dentro, onde o erro ainda é tratado como erro desta operação.
        repository.flush();
        return detalhar(carteira);
    }

    @Transactional
    public CarteiraDetalhe registrarVenda(Long carteiraId, String ticker, long quantidade) {
        Carteira carteira = carregar(carteiraId);
        AtivoResumo ativo = ativoService.buscarPorTicker(ticker);
        if (!carteira.registrarVenda(ativo.id(), quantidade)) {
            throw new RegraDeNegocioException("A carteira não possui %s.".formatted(ativo.ticker()));
        }
        repository.flush();
        return detalhar(carteira);
    }

    private Carteira carregar(Long id) {
        return repository.findWithPosicoesById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Carteira %d não encontrada.".formatted(id)));
    }

    private CarteiraDetalhe detalhar(Carteira carteira) {
        List<Posicao> posicoes = carteira.getPosicoes();
        // Uma consulta para todos os ativos da carteira, não uma por posição (evita N+1).
        Map<Long, AtivoResumo> ativos = ativoService.buscarPorIds(
            posicoes.stream().map(Posicao::getAtivoId).toList());

        List<CarteiraDetalhe.Item> itens = posicoes.stream()
            .map(posicao -> item(posicao, ativos.get(posicao.getAtivoId())))
            .sorted(Comparator.comparing(CarteiraDetalhe.Item::ticker))
            .toList();

        return new CarteiraDetalhe(carteira.getId(), carteira.getNome(), carteira.getCriadaEm(),
            carteira.custoTotal(), itens);
    }

    private static CarteiraDetalhe.Item item(Posicao posicao, AtivoResumo ativo) {
        return new CarteiraDetalhe.Item(ativo.ticker(), ativo.nome(), ativo.tipo(), ativo.controleEstatal(),
            ativo.alertas(), posicao.getQuantidade(), posicao.getPrecoMedio(), posicao.custoTotal());
    }
}
