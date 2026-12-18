package com.example.cashregister.core.shared.mappers;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * The project's JSON {@link ObjectMapper} bean, configured for strict input and stable output.
 * <p>
 * Jackson 3 mappers are immutable and are configured once, through a builder, e.g.
 * {@code JsonMapper.builder().disable(StreamWriteFeature.AUTO_CLOSE_TARGET).build()}, rather than changed after
 * construction with {@code configure(...)} calls as in Jackson 2.
 */
@Configuration
public class ObjectMapperConfig {
    /**
     * Spring qualifier (bean name) of the JSON {@code ObjectMapper} bean; every injection point names it.
     * <p>
     * Why: in a Spring Boot web application, Boot creates its own {@code @Primary} JSON mapper as well, which ignores
     * unknown properties. Without the qualifier a parser would get that one, and {@code {"curency": "EUR", ...}} would
     * silently be read in the configured currency. Example, as a constructor parameter:
     * {@code @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper}.
     * A constructor parameter rather than {@code @Resource} on a field: that would set a {@code final} field through
     * reflection after construction, which newer JDKs warn about and will forbid.
     */
    public static final String JSON_OBJECT_MAPPER_QUALIFIER =
            "com.example.cashregister.core.shared.mappers.ObjectMapperConfig.jsonObjectMapper";

    /**
     * Creates the one instance; only Spring calls it.
     */
    public ObjectMapperConfig() {
    }

    /**
     * The JSON {@link ObjectMapper} bean; Jackson's defaults, except:
     * <ul>
     *     <li>{@link StreamWriteFeature#AUTO_CLOSE_TARGET} is disabled: writing a value must not close the caller's
     *     {@link java.io.Writer} or {@link java.io.OutputStream}; the caller that opened it closes it
     *     (see {@code CalculateChangeResultsWriter}, which writes and then closes its own writer).</li>
     *     <li>{@link MapperFeature#SORT_PROPERTIES_ALPHABETICALLY} is disabled: Jackson 3 enables it by default, while
     *     Jackson 2 did not. Disabling it keeps JSON output in declaration order (the format documented in the README),
     *     except where {@code @JsonPropertyOrder} specifies an order explicitly.</li>
     *     <li>{@link DeserializationFeature#FAIL_ON_UNKNOWN_PROPERTIES} is enabled: Jackson 3 disables it by default,
     *     while Jackson 2 enabled it. Input JSON with a misspelled or unexpected property (e.g. {@code "curency"}) must
     *     be rejected rather than silently ignored, since ignoring it would leave the intended field unset.</li>
     * </ul>
     * Other Jackson 3 default changes are kept, because they make parsing stricter, not looser:
     * {@link DeserializationFeature#FAIL_ON_TRAILING_TOKENS} (content after the JSON document is an error) and
     * {@link DeserializationFeature#FAIL_ON_NULL_FOR_PRIMITIVES} ({@code null} for a primitive field is an error).
     *
     * @return The {@link ObjectMapper} bean.
     */
    @Bean(JSON_OBJECT_MAPPER_QUALIFIER)
    public ObjectMapper jsonObjectMapper() {
        return JsonMapper.builder()
                .disable(StreamWriteFeature.AUTO_CLOSE_TARGET)
                .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build()
                ;
    }
}
