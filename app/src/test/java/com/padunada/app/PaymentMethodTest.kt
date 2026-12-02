package com.padunada.app

import com.padunada.app.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentMethodTest {
    @Test
    fun virtualAccountIsSixteenDigitsAndUniquePerOrder() {
        val va = PaymentMethod.VIRTUAL_ACCOUNT.numberFor("PN-260004")!!
        assertEquals("8808 0000 0026 0004", va)
        assertEquals(16, va.filter(Char::isDigit).length)
        assertNotEquals(va, PaymentMethod.VIRTUAL_ACCOUNT.numberFor("PN-260005"))
    }

    @Test
    fun qrisHasNoNumberAndOtherMethodsDo() {
        assertNull(PaymentMethod.QRIS.numberFor("PN-260004"))
        assertNull(PaymentMethod.QRIS.numberLabel)
        PaymentMethod.entries.filter { it != PaymentMethod.QRIS }.forEach {
            assertNotNull(it.name, it.numberFor("PN-260004"))
            assertNotNull(it.name, it.numberLabel)
        }
        assertEquals("payment_qr/qris.png", PaymentMethod.QRIS.qrAssetPath)
    }
}
