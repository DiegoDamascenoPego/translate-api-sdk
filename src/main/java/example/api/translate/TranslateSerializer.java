package example.api.translate;

import java.io.IOException;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.env.Environment;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class TranslateSerializer extends JsonSerializer<Object> {

    private final TranslationsService service;
    private final Environment environment;

    public TranslateSerializer(final TranslationsService service, Environment environment) {
        this.service = service;
        this.environment = environment;
    }

    @Override
    public void serialize(final Object value, final JsonGenerator gen, final SerializerProvider provider)
        throws IOException {

        if (value == null) {
            gen.writeNull();
            return;
        }

        final boolean enabled = Boolean.parseBoolean(environment.getProperty("translate.enable", "true"));

        // Se tradução estiver desativada, delega tudo imediatamente para o serializer padrão
        if (!enabled) {
            provider.defaultSerializeValue(value, gen);
            return;
        }

        final Locale locale = LocaleContextHolder.getLocale();

        if (value instanceof String s) {
            gen.writeString(translate(s, locale));

        } else if (value instanceof Map<?, ?> map) {
            serializeMap(map, gen, provider, locale);

        } else {
            // fallback: delegate to default serializer
            provider.defaultSerializeValue(value, gen);
        }
    }

    // -------------------------------------------------------------------------
    // Map serialization
    // Trata campos No-Code
    // -------------------------------------------------------------------------
    // Exemplo de estrutura suportada:
    //
    // {
    //   "additionalAttributes": {
    //     "profissao": "Analista",
    //     "estadoCivil": {
    //       "label": "Casado",
    //       "value": "casado"
    //     },
    //     "canaisDeComunicação": [
    //       {
    //         "label": "Rede Sociais",
    //         "value": "rede_sociais"
    //       },
    //       {
    //         "label": "Jornais",
    //         "value": "jornais"
    //       }
    //     ],
    //     "concordaComAsInformações": true
    //   }
    // }
    // -------------------------------------------------------------------------
    // -------------------------------------------------------------------------
    private void serializeMap(final Map<?, ?> map, final JsonGenerator gen, final SerializerProvider provider,
        final Locale locale) throws IOException {

        gen.writeStartObject();

        for (final Map.Entry<?, ?> entry : map.entrySet()) {
            gen.writeFieldName(String.valueOf(entry.getKey()));
            serializeMapValue(entry.getValue(), gen, provider, locale);
        }

        gen.writeEndObject();
    }

    private void serializeMapValue(final Object value, final JsonGenerator gen, final SerializerProvider provider,
        final Locale locale) throws IOException {

        switch (value) {
            case null -> gen.writeNull();
            case String s -> gen.writeString(translate(s, locale));
            case Map<?, ?> nested -> {
                @SuppressWarnings("unchecked")
                final Map<String, Object> nestedMap = (Map<String, Object>) nested;
                final boolean isLabelValue = nestedMap.containsKey("label") || nestedMap.containsKey("value");

                if (isLabelValue) {
                    serializeLabelValueObject(nestedMap, gen, locale);
                } else {
                    serializeMap(nested, gen, provider, locale);
                }
            }
            case Collection<?> collection -> {
                gen.writeStartArray();
                for (final Object element : collection) {
                    serializeMapValue(element, gen, provider, locale);
                }
                gen.writeEndArray();
            }
            default ->
                // boolean, number, etc. — delegate to default serializer
                provider.defaultSerializeValue(value, gen);
        }
    }

    /**
     * Serializes a {@code {"label": "...", "value": "..."}} object translating only the {@code label} field
     * and keeping {@code value} as-is.
     */
    private void serializeLabelValueObject(final Map<String, Object> map, final JsonGenerator gen,
        final Locale locale) throws IOException {

        gen.writeStartObject();
        for (final Map.Entry<String, Object> entry : map.entrySet()) {
            gen.writeFieldName(entry.getKey());
            final Object v = entry.getValue();
            if ("label".equals(entry.getKey()) && v instanceof String s) {
                // Traduz apenas o campo label
                gen.writeString(translate(s, locale));
            } else if (v instanceof String s) {
                // Para outros campos string (como "value"), mantém o valor original
                gen.writeString(s);
            } else if (v == null) {
                gen.writeNull();
            } else {
                gen.writeObject(v);
            }
        }
        gen.writeEndObject();
    }

    private String translate(final String term, final Locale locale) {
        return service.translation(term, locale).orElse(term);
    }
}
