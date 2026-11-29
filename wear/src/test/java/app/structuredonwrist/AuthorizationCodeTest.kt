package app.structuredonwrist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AuthorizationCodeTest {
    private val redirect = "https://wear.googleapis.com/3p_auth/app.structuredonwrist"

    @Test fun acceptsTheExactRedirectWithOneMatchingStateAndCode() {
        assertEquals("example+code", authorizationCode(redirect, "test",
            "$redirect?state=test&code=example%2Bcode"))
    }

    @Test fun rejectsChangedOrMissingStateAndAmbiguousInputs() {
        for (query in listOf("?code=demo", "?state=other&code=demo", "?state=test&state=test&code=demo",
            "?state=test&code=one&code=two", "?state=test&code=demo#fragment",
            "?state=test&error=access_denied", "?state=test&code=")) {
            assertThrows(AppError::class.java) { authorizationCode(redirect, "test", redirect + query) }
        }
    }

    @Test fun rejectsACallbackForADifferentPackage() {
        assertThrows(AppError::class.java) {
            authorizationCode(redirect, "test", "$redirect.other?state=test&code=demo")
        }
    }
}
