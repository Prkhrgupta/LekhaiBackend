package in.lekhai.salesinvoice.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One Sale Register row as read from {@code sales_invoice} joined to {@code state}.
 */
public record SalesInvoiceRegisterRow(
        Long id,
        Long billNo,
        String billDisplay,
        LocalDate billDate,
        String partyName,
        String partyGstin,
        String placeOfSupplyCode,
        String placeOfSupplyName,
        String areaName,
        String brokerName,
        String transportName,
        String baleNo,
        String grNo,
        LocalDate grDate,
        BigDecimal goodsAmount,
        BigDecimal discountAmount,
        BigDecimal addChargesAmount,
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal roundOff,
        BigDecimal netAmount
) {
}
