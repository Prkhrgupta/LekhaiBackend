package in.lekhai.purchaseinvoice.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One Purchase Register row as read from {@code purchase_invoice}.
 */
public record PurchaseInvoiceRegisterRow(
        Long id,
        Long voucherNo,
        String voucherDisplay,
        LocalDate voucherDate,
        String supplierInvoiceNo,
        LocalDate supplierInvoiceDate,
        String partyName,
        String partyGstin,
        String brokerName,
        String transportName,
        String lrNo,
        String baleNo,
        LocalDate dueDate,
        BigDecimal goodsAmount,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal cessAmount,
        BigDecimal roundOff,
        BigDecimal netAmount,
        BigDecimal tdsAmount
) {
}
