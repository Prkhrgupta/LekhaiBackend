package in.lekhai.purchaseinvoice.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;

@Table("purchase_invoice_item")
public record PurchaseInvoiceItem(
        @Id Long id,
        Long purchaseInvoiceId,
        Integer srno,
        Long stockItemId,
        String itemNameSnapshot,
        String hsnCodeSnapshot,
        String factoryNameSnapshot,
        Long purchaseLedgerId,
        String baleNo,
        BigDecimal quantity,
        Long uomId,
        String uomSnapshot,
        BigDecimal alternateQuantity,
        Long alternateUomId,
        String alternateUomSnapshot,
        BigDecimal rate,
        String rateBasis,
        BigDecimal grossAmount,
        BigDecimal discountPct,
        BigDecimal discountAmount,
        BigDecimal taxableValue,
        BigDecimal gstRateSnapshot,
        BigDecimal cessRateSnapshot,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal cessAmount
) {
    public PurchaseInvoiceItem withId(Long newId) {
        return new PurchaseInvoiceItem(newId, purchaseInvoiceId, srno, stockItemId, itemNameSnapshot,
                hsnCodeSnapshot, factoryNameSnapshot, purchaseLedgerId, baleNo, quantity, uomId, uomSnapshot,
                alternateQuantity, alternateUomId, alternateUomSnapshot, rate, rateBasis, grossAmount, discountPct,
                discountAmount, taxableValue, gstRateSnapshot, cessRateSnapshot, cgstAmount, sgstAmount,
                igstAmount, cessAmount);
    }
}
