package br.com.acoesfiis.coleta;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface IndicadorFundamentalistaRepository extends JpaRepository<IndicadorFundamentalista, Long> {

    boolean existsByAtivoIdAndDataReferenciaAndFonte(Long ativoId, LocalDate dataReferencia, String fonte);

    /** Usado pelo preço-teto (Graham): a fotografia mais recente do ativo. */
    Optional<IndicadorFundamentalista> findFirstByAtivoIdOrderByDataReferenciaDescIdDesc(Long ativoId);
}
