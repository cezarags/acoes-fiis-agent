package br.com.acoesfiis.qualidade;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface IndicadorFiiRepository extends JpaRepository<IndicadorFii, Long> {

    boolean existsByAtivoIdAndDataReferencia(Long ativoId, LocalDate dataReferencia);

    Optional<IndicadorFii> findFirstByAtivoIdOrderByDataReferenciaDesc(Long ativoId);
}
