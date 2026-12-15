package com.rosgard.rest;

import com.rosgard.entity.Coordinates;
import com.rosgard.entity.Vehicle;
import com.rosgard.exception.InvalidRequestException;
import com.rosgard.service.VehicleService;
import com.rosgard.transaction.TxRetry;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.util.Map;

@Path("/vehicles")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class VehicleHandler {

    @Inject
    VehicleService service;
    @Inject
    TxRetry retry;

    @GET
    public Map<String, Object> getPage(
            @QueryParam("offset") @DefaultValue("0") @Min(value = 0, message = "offset не может быть отрицательным") int offset,
            @QueryParam("size") @DefaultValue("10") @Min(value = 1, message = "size должен быть от 1 до 100")
            @Max(value = 100, message = "size должен быть от 1 до 100") int size,
            @QueryParam("sort") @DefaultValue("id") String sort,
            @QueryParam("asc") @DefaultValue("true") boolean asc,
            @QueryParam("filterField") @DefaultValue("name") String filterField,
            @QueryParam("filterValue") @DefaultValue("") String filterValue) {
        return service.getPage(filterField, filterValue, sort, asc, offset, size);
    }

    @GET
    @Path("/{id}")
    public Vehicle getById(@PathParam("id") long id) {
        return service.getById(id);
    }

    // изменяющие операции выполняются через retry: при конфликте сериализации транзакция повторяется

    @POST
    public Vehicle create(Vehicle vehicle) {
        if (vehicle == null) throw new InvalidRequestException("Пустой запрос");
        return retry.call(() -> service.create(copy(vehicle)));
    }

    @PUT
    @Path("/{id}")
    public Vehicle update(@PathParam("id") long id, Vehicle vehicle) {
        if (vehicle == null) throw new InvalidRequestException("Пустой запрос");
        return retry.call(() -> service.update(id, copy(vehicle)));
    }

    @DELETE
    @Path("/{id}")
    public void delete(@PathParam("id") long id, @QueryParam("version") Integer version) {
        retry.call(() -> {
            service.delete(id, version);
            return null;
        });
    }

    /**
     * Каждая попытка получает свежую копию данных: объекты из откатившейся транзакции
     * (сам Vehicle или новые Coordinates) уже могут иметь сгенерированный id
     * и не подходят для повторного persist.
     */
    private static Vehicle copy(Vehicle src) {
        Vehicle v = new Vehicle();
        v.setName(src.getName());
        v.setType(src.getType());
        v.setEnginePower(src.getEnginePower());
        v.setNumberOfWheels(src.getNumberOfWheels());
        v.setCapacity(src.getCapacity());
        v.setDistanceTravelled(src.getDistanceTravelled());
        v.setFuelConsumption(src.getFuelConsumption());
        v.setFuelType(src.getFuelType());
        v.setVersion(src.getVersion());
        if (src.getCoordinates() != null) {
            Coordinates c = new Coordinates();
            c.setId(src.getCoordinates().getId());
            c.setX(src.getCoordinates().getX());
            c.setY(src.getCoordinates().getY());
            v.setCoordinates(c);
        }
        return v;
    }
}
