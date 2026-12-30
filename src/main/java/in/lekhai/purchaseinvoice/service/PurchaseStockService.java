package in.lekhai.purchaseinvoice.service;

import in.lekhai.core.inventory_master.repository.StockItemRepository;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.salesinvoice.entity.StockLedger;
import in.lekhai.salesinvoice.repository.StockLedgerRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Stock-in side of a purchase: one PURCHASE stock_ledger row per line and the item's last purchase price.
 */
@Service
class PurchaseStockService {

    static final String PURCHASE = "PURCHASE";

    private final StockLedgerRepository stockLedgerRepository;
    private final StockItemRepository stockItemRepository;

    PurchaseStockService(StockLedgerRepository stockLedgerRepository, StockItemRepository stockItemRepository) {
        this.stockLedgerRepository = stockLedgerRepository;
        this.stockItemRepository = stockItemRepository;
    }

    void recordPurchase(PreparedPurchaseInvoice invoice, Long voucherId) {
        List<StockLedger> rows = IntStream.range(0, invoice.snapshots().size())
                .mapToObj(i -> purchaseRow(invoice, i, voucherId)).toList();
        stockLedgerRepository.saveAll(rows);
        updatePurchasePrices(rows);
    }

    private StockLedger purchaseRow(PreparedPurchaseInvoice invoice, int index, Long voucherId) {
        PurchaseLineInput input = invoice.inputs().get(index);
        BigDecimal taxable = invoice.calc().invoice().lines().get(index).taxableAmount();
        // why: stock is valued at the net cost per primary unit, whatever unit the supplier quoted the rate in.
        BigDecimal inRate = taxable.divide(input.quantity(), 4, RoundingMode.HALF_UP);
        BigDecimal altQty = input.alternateQuantity() == null ? BigDecimal.ZERO : input.alternateQuantity();
        return new StockLedger(null, invoice.snapshots().get(index).stockItemId(), invoice.voucherDate(), voucherId,
                PURCHASE, input.quantity(), altQty, inRate, taxable, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
    }

    // why: the last line wins when an item repeats on one bill; purchase_price is 2dp in the master.
    private void updatePurchasePrices(List<StockLedger> rows) {
        Map<Long, BigDecimal> lastRate = new LinkedHashMap<>();
        rows.forEach(row -> lastRate.put(row.stockItemId(), row.inRate()));
        lastRate.forEach((itemId, rate) ->
                stockItemRepository.updatePurchasePrice(itemId, rate.setScale(2, RoundingMode.HALF_UP)));
    }
}
