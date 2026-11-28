package br.com.acoesfiis.precoteto;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PrecoTetoRepository extends JpaRepository<PrecoTeto, Long> {

    Optional<PrecoTeto> findByAtivoIdAndDataCalculo(Long ativoId, LocalDate dataCalculo);

    Optional<PrecoTeto> findFirstByAtivoIdOrderByDataCalculoDesc(Long ativoId);

    /**
     * O cálculo mais recente de cada ativo. A subconsulta correlacionada acha a maior
     * data por ativo; a UNIQUE (ativo_id, data_calculo) faz dela uma busca por índice.
     */
    @Query("""
        select p from PrecoTeto p
        where p.dataCalculo = (select max(p2.dataCalculo) from PrecoTeto p2 where p2.ativoId = p.ativoId)
        order by p.ativoId""")
    List<PrecoTeto> findMaisRecentesDeCadaAtivo();
}
