package br.com.acoesfiis.coleta;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

interface IndicadorFundamentalistaRepository extends JpaRepository<IndicadorFundamentalista, Long> {

    boolean existsByAtivoIdAndDataReferenciaAndFonte(Long ativoId, LocalDate dataReferencia, String fonte);
}
