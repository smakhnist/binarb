package com.aa.binarb.util;

public class DecimalUtil {
    public static final int DEFAULT_PRECISE = 9; // 9 is very good value 1 gas = 0.000000005 BNB

    public static double precise(double price, int mantissaDigits) {
        double pw = Math.pow(10, mantissaDigits);
        return Math.floor(price * pw) / pw;
    }

    public static double floor(double price, double stepSize) {
        double p = ((long) (price / stepSize)) * stepSize;

        String stepStr = String.valueOf(stepSize + 1);
        int precise = stepStr.length() - stepStr.indexOf(".") - 1;
        return precise(p, precise);
    }
}
