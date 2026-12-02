package com.example.customerlogin

import org.junit.Assert.*
import org.junit.Test

class OriginTest {
    @Test fun endpointsStayOnTheIssuer() {
        val issuer = "https://signin.example.com"
        assertTrue(isIssuerEndpoint(issuer, "$issuer/oauth/token"))
        for (foreign in listOf(null, "http://signin.example.com/token", "$issuer.external.test/token",
            "https://reader@signin.example.com/token", "https://signin.example.com:444/token"))
            assertFalse(isIssuerEndpoint(issuer, foreign))
    }
}
