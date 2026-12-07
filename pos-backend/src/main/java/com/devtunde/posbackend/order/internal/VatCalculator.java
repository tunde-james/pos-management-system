package com.devtunde.posbackend.order.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class VatCalculator {

    public static long vatKobo(long lineTotalKobo, double
            ratePercent) {
        return vatKobo(lineTotalKobo, ratePercent, false);
    }

    public static long vatKobo(long lineTotalKobo, double
            ratePercent, boolean taxExempt) {

        if (taxExempt) {
            return 0L;
        }

        // Reverse VAT: the printed total already contains the tax,
        // so vat = total x rate / (100 + rate), half-up to whole kobo.
        return BigDecimal.valueOf(lineTotalKobo)
                .multiply(BigDecimal.valueOf(ratePercent))
                .divide(BigDecimal.valueOf(100 + ratePercent), 0, RoundingMode.HALF_UP)
                .longValue();
    }
}
