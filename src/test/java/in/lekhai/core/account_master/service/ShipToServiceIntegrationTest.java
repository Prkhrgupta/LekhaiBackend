package in.lekhai.core.account_master.service;

import in.lekhai.contract.model.DropdownItem;
import in.lekhai.contract.model.ShipToLedger;
import in.lekhai.contract.model.ShipToRequest;
import in.lekhai.contract.model.ShipToResponse;
import in.lekhai.contract.model.ShipToSearchableField;
import in.lekhai.contract.model.ShipToSummaryPageResponse;
import in.lekhai.error.controller.shipto.exception.ShipToAlreadyExistsException;
import in.lekhai.error.controller.shipto.exception.ShipToInUseException;
import in.lekhai.error.controller.shipto.exception.ShipToInvalidException;
import in.lekhai.error.controller.shipto.exception.ShipToNotFoundException;
import in.lekhai.shop.context.model.ShopContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {"spring.flyway.enabled=true"})
class ShipToServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private ShipToService shipToService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void setUp() throws Exception {
        ShopContext.setShopCode(1);
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET app.shop_code = '1'");
            statement.execute("""
                    TRUNCATE sales_invoice, ship_to_ledger, ship_to, ledger, account_group
                    RESTART IDENTITY CASCADE
                    """);
            seed(statement);
        }
    }

    @AfterEach
    void tearDown() {
        ShopContext.clear();
    }

    @Test
    void createsShipToWithLinkedLedgersAndStateName() {
        ShipToResponse created = shipToService.createShipTo(request("  Godown 1 ").ledgerIds(List.of(1L, 2L, 1L)));

        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("Godown 1");
        assertThat(created.getStateName().get()).isEqualTo("Maharashtra");
        assertThat(created.getLedgers()).extracting(ShipToLedger::getName)
                .containsExactly("Customer A", "Supplier B");
        assertThat(shipToService.getShipTo(created.getId()).getLedgers()).hasSize(2);
    }

    @Test
    void allowsShipToWithoutLedgers() {
        ShipToResponse created = shipToService.createShipTo(request("Loose"));

        assertThat(created.getLedgers()).isEmpty();
    }

    @Test
    void rejectsLedgerOutsidePartyGroupsAndUnknownState() {
        assertThatThrownBy(() -> shipToService.createShipTo(request("X").ledgerIds(List.of(3L))))
                .isInstanceOf(ShipToInvalidException.class).hasMessageContaining("Sales 5%");
        assertThatThrownBy(() -> shipToService.createShipTo(request("X").ledgerIds(List.of(99L))))
                .isInstanceOf(ShipToInvalidException.class).hasMessageContaining("[99]");
        assertThatThrownBy(() -> shipToService.createShipTo(request("X").stateId("ZZ")))
                .isInstanceOf(ShipToInvalidException.class).hasMessageContaining("state");
    }

    @Test
    void rejectsDuplicateNameIgnoringCaseButAllowsSameNameOnUpdate() {
        ShipToResponse created = shipToService.createShipTo(request("Godown 1"));

        assertThatThrownBy(() -> shipToService.createShipTo(request("GODOWN 1")))
                .isInstanceOf(ShipToAlreadyExistsException.class);
        ShipToResponse updated = shipToService.updateShipTo(created.getId(),
                request("Godown 1").location("Pune").ledgerIds(List.of(2L)));
        assertThat(updated.getLocation().get()).isEqualTo("Pune");
        assertThat(updated.getLedgers()).extracting(ShipToLedger::getId).containsExactly(2L);
    }

    @Test
    void dropdownAndSummaryFilterByLinkedLedger() {
        shipToService.createShipTo(request("A Godown").ledgerIds(List.of(1L)));
        shipToService.createShipTo(request("B Godown").location("Surat").ledgerIds(List.of(1L, 2L)));
        shipToService.createShipTo(request("C Godown"));

        assertThat(shipToService.listShipTos(1L)).extracting(DropdownItem::getLabel)
                .containsExactly("A Godown", "B Godown");
        assertThat(shipToService.listShipTos(null)).hasSize(3);
        ShipToSummaryPageResponse page = shipToService.listShipToSummaries(
                ShipToSearchableField.LOCATION, "sur", 2L, PageRequest.of(0, 10));
        assertThat(page.getData()).extracting(ShipToResponse::getName).containsExactly("B Godown");
        assertThat(page.getPagination().getTotalElements()).isEqualTo(1L);
        assertThat(page.getData().get(0).getLedgers()).hasSize(2);
    }

    @Test
    void deleteIsSoftAndReleasesNameAndLinks() {
        ShipToResponse created = shipToService.createShipTo(request("Godown 1").ledgerIds(List.of(1L)));

        shipToService.deleteShipTo(created.getId());

        assertThatThrownBy(() -> shipToService.getShipTo(created.getId())).isInstanceOf(ShipToNotFoundException.class);
        assertThat(shipToService.listShipTos(1L)).isEmpty();
        assertThat(shipToService.createShipTo(request("Godown 1")).getId()).isNotEqualTo(created.getId());
    }

    @Test
    void deleteIsBlockedWhileAnInvoiceUsesTheShipTo() {
        ShipToResponse created = shipToService.createShipTo(request("Godown 1").ledgerIds(List.of(1L)));
        new JdbcTemplate(dataSource).update("""
                ALTER TABLE sales_invoice DISABLE TRIGGER ALL
                """);
        try {
            insertInvoiceUsing(created.getId());
            assertThatThrownBy(() -> shipToService.deleteShipTo(created.getId()))
                    .isInstanceOf(ShipToInUseException.class);
        } finally {
            new JdbcTemplate(dataSource).update("ALTER TABLE sales_invoice ENABLE TRIGGER ALL");
        }
    }

    private void insertInvoiceUsing(Long shipToId) {
        // why: a real invoice needs the whole voucher/series setup; FK triggers are off so only ship_to_id matters.
        new JdbcTemplate(dataSource).update("""
                INSERT INTO sales_invoice (shop_code, voucher_id, series_id, series_code_snapshot, bill_no,
                    bill_display, financial_year, bill_date, party_ledger_id, party_name_snapshot, ship_to_id,
                    place_of_supply, place_of_supply_source)
                VALUES (1, 1, 1, 'GST', 1, 'GST/1', '2026-27', DATE '2026-11-04', 1, 'Customer A', ?, '27', 'LEDGER')
                """, shipToId);
    }

    private static ShipToRequest request(String name) {
        return new ShipToRequest().name(name).stateId("MH");
    }

    private void seed(Statement s) throws Exception {
        s.execute("""
                INSERT INTO state (state_code, state_name, gst_code, type)
                VALUES ('MH','Maharashtra','27','State') ON CONFLICT DO NOTHING
                """);
        s.execute("""
                INSERT INTO account_group (id, name, nature, behaviour, shop_code) VALUES
                (1, 'Sundry Debtors', 'ASSET', 'DR', 1), (2, 'Sundry Creditors', 'LIABILITY', 'CR', 1),
                (3, 'Sales Account', 'INCOME', 'CR', 1)
                """);
        s.execute("""
                INSERT INTO ledger (id, name, account_group_id, opening_balance, opening_balance_type, shop_code)
                VALUES (1, 'Customer A', 1, 0, 'DR', 1), (2, 'Supplier B', 2, 0, 'CR', 1),
                       (3, 'Sales 5%', 3, 0, 'CR', 1)
                """);
    }
}
