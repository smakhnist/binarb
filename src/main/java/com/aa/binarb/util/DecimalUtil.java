package com.aa.binarb.util;

import org.apache.commons.lang3.tuple.Pair;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

public class DecimalUtil {
    private static final int MAX_PRECISION = 12; // never change it. 12 is accurate value

    public static final int DEFAULT_PRECISE = 9; // 9 is very good value 1 gas = 0.000000001 ETH

    public static double precise(double price, int mantissaDigits) {
        double pw = Math.pow(10, mantissaDigits);
        return Math.floor(price * pw) / pw;
    }

    public static double toSignificand(double price) {
        return toSignificand(price, DEFAULT_PRECISE);
    }

    public static double toSignificand(double price, int significant) {
        return toSignificand0(price, significant).getLeft();
    }

    public static String toSignificandString(double price, int significant) {
        Pair<Double, Integer> pair = toSignificand0(price, significant);
        return format(pair.getLeft(), pair.getRight());
    }

    public static String toSignificandString(double price) {
        return toSignificandString(price, DEFAULT_PRECISE);
    }

    public static String format(double value, int n) {
        StringBuilder pattern = new StringBuilder("#.");
        for (int i = 0; i < n; ++i) {
            pattern.append("#");
        }
        DecimalFormatSymbols decimalFormatSymbols = new DecimalFormatSymbols();
        decimalFormatSymbols.setDecimalSeparator('.'); // ignoring locale and always use '.' as decimal separator
        return new DecimalFormat(pattern.toString(), decimalFormatSymbols).format(value);
    }

    public static double inverse(double price) {
        return 1.0 / price;
    }

    private static Pair<Double, Integer> toSignificand0(double price, int significant) {
        double floatPart = price - Math.round(price);

        int zeroDigits = 0;
        double tmp = floatPart;
        while (Math.round(10 * tmp) == 0 && zeroDigits < MAX_PRECISION) {
            tmp *= 10;
            ++zeroDigits;
        }

        int mantissaDigits = Math.min(zeroDigits + significant, MAX_PRECISION); // 12 is max precision
        double result = precise(price, mantissaDigits);
        return Pair.of(result, mantissaDigits);
    }
}
