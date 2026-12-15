package com.rosgard.service;

import com.rosgard.entity.Coordinates;
import com.rosgard.entity.Vehicle;
import com.rosgard.exception.InvalidRequestException;
import com.rosgard.exception.VersionConflictException;
import com.rosgard.repository.CoordinatesRepository;
import com.rosgard.repository.VehicleRepository;
import com.rosgard.transaction.SerializableIsolation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@ApplicationScoped
@Transactional
public class VehicleService {

    @Inject
    VehicleRepository vehicles;
    @Inject
    CoordinatesRepository coordinates;
    @Inject
    VehicleRules rules;
    @Inject
    Validator validator;
    @Inject
    Event<Vehicle> changed;

    public Map<String, Object> getPage(String filterField, String filterValue, String sort, boolean asc, int offset, int size) {
        List<Vehicle> items = vehicles.findPage(filterField, filterValue, sort, asc, offset, size);
        long total = vehicles.count(filterField, filterValue);
        return Map.of("items", items, "total", total);
    }

    public Vehicle getById(long id) {
        return vehicles.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Vehicle с id " + id + " не найден"));
    }

    @SerializableIsolation
    public Vehicle create(Vehicle v) {
        Vehicle saved = persistNew(v);
        changed.fire(saved);
        return saved;
    }

    public Vehicle persistNew(Vehicle v) {
        v.setId(0);
        v.setVersion(null);
        v.setName(VehicleRules.normalizeName(v.getName()));
        v.setCoordinates(resolveCoordinates(v.getCoordinates()));
        validate(v);
        rules.check(v);
        return vehicles.save(v);
    }

    @SerializableIsolation
    public Vehicle update(long id, Vehicle data) {
        Vehicle v = getById(id);
        checkVersion(v, data.getVersion());
        v.setName(VehicleRules.normalizeName(data.getName()));
        v.setCoordinates(resolveCoordinates(data.getCoordinates()));
        v.setType(data.getType());
        v.setEnginePower(data.getEnginePower());
        v.setNumberOfWheels(data.getNumberOfWheels());
        v.setCapacity(data.getCapacity());
        v.setDistanceTravelled(data.getDistanceTravelled());
        v.setFuelConsumption(data.getFuelConsumption());
        v.setFuelType(data.getFuelType());
        validate(v);
        rules.check(v);
        vehicles.flush();
        changed.fire(v);
        return v;
    }

    public void delete(long id, Integer expectedVersion) {
        Vehicle v = getById(id);
        checkVersion(v, expectedVersion);
        vehicles.delete(v);
        vehicles.flush();
        changed.fire(v);
    }

    private void checkVersion(Vehicle v, Integer expected) {
        if (expected != null && !Objects.equals(expected, v.getVersion()))
            throw new VersionConflictException("Объект #" + v.getId() + " уже изменил другой пользователь "
                    + "(версия " + expected + " устарела, текущая " + v.getVersion() + "). Обновите данные и повторите");
    }

    private Coordinates resolveCoordinates(Coordinates c) {
        if (c == null || c.getId() == 0) return c;
        return coordinates.findById(c.getId())
                .orElseThrow(() -> new EntityNotFoundException("Координаты с id " + c.getId() + " не найдены"));
    }

    private <T> void validate(T obj) {
        Set<ConstraintViolation<T>> errors = validator.validate(obj);
        if (!errors.isEmpty()) throw new ConstraintViolationException(errors);
    }

    public <T> List<String> validationErrors(T obj, String prefix) {
        return validator.validate(obj).stream()
                .map(e -> prefix + e.getPropertyPath() + ": " + e.getMessage())
                .sorted()
                .toList();
    }

    public static void requireNoErrors(List<String> errors) {
        if (!errors.isEmpty()) throw new InvalidRequestException(errors);
    }
}
