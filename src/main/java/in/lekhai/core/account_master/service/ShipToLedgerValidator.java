package in.lekhai.core.account_master.service;

import in.lekhai.core.account_master.domain.AccountGroup;
import in.lekhai.core.account_master.domain.Ledger;
import in.lekhai.core.account_master.repository.AccountGroupRepository;
import in.lekhai.core.account_master.repository.LedgerRepository;
import in.lekhai.error.controller.shipto.exception.ShipToInvalidException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Only party ledgers can own a ship-to: Sundry Debtors, Sundry Debtors (Others), Sundry Creditors, Cash in Hand,
 * or any sub-group under them.
 */
@Component
public class ShipToLedgerValidator {

    static final List<String> ALLOWED_GROUPS =
            List.of("Sundry Debtors", "Sundry Debtors (Others)", "Sundry Creditors", "Cash in Hand");

    private final LedgerRepository ledgerRepository;
    private final AccountGroupRepository accountGroupRepository;

    public ShipToLedgerValidator(LedgerRepository ledgerRepository, AccountGroupRepository accountGroupRepository) {
        this.ledgerRepository = ledgerRepository;
        this.accountGroupRepository = accountGroupRepository;
    }

    /**
     * @return the distinct ledger ids, in request order
     */
    public List<Long> requireAllowed(List<Long> ledgerIds) {
        List<Long> distinct = ledgerIds == null ? List.of() : ledgerIds.stream().distinct().toList();
        if (distinct.isEmpty()) {
            return distinct;
        }
        Map<Long, Ledger> found = ledgerRepository.findAllById(distinct).stream()
                .collect(Collectors.toMap(Ledger::getId, Function.identity()));
        Set<Long> allowedGroups = allowedGroupIds();
        for (Long id : distinct) {
            Ledger ledger = found.get(id);
            if (ledger == null) {
                throw new ShipToInvalidException(String.format("Ledger [%d] not found", id));
            }
            if (!allowedGroups.contains(ledger.getAccountGroupId())) {
                throw new ShipToInvalidException(String.format(
                        "Ledger '%s' cannot be linked; only Sundry Debtors, Sundry Creditors or Cash in Hand "
                                + "ledgers can have a ship-to", ledger.getName()));
            }
        }
        return distinct;
    }

    private Set<Long> allowedGroupIds() {
        List<Long> roots = ALLOWED_GROUPS.stream()
                .map(accountGroupRepository::findByNameIgnoreCase)
                .flatMap(Optional::stream)
                .map(AccountGroup::getId)
                .toList();
        return roots.isEmpty() ? Set.of() : accountGroupRepository.findHierarchyIds(roots);
    }
}
