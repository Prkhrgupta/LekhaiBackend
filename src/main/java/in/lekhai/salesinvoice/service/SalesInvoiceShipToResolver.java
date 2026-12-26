package in.lekhai.salesinvoice.service;

import in.lekhai.core.account_master.domain.ShipTo;
import in.lekhai.core.account_master.repository.ShipToRepository;
import in.lekhai.core.account_master.repository.StateRepository;
import in.lekhai.salesinvoice.service.PreparedInvoice.PartyInfo;
import in.lekhai.salesinvoice.service.PreparedInvoice.ShipToInfo;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Resolves the "shipped to" snapshot. No ship-to means the goods go to the party's billing address; otherwise any
 * live ship-to of the shop may be used. Ledger links only organise the ship-to master; they never restrict billing.
 */
@Component
class SalesInvoiceShipToResolver {

    private final ShipToRepository shipToRepository;
    private final StateRepository stateRepository;

    SalesInvoiceShipToResolver(ShipToRepository shipToRepository, StateRepository stateRepository) {
        this.shipToRepository = shipToRepository;
        this.stateRepository = stateRepository;
    }

    ShipToInfo resolve(Long shipToId, PartyInfo party) {
        if (shipToId == null) {
            return new ShipToInfo(null, party.address());
        }
        ShipTo shipTo = shipToRepository.findById(shipToId)
                .filter(found -> !Boolean.TRUE.equals(found.getDeleted()))
                .orElseThrow(() -> SalesInvoiceErrors.notFound(String.format("Ship-to [%d] not found", shipToId)));
        return new ShipToInfo(shipTo.getId(), format(shipTo));
    }

    private String format(ShipTo shipTo) {
        String state = stateRepository.findById(shipTo.getStateId()).map(s -> s.getStateName()).orElse(null);
        return Stream.of(shipTo.getName(), shipTo.getAddress(), shipTo.getLocation(), state, shipTo.getPincode())
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(", "));
    }
}
