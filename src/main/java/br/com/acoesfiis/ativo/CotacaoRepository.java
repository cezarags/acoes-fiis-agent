package br.com.acoesfiis.ativo;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface CotacaoRepository extends JpaRepository<Cotacao, Long> {

    boolean existsByAtivoAndDataPregao(Ativo ativo, LocalDate dataPregao);

    List<Cotacao> findByAtivoAndDataPregaoBetweenOrderByDataPregaoAsc(Ativo ativo, LocalDate de, LocalDate ate);
}
