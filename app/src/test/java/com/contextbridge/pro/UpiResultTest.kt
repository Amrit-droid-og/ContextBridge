package com.contextbridge.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiResultTest {
    @Test fun gpayStyleSuccess() {
        val r = Pro.parseUpiResponse("txnId=AXI3f9c&responseCode=00&Status=SUCCESS&txnRef=412345678901")
        assertTrue(r.success); assertEquals("412345678901", r.ref)
    }

    @Test fun approvalRefPreferred() {
        val r = Pro.parseUpiResponse("txnId=123456789099&responseCode=0&Status=Success&ApprovalRefNo=412345678901")
        assertTrue(r.success); assertEquals("412345678901", r.ref)
    }

    @Test fun failure() {
        val r = Pro.parseUpiResponse("txnId=x&responseCode=ZD&Status=FAILURE&ApprovalRefNo=")
        assertFalse(r.success); assertNull(r.ref)
    }

    @Test fun successWithoutReference() {
        val r = Pro.parseUpiResponse("Status=SUCCESS&txnId=PHONEPE123")
        assertTrue(r.success); assertNull(r.ref)
    }

    @Test fun empty() = assertFalse(Pro.parseUpiResponse("").success)
}
