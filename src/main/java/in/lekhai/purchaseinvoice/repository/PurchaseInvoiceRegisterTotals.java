package in.lekhai.purchaseinvoice.repository;

import java.math.BigDecimal;

public record PurchaseInvoiceRegisterTotals(
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal cessAmount,
        BigDecimal netAmount,
        BigDecimal tdsAmount
) {
}
