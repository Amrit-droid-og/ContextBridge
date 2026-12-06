package com.contextbridge.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProTest {
    private fun reply(uses: Int = 1, purchase: String = "") =
        """{"success":true,"uses":$uses,"purchase":{"product_id":"abc","refunded":false,"chargebacked":false,"disputed":false,""" +
            """"subscription_cancelled_at":null,"subscription_failed_at":null$purchase}}"""

    @Test fun validKey() = assertNull(Pro.checkReply(reply()))

    @Test fun fifthActivationStillWorks() = assertNull(Pro.checkReply(reply(uses = 5)))

    @Test fun tooManyActivations() = assertNotNull(Pro.checkReply(reply(uses = 6)))

    @Test fun unknownKeyShowsGumroadMessage() = assertEquals(
        "That license does not exist for the provided product.",
        Pro.checkReply("""{"success":false,"message":"That license does not exist for the provided product."}"""),
    )

    @Test fun refunded() = assertNotNull(Pro.checkReply(reply().replace("\"refunded\":false", "\"refunded\":true")))

    @Test fun chargebacked() = assertNotNull(Pro.checkReply(reply().replace("\"chargebacked\":false", "\"chargebacked\":true")))

    @Test fun cancelledSubscription() =
        assertNotNull(Pro.checkReply(reply().replace("\"subscription_cancelled_at\":null", "\"subscription_cancelled_at\":\"2026-01-01\"")))

    @Test fun garbage() = assertNotNull(Pro.checkReply("<html>502</html>"))

    @Test fun missingPurchase() = assertNotNull(Pro.checkReply("""{"success":true,"uses":1}"""))
}
