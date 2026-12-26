package in.lekhai.salesinvoice.repository;

import java.math.BigDecimal;

public record SalesInvoiceRegisterTotals(
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal netAmount
) {
}
