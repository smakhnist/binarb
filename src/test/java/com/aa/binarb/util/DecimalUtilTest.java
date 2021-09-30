package com.aa.binarb.util;

import com.aa.binarb.util.DecimalUtil;
import org.junit.jupiter.api.Test;

import static com.aa.binarb.util.DecimalUtil.inverse;
import static com.aa.binarb.util.DecimalUtil.precise;
import static com.aa.binarb.util.DecimalUtil.toSignificand;
import static com.aa.binarb.util.DecimalUtil.toSignificandString;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class DecimalUtilTest {
    @Test
    public void testToSignificand() {
        assertEquals(0.00496756, toSignificand(inverse(201.306), 6));
        assertEquals(1.0000001, toSignificand(1.0000001, 6));
        assertEquals(1.000000123456, toSignificand(1.0000001234569, 6));
        assertEquals(1.000000123, toSignificand(1.0000001234569, 3));
        assertEquals(1.000000123, toSignificand(1.0000001239, 3));
        assertEquals(1.123456, toSignificand(1.123456, 6));
        assertEquals(1.1, toSignificand(1.1, 6));
        assertEquals(1, toSignificand(1, 6));
        assertEquals(376.35120345558, toSignificand(376.351203455584968475, 11));
        assertEquals(376.351203455586, toSignificand(376.351203455586, 12));
        assertEquals(376.351203, toSignificand(376.351203455584968475, 6));
        assertEquals(555.000000000001, toSignificand(555.000000000001297, 5));
        assertEquals(12345.00000000199, toSignificand(12345.00000000199, 9));
        assertEquals(12345.000000001678, toSignificand(12345.0000000016789, 9));
        assertEquals(123456789.000000001678, toSignificand(123456789.0000000016789, 9));
    }

    @Test
    public void testToSignificandString() {
        assertEquals("1.000000123456", DecimalUtil.toSignificandString(1.0000001234569, 6));
        assertEquals("1.123456", DecimalUtil.toSignificandString(1.123456, 6));
        assertEquals("1.1", DecimalUtil.toSignificandString(1.1, 6));
        assertEquals("1500.000000123456", toSignificandString(1500.0000001234569, 6));
    }

    @Test
    public void preciseTest() {
        assertEquals(555.0, precise(555.000000000001297, 5));
        assertEquals(555.000000000001, precise(555.000000000001297, 12));
        assertEquals(12345.000000001, precise(12345.00000000199, 9));
        assertEquals(12345.000000001, precise(12345.0000000016789, 9));
        assertEquals(123456789.000000001, precise(123456789.0000000016789, 9));
    }
}
