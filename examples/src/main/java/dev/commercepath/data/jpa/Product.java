package dev.commercepath.data.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "products")
public class Product {

    @Id
    private Long id;

    private String sku;

    private long pricePaise;

    protected Product() {}   // for Hibernate

    public Product(long id, String sku, long pricePaise) {
        this.id = id;
        this.sku = sku;
        this.pricePaise = pricePaise;
    }

    public Long getId() {
        return id;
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
