package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PaginationMeta;
import in.lekhai.contract.model.PurchaseInvoiceListItem;
import in.lekhai.contract.model.PurchaseInvoiceListResponse;
import in.lekhai.contract.model.PurchaseInvoiceSummaryResponse;
import in.lekhai.purchaseinvoice.mapper.PurchaseInvoiceRegisterMapper;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterFilter;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterRepository;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterRow;
import in.lekhai.shop.context.transaction.manager.annotation.ShopContextTransactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Read side of the Purchase Register: the paged list and the footer totals, both built from one shared filter.
 */
@Service
public class PurchaseInvoiceQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PurchaseInvoiceRegisterRepository repository;

    public PurchaseInvoiceQueryService(PurchaseInvoiceRegisterRepository repository) {
        this.repository = repository;
    }

    @ShopContextTransactional
    public PurchaseInvoiceListResponse list(PurchaseInvoiceRegisterFilter filter, Pageable pageable) {
        validate(filter);
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw PurchaseInvoiceErrors.badRequest("size must not exceed " + MAX_PAGE_SIZE);
        }
        validateSort(pageable.getSort());
        List<PurchaseInvoiceRegisterRow> rows = repository.findPage(filter, pageable);
        Page<PurchaseInvoiceRegisterRow> page = new PageImpl<>(rows, pageable, repository.count(filter));
        List<PurchaseInvoiceListItem> data = rows.stream().map(PurchaseInvoiceRegisterMapper::toListItem).toList();
        return new PurchaseInvoiceListResponse().data(data).pagination(new PaginationMeta()
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages()));
    }

    @ShopContextTransactional
    public PurchaseInvoiceSummaryResponse summary(PurchaseInvoiceRegisterFilter filter) {
        validate(filter);
        return PurchaseInvoiceRegisterMapper.toSummary(repository.totals(filter));
    }

    private void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!PurchaseInvoiceRegisterRepository.SORTABLE_PROPERTIES.contains(order.getProperty())) {
                throw PurchaseInvoiceErrors.badRequest("Unsupported sort property: " + order.getProperty());
            }
        }
    }

    private void validate(PurchaseInvoiceRegisterFilter filter) {
        if (filter.fromDate() == null || filter.toDate() == null) {
            throw PurchaseInvoiceErrors.badRequest("from_date and to_date are required");
        }
        if (filter.toDate().isBefore(filter.fromDate())) {
            throw PurchaseInvoiceErrors.badRequest("to_date must not be before from_date");
        }
    }
}
