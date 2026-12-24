package dev.commercepath.data.jpa;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// region entity
@Entity
@Table(name = "shop_orders")
public class ShopOrder {

    @Id
    private Long id;

    @Column(nullable = false)
    private String customer;

    /** Lazy, the default for a collection: the lines are read only when the code first uses them. */
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    protected ShopOrder() {}   // Hibernate creates entities through this

    public ShopOrder(long id, String customer) {
        this.id = id;
        this.customer = customer;
    }

    public void add(Product product, int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        lines.add(new OrderLine(this, product, quantity));
    }

    public long totalPaise() {
        long total = 0;
        for (OrderLine line : lines) {
            total = Math.addExact(total, line.totalPaise());
        }
        return total;
    }
    // endregion entity

    public Long getId() {
        return id;
    }

    public String getCustomer() {
        return customer;
    }

    public List<OrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
