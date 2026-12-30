package in.lekhai.purchaseinvoice.service;

import in.lekhai.contract.model.PurchaseInvoiceItemRequest;
import in.lekhai.contract.model.PurchaseInvoicePreviewResponse;
import in.lekhai.contract.model.PurchaseInvoiceRequest;
import in.lekhai.contract.model.PurchaseInvoiceResponse;
import in.lekhai.contract.model.PurchasePlaceOfSupplySource;
import in.lekhai.contract.model.RateBasis;
import in.lekhai.error.controller.LekhaiClientException;
import in.lekhai.shop.context.model.ShopContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {"spring.flyway.enabled=true"})
class PurchaseInvoiceServiceIntegrationTest {

    private static final long SURAT_SUPPLIER = 1L;
    private static final long LOCAL_SUPPLIER = 9L;
    private static final long SAREE = 1L;
    private static final long FABRIC = 2L;
    private static final long CESS_ITEM = 3L;
    private static final LocalDate VOUCHER_DATE = LocalDate.of(2026, 11, 4);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private PurchaseInvoiceService purchaseInvoiceService;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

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
        }
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void tearDown() {
        ShopContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void interStateBillWithTdsPostsBalancedVoucherStockInAndPurchasePrice() {
        PurchaseInvoiceRequest request = request(SURAT_SUPPLIER, "SRT-101",
                item(SAREE, 10.0, 55.0, 100.0).rateBasis(RateBasis.ALTERNATE)).tdsPct(0.1).dueDays(30);

        PurchaseInvoiceResponse created = purchaseInvoiceService.create(request);

        assertThat(created.getVoucherDisplay()).isEqualTo("P/1");
        assertThat(created.getPlaceOfSupply()).isEqualTo("24");
        assertThat(created.getPlaceOfSupplySource()).isEqualTo(PurchasePlaceOfSupplySource.GSTIN);
        assertThat(created.getIsInterState()).isTrue();
        assertThat(created.getDueDate().get()).isEqualTo(VOUCHER_DATE.plusDays(30));
        assertThat(created.getItems().get(0).getGrossAmount()).isEqualTo(5500.0);
        assertThat(created.getItems().get(0).getIgstAmount()).isEqualTo(275.0);
        assertThat(created.getTotals().getNetAmount()).isEqualTo(5775.0);
        assertThat(created.getTotals().getTdsAmount()).isEqualTo(5.5);
        assertThat(created.getTotals().getPayableAmount()).isEqualTo(5769.5);
        assertThat(created.getTotals().getTotalPcs()).isEqualTo(10.0);
        assertThat(created.getTotals().getTotalAlternateQty()).isEqualTo(55.0);
        assertThat(entries(created.getVoucherId())).containsExactly(
                "6:DR:5500.00", "7:DR:275.00", "1:CR:5769.50", "8:CR:5.50");
        assertThat(jdbc.queryForObject("SELECT voucher_type FROM voucher WHERE id = ?", String.class,
                created.getVoucherId())).isEqualTo("PURCHASE");
        Map<String, Object> stock = jdbc.queryForMap("SELECT * FROM stock_ledger WHERE voucher_id = ?",
                created.getVoucherId());
        assertThat(stock.get("transaction_type")).isEqualTo("PURCHASE");
        assertThat((BigDecimal) stock.get("in_qty")).isEqualByComparingTo("10");
        assertThat((BigDecimal) stock.get("in_alt_qty")).isEqualByComparingTo("55");
        assertThat((BigDecimal) stock.get("in_rate")).isEqualByComparingTo("550");
        assertThat((BigDecimal) stock.get("in_value")).isEqualByComparingTo("5500");
        assertThat(purchasePrice(SAREE)).isEqualByComparingTo("550.00");
    }

    @Test
    void intraStateBillUsesLedgerStateAndPostsRoundedDownRoundOffAsCredit() {
        PurchaseInvoiceResponse created = purchaseInvoiceService.create(
                request(LOCAL_SUPPLIER, "L-1", item(FABRIC, 3.0, null, 100.33)).baleNo("B-7"));

        assertThat(created.getPlaceOfSupply()).isEqualTo("27");
        assertThat(created.getPlaceOfSupplySource()).isEqualTo(PurchasePlaceOfSupplySource.LEDGER);
        assertThat(created.getIsInterState()).isFalse();
        assertThat(created.getTotals().getRoundOff()).isEqualTo(-0.03);
        assertThat(created.getTotals().getNetAmount()).isEqualTo(316.0);
        assertThat(created.getItems().get(0).getBaleNo().get()).isEqualTo("B-7");
        assertThat(created.getItems().get(0).getRateBasis()).isEqualTo(RateBasis.PRIMARY);
        assertThat(entries(created.getVoucherId())).containsExactly(
                "2:DR:300.99", "3:DR:7.52", "4:DR:7.52", "5:CR:0.03", "9:CR:316.00");
    }

    @Test
    void roundedUpNetPostsRoundOffAsDebit() {
        PurchaseInvoiceResponse created = purchaseInvoiceService.create(
                request(LOCAL_SUPPLIER, "L-2", item(FABRIC, 1.0, null, 100.60)));

        assertThat(created.getTotals().getRoundOff()).isEqualTo(0.36);
        assertThat(entries(created.getVoucherId())).contains("5:DR:0.36", "9:CR:106.00");
    }

    @Test
    void cessPostsToInputCessLedgerAndOverrideReplacesOnlyPurchaseLedger() {
        PurchaseInvoiceResponse created = purchaseInvoiceService.create(
                request(LOCAL_SUPPLIER, "L-3", item(CESS_ITEM, 1.0, null, 1000.0)).purchaseLedgerId(12L));

        assertThat(created.getItems().get(0).getPurchaseLedgerId()).isEqualTo(12L);
        assertThat(created.getTotals().getCessAmount()).isEqualTo(10.0);
        assertThat(entries(created.getVoucherId())).containsExactly(
                "12:DR:1000.00", "3:DR:25.00", "4:DR:25.00", "11:DR:10.00", "9:CR:1060.00");
    }

    @Test
    void repeatedItemUpdatesPurchasePriceFromLastLineAndGetByIdRebuildsSnapshot() {
        PurchaseInvoiceResponse created = purchaseInvoiceService.create(request(LOCAL_SUPPLIER, "L-4",
                item(FABRIC, 2.0, null, 100.0), item(FABRIC, 4.0, null, 90.0).discountPct(10.0)));

        assertThat(purchasePrice(FABRIC)).isEqualByComparingTo("81.00");
        jdbc.update("UPDATE ledger SET name = 'Renamed' WHERE id = 9");
        PurchaseInvoiceResponse reloaded = purchaseInvoiceService.getById(created.getId());
        assertThat(reloaded.getParty().getName()).isEqualTo("Local Mill");
        assertThat(reloaded.getSupplierInvoiceNo()).isEqualTo("L-4");
        assertThat(reloaded.getItems()).hasSize(2);
        assertThat(reloaded.getItems().get(1).getDiscountAmount()).isEqualTo(36.0);
        assertThat(reloaded.getItems().get(1).getCgstAmount()).isEqualTo(created.getItems().get(1).getCgstAmount());
        assertThat(reloaded.getTaxes()).hasSameSizeAs(created.getTaxes());
        assertThat(reloaded.getTotals().getNetAmount()).isEqualTo(created.getTotals().getNetAmount());
        assertThatThrownBy(() -> purchaseInvoiceService.getById(999L))
                .isInstanceOf(LekhaiClientException.class).hasMessageContaining("not found");
    }

    @Test
    void previewToleratesMissingSupplierInvoiceAndDoesNotConsumeNumber() {
        PurchaseInvoiceRequest request = new PurchaseInvoiceRequest("pur", VOUCHER_DATE, LOCAL_SUPPLIER,
                List.of(item(FABRIC, 1.0, null, 100.0)));

        PurchaseInvoicePreviewResponse preview = purchaseInvoiceService.preview(request);

        assertThat(preview.getVoucherDisplay()).isEqualTo("P/1");
        assertThat(preview.getTotals().getNetAmount()).isEqualTo(105.0);
        assertUnprocessable(() -> purchaseInvoiceService.create(request), "supplier_invoice_no");
        assertUnprocessable(() -> purchaseInvoiceService.create(request.supplierInvoiceNo("X-1")),
                "supplier_invoice_date");
        PurchaseInvoiceResponse first = purchaseInvoiceService.create(request(LOCAL_SUPPLIER, "L-5",
                item(FABRIC, 1.0, null, 100.0)));
        assertThat(first.getVoucherDisplay()).isEqualTo("P/1");
        assertThat(first.getWarnings()).isEmpty();
    }

    @Test
    void supplierInvoiceDateAfterVoucherDateIsRejected() {
        PurchaseInvoiceRequest request = request(LOCAL_SUPPLIER, "L-6", item(FABRIC, 1.0, null, 100.0))
                .supplierInvoiceDate(VOUCHER_DATE.plusDays(1));

        assertUnprocessable(() -> purchaseInvoiceService.preview(request), "must not be after the voucher date");
        assertUnprocessable(() -> purchaseInvoiceService.create(request), "must not be after the voucher date");
    }

    @Test
    void duplicateSupplierInvoiceForSameSupplierAndYearIsRejectedCaseInsensitively() {
        purchaseInvoiceService.create(request(LOCAL_SUPPLIER, "ab-9", item(FABRIC, 1.0, null, 100.0)));

        assertUnprocessable(() -> purchaseInvoiceService.create(
                request(LOCAL_SUPPLIER, " AB-9 ", item(FABRIC, 1.0, null, 100.0))), "already recorded");
        PurchaseInvoiceResponse otherSupplier = purchaseInvoiceService.create(
                request(SURAT_SUPPLIER, "AB-9", item(FABRIC, 1.0, null, 100.0)));
        assertThat(otherSupplier.getVoucherDisplay()).isEqualTo("P/2");
    }

    @Test
    void partyMustBeCreditorOrCashAndNeedsGstinOrState() {
        assertUnprocessable(() -> purchaseInvoiceService.preview(
                request(10L, "C-1", item(FABRIC, 1.0, null, 100.0))), "Sundry Creditor or Cash");
        assertUnprocessable(() -> purchaseInvoiceService.preview(
                request(13L, "C-2", item(FABRIC, 1.0, null, 100.0))), "no GSTIN or state");
    }

    @Test
    void alternateRateBasisNeedsAlternateUomAndQuantity() {
        assertUnprocessable(() -> purchaseInvoiceService.preview(request(LOCAL_SUPPLIER, "A-1",
                item(SAREE, 10.0, null, 100.0).rateBasis(RateBasis.ALTERNATE))), "alternate_quantity");
        assertUnprocessable(() -> purchaseInvoiceService.preview(request(LOCAL_SUPPLIER, "A-2",
                item(FABRIC, 10.0, 5.0, 100.0).rateBasis(RateBasis.ALTERNATE))), "no alternate UOM");
    }

    @Test
    void missingConfiguredLedgersAreRejected() {
        jdbc.update("UPDATE general_ledger_setting_master SET tds_ledger_id = NULL, input_cess_ledger_id = NULL,"
                + " round_off_ledger_id = NULL");
        jdbc.update("DELETE FROM purchase_ledger_setting_master WHERE purchase_type = 'OUT_STATE'");

        assertUnprocessable(() -> purchaseInvoiceService.preview(request(LOCAL_SUPPLIER, "M-1",
                item(FABRIC, 1.0, null, 100.0)).tdsPct(1.0)), "TDS ledger");
        assertUnprocessable(() -> purchaseInvoiceService.preview(request(LOCAL_SUPPLIER, "M-2",
                item(CESS_ITEM, 1.0, null, 100.0))), "input cess ledger");
        assertUnprocessable(() -> purchaseInvoiceService.preview(request(LOCAL_SUPPLIER, "M-3",
                item(FABRIC, 1.0, null, 100.60))), "round-off ledger");
        assertUnprocessable(() -> purchaseInvoiceService.preview(request(SURAT_SUPPLIER, "M-4",
                item(FABRIC, 1.0, null, 100.0))), "out-of-state purchase ledger");
    }

    private PurchaseInvoiceRequest request(long party, String supplierInvoiceNo, PurchaseInvoiceItemRequest... items) {
        return new PurchaseInvoiceRequest("PUR", VOUCHER_DATE, party, List.of(items))
                .supplierInvoiceNo(supplierInvoiceNo).supplierInvoiceDate(VOUCHER_DATE.minusDays(2));
    }

    private PurchaseInvoiceItemRequest item(long stockItemId, double qty, Double altQty, double rate) {
        PurchaseInvoiceItemRequest item = new PurchaseInvoiceItemRequest(stockItemId, qty, rate);
        return altQty == null ? item : item.alternateQuantity(altQty);
    }

    private void assertUnprocessable(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
        assertThatThrownBy(call).isInstanceOf(LekhaiClientException.class).hasMessageContaining(message)
                .extracting(ex -> ((LekhaiClientException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    private List<String> entries(Long voucherId) {
        return jdbc.query("""
                SELECT ledger_id, debit_amount, credit_amount FROM voucher_entry
                WHERE voucher_id = ? ORDER BY line_number
                """, (rs, i) -> rs.getBigDecimal("debit_amount").signum() > 0
                ? rs.getLong("ledger_id") + ":DR:" + rs.getBigDecimal("debit_amount").setScale(2)
                : rs.getLong("ledger_id") + ":CR:" + rs.getBigDecimal("credit_amount").setScale(2), voucherId);
    }

    private BigDecimal purchasePrice(long stockItemId) {
        return jdbc.queryForObject("SELECT purchase_price FROM stock_item_master WHERE id = ?", BigDecimal.class,
                stockItemId);
    }
}
