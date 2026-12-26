package in.lekhai.core.account_master.service;

import in.lekhai.contract.model.DropdownItem;
import in.lekhai.contract.model.PaginationMeta;
import in.lekhai.contract.model.ShipToLedger;
import in.lekhai.contract.model.ShipToRequest;
import in.lekhai.contract.model.ShipToResponse;
import in.lekhai.contract.model.ShipToSearchableField;
import in.lekhai.contract.model.ShipToSummaryPageResponse;
import in.lekhai.core.account_master.domain.Ledger;
import in.lekhai.core.account_master.domain.ShipTo;
import in.lekhai.core.account_master.domain.State;
import in.lekhai.core.account_master.repository.LedgerRepository;
import in.lekhai.core.account_master.repository.ShipToRepository;
import in.lekhai.core.account_master.repository.StateRepository;
import in.lekhai.error.controller.shipto.exception.ShipToAlreadyExistsException;
import in.lekhai.error.controller.shipto.exception.ShipToInUseException;
import in.lekhai.error.controller.shipto.exception.ShipToInvalidException;
import in.lekhai.error.controller.shipto.exception.ShipToNotFoundException;
import in.lekhai.shop.context.transaction.manager.annotation.ShopContextTransactional;
import org.openapitools.jackson.nullable.JsonNullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
public class ShipToService {

    private static final int DROPDOWN_LIMIT = 1000;

    private final Logger log = LoggerFactory.getLogger(this.getClass());

    private final ShipToRepository shipToRepository;
    private final StateRepository stateRepository;
    private final LedgerRepository ledgerRepository;
    private final ShipToLedgerValidator ledgerValidator;

    public ShipToService(ShipToRepository shipToRepository, StateRepository stateRepository,
                         LedgerRepository ledgerRepository, ShipToLedgerValidator ledgerValidator) {
        this.shipToRepository = shipToRepository;
        this.stateRepository = stateRepository;
        this.ledgerRepository = ledgerRepository;
        this.ledgerValidator = ledgerValidator;
    }

    @ShopContextTransactional
    public ShipToResponse createShipTo(ShipToRequest request) {
        ShipTo saved = shipToRepository.save(applyRequest(request, new ShipTo(), null));
        log.info("Saved ship-to :: id {}", saved.getId());
        return toResponses(List.of(saved)).get(0);
    }

    @ShopContextTransactional
    public ShipToResponse updateShipTo(Long id, ShipToRequest request) {
        ShipTo saved = shipToRepository.save(applyRequest(request, findActive(id), id));
        log.info("Updated ship-to :: id {}", saved.getId());
        return toResponses(List.of(saved)).get(0);
    }

    @ShopContextTransactional
    public void deleteShipTo(Long id) {
        ShipTo shipTo = findActive(id);
        if (shipToRepository.countSalesInvoicesUsing(id) > 0) {
            log.warn("Delete blocked: ship-to id {} is used by sales invoices", id);
            throw new ShipToInUseException();
        }
        shipTo.setDeleted(Boolean.TRUE);
        shipTo.replaceLedgerIds(List.of());
        shipToRepository.save(shipTo);
        log.info("Soft-deleted ship-to :: id {}", id);
    }

    @ShopContextTransactional
    public ShipToResponse getShipTo(Long id) {
        return toResponses(List.of(findActive(id))).get(0);
    }

    @ShopContextTransactional
    public List<DropdownItem> listShipTos(Long ledgerId) {
        return shipToRepository.findActive(ledgerId, null, null, null, DROPDOWN_LIMIT, 0).stream()
                .map(shipTo -> new DropdownItem().id(shipTo.getId()).label(shipTo.getName()))
                .toList();
    }

    @ShopContextTransactional
    public ShipToSummaryPageResponse listShipToSummaries(ShipToSearchableField field, String searchText,
                                                         Long ledgerId, Pageable pageable) {
        String text = searchText == null || searchText.isBlank() ? null : searchText.trim();
        String name = field == ShipToSearchableField.NAME ? text : null;
        String gstin = field == ShipToSearchableField.GSTIN ? text : null;
        String location = field == ShipToSearchableField.LOCATION ? text : null;
        List<ShipTo> rows = shipToRepository.findActive(ledgerId, name, gstin, location,
                pageable.getPageSize(), pageable.getOffset());
        long total = shipToRepository.countActive(ledgerId, name, gstin, location);
        int totalPages = (int) Math.ceil((double) total / pageable.getPageSize());
        return new ShipToSummaryPageResponse()
                .data(toResponses(rows))
                .pagination(new PaginationMeta().page(pageable.getPageNumber()).size(pageable.getPageSize())
                        .totalElements(total).totalPages(totalPages));
    }

