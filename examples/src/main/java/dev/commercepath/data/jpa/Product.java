package dev.commercepath.data.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

// region entity
@Entity
@Table(name = "products")
public class Product {

    @Id
    private Long id;

    @Version
    private Long version;   // null until the product is first saved; Hibernate adds 1 on every update

    @Column(nullable = false, unique = true)
    private String sku;

    @Column(name = "price_paise", nullable = false)
    private long pricePaise;

    protected Product() {}   // for Hibernate
    // endregion entity

    public Product(long id, String sku, long pricePaise) {
        this.id = id;
        this.sku = sku;
        this.pricePaise = pricePaise;
    }

    public Long getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getSku() {
        return sku;
    }

    public long getPricePaise() {
        return pricePaise;
    }

    public void setPricePaise(long pricePaise) {
        this.pricePaise = pricePaise;
    }
}
