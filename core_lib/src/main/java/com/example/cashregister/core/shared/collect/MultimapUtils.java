package com.example.cashregister.core.shared.collect;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collection;
import java.util.Map;

/**
 * Helpers for Guava {@link Multimap}, e.g. finding the currencies that more than one physical set file defines.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MultimapUtils {
    /**
     * Keeps only the keys that have more than one value, with all their values; e.g. {@code {USD=[a, b], EUR=[c]}}
     * gives {@code {USD=[a, b]}}.
     *
     * @param input The multimap to filter.
     * @param <TKey> The key type for the multimap.
     * @param <TValue> The value type for the multimap.
     *
     * @return An immutable multimap of the keys with more than one value.
     */
    public static <TKey, TValue> ImmutableMultimap<TKey, TValue> filterKeysWithMoreThanOneValue(
            final Multimap<TKey, TValue> input) {
        final ImmutableMultimap.Builder<TKey, TValue> builder = ImmutableMultimap.builder();
        input.asMap()
                .entrySet()
                .stream()
                .filter((final Map.Entry<TKey, Collection<TValue>> entry) -> {
                    return entry.getValue().size() > 1;
                })
                .forEach((final Map.Entry<TKey, Collection<TValue>> entry) -> {
                    builder.putAll(entry.getKey(), entry.getValue());
                })
                ;
        return builder.build();
    }
}
