package com.aa.binarb.spring.property;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.aa.binarb.controller.dto.ReloadableValueDto;
import com.aa.binarb.spring.property.PropertyRepository;
import com.aa.binarb.spring.property.ReloadablePropertiesHolder;
import com.aa.binarb.spring.property.ReloadableValueInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReloadablePropertiesService {
    private final PropertyRepository propertyRepository;
    private final ReloadablePropertiesHolder reloadablePropertiesHolder;

    public List<ReloadableValueDto> getReloadableProperties() throws IllegalAccessException {
        List<ReloadableValueDto> result = new ArrayList<>();
        for (Map.Entry<Object, List<ReloadableValueInfo>> entry : reloadablePropertiesHolder.getBeanToReloadableValuesMap().entrySet()) {
            Object bean = entry.getKey();
            List<ReloadableValueInfo> reloadableValueInfos = entry.getValue();
            for (ReloadableValueInfo reloadableValueInfo : reloadableValueInfos) {
                Field field = reloadableValueInfo.getField();
                field.setAccessible(true);
                Object value = field.get(bean);
                String propertyKeyName = reloadableValueInfo.getPropertyKeyName();
                boolean isMongo = propertyRepository.findOneByKey(propertyKeyName).isPresent();
                result.add(new ReloadableValueDto(propertyKeyName, value, isMongo, bean.getClass().getName()));
            }
        }
        return result;
    }
}
