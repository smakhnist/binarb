package com.aa.binarb.junit;


import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.test.context.TestPropertySource;

@DataMongoTest
@TestPropertySource(locations = {"classpath:application-test.properties"})
abstract public class OnMongoDataTest {
}
