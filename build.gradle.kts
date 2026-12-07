plugins {
    base
    id("rolabox.adrs")
    id("rolabox.module.graph")
}

// ADR-free guard for the text styling rule: how text looks is defined once, in the design system's
// Type.kt, and screens pick a role by name. detekt can't match named arguments, so this scans the
// sources for the inline appearance parameters that used to be scattered around.
val checkTextStyling by tasks.registering {
    group = "verification"
    description = "Fails if text appearance is set inline anywhere but the design system's Type.kt"
    val sources = fileTree(layout.projectDirectory) {
        include("**/src/**/*.kt")
        // .claude/ holds Claude Code's worktrees: whole copies of the repository, which are checked in their own.
        exclude("**/build/**", "build-logic/**", ".claude/**", "common/designsystem/src/main/**/theme/Type.kt")
    }
    inputs.files(sources)
    val root = layout.projectDirectory.asFile
    doLast {
        val forbidden = Regex(
            """\b(fontSize|fontWeight|fontFamily|letterSpacing|lineHeight|textDecoration)\s*=|""" +
                """\b(TextStyle|SpanStyle|ParagraphStyle)\(|\.(sp|em)\b""",
        )
        val violations = sources.files.sorted().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (!line.trimStart().startsWith("//") && forbidden.containsMatchIn(line)) {
                    "${file.relativeTo(root)}:${index + 1}: ${line.trim()}"
                } else {
                    null
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Text appearance must come from a named style in common/designsystem's Type.kt " +
                    "(RolaboxType.styles). Found inline:\n" + violations.joinToString("\n"),
            )
        }
    }
}

// The unit tests of Rolabox's detekt rules. build-logic is an included build, so its tests
// only run when a task of this build asks for them.
val detektRulesTest = gradle.includedBuild("build-logic").task(":detekt-rules:test")

// The unit tests of the module rules, for the same reason.
val moduleRulesTest = gradle.includedBuild("build-logic").task(":convention:test")

tasks.register("unitTest") {
    group = "verification"
    description = "Runs the unit tests of build-logic: the detekt rules and the module rules."
    dependsOn(detektRulesTest, moduleRulesTest)
}

tasks.named("check") { dependsOn(checkTextStyling, detektRulesTest, moduleRulesTest) }
