package in.lekhai.salesinvoice.repository;

import in.lekhai.contract.model.SalesInvoiceSearchableField;
import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Read-only Sale Register queries. Joins are done in SQL; shop isolation comes from RLS on the shop-scoped
 * transaction, so there is no manual shop_code predicate here.
 */
@Repository
public class SalesInvoiceRegisterRepository {

    static final Map<String, String> SORT_COLUMNS = Map.of(
            "bill_date", "si.bill_date",
            "billDate", "si.bill_date",
            "bill_no", "si.bill_no",
            "billNo", "si.bill_no",
            "net_amount", "si.net_amount",
            "netAmount", "si.net_amount");

    private static final String SELECT_ROWS = """
            SELECT si.id, si.bill_no, si.bill_display, si.bill_date, si.party_name_snapshot,
                   si.party_gstin_snapshot, si.place_of_supply, st.state_name,
                   si.area_name_snapshot, si.broker_name_snapshot, si.transport_name_snapshot,
                   si.bale_no, si.gr_no, si.gr_date,
                   si.total_goods_value, si.total_discount, si.total_add_charges, si.total_taxable,
                   si.cgst_amt, si.sgst_amt, si.igst_amt, si.round_off, si.net_amount
            FROM sales_invoice si
            LEFT JOIN state st ON st.gst_code = si.place_of_supply
            """;

    private static final String SELECT_TOTALS = """
            SELECT COALESCE(SUM(si.total_taxable), 0) AS taxable, COALESCE(SUM(si.cgst_amt), 0) AS cgst,
                   COALESCE(SUM(si.sgst_amt), 0) AS sgst, COALESCE(SUM(si.igst_amt), 0) AS igst,
                   COALESCE(SUM(si.net_amount), 0) AS net
            FROM sales_invoice si
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public SalesInvoiceRegisterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<SalesInvoiceRegisterRow> findPage(SalesInvoiceRegisterFilter filter, Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(filter, params);
        params.addValue("limit", pageable.getPageSize());
        params.addValue("offset", pageable.getOffset());
        String sql = SELECT_ROWS + where + orderBy(pageable.getSort()) + " LIMIT :limit OFFSET :offset";
        return jdbc.query(sql, params, this::mapRow);
    }

    public long count(SalesInvoiceRegisterFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM sales_invoice si " + buildWhere(filter, params);
        Long total = jdbc.queryForObject(sql, params, Long.class);
        return total == null ? 0L : total;
    }

    public SalesInvoiceRegisterTotals totals(SalesInvoiceRegisterFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = SELECT_TOTALS + buildWhere(filter, params);
        return jdbc.queryForObject(sql, params, (rs, i) -> new SalesInvoiceRegisterTotals(
                rs.getBigDecimal("taxable"), rs.getBigDecimal("cgst"), rs.getBigDecimal("sgst"),
                rs.getBigDecimal("igst"), rs.getBigDecimal("net")));
    }

    private String buildWhere(SalesInvoiceRegisterFilter filter, MapSqlParameterSource params) {
        List<String> clauses = new ArrayList<>();
        clauses.add("si.status = 'ACTIVE'");
        clauses.add("si.bill_date BETWEEN :fromDate AND :toDate");
        params.addValue("fromDate", filter.fromDate());
        params.addValue("toDate", filter.toDate());
        if (filter.seriesId() != null) {
            clauses.add("si.series_id = :seriesId");
            params.addValue("seriesId", filter.seriesId());
        }
        String search = searchClause(filter, params);
        if (search != null) {
            clauses.add(search);
        }
        return " WHERE " + String.join(" AND ", clauses);
    }

    private String searchClause(SalesInvoiceRegisterFilter filter, MapSqlParameterSource params) {
        String text = filter.searchText() == null ? "" : filter.searchText().trim();
        if (text.isEmpty() || filter.searchField() == null) {
            return null;
        }
        if (filter.searchField() == SalesInvoiceSearchableField.BILL_NO && text.matches("\\d{1,18}")) {
            params.addValue("billNo", Long.parseLong(text));
            return "si.bill_no = :billNo";
        }
        params.addValue("pattern", "%" + escapeLike(text) + "%");
        return switch (filter.searchField()) {
            case PARTY_NAME -> "si.party_name_snapshot ILIKE :pattern ESCAPE '\\'";
            case GSTIN -> "si.party_gstin_snapshot ILIKE :pattern ESCAPE '\\'";
            case BILL_NO -> "si.bill_display ILIKE :pattern ESCAPE '\\'";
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
            parts.add("si.bill_date ASC");
            parts.add("si.bill_no ASC");
        }
        // why: bill_no restarts per series, so series_id + id keep paging stable across "All series".
        parts.add("si.series_id ASC");
        parts.add("si.id ASC");
        return " ORDER BY " + String.join(", ", parts);
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private SalesInvoiceRegisterRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new SalesInvoiceRegisterRow(
                rs.getLong("id"), rs.getLong("bill_no"), rs.getString("bill_display"),
                rs.getObject("bill_date", java.time.LocalDate.class), rs.getString("party_name_snapshot"),
                rs.getString("party_gstin_snapshot"), rs.getString("place_of_supply"), rs.getString("state_name"),
                rs.getString("area_name_snapshot"), rs.getString("broker_name_snapshot"),
                rs.getString("transport_name_snapshot"), rs.getString("bale_no"), rs.getString("gr_no"),
                rs.getObject("gr_date", java.time.LocalDate.class),
                money(rs, "total_goods_value"), money(rs, "total_discount"), money(rs, "total_add_charges"),
                money(rs, "total_taxable"), money(rs, "cgst_amt"), money(rs, "sgst_amt"), money(rs, "igst_amt"),
                money(rs, "round_off"), money(rs, "net_amount"));
    }

    private static BigDecimal money(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? BigDecimal.ZERO : value;
    }
}
