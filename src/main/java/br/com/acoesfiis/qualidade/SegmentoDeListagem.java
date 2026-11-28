package br.com.acoesfiis.qualidade;

/**
 * Segmento de listagem da B3. Quanto mais alto, mais regras de governança a empresa
 * se obriga a cumprir (proteção ao minoritário, conselho independente, transparência).
 *
 * <ul>
 *   <li>{@link #NOVO_MERCADO}: só ações ordinárias (com voto) e tag along de 100%.</li>
 *   <li>{@link #NIVEL_2}: permite preferenciais, mas com tag along de 100%.</li>
 *   <li>{@link #NIVEL_1}: exige mais transparência, sem as proteções de controle.</li>
 *   <li>{@link #TRADICIONAL}: só o mínimo exigido pela lei e pela CVM.</li>
 * </ul>
 */
public enum SegmentoDeListagem {
    NOVO_MERCADO,
    NIVEL_2,
    NIVEL_1,
    TRADICIONAL
}
