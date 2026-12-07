package com.devtunde.posbackend.order.internal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VatCalculatorTests {

    @Test
    @DisplayName("Reverse VAT at the standard rate, half-up to whole kobo")
    void taxableLineAtStandardRate() {

        // 2,400,000 x 7.5 / 107.5 = 167,441.86 ->167,442
        assertThat(VatCalculator.vatKobo(2_400_000L,
                7.5)).isEqualTo(167_442L);

        // 1,200,000 x 7.5 / 107.5 = 83,720.93 -> 83,721
        assertThat(VatCalculator.vatKobo(1_200_000L,
                7.5)).isEqualTo(83_721L);
    }

    @Test
    @DisplayName("Exact divisions land exactly")
    void halfUpBoundary() {

        assertThat(VatCalculator.vatKobo(1_075_000L,
                7.5)).isEqualTo(75_000L);

        assertThat(VatCalculator.vatKobo(1_182_500L,
                7.5)).isEqualTo(82_500L);
    }

    @Test
    @DisplayName("An exempt line carries no VAT")
    void exemptLineIsZero() {

        assertThat(VatCalculator.vatKobo(1_200_000L, 7.5,
                true)).isEqualTo(0L);
    }
}
