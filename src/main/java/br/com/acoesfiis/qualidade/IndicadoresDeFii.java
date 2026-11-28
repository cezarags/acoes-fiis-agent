package br.com.acoesfiis.qualidade;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura pública dos indicadores de FII para outros módulos.
 *
 * <p>Por que um serviço novo e não tornar o {@link IndicadorFiiRepository} público?
 * Porque o repositório devolve a entidade JPA, e quem a recebe poderia alterá-la ou
 * depender do mapeamento. Aqui o contrato é um record imutável e só de leitura.
 */
@Service
@Transactional(readOnly = true)
public class IndicadoresDeFii {

    private final IndicadorFiiRepository repository;

    IndicadoresDeFii(IndicadorFiiRepository repository) {
        this.repository = repository;
    }

    /** VP por cota do relatório mais recente, se houver algum. */
    public Optional<ValorPatrimonialPorCota> valorPatrimonialMaisRecente(Long ativoId) {
        return repository.findFirstByAtivoIdOrderByDataReferenciaDesc(ativoId)
            .map(i -> new ValorPatrimonialPorCota(i.getDataReferencia(), i.getValorPatrimonialPorCota(), i.getFonte()));
    }
}
