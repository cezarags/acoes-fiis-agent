package br.com.acoesfiis.coleta.provedor.brapi;

import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.resiliencia.Espera;
import br.com.acoesfiis.coleta.resiliencia.LimitadorDeTaxa;
import br.com.acoesfiis.coleta.resiliencia.Retentativa;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Monta o adaptador da brapi. É o único lugar que sabe qual implementação da porta
 * está em uso: para trocar de fonte, troca-se este bean.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BrapiProperties.class)
class BrapiConfig {

    @Bean
    ProvedorDeDadosDeMercado brapiProvedor(RestClient.Builder builder, BrapiProperties propriedades, Clock relogio) {
        // Timeouts explícitos: sem eles, uma conexão pendurada trava o job para sempre,
        // e como o agendador usa uma thread só, trava todos os outros jobs também.
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(propriedades.timeoutConexao()).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(propriedades.timeoutLeitura());

        Espera espera = Espera.real();
        Retentativa retentativa = new Retentativa(propriedades.tentativas(), propriedades.esperaInicial(),
            propriedades.esperaMaxima(), espera, () -> ThreadLocalRandom.current().nextDouble());
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(propriedades.requisicoesPorMinuto(), relogio, espera);

        RestClient http = BrapiProvedor.criarRestClient(builder.requestFactory(fabrica), propriedades);
        return new BrapiProvedor(http, retentativa, limitador, relogio, propriedades.ativosPorRequisicao());
    }
}
