package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;

/**
 * Um jeito de estimar o preço-teto (padrão <b>Strategy</b>, como os critérios de
 * qualidade). A {@link CalculadoraDePrecoTeto} recebe todos por injeção; um método novo
 * (fluxo de caixa descontado, por exemplo) é uma classe nova, sem mexer nas outras.
 */
interface MetodoDePrecoTeto {

    MetodoDeValuation metodo();

    boolean aplicaA(TipoAtivo tipo);

    Estimativa estimar(InsumosDoAtivo insumos);
}
