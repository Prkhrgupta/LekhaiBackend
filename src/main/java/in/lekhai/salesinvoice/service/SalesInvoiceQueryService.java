package in.lekhai.salesinvoice.service;

import in.lekhai.contract.model.PaginationMeta;
import in.lekhai.contract.model.SalesInvoiceListItem;
import in.lekhai.contract.model.SalesInvoiceListResponse;
import in.lekhai.contract.model.SalesInvoiceSummaryResponse;
import in.lekhai.salesinvoice.mapper.SalesInvoiceRegisterMapper;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterFilter;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterRepository;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterRow;
import in.lekhai.shop.context.transaction.manager.annotation.ShopContextTransactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Read side of the Sale Register: the paged list and the footer totals, both built from one shared filter.
 */
@Service
public class SalesInvoiceQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final SalesInvoiceRegisterRepository repository;

    public SalesInvoiceQueryService(SalesInvoiceRegisterRepository repository) {
        this.repository = repository;
    }

    @ShopContextTransactional
    public SalesInvoiceListResponse list(SalesInvoiceRegisterFilter filter, Pageable pageable) {
        validate(filter);
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw SalesInvoiceErrors.badRequest("size must not exceed " + MAX_PAGE_SIZE);
        }
        List<SalesInvoiceRegisterRow> rows = repository.findPage(filter, pageable);
        Page<SalesInvoiceRegisterRow> page = new PageImpl<>(rows, pageable, repository.count(filter));
        List<SalesInvoiceListItem> data = rows.stream().map(SalesInvoiceRegisterMapper::toListItem).toList();
        return new SalesInvoiceListResponse().data(data).pagination(new PaginationMeta()
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages()));
    }

    @ShopContextTransactional
    public SalesInvoiceSummaryResponse summary(SalesInvoiceRegisterFilter filter) {
        validate(filter);
        return SalesInvoiceRegisterMapper.toSummary(repository.totals(filter));
    }

    private void validate(SalesInvoiceRegisterFilter filter) {
        if (filter.toDate().isBefore(filter.fromDate())) {
            throw SalesInvoiceErrors.badRequest("to_date must not be before from_date");
        }
    }
}
