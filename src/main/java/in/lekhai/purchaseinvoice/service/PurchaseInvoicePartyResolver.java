package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchasePlaceOfSupplySource;
import in.lekhai.core.account_master.domain.Address;
import in.lekhai.core.account_master.domain.Ledger;
import in.lekhai.core.account_master.domain.State;
import in.lekhai.core.account_master.repository.AccountGroupRepository;
import in.lekhai.core.account_master.repository.AddressRepository;
import in.lekhai.core.account_master.repository.GstDetailsRepository;
import in.lekhai.core.account_master.repository.LedgerRepository;
import in.lekhai.core.account_master.repository.StateRepository;
import in.lekhai.core.domain.shop.Shops;
import in.lekhai.core.repository.shop.ShopsRepo;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.PartyInfo;
import in.lekhai.shop.context.model.ShopContext;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Resolves the supplier snapshot, the supplier's state (place of supply) and the shop's own GST state.
 */
@Component
class PurchaseInvoicePartyResolver {

    private static final List<String> ALLOWED_GROUPS = List.of("Sundry Creditors", "Cash in Hand");

    private final LedgerRepository ledgerRepository;
    private final AddressRepository addressRepository;
    private final GstDetailsRepository gstDetailsRepository;
    private final StateRepository stateRepository;
    private final AccountGroupRepository accountGroupRepository;
    private final ShopsRepo shopsRepo;

    PurchaseInvoicePartyResolver(LedgerRepository ledgerRepository, AddressRepository addressRepository,
                                 GstDetailsRepository gstDetailsRepository, StateRepository stateRepository,
                                 AccountGroupRepository accountGroupRepository, ShopsRepo shopsRepo) {
        this.ledgerRepository = ledgerRepository;
        this.addressRepository = addressRepository;
        this.gstDetailsRepository = gstDetailsRepository;
        this.stateRepository = stateRepository;
        this.accountGroupRepository = accountGroupRepository;
        this.shopsRepo = shopsRepo;
    }

    PartyInfo resolveParty(Long ledgerId) {
        if (ledgerId == null) {
            throw PurchaseInvoiceErrors.badRequest("party_ledger_id is required");
        }
        Ledger ledger = ledgerRepository.findById(ledgerId).orElseThrow(
                () -> PurchaseInvoiceErrors.notFound(String.format("Party ledger [%d] not found", ledgerId)));
        requireCreditorOrCash(ledger);
        Optional<Address> address = addressRepository.findByLedgerId(ledgerId);
        String stateGst = address.map(Address::getStateId).flatMap(stateRepository::findById)
                .map(State::getGstCode).orElse(null);
        return new PartyInfo(ledger.getId(), ledger.getName(), blankToNull(resolveGstin(ledger)),
                address.map(this::formatAddress).orElse(null), stateGst);
    }

    record PlaceOfSupply(String gstCode, PurchasePlaceOfSupplySource source) {
    }

    /**
     * The supplier GSTIN prefix first, else the party ledger's stored state; never guessed.
     */
    PlaceOfSupply placeOfSupply(PartyInfo party) {
        String prefix = gstinStateCode(party.gstin());
        if (prefix != null) {
            return new PlaceOfSupply(prefix, PurchasePlaceOfSupplySource.GSTIN);
        }
        if (party.stateGstCode() != null) {
            return new PlaceOfSupply(party.stateGstCode(), PurchasePlaceOfSupplySource.LEDGER);
        }
        throw PurchaseInvoiceErrors.unprocessable(
                "Supplier has no GSTIN or state; set the GSTIN or state on the party ledger");
    }

    String resolveShopGstCode() {
        Shops shop = shopsRepo.findByShopCode(ShopContext.getShopCode()).orElseThrow(
                () -> PurchaseInvoiceErrors.unprocessable("Shop not found for the current context"));
        if (shop.getStateCode() == null) {
            throw PurchaseInvoiceErrors.unprocessable("Shop state is not configured; set the shop state first");
        }
        return stateRepository.findById(shop.getStateCode()).map(State::getGstCode).orElseThrow(
                () -> PurchaseInvoiceErrors.unprocessable("Shop state is invalid: " + shop.getStateCode()));
    }

    private String gstinStateCode(String gstin) {
        if (gstin == null || gstin.length() < 2) {
            return null;
        }
        String prefix = gstin.substring(0, 2);
        // why: a malformed GSTIN must not invent a state; fall back to the ledger state instead.
        return prefix.matches("\\d{2}") && stateRepository.findByGstCode(prefix).isPresent() ? prefix : null;
    }

    private void requireCreditorOrCash(Ledger ledger) {
        List<Long> roots = ALLOWED_GROUPS.stream()
                .map(accountGroupRepository::findByNameIgnoreCase)
                .flatMap(Optional::stream)
                .map(group -> group.getId())
                .toList();
        Set<Long> allowed = roots.isEmpty() ? Set.of() : accountGroupRepository.findHierarchyIds(roots);
        if (!allowed.contains(ledger.getAccountGroupId())) {
            throw PurchaseInvoiceErrors.unprocessable(
                    String.format("Party ledger [%d] must be a Sundry Creditor or Cash ledger", ledger.getId()));
        }
    }

    private String resolveGstin(Ledger ledger) {
        return gstDetailsRepository.findByLedgerId(ledger.getId())
                .map(details -> details.getGstinOrUin())
                .orElse(ledger.getGstInNumber());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private String formatAddress(Address address) {
        return Stream.of(address.getAddressLine1(), address.getAddressLine2(), address.getAddressLine3(),
                        address.getCity(), address.getPincode())
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(", "));
    }
}
