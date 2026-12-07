package com.eduardoflores.rolabox.detekt

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckAutoRefreshTest {
    private val rule = AppCheckAutoRefresh(Config.empty)

    @Test
    fun `allows installing with refresh off`() {
        val findings = rule.lint(
            """
            fun install() {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory(), false)
                FirebaseAppCheck.getInstance().setTokenAutoRefreshEnabled(false)
                FirebaseAppCheck.getInstance().isTokenAutoRefreshEnabled = false
            }
            """.trimIndent(),
        )

        assertEquals(0, findings.size)
    }

    @Test
    fun `flags installing without turning refresh off`() {
        val findings = rule.lint(
            """
            fun install() {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory())
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory(), true)
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory(), refresh)
            }
            """.trimIndent(),
        )

        assertEquals(listOf(2, 3, 4), findings.map { it.entity.location.source.line })
        assertTrue(findings.all { it.message.startsWith("ADR-003 rule 44:") })
    }

    @Test
    fun `flags turning refresh on later`() {
        val findings = rule.lint(
            """
            fun turnOn(appCheck: FirebaseAppCheck) {
                appCheck.setTokenAutoRefreshEnabled(true)
                appCheck.isTokenAutoRefreshEnabled = true
            }
            """.trimIndent(),
        )

        assertEquals(listOf(2, 3), findings.map { it.entity.location.source.line })
    }
}
