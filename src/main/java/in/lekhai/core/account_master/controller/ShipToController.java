package in.lekhai.core.account_master.controller;

import in.lekhai.authentication.utils.SecurityExpressions;
import in.lekhai.contract.api.ShipToApi;
import in.lekhai.contract.model.DropdownItem;
import in.lekhai.contract.model.ShipToRequest;
import in.lekhai.contract.model.ShipToResponse;
import in.lekhai.contract.model.ShipToSearchableField;
import in.lekhai.contract.model.ShipToSummaryPageResponse;
import in.lekhai.core.account_master.service.ShipToService;
import in.lekhai.shop.context.model.ShopContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@PreAuthorize(SecurityExpressions.IS_SHOP_OWNER)
public class ShipToController implements ShipToApi {

    private final Logger log = LoggerFactory.getLogger(this.getClass());
    private final ShipToService shipToService;

    public ShipToController(ShipToService shipToService) {
        this.shipToService = shipToService;
    }

    @Override
    public ResponseEntity<ShipToResponse> createShipTo(ShipToRequest request) {
        log.info("Got a request to create ship-to {} :: {}", ShopContext.getShopCode(), request);
        ShipToResponse response = shipToService.createShipTo(request);
        log.info("Successfully created ship-to {} :: id {}", ShopContext.getShopCode(), response.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Override
    public ResponseEntity<Void> deleteShipTo(Long id) {
        log.info("Got a request to delete ship-to {} :: id {}", ShopContext.getShopCode(), id);
        shipToService.deleteShipTo(id);
        log.info("Successfully deleted ship-to {} :: id {}", ShopContext.getShopCode(), id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<ShipToResponse> getShipTo(Long id) {
        log.info("Got a request to fetch ship-to {} :: id {}", ShopContext.getShopCode(), id);
        return ResponseEntity.ok(shipToService.getShipTo(id));
    }

    @Override
    public ResponseEntity<List<DropdownItem>> getShipToDropdownOptions(Long ledgerId) {
        log.info("Got a request to list ship-to {} :: ledgerId {}", ShopContext.getShopCode(), ledgerId);
        return ResponseEntity.ok(shipToService.listShipTos(ledgerId));
    }

    @Override
    public ResponseEntity<ShipToSummaryPageResponse> getShipToSummaries(ShipToSearchableField searchableField,
                                                                        String searchText, Long ledgerId,
                                                                        Pageable pageable) {
        log.info("Got a request to fetch ship-to summary {}", ShopContext.getShopCode());
        return ResponseEntity.ok(shipToService.listShipToSummaries(searchableField, searchText, ledgerId, pageable));
    }

    @Override
    public ResponseEntity<ShipToResponse> updateShipTo(Long id, ShipToRequest request) {
        log.info("Got a request to update ship-to {} :: id {} {}", ShopContext.getShopCode(), id, request);
        ShipToResponse response = shipToService.updateShipTo(id, request);
        log.info("Successfully updated ship-to {} :: id {}", ShopContext.getShopCode(), response.getId());
        return ResponseEntity.ok(response);
    }
}
