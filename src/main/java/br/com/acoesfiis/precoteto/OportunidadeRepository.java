package br.com.acoesfiis.precoteto;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface OportunidadeRepository extends JpaRepository<Oportunidade, Long> {

    Optional<Oportunidade> findByAtivoIdAndDataPregao(Long ativoId, LocalDate dataPregao);

    /** Mais recentes primeiro; no mesmo pregão, a maior margem primeiro. */
    List<Oportunidade> findByDataPregaoGreaterThanEqualOrderByDataPregaoDescMargemPercentualDesc(LocalDate desde);
}
