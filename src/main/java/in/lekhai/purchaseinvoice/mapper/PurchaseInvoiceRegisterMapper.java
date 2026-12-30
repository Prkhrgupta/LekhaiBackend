package in.lekhai.purchaseinvoice.mapper;

import in.lekhai.contract.model.PurchaseInvoiceListItem;
import in.lekhai.contract.model.PurchaseInvoiceSummaryResponse;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterRow;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterTotals;

import java.math.BigDecimal;

/**
 * Maps Purchase Register read models to the generated contract types.
 */
public final class PurchaseInvoiceRegisterMapper {

    private PurchaseInvoiceRegisterMapper() {
    }

    public static PurchaseInvoiceListItem toListItem(PurchaseInvoiceRegisterRow row) {
        return new PurchaseInvoiceListItem()
                .id(row.id()).voucherNo(row.voucherNo()).voucherDisplay(row.voucherDisplay())
                .voucherDate(row.voucherDate()).supplierInvoiceNo(row.supplierInvoiceNo())
                .supplierInvoiceDate(row.supplierInvoiceDate()).partyName(row.partyName())
                .partyGstin(row.partyGstin()).brokerName(row.brokerName()).transportName(row.transportName())
                .lrNo(row.lrNo()).baleNo(row.baleNo()).dueDate(row.dueDate())
                .goodsAmount(toDouble(row.goodsAmount())).discountAmount(toDouble(row.discountAmount()))
                .taxableAmount(toDouble(row.taxableAmount())).cgstAmount(toDouble(row.cgstAmount()))
                .sgstAmount(toDouble(row.sgstAmount())).igstAmount(toDouble(row.igstAmount()))
                .cessAmount(toDouble(row.cessAmount())).roundOff(toDouble(row.roundOff()))
                .netAmount(toDouble(row.netAmount())).tdsAmount(toDouble(row.tdsAmount()));
    }

    public static PurchaseInvoiceSummaryResponse toSummary(PurchaseInvoiceRegisterTotals totals) {
        return new PurchaseInvoiceSummaryResponse()
                .taxableAmount(toDouble(totals.taxableAmount())).cgstAmount(toDouble(totals.cgstAmount()))
                .sgstAmount(toDouble(totals.sgstAmount())).igstAmount(toDouble(totals.igstAmount()))
                .cessAmount(toDouble(totals.cessAmount())).netAmount(toDouble(totals.netAmount()))
                .tdsAmount(toDouble(totals.tdsAmount()));
    }

    private static Double toDouble(BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }
}
