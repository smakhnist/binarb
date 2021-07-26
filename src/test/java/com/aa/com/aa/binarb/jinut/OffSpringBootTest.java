package com.aa.com.aa.binarb.jinut;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;

@ExtendWith(SpringExtension.class)
@TestPropertySource(locations = {"classpath:application-common.properties", "classpath:application-local.properties", "classpath:application-test.properties"})
abstract public class OffSpringBootTest {
}