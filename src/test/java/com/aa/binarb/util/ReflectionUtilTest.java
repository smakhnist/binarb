package com.aa.binarb.util;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;

public class ReflectionUtilTest {
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    private class A {
        private String s;
        private int i1;
        private Integer i2;
    }

    @Data
    @AllArgsConstructor
    private class B {
        private String s;
        private int i1;
        private Integer i2;

        private String s2;
    }

    @Test
    public void testResetProperties1() throws InvocationTargetException, IllegalAccessException {
        B source = new B("Hello", 11, 22, "additionalPropertyVal");
        Assertions.assertEquals(new A("Hello", 11, 22), ReflectionUtil.resetProperties(source, new A()));
    }
}
