package com.aa.binarb.spring.property;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.lang.reflect.Field;

@AllArgsConstructor
@Getter
public class ReloadableValueInfo {
    private final Field field;
    private final String propertyKeyName;
    private final boolean needCast;
}
