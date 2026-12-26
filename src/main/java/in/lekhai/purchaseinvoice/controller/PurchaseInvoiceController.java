package in.lekhai.purchaseinvoice.controller;

import in.lekhai.authentication.utils.SecurityExpressions;
import in.lekhai.contract.api.PurchaseInvoiceApi;
import in.lekhai.contract.model.PurchaseInvoiceListResponse;
import in.lekhai.contract.model.PurchaseInvoicePreviewResponse;
import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.contract.model.PurchaseInvoiceResponse;
import in.lekhai.contract.model.PurchaseInvoiceSearchableField;
import in.lekhai.contract.model.PurchaseInvoiceSummaryResponse;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterFilter;
import in.lekhai.purchaseinvoice.service.PurchaseInvoiceQueryService;
import in.lekhai.purchaseinvoice.service.PurchaseInvoiceService;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@PreAuthorize(SecurityExpressions.IS_SHOP_OWNER)
public class PurchaseInvoiceController implements PurchaseInvoiceApi {

    private final PurchaseInvoiceService purchaseInvoiceService;

    private final PurchaseInvoiceQueryService queryService;

    public PurchaseInvoiceController(PurchaseInvoiceService purchaseInvoiceService,
                                     PurchaseInvoiceQueryService queryService) {
        this.purchaseInvoiceService = purchaseInvoiceService;
        this.queryService = queryService;
    }

    @Override
    public ResponseEntity<PurchaseInvoiceListResponse> listPurchaseInvoices(
            LocalDate fromDate, LocalDate toDate, Long seriesId,
            PurchaseInvoiceSearchableField searchableField, String searchText, Pageable pageable) {
        PurchaseInvoiceRegisterFilter filter =
                new PurchaseInvoiceRegisterFilter(fromDate, toDate, seriesId, searchableField, searchText);
        return ResponseEntity.ok(queryService.list(filter, pageable));
    }

    @Override
    public ResponseEntity<PurchaseInvoiceSummaryResponse> getPurchaseInvoiceSummary(
            LocalDate fromDate, LocalDate toDate, Long seriesId,
            PurchaseInvoiceSearchableField searchableField, String searchText) {
        PurchaseInvoiceRegisterFilter filter =
                new PurchaseInvoiceRegisterFilter(fromDate, toDate, seriesId, searchableField, searchText);
        return ResponseEntity.ok(queryService.summary(filter));
    }

    @Override
    public ResponseEntity<PurchaseInvoiceResponse> createPurchaseInvoice(
            PurchaseInvoiceRequest purchaseInvoiceRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(purchaseInvoiceService.create(purchaseInvoiceRequest));
    }

    @Override
    public ResponseEntity<PurchaseInvoicePreviewResponse> previewPurchaseInvoice(
            PurchaseInvoiceRequest purchaseInvoiceRequest) {
        return ResponseEntity.ok(purchaseInvoiceService.preview(purchaseInvoiceRequest));
    }

    @Override
    public ResponseEntity<PurchaseInvoiceResponse> getPurchaseInvoice(Long id) {
        return ResponseEntity.ok(purchaseInvoiceService.getById(id));
    }
}
