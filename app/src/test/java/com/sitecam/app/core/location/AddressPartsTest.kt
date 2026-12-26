package com.sitecam.app.core.location

import org.junit.Assert.assertEquals
import org.junit.Test

class AddressPartsTest {
    @Test fun missingStructureNeverRestoresHiddenAddress() {
        val full = "吉林省长春市朝阳区施工现场"
        assertEquals(full, selectAddressParts(full, 15, null))
        assertEquals("", selectAddressParts(full, 0, null))
        assertEquals("", selectAddressParts(full, 8, null))
        assertEquals("施工现场", selectAddressParts(full, 8, AddressParts("吉林省", "长春市", "朝阳区", "施工现场")))
    }
    @Test fun selectsEachPartIndependently() {
        val parts = AddressParts("吉林省", "长春市", "朝阳区", "施工现场")
        listOf("吉林省", "长春市", "朝阳区", "施工现场").forEachIndexed { i, expected ->
            assertEquals(expected, parts.select(1 shl i))
        }
        assertEquals("", parts.select(0))
    }

    @Test fun removesRepeatedParts() {
        val parts = AddressParts("北京市", "北京市", "朝阳区", "施工现场")
        assertEquals("北京市朝阳区施工现场", parts.select(15))
        assertEquals("北京市", parts.select(2))
    }
}
