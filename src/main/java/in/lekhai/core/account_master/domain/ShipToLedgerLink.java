package in.lekhai.core.account_master.domain;

import org.springframework.data.relational.core.mapping.Table;

/**
 * One ship-to ↔ ledger link. {@code shop_code} is filled by the column default from the RLS session setting.
 */
@Table("ship_to_ledger")
public record ShipToLedgerLink(Long ledgerId) {
}
