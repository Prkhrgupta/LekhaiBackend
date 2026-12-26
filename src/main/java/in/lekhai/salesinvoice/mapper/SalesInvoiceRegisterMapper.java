package in.lekhai.salesinvoice.mapper;

import in.lekhai.contract.model.SalesInvoiceListItem;
import in.lekhai.contract.model.SalesInvoiceSummaryResponse;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterRow;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterTotals;

import java.math.BigDecimal;

/**
 * Maps Sale Register read models to the generated contract types.
 */
public final class SalesInvoiceRegisterMapper {

    private SalesInvoiceRegisterMapper() {
    }

    public static SalesInvoiceListItem toListItem(SalesInvoiceRegisterRow row) {
        return new SalesInvoiceListItem()
                .id(row.id())
                .billNo(row.billNo())
                .billDisplay(row.billDisplay())
                .billDate(row.billDate())
                .partyName(row.partyName())
                .partyGstin(row.partyGstin())
                .placeOfSupplyCode(row.placeOfSupplyCode())
                .placeOfSupplyName(row.placeOfSupplyName())
                .areaName(row.areaName())
                .brokerName(row.brokerName())
                .transportName(row.transportName())
                .baleNo(row.baleNo())
                .grNo(row.grNo())
                .grDate(row.grDate())
                .goodsAmount(toDouble(row.goodsAmount()))
                .discountAmount(toDouble(row.discountAmount()))
                .addChargesAmount(toDouble(row.addChargesAmount()))
                .taxableAmount(toDouble(row.taxableAmount()))
                .cgstAmount(toDouble(row.cgstAmount()))
                .sgstAmount(toDouble(row.sgstAmount()))
                .igstAmount(toDouble(row.igstAmount()))
                .roundOff(toDouble(row.roundOff()))
                .netAmount(toDouble(row.netAmount()));
    }

    public static SalesInvoiceSummaryResponse toSummary(SalesInvoiceRegisterTotals totals) {
        return new SalesInvoiceSummaryResponse()
                .taxableAmount(toDouble(totals.taxableAmount()))
                .cgstAmount(toDouble(totals.cgstAmount()))
                .sgstAmount(toDouble(totals.sgstAmount()))
                .igstAmount(toDouble(totals.igstAmount()))
                .netAmount(toDouble(totals.netAmount()));
    }

    private static Double toDouble(BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }
}
