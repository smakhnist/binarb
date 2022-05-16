package com.aa.ira.common.ntp;

/**
 * User: smakhnist
 * Date: 4/24/13
 * Time: 3:29 AM
 */
public class NtpException extends Exception{
    public NtpException() {
    }

    public NtpException(String message) {
        super(message);
    }

    public NtpException(String message, Throwable cause) {
        super(message, cause);
    }

    public NtpException(Throwable cause) {
        super(cause);
    }
}
