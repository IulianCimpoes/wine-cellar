package com.example.winecellar;

import com.example.winecellar.wine.WinePatchRequest;
import com.example.winecellar.winery.WineryPatchRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatchRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void wineryPatchAllowsOmittedFields_butRejectsBlankValues() {
        assertTrue(validator.validate(new WineryPatchRequest("Cricova", null, 1L)).isEmpty());

        var violations = validator.validate(new WineryPatchRequest(" ", "", 1L));

        assertEquals(Set.of("name", "country"), propertyNames(violations));
    }

    @Test
    void winePatchAllowsOmittedFields_butRejectsInvalidValues() {
        assertTrue(validator.validate(new WinePatchRequest(null, 2020, null, null, null, 1L)).isEmpty());

        assertViolation(new WinePatchRequest(" ", null, null, null, null, 1L), "name");
        assertViolation(new WinePatchRequest(null, null, null, null, " ", 1L), "country");
        assertViolation(new WinePatchRequest(null, 1899, null, null, null, 1L), "wineYear");
        assertViolation(new WinePatchRequest(null, 2101, null, null, null, 1L), "wineYear");
        assertViolation(new WinePatchRequest(null, null, BigDecimal.ZERO, null, null, 1L), "price");
    }

    private static void assertViolation(WinePatchRequest request, String expectedProperty) {
        assertTrue(propertyNames(validator.validate(request)).contains(expectedProperty));
    }

    private static Set<String> propertyNames(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream()
                         .map(violation -> violation.getPropertyPath().toString())
                         .collect(Collectors.toSet());
    }
}
