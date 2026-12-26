package in.lekhai.purchaseinvoice.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable purchase invoice header. Party, series, broker and transport data are frozen snapshots.
 */
@Table("purchase_invoice")
public record PurchaseInvoice(
        @Id Long id,
        Long voucherId,
        Long seriesId,
        String seriesCodeSnapshot,
        Long voucherNo,
        String voucherDisplay,
        String financialYear,
        LocalDate voucherDate,
        String supplierInvoiceNo,
        LocalDate supplierInvoiceDate,
        Integer dueDays,
        LocalDate dueDate,
        Long partyLedgerId,
        String partyNameSnapshot,
        String partyGstinSnapshot,
        String partyStateCodeSnapshot,
        String partyAddressSnapshot,
        String placeOfSupply,
        String placeOfSupplySource,
        Boolean isInterState,
        Long brokerId,
        String brokerNameSnapshot,
        Long transportId,
        String transportNameSnapshot,
        String lrNo,
        LocalDate lrDate,
        String baleNo,
        String remarks,
        String status,
        BigDecimal totalGoodsValue,
        BigDecimal totalDiscount,
        BigDecimal totalTaxable,
        BigDecimal cgstAmt,
        BigDecimal sgstAmt,
        BigDecimal igstAmt,
        BigDecimal cessAmt,
        BigDecimal roundOff,
        BigDecimal netAmount,
        BigDecimal tdsPct,
        BigDecimal tdsAmount,
        BigDecimal payableAmount,
        Instant cancelledAt,
        String cancelReason,
        Instant createdAt
) {
    public PurchaseInvoice withId(Long newId) {
        return new PurchaseInvoice(newId, voucherId, seriesId, seriesCodeSnapshot, voucherNo, voucherDisplay,
                financialYear, voucherDate, supplierInvoiceNo, supplierInvoiceDate, dueDays, dueDate, partyLedgerId,
                partyNameSnapshot, partyGstinSnapshot, partyStateCodeSnapshot, partyAddressSnapshot, placeOfSupply,
                placeOfSupplySource, isInterState, brokerId, brokerNameSnapshot, transportId, transportNameSnapshot,
                lrNo, lrDate, baleNo, remarks, status, totalGoodsValue, totalDiscount, totalTaxable, cgstAmt,
                sgstAmt, igstAmt, cessAmt, roundOff, netAmount, tdsPct, tdsAmount, payableAmount, cancelledAt,
                cancelReason, createdAt);
    }
}
