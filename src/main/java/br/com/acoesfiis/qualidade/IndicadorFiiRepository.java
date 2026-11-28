package br.com.acoesfiis.qualidade;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface IndicadorFiiRepository extends JpaRepository<IndicadorFii, Long> {

    boolean existsByAtivoIdAndDataReferencia(Long ativoId, LocalDate dataReferencia);

    Optional<IndicadorFii> findFirstByAtivoIdOrderByDataReferenciaDesc(Long ativoId);

    /** Um ano de relatórios mensais: suficiente para achar o mais recente com cada dado. */
    List<IndicadorFii> findTop12ByAtivoIdOrderByDataReferenciaDesc(Long ativoId);
}
