package com.aa.ira.common.properties;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;

import com.aa.ira.common.FileUtils;


public class ResourceLoadUtil {
    public static final String PRIMARY_CONFIG_FOLDER = "./config/";

    public static InputStream load(String path) {
        path = FileUtils.formatUnixPath(path); // to support window's based path's like \abc\dfe.txt
        File file = new File(PRIMARY_CONFIG_FOLDER, path);
        if (FileUtils.isFileExists(file)) {
            try {
                return new FileInputStream(file);
            } catch (FileNotFoundException e) { // actually shouldn't ever happen
                throw new IllegalStateException(String.format("Unexpected exception getting stream %s - %s", file.getPath(), e.getMessage()), e);
            }
        } else { // looking in the classpath
            InputStream stream = ResourceLoadUtil.class.getResourceAsStream(path.startsWith("/") ? path : "/" + path);
            if (stream != null) {
                return stream;
            }
            throw new IllegalStateException(String.format("Unable to find classpath resource at path %s", path));
        }
    }

}
