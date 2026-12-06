package com.atlasroute.api.vehicle;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    boolean existsByPlate(String plate);

    boolean existsByPlateAndIdNot(String plate, Long id);

    Page<Vehicle> findByActive(boolean active, Pageable pageable);
}
