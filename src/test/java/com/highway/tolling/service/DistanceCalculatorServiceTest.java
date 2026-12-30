package com.highway.tolling.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DistanceCalculatorServiceTest {

    private final DistanceCalculatorService calculator = new DistanceCalculatorService();

    @Test
    void samePointIsZero() {
        assertThat(calculator.calculateDistance(10.8, 78.69, 10.8, 78.69)).isZero();
    }

    @Test
    void oneDegreeOfLatitudeIsAbout111Km() {
        assertThat(calculator.calculateDistance(10, 78, 11, 78)).isCloseTo(111.195, within(0.001));
    }

    @Test
    void directionDoesNotMatter() {
        double there = calculator.calculateDistance(13.06, 80.20, 10.80, 78.68);
        double back = calculator.calculateDistance(10.80, 78.68, 13.06, 80.20);
        assertThat(there).isCloseTo(back, within(1e-9));
    }
}
