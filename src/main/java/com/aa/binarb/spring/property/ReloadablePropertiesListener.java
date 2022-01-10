package com.aa.binarb.spring.property;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReloadablePropertiesListener implements ApplicationContextAware {
    private static final int RELOAD_DELAY = 10000;

    private final PropertyRepository propertyRepository;

    private final Environment environment;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final ReloadablePropertiesHolder reloadablePropertiesHolder;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            Object bean = applicationContext.getBean(beanName);
            List<ReloadableValueInfo> reloadableValueInfos = getReloadableValuesForBean(bean);
            if (!CollectionUtils.isEmpty(reloadableValueInfos)) {
                reloadablePropertiesHolder.beanToReloadableValuesMap.put(bean, reloadableValueInfos);
                reloadProperties(bean, reloadableValueInfos);
            }
        }
        log.info("Reloadable properties has been initialized");
    }

    private List<ReloadableValueInfo> getReloadableValuesForBean(Object bean) {
        List<ReloadableValueInfo> values = new ArrayList<>();
        Class<?> clazz = bean.getClass();
        while (clazz != null) {
            values.addAll(getReloadableValuesForClass(clazz));
            clazz = clazz.getSuperclass();
        }
        return values;
    }

    private List<ReloadableValueInfo> getReloadableValuesForClass(Class<?> clazz) {
        List<ReloadableValueInfo> reloadableValueInfos = new ArrayList<>();
        for (Field field : clazz.getDeclaredFields()) {
            ReloadableValue[] annotationsByType = field.getAnnotationsByType(ReloadableValue.class);
            if (annotationsByType.length > 0) {
                String reloadableExpression = annotationsByType[0].value().trim(); // a single annotation declaration is acceptable. so getting [0]
                boolean needCast = false;
                ;
                if (reloadableExpression.startsWith("#{") && reloadableExpression.endsWith("}")) {
                    reloadableExpression = reloadableExpression.substring(2, reloadableExpression.length() - 1); // cut value in #{ }
                    needCast = true;
                }
                if (reloadableExpression.startsWith("${") && reloadableExpression.endsWith("}")) {
                    String reloadablePropertyKey = reloadableExpression.substring(2, reloadableExpression.length() - 1); // cut value in ${ }
                    reloadableValueInfos.add(new ReloadableValueInfo(field, reloadablePropertyKey, needCast));
                } else {
                    throw new IllegalStateException(String.format("Illegal @ReloadableValue declaration for a field %s.%s. Value must starts with ${ and ends with }",
                            clazz.getName(), field.getName()));
                }
            }
        }
        return reloadableValueInfos;
    }

    @Scheduled(fixedDelay = RELOAD_DELAY, initialDelay = RELOAD_DELAY)
    private void scheduled() {
        reloadablePropertiesHolder.beanToReloadableValuesMap.forEach(this::reloadProperties);
    }

    private void reloadProperties(Object bean, List<ReloadableValueInfo> reloadableValueInfos) {
        for (ReloadableValueInfo reloadableValueInfo : reloadableValueInfos) {
            Field field = reloadableValueInfo.getField();
            String reloadablePropertyKey = reloadableValueInfo.getPropertyKeyName();
            Optional<Property> propertyOptional = propertyRepository.findOneByKey(reloadablePropertyKey);
            if (propertyOptional.isPresent()) {
                Object repositoryValue = propertyOptional.get().getValue();
                try {
                    if (reloadableValueInfo.isNeedCast()) {
                        repositoryValue = castValue(repositoryValue, reloadableValueInfo, bean.getClass());
                    }
                    setFieldValue(bean, field, repositoryValue, true, reloadablePropertyKey);
                } catch (ClassCastException e) {
                    log.error(e.getMessage());
                }
            } else {
                Object springValue;
                if (!reloadableValueInfo.isNeedCast()){
                    springValue = environment.getProperty(reloadablePropertyKey, field.getType());
                } else {
                    springValue = environment.getProperty(reloadablePropertyKey, String.class);
                    springValue = castValue(springValue, reloadableValueInfo, bean.getClass());
                }
                if (springValue != null) {
                    setFieldValue(bean, field, springValue, false, reloadablePropertyKey);
                }
            }
        }
    }

    private void setFieldValue(Object bean, Field field, Object value, boolean isMongoValue, String reloadablePropertyKey) {
        try {
            field.setAccessible(true);
            Object prevValue = field.get(bean);
            if (!Objects.equals(prevValue, value)) {
                if (prevValue != null) {
                    log.info("Property '{}' value has been changed from '{}' to '{}' {} value", reloadablePropertyKey, prevValue, value,
                            isMongoValue ? "mongo" : "spring");
                } else {
                    log.info("Property '{}' has been initialized with '{}' {} value", reloadablePropertyKey, value, isMongoValue ? "mongo" : "spring");
                }

                // here is a fix for Double reloadable properties (raises exception in attempt to set int value from mongo or spring property)
                if (field.getType().isAssignableFrom(Double.class)) {
                    value = ((Number) value).doubleValue();
                }

                field.set(bean, value);
            }
        } catch (Exception e) {
            log.error("Unable to reload property {}.{}:", bean.getClass().getName(), field.getName(), e);
        }
    }

    private Object castValue(Object value, ReloadableValueInfo reloadableValueInfo, Class<?> beanClass) {
        if (value == null) { // value could be null
            return null;
        }
        Class<?> declaringClass = reloadableValueInfo.getField().getType();
        try {
            return objectMapper.readValue((String) value, declaringClass);
        } catch (Exception e) {
            throw new ClassCastException(
                    String.format("Unable to cast property %s.%s to class %s from value %s", beanClass.getName(), reloadableValueInfo.getField().getName(),
                            declaringClass.getName(), value) + ". Error: " + e.getMessage());
        }
    }
}
