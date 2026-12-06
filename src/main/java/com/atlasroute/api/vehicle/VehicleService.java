package com.atlasroute.api.vehicle;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ResourceNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@Transactional(readOnly = true)
public class VehicleService {

    static final String RESOURCE = "Veículo";
    static final String PLATE_ALREADY_REGISTERED = "Placa já cadastrada.";
    static final String PLATE_UNIQUE_CONSTRAINT = "uk_vehicles_plate";

    private final VehicleRepository vehicleRepository;
    private final Clock clock;

    public VehicleService(VehicleRepository vehicleRepository, Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.clock = clock;
    }

    @Transactional
    public VehicleResponse create(VehicleRequest request) {
        String plate = Vehicle.normalizePlate(request.plate());
        if (vehicleRepository.existsByPlate(plate)) {
            throw new ConflictException(PLATE_ALREADY_REGISTERED);
        }
        Vehicle vehicle = new Vehicle(plate, request.weightCapacityKg(), request.volumeCapacityM3(), Instant.now(clock));
        return VehicleResponse.from(saveAndFlush(vehicle));
    }

    public VehicleResponse findById(Long id) {
        return VehicleResponse.from(load(id));
    }

    public Page<VehicleResponse> list(int page, int size, Boolean active) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Vehicle> vehicles = active == null
                ? vehicleRepository.findAll(pageable)
                : vehicleRepository.findByActive(active, pageable);
        return vehicles.map(VehicleResponse::from);
    }

    @Transactional
    public VehicleResponse update(Long id, VehicleRequest request) {
        Vehicle vehicle = load(id);
        String plate = Vehicle.normalizePlate(request.plate());
        if (vehicleRepository.existsByPlateAndIdNot(plate, id)) {
            throw new ConflictException(PLATE_ALREADY_REGISTERED);
        }
        vehicle.update(plate, request.weightCapacityKg(), request.volumeCapacityM3(), Instant.now(clock));
        return VehicleResponse.from(saveAndFlush(vehicle));
    }

    @Transactional
    public void deactivate(Long id) {
        load(id).deactivate(Instant.now(clock));
    }

    @Transactional
    public VehicleResponse activate(Long id) {
        Vehicle vehicle = load(id);
        vehicle.activate(Instant.now(clock));
        return VehicleResponse.from(vehicle);
    }

    private Vehicle load(Long id) {
        return vehicleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private Vehicle saveAndFlush(Vehicle vehicle) {
        try {
            return vehicleRepository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException ex) {
            if (isPlateUniqueViolation(ex)) {
                throw new ConflictException(PLATE_ALREADY_REGISTERED, ex);
            }
            throw ex;
        }
    }

    private static boolean isPlateUniqueViolation(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return PLATE_UNIQUE_CONSTRAINT.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }
}
