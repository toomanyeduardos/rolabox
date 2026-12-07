package com.eduardoflores.rolabox.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-000 rules 3, 7 and 8, as `checkAdrs` checks them. The citations are built from [ADR] so that
 * this file, which `checkAdrs` also reads, cites no rule itself.
 */
class AdrRulesTest {
    private fun adr(number: String, status: String = "Accepted", rules: String = RULES) = AdrFile(
        number = number,
        fileName = "$number-area.md",
        text = "# ADR-$number: Area\n\n- **Status:** $status\n- **Date:** 2026-12-06\n\n## Context\n\n" +
            "1. `[convention]` Not a rule: outside Rules.\n\n## Rules\n\n$rules\n**Conformance.** None.\n",
    )

    private fun readme(vararg rows: Pair<String, String>) = buildString {
        appendLine("| ADR | Area | Status |")
        appendLine("| --- | --- | --- |")
        rows.forEach { (number, status) -> appendLine("| [$number]($number-area.md) | Area | $status |") }
        appendLine()
        appendLine(FORMER_ADRS_HEADING)
        appendLine("| 031 | Podcasts | ${ADR}031 rule 12 |")
    }

    private fun cite(text: String) = SourceFile("Code.kt", text)

    @Test
    fun `the rules are read from the Rules section, removed ones included`() {
        val rules = adrRules(adr("001").text)
        assertEquals(mapOf(1 to true, 2 to false, 3 to true), rules)
    }

    @Test
    fun `a cited list names every rule in it`() {
        assertEquals(listOf(5), citedRules("5"))
        assertEquals(listOf(5, 6), citedRules("5 and 6"))
        assertEquals(listOf(5, 6, 8), citedRules("5, 6 or 8"))
        assertEquals(listOf(5, 6, 7, 8), citedRules("5 to 8"))
    }

    @Test
    fun `a listed ADR whose rules are cited as they are passes`() {
        val sources = listOf(
            cite("// ${ADR}001 rule 1: a check's message. ${ADR}001, rule 3. ${ADR}001's rules 1 and 3."),
            cite("[${ADR}001](docs/adr/001-area.md) rule 3"),
        )
        assertEquals(emptyList<String>(), adrViolations(listOf(adr("001")), readme("001" to "Accepted"), sources))
    }

    @Test
    fun `an ADR missing from the index fails rule 3`() {
        val violations = adrViolations(listOf(adr("001"), adr("002")), readme("001" to "Accepted"), emptyList())
        assertEquals(listOf("README.md: ${ADR}000 rule 3: ${ADR}002 isn't listed in the index."), violations)
    }

    @Test
    fun `an ADR listed with another status fails rule 3`() {
        val violations = adrViolations(listOf(adr("001", status = "Deprecated")), readme("001" to "Accepted"), emptyList())
        assertTrue(violations.single().contains("is listed as Accepted, but is Deprecated"))
    }

    @Test
    fun `a listed ADR with no file fails rule 3`() {
        val violations = adrViolations(listOf(adr("001")), readme("001" to "Accepted", "002" to "Accepted"), emptyList())
        assertEquals(listOf("README.md: ${ADR}000 rule 3: the index lists ${ADR}002, which has no file."), violations)
    }

    @Test
    fun `more ADRs than the cap fails rule 7`() {
        val adrs = listOf(adr("001"), adr("002"))
        val violations = adrViolations(adrs, readme("001" to "Accepted", "002" to "Accepted"), emptyList(), cap = 1)
        assertEquals(listOf("${ADR}000 rule 7: docs/adr/ holds 2 ADRs, more than the cap of 1."), violations)
    }

    @Test
    fun `a rule that doesn't exist, a removed rule and a missing ADR fail rule 8`() {
        val sources = listOf(cite("${ADR}001 rule 9\n${ADR}001 rules 1 to 3\n${ADR}007 rule 1"))
        val violations = adrViolations(listOf(adr("001")), readme("001" to "Accepted"), sources)
        assertEquals(
            listOf(
                "Code.kt:1: ${ADR}000 rule 8: ${ADR}001 rule 9: ${ADR}001 has no rule 9.",
                "Code.kt:2: ${ADR}000 rule 8: ${ADR}001 rules 1 to 3: ${ADR}001 rule 2 was removed.",
                "Code.kt:3: ${ADR}000 rule 8: ${ADR}007 rule 1: there is no ${ADR}007.",
            ),
            violations,
        )
    }

    @Test
    fun `a citation that wraps onto the next comment line is checked where it starts`() {
        val sources = listOf(
            cite("/**\n * A reason (${ADR}001,\n * rule 9), wrapped.\n */\n// Another (${ADR}001\n// rule 3).\n"),
            SourceFile("ci.yml", "# A step (${ADR}001\n#   rule 9).\n"),
        )
        val violations = adrViolations(listOf(adr("001")), readme("001" to "Accepted"), sources)
        assertEquals(
            listOf(
                "Code.kt:2: ${ADR}000 rule 8: ${ADR}001, rule 9: ${ADR}001 has no rule 9.",
                "ci.yml:1: ${ADR}000 rule 8: ${ADR}001 rule 9: ${ADR}001 has no rule 9.",
            ),
            violations,
        )
    }

    @Test
    fun `the README's former ADRs aren't checked, its index is`() {
        val readme = readme("001" to "Accepted") + "\n"
        val sources = listOf(SourceFile("docs/adr/README.md", "${ADR}001 rule 9\n$FORMER_ADRS_HEADING\n${ADR}031 rule 12"))
        val violations = adrViolations(listOf(adr("001")), readme, sources)
        assertEquals(listOf("docs/adr/README.md:1: ${ADR}000 rule 8: ${ADR}001 rule 9: ${ADR}001 has no rule 9."), violations)
    }

    private companion object {
        const val ADR = "ADR-"
        val RULES = """
            1. `[enforced]` The first rule.
            2. (Removed 2026-12-06: the second rule no longer holds.)
            3. `[convention]` The third rule, which
               wraps onto a second line.
        """.trimIndent() + "\n"
    }
}
