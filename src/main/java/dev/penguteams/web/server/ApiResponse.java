package dev.penguteams.web.server;

import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.Map;

/** A fully specified response (status, type, body, extra headers). Handlers may return one instead of JSON. */
public final class ApiResponse {
    public final int status;
    public final String contentType;
    public final byte[] body;
    public final Map<String, String> headers = new LinkedHashMap<>();

    public ApiResponse(int status, String contentType, byte[] body) {
        this.status = status;
        this.contentType = contentType;
        this.body = body;
    }

    public static ApiResponse json(int status, JsonElement body) {
        return new ApiResponse(status, "application/json; charset=utf-8", Json.bytes(body));
    }

    public static ApiResponse png(byte[] data) {
        return new ApiResponse(200, "image/png", data);
    }

    public ApiResponse header(String name, String value) {
        headers.put(name, value);
        return this;
    }
}