    private ShipTo findActive(Long id) {
        ShipTo shipTo = shipToRepository.findById(id).orElseThrow(ShipToNotFoundException::new);
        if (Boolean.TRUE.equals(shipTo.getDeleted())) {
            throw new ShipToNotFoundException();
        }
        return shipTo;
    }

    private ShipTo applyRequest(ShipToRequest request, ShipTo shipTo, Long existingId) {
        String name = requireText(request.getName(), "Ship-to name is required");
        if (shipToRepository.countActiveByName(name, existingId) > 0) {
            throw new ShipToAlreadyExistsException(name);
        }
        String stateId = requireText(request.getStateId(), "Ship-to state is required");
        if (!stateRepository.existsById(stateId)) {
            throw new ShipToInvalidException(String.format("Unknown state [%s]", stateId));
        }
        shipTo.setName(name);
        shipTo.setStateId(stateId);
        applyOptionalFields(request, shipTo);
        shipTo.replaceLedgerIds(ledgerValidator.requireAllowed(request.getLedgerIds()));
        return shipTo;
    }

    private static void applyOptionalFields(ShipToRequest request, ShipTo shipTo) {
        shipTo.setAddress(text(request.getAddress()));
        shipTo.setGstin(upper(text(request.getGstin())));
        shipTo.setContactPerson(text(request.getContactPerson()));
        shipTo.setPhone(text(request.getPhone()));
        shipTo.setEmail(text(request.getEmail()));
        shipTo.setLocation(text(request.getLocation()));
        shipTo.setPincode(text(request.getPincode()));
        shipTo.setDistance(unwrap(request.getDistance()));
        shipTo.setEwbAddressLine1(text(request.getEwbAddressLine1()));
        shipTo.setEwbAddressLine2(text(request.getEwbAddressLine2()));
    }

    private List<ShipToResponse> toResponses(List<ShipTo> shipTos) {
        Map<String, String> stateNames = StreamSupport.stream(stateRepository.findAll().spliterator(), false)
                .collect(Collectors.toMap(State::getStateCode, State::getStateName));
        List<Long> ledgerIds = shipTos.stream().flatMap(s -> s.getLedgerIds().stream()).distinct().toList();
        Map<Long, String> ledgerNames = ledgerNames(ledgerIds);
        return shipTos.stream().map(s -> toResponse(s, stateNames, ledgerNames)).toList();
    }

    private Map<Long, String> ledgerNames(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return ledgerRepository.findAllById(ids).stream().collect(Collectors.toMap(Ledger::getId, Ledger::getName));
    }

    private static ShipToResponse toResponse(ShipTo s, Map<String, String> stateNames, Map<Long, String> ledgers) {
        return new ShipToResponse()
                .id(s.getId()).name(s.getName()).address(s.getAddress()).stateId(s.getStateId())
                .stateName(stateNames.get(s.getStateId())).gstin(s.getGstin()).contactPerson(s.getContactPerson())
                .phone(s.getPhone()).email(s.getEmail()).location(s.getLocation()).pincode(s.getPincode())
                .distance(s.getDistance()).ewbAddressLine1(s.getEwbAddressLine1())
                .ewbAddressLine2(s.getEwbAddressLine2())
                .ledgers(s.getLedgerIds().stream()
                        .map(id -> new ShipToLedger().id(id).name(ledgers.get(id))).toList())
                .createdAt(s.getCreatedAt() == null ? null : s.getCreatedAt().atOffset(ZoneOffset.UTC));
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ShipToInvalidException(message);
        }
        return value.trim();
    }

    private static String text(JsonNullable<String> value) {
        String raw = unwrap(value);
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase();
    }

    private static <T> T unwrap(JsonNullable<T> value) {
        return value == null || !value.isPresent() ? null : value.get();
    }
}
