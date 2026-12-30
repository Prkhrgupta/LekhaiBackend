package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchasePlaceOfSupplySource;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Fully resolved and calculated purchase invoice, ready to preview or persist. Holds only snapshots, no entities.
 * {@code supplierInvoiceNo}/{@code supplierInvoiceDate} may be null on preview only. {@code tdsLedgerId} is null
 * when there is no TDS; {@code roundOffLedgerId} is null when round-off is zero.
 */
public record PreparedPurchaseInvoice(
        String seriesCode,
        Long manualVoucherNo,
        LocalDate voucherDate,
        String supplierInvoiceNo,
        LocalDate supplierInvoiceDate,
        Integer dueDays,
        LocalDate dueDate,
        PartyInfo party,
        String placeOfSupply,
        PurchasePlaceOfSupplySource placeOfSupplySource,
        boolean interState,
        DispatchInfo dispatch,
        String remarks,
        List<LineSnapshot> snapshots,
        List<PurchaseLineInput> inputs,
        PurchaseCalcResult calc,
        List<Long> purchaseLedgerIds,
        List<Long> taxLedgerIds,
        Long roundOffLedgerId,
        Long tdsLedgerId) {

    public record PartyInfo(
            Long ledgerId,
            String name,
            String gstin,
            String address,
            String stateGstCode) {
    }

    /**
     * Broker / transport ids with their frozen names, plus the free-text dispatch fields. All nullable.
     */
    public record DispatchInfo(
            Long brokerId,
            String brokerName,
            Long transportId,
            String transportName,
            String lrNo,
            LocalDate lrDate,
            String baleNo) {
    }

    /**
     * Frozen stock item data for one line, plus the line's bale no (header bale no when the line has none).
     */
    public record LineSnapshot(
            Long stockItemId,
            String itemName,
            String hsnCode,
            String factoryName,
            Long uomId,
            String uomCode,
            Long alternateUomId,
            String alternateUomCode,
            BigDecimal gstRate,
            BigDecimal cessRate,
            String baleNo) {
    }
}
