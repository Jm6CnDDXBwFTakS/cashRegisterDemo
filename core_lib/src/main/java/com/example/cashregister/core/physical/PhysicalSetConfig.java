package com.example.cashregister.core.physical;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Collections;
import java.util.Currency;
import java.util.List;

/**
 * One physical set file as Jackson reads it, e.g. {@code {"currency": "USD", "pieces": [{"name": "penny",
 * "unitValue": 1}, ...]}}; the files together make the {@link PhysicalSetMap}, which decides which currencies and
 * pieces are supported.
 */
@Getter(AccessLevel.PACKAGE)
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PACKAGE)
final class PhysicalSetConfig {
    /**
     * The currency, e.g. USD.
     */
    private Currency currency;
    /**
     * The coins and notes of the currency, each a unit value and a name, e.g. 25 and "quarter" for USD.
     */
    private List<UnitValueAndName> pieces = Collections.emptyList();
}
