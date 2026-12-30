package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceItemRequest;
import in.lekhai.contract.model.PurchaseInvoiceListItem;
import in.lekhai.contract.model.PurchaseInvoiceListResponse;
import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.contract.model.PurchaseInvoiceSearchableField;
import in.lekhai.contract.model.PurchaseInvoiceSummaryResponse;
import in.lekhai.error.controller.LekhaiClientException;
import in.lekhai.purchaseinvoice.repository.PurchaseInvoiceRegisterFilter;
import in.lekhai.shop.context.model.ShopContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {"spring.flyway.enabled=true"})
class PurchaseInvoiceQueryServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private PurchaseInvoiceService purchaseInvoiceService;

    @Autowired
    private PurchaseInvoiceQueryService queryService;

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
                    TRUNCATE purchase_invoice_tax, purchase_invoice_item, purchase_invoice, stock_ledger,
                    voucher_entry, voucher, custom_voucher_series, purchase_ledger_setting_master,
                    general_ledger_setting_master, stock_item_master, commodity_master, uom_master,
                    item_factory_master, ledger_address, ledger, account_group, shops, categories, broker, transport
                    RESTART IDENTITY CASCADE
                    """);
            PurchaseInvoiceTestSeed.seed(statement);
            // why: V15 uk_voucher_number is per voucher type, so a second series must not reuse voucher no. 1.
            statement.execute("""
                    INSERT INTO custom_voucher_series (voucher_type, series_code, financial_year, prefix,
                                                       next_number, shop_code)
                    VALUES ('PURCHASE', 'CASH', '2026-27', 'C/', 10, 1)
                    """);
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
        assertThat(list(filter(date(1), date(3), null, null, null), PageRequest.of(0, 50)).getData()).hasSize(3);
        assertThat(list(filter(date(2), date(2), null, null, null), PageRequest.of(0, 50)).getData()).hasSize(1);
        assertThat(list(filter(date(1), date(3), 1L, null, null), PageRequest.of(0, 50)).getData()).hasSize(2);
        assertThat(list(filter(date(1), date(3), 2L, null, null), PageRequest.of(0, 50)).getData()).hasSize(1);
    }

    @Test
    void defaultOrderIsVoucherDateThenVoucherNoAndRowCarriesSupplierFields() {
        List<PurchaseInvoiceListItem> rows = list(filter(date(1), date(3), null, null, null),
                PageRequest.of(0, 50)).getData();

        assertThat(rows).extracting(PurchaseInvoiceListItem::getVoucherDisplay).containsExactly("P/1", "C/10", "P/2");
        PurchaseInvoiceListItem first = rows.get(0);
        assertThat(first.getSupplierInvoiceNo()).isEqualTo("SRT-1");
        assertThat(first.getSupplierInvoiceDate()).isEqualTo(date(1));
        assertThat(first.getPartyGstin().get()).isEqualTo("24AAACS1234A1Z5");
        assertThat(first.getTdsAmount()).isEqualTo(1.0);
        assertThat(first.getDueDate().get()).isEqualTo(date(16));
    }

    @Test
    void searchesByEachField() {
        assertThat(suppliers(PurchaseInvoiceSearchableField.SUPPLIER_INVOICE_NO, "srt")).containsExactly("SRT-1");
        assertThat(suppliers(PurchaseInvoiceSearchableField.PARTY_NAME, "local"))
                .containsExactly("LM-1", "LM-2");
        assertThat(suppliers(PurchaseInvoiceSearchableField.GSTIN, "24AAA")).containsExactly("SRT-1");
        assertThat(suppliers(PurchaseInvoiceSearchableField.VOUCHER_NO, "1")).containsExactly("SRT-1");
        assertThat(suppliers(PurchaseInvoiceSearchableField.VOUCHER_NO, "10")).containsExactly("LM-1");
        assertThat(suppliers(PurchaseInvoiceSearchableField.VOUCHER_NO, "C/")).containsExactly("LM-1");
        assertThat(suppliers(PurchaseInvoiceSearchableField.PARTY_NAME, "%")).isEmpty();
        assertThat(suppliers(PurchaseInvoiceSearchableField.PARTY_NAME, "  ")).hasSize(3);
    }

    @Test
    void sortsByWhitelistedPropertyAndRejectsOthers() {
        PurchaseInvoiceRegisterFilter filter = filter(date(1), date(3), null, null, null);
        Pageable byNetDesc = PageRequest.of(0, 50, Sort.by(Sort.Order.desc("net_amount")));
        List<Double> nets = list(filter, byNetDesc).getData().stream()
                .map(PurchaseInvoiceListItem::getNetAmount).toList();
        assertThat(nets).isSortedAccordingTo(Comparator.reverseOrder());

        Pageable bad = PageRequest.of(0, 50, Sort.by("party_name_snapshot; DROP TABLE x"));
        assertThatThrownBy(() -> queryService.list(filter, bad)).isInstanceOf(LekhaiClientException.class);
    }

    @Test
    void summaryEqualsSumOfAllRowsAndIgnoresPaging() {
        PurchaseInvoiceRegisterFilter filter = filter(date(1), date(3), null, null, null);
        PurchaseInvoiceListResponse firstPage = list(filter, PageRequest.of(0, 2));
        PurchaseInvoiceListResponse all = list(filter, PageRequest.of(0, 50));
        PurchaseInvoiceSummaryResponse summary = queryService.summary(filter);

        assertThat(firstPage.getData()).hasSize(2);
        assertThat(firstPage.getPagination().getTotalElements()).isEqualTo(3L);
        assertThat(firstPage.getPagination().getTotalPages()).isEqualTo(2);
        assertThat(summary.getNetAmount()).isEqualTo(sum(all, PurchaseInvoiceListItem::getNetAmount));
        assertThat(summary.getTaxableAmount()).isEqualTo(sum(all, PurchaseInvoiceListItem::getTaxableAmount));
        assertThat(summary.getIgstAmount()).isEqualTo(sum(all, PurchaseInvoiceListItem::getIgstAmount));
        assertThat(summary.getCgstAmount()).isEqualTo(sum(all, PurchaseInvoiceListItem::getCgstAmount));
        assertThat(summary.getCessAmount()).isEqualTo(sum(all, PurchaseInvoiceListItem::getCessAmount));
        assertThat(summary.getTdsAmount()).isEqualTo(1.0);
        PurchaseInvoiceSummaryResponse searched = queryService.summary(
                filter(date(1), date(3), null, PurchaseInvoiceSearchableField.PARTY_NAME, "local"));
        assertThat(searched.getTdsAmount()).isZero();
    }

    @Test
    void cancelledRowsAreExcludedAndInvalidInputsAreRejected() {
        new JdbcTemplate(dataSource).update("UPDATE purchase_invoice SET status = 'CANCELLED' WHERE voucher_no = 2");
        assertThat(list(filter(date(1), date(3), null, null, null), PageRequest.of(0, 50)).getData()).hasSize(2);

        PurchaseInvoiceSummaryResponse empty = queryService.summary(filter(date(10), date(12), null, null, null));
        assertThat(empty.getNetAmount()).isZero();
        assertThatThrownBy(() -> queryService.summary(filter(date(3), date(1), null, null, null)))
                .isInstanceOf(LekhaiClientException.class).hasMessageContaining("to_date");
        assertThatThrownBy(() -> queryService.list(filter(date(1), date(3), null, null, null),
                PageRequest.of(0, 101))).isInstanceOf(LekhaiClientException.class).hasMessageContaining("size");
    }

    private void createRegisterData() {
        purchaseInvoiceService.create(request("PUR", 1, 1L, "SRT-1", 1000.0).tdsPct(0.1).dueDays(15));
        purchaseInvoiceService.create(request("CASH", 2, 9L, "LM-1", 500.0));
        purchaseInvoiceService.create(request("PUR", 3, 9L, "LM-2", 250.0));
    }

    private PurchaseInvoiceRequest request(String series, int day, long party, String supplierNo, double rate) {
        return new PurchaseInvoiceRequest(series, date(day), party,
                List.of(new PurchaseInvoiceItemRequest(2L, 1.0, rate)))
                .supplierInvoiceNo(supplierNo).supplierInvoiceDate(date(day));
    }

    private List<String> suppliers(PurchaseInvoiceSearchableField field, String text) {
        return list(filter(date(1), date(3), null, field, text), PageRequest.of(0, 50)).getData().stream()
                .map(PurchaseInvoiceListItem::getSupplierInvoiceNo).toList();
    }

    private PurchaseInvoiceListResponse list(PurchaseInvoiceRegisterFilter filter, Pageable pageable) {
        return queryService.list(filter, pageable);
    }

    private PurchaseInvoiceRegisterFilter filter(LocalDate from, LocalDate to, Long seriesId,
                                                 PurchaseInvoiceSearchableField field, String text) {
        return new PurchaseInvoiceRegisterFilter(from, to, seriesId, field, text);
    }

    private double sum(PurchaseInvoiceListResponse response, Function<PurchaseInvoiceListItem, Double> field) {
        return response.getData().stream().map(field).mapToDouble(Double::doubleValue).sum();
    }

    private LocalDate date(int day) {
        return LocalDate.of(2026, 11, day);
    }
}
