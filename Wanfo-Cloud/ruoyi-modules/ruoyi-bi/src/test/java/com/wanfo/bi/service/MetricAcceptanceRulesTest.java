package com.wanfo.bi.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MetricAcceptanceRulesTest {
    @Test void independentRegisteredSchoolBaselineDetectsOrphanAndJoinInflation() {
        assertEquals("PASSED", MetricAcceptanceRules.compare("550.00", "550", "0", "0").status());
        var orphan = MetricAcceptanceRules.compare("550", "600", "0", "0");
        assertEquals("FAILED", orphan.status());
        assertEquals("50", orphan.difference());
        assertEquals("FAILED", MetricAcceptanceRules.compare("650", "900", "0", "0").status());
    }
    @Test void exactDecimalsRetainDifferencesBeyondJavascriptSafeInteger() {
        var result = MetricAcceptanceRules.compare("9007199254740993.12", "9007199254740993.13", "0", "0");
        assertEquals("FAILED", result.status());
        assertEquals("0.01", result.difference());
        assertEquals("PASSED", MetricAcceptanceRules.compare("0.3", "0.30", "0", "0").status());
    }
    @Test void tolerancesUseMaximumNotSumAndIncludeBoundary() {
        assertEquals("PASSED", MetricAcceptanceRules.compare("100", "101", "0.1", "0.01").status());
        assertEquals("FAILED", MetricAcceptanceRules.compare("100", "101.05", "0.1", "0.01").status());
        assertEquals("FAILED", MetricAcceptanceRules.compare("100", "98.99", "1", "0.01").status());
    }
    @Test void zeroAndNegativeBaselinesHaveExplicitSemantics() {
        var zero = MetricAcceptanceRules.compare("0", "0.01", "0.01", "1");
        assertEquals("PASSED", zero.status());
        assertNull(zero.relativeDifference());
        assertEquals("FAILED", MetricAcceptanceRules.compare("0", "1", "0", "1").status());
        assertEquals("PASSED", MetricAcceptanceRules.compare("-100", "-101", "0", "0.01").status());
    }
    @Test void missingBaselineNullNonfiniteOrInvalidToleranceNeverPasses() {
        for (String value : new String[]{null, "", "NaN", "Infinity", "1e3", "1%", "0.0000000000000000001"}) {
            assertThrows(IllegalArgumentException.class, () -> MetricAcceptanceRules.compare(value, "0", "0", "0"));
            assertThrows(IllegalArgumentException.class, () -> MetricAcceptanceRules.compare("0", value, "0", "0"));
        }
        assertThrows(IllegalArgumentException.class, () -> MetricAcceptanceRules.compare("1", "1", "-1", "0"));
        assertThrows(IllegalArgumentException.class, () -> MetricAcceptanceRules.compare("1", "1", "0", "1.01"));
    }
}
