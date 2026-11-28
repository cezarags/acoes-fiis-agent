package br.com.acoesfiis.ativo;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface CotacaoRepository extends JpaRepository<Cotacao, Long> {

    boolean existsByAtivoAndDataPregao(Ativo ativo, LocalDate dataPregao);

    List<Cotacao> findByAtivoAndDataPregaoBetweenOrderByDataPregaoAsc(Ativo ativo, LocalDate de, LocalDate ate);

    /** "First" + "OrderBy...Desc" vira {@code ORDER BY data_pregao DESC LIMIT 1}. */
    Optional<Cotacao> findFirstByAtivoOrderByDataPregaoDesc(Ativo ativo);
}
