package br.com.acoesfiis.qualidade;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface DemonstrativoAnualRepository extends JpaRepository<DemonstrativoAnual, Long> {

    boolean existsByAtivoIdAndAno(Long ativoId, int ano);

    List<DemonstrativoAnual> findByAtivoIdOrderByAnoDesc(Long ativoId);
}
