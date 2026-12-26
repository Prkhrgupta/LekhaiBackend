package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.core.account_master.domain.Broker;
import in.lekhai.core.account_master.domain.Transport;
import in.lekhai.core.account_master.repository.BrokerRepository;
import in.lekhai.core.account_master.repository.TransportRepository;
import in.lekhai.purchaseinvoice.service.PreparedPurchaseInvoice.DispatchInfo;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.stereotype.Component;

/**
 * Resolves broker / transport snapshots and the free-text dispatch fields. Names are read from the masters, never
 * trusted from the client.
 */
@Component
class PurchaseInvoiceDispatchResolver {

    static final int LR_NO_MAX = 100;

    private final BrokerRepository brokerRepository;
    private final TransportRepository transportRepository;

    PurchaseInvoiceDispatchResolver(BrokerRepository brokerRepository, TransportRepository transportRepository) {
        this.brokerRepository = brokerRepository;
        this.transportRepository = transportRepository;
    }

    DispatchInfo resolve(PurchaseInvoiceRequest request) {
        Long brokerId = unwrap(request.getBrokerId());
        String brokerName = brokerId == null ? null : brokerRepository.findById(brokerId)
                .map(Broker::getName).orElseThrow(
                        () -> PurchaseInvoiceErrors.notFound(String.format("Broker [%d] not found", brokerId)));
        Long transportId = unwrap(request.getTransportId());
        String transportName = transportId == null ? null : transportRepository.findById(transportId)
                .map(Transport::getName).orElseThrow(
                        () -> PurchaseInvoiceErrors.notFound(String.format("Transport [%d] not found", transportId)));
        return new DispatchInfo(brokerId, brokerName, transportId, transportName,
                PurchaseInvoiceText.optional(unwrap(request.getLrNo()), LR_NO_MAX, "lr_no"),
                unwrap(request.getLrDate()),
                PurchaseInvoiceText.optional(unwrap(request.getBaleNo()), PurchaseInvoiceItemResolver.BALE_NO_MAX,
                        "bale_no"));
    }

    private <T> T unwrap(JsonNullable<T> value) {
        return value == null || !value.isPresent() ? null : value.get();
    }
}
