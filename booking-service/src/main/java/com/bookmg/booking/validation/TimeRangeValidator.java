package com.bookmg.booking.validation;

import com.bookmg.booking.dto.CreateBookingRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDateTime;

/**
 * Validates that booking endTime is strictly after startTime (and recurrenceUntil is valid when recurring).
 */
public class TimeRangeValidator implements ConstraintValidator<ValidTimeRange, CreateBookingRequest> {

    @Override
    public boolean isValid(CreateBookingRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getStartTime() == null || request.getEndTime() == null) {
            return true;
        }
        LocalDateTime start = request.getStartTime();
        LocalDateTime end = request.getEndTime();
        if (!start.isBefore(end)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate("End time must be strictly after start time")
                    .addPropertyNode("endTime")
                    .addConstraintViolation();
            return false;
        }
        if (request.getRecurrenceUntil() != null && request.getRecurrenceUntil().isBefore(end)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate("Recurrence end date must not be before booking end time")
                    .addPropertyNode("recurrenceUntil")
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
