package br.com.acoesfiis.ativo;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ProventoRepository extends JpaRepository<Provento, Long> {

    boolean existsByAtivoAndTipoAndDataCom(Ativo ativo, TipoProvento tipo, LocalDate dataCom);

    List<Provento> findByAtivoOrderByDataComDesc(Ativo ativo);

    List<Provento> findByAtivoAndDataComGreaterThanEqualOrderByDataComAsc(Ativo ativo, LocalDate desde);
}
