package in.lekhai.purchaseinvoice.mapper;

import in.lekhai.contract.model.PurchaseInvoiceItemResult;
import in.lekhai.contract.model.PurchaseInvoiceParty;
import in.lekhai.contract.model.PurchaseInvoicePreviewResponse;
import in.lekhai.contract.model.PurchaseInvoiceResponse;
import in.lekhai.contract.model.PurchaseInvoiceStatus;
import in.lekhai.contract.model.PurchaseInvoiceTaxLine;
import in.lekhai.contract.model.PurchaseInvoiceTaxType;
import in.lekhai.contract.model.PurchaseInvoiceTotals;
import in.lekhai.contract.model.PurchaseInvoiceWarning;
import in.lekhai.contract.model.PurchasePlaceOfSupplySource;
import in.lekhai.contract.model.RateBasis;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoice;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceItem;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceTax;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.LineSnapshot;
import in.lekhai.salesinvoice.calc.InvoiceModels.LineResult;
import in.lekhai.salesinvoice.calc.InvoiceModels.TaxRow;
import in.lekhai.salesinvoice.calc.InvoiceModels.Totals;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * Maps the stored purchase invoice rows (create and get) and a {@link PreparedPurchaseInvoice} (preview) to the
 * generated contract responses.
 */
@Component
public class PurchaseInvoiceMapper {

    public PurchaseInvoiceResponse toResponse(PurchaseInvoice saved, List<PurchaseInvoiceItem> items,
                                              List<PurchaseInvoiceTax> taxes, List<PurchaseInvoiceWarning> warnings) {
        return new PurchaseInvoiceResponse()
                .id(saved.id()).voucherId(saved.voucherId()).status(PurchaseInvoiceStatus.fromValue(saved.status()))
                .seriesId(saved.seriesId()).seriesCode(saved.seriesCodeSnapshot()).voucherNo(saved.voucherNo())
                .voucherDisplay(saved.voucherDisplay()).financialYear(saved.financialYear())
                .voucherDate(saved.voucherDate()).supplierInvoiceNo(saved.supplierInvoiceNo())
                .supplierInvoiceDate(saved.supplierInvoiceDate()).dueDays(saved.dueDays()).dueDate(saved.dueDate())
                .party(new PurchaseInvoiceParty().ledgerId(saved.partyLedgerId()).name(saved.partyNameSnapshot())
                        .gstin(saved.partyGstinSnapshot()).address(saved.partyAddressSnapshot())
                        .stateCode(saved.partyStateCodeSnapshot()))
                .placeOfSupply(saved.placeOfSupply())
                .placeOfSupplySource(PurchasePlaceOfSupplySource.fromValue(saved.placeOfSupplySource()))
                .isInterState(Boolean.TRUE.equals(saved.isInterState()))
                .brokerId(saved.brokerId()).brokerName(saved.brokerNameSnapshot())
                .transportId(saved.transportId()).transportName(saved.transportNameSnapshot())
                .lrNo(saved.lrNo()).lrDate(saved.lrDate()).baleNo(saved.baleNo()).remarks(saved.remarks())
                .items(items.stream().map(this::toItem).toList())
                .taxes(taxes.stream().map(this::toTax).toList())
                .totals(toTotals(saved, items)).warnings(warnings)
                .createdAt(saved.createdAt().atOffset(ZoneOffset.UTC));
    }

    public PurchaseInvoicePreviewResponse toPreview(PreparedPurchaseInvoice invoice, Long voucherNo,
                                                    String voucherDisplay, String financialYear) {
        var party = invoice.party();
        return new PurchaseInvoicePreviewResponse()
                .seriesCode(invoice.seriesCode()).voucherNo(voucherNo).voucherDisplay(voucherDisplay)
                .financialYear(financialYear).placeOfSupply(invoice.placeOfSupply())
                .placeOfSupplySource(PurchasePlaceOfSupplySource.fromValue(invoice.placeOfSupplySource()))
                .isInterState(invoice.interState())
                .party(new PurchaseInvoiceParty().ledgerId(party.ledgerId()).name(party.name())
                        .gstin(party.gstin()).address(party.address()).stateCode(party.stateGstCode()))
                .items(IntStream.range(0, invoice.snapshots().size()).mapToObj(i -> toItem(invoice, i)).toList())
                .taxes(toTaxes(invoice)).totals(toTotals(invoice)).warnings(List.of());
    }

    private PurchaseInvoiceItemResult toItem(PurchaseInvoiceItem item) {
        BigDecimal total = item.taxableValue().add(item.cgstAmount()).add(item.sgstAmount())
                .add(item.igstAmount()).add(item.cessAmount());
        return new PurchaseInvoiceItemResult()
                .lineNo(item.srno()).stockItemId(item.stockItemId()).itemName(item.itemNameSnapshot())
                .hsnCode(item.hsnCodeSnapshot()).factoryName(item.factoryNameSnapshot()).baleNo(item.baleNo())
                .uomCode(item.uomSnapshot()).quantity(d(item.quantity()))
                .alternateUomCode(item.alternateUomSnapshot()).alternateQuantity(dOrNull(item.alternateQuantity()))
                .rate(d(item.rate())).rateBasis(RateBasis.fromValue(item.rateBasis()))
                .grossAmount(d(item.grossAmount())).discountPct(d(item.discountPct()))
                .discountAmount(d(item.discountAmount())).taxableAmount(d(item.taxableValue()))
                .gstRate(d(item.gstRateSnapshot())).cessRate(d(item.cessRateSnapshot()))
                .cgstAmount(d(item.cgstAmount())).sgstAmount(d(item.sgstAmount()))
                .igstAmount(d(item.igstAmount())).cessAmount(d(item.cessAmount())).lineTotal(d(total))
                .purchaseLedgerId(item.purchaseLedgerId());
    }

