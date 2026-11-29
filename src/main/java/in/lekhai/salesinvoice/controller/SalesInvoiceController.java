package in.lekhai.salesinvoice.controller;

import in.lekhai.authentication.utils.SecurityExpressions;
import in.lekhai.contract.api.SalesInvoiceApi;
import in.lekhai.contract.model.SalesInvoiceListResponse;
import in.lekhai.contract.model.SalesInvoicePreviewResponse;
import in.lekhai.contract.model.SalesInvoiceRequest;
import in.lekhai.contract.model.SalesInvoiceResponse;
import in.lekhai.contract.model.SalesInvoiceSearchableField;
import in.lekhai.contract.model.SalesInvoiceSummaryResponse;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterFilter;
import in.lekhai.salesinvoice.service.SalesInvoiceQueryService;
import in.lekhai.salesinvoice.service.SalesInvoiceService;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@PreAuthorize(SecurityExpressions.IS_SHOP_OWNER)
public class SalesInvoiceController implements SalesInvoiceApi {

    private final SalesInvoiceService salesInvoiceService;

    private final SalesInvoiceQueryService queryService;

    public SalesInvoiceController(SalesInvoiceService salesInvoiceService, SalesInvoiceQueryService queryService) {
        this.salesInvoiceService = salesInvoiceService;
        this.queryService = queryService;
    }

    @Override
    public ResponseEntity<SalesInvoiceListResponse> listSalesInvoices(
            LocalDate fromDate, LocalDate toDate, Long seriesId,
            SalesInvoiceSearchableField searchableField, String searchText, Pageable pageable) {
        SalesInvoiceRegisterFilter filter =
                new SalesInvoiceRegisterFilter(fromDate, toDate, seriesId, searchableField, searchText);
        return ResponseEntity.ok(queryService.list(filter, pageable));
    }

    @Override
    public ResponseEntity<SalesInvoiceSummaryResponse> getSalesInvoiceSummary(
            LocalDate fromDate, LocalDate toDate, Long seriesId,
            SalesInvoiceSearchableField searchableField, String searchText) {
        SalesInvoiceRegisterFilter filter =
                new SalesInvoiceRegisterFilter(fromDate, toDate, seriesId, searchableField, searchText);
        return ResponseEntity.ok(queryService.summary(filter));
    }

    @Override
    public ResponseEntity<SalesInvoiceResponse> createSalesInvoice(SalesInvoiceRequest salesInvoiceRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(salesInvoiceService.create(salesInvoiceRequest));
    }

    @Override
    public ResponseEntity<SalesInvoicePreviewResponse> previewSalesInvoice(SalesInvoiceRequest salesInvoiceRequest) {
        return ResponseEntity.ok(salesInvoiceService.preview(salesInvoiceRequest));
    }

    @Override
    public ResponseEntity<SalesInvoiceResponse> getSalesInvoice(Long id) {
        return ResponseEntity.ok(salesInvoiceService.getById(id));
    }
}
