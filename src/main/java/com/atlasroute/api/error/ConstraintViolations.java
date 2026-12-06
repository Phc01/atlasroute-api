package com.atlasroute.api.error;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

public final class ConstraintViolations {

    private ConstraintViolations() {
    }

    public static Optional<String> constraintName(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return Optional.ofNullable(violation.getConstraintName());
            }
        }
        return Optional.empty();
    }

    public static boolean isViolationOf(DataIntegrityViolationException ex, String constraint) {
        return constraintName(ex).filter(constraint::equalsIgnoreCase).isPresent();
    }
}