    private PurchaseInvoiceItemResult toItem(PreparedPurchaseInvoice invoice, int i) {
        LineSnapshot snap = invoice.snapshots().get(i);
        PurchaseLineInput input = invoice.inputs().get(i);
        LineResult line = invoice.calc().invoice().lines().get(i);
        return new PurchaseInvoiceItemResult()
                .lineNo(i + 1).stockItemId(snap.stockItemId()).itemName(snap.itemName())
                .hsnCode(snap.hsnCode()).factoryName(snap.factoryName()).baleNo(snap.baleNo())
                .uomCode(snap.uomCode()).quantity(d(input.quantity()))
                .alternateUomCode(snap.alternateUomCode()).alternateQuantity(dOrNull(input.alternateQuantity()))
                .rate(d(input.rate())).rateBasis(input.effectiveRateBasis())
                .grossAmount(d(line.grossAmount())).discountPct(d(input.discountPct()))
                .discountAmount(d(line.discountAmount())).taxableAmount(d(line.taxableAmount()))
                .gstRate(d(snap.gstRate())).cessRate(d(snap.cessRate()))
                .cgstAmount(d(line.cgstAmount())).sgstAmount(d(line.sgstAmount()))
                .igstAmount(d(line.igstAmount())).cessAmount(d(line.cessAmount())).lineTotal(d(line.lineTotal()))
                .purchaseLedgerId(invoice.purchaseLedgerIds().get(i));
    }

    private PurchaseInvoiceTaxLine toTax(PurchaseInvoiceTax tax) {
        return new PurchaseInvoiceTaxLine().taxType(PurchaseInvoiceTaxType.fromValue(tax.taxType()))
                .rate(d(tax.taxRate())).taxableAmount(d(tax.taxableAmount())).amount(d(tax.taxAmount()))
                .taxLedgerId(tax.taxLedgerId());
    }

    private List<PurchaseInvoiceTaxLine> toTaxes(PreparedPurchaseInvoice invoice) {
        List<TaxRow> rows = invoice.calc().invoice().taxes();
        return IntStream.range(0, rows.size()).mapToObj(i -> new PurchaseInvoiceTaxLine()
                .taxType(PurchaseInvoiceTaxType.fromValue(rows.get(i).taxType())).rate(d(rows.get(i).rate()))
                .taxableAmount(d(rows.get(i).taxableAmount())).amount(d(rows.get(i).amount()))
                .taxLedgerId(invoice.taxLedgerIds().get(i))).toList();
    }

    private PurchaseInvoiceTotals toTotals(PurchaseInvoice s, List<PurchaseInvoiceItem> items) {
        return new PurchaseInvoiceTotals()
                .totalPcs(d(sum(items, PurchaseInvoiceItem::quantity)))
                .totalAlternateQty(d(sum(items, PurchaseInvoiceItem::alternateQuantity)))
                .goodsAmount(d(s.totalGoodsValue())).discountAmount(d(s.totalDiscount()))
                .taxableAmount(d(s.totalTaxable())).cgstAmount(d(s.cgstAmt())).sgstAmount(d(s.sgstAmt()))
                .igstAmount(d(s.igstAmt())).cessAmount(d(s.cessAmt())).roundOff(d(s.roundOff()))
                .netAmount(d(s.netAmount())).tdsPct(dOrNull(s.tdsPct())).tdsAmount(d(s.tdsAmount()))
                .payableAmount(d(s.payableAmount()));
    }

    private PurchaseInvoiceTotals toTotals(PreparedPurchaseInvoice invoice) {
        PurchaseCalcResult calc = invoice.calc();
        Totals t = calc.invoice().totals();
        return new PurchaseInvoiceTotals()
                .totalPcs(d(sum(invoice.inputs(), PurchaseLineInput::quantity)))
                .totalAlternateQty(d(sum(invoice.inputs(), PurchaseLineInput::alternateQuantity)))
                .goodsAmount(d(t.goodsAmount())).discountAmount(d(t.discountAmount()))
                .taxableAmount(d(t.taxableAmount())).cgstAmount(d(t.cgstAmount())).sgstAmount(d(t.sgstAmount()))
                .igstAmount(d(t.igstAmount())).cessAmount(d(t.cessAmount())).roundOff(d(t.roundOff()))
                .netAmount(d(t.netAmount())).tdsPct(dOrNull(calc.tdsPct())).tdsAmount(d(calc.tdsAmount()))
                .payableAmount(d(calc.payableAmount()));
    }

    private <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> field) {
        return rows.stream().map(field).filter(value -> value != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Double d(BigDecimal value) {
        return value.doubleValue();
    }

    private Double dOrNull(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}
