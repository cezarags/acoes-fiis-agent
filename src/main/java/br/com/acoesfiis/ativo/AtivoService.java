package br.com.acoesfiis.ativo;

import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.RecursoNaoEncontradoException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso do catálogo de ativos. É também a <b>porta de entrada pública</b> do
 * módulo: outros módulos chamam este serviço, nunca o repositório.
 *
 * <p>{@code @Transactional(readOnly = true)} na classe deixa leitura como padrão; os
 * métodos que escrevem sobrescrevem com {@code @Transactional}. Em leitura o Hibernate
 * pula a verificação de alterações (dirty checking), o que economiza trabalho.
 */
@Service
@Transactional(readOnly = true)
public class AtivoService {

    private final AtivoRepository repository;

    AtivoService(AtivoRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public AtivoResumo cadastrar(String ticker, String nome, TipoAtivo tipo, String cnpj,
                                ControleEstatal controleEstatal) {
        Ticker codigo = Ticker.of(ticker);
        if (repository.existsByTicker(codigo)) {
            throw new ConflitoException("O ativo %s já está cadastrado.".formatted(codigo));
        }
        return repository.save(new Ativo(codigo, nome.strip(), tipo, cnpj, controleEstatal)).resumo();
    }

    public AtivoResumo buscarPorTicker(String ticker) {
        return buscarEntidade(Ticker.of(ticker)).resumo();
    }

    public List<AtivoResumo> listar(TipoAtivo tipo) {
        List<Ativo> ativos = tipo == null
            ? repository.findAllByOrderByTickerAsc()
            : repository.findByTipoOrderByTickerAsc(tipo);
        return ativos.stream().map(Ativo::resumo).toList();
    }

    /**
     * Busca vários ativos de uma vez (uma única consulta com IN). Existe para que quem
     * monta uma lista, como a carteira, não faça uma consulta por item (problema N+1).
     */
    public Map<Long, AtivoResumo> buscarPorIds(Collection<Long> ids) {
        return repository.findAllById(ids).stream()
            .map(Ativo::resumo)
            .collect(Collectors.toMap(AtivoResumo::id, Function.identity()));
    }

    /** Uso interno do módulo (cotações e proventos precisam da entidade para a FK). */
    Ativo buscarEntidade(Ticker ticker) {
        return repository.findByTicker(ticker)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Ativo %s não encontrado.".formatted(ticker)));
    }
}
