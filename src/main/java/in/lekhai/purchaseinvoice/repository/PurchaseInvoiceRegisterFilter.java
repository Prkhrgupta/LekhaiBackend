package in.lekhai.purchaseinvoice.repository;

import in.lekhai.contract.model.PurchaseInvoiceSearchableField;

import java.time.LocalDate;

/**
 * The one filter shared by the purchase register list, its count and its footer summary, so rows and totals can
 * never disagree.
 */
public record PurchaseInvoiceRegisterFilter(
        LocalDate fromDate,
        LocalDate toDate,
        Long seriesId,
        PurchaseInvoiceSearchableField searchField,
        String searchText
) {
}
