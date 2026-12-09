package com.atlasroute.api.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    public static final String PLATE_PATTERN = "^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$";
    public static final int WEIGHT_SCALE = 2;
    public static final int VOLUME_SCALE = 3;

    private static final Pattern TYPED_PLATE = Pattern.compile("^[A-Za-z]{3}-?[0-9][A-Za-z0-9][0-9]{2}$");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 7)
    private String plate;

    @Column(name = "weight_capacity_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal weightCapacityKg;

    @Column(name = "volume_capacity_m3", nullable = false, precision = 8, scale = 3)
    private BigDecimal volumeCapacityM3;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Vehicle() {
    }

    public Vehicle(String plate, BigDecimal weightCapacityKg, BigDecimal volumeCapacityM3, Instant now) {
        Objects.requireNonNull(now, "now");
        apply(plate, weightCapacityKg, volumeCapacityM3);
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static String normalizePlate(String plate) {
        String stripped = Objects.requireNonNull(plate, "plate").strip();
        if (!TYPED_PLATE.matcher(stripped).matches()) {
            return stripped;
        }
        return stripped.replace("-", "").toUpperCase(Locale.ROOT);
    }

    public void update(String plate, BigDecimal weightCapacityKg, BigDecimal volumeCapacityM3, Instant now) {
        Objects.requireNonNull(now, "now");
        apply(plate, weightCapacityKg, volumeCapacityM3);
        this.updatedAt = now;
    }

    private void apply(String plate, BigDecimal weightCapacityKg, BigDecimal volumeCapacityM3) {
        String normalizedPlate = normalizePlate(plate);
        BigDecimal weight = Objects.requireNonNull(weightCapacityKg, "weightCapacityKg")
                .setScale(WEIGHT_SCALE, RoundingMode.UNNECESSARY);
        BigDecimal volume = Objects.requireNonNull(volumeCapacityM3, "volumeCapacityM3")
                .setScale(VOLUME_SCALE, RoundingMode.UNNECESSARY);
        this.plate = normalizedPlate;
        this.weightCapacityKg = weight;
        this.volumeCapacityM3 = volume;
    }

    public void deactivate(Instant now) {
        changeActive(false, now);
    }

    public void activate(Instant now) {
        changeActive(true, now);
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

    public String getPlate() {
        return plate;
    }

    public BigDecimal getWeightCapacityKg() {
        return weightCapacityKg;
    }

    public BigDecimal getVolumeCapacityM3() {
        return volumeCapacityM3;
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
        if (!(o instanceof Vehicle other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Vehicle.class.hashCode();
    }
}
