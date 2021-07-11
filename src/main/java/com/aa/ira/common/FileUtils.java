package com.aa.ira.common;

import java.io.File;

public class FileUtils {
    public static String formatUnixPath(String filePath) {
        return filePath.replace("\\", "/");
    }

    public static boolean isFileExists(File file) {
        return file.isFile() && file.exists();
    }
}
