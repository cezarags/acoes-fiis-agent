package br.com.acoesfiis.coleta.provedor.brapi;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração da brapi, lida de {@code coleta.brapi.*} no application.yml.
 *
 * <p>Um record com {@code @ConfigurationProperties} dá configuração tipada e imutável:
 * um erro de digitação em "30s" falha ao subir a aplicação, e não às 3 da manhã no
 * meio de um job.
 *
 * @param token opcional. Sem token, a brapi só atende os tickers de teste (PETR4,
 *     VALE3, MGLU3, ITUB4). Vem da variável de ambiente {@code BRAPI_TOKEN} (ou
 *     {@code BRAPI_API_KEY}, o nome que os SDKs oficiais usam), nunca do código.
 * @param requisicoesPorMinuto limite que nós mesmos respeitamos, abaixo do da fonte.
 * @param ativosPorRequisicao quantos tickers vão em cada chamada ({@code symbols=A,B,C}).
 *     Depende do plano: gratuito 1, Startup 10, Pro 20. Mais ativos por chamada = menos
 *     requisições gastas da cota mensal.
 */
@ConfigurationProperties("coleta.brapi")
public record BrapiProperties(
    @DefaultValue("https://brapi.dev") String urlBase,
    String token,
    @DefaultValue("5s") Duration timeoutConexao,
    @DefaultValue("15s") Duration timeoutLeitura,
    @DefaultValue("20") int requisicoesPorMinuto,
    @DefaultValue("3") int tentativas,
    @DefaultValue("1s") Duration esperaInicial,
    @DefaultValue("30s") Duration esperaMaxima,
    @DefaultValue("1") int ativosPorRequisicao) {

    boolean temToken() {
        return token != null && !token.isBlank();
    }
}
