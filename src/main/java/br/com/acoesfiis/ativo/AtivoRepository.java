package br.com.acoesfiis.ativo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** O Spring Data gera a implementação em tempo de execução a partir do nome dos métodos. */
interface AtivoRepository extends JpaRepository<Ativo, Long> {

    Optional<Ativo> findByTicker(Ticker ticker);

    boolean existsByTicker(Ticker ticker);

    List<Ativo> findAllByOrderByTickerAsc();

    List<Ativo> findByTipoOrderByTickerAsc(TipoAtivo tipo);
}
