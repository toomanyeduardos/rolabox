import com.eduardoflores.rolabox.buildlogic.CheckAdrsTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register

/**
 * Applied to the root project: registers `checkAdrs`, which `check` runs. It reads the ADRs and every
 * text file of the repository that may cite one of their rules.
 */
class RolaboxAdrsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val root = target.layout.projectDirectory
        val checkAdrs = target.tasks.register<CheckAdrsTask>("checkAdrs") {
            group = "verification"
            description = "Checks the ADR index, the ADR cap and that every cited ADR rule exists (ADR-000)."
            this.root.set(root)
            adrDirectory.from(target.fileTree(root.dir("docs/adr")) { include("*.md") })
            sources.from(
                target.fileTree(root) {
                    include(CITING_FILES)
                    // .claude/worktrees holds whole copies of the repository, checked in their own.
                    exclude("**/build/**", "**/.gradle/**", "**/node_modules/**", ".git/**", ".claude/worktrees/**")
                },
            )
        }
        target.tasks.matching { it.name == "check" }.configureEach { dependsOn(checkAdrs) }
    }

    private companion object {
        val CITING_FILES = listOf(
            "**/*.kt", "**/*.kts", "**/*.md", "**/*.yml", "**/*.yaml", "**/*.xml", "**/*.rules", "**/*.mjs",
            "**/*.keep", "**/*.pro", "**/*.toml", "**/*.properties", "**/*.sh", "**/*.html",
        )
    }
}
