package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceItemRequest;
import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.core.account_master.domain.PurchaseLedgerSetting;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceCalculator;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRepository;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.DispatchInfo;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.LineSnapshot;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.PartyInfo;
import in.lekhai.purchaseinvoice.service.PurchaseInvoicePartyResolver.PlaceOfSupply;
import in.lekhai.voucher.util.FinancialYear;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Shared by preview and create: validates the request, snapshots masters, calculates, and resolves ledgers.
 * Reads only; never posts or persists. Preview tolerates a missing supplier invoice no/date; create does not.
 */
@Service
public class PurchaseInvoicePreparationService {

    static final int SUPPLIER_INVOICE_NO_MAX = 50;

    private final PurchaseInvoicePartyResolver partyResolver;
    private final PurchaseInvoiceItemResolver itemResolver;
    private final PurchaseInvoiceLedgerResolver ledgerResolver;
    private final PurchaseInvoiceDispatchResolver dispatchResolver;
    private final PurchaseInvoiceCalculator calculator;
    private final PurchaseInvoiceRepository invoiceRepository;

    public PurchaseInvoicePreparationService(PurchaseInvoicePartyResolver partyResolver,
                                             PurchaseInvoiceItemResolver itemResolver,
                                             PurchaseInvoiceLedgerResolver ledgerResolver,
                                             PurchaseInvoiceDispatchResolver dispatchResolver,
                                             PurchaseInvoiceCalculator calculator,
                                             PurchaseInvoiceRepository invoiceRepository) {
        this.partyResolver = partyResolver;
        this.itemResolver = itemResolver;
        this.ledgerResolver = ledgerResolver;
        this.dispatchResolver = dispatchResolver;
        this.calculator = calculator;
        this.invoiceRepository = invoiceRepository;
    }

    public PreparedPurchaseInvoice prepareForCreate(PurchaseInvoiceRequest request) {
        PreparedPurchaseInvoice invoice = prepare(request, true);
        requireNotDuplicate(invoice);
        return invoice;
    }

    public PreparedPurchaseInvoice prepareForPreview(PurchaseInvoiceRequest request) {
        return prepare(request, false);
    }

    private PreparedPurchaseInvoice prepare(PurchaseInvoiceRequest request, boolean forCreate) {
        requireSupported(request);
        String supplierInvoiceNo = PurchaseInvoiceText.optional(request.getSupplierInvoiceNo(),
                SUPPLIER_INVOICE_NO_MAX, "supplier_invoice_no");
        requireSupplierInvoice(supplierInvoiceNo, request, forCreate);
        BigDecimal tdsPct = tdsPct(unwrap(request.getTdsPct()));
        Integer dueDays = dueDays(unwrap(request.getDueDays()));
        PartyInfo party = partyResolver.resolveParty(request.getPartyLedgerId());
        PlaceOfSupply pos = partyResolver.placeOfSupply(party);
        boolean interState = !partyResolver.resolveShopGstCode().equals(pos.gstCode());
        DispatchInfo dispatch = dispatchResolver.resolve(request);
        List<LineSnapshot> snapshots = request.getItems().stream()
                .map(item -> itemResolver.snapshot(item, dispatch.baleNo())).toList();
        List<PurchaseLineInput> inputs = toInputs(request.getItems(), snapshots);
        PurchaseCalcResult calc = calculator.calculate(inputs, interState, tdsPct);
        requirePositiveNet(calc);
        Header header = new Header(supplierInvoiceNo, dueDays, party, pos, interState, dispatch);
        return assemble(request, header, snapshots, inputs, calc);
    }

    private record Header(String supplierInvoiceNo, Integer dueDays, PartyInfo party, PlaceOfSupply pos,
                          boolean interState, DispatchInfo dispatch) {
    }

    private PreparedPurchaseInvoice assemble(PurchaseInvoiceRequest request, Header header,
                                             List<LineSnapshot> snapshots, List<PurchaseLineInput> inputs,
                                             PurchaseCalcResult calc) {
        Long override = unwrap(request.getPurchaseLedgerId());
        ledgerResolver.requireLedgerExists(override);
        Map<BigDecimal, PurchaseLedgerSetting> settings = ledgerResolver.settingsByRate(header.interState());
        List<Long> purchaseLedgers = snapshots.stream()
                .map(s -> ledgerResolver.purchaseLedgerFor(settings, s.gstRate(), header.interState(), override))
                .toList();
        List<Long> taxLedgers = ledgerResolver.taxLedgers(calc.invoice().taxes(), settings, header.interState());
        LocalDate voucherDate = request.getVoucherDate();
        LocalDate dueDate = header.dueDays() == null ? null : voucherDate.plusDays(header.dueDays());
        return new PreparedPurchaseInvoice(request.getSeriesCode().trim().toUpperCase(Locale.ROOT),
                unwrap(request.getVoucherNo()), voucherDate, header.supplierInvoiceNo(),
                request.getSupplierInvoiceDate(), header.dueDays(), dueDate, header.party(), header.pos().gstCode(),
                header.pos().source(), header.interState(), header.dispatch(), unwrap(request.getRemarks()),
                snapshots, inputs, calc, purchaseLedgers, taxLedgers, requireRoundOffLedger(calc),
                requireTdsLedger(calc));
    }

