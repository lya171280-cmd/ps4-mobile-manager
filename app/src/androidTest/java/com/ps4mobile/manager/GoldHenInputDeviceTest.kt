package com.ps4mobile.manager

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.ps4mobile.manager.integration.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class GoldHenInputDeviceTest {
    @get:Rule val ui = createComposeRule()

    @Test fun rtlManualInputsValidateAndIgnoreNextGenEdits() {
        val submitted = AtomicReference<GoldHenEndpoint?>()
        ui.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        DeviceSection(emptyList(), object : Ps4ConnectionAdapter {
                            override suspend fun check(endpoint: ConsoleEndpoint) = error("NextGen must not run")
                        }, {}, {}, goldHenProbe = { target ->
                            submitted.set(target)
                            FtpStatus(FtpState.DETECTED, true, 12, 220)
                        })
                    }
                }
            }
        }
        val ftpHost = ui.onNodeWithTag("goldhen_host")
        val ftpPort = ui.onNodeWithTag("goldhen_port")
        val ftpTest = ui.onNodeWithTag("goldhen_test")
        ftpPort.assertTextContains("2121")
        ftpTest.assertIsNotEnabled()
        ftpHost.performTextReplacement("192.168.1.999")
        ftpTest.assertIsNotEnabled()
        ftpHost.performTextReplacement("console.local")
        ftpPort.performTextReplacement("65536")
        ftpTest.assertIsNotEnabled()
        ftpPort.performTextReplacement("2222")
        ftpTest.assertIsEnabled()
        ui.onNodeWithTag("nextgen_host").performScrollTo().performTextReplacement("192.168.1.55")
        ui.onNodeWithTag("nextgen_port").performScrollTo().performTextReplacement("12801")
        ftpHost.performScrollTo().assertTextContains("console.local")
        ftpPort.assertTextContains("2222")
        ftpTest.performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(GoldHenEndpoint("console.local", 2222), submitted.get())
    }
}
