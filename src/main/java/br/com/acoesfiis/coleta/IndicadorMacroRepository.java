package br.com.acoesfiis.coleta;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface IndicadorMacroRepository extends JpaRepository<IndicadorMacro, Long> {

    boolean existsBySerieAndDataReferenciaAndFonte(String serie, LocalDate dataReferencia, String fonte);

    Optional<IndicadorMacro> findFirstBySerieOrderByDataReferenciaDesc(String serie);
}
