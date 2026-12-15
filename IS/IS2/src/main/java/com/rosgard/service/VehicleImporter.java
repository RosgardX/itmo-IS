package com.rosgard.service;

import com.rosgard.entity.Vehicle;
import com.rosgard.exception.ConflictException;
import com.rosgard.imports.YamlVehicleParser;
import com.rosgard.transaction.SerializableIsolation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class VehicleImporter {

    @Inject
    VehicleService service;
    @Inject
    VehicleRules rules;
    @Inject
    ImportHistoryService history;
    @Inject
    Event<Vehicle> changed;

    @Transactional
    @SerializableIsolation
    public int importAll(long operationId, List<Vehicle> parsed) {
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < parsed.size(); i++) {
            Vehicle v = parsed.get(i);
            v.setName(VehicleRules.normalizeName(v.getName()));
            errors.addAll(service.validationErrors(v, "Запись #" + (i + 1) + ": "));
        }
        VehicleService.requireNoErrors(YamlVehicleParser.truncate(errors));

        for (int i = 0; i < parsed.size(); i++) {
            Vehicle v = parsed.get(i);
            List<String> conflicts = rules.violations(v, "Запись #" + (i + 1) + ": ");
            if (!conflicts.isEmpty()) {
                errors.addAll(conflicts);
                if (errors.size() >= YamlVehicleParser.MAX_ERRORS) break;
                continue;
            }
            service.persistNew(v);
        }
        if (!errors.isEmpty()) throw new ConflictException(YamlVehicleParser.truncate(errors));

        history.markSuccess(operationId, parsed.size());
        changed.fire(parsed.get(0));
        return parsed.size();
    }
}
