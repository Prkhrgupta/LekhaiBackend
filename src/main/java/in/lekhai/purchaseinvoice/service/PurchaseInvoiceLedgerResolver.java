package in.lekhai.purchaseinvoice.service;

import in.lekhai.core.account_master.domain.GeneralLedgerSetting;
import in.lekhai.core.account_master.domain.PurchaseLedgerSetting;
import in.lekhai.core.account_master.repository.GeneralLedgerSettingRepository;
import in.lekhai.core.account_master.repository.LedgerRepository;
import in.lekhai.core.account_master.repository.PurchaseLedgerSettingRepository;
import in.lekhai.salesinvoice.calc.InvoiceCalculator;
import in.lekhai.salesinvoice.calc.InvoiceModels.TaxRow;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Maps (purchase type, GST rate) to the purchase and input tax ledgers via Purchase Ledger Setting, and loads the
 * round-off, input cess and TDS ledgers from General Ledger Setting.
 */
@Component
class PurchaseInvoiceLedgerResolver {

    static final String IN_STATE = "IN_STATE";
    static final String OUT_STATE = "OUT_STATE";

    private final PurchaseLedgerSettingRepository purchaseSettingRepository;
    private final GeneralLedgerSettingRepository generalSettingRepository;
    private final LedgerRepository ledgerRepository;

    PurchaseInvoiceLedgerResolver(PurchaseLedgerSettingRepository purchaseSettingRepository,
                                  GeneralLedgerSettingRepository generalSettingRepository,
                                  LedgerRepository ledgerRepository) {
        this.purchaseSettingRepository = purchaseSettingRepository;
        this.generalSettingRepository = generalSettingRepository;
        this.ledgerRepository = ledgerRepository;
    }

    Map<BigDecimal, PurchaseLedgerSetting> settingsByRate(boolean interState) {
        String purchaseType = interState ? OUT_STATE : IN_STATE;
        return purchaseSettingRepository.findActiveByPurchaseType(purchaseType).stream()
                .collect(Collectors.toMap(s -> key(s.getGstRate()), Function.identity(), (a, b) -> a));
    }

    void requireLedgerExists(Long ledgerId) {
        if (ledgerId != null && !ledgerRepository.existsById(ledgerId)) {
            throw PurchaseInvoiceErrors.notFound(String.format("Purchase ledger [%d] not found", ledgerId));
        }
    }

    /**
     * The bill-level override wins over the setting for the purchase ledger only; tax ledgers still need a setting.
     */
    Long purchaseLedgerFor(Map<BigDecimal, PurchaseLedgerSetting> settings, BigDecimal gstRate, boolean interState,
                           Long overrideLedgerId) {
        if (overrideLedgerId != null) {
            return overrideLedgerId;
        }
        PurchaseLedgerSetting setting = settings.get(key(gstRate));
        if (setting == null) {
            throw missingSetting(gstRate, interState);
        }
        return setting.getPurchaseLedgerId();
    }

    List<Long> taxLedgers(List<TaxRow> taxes, Map<BigDecimal, PurchaseLedgerSetting> settings, boolean interState) {
        GeneralLedgerSetting general = generalSettingRepository.findActive().orElse(null);
        return taxes.stream().map(row -> taxLedger(row, settings, general, interState)).toList();
    }

    Long roundOffLedger() {
        return generalSettingRepository.findActive().map(GeneralLedgerSetting::getRoundOffLedgerId).orElse(null);
    }

    Long tdsLedger() {
        return generalSettingRepository.findActive().map(GeneralLedgerSetting::getTdsLedgerId).orElse(null);
    }

    private Long taxLedger(TaxRow row, Map<BigDecimal, PurchaseLedgerSetting> settings,
                           GeneralLedgerSetting general, boolean interState) {
        if (InvoiceCalculator.CESS.equals(row.taxType())) {
            Long cessLedger = general == null ? null : general.getInputCessLedgerId();
            if (cessLedger == null) {
                throw PurchaseInvoiceErrors.unprocessable(
                        "Configure the input cess ledger in General Ledger Setting");
            }
            return cessLedger;
        }
        PurchaseLedgerSetting setting = settings.get(key(row.slabRate()));
        if (setting == null) {
            throw missingSetting(row.slabRate(), interState);
        }
        Long ledgerId = fromSetting(row, setting);
        if (ledgerId == null) {
            throw PurchaseInvoiceErrors.unprocessable(String.format(
                    "Configure the %s ledger for GST %s%% in Purchase Ledger Setting", row.taxType(), plain(row)));
        }
        return ledgerId;
    }

    private Long fromSetting(TaxRow row, PurchaseLedgerSetting setting) {
        return switch (row.taxType()) {
            case InvoiceCalculator.CGST -> setting.getCgstLedgerId();
            case InvoiceCalculator.SGST -> setting.getSgstLedgerId();
            default -> setting.getIgstLedgerId();
        };
    }

    private RuntimeException missingSetting(BigDecimal gstRate, boolean interState) {
        return PurchaseInvoiceErrors.unprocessable(String.format(
                "Configure a %s purchase ledger for GST %s%% in Purchase Ledger Setting",
                interState ? "out-of-state" : "in-state", gstRate.stripTrailingZeros().toPlainString()));
    }

    private String plain(TaxRow row) {
        return row.slabRate().stripTrailingZeros().toPlainString();
    }

    private BigDecimal key(BigDecimal rate) {
        return rate == null ? BigDecimal.ZERO : rate.stripTrailingZeros();
    }
}
