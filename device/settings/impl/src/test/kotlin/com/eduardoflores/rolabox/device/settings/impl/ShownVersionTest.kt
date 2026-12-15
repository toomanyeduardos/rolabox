package com.eduardoflores.rolabox.device.settings.impl

import org.junit.Assert.assertEquals
import org.junit.Test

class ShownVersionTest {
    @Test
    fun theDebugBuild_isMarkedDebug() {
        assertEquals("1.0.4-debug", shownVersion(versionName = "1.0.4", isDebugBuild = true))
    }

    @Test
    fun theReleaseBuild_showsTheVersionAsItIs() {
        assertEquals("1.0.4", shownVersion(versionName = "1.0.4", isDebugBuild = false))
    }
}
