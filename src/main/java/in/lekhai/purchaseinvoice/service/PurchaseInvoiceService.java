package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoicePreviewResponse;
import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.contract.model.PurchaseInvoiceResponse;
import in.lekhai.contract.model.PurchaseInvoiceWarning;
import in.lekhai.contract.model.PurchaseInvoiceWarningCode;
import in.lekhai.contract.model.VoucherType;
import in.lekhai.error.controller.voucher.exception.SeriesFyMissingException;
import in.lekhai.purchaseinvoice.entity.PurchaseInvoice;
import in.lekhai.purchaseinvoice.mapper.PurchaseInvoiceMapper;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceItemRepository;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRepository;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceTaxRepository;
import in.lekhai.purchaseinvoice.service.PurchaseInvoicePersistenceService.Persisted;
import in.lekhai.shop.context.transaction.manager.annotation.ShopContextTransactional;
import in.lekhai.voucher.dto.posting.PostingRequest;
import in.lekhai.voucher.dto.posting.PostingResult;
import in.lekhai.voucher.entity.CustomVoucherSeries;
import in.lekhai.voucher.repository.CustomVoucherSeriesRepository;
import in.lekhai.voucher.service.posting.VoucherPostingService;
import in.lekhai.voucher.util.FinancialYear;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Orchestrates purchase invoice creation: prepare, post the PURCHASE voucher, persist the invoice snapshot, write
 * stock-in rows and update last purchase prices, all in one shop-scoped transaction.
 */
@Service
public class PurchaseInvoiceService {

    private final PurchaseInvoicePreparationService preparationService;
    private final PurchaseInvoicePostingBuilder postingBuilder;
    private final VoucherPostingService voucherPostingService;
    private final PurchaseInvoicePersistenceService persistenceService;
    private final PurchaseStockService stockService;
    private final CustomVoucherSeriesRepository seriesRepository;
    private final PurchaseInvoiceMapper mapper;
    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseInvoiceItemRepository itemRepository;
    private final PurchaseInvoiceTaxRepository taxRepository;

    public PurchaseInvoiceService(PurchaseInvoicePreparationService preparationService,
                                  PurchaseInvoicePostingBuilder postingBuilder,
                                  VoucherPostingService voucherPostingService,
                                  PurchaseInvoicePersistenceService persistenceService,
                                  PurchaseStockService stockService, CustomVoucherSeriesRepository seriesRepository,
                                  PurchaseInvoiceMapper mapper, PurchaseInvoiceRepository invoiceRepository,
                                  PurchaseInvoiceItemRepository itemRepository,
                                  PurchaseInvoiceTaxRepository taxRepository) {
        this.preparationService = preparationService;
        this.postingBuilder = postingBuilder;
        this.voucherPostingService = voucherPostingService;
        this.persistenceService = persistenceService;
        this.stockService = stockService;
        this.seriesRepository = seriesRepository;
        this.mapper = mapper;
        this.invoiceRepository = invoiceRepository;
        this.itemRepository = itemRepository;
        this.taxRepository = taxRepository;
    }

    @ShopContextTransactional
    public PurchaseInvoiceResponse create(PurchaseInvoiceRequest request) {
        PreparedPurchaseInvoice invoice = preparationService.prepareForCreate(request);
        PostingResult posted = voucherPostingService.post(toPostingRequest(invoice));
        Persisted saved = persistenceService.persist(invoice, posted);
        stockService.recordPurchase(invoice, posted.voucher().getId());
        return mapper.toResponse(saved.header(), saved.items(), saved.taxes(),
                gapWarnings(posted.firstMissingBillNo()));
    }

    @ShopContextTransactional
    public PurchaseInvoiceResponse getById(Long id) {
        PurchaseInvoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> PurchaseInvoiceErrors.notFound("Purchase invoice not found: " + id));
        return mapper.toResponse(invoice, itemRepository.findByPurchaseInvoiceIdOrderBySrno(id),
                taxRepository.findByPurchaseInvoiceIdOrderById(id), List.of());
    }

    /**
     * Same maths as create, but only peeks at the series' next number; nothing is reserved or saved.
     */
    @ShopContextTransactional
    public PurchaseInvoicePreviewResponse preview(PurchaseInvoiceRequest request) {
        PreparedPurchaseInvoice invoice = preparationService.prepareForPreview(request);
        String fy = FinancialYear.from(invoice.voucherDate());
        CustomVoucherSeries series = seriesRepository
                .findByVoucherTypeAndSeriesCodeAndFinancialYear(VoucherType.PURCHASE, invoice.seriesCode(), fy)
                .orElseThrow(() -> new SeriesFyMissingException(VoucherType.PURCHASE.name(), fy));
        Long voucherNo = invoice.manualVoucherNo() != null ? invoice.manualVoucherNo() : series.getNextNumber();
        String display = nullToEmpty(series.getPrefix()) + voucherNo + nullToEmpty(series.getSuffix());
        return mapper.toPreview(invoice, voucherNo, display, fy);
    }

    private PostingRequest toPostingRequest(PreparedPurchaseInvoice invoice) {
        String narration = invoice.remarks() == null
                ? "Purchase invoice " + invoice.supplierInvoiceNo() : invoice.remarks();
        return new PostingRequest(VoucherType.PURCHASE, invoice.voucherDate(), narration,
                postingBuilder.build(invoice), invoice.seriesCode(), invoice.manualVoucherNo());
    }

    private List<PurchaseInvoiceWarning> gapWarnings(Long firstMissingBillNo) {
        if (firstMissingBillNo == null) {
            return List.of();
        }
        return List.of(new PurchaseInvoiceWarning().code(PurchaseInvoiceWarningCode.SERIES_GAP)
                .message("Voucher no " + firstMissingBillNo + " is missing"));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
