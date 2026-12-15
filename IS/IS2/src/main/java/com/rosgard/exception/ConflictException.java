package com.rosgard.exception;

import java.util.List;

/**
 * Нарушение бизнес-правил уникальности или конфликт одновременных изменений (HTTP 409).
 */
public class ConflictException extends RuntimeException {

    private final List<String> errors;

    public ConflictException(String message) {
        this(List.of(message));
    }

    public ConflictException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
