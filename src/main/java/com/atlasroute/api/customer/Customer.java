package com.atlasroute.api.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "customers")
public class Customer {

    public static final int COORDINATE_SCALE = 6;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false, precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Customer() {
    }

    public Customer(String name, String address, BigDecimal latitude, BigDecimal longitude, Instant now) {
        Objects.requireNonNull(now, "now");
        apply(name, address, latitude, longitude);
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String address, BigDecimal latitude, BigDecimal longitude, Instant now) {
        Objects.requireNonNull(now, "now");
        apply(name, address, latitude, longitude);
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        changeActive(false, now);
    }

    public void activate(Instant now) {
        changeActive(true, now);
    }

    private void apply(String name, String address, BigDecimal latitude, BigDecimal longitude) {
        String strippedName = Objects.requireNonNull(name, "name").strip();
        String strippedAddress = Objects.requireNonNull(address, "address").strip();
        BigDecimal scaledLatitude = toCoordinateScale(latitude, "latitude");
        BigDecimal scaledLongitude = toCoordinateScale(longitude, "longitude");
        this.name = strippedName;
        this.address = strippedAddress;
        this.latitude = scaledLatitude;
        this.longitude = scaledLongitude;
    }

    private static BigDecimal toCoordinateScale(BigDecimal value, String field) {
        return Objects.requireNonNull(value, field).setScale(COORDINATE_SCALE, RoundingMode.UNNECESSARY);
    }

    private void changeActive(boolean active, Instant now) {
        Objects.requireNonNull(now, "now");
        if (this.active != active) {
            this.active = active;
            this.updatedAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public boolean isActive() {
        return active;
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
        if (!(o instanceof Customer other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Customer.class.hashCode();
    }
}
