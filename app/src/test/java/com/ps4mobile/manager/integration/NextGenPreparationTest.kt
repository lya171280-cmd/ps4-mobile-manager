package com.ps4mobile.manager.integration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class NextGenPreparationTest {
    @Test fun configuredEndpointDoesNotImplyCompatibility() = runBlocking {
        assertEquals(Capability.NotChecked, NextGenPreparation().capabilities(ConsoleEndpoint("192.0.2.1", 12800)))
    }
}
