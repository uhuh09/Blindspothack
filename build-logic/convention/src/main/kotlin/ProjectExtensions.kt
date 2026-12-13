import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/**
 * Namespace derived from the module path, e.g. `:engine:safety` -> `<base>.engine.safety`.
 * The base comes from `grounding.namespace` in the root gradle.properties so the
 * placeholder product name lives in exactly one build setting.
 */
internal val Project.moduleNamespace: String
    get() {
        val base = providers.gradleProperty("grounding.namespace").orNull
            ?: error("grounding.namespace is missing from gradle.properties")
        val suffix = path.removePrefix(":").replace(':', '.').replace('-', '_')
        return if (suffix.isEmpty()) base else "$base.$suffix"
    }
