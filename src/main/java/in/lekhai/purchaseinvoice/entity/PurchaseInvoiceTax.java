package in.lekhai.purchaseinvoice.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;

@Table("purchase_invoice_tax")
public record PurchaseInvoiceTax(
        @Id Long id,
        Long purchaseInvoiceId,
        String taxType,
        BigDecimal taxRate,
        BigDecimal taxableAmount,
        BigDecimal taxAmount,
        Long taxLedgerId
) {
    public PurchaseInvoiceTax withId(Long newId) {
        return new PurchaseInvoiceTax(newId, purchaseInvoiceId, taxType, taxRate, taxableAmount, taxAmount,
                taxLedgerId);
    }
}
