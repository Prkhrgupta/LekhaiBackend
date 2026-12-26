package in.lekhai.purchaseinvoice.service;

import in.lekhai.error.controller.LekhaiException;
import in.lekhai.salesinvoice.calc.InvoiceModels.TaxRow;
import in.lekhai.voucher.dto.posting.PostingEntry;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the double-entry lines: Dr purchase ledgers (grouped) and input tax ledgers; round-off Dr when the net was
 * rounded up, Cr when rounded down; Cr party for the payable (net − TDS) and Cr TDS ledger for the TDS.
 * Zero lines are skipped.
 */
@Component
class PurchaseInvoicePostingBuilder {

    List<PostingEntry> build(PreparedPurchaseInvoice invoice) {
        List<PostingEntry> entries = new ArrayList<>();
        purchaseDebits(invoice).forEach((ledgerId, amount) -> addDebit(entries, ledgerId, amount, "Purchase"));
        List<TaxRow> taxes = invoice.calc().invoice().taxes();
        for (int i = 0; i < taxes.size(); i++) {
            addDebit(entries, invoice.taxLedgerIds().get(i), taxes.get(i).amount(), "Input " + taxes.get(i).taxType());
        }
        addRoundOff(entries, invoice);
        addCredit(entries, invoice.party().ledgerId(), invoice.calc().payableAmount(), "Purchase invoice");
        addCredit(entries, invoice.tdsLedgerId(), invoice.calc().tdsAmount(), "TDS");
        assertBalanced(entries);
        return entries;
    }

    private Map<Long, BigDecimal> purchaseDebits(PreparedPurchaseInvoice invoice) {
        Map<Long, BigDecimal> byLedger = new LinkedHashMap<>();
        for (int i = 0; i < invoice.purchaseLedgerIds().size(); i++) {
            BigDecimal taxable = invoice.calc().invoice().lines().get(i).taxableAmount();
            byLedger.merge(invoice.purchaseLedgerIds().get(i), taxable, BigDecimal::add);
        }
        return byLedger;
    }

    private void addRoundOff(List<PostingEntry> entries, PreparedPurchaseInvoice invoice) {
        BigDecimal roundOff = invoice.calc().invoice().totals().roundOff();
        if (roundOff.signum() > 0) {
            addDebit(entries, invoice.roundOffLedgerId(), roundOff, "Round off");
        } else if (roundOff.signum() < 0) {
            addCredit(entries, invoice.roundOffLedgerId(), roundOff.negate(), "Round off");
        }
    }

    private void assertBalanced(List<PostingEntry> entries) {
        BigDecimal debit = entries.stream().map(PostingEntry::debitAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = entries.stream().map(PostingEntry::creditAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (debit.compareTo(credit) != 0) {
            throw new LekhaiException(
                    String.format("Purchase posting is unbalanced: Dr %s, Cr %s", debit, credit));
        }
    }

    private void addDebit(List<PostingEntry> entries, Long ledgerId, BigDecimal amount, String remarks) {
        if (amount.signum() > 0) {
            entries.add(new PostingEntry(ledgerId, amount, BigDecimal.ZERO, remarks));
        }
    }

    private void addCredit(List<PostingEntry> entries, Long ledgerId, BigDecimal amount, String remarks) {
        if (amount.signum() > 0) {
            entries.add(new PostingEntry(ledgerId, BigDecimal.ZERO, amount, remarks));
        }
    }
}
