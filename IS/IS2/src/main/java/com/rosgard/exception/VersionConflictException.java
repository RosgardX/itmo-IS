package com.rosgard.exception;

/**
 * Клиент прислал устаревшую версию объекта: объект уже изменил кто-то другой.
 * В отличие от OptimisticLockException из JPA, эту ошибку повторять бессмысленно.
 */
public class VersionConflictException extends ConflictException {

    public VersionConflictException(String message) {
        super(message);
    }
}
