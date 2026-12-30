package in.lekhai.purchaseinvoice.repository;

import in.lekhai.purchaseinvoice.entity.PurchaseInvoice;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PurchaseInvoiceRepository extends ListCrudRepository<PurchaseInvoice, Long> {

    @Query("""
            SELECT COUNT(*) > 0 FROM purchase_invoice
            WHERE party_ledger_id = :partyLedgerId AND financial_year = :financialYear
              AND lower(supplier_invoice_no) = lower(:supplierInvoiceNo) AND status = 'ACTIVE'
            """)
    boolean existsActiveSupplierInvoice(@Param("partyLedgerId") Long partyLedgerId,
                                        @Param("financialYear") String financialYear,
                                        @Param("supplierInvoiceNo") String supplierInvoiceNo);
}
