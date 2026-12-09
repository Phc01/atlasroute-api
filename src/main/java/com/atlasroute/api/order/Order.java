package com.atlasroute.api.order;

import com.atlasroute.api.customer.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "orders")
public class Order {

    public static final int WEIGHT_SCALE = 2;
    public static final int VOLUME_SCALE = 3;
    public static final int NOTES_MAX_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal weightKg;

    @Column(name = "volume_m3", nullable = false, precision = 8, scale = 3)
    private BigDecimal volumeM3;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(length = NOTES_MAX_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Order() {
    }

    public Order(Customer customer, BigDecimal weightKg, BigDecimal volumeM3, String notes, Instant now) {
        Objects.requireNonNull(now, "now");
        apply(customer, weightKg, volumeM3, notes);
        this.status = OrderStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(Customer customer, BigDecimal weightKg, BigDecimal volumeM3, String notes, Instant now) {
        Objects.requireNonNull(now, "now");
        requirePending();
        apply(customer, weightKg, volumeM3, notes);
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        Objects.requireNonNull(now, "now");
        if (status == OrderStatus.CANCELED) {
            return;
        }
        requirePending();
        this.status = OrderStatus.CANCELED;
        this.updatedAt = now;
    }

    public boolean isPending() {
        return status == OrderStatus.PENDING;
    }

    private void requirePending() {
        if (status != OrderStatus.PENDING) {
            throw new IllegalStateException("order " + id + " is " + status);
        }
    }

    private void apply(Customer customer, BigDecimal weightKg, BigDecimal volumeM3, String notes) {
        Customer newCustomer = Objects.requireNonNull(customer, "customer");
        BigDecimal weight = Objects.requireNonNull(weightKg, "weightKg").setScale(WEIGHT_SCALE, RoundingMode.UNNECESSARY);
        BigDecimal volume = Objects.requireNonNull(volumeM3, "volumeM3").setScale(VOLUME_SCALE, RoundingMode.UNNECESSARY);
        String cleanNotes = notes == null || notes.isBlank() ? null : notes.strip();
        this.customer = newCustomer;
        this.weightKg = weight;
        this.volumeM3 = volume;
        this.notes = cleanNotes;
    }

    public Long getId() {
        return id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    public BigDecimal getVolumeM3() {
        return volumeM3;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Order other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Order.class.hashCode();
    }
}
