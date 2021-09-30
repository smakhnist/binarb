package com.aa.binarb.jinut;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class JunitUtil {
    public static void assertBetween(double value, double a, double b) {
        assertTrue(value > a && value < b);
    }
}
