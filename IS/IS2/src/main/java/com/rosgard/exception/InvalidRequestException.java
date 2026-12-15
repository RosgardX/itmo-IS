package com.rosgard.exception;

import java.util.List;

public class InvalidRequestException extends RuntimeException {

    private final List<String> errors;

    public InvalidRequestException(String message) {
        this(List.of(message));
    }

    public InvalidRequestException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
