package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * One piece of a physical set file: its name and its value in minor units, e.g. "quarter" and 25 for USD; mapped to a
 * {@link PhysicalCurrency} once the file is valid.
 */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@Getter(AccessLevel.PACKAGE)
@Setter(AccessLevel.PACKAGE)
@ToString
final class UnitValueAndName {
    /**
     * The name, e.g. {@code quarter}.
     */
    @lombok.NonNull
    private String name;
    /**
     * The value in minor units, e.g. 25.
     */
    @lombok.NonNull
    private UnitValue unitValue;

    /**
     * Whether this piece's unit value is zero or negative.
     *
     * @return {@code true} when this unit value is non-positive; otherwise, {@code false}.
     */
    boolean isNonPositive() {
        return this.getUnitValue().isNonPositive();
    }
}
