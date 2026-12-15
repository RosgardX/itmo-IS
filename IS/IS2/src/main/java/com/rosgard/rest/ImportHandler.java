package com.rosgard.rest;

import com.rosgard.exception.InvalidRequestException;
import com.rosgard.security.CurrentUser;
import com.rosgard.service.ImportHistoryService;
import com.rosgard.service.ImportService;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

@Path("/imports")
@Produces(MediaType.APPLICATION_JSON)
public class ImportHandler {

    static final int MAX_FILE_BYTES = 2 * 1024 * 1024;

    @Inject
    ImportService imports;
    @Inject
    ImportHistoryService history;
    @Inject
    CurrentUser currentUser;

    @POST
    @Consumes({"application/yaml", "application/x-yaml", "text/yaml", "text/x-yaml", "text/plain",
            MediaType.APPLICATION_OCTET_STREAM})
    public Map<String, Object> upload(InputStream body, @QueryParam("fileName") @DefaultValue("") String fileName) {
        String name = fileName.isBlank() ? "без имени" : fileName.strip();
        if (name.length() > 255) name = name.substring(0, 255);
        return imports.run(currentUser, name, readLimited(body));
    }

    @GET
    public Map<String, Object> history(
            @QueryParam("offset") @DefaultValue("0") @Min(value = 0, message = "offset не может быть отрицательным") int offset,
            @QueryParam("size") @DefaultValue("20") @Min(value = 1, message = "size должен быть от 1 до 100")
            @Max(value = 100, message = "size должен быть от 1 до 100") int size) {
        return history.getPage(currentUser, offset, size);
    }

    private static byte[] readLimited(InputStream in) {
        if (in == null) throw new InvalidRequestException("Файл не передан");
        try (in) {
            byte[] data = in.readNBytes(MAX_FILE_BYTES + 1);
            if (data.length > MAX_FILE_BYTES)
                throw new InvalidRequestException("Файл больше " + MAX_FILE_BYTES / 1024 / 1024 + " МБ");
            return data;
        } catch (IOException e) {
            throw new InvalidRequestException("Не удалось прочитать файл: " + e.getMessage());
        }
    }
}