    private void requireSupported(PurchaseInvoiceRequest request) {
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw PurchaseInvoiceErrors.badRequest("Purchase invoice must contain at least one item");
        }
        if (request.getSeriesCode() == null || request.getSeriesCode().isBlank()) {
            throw PurchaseInvoiceErrors.badRequest("series_code is required");
        }
        if (request.getVoucherDate() == null) {
            throw PurchaseInvoiceErrors.badRequest("voucher_date is required");
        }
    }

    private void requireSupplierInvoice(String supplierInvoiceNo, PurchaseInvoiceRequest request,
                                        boolean forCreate) {
        LocalDate supplierDate = request.getSupplierInvoiceDate();
        if (forCreate && supplierInvoiceNo == null) {
            throw PurchaseInvoiceErrors.unprocessable("supplier_invoice_no is required to save a purchase invoice");
        }
        if (forCreate && supplierDate == null) {
            throw PurchaseInvoiceErrors.unprocessable(
                    "supplier_invoice_date is required to save a purchase invoice");
        }
        if (supplierDate != null && supplierDate.isAfter(request.getVoucherDate())) {
            throw PurchaseInvoiceErrors.unprocessable(String.format(
                    "Supplier invoice date [%s] must not be after the voucher date [%s]",
                    supplierDate, request.getVoucherDate()));
        }
    }

    // why: a supplier invoice may be claimed for input GST once; double entry would double-claim ITC.
    private void requireNotDuplicate(PreparedPurchaseInvoice invoice) {
        String fy = FinancialYear.from(invoice.voucherDate());
        if (invoiceRepository.existsActiveSupplierInvoice(invoice.party().ledgerId(), fy,
                invoice.supplierInvoiceNo())) {
            throw duplicate(invoice.supplierInvoiceNo(), invoice.party().name(), fy);
        }
    }

    static RuntimeException duplicate(String supplierInvoiceNo, String partyName, String fy) {
        return PurchaseInvoiceErrors.unprocessable(String.format(
                "Supplier invoice '%s' is already recorded for %s in financial year %s",
                supplierInvoiceNo, partyName, fy));
    }

    private BigDecimal tdsPct(Double value) {
        if (value == null) {
            return null;
        }
        if (value < 0 || value > 100) {
            throw PurchaseInvoiceErrors.badRequest("tds_pct must be between 0 and 100");
        }
        return BigDecimal.valueOf(value);
    }

    private Integer dueDays(Integer value) {
        if (value != null && value < 0) {
            throw PurchaseInvoiceErrors.badRequest("due_days must not be negative");
        }
        return value;
    }

    private List<PurchaseLineInput> toInputs(List<PurchaseInvoiceItemRequest> requests,
                                             List<LineSnapshot> snapshots) {
        return IntStream.range(0, requests.size())
                .mapToObj(i -> itemResolver.toInput(requests.get(i), snapshots.get(i))).toList();
    }

    private void requirePositiveNet(PurchaseCalcResult calc) {
        if (calc.invoice().totals().netAmount().signum() <= 0) {
            throw PurchaseInvoiceErrors.badRequest("Purchase invoice net amount must be greater than zero");
        }
    }

    private Long requireRoundOffLedger(PurchaseCalcResult calc) {
        if (calc.invoice().totals().roundOff().signum() == 0) {
            return null;
        }
        Long ledgerId = ledgerResolver.roundOffLedger();
        if (ledgerId == null) {
            throw PurchaseInvoiceErrors.unprocessable("Configure the round-off ledger in General Ledger Setting");
        }
        return ledgerId;
    }

    private Long requireTdsLedger(PurchaseCalcResult calc) {
        if (calc.tdsPct() == null || calc.tdsPct().signum() <= 0) {
            return null;
        }
        Long ledgerId = ledgerResolver.tdsLedger();
        if (ledgerId == null) {
            throw PurchaseInvoiceErrors.unprocessable("Configure the TDS ledger in General Ledger Setting");
        }
        return ledgerId;
    }

    private <T> T unwrap(JsonNullable<T> value) {
        return value == null || !value.isPresent() ? null : value.get();
    }
}
