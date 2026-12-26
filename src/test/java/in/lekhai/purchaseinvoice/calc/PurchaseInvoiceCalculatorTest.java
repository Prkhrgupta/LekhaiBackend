package in.lekhai.purchaseinvoice.calc;

import in.lekhai.contract.model.RateBasis;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseCalcResult;
import in.lekhai.purchaseinvoice.calc.PurchaseInvoiceModels.PurchaseLineInput;
import in.lekhai.salesinvoice.calc.InvoiceCalculator;
import in.lekhai.salesinvoice.calc.InvoiceModels.TaxRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PurchaseInvoiceCalculatorTest {

    private final PurchaseInvoiceCalculator calculator = new PurchaseInvoiceCalculator(new InvoiceCalculator());

    private PurchaseLineInput line(String qty, String altQty, String rate, RateBasis basis, String disc, String gst,
                                   String cess) {
        return new PurchaseLineInput(new BigDecimal(qty), altQty == null ? null : new BigDecimal(altQty),
                new BigDecimal(rate), basis, new BigDecimal(disc), new BigDecimal(gst), new BigDecimal(cess));
    }

    @Test
    void primaryRateBasisBillsOnQuantityAndSplitsIntraStateGst() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("10", "55", "500", RateBasis.PRIMARY, "10", "5", "0")), false, null);

        assertThat(result.invoice().lines().get(0).grossAmount()).isEqualByComparingTo("5000.00");
        assertThat(result.invoice().lines().get(0).discountAmount()).isEqualByComparingTo("500.00");
        assertThat(result.invoice().lines().get(0).taxableAmount()).isEqualByComparingTo("4500.00");
        assertThat(result.invoice().taxes()).extracting(TaxRow::taxType).containsExactly("CGST", "SGST");
        assertThat(result.invoice().taxes().get(0).amount()).isEqualByComparingTo("112.50");
        assertThat(result.invoice().totals().netAmount()).isEqualByComparingTo("4725.00");
        assertThat(result.tdsAmount()).isEqualByComparingTo("0.00");
        assertThat(result.payableAmount()).isEqualByComparingTo("4725.00");
    }

    @Test
    void alternateRateBasisBillsOnAlternateQuantity() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("10", "55.5", "80", RateBasis.ALTERNATE, "0", "5", "0")), true, null);

        assertThat(result.invoice().lines().get(0).grossAmount()).isEqualByComparingTo("4440.00");
        assertThat(result.invoice().taxes()).extracting(TaxRow::taxType).containsExactly("IGST");
        assertThat(result.invoice().taxes().get(0).amount()).isEqualByComparingTo("222.00");
        assertThat(result.invoice().totals().netAmount()).isEqualByComparingTo("4662.00");
    }

    @Test
    void nullRateBasisDefaultsToPrimary() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("3", "9", "100", null, "0", "0", "0")), false, null);

        assertThat(result.invoice().lines().get(0).grossAmount()).isEqualByComparingTo("300.00");
    }

    @Test
    void cessIsAddedAsItsOwnTaxRow() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("1", null, "1000", RateBasis.PRIMARY, "0", "12", "1")), true, null);

        assertThat(result.invoice().taxes()).extracting(TaxRow::taxType).containsExactly("IGST", "CESS");
        assertThat(result.invoice().totals().cessAmount()).isEqualByComparingTo("10.00");
        assertThat(result.invoice().totals().netAmount()).isEqualByComparingTo("1130.00");
    }

    @Test
    void roundOffIsSignedUpAndDown() {
        PurchaseCalcResult up = calculator.calculate(
                List.of(line("1", null, "100.60", RateBasis.PRIMARY, "0", "0", "0")), false, null);
        PurchaseCalcResult down = calculator.calculate(
                List.of(line("1", null, "100.40", RateBasis.PRIMARY, "0", "0", "0")), false, null);

        assertThat(up.invoice().totals().roundOff()).isEqualByComparingTo("0.40");
        assertThat(up.invoice().totals().netAmount()).isEqualByComparingTo("101.00");
        assertThat(down.invoice().totals().roundOff()).isEqualByComparingTo("-0.40");
        assertThat(down.invoice().totals().netAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    void tdsIsDeductedFromTaxableAndReducesPayable() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("100", null, "333.33", RateBasis.PRIMARY, "0", "5", "0")), true, new BigDecimal("0.1"));

        assertThat(result.invoice().totals().taxableAmount()).isEqualByComparingTo("33333.00");
        assertThat(result.invoice().totals().netAmount()).isEqualByComparingTo("35000.00");
        assertThat(result.tdsPct()).isEqualByComparingTo("0.1");
        assertThat(result.tdsAmount()).isEqualByComparingTo("33.33");
        assertThat(result.payableAmount()).isEqualByComparingTo("34966.67");
    }

    @Test
    void zeroTdsPctMeansNoTds() {
        PurchaseCalcResult result = calculator.calculate(
                List.of(line("1", null, "100", RateBasis.PRIMARY, "0", "0", "0")), false, BigDecimal.ZERO);

        assertThat(result.tdsAmount()).isEqualByComparingTo("0.00");
        assertThat(result.payableAmount()).isEqualByComparingTo("100.00");
    }
}
