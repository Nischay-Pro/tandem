package app.tandemforactual.watch.link

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class LinkServiceTest {
    @Test
    fun eachBuildListensOnItsOwnFixedServiceId() {
        assertEquals(UUID.fromString("e7351971-a7d5-3936-8b11-07cd8a40aa5d"), linkServiceUuid("app.tandemforactual.android"))
        assertEquals(UUID.fromString("d4d6ee0f-122f-379e-aeee-395f3cdbc6af"), linkServiceUuid("app.tandemforactual.android.localtest"))
        assertEquals(UUID.fromString("5e362ad1-5999-31dc-9b29-689ea0d0ca64"), linkServiceUuid("app.tandemforactual.android.nightly"))
    }
}
