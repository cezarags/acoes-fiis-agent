package br.com.acoesfiis.coleta;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface CotacaoIntradiariaRepository extends JpaRepository<CotacaoIntradiaria, Long> {

    boolean existsByAtivoIdAndMomentoCotacaoAndFonte(Long ativoId, Instant momentoCotacao, String fonte);

    /** Usado pelas oportunidades: o preço mais recente do ativo. */
    Optional<CotacaoIntradiaria> findFirstByAtivoIdOrderByMomentoCotacaoDesc(Long ativoId);
}
