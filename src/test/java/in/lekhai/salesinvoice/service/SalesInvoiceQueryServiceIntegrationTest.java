package in.lekhai.salesinvoice.service;

import in.lekhai.contract.model.SalesInvoiceItemRequest;
import in.lekhai.contract.model.SalesInvoiceRequest;
import in.lekhai.contract.model.SalesInvoiceListItem;
import in.lekhai.contract.model.SalesInvoiceListResponse;
import in.lekhai.contract.model.SalesInvoiceSearchableField;
import in.lekhai.contract.model.SalesInvoiceSummaryResponse;
import in.lekhai.salesinvoice.repository.SalesInvoiceRegisterFilter;
import in.lekhai.error.controller.LekhaiClientException;
import in.lekhai.shop.context.model.ShopContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {"spring.flyway.enabled=true"})
class SalesInvoiceQueryServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private SalesInvoiceService salesInvoiceService;

    @Autowired
    private SalesInvoiceQueryService queryService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void setUp() throws Exception {
        ShopContext.setShopCode(1);
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("financialYearStart", "2026")
                .claim("scope", "SHOP_OWNER").claim("shop_code", 1).claim("subject", "tester").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET app.shop_code = '1'");
            statement.execute("""
                    TRUNCATE sales_invoice_tax, sales_invoice_item, sales_invoice, stock_ledger, voucher_entry,
                    voucher, custom_voucher_series, sale_ledger_setting_master, general_ledger_setting_master,
                    stock_item_master, commodity_master, uom_master, item_category_master, ledger_address,
                    ledger, account_group, shops, categories RESTART IDENTITY CASCADE
                    """);
            seed(statement);
            seedRegister(statement);
        }
        createRegisterData();
    }

    @AfterEach
    void tearDown() {
        ShopContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void dateRangeIsInclusiveAndSeriesFilterNarrowsRows() {
        SalesInvoiceRegisterFilter all = filter(date(1), date(3), null, null, null);
        assertThat(list(all, PageRequest.of(0, 50)).getData()).hasSize(3);
        assertThat(list(filter(date(2), date(2), null, null, null), PageRequest.of(0, 50)).getData()).hasSize(1);
        assertThat(list(filter(date(1), date(3), 1L, null, null), PageRequest.of(0, 50)).getData()).hasSize(2);
        assertThat(list(filter(date(1), date(3), 2L, null, null), PageRequest.of(0, 50)).getData()).hasSize(1);
    }

    @Test
    void searchesByEachFieldAndEscapesWildcards() {
        assertThat(names(filter(date(1), date(3), null, SalesInvoiceSearchableField.PARTY_NAME, "zeta")))
                .containsExactly("Zeta Traders");
        assertThat(names(filter(date(1), date(3), null, SalesInvoiceSearchableField.GSTIN, "27ABCDE")))
                .containsExactly("Customer A", "Customer A");
        assertThat(names(filter(date(1), date(3), 1L, SalesInvoiceSearchableField.BILL_NO, "2")))
                .containsExactly("Customer A");
        assertThat(names(filter(date(1), date(3), null, SalesInvoiceSearchableField.PARTY_NAME, "%")))
                .isEmpty();
        assertThat(names(filter(date(1), date(3), null, SalesInvoiceSearchableField.PARTY_NAME, "  ")))
                .hasSize(3);
    }

    @Test
    void sortsByWhitelistedPropertyAndRejectsOthers() {
        SalesInvoiceRegisterFilter filter = filter(date(1), date(3), null, null, null);
        Pageable byNetDesc = PageRequest.of(0, 50, Sort.by(Sort.Order.desc("net_amount")));
        List<Double> nets = list(filter, byNetDesc).getData().stream()
                .map(SalesInvoiceListItem::getNetAmount).toList();
        assertThat(nets).isSortedAccordingTo(java.util.Comparator.reverseOrder());

        Pageable bad = PageRequest.of(0, 50, Sort.by("party_name_snapshot; DROP TABLE x"));
        assertThatThrownBy(() -> queryService.list(filter, bad)).isInstanceOf(LekhaiClientException.class);
    }

    @Test
    void summaryEqualsSumOfAllListRowsAndPagingDoesNotChangeIt() {
        SalesInvoiceRegisterFilter filter = filter(date(1), date(3), null, null, null);
        SalesInvoiceListResponse firstPage = list(filter, PageRequest.of(0, 2));
        SalesInvoiceListResponse all = list(filter, PageRequest.of(0, 50));
        SalesInvoiceSummaryResponse summary = queryService.summary(filter);

        assertThat(firstPage.getData()).hasSize(2);
        assertThat(firstPage.getPagination().getTotalElements()).isEqualTo(3L);
        assertThat(firstPage.getPagination().getTotalPages()).isEqualTo(2);
        assertThat(summary.getNetAmount()).isEqualTo(sum(all, SalesInvoiceListItem::getNetAmount));
        assertThat(summary.getTaxableAmount()).isEqualTo(sum(all, SalesInvoiceListItem::getTaxableAmount));
        assertThat(summary.getCgstAmount()).isEqualTo(sum(all, SalesInvoiceListItem::getCgstAmount));
    }

    @Test
    void emptyRangeGivesZeroTotalsAndInvalidInputsAreRejected() {
        SalesInvoiceSummaryResponse empty = queryService.summary(filter(date(10), date(12), null, null, null));
        assertThat(empty.getNetAmount()).isZero();
        assertThat(empty.getIgstAmount()).isZero();

        assertThatThrownBy(() -> queryService.summary(filter(date(3), date(1), null, null, null)))
                .isInstanceOf(LekhaiClientException.class).hasMessageContaining("to_date");
        assertThatThrownBy(() -> queryService.list(filter(date(1), date(3), null, null, null),
                PageRequest.of(0, 101))).isInstanceOf(LekhaiClientException.class);
    }

    @Test
    void rowsCarryStateNameForPlaceOfSupply() {
        SalesInvoiceListItem row = list(filter(date(1), date(1), null, null, null), PageRequest.of(0, 5))
                .getData().get(0);
        assertThat(row.getPlaceOfSupplyCode()).isEqualTo("27");
        assertThat(row.getPlaceOfSupplyName().get()).isEqualTo("Maharashtra");
        assertThat(row.getAddChargesAmount()).isZero();
    }

    @Test
    void rowsCarryTransportSnapshotsAndAreNullWhenNotSet() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET app.shop_code = '1'");
            statement.execute("""
                    UPDATE sales_invoice SET area_name_snapshot = 'Surat', broker_name_snapshot = 'Ramesh',
                    transport_name_snapshot = 'Shree Travels', bale_no = '12 to 15', gr_no = 'GR-88231',
                    gr_date = DATE '2026-11-02' WHERE bill_date = DATE '2026-11-01'
                    """);
        }
        List<SalesInvoiceListItem> rows = list(filter(date(1), date(2), null, null, null), PageRequest.of(0, 5))
                .getData();
        SalesInvoiceListItem withDetails = rows.get(0);
        assertThat(withDetails.getAreaName().get()).isEqualTo("Surat");
        assertThat(withDetails.getBrokerName().get()).isEqualTo("Ramesh");
        assertThat(withDetails.getTransportName().get()).isEqualTo("Shree Travels");
        assertThat(withDetails.getBaleNo().get()).isEqualTo("12 to 15");
        assertThat(withDetails.getGrNo().get()).isEqualTo("GR-88231");
        assertThat(withDetails.getGrDate().get()).isEqualTo(LocalDate.of(2026, 11, 2));

        SalesInvoiceListItem without = rows.get(1);
        assertThat(without.getAreaName().orElse(null)).isNull();
        assertThat(without.getGrDate().orElse(null)).isNull();
    }

    private SalesInvoiceListResponse list(SalesInvoiceRegisterFilter filter, Pageable pageable) {
        return queryService.list(filter, pageable);
    }

    private List<String> names(SalesInvoiceRegisterFilter filter) {
        return list(filter, PageRequest.of(0, 50)).getData().stream()
                .map(SalesInvoiceListItem::getPartyName).toList();
    }

    private double sum(SalesInvoiceListResponse response,
                       java.util.function.ToDoubleFunction<SalesInvoiceListItem> getter) {
        return java.math.BigDecimal.valueOf(response.getData().stream().mapToDouble(getter).sum())
                .setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    private SalesInvoiceRegisterFilter filter(LocalDate from, LocalDate to, Long seriesId,
                                              SalesInvoiceSearchableField field, String text) {
        return new SalesInvoiceRegisterFilter(from, to, seriesId, field, text);
    }

    private LocalDate date(int day) {
        return LocalDate.of(2026, 11, day);
    }

    private SalesInvoiceRequest request(String series, LocalDate date, long partyId) {
        return new SalesInvoiceRequest(series, date, partyId,
                List.of(new SalesInvoiceItemRequest(1L, 10.0, 250.0).discountPct(5.0)));
    }

    // why: next_number=10 avoids the pre-existing uk_voucher_number clash (V15) between two SALES series.
    private void seedRegister(Statement s) throws Exception {
        s.execute("""
                INSERT INTO ledger (id, name, account_group_id, opening_balance, opening_balance_type, shop_code)
                VALUES (6, 'Zeta Traders', 1, 0, 'DR', 1)
                """);
        s.execute("INSERT INTO ledger_address (ledger_id, city, state_id, shop_code) VALUES (6, 'Pune', 'MH', 1)");
        s.execute("""
                INSERT INTO custom_voucher_series (voucher_type, series_code, financial_year, prefix, next_number, shop_code)
                VALUES ('SALES', 'GS2', '2026-27', 'GS2/', 10, 1)
                """);
    }

    private void createRegisterData() throws Exception {
        salesInvoiceService.create(request("GST", date(1), 1L));
        salesInvoiceService.create(request("GST", date(3), 1L));
        salesInvoiceService.create(request("GS2", date(2), 6L));
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET app.shop_code = '1'");
            statement.execute("UPDATE sales_invoice SET party_gstin_snapshot = '27ABCDE1234F1Z5' WHERE party_ledger_id = 1");
        }
    }

    private void seed(Statement s) throws Exception {
        s.execute("""
                INSERT INTO state (state_code, state_name, gst_code, type)
                VALUES ('MH','Maharashtra','27','State'), ('KA','Karnataka','29','State')
                ON CONFLICT DO NOTHING
                """);
        s.execute("INSERT INTO categories (id, name) VALUES (1, 'SAREE')");
        s.execute("""
                INSERT INTO shops (shop_code, firm_name, category_id, state_code)
                VALUES (1, 'Test Firm', 1, 'MH')
                """);
        s.execute("""
                INSERT INTO account_group (id, name, nature, behaviour, shop_code) VALUES
                (1, 'Sundry Debtors', 'ASSET', 'DR', 1), (2, 'Sales Account', 'INCOME', 'CR', 1),
                (3, 'Duties & Taxes', 'LIABILITY', 'CR', 1), (4, 'Indirect Expenses', 'EXPENSE', 'DR', 1)
                """);
        s.execute("""
                INSERT INTO ledger (id, name, account_group_id, opening_balance, opening_balance_type, shop_code)
                VALUES (1, 'Customer A', 1, 0, 'DR', 1), (2, 'Sales 5%', 2, 0, 'CR', 1),
                       (3, 'CGST 2.5%', 3, 0, 'CR', 1), (4, 'SGST 2.5%', 3, 0, 'CR', 1),
                       (5, 'Round Off', 4, 0, 'DR', 1)
                """);
        s.execute("INSERT INTO ledger_address (ledger_id, city, state_id, shop_code) VALUES (1, 'Mumbai', 'MH', 1)");
        s.execute("""
                INSERT INTO sale_ledger_setting_master (sale_ledger_id, sale_type, gst_rate, cgst_ledger_id,
                                                        sgst_ledger_id, shop_code)
                VALUES (2, 'IN_STATE', 5, 3, 4, 1)
                """);
        s.execute("INSERT INTO general_ledger_setting_master (round_off_ledger_id, shop_code) VALUES (5, 1)");
        s.execute("""
                INSERT INTO custom_voucher_series (voucher_type, series_code, financial_year, prefix, shop_code)
                VALUES ('SALES', 'GST', '2026-27', 'GST/', 1)
                """);
        s.execute("INSERT INTO uom_master (id, unit_name, quantity_code, shop_code) VALUES (1, 'Meter', 'MTR', 1)");
        s.execute("INSERT INTO item_category_master (id, name, shop_code) VALUES (1, 'Shirting', 1)");
        s.execute("""
                INSERT INTO commodity_master (item_id, item_name, hsn_sac_code, gst_rate, shop_code)
                VALUES (1, 'Cotton', '5208', 5, 1)
                """);
        s.execute("""
                INSERT INTO stock_item_master (id, item_name, item_category_id, commodity_id, primary_uom_id,
                                               purchase_price, opening_qty, shop_code)
                VALUES (1, 'Cotton Shirting', 1, 1, 1, 200, 100, 1)
                """);
    }
}
