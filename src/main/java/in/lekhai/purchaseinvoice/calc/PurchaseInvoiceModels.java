package in.lekhai.purchaseinvoice.calc;

import in.lekhai.contract.model.RateBasis;
import in.lekhai.salesinvoice.calc.InvoiceModels.CalcResult;

import java.math.BigDecimal;

/**
 * Value objects for {@link PurchaseInvoiceCalculator}.
 */
public final class PurchaseInvoiceModels {

    private PurchaseInvoiceModels() {
    }

    /**
     * One purchase line. {@code alternateQuantity} is nullable; it is the billing quantity only for
     * {@link RateBasis#ALTERNATE}. A null rate basis means {@link RateBasis#PRIMARY}.
     */
    public record PurchaseLineInput(
            BigDecimal quantity,
            BigDecimal alternateQuantity,
            BigDecimal rate,
            RateBasis rateBasis,
            BigDecimal discountPct,
            BigDecimal gstRate,
            BigDecimal cessRate) {

        public RateBasis effectiveRateBasis() {
            return rateBasis == null ? RateBasis.PRIMARY : rateBasis;
        }

        public BigDecimal billingQuantity() {
            return effectiveRateBasis() == RateBasis.ALTERNATE ? alternateQuantity : quantity;
        }
    }

    /**
     * Shared GST result plus the purchase-only TDS deduction. {@code tdsPct} is null when no TDS was requested.
     */
    public record PurchaseCalcResult(
            CalcResult invoice,
            BigDecimal tdsPct,
            BigDecimal tdsAmount,
            BigDecimal payableAmount) {
    }
}
