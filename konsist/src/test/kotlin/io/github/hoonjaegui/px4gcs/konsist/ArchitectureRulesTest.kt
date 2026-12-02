package io.github.hoonjaegui.px4gcs.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/**
 * docs/decisions/0001의 규칙.
 * - 컴파일러로 막을 수 없는 규칙: 예) Repository interface는 :core:domain에 있어서 feature가 import할 수 있지만,
 *   ViewModel이 직접 받으면 안 된다. 이런 건 이 테스트만 지킨다.
 * - 컴파일러도 막는 규칙(feature → data, MAVSDK, domain·model의 Android): 모듈 의존성이 지금은 막지만,
 *   build 파일에 의존성 한 줄이 추가되면 그 방어가 사라진다. 그때를 위한 이중 방어다.
 */
class ArchitectureRulesTest {

    private val project = Konsist.scopeFromProject()
    private val productionFiles = project.files.filterNot { it.path.contains("/src/test/") || it.path.contains("/build-logic/") }

    @Test
    fun `view models depend only on use cases`() {
        project.classes()
            .withNameEndingWith("ViewModel")
            .assertTrue { viewModel ->
                viewModel.primaryConstructor?.parameters.orEmpty().all { it.type.name.endsWith("UseCase") }
            }
    }

    @Test
    fun `use cases live in domain and expose a single operator invoke`() {
        project.classes()
            .withNameEndingWith("UseCase")
            .assertTrue { useCase ->
                useCase.resideInPackage("..core.domain..") &&
                    useCase.functions().count { it.name == "invoke" && it.hasOperatorModifier } == 1
            }
    }

    @Test
    fun `repository interfaces live in domain`() {
        project.interfaces()
            .withNameEndingWith("Repository")
            .assertTrue { it.resideInPackage("..core.domain..") }
    }

    @Test
    fun `features do not import the data layer`() {
        productionFiles
            .filter { it.path.contains("/feature/") }
            .assertFalse { file -> file.imports.any { it.name.startsWith("$ROOT.core.data") } }
    }

    @Test
    fun `a feature does not import another feature's impl`() {
        productionFiles
            .filter { it.path.contains("/feature/") }
            .assertFalse { file ->
                val ownFeature = file.path.substringAfter("/feature/").substringBefore("/")
                file.imports.any { import ->
                    import.name.startsWith("$ROOT.feature.") &&
                        import.name.contains(".impl") &&
                        !import.name.startsWith("$ROOT.feature.$ownFeature.")
                }
            }
    }

    @Test
    fun `only core data drone knows MAVSDK`() {
        productionFiles
            .filterNot { it.path.contains("/core/data/drone/") }
            .assertFalse { file -> file.imports.any { it.name.startsWith("io.mavsdk") } }
    }

    @Test
    fun `domain and model are pure kotlin`() {
        productionFiles
            .filter { it.path.contains("/core/domain/") || it.path.contains("/core/model/") }
            .assertFalse { file -> file.imports.any { it.name.startsWith("android") } }
    }

    @Test
    fun `only AndroidClock reads the Android system clock`() {
        // 시간은 Clock으로 주입받는다 → 테스트에서 TestClock으로 바꿀 수 있다.
        productionFiles
            .filterNot { it.path.endsWith("/app/src/main/java/io/github/hoonjaegui/px4gcs/di/AppModule.kt") }
            .assertFalse { file -> file.imports.any { it.name == "android.os.SystemClock" } }
    }

    @Test
    fun `dispatchers are injected, not used directly`() {
        // Dispatchers.IO 등은 @Dispatcher로 주입받는다 → 테스트에서 TestDispatcher로 바꿀 수 있다.
        val allowed = listOf(
            "/core/common/src/main/kotlin/io/github/hoonjaegui/px4gcs/core/common/di/DispatchersModule.kt", // 제공하는 곳
            "/core/testing/src/main/kotlin/io/github/hoonjaegui/px4gcs/core/testing/MainDispatcherRule.kt", // 테스트용 Main 교체
        )
        productionFiles
            .filterNot { file -> allowed.any { file.path.endsWith(it) } }
            .assertFalse { file -> file.imports.any { it.name == "kotlinx.coroutines.Dispatchers" } }
    }

    private companion object {
        const val ROOT = "io.github.hoonjaegui.px4gcs"
    }
}
