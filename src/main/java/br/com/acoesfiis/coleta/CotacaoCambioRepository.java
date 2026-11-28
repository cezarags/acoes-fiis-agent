package br.com.acoesfiis.coleta;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface CotacaoCambioRepository extends JpaRepository<CotacaoCambio, Long> {

    boolean existsByParAndMomentoCotacaoAndFonte(String par, Instant momentoCotacao, String fonte);

    Optional<CotacaoCambio> findFirstByParOrderByMomentoCotacaoDesc(String par);
}
