package in.lekhai.core.account_master.repository;

import in.lekhai.core.account_master.domain.ShipTo;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ShipToRepository extends CrudRepository<ShipTo, Long> {

    // why: every filter is optional; CAST keeps PostgreSQL able to type a NULL bind parameter.
    String ACTIVE_FILTER = """
            WHERE s.is_deleted IS NOT TRUE
              AND (CAST(:ledgerId AS BIGINT) IS NULL OR EXISTS (
                    SELECT 1 FROM ship_to_ledger l WHERE l.ship_to_id = s.id AND l.ledger_id = :ledgerId))
              AND (CAST(:name AS TEXT) IS NULL OR s.name ILIKE '%' || :name || '%')
              AND (CAST(:gstin AS TEXT) IS NULL OR s.gstin ILIKE '%' || :gstin || '%')
              AND (CAST(:location AS TEXT) IS NULL OR s.location ILIKE '%' || :location || '%')
            """;

    @Query("SELECT s.* FROM ship_to s " + ACTIVE_FILTER + " ORDER BY s.name, s.id LIMIT :limit OFFSET :offset")
    List<ShipTo> findActive(@Param("ledgerId") Long ledgerId,
                            @Param("name") String name,
                            @Param("gstin") String gstin,
                            @Param("location") String location,
                            @Param("limit") int limit,
                            @Param("offset") long offset);

    @Query("SELECT COUNT(*) FROM ship_to s " + ACTIVE_FILTER)
    long countActive(@Param("ledgerId") Long ledgerId,
                     @Param("name") String name,
                     @Param("gstin") String gstin,
                     @Param("location") String location);

    @Query("""
            SELECT COUNT(*) FROM ship_to
            WHERE is_deleted IS NOT TRUE AND UPPER(name) = UPPER(:name)
              AND (CAST(:excludeId AS BIGINT) IS NULL OR id <> :excludeId)
            """)
    long countActiveByName(@Param("name") String name, @Param("excludeId") Long excludeId);

    @Query("SELECT COUNT(*) FROM sales_invoice WHERE ship_to_id = :id")
    long countSalesInvoicesUsing(@Param("id") Long id);
}
