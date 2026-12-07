package com.eduardoflores.rolabox.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtQualifiedExpression

/**
 * ADR-003 rule 44: App Check's token is never refreshed by itself, so it's fetched only when Firestore or Auth asks
 * for one, and nothing is sent in no-account mode (ADR-003 rule 6).
 *
 * The rule reports, by name, a call of `installAppCheckProviderFactory` whose second argument isn't the literal
 * `false` (the one-argument form refreshes whenever Firebase's data collection flag is on), and a call of
 * `setTokenAutoRefreshEnabled`, or an assignment of `isTokenAutoRefreshEnabled`, with anything but `false`. No other
 * function of those names is Rolabox's.
 */
class AppCheckAutoRefresh(config: Config) :
    Rule(config, "App Check is installed with automatic token refresh off.") {

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val arguments = expression.valueArguments.map { it.getArgumentExpression()?.text }
        when (expression.calleeExpression?.text) {
            INSTALL -> if (arguments.size != 2 || arguments[1] != FALSE) reportAt(expression)
            SET_REFRESH -> if (arguments.singleOrNull() != FALSE) reportAt(expression)
        }
    }

    override fun visitBinaryExpression(expression: KtBinaryExpression) {
        super.visitBinaryExpression(expression)
        if (expression.operationToken != KtTokens.EQ) return
        val target = expression.left.let { if (it is KtQualifiedExpression) it.selectorExpression else it }
        if (target?.text == REFRESH_PROPERTY && expression.right?.text != FALSE) reportAt(expression)
    }

    private fun reportAt(element: KtElement) {
        report(
            Finding(
                Entity.from(element),
                "ADR-003 rule 44: App Check's automatic token refresh is turned on. Install the provider with " +
                    "installAppCheckProviderFactory(factory, false), and never turn refresh on.",
            ),
        )
    }

    private companion object {
        const val INSTALL = "installAppCheckProviderFactory"
        const val SET_REFRESH = "setTokenAutoRefreshEnabled"
        const val REFRESH_PROPERTY = "isTokenAutoRefreshEnabled"
        const val FALSE = "false"
    }
}
