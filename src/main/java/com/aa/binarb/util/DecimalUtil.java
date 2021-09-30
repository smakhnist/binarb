package com.aa.binarb.util;

import org.apache.commons.lang3.tuple.Pair;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

public class DecimalUtil {
    public static final int DEFAULT_PRECISE = 9; // 9 is very good value 1 gas = 0.000000005 BNB

    public static double precise(double price, int mantissaDigits) {
        double pw = Math.pow(10, mantissaDigits);
        return Math.floor(price * pw) / pw;
    }
}
