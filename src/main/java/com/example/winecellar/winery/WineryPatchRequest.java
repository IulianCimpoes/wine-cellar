package com.example.winecellar.winery;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record WineryPatchRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "Name must not be blank") String name,
        @Pattern(regexp = "(?s).*\\S.*", message = "Country must not be blank") String country,
        @NotNull(message = "Version is required")
        Long version
) {
    @AssertTrue(message = "At least one field must be provided: name or country")
    public boolean hasAtLeastOneField() {
        return name != null || country != null;
    }
}
