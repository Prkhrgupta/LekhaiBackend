package in.lekhai.purchaseinvoice.repository;

import in.lekhai.contract.model.PurchaseInvoiceSearchableField;
import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Read-only Purchase Register queries. Shop isolation comes from RLS on the shop-scoped transaction, so there is
 * no manual shop_code predicate here.
 */
@Repository
public class PurchaseInvoiceRegisterRepository {

    static final Map<String, String> SORT_COLUMNS = Map.of(
            "voucher_date", "pi.voucher_date",
            "voucherDate", "pi.voucher_date",
            "voucher_no", "pi.voucher_no",
            "voucherNo", "pi.voucher_no",
            "net_amount", "pi.net_amount",
            "netAmount", "pi.net_amount");

    private static final String SELECT_ROWS = """
            SELECT pi.id, pi.voucher_no, pi.voucher_display, pi.voucher_date, pi.supplier_invoice_no,
                   pi.supplier_invoice_date, pi.party_name_snapshot, pi.party_gstin_snapshot,
                   pi.broker_name_snapshot, pi.transport_name_snapshot, pi.lr_no, pi.bale_no, pi.due_date,
                   pi.total_goods_value, pi.total_discount, pi.total_taxable, pi.cgst_amt, pi.sgst_amt,
                   pi.igst_amt, pi.cess_amt, pi.round_off, pi.net_amount, pi.tds_amount
            FROM purchase_invoice pi
            """;

    private static final String SELECT_TOTALS = """
            SELECT COALESCE(SUM(pi.total_taxable), 0) AS taxable, COALESCE(SUM(pi.cgst_amt), 0) AS cgst,
                   COALESCE(SUM(pi.sgst_amt), 0) AS sgst, COALESCE(SUM(pi.igst_amt), 0) AS igst,
                   COALESCE(SUM(pi.cess_amt), 0) AS cess, COALESCE(SUM(pi.net_amount), 0) AS net,
                   COALESCE(SUM(pi.tds_amount), 0) AS tds
            FROM purchase_invoice pi
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public PurchaseInvoiceRegisterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<PurchaseInvoiceRegisterRow> findPage(PurchaseInvoiceRegisterFilter filter, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(filter, params);
        params.addValue("limit", pageable.getPageSize());
        params.addValue("offset", pageable.getOffset());
        String sql = SELECT_ROWS + where + orderBy(pageable.getSort()) + " LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, this::mapRow);
    }

    public long count(PurchaseInvoiceRegisterFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM purchase_invoice pi " + buildWhere(filter, params);
        Long total = jdbc.queryForObject(sql, params, Long.class);
        return total == null ? 0L : total;
    }

    public PurchaseInvoiceRegisterTotals totals(PurchaseInvoiceRegisterFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = SELECT_TOTALS + buildWhere(filter, params);
        return jdbc.queryForObject(sql, params, (rs, i) -> new PurchaseInvoiceRegisterTotals(
                rs.getBigDecimal("taxable"), rs.getBigDecimal("cgst"), rs.getBigDecimal("sgst"),
                rs.getBigDecimal("igst"), rs.getBigDecimal("cess"), rs.getBigDecimal("net"),
                rs.getBigDecimal("tds")));
    }

    private String buildWhere(PurchaseInvoiceRegisterFilter filter, MapSqlParameterSource params) {
        List<String> clauses = new ArrayList<>();
        clauses.add("pi.status = 'ACTIVE'");
        clauses.add("pi.voucher_date BETWEEN :fromDate AND :toDate");
        params.addValue("fromDate", filter.fromDate());
        params.addValue("toDate", filter.toDate());
        if (filter.seriesId() != null) {
            clauses.add("pi.series_id = :seriesId");
            params.addValue("seriesId", filter.seriesId());
        }
        String search = searchClause(filter, params);
        if (search != null) {
            clauses.add(search);
        }
        return " WHERE " + String.join(" AND ", clauses);
    }

    private String searchClause(PurchaseInvoiceRegisterFilter filter, MapSqlParameterSource params) {
        String text = filter.searchText() == null ? "" : filter.searchText().trim();
        if (text.isEmpty() || filter.searchField() == null) {
            return null;
        }
        if (filter.searchField() == PurchaseInvoiceSearchableField.VOUCHER_NO && text.matches("\\d{1,18}")) {
            params.addValue("voucherNo", Long.parseLong(text));
            return "pi.voucher_no = :voucherNo";
        }
        params.addValue("pattern", "%" + escapeLike(text) + "%");
        return switch (filter.searchField()) {
            case SUPPLIER_INVOICE_NO -> "pi.supplier_invoice_no ILIKE :pattern ESCAPE '\\'";
            case PARTY_NAME -> "pi.party_name_snapshot ILIKE :pattern ESCAPE '\\'";
            case GSTIN -> "pi.party_gstin_snapshot ILIKE :pattern ESCAPE '\\'";
            case VOUCHER_NO -> "pi.voucher_display ILIKE :pattern ESCAPE '\\'";
        };
    }

    private String orderBy(Sort sort) {
        List<String> parts = new ArrayList<>();
        for (Sort.Order order : sort) {
            String column = SORT_COLUMNS.get(order.getProperty());
            if (column == null) {
                throw new LekhaiClientException(
                        "Unsupported sort property: " + order.getProperty(), HttpStatus.BAD_REQUEST);
            }
            parts.add(column + (order.isAscending() ? " ASC" : " DESC"));
        }
        if (parts.isEmpty()) {
            parts.add("pi.voucher_date ASC");
            parts.add("pi.voucher_no ASC");
        }
        // why: voucher_no restarts per series, so series_id + id keep paging stable across "All series".
        parts.add("pi.series_id ASC");
        parts.add("pi.id ASC");
        return " ORDER BY " + String.join(", ", parts);
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private PurchaseInvoiceRegisterRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new PurchaseInvoiceRegisterRow(
                rs.getLong("id"), rs.getLong("voucher_no"), rs.getString("voucher_display"),
                rs.getObject("voucher_date", LocalDate.class), rs.getString("supplier_invoice_no"),
                rs.getObject("supplier_invoice_date", LocalDate.class), rs.getString("party_name_snapshot"),
                rs.getString("party_gstin_snapshot"), rs.getString("broker_name_snapshot"),
                rs.getString("transport_name_snapshot"), rs.getString("lr_no"), rs.getString("bale_no"),
                rs.getObject("due_date", LocalDate.class),
                money(rs, "total_goods_value"), money(rs, "total_discount"), money(rs, "total_taxable"),
                money(rs, "cgst_amt"), money(rs, "sgst_amt"), money(rs, "igst_amt"), money(rs, "cess_amt"),
                money(rs, "round_off"), money(rs, "net_amount"), money(rs, "tds_amount"));
    }

    private static BigDecimal money(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? BigDecimal.ZERO : value;
    }
}
