package br.com.acoesfiis.alerta;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface AlertaEnviadoRepository extends JpaRepository<AlertaEnviado, Long> {

    /** Deduplicação: este ativo, neste pregão, já passou por este canal? */
    boolean existsByTickerAndDataPregaoAndCanal(String ticker, LocalDate dataPregao, String canal);

    /** Intervalo mínimo: houve um envio de verdade deste ativo neste canal depois de {@code desde}? */
    boolean existsByTickerAndCanalAndStatusAndConcluidoEmAfter(String ticker, String canal, StatusDoAlerta status,
                                                               Instant desde);

    List<AlertaEnviado> findTop50ByOrderByCriadoEmDescIdDesc();
}
