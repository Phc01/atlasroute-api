package com.atlasroute.api.driver;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, Long> {

    boolean existsByLicenseNumber(String licenseNumber);

    boolean existsByLicenseNumberAndIdNot(String licenseNumber, Long id);

    boolean existsByUserId(Long userId);

    @EntityGraph(attributePaths = "user")
    Optional<Driver> findByUserId(Long userId);

    @Override
    @EntityGraph(attributePaths = "user")
    Optional<Driver> findById(Long id);

    @Override
    @EntityGraph(attributePaths = "user")
    Page<Driver> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<Driver> findByActive(boolean active, Pageable pageable);
}
