package com.aa.binarb.junit;


import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(locations = {"classpath:application-test.properties"}) // overload common and local properties with test ones
abstract public class OnSpringBootTest {
    @BeforeAll
    static void beforeAll() {
        // we set "env" to run spring boot
        System.setProperty("env", "local");
    }
}
