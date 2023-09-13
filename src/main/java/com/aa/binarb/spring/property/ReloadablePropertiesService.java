package com.aa.binarb.spring.property;

import com.aa.binarb.controller.dto.ReloadableValueDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ReloadablePropertiesService {
    private final PropertyRepository propertyRepository;
    private final ReloadablePropertiesHolder reloadablePropertiesHolder;

    public List<ReloadableValueDto> getReloadableProperties() throws IllegalAccessException {
        Map<String, ReloadableValueDto> result = new HashMap<>();
        for (Map.Entry<Object, List<ReloadableValueInfo>> entry : reloadablePropertiesHolder.getBeanToReloadableValuesMap().entrySet()) {
            Object bean = entry.getKey();
            List<ReloadableValueInfo> reloadableValueInfos = entry.getValue();
            for (ReloadableValueInfo reloadableValueInfo : reloadableValueInfos) {
                Field field = reloadableValueInfo.getField();
                field.setAccessible(true);
                Object value = field.get(bean);
                String propertyKeyName = reloadableValueInfo.getPropertyKeyName();
                boolean isMongo = propertyRepository.findOneByKey(propertyKeyName).isPresent();
                result.putIfAbsent(propertyKeyName, new ReloadableValueDto(propertyKeyName, field.getType(), value, isMongo, bean.getClass().getName()));
            }
        }
        return new ArrayList<>(result.values());
    }

    public void setValue(String key, String value) throws IllegalAccessException {
        List<ReloadableValueDto> actualProperties = getReloadableProperties();
        Optional<ReloadableValueDto> reloadableValueDtoOptional = actualProperties.stream().filter(e -> e.getKey().equals(key)).findAny();
        if (reloadableValueDtoOptional.isEmpty()) {
            throw new IllegalArgumentException(String.format("@ReloadableValue with key '%s' does not exists", key));
        }

        Optional<Property> propertyOptional = propertyRepository.findOneByKey(key);
        Property property;
        if (propertyOptional.isPresent()){
            property = propertyOptional.get();
        } else {
            property = new Property();
            property.setKey(key);
        }
        ReloadableValueDto reloadableValueDto = reloadableValueDtoOptional.get();
        property.setValue(castToDesiredClass(value, reloadableValueDto.getPropertyClass()));
        propertyRepository.save(property);
    }

    private static Object castToDesiredClass(String value, Class<?> clazz) {
        if (Boolean.class == clazz || boolean.class == clazz) {
            return Boolean.parseBoolean(value);
        }
        if (Byte.class == clazz || byte.class == clazz) {
            return Byte.parseByte(value);
        }
        if (Short.class == clazz || short.class == clazz) {
            return Short.parseShort(value);
        }
        if (Integer.class == clazz || int.class == clazz) {
            return Integer.parseInt(value);
        }
        if (Long.class == clazz || long.class == clazz) {
            return Long.parseLong(value);
        }
        if (Float.class == clazz || float.class == clazz) {
            return Float.parseFloat(value);
        }
        if (Double.class == clazz || double.class == clazz || Number.class == clazz) {
            return Double.parseDouble(value);
        }
        return value;
    }
}
