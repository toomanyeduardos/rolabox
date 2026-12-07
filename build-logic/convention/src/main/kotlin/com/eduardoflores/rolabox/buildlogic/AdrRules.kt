package com.eduardoflores.rolabox.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** The most ADRs `docs/adr/` may hold. Raising it is a revision of ADR-000. */
internal const val ADR_CAP = 12

/** The heading in `docs/adr/README.md` after which former ADR numbers are listed, and not checked. */
internal const val FORMER_ADRS_HEADING = "## Former ADRs"

/** An ADR file: its number, its file name and its text. */
internal data class AdrFile(val number: String, val fileName: String, val text: String)

/** A file of the repository that may cite ADR rules. */
internal data class SourceFile(val path: String, val text: String)

private val ADR_FILE_NAME = Regex("""^(\d{3})-.+\.md$""")
private val STATUS_LINE = Regex("""^- \*\*Status:\*\*\s*(.+?)\s*$""", RegexOption.MULTILINE)
private val INDEX_ROW = Regex("""^\|\s*\[(\d{3})]\(([^)]+)\)\s*\|[^|]*\|\s*([^|]+?)\s*\|\s*$""", RegexOption.MULTILINE)
private val RULE_LINE = Regex("""^(\d+)\. (`\[|\(Removed)""")

/** A line break with the next line's comment marker (`//`, `*` or `#`), as when a comment wraps. */
private const val LINE_BREAK_PATTERN = """[ \t]*\r?\n\s*(?:(?://|\*|#)[ \t]*)?"""
private val LINE_BREAK = Regex(LINE_BREAK_PATTERN)

/** What may stand between the words of a citation: a space, or a wrapped line. */
private const val GAP = "(?: |$LINE_BREAK_PATTERN)"
private val CITATION = Regex(
    """ADR-(\d{3})(?:]\([^)]*\))?(?:'s)?,?$GAP(?:its )?[Rr]ules?$GAP(\d+(?:(?:, | and | or | to )\d+)*)""",
)
private val CITED_PART = Regex("""(\d+)(?: to (\d+))?""")

/** The rules of an ADR by number, each `true` when it is in force and `false` when it was removed. */
internal fun adrRules(text: String): Map<Int, Boolean> {
    val section = text.substringAfter("\n## Rules", missingDelimiterValue = "").substringBefore("\n## ")
    return section.lineSequence().mapNotNull { RULE_LINE.find(it) }
        .associate { it.groupValues[1].toInt() to (it.groupValues[2] != "(Removed") }
}

/** The rule numbers a citation's list names: `5`, `5 and 6`, `5, 6 or 8`, `5 to 8`. */
internal fun citedRules(list: String): List<Int> = CITED_PART.findAll(list).flatMap { part ->
    val first = part.groupValues[1].toInt()
    val last = part.groupValues[2].toIntOrNull() ?: first
    (first..last).asSequence()
}.toList()

/**
 * What breaks ADR-000 rules 3, 7 and 8: an ADR missing from the README's index or listed with another
 * status, more ADRs than the cap, and a cited rule that doesn't exist or was removed. [readme] is
 * `docs/adr/README.md`; [sources] are the files that may cite rules, the README among them.
 */
internal fun adrViolations(
    adrs: List<AdrFile>,
    readme: String,
    sources: List<SourceFile>,
    cap: Int = ADR_CAP,
): List<String> = buildList {
    if (adrs.size > cap) {
        add("ADR-000 rule 7: docs/adr/ holds ${adrs.size} ADRs, more than the cap of $cap.")
    }
    val index = INDEX_ROW.findAll(readme.substringBefore(FORMER_ADRS_HEADING))
        .associate { it.groupValues[1] to (it.groupValues[2] to it.groupValues[3]) }
    adrs.forEach { adr ->
        val status = STATUS_LINE.find(adr.text)?.groupValues?.get(1)
        val listed = index[adr.number]
        when {
            status == null -> add("${adr.fileName}: ADR-000 rule 3: it has no **Status:** line.")
            listed == null -> add("README.md: ADR-000 rule 3: ADR-${adr.number} isn't listed in the index.")
            listed.first != adr.fileName ->
                add("README.md: ADR-000 rule 3: ADR-${adr.number} links to ${listed.first}, not ${adr.fileName}.")
            listed.second != status ->
                add("README.md: ADR-000 rule 3: ADR-${adr.number} is listed as ${listed.second}, but is $status.")
        }
    }
    (index.keys - adrs.map { it.number }.toSet()).sorted().forEach {
        add("README.md: ADR-000 rule 3: the index lists ADR-$it, which has no file.")
    }

    val rules = adrs.associate { it.number to adrRules(it.text) }
    sources.forEach { source ->
        val text = if (source.path.endsWith("docs/adr/README.md")) {
            source.text.substringBefore(FORMER_ADRS_HEADING)
        } else {
            source.text
        }
        CITATION.findAll(text).forEach { match ->
            val number = match.groupValues[1]
            val line = text.substring(0, match.range.first).count { it == '\n' } + 1
            val where = "${source.path}:$line: ADR-000 rule 8: ${match.value.replace(LINE_BREAK, " ")}"
            val inForce = rules[number]
            if (inForce == null) {
                add("$where: there is no ADR-$number.")
            } else {
                citedRules(match.groupValues[2]).forEach { rule ->
                    when (inForce[rule]) {
                        null -> add("$where: ADR-$number has no rule $rule.")
                        false -> add("$where: ADR-$number rule $rule was removed.")
                        true -> Unit
                    }
                }
            }
        }
    }
}

/** The ADR files among [files]: `NNN-<title>.md`, which leaves out the README and the template. */
internal fun adrFiles(files: Iterable<java.io.File>): List<AdrFile> = files
    .mapNotNull { file -> ADR_FILE_NAME.find(file.name)?.let { AdrFile(it.groupValues[1], file.name, file.readText()) } }
    .sortedBy { it.number }

/** Checks ADR-000's enforced rules: the README's index, the cap, and that every cited rule exists. */
internal abstract class CheckAdrsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val adrDirectory: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val root: DirectoryProperty

    @TaskAction
    fun check() {
        val rootDir = root.get().asFile
        val adrFolder = rootDir.resolve("docs/adr")
        val violations = adrViolations(
            adrs = adrFiles(adrDirectory.files),
            readme = adrFolder.resolve("README.md").readText(),
            sources = sources.files.sorted().map { SourceFile(it.relativeTo(rootDir).path, it.readText()) },
        )
        if (violations.isNotEmpty()) {
            throw GradleException("ADR rules violated:\n" + violations.joinToString("\n") { "  - $it" })
        }
    }
}
