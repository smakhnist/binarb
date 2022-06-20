package com.aa.binarb.spring;

import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.boot.info.BuildProperties;

import java.util.Properties;

public class BuildPropertiesUtil {
    public static BuildProperties getBuildProperties() {
        try {
            return ApplicationContextProvider.get().getBean(BuildProperties.class);
        } catch (NoSuchBeanDefinitionException e) {
            return new BuildProperties(new Properties());
        }
    }
}
