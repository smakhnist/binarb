package com.aa.binarb.domain.properties;

import lombok.Data;
import org.springframework.data.annotation.Id;

@Data
public class Property {
    @Id
    private String id;
    private String key;
    private Object value;
}
