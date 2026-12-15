package com.rosgard.repository;

import com.rosgard.entity.FuelType;
import com.rosgard.entity.Vehicle;
import com.rosgard.entity.VehicleType;
import com.rosgard.exception.InvalidRequestException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.ParameterExpression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class VehicleRepository {

    private static final Set<String> SORT_FIELDS = Set.of(
            "id", "name", "creationDate", "type", "enginePower", "numberOfWheels",
            "capacity", "distanceTravelled", "fuelConsumption", "fuelType", "coordinates.x", "coordinates.y");

    @PersistenceContext(unitName = "IS2")
    private EntityManager em;

    public Optional<Vehicle> findById(long id) {
        return Optional.ofNullable(em.find(Vehicle.class, id));
    }

    public List<Vehicle> findPage(String filterField, String filterValue, String sort, boolean asc, int offset, int size) {
        if (!SORT_FIELDS.contains(sort)) throw new InvalidRequestException("Нельзя сортировать по полю " + sort);
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.where(filter(cb, v, filterField, filterValue));
        Path<?> sortPath = path(v, sort);
        q.orderBy(asc ? cb.asc(sortPath) : cb.desc(sortPath), cb.asc(v.get("id")));
        return em.createQuery(q)
                .setFirstResult(offset)
                .setMaxResults(size)
                .getResultList();
    }

    public long count(String filterField, String filterValue) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> q = cb.createQuery(Long.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.select(cb.count(v)).where(filter(cb, v, filterField, filterValue));
        return em.createQuery(q).getSingleResult();
    }

    private Predicate filter(CriteriaBuilder cb, Root<Vehicle> v, String field, String value) {
        if (value == null || value.isBlank()) return cb.conjunction();
        String text = value.trim().toLowerCase();
        return switch (field) {
            case "name" -> cb.like(cb.lower(v.get("name")), "%" + text + "%");
            case "type" -> in(cb, v.get("type"), matching(VehicleType.values(), text));
            case "fuelType" -> in(cb, v.get("fuelType"), matching(FuelType.values(), text));
            default -> throw new InvalidRequestException("Нельзя фильтровать по полю " + field);
        };
    }

    private Predicate in(CriteriaBuilder cb, Path<?> field, List<? extends Enum<?>> values) {
        return values.isEmpty() ? cb.disjunction() : field.in(values);
    }

    private List<? extends Enum<?>> matching(Enum<?>[] all, String text) {
        return Arrays.stream(all).filter(e -> e.name().toLowerCase().contains(text)).toList();
    }

    private Path<?> path(Root<Vehicle> v, String field) {
        Path<?> p = v;
        for (String part : field.split("\\.")) p = p.get(part);
        return p;
    }

    public List<Vehicle> findRegisteredByName(String name, Collection<VehicleType> types, int minPowerExclusive) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        ParameterExpression<String> n = cb.parameter(String.class, "name");
        ParameterExpression<Integer> power = cb.parameter(Integer.class, "power");
        q.where(
                cb.equal(cb.lower(v.get("name")), cb.lower(n)),
                v.get("type").in(types),
                cb.greaterThan(v.get("enginePower"), power));
        return em.createQuery(q)
                .setParameter(n, name)
                .setParameter(power, minPowerExclusive)
                .getResultList();
    }

    public List<Vehicle> findAtPoint(VehicleType type, double x, float y) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        ParameterExpression<VehicleType> t = cb.parameter(VehicleType.class, "type");
        ParameterExpression<Double> px = cb.parameter(Double.class, "x");
        ParameterExpression<Float> py = cb.parameter(Float.class, "y");
        q.where(
                cb.equal(v.get("type"), t),
                cb.equal(v.get("coordinates").get("x"), px),
                cb.equal(v.get("coordinates").get("y"), py));
        return em.createQuery(q)
                .setParameter(t, type)
                .setParameter(px, x)
                .setParameter(py, y)
                .getResultList();
    }

    public void flush() {
        em.flush();
    }

    public Vehicle save(Vehicle vehicle) {
        em.persist(vehicle);
        em.flush();
        return vehicle;
    }

    public void delete(Vehicle vehicle) {
        em.remove(vehicle);
    }

    public List<Vehicle> findByFuelType(FuelType fuelType) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.where(cb.equal(v.get("fuelType"), fuelType));
        return em.createQuery(q).getResultList();
    }

    public List<Vehicle> findByFuelTypeIn(List<FuelType> fuelTypes) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.where(v.get("fuelType").in(fuelTypes)).orderBy(cb.asc(v.get("id")));
        return em.createQuery(q).getResultList();
    }

    public Optional<Vehicle> findOldest() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.orderBy(cb.asc(v.get("creationDate")), cb.asc(v.get("id")));
        return em.createQuery(q).setMaxResults(1).getResultStream().findFirst();
    }

    public List<Vehicle> findByEnginePowerBetween(int min, int max) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.where(cb.between(v.get("enginePower"), min, max)).orderBy(cb.asc(v.get("enginePower")));
        return em.createQuery(q).getResultList();
    }

    public List<Vehicle> findByCoordinatesId(int coordinatesId) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Vehicle> q = cb.createQuery(Vehicle.class);
        Root<Vehicle> v = q.from(Vehicle.class);
        q.where(cb.equal(v.get("coordinates").get("id"), coordinatesId));
        return em.createQuery(q).getResultList();
    }

    public Map<Integer, Long> countByCoordinates(List<Integer> coordinatesIds) {
        if (coordinatesIds.isEmpty()) return Map.of();
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> q = cb.createTupleQuery();
        Root<Vehicle> v = q.from(Vehicle.class);
        Path<Integer> id = v.get("coordinates").get("id");
        q.multiselect(id, cb.count(v)).where(id.in(coordinatesIds)).groupBy(id);
        return em.createQuery(q).getResultList().stream()
                .collect(Collectors.toMap(t -> t.get(0, Integer.class), t -> t.get(1, Long.class)));
    }
}
