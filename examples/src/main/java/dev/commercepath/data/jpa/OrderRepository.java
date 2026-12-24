package dev.commercepath.data.jpa;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data writes the implementation of this interface at startup. */
public interface OrderRepository extends JpaRepository<ShopOrder, Long> {

    // region derived
    /** A query derived from the method name. It reads the orders only; their lines stay unloaded. */
    List<ShopOrder> findByCustomerOrderById(String customer);
    // endregion derived

    // region join-fetch
    /** One query that reads the orders, their lines and the lines' products together. */
    @Query("""
            select o from ShopOrder o
            join fetch o.lines l
            join fetch l.product
            where o.customer = :customer
            order by o.id, l.id
            """)
    List<ShopOrder> findWithLinesByCustomer(String customer);
    // endregion join-fetch

    // region entity-graph
    /** The same fetch plan, declared as an entity graph on a derived query. */
    @EntityGraph(attributePaths = {"lines", "lines.product"})
    List<ShopOrder> findGraphByCustomerOrderById(String customer);
    // endregion entity-graph

    // region paged-fetch
    /**
     * A page of orders with their lines. Hibernate 7.4 and later apply the limit to the orders in the SQL;
     * older versions read every matching row and applied the limit in memory.
     */
    @Query("select o from ShopOrder o join fetch o.lines where o.customer = :customer order by o.id")
    List<ShopOrder> findPageWithLines(String customer, Pageable page);
    // endregion paged-fetch

    // region projection
    /** For a report, read only the numbers: no entities, nothing to track for changes. */
    @Query("""
            select new dev.commercepath.data.jpa.OrderTotal(o.id, sum(l.quantity * p.pricePaise))
            from ShopOrder o join o.lines l join l.product p
            where o.customer = :customer
            group by o.id
            order by o.id
            """)
    List<OrderTotal> totalsFor(String customer);
    // endregion projection
}
