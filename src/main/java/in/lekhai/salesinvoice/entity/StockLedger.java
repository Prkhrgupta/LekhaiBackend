package in.lekhai.salesinvoice.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Quantitative stock movement; never negative. Quantities are implicitly in the item's primary UOM;
 * {@code inAltQty} is the same receipt in the alternate UOM (0 when unknown).
 */
@Table("stock_ledger")
public record StockLedger(
        @Id Long id,
        Long stockItemId,
        LocalDate transactionDate,
        Long voucherId,
        String transactionType,
        BigDecimal inQty,
        BigDecimal inAltQty,
        BigDecimal inRate,
        BigDecimal inValue,
        BigDecimal outQty,
        BigDecimal outRate,
        BigDecimal outValue
) {
    public StockLedger withId(Long newId) {
        return new StockLedger(newId, stockItemId, transactionDate, voucherId, transactionType,
                inQty, inAltQty, inRate, inValue, outQty, outRate, outValue);
    }
}
