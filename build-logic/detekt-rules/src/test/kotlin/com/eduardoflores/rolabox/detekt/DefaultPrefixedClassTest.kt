package com.eduardoflores.rolabox.detekt

import dev.detekt.api.Config
import dev.detekt.test.lint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultPrefixedClassTest {
    private val rule = DefaultPrefixedClass(Config.empty)

    @Test
    fun `flags a class and an object named Default`() {
        val findings = rule.lint(
            """
            internal class DefaultFooRepository @Inject constructor() : FooRepository

            object DefaultPasswordPolicy : PasswordPolicy
            """.trimIndent(),
        )

        assertEquals(2, findings.size)
        assertTrue(findings.all { it.message.startsWith("ADR-001 rule 69:") })
        assertTrue(findings.first().message.contains("`FooRepositoryImpl`"))
        assertEquals(1, findings.first().entity.location.source.line)
    }

    @Test
    fun `passes Impl and backend names, and a library's Default type`() {
        val findings = rule.lint(
            """
            internal class FooRepositoryImpl @Inject constructor() : FooRepository

            internal class RoomFooLocalDataSource @Inject constructor() : FooLocalDataSource

            internal class AudioNetworkDataSource(
                private val upstream: DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory(),
            )

            internal val DefaultTypography = Typography()

            class Defaults
            """.trimIndent(),
        )

        assertEquals(emptyList<Any>(), findings)
    }
}
