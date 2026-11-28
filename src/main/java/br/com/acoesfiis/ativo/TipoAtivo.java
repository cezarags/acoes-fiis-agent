package br.com.acoesfiis.ativo;

/**
 * Classe do ativo. Gravado no banco pelo nome ({@code EnumType.STRING}), nunca pela
 * posição: se alguém inserir um valor novo no meio do enum, os dados antigos não mudam
 * de significado.
 */
public enum TipoAtivo {
    ACAO,
    FII
}
