package com.eduardoflores.rolabox.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtClassOrObject

/**
 * ADR-001 rule 69: no class or object that Rolabox declares is named `Default…`. "Default" suggests a
 * fallback among several implementations, and Rolabox has one: the class that implements an
 * interface is `<Interface>Impl`, unless its name says which backend or role it is.
 *
 * Only declarations are reported. A library's `Default…` type, such as Media3's
 * `DefaultHttpDataSource`, is only referenced, so it passes. Values and functions named `Default…`,
 * such as the design system's `DefaultTypography`, aren't classes and aren't checked.
 */
class DefaultPrefixedClass(config: Config) :
    Rule(config, "The only implementation of an interface is named <Interface>Impl, not Default<Interface>.") {

    override fun visitClassOrObject(classOrObject: KtClassOrObject) {
        super.visitClassOrObject(classOrObject)
        val name = classOrObject.name ?: return
        if (!DEFAULT_PREFIX.matches(name)) return

        report(
            Finding(
                Entity.atName(classOrObject),
                "ADR-001 rule 69: `$name` is named Default…. Name it `${name.removePrefix("Default")}Impl`, or " +
                    "after the backend or role it implements.",
            ),
        )
    }

    private companion object {
        val DEFAULT_PREFIX = Regex("^Default[A-Z].*")
    }
}
