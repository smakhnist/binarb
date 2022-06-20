package com.aa.binarb.spring.property;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ReloadablePropertiesHolder {
    final Map<Object, List<ReloadableValueInfo>> beanToReloadableValuesMap = new HashMap<>();

    public Map<Object, List<ReloadableValueInfo>> getBeanToReloadableValuesMap() {
        return Collections.unmodifiableMap(beanToReloadableValuesMap);
    }
}
