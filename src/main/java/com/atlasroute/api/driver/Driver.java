package com.atlasroute.api.driver;

import com.atlasroute.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "drivers")
public class Driver {

    public static final String LICENSE_NUMBER_PATTERN = "^[0-9]{11}$";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "license_number", nullable = false, unique = true, length = 11)
    private String licenseNumber;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Driver() {
    }

    public Driver(User user, String name, String licenseNumber, Instant now) {
        Objects.requireNonNull(now, "now");
        this.user = Objects.requireNonNull(user, "user");
        this.name = Objects.requireNonNull(name, "name").strip();
        this.licenseNumber = Objects.requireNonNull(licenseNumber, "licenseNumber").strip();
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String licenseNumber, Instant now) {
        this.name = Objects.requireNonNull(name, "name").strip();
        this.licenseNumber = Objects.requireNonNull(licenseNumber, "licenseNumber").strip();
        this.updatedAt = Objects.requireNonNull(now, "now");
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

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public String getLicenseNumber() {
        return licenseNumber;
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
        if (!(o instanceof Driver other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Driver.class.hashCode();
    }
}
