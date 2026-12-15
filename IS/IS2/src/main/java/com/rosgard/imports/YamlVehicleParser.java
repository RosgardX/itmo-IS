package com.rosgard.imports;

import com.rosgard.entity.Coordinates;
import com.rosgard.entity.FuelType;
import com.rosgard.entity.Vehicle;
import com.rosgard.entity.VehicleType;
import com.rosgard.exception.InvalidRequestException;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;

import java.math.BigInteger;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class YamlVehicleParser {

    public static final int MAX_RECORDS = 1000;
    public static final int MAX_ERRORS = 50;

    private static final Set<String> VEHICLE_FIELDS = new LinkedHashSet<>(List.of(
            "name", "coordinates", "type", "enginePower", "numberOfWheels", "capacity",
            "distanceTravelled", "fuelConsumption", "fuelType"));
    private static final Set<String> COORDINATE_FIELDS = new LinkedHashSet<>(List.of("x", "y"));
    private static final Set<String> GENERATED_FIELDS = Set.of("id", "creationDate", "version");

    public List<Vehicle> parse(byte[] content) {
        if (content == null || content.length == 0) throw new InvalidRequestException("Файл пустой");
        Object root = load(decode(content));

        List<?> records;
        if (root instanceof List<?> list) {
            records = list;
        } else if (root instanceof Map<?, ?> map) {
            Set<String> extra = map.keySet().stream().map(String::valueOf)
                    .filter(k -> !k.equals("vehicles")).collect(Collectors.toCollection(LinkedHashSet::new));
            if (!extra.isEmpty())
                throw new InvalidRequestException("В корне файла допустим только ключ vehicles, лишние: " + extra);
            if (!(map.get("vehicles") instanceof List<?> list))
                throw new InvalidRequestException("Ключ vehicles должен содержать список объектов");
            records = list;
        } else {
            throw new InvalidRequestException("Корень файла должен быть словарём с ключом vehicles или списком объектов");
        }

        if (records.isEmpty()) throw new InvalidRequestException("В файле нет ни одного объекта");
        if (records.size() > MAX_RECORDS)
            throw new InvalidRequestException("В одном файле не больше " + MAX_RECORDS + " объектов, в файле " + records.size());

        List<String> errors = new ArrayList<>();
        List<Vehicle> result = new ArrayList<>(records.size());
        for (int i = 0; i < records.size(); i++) {
            result.add(parseVehicle(records.get(i), "Запись #" + (i + 1) + ": ", errors));
            if (errors.size() >= MAX_ERRORS) break;
        }
        if (!errors.isEmpty()) throw new InvalidRequestException(truncate(errors));
        return result;
    }

    public static List<String> truncate(List<String> errors) {
        if (errors.size() <= MAX_ERRORS) return errors;
        List<String> head = new ArrayList<>(errors.subList(0, MAX_ERRORS));
        head.add("… и ещё " + (errors.size() - MAX_ERRORS) + " ошибок");
        return head;
    }

    private static String decode(byte[] content) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(content))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new InvalidRequestException("Файл должен быть в кодировке UTF-8");
        }
    }

    private static Object load(String text) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(50);
        options.setNestingDepthLimit(20);
        options.setCodePointLimit(5 * 1024 * 1024);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try {
            return yaml.load(text);
        } catch (MarkedYAMLException e) {
            String where = e.getProblemMark() == null ? ""
                    : " (строка " + (e.getProblemMark().getLine() + 1) + ", столбец " + (e.getProblemMark().getColumn() + 1) + ")";
            throw new InvalidRequestException("Файл не является корректным YAML" + where + ": " + e.getProblem());
        } catch (YAMLException e) {
            throw new InvalidRequestException("Файл не является корректным YAML: " + e.getMessage());
        }
    }

    private Vehicle parseVehicle(Object raw, String prefix, List<String> errors) {
        Vehicle v = new Vehicle();
        if (!(raw instanceof Map<?, ?> map)) {
            errors.add(prefix + "ожидался словарь с полями объекта");
            return v;
        }
        checkKeys(map, VEHICLE_FIELDS, prefix, errors);

        Fields f = new Fields(map, prefix, errors);
        f.string("name", v::setName);
        f.enumValue("type", VehicleType.class, v::setType);
        f.integer("enginePower", true, x -> v.setEnginePower(x.intValue()), Integer.MIN_VALUE, Integer.MAX_VALUE);
        f.integer("numberOfWheels", true, x -> v.setNumberOfWheels(x.intValue()), Integer.MIN_VALUE, Integer.MAX_VALUE);
        f.integer("capacity", true, x -> v.setCapacity(x.longValue()), Long.MIN_VALUE, Long.MAX_VALUE);
        f.floating("distanceTravelled", false, true, x -> v.setDistanceTravelled(x.floatValue()));
        f.integer("fuelConsumption", true, x -> v.setFuelConsumption(x.intValue()), Integer.MIN_VALUE, Integer.MAX_VALUE);
        f.enumValue("fuelType", FuelType.class, v::setFuelType);

        Object rawCoordinates = map.get("coordinates");
        if (rawCoordinates == null) {
            errors.add(prefix + "coordinates: обязательное поле (словарь с x и y)");
        } else if (!(rawCoordinates instanceof Map<?, ?> cm)) {
            errors.add(prefix + "coordinates: ожидался словарь вида {x: ..., y: ...}");
        } else {
            String cp = prefix + "coordinates.";
            checkKeys(cm, COORDINATE_FIELDS, prefix + "coordinates: ", errors);
            Coordinates c = new Coordinates();
            Fields cf = new Fields(cm, cp, errors);
            cf.floating("x", true, false, x -> c.setX(x.doubleValue()));
            cf.floating("y", true, true, x -> c.setY(x.floatValue()));
            v.setCoordinates(c);
        }
        return v;
    }

    private static void checkKeys(Map<?, ?> map, Set<String> allowed, String prefix, List<String> errors) {
        for (Object key : map.keySet()) {
            String k = String.valueOf(key);
            if (allowed.contains(k)) continue;
            if (GENERATED_FIELDS.contains(k))
                errors.add(prefix + k + ": поле генерируется системой и не задаётся в файле");
            else
                errors.add(prefix + "неизвестное поле «" + k + "», допустимые: " + String.join(", ", allowed));
        }
    }

    private record Fields(Map<?, ?> map, String prefix, List<String> errors) {

        void string(String name, Consumer<String> setter) {
            Object value = map.get(name);
            if (value == null) {
                errors.add(prefix + name + ": обязательное поле");
            } else if (value instanceof String s) {
                setter.accept(s);
            } else {
                errors.add(prefix + name + ": ожидалась строка, получено " + describe(value)
                        + " (возьмите значение в кавычки)");
            }
        }

        <E extends Enum<E>> void enumValue(String name, Class<E> type, Consumer<E> setter) {
            Object value = map.get(name);
            String allowed = Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.joining(", "));
            if (value == null) {
                errors.add(prefix + name + ": обязательное поле, допустимые значения: " + allowed);
                return;
            }
            if (value instanceof String s) {
                for (E e : type.getEnumConstants()) {
                    if (e.name().equals(s.trim().toUpperCase(Locale.ROOT))) {
                        setter.accept(e);
                        return;
                    }
                }
            }
            errors.add(prefix + name + ": недопустимое значение " + describe(value) + ", допустимые: " + allowed);
        }

        void integer(String name, boolean required, Consumer<Long> setter, long min, long max) {
            Object value = map.get(name);
            if (value == null) {
                if (required) errors.add(prefix + name + ": обязательное поле");
                return;
            }
            if (value instanceof Integer || value instanceof Long || value instanceof BigInteger) {
                BigInteger big = value instanceof BigInteger b ? b : BigInteger.valueOf(((Number) value).longValue());
                if (big.compareTo(BigInteger.valueOf(min)) < 0 || big.compareTo(BigInteger.valueOf(max)) > 0) {
                    errors.add(prefix + name + ": число " + big + " вне допустимого диапазона типа");
                } else {
                    setter.accept(big.longValue());
                }
                return;
            }
            errors.add(prefix + name + ": ожидалось целое число, получено " + describe(value));
        }

        void floating(String name, boolean required, boolean floatRange, Consumer<Double> setter) {
            Object value = map.get(name);
            if (value == null) {
                if (required) errors.add(prefix + name + ": обязательное поле");
                return;
            }
            if (!(value instanceof Number n) || value instanceof Boolean) {
                errors.add(prefix + name + ": ожидалось число, получено " + describe(value));
                return;
            }
            double d = n.doubleValue();
            if (!Double.isFinite(d) || (floatRange && Math.abs(d) > Float.MAX_VALUE)) {
                errors.add(prefix + name + ": число " + value + " вне допустимого диапазона");
                return;
            }
            setter.accept(d);
        }

        private static String describe(Object value) {
            if (value instanceof String s) return "строка «" + s + "»";
            if (value instanceof Map<?, ?>) return "словарь";
            if (value instanceof List<?>) return "список";
            if (value instanceof Boolean b) return "логическое значение " + b;
            return String.valueOf(value);
        }
    }
}
