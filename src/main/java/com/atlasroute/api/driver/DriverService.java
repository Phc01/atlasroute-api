package com.atlasroute.api.driver;

import com.atlasroute.api.error.ConflictException;
import com.atlasroute.api.error.ConstraintViolations;
import com.atlasroute.api.error.ResourceNotFoundException;
import com.atlasroute.api.user.Role;
import com.atlasroute.api.user.User;
import com.atlasroute.api.user.UserRepository;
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
public class DriverService {

    static final String RESOURCE = "Motorista";
    static final String LICENSE_ALREADY_REGISTERED = "CNH já cadastrada.";
    static final String USER_ALREADY_LINKED = "Este usuário já tem cadastro de motorista.";
    static final String USER_IS_NOT_DRIVER = "Só um usuário com perfil DRIVER pode ter cadastro de motorista.";
    static final String NO_DRIVER_PROFILE = "Seu usuário não tem cadastro de motorista.";
    static final String LICENSE_UNIQUE_CONSTRAINT = "uk_drivers_license_number";
    static final String USER_UNIQUE_CONSTRAINT = "uk_drivers_user";

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public DriverService(DriverRepository driverRepository, UserRepository userRepository, Clock clock) {
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public DriverResponse create(DriverRequest request) {
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", request.userId()));
        if (user.getRole() != Role.DRIVER) {
            throw new ConflictException(USER_IS_NOT_DRIVER);
        }
        if (driverRepository.existsByUserId(user.getId())) {
            throw new ConflictException(USER_ALREADY_LINKED);
        }
        if (driverRepository.existsByLicenseNumber(request.licenseNumber())) {
            throw new ConflictException(LICENSE_ALREADY_REGISTERED);
        }
        Driver driver = new Driver(user, request.name(), request.licenseNumber(), Instant.now(clock));
        return DriverResponse.from(saveAndFlush(driver));
    }

    public DriverResponse findById(Long id) {
        return DriverResponse.from(load(id));
    }

    public DriverResponse findByUserId(Long userId) {
        return driverRepository.findByUserId(userId)
                .map(DriverResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException(NO_DRIVER_PROFILE));
    }

    public Page<DriverResponse> list(int page, int size, Boolean active) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Driver> drivers = active == null
                ? driverRepository.findAll(pageable)
                : driverRepository.findByActive(active, pageable);
        return drivers.map(DriverResponse::from);
    }

    @Transactional
    public DriverResponse update(Long id, DriverUpdateRequest request) {
        Driver driver = load(id);
        if (driverRepository.existsByLicenseNumberAndIdNot(request.licenseNumber(), id)) {
            throw new ConflictException(LICENSE_ALREADY_REGISTERED);
        }
        driver.update(request.name(), request.licenseNumber(), Instant.now(clock));
        return DriverResponse.from(saveAndFlush(driver));
    }

    @Transactional
    public void deactivate(Long id) {
        load(id).deactivate(Instant.now(clock));
    }

    @Transactional
    public DriverResponse activate(Long id) {
        Driver driver = load(id);
        driver.activate(Instant.now(clock));
        return DriverResponse.from(driver);
    }

    private Driver load(Long id) {
        return driverRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private Driver saveAndFlush(Driver driver) {
        try {
            return driverRepository.saveAndFlush(driver);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isViolationOf(ex, LICENSE_UNIQUE_CONSTRAINT)) {
                throw new ConflictException(LICENSE_ALREADY_REGISTERED, ex);
            }
            if (ConstraintViolations.isViolationOf(ex, USER_UNIQUE_CONSTRAINT)) {
                throw new ConflictException(USER_ALREADY_LINKED, ex);
            }
            throw ex;
        }
    }
}
