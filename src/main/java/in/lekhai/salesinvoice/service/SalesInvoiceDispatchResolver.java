package in.lekhai.salesinvoice.service;

import in.lekhai.contract.model.SalesInvoiceRequest;
import in.lekhai.core.account_master.domain.Area;
import in.lekhai.core.account_master.domain.Broker;
import in.lekhai.core.account_master.domain.Transport;
import in.lekhai.core.account_master.repository.AreaRepository;
import in.lekhai.core.account_master.repository.BrokerRepository;
import in.lekhai.core.account_master.repository.TransportRepository;
import in.lekhai.salesinvoice.service.PreparedInvoice.DispatchInfo;
import in.lekhai.salesinvoice.service.PreparedInvoice.PartyInfo;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.stereotype.Component;

/**
 * Resolves the area / broker / transport snapshots and the free-text dispatch fields. Area always comes from the
 * party ledger's default area; broker and transport come from the request. Names are read from the masters here,
 * never trusted from the client, so an id and its frozen name cannot disagree.
 */
@Component
class SalesInvoiceDispatchResolver {

    static final int BALE_NO_MAX = 50;
    static final int GR_NO_MAX = 100;

    private final AreaRepository areaRepository;
    private final BrokerRepository brokerRepository;
    private final TransportRepository transportRepository;

    SalesInvoiceDispatchResolver(AreaRepository areaRepository, BrokerRepository brokerRepository,
                                 TransportRepository transportRepository) {
        this.areaRepository = areaRepository;
        this.brokerRepository = brokerRepository;
        this.transportRepository = transportRepository;
    }

    DispatchInfo resolve(SalesInvoiceRequest request, PartyInfo party) {
        Long areaId = party.defaultAreaId();
        String areaName = areaId == null ? null : areaRepository.findById(areaId)
                .map(Area::getAreaName).orElse(null);
        if (areaName == null) {
            // why: a dangling default must not block billing; the invoice simply carries no area.
            areaId = null;
        }
        Long brokerId = unwrap(request.getBrokerId());
        String brokerName = brokerId == null ? null : brokerRepository.findById(brokerId)
                .map(Broker::getName).orElseThrow(
                        () -> SalesInvoiceErrors.notFound(String.format("Broker [%d] not found", brokerId)));
        Long transportId = unwrap(request.getTransportId());
        String transportName = transportId == null ? null : transportRepository.findById(transportId)
                .map(Transport::getName).orElseThrow(
                        () -> SalesInvoiceErrors.notFound(String.format("Transport [%d] not found", transportId)));
        return new DispatchInfo(areaId, areaName, brokerId, brokerName, transportId, transportName,
                text(unwrap(request.getBaleNo()), BALE_NO_MAX, "bale_no"),
                text(unwrap(request.getGrNo()), GR_NO_MAX, "gr_no"), unwrap(request.getGrDate()));
    }

    private String text(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw SalesInvoiceErrors.badRequest(field + " must be at most " + max + " characters");
        }
        return trimmed;
    }

    private <T> T unwrap(JsonNullable<T> value) {
        return value == null || !value.isPresent() ? null : value.get();
    }
}
