package com.rosgard.service;

import com.rosgard.entity.Coordinates;
import com.rosgard.entity.Vehicle;
import com.rosgard.entity.VehicleType;
import com.rosgard.exception.ConflictException;
import com.rosgard.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@ApplicationScoped
public class VehicleRules {

    public static final int REGISTRATION_POWER_THRESHOLD = 50;
    public static final Set<VehicleType> REGISTERED_TYPES = EnumSet.of(VehicleType.CAR, VehicleType.SUBMARINE);
    public static final Set<VehicleType> ONE_PER_POINT = EnumSet.of(VehicleType.CAR, VehicleType.SUBMARINE);

    @Inject
    VehicleRepository vehicles;

    public static String normalizeName(String name) {
        return name == null ? null : name.strip().replaceAll("\\s+", " ");
    }

    public static boolean isRegistered(Vehicle v) {
        return v.getType() != null && REGISTERED_TYPES.contains(v.getType())
                && v.getEnginePower() > REGISTRATION_POWER_THRESHOLD;
    }

    public void check(Vehicle v) {
        List<String> errors = violations(v, "");
        if (!errors.isEmpty()) throw new ConflictException(errors);
    }

    public List<String> violations(Vehicle v, String prefix) {
        List<String> errors = new ArrayList<>();
        if (isRegistered(v)) {
            boolean taken = vehicles.findRegisteredByName(v.getName(), REGISTERED_TYPES, REGISTRATION_POWER_THRESHOLD)
                    .stream().anyMatch(other -> other.getId() != v.getId());
            if (taken)
                errors.add(prefix + "регистрационное имя «" + v.getName() + "» уже занято другой зарегистрированной "
                        + "машиной (CAR/SUBMARINE с мощностью больше " + REGISTRATION_POWER_THRESHOLD + ")");
        }
        Coordinates c = v.getCoordinates();
        if (c != null && c.getX() != null && c.getY() != null && ONE_PER_POINT.contains(v.getType())) {
            boolean occupied = vehicles.findAtPoint(v.getType(), c.getX(), c.getY())
                    .stream().anyMatch(other -> other.getId() != v.getId());
            if (occupied) errors.add(prefix + placeName(v.getType()) + " в точке (" + c.getX() + "; " + c.getY()
                    + ") уже занят другим объектом типа " + v.getType());
        }
        return errors;
    }

    public void checkMove(Collection<Vehicle> moving, Coordinates target) {
        List<String> errors = new ArrayList<>();
        Set<Long> movingIds = new java.util.HashSet<>();
        moving.forEach(m -> movingIds.add(m.getId()));
        for (VehicleType type : ONE_PER_POINT) {
            long arriving = moving.stream().filter(m -> m.getType() == type).count();
            if (arriving == 0) continue;
            long staying = vehicles.findAtPoint(type, target.getX(), target.getY()).stream()
                    .filter(o -> !movingIds.contains(o.getId())).count();
            if (arriving + staying > 1)
                errors.add("После перепривязки в точке (" + target.getX() + "; " + target.getY() + ") окажется "
                        + (arriving + staying) + " объекта типа " + type + ", а " + placeName(type).toLowerCase()
                        + " вмещает только один");
        }
        if (!errors.isEmpty()) throw new ConflictException(errors);
    }

    private static String placeName(VehicleType type) {
        return type == VehicleType.SUBMARINE ? "Причал" : "Парковочное место";
    }
}
