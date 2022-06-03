package com.aa.binarb.util;

import org.junit.jupiter.api.Test;

import static com.aa.binarb.util.DecimalUtil.floor;
import static com.aa.binarb.util.DecimalUtil.precise;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class DecimalUtilTest {

    @Test
    public void preciseTest() {
        assertEquals(555.0, precise(555.000000000001297, 5));
        assertEquals(555.000000000001, precise(555.000000000001297, 12));
        assertEquals(12345.000000001, precise(12345.00000000199, 9));
        assertEquals(12345.000000001, precise(12345.0000000016789, 9));
        assertEquals(123456789.000000001, precise(123456789.0000000016789, 9));
    }
    @Test
    public void floorTest() {
        assertEquals(0.69, floor(0.6932217044920586, 0.01));
        assertEquals(555.0, floor(556, 5));
        assertEquals(555.26, floor(555.265, 0.01));
        assertEquals(0.00833, floor(0.008344737, 0.00001000));
    }

}
