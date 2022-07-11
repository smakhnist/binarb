package com.aa.binarb.util;

public class DecimalUtil {
    public static final double DEFAULT_EPS = 1.0E-9; // (suppose 9 is a good precision ) 1 / 1000.000.0000 (0.1 satoshi)
    public static final int DEFAULT_PRECISE = 9; // 9 is very good value 1 gas = 0.000000005 BNB

    public static boolean eq(double a, double b){
        return a == b || Math.abs(a - b) <= DEFAULT_EPS; // yes a == b cause we want to support say Double.POSITIVE_INFINITE values
    }

    public static boolean isPositive(double a){
        return a > DEFAULT_EPS;
    }

    public static boolean isNegative(double a){
        return a < -DEFAULT_EPS;
    }

    public static boolean isLess(double a, double b){
        if(Double.isNaN(a) || Double.isNaN(b)) return false;
        return a - b < -DEFAULT_EPS;
    }

    public static boolean isLessOrEq(double a, double b) {
        return isLess(a, b) || eq(a, b);
    }

    /**
     If precisionRation - 3. Means Math.abs(a - b) < 0.001
     */
    public static boolean eq(double a, double b, int precisionRation){
        return a == b || Math.abs(a - b) < Math.pow(10, -Math.abs(precisionRation));
    }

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
