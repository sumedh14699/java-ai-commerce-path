package dev.commercepath.data.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

// region mapping
@Entity
@Table(name = "order_lines")
public class OrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)   // JPA's default for @ManyToOne is EAGER
    private ShopOrder order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)   // a proxy, loaded the first time it is used
    private Product product;

    private int quantity;
    // endregion mapping

    protected OrderLine() {}

    OrderLine(ShopOrder order, Product product, int quantity) {
        this.order = order;
        this.product = product;
        this.quantity = quantity;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

    public long totalPaise() {
        return Math.multiplyExact(product.getPricePaise(), quantity);
    }
}
