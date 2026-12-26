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

import java.time.LocalDate;
import java.util.Locale;

/**
 * Resolves the area / broker / transport snapshots and the free-text dispatch fields. Area always comes from the
 * party ledger's default area; broker and transport come from the request. Names are read from the masters here,
 * never trusted from the client, so an id and its frozen name cannot disagree.
 */
@Component
class SalesInvoiceDispatchResolver {

    static final int BALE_NO_MAX = 50;
    static final int GR_NO_MAX = 100;
    static final int VEHICLE_NO_MAX = 20;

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
        Transport transport = transportId == null ? null : transportRepository.findById(transportId).orElseThrow(
                () -> SalesInvoiceErrors.notFound(String.format("Transport [%d] not found", transportId)));
        String transportName = transport == null ? null : transport.getName();
        String transportGstin = transport == null ? null : blankToNull(transport.getGstNo());
        String grNo = text(unwrap(request.getGrNo()), GR_NO_MAX, "gr_no");
        LocalDate grDate = unwrap(request.getGrDate());
        String vehicleNo = vehicleNo(unwrap(request.getVehicleNo()));
        boolean generateEwb = Boolean.TRUE.equals(request.getGenerateEwb());
        if (generateEwb) {
            validateEwb(transportId, vehicleNo, grNo, grDate);
            // TODO: trigger e-way bill generation via EwbProvider (GSP generate-EWB API) once it is implemented.
        }
        return new DispatchInfo(areaId, areaName, brokerId, brokerName, transportId, transportName, transportGstin,
                text(unwrap(request.getBaleNo()), BALE_NO_MAX, "bale_no"), grNo, grDate, vehicleNo, generateEwb);
    }

    /**
     * E-way bill rule: a transporter is needed, and Part-B needs either the vehicle number or the transport
     * document number with its date.
     */
    private void validateEwb(Long transportId, String vehicleNo, String grNo, LocalDate grDate) {
        if (transportId == null) {
            throw SalesInvoiceErrors.badRequest("transport_id is required when generate_ewb is true");
        }
        boolean hasTransportDoc = grNo != null && grDate != null;
        if (vehicleNo == null && !hasTransportDoc) {
            throw SalesInvoiceErrors.badRequest(
                    "vehicle_no or transport doc no (gr_no) with date (gr_date) is required when generate_ewb is true");
        }
    }

    private String vehicleNo(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        // why: e-way bill expects the registration number without spaces, upper case (e.g. MH12AB1234).
        String normalized = value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (normalized.length() > VEHICLE_NO_MAX) {
            throw SalesInvoiceErrors.badRequest("vehicle_no must be at most " + VEHICLE_NO_MAX + " characters");
        }
        return normalized;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
