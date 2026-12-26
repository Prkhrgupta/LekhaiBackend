package in.lekhai.salesinvoice.repository;

import in.lekhai.contract.model.SalesInvoiceSearchableField;

import java.time.LocalDate;

/**
 * The one filter shared by the register list, its count and its footer summary, so rows and totals can never
 * disagree.
 */
public record SalesInvoiceRegisterFilter(
        LocalDate fromDate,
        LocalDate toDate,
        Long seriesId,
        SalesInvoiceSearchableField searchField,
        String searchText
) {
}
