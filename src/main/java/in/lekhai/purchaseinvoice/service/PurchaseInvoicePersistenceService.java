package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceStatus;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoice;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceItem;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceTax;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceItemRepository;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRepository;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceTaxRepository;
import in.lekhai.salesinvoice.calc.InvoiceModels.LineResult;
import in.lekhai.salesinvoice.calc.InvoiceModels.TaxRow;
import in.lekhai.salesinvoice.calc.InvoiceModels.Totals;
import in.lekhai.voucher.dto.posting.PostingResult;
import in.lekhai.voucher.util.FinancialYear;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Writes the purchase invoice header, item and tax snapshot rows. Called inside the create transaction.
 */
@Service
class PurchaseInvoicePersistenceService {

    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseInvoiceItemRepository itemRepository;
    private final PurchaseInvoiceTaxRepository taxRepository;

    PurchaseInvoicePersistenceService(PurchaseInvoiceRepository invoiceRepository,
                                      PurchaseInvoiceItemRepository itemRepository,
                                      PurchaseInvoiceTaxRepository taxRepository) {
        this.invoiceRepository = invoiceRepository;
        this.itemRepository = itemRepository;
        this.taxRepository = taxRepository;
    }

    record Persisted(PurchaseInvoice header, List<PurchaseInvoiceItem> items, List<PurchaseInvoiceTax> taxes) {
    }

    Persisted persist(PreparedPurchaseInvoice invoice, PostingResult posted) {
        PurchaseInvoice saved = saveHeader(header(invoice, posted));
        return new Persisted(saved, itemRepository.saveAll(items(invoice, saved.id())),
                taxRepository.saveAll(taxes(invoice, saved.id())));
    }

    // why: the partial unique index is the backstop when two saves of the same supplier bill race.
    private PurchaseInvoice saveHeader(PurchaseInvoice header) {
        try {
            return invoiceRepository.save(header);
        } catch (DuplicateKeyException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("uk_purchase_invoice_supplier_invoice")) {
                throw PurchaseInvoicePreparationService.duplicate(header.supplierInvoiceNo(),
                        header.partyNameSnapshot(), header.financialYear());
            }
            throw ex;
        }
    }

    private PurchaseInvoice header(PreparedPurchaseInvoice invoice, PostingResult posted) {
        PurchaseCalcResult calc = invoice.calc();
        Totals t = calc.invoice().totals();
        var voucher = posted.voucher();
        var party = invoice.party();
        var dispatch = invoice.dispatch();
        return new PurchaseInvoice(null, voucher.getId(), voucher.getSeriesId(), invoice.seriesCode(),
                voucher.getVoucherNumber(), posted.displayVoucherNumber(), FinancialYear.from(invoice.voucherDate()),
                invoice.voucherDate(), invoice.supplierInvoiceNo(), invoice.supplierInvoiceDate(), invoice.dueDays(),
                invoice.dueDate(), party.ledgerId(), party.name(), party.gstin(), party.stateGstCode(),
                party.address(), invoice.placeOfSupply(), invoice.placeOfSupplySource().getValue(),
                invoice.interState(), dispatch.brokerId(), dispatch.brokerName(), dispatch.transportId(),
                dispatch.transportName(), dispatch.lrNo(), dispatch.lrDate(), dispatch.baleNo(), invoice.remarks(),
                PurchaseInvoiceStatus.ACTIVE.getValue(), t.goodsAmount(), t.discountAmount(), t.taxableAmount(),
                t.cgstAmount(), t.sgstAmount(), t.igstAmount(),
                t.cessAmount(), t.roundOff(), t.netAmount(), calc.tdsPct(), calc.tdsAmount(), calc.payableAmount(),
                null, null, Instant.now());
    }

    private List<PurchaseInvoiceItem> items(PreparedPurchaseInvoice invoice, Long invoiceId) {
        return IntStream.range(0, invoice.snapshots().size()).mapToObj(i -> {
            var snap = invoice.snapshots().get(i);
            PurchaseLineInput input = invoice.inputs().get(i);
            LineResult line = invoice.calc().invoice().lines().get(i);
            return new PurchaseInvoiceItem(null, invoiceId, i + 1, snap.stockItemId(), snap.itemName(),
                    snap.hsnCode(), snap.factoryName(), invoice.purchaseLedgerIds().get(i), snap.baleNo(),
                    input.quantity(), snap.uomId(), snap.uomCode(), input.alternateQuantity(), snap.alternateUomId(),
                    snap.alternateUomCode(), input.rate(), input.effectiveRateBasis().getValue(), line.grossAmount(),
                    input.discountPct(), line.discountAmount(), line.taxableAmount(), snap.gstRate(),
                    snap.cessRate(), line.cgstAmount(), line.sgstAmount(), line.igstAmount(), line.cessAmount());
        }).toList();
    }

    private List<PurchaseInvoiceTax> taxes(PreparedPurchaseInvoice invoice, Long invoiceId) {
        List<TaxRow> rows = invoice.calc().invoice().taxes();
        return IntStream.range(0, rows.size()).mapToObj(i -> new PurchaseInvoiceTax(null, invoiceId,
                rows.get(i).taxType(), rows.get(i).rate(), rows.get(i).taxableAmount(), rows.get(i).amount(),
                invoice.taxLedgerIds().get(i))).toList();
    }
}
