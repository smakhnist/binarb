package com.aa.binarb.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Optional;

public class ReflectionUtil {
    public static <T> T resetProperties(Object source, T destination) throws InvocationTargetException, IllegalAccessException {
        Method[] sourceMethods = source.getClass().getMethods();
        Method[] dtoMethods = destination.getClass().getMethods();
        for (Method method : sourceMethods) {
            if ((method.getName().startsWith("is") || method.getName().startsWith("get")) && method.getParameterCount() == 0) { // if get method
                Class<?> returnType = method.getReturnType();
                String propertyName = method.getName().replace("is", "").replace("get", "");
                Optional<Method> setterMethodOptional = Arrays.stream(dtoMethods).filter(m -> m.getName().equals("set" + propertyName)
                        && m.getParameterCount() == 1 && m.getParameterTypes()[0].equals(returnType)).findFirst();
                if (setterMethodOptional.isPresent()) {
                    Object propertyValue = method.invoke(source);
                    setterMethodOptional.get().invoke(destination, propertyValue);
                }
            }
        }
        return destination;
    }
}
