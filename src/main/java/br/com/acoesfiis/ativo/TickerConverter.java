package br.com.acoesfiis.ativo;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Ensina o JPA a gravar um {@link Ticker} como VARCHAR e a ler de volta. */
@Converter(autoApply = true)
class TickerConverter implements AttributeConverter<Ticker, String> {

    @Override
    public String convertToDatabaseColumn(Ticker ticker) {
        return ticker == null ? null : ticker.valor();
    }

    @Override
    public Ticker convertToEntityAttribute(String valor) {
        return valor == null ? null : new Ticker(valor);
    }
}
