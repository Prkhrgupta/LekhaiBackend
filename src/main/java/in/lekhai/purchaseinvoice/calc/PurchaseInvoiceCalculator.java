package in.lekhai.purchaseinvoice.calc;

import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.salesinvoice.calc.InvoiceCalculator;
import in.lekhai.salesinvoice.calc.InvoiceModels.CalcResult;
import in.lekhai.salesinvoice.calc.InvoiceModels.LineInput;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Purchase maths. GST, discount and round-off are delegated unchanged to the sales {@link InvoiceCalculator}
 * (fed with the rate-basis billing quantity); TDS and payable are purchase-only.
 */
@Component
public class PurchaseInvoiceCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final InvoiceCalculator invoiceCalculator;

    public PurchaseInvoiceCalculator(InvoiceCalculator invoiceCalculator) {
        this.invoiceCalculator = invoiceCalculator;
    }

    public PurchaseCalcResult calculate(List<PurchaseLineInput> lines, boolean interState, BigDecimal tdsPct) {
        List<LineInput> inputs = lines.stream()
                .map(line -> new LineInput(line.billingQuantity(), line.rate(), line.discountPct(), line.gstRate(),
                        line.cessRate()))
                .toList();
        CalcResult calc = invoiceCalculator.calculate(inputs, interState);
        BigDecimal tds = tdsAmount(calc.totals().taxableAmount(), tdsPct);
        return new PurchaseCalcResult(calc, tdsPct, tds, calc.totals().netAmount().subtract(tds));
    }

    // why: 194Q TDS is on the purchase value excluding GST, rounded to paise.
    private BigDecimal tdsAmount(BigDecimal taxable, BigDecimal tdsPct) {
        if (tdsPct == null || tdsPct.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return taxable.multiply(tdsPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
