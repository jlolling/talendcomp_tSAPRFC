package de.jlo.talendcomp.sap.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;

import org.junit.Test;

import de.jlo.talendcomp.sap.TypeUtil;

public class TestTypeUtil {

	@Test
	public void testTrailingMinus() throws Exception {
		assertEquals(new BigDecimal("-1100.00"), TypeUtil.convertToDatatype("1,100.00-", "BigDecimal", null));
		assertEquals(-100.5d, TypeUtil.convertToDatatype(" 100.50- ", "Double", null));
		assertEquals(-1.5f, TypeUtil.convertToDatatype("1.5-", "Float", null));
		assertEquals(-123, TypeUtil.convertToDatatype("000123-", "Integer", null));
		assertEquals(-123l, TypeUtil.convertToDatatype("000123-", "Long", null));
		assertEquals((short) -12, TypeUtil.convertToDatatype("12-", "Short", null));
	}

	@Test
	public void testLeadingSignAndInvalidNumbers() throws Exception {
		assertEquals(new BigDecimal("-100.00"), TypeUtil.convertToDatatype("-100.00", "BigDecimal", null));
		assertEquals(123l, TypeUtil.convertToDatatype("123", "Long", null));
		for (String value : new String[] { "-", "-5-", "5--" }) {
			for (String type : new String[] { "BigDecimal", "Integer", "Long", "Float", "Short" }) {
				assertThrows(type + " " + value, Exception.class, () -> TypeUtil.convertToDatatype(value, type, null));
			}
		}
	}

	@Test
	public void testEmptySapDate() throws Exception {
		for (String pattern : new String[] { null, "yyyyMMdd", "yyyy-MM-dd" }) {
			assertNull(TypeUtil.convertToDatatype("00000000", "Date", pattern));
			assertNull(TypeUtil.convertToDatatype("00000000", "Timestamp", pattern));
		}
		assertNull(TypeUtil.convertToDatatype("00000000000000", "Date", "yyyyMMddHHmmss"));
	}

	@Test
	public void testDateAndMidnight() throws Exception {
		Date date = (Date) TypeUtil.convertToDatatype("20241231", "Date", "yyyyMMdd");
		assertEquals("2024-12-31", new SimpleDateFormat("yyyy-MM-dd").format(date));
		Date midnight = (Date) TypeUtil.convertToDatatype("000000", "Date", "HHmmss");
		assertNotNull(midnight);
		assertEquals("00:00:00", new SimpleDateFormat("HH:mm:ss").format(midnight));
	}

}
