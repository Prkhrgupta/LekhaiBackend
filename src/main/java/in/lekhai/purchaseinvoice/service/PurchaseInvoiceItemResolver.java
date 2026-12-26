package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceItemRequest;
import in.lekhai.contract.model.RateBasis;
import in.lekhai.core.inventory_master.domain.Commodity;
import in.lekhai.core.inventory_master.domain.ItemFactory;
import in.lekhai.core.inventory_master.domain.StockItem;
import in.lekhai.core.inventory_master.domain.Uom;
import in.lekhai.core.inventory_master.repository.CommodityRepository;
import in.lekhai.core.inventory_master.repository.ItemFactoryRepository;
import in.lekhai.core.inventory_master.repository.StockItemRepository;
import in.lekhai.core.inventory_master.repository.UomRepository;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.LineSnapshot;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Freezes stock item, HSN, factory, UOM and tax-rate data for each line and validates the line's numbers.
 */
@Component
class PurchaseInvoiceItemResolver {

    static final int BALE_NO_MAX = 50;

    private final StockItemRepository stockItemRepository;
    private final CommodityRepository commodityRepository;
    private final ItemFactoryRepository itemFactoryRepository;
    private final UomRepository uomRepository;

    PurchaseInvoiceItemResolver(StockItemRepository stockItemRepository, CommodityRepository commodityRepository,
                                ItemFactoryRepository itemFactoryRepository, UomRepository uomRepository) {
        this.stockItemRepository = stockItemRepository;
        this.commodityRepository = commodityRepository;
        this.itemFactoryRepository = itemFactoryRepository;
        this.uomRepository = uomRepository;
    }

    LineSnapshot snapshot(PurchaseInvoiceItemRequest request, String headerBaleNo) {
        StockItem item = stockItemRepository.findById(request.getStockItemId())
                .filter(found -> !Boolean.TRUE.equals(found.getDeleted()))
                .orElseThrow(() -> PurchaseInvoiceErrors.notFound(
                        String.format("Stock item [%d] not found", request.getStockItemId())));
        Commodity commodity = requireCommodity(item);
        Uom uom = uomRepository.findById(item.getPrimaryUomId()).orElseThrow(
                () -> PurchaseInvoiceErrors.unprocessable("UOM missing for item " + item.getItemName()));
        Uom alternate = item.getAlternateUomId() == null ? null
                : uomRepository.findById(item.getAlternateUomId()).orElse(null);
        String lineBale = PurchaseInvoiceText.optional(unwrap(request.getBaleNo()), BALE_NO_MAX, "bale_no");
        return new LineSnapshot(item.getId(), item.getItemName(), commodity.getHsnSacCode(), factoryName(item),
                uom.getId(), uom.getQuantityCode(), alternate == null ? null : alternate.getId(),
                alternate == null ? null : alternate.getQuantityCode(), orZero(commodity.getGstRate()),
                orZero(commodity.getCessPercentage()), lineBale == null ? headerBaleNo : lineBale);
    }

    PurchaseLineInput toInput(PurchaseInvoiceItemRequest request, LineSnapshot snapshot) {
        requireValid(request, snapshot);
        BigDecimal alternateQty = toDecimal(unwrap(request.getAlternateQuantity()));
        RateBasis basis = request.getRateBasis() == null ? RateBasis.PRIMARY : request.getRateBasis();
        if (basis == RateBasis.ALTERNATE) {
            requireAlternateBilling(snapshot, alternateQty);
        }
        BigDecimal discount = request.getDiscountPct() == null ? BigDecimal.ZERO
                : BigDecimal.valueOf(request.getDiscountPct());
        return new PurchaseLineInput(BigDecimal.valueOf(request.getQuantity()), alternateQty,
                BigDecimal.valueOf(request.getRate()), basis, discount, snapshot.gstRate(), snapshot.cessRate());
    }

    private void requireAlternateBilling(LineSnapshot snapshot, BigDecimal alternateQty) {
        if (snapshot.alternateUomId() == null) {
            throw PurchaseInvoiceErrors.unprocessable(String.format(
                    "Item '%s' has no alternate UOM; rate basis ALTERNATE is not allowed", snapshot.itemName()));
        }
        if (alternateQty == null || alternateQty.signum() <= 0) {
            throw PurchaseInvoiceErrors.unprocessable(String.format(
                    "alternate_quantity must be greater than zero for '%s' when rate basis is ALTERNATE",
                    snapshot.itemName()));
        }
    }

    private Commodity requireCommodity(StockItem item) {
        if (item.getCommodityId() == null) {
            throw PurchaseInvoiceErrors.unprocessable(
                    String.format("Item '%s' has no commodity (HSN/GST) configured", item.getItemName()));
        }
        return commodityRepository.findById(item.getCommodityId()).orElseThrow(
                () -> PurchaseInvoiceErrors.unprocessable("Commodity missing for item " + item.getItemName()));
    }

    private String factoryName(StockItem item) {
        if (item.getItemFactoryId() == null) {
            return null;
        }
        return itemFactoryRepository.findById(item.getItemFactoryId()).map(ItemFactory::getName).orElse(null);
    }

    private void requireValid(PurchaseInvoiceItemRequest request, LineSnapshot snapshot) {
        if (request.getQuantity() == null || request.getQuantity() <= 0) {
            throw PurchaseInvoiceErrors.badRequest("Quantity must be greater than zero for " + snapshot.itemName());
        }
        Double alternate = unwrap(request.getAlternateQuantity());
        if (alternate != null && alternate < 0) {
            throw PurchaseInvoiceErrors.badRequest(
                    "Alternate quantity must not be negative for " + snapshot.itemName());
        }
        if (request.getRate() == null || request.getRate() < 0) {
            throw PurchaseInvoiceErrors.badRequest("Rate must not be negative for " + snapshot.itemName());
        }
        Double pct = request.getDiscountPct();
        if (pct != null && (pct < 0 || pct > 100)) {
            throw PurchaseInvoiceErrors.badRequest(
                    "Discount % must be between 0 and 100 for " + snapshot.itemName());
        }
    }

    private BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private <T> T unwrap(JsonNullable<T> value) {
        return value == null || !value.isPresent() ? null : value.get();
    }
}
