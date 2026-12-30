package in.lekhai.purchaseinvoice.repository;

import in.lekhai.purchaseinvoice.entity.PurchaseInvoiceItem;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PurchaseInvoiceItemRepository extends ListCrudRepository<PurchaseInvoiceItem, Long> {

    List<PurchaseInvoiceItem> findByPurchaseInvoiceIdOrderBySrno(Long purchaseInvoiceId);
}
