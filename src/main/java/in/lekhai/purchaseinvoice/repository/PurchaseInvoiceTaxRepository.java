package in.lekhai.purchaseinvoice.repository;

import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceTax;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PurchaseInvoiceTaxRepository extends ListCrudRepository<PurchaseInvoiceTax, Long> {

    List<PurchaseInvoiceTax> findByPurchaseInvoiceIdOrderById(Long purchaseInvoiceId);
}
