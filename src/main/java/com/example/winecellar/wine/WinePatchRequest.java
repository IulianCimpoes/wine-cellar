package com.example.winecellar.wine;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record WinePatchRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "Name must not be blank") String name,
        @Min(value = 1900, message = "Year must be >= 1900")
        @Max(value = 2100, message = "Year must be <= 2100") Integer wineYear,
        @DecimalMin(value = "0.0", inclusive = false, message = "Price must be positive") BigDecimal price,
        Long wineryId,
        @Pattern(regexp = "(?s).*\\S.*", message = "Country must not be blank") String country,
        @NotNull(message = "Version is required")
        Long version
) {
    @AssertTrue(message = "At least one field must be provided")
    public boolean hasAtLeastOneField() {
        return name != null || wineYear != null || price != null || wineryId != null || country != null;
    }
}
