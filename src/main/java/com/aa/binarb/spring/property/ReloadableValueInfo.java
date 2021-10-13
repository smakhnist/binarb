package com.aa.binarb.spring.property;

import java.lang.reflect.Field;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class ReloadableValueInfo {
    private final Field field;
    private final String propertyKeyName;
    private final boolean needCast;
}
