package com.example.winecellar.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;
import java.util.Objects;

public record ApiErrorResponse(
        String error,
        String requestId,
        String timestamp,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Map<String, String> fields
) {
    public ApiErrorResponse {
        Objects.requireNonNull(error, "error must not be null");
        Objects.requireNonNull(requestId, "requestId must not be null");
        Objects.requireNonNull(timestamp, "timestamp must not be null");
    }
}
