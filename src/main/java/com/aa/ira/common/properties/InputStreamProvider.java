package com.aa.ira.common.properties;

import java.io.IOException;
import java.io.InputStream;

public interface InputStreamProvider {

    InputStream getStream() throws IOException;
}