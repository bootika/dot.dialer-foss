package dev.goodwy.rphone.view.screen

import android.app.Application
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.ContactsViewModel
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.modal.repository.ContactEditPersistenceAuditTest
import dev.goodwy.rphone.modal.repository.ContactsRepository
import dev.goodwy.rphone.view.theme.DotDialerTheme
import java.lang.reflect.Proxy
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-mdpi")
class ContactEditPhoneRowsTest {
    @Suppress("DEPRECATION")
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun closeEditor() {
        try { rule.activityRule.scenario.close() } finally { stopKoin() }
    }

    @Test fun portraitRetainsExtensionOnSecondRow() = exerciseRows()

    @Test @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun landscapeRetainsExtensionOnSecondRow() = exerciseRows()

    private fun exerciseRows() {
        val app = RuntimeEnvironment.getApplication()
        val preferences = PreferenceManager(app, featureAllowed = { true })
        val repository = ContactsRepository(app, ContactEditPersistenceAuditTest.MemoryPrivateDao())
        startKoin { modules(module {
            single { preferences }
            single { ContactsViewModel(app, repository, preferences) }
        }) }
        val navigator = Proxy.newProxyInstance(DestinationsNavigator::class.java.classLoader,
            arrayOf(DestinationsNavigator::class.java)) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "Test navigation"
                else -> error("Editing a row must not navigate")
            }
        } as DestinationsNavigator
        val visual = object : ContextWrapper(rule.activity) {
            override fun getDisplay(): Display = rule.activity.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)
        }
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            CompositionLocalProvider(LocalContext provides visual) {
                DotDialerTheme { ContactEditScreen(initialPhone = "123", navigator = navigator) }
            }
        }
        val add = visual.getString(R.string.add_phone)
        val phone = hasSetTextAction() and hasText(visual.getString(R.string.mobile))
        val extension = hasSetTextAction() and hasText(visual.getString(R.string.phone_extension))
        val remove = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and hasAnySibling(phone) and
            SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Text)
        fun scrollToRows() = rule.onNodeWithTag("contactEditFields").performScrollToNode(hasText(add))
        rule.waitUntil(10000) { rule.onAllNodesWithTag("contactEditFields").fetchSemanticsNodes().isNotEmpty() }
        scrollToRows()
        rule.onNode(extension).performTextInput("101")
        scrollToRows()
        rule.onNodeWithText(add).performSemanticsAction(SemanticsActions.OnClick) { check(it()) }
        rule.onAllNodes(phone).assertCountEquals(2).onLast().performTextInput("456")
        rule.onAllNodes(extension).onLast().performTextInput("202")
        rule.onAllNodes(remove).assertCountEquals(2).onFirst().performSemanticsAction(SemanticsActions.OnClick) { check(it()) }
        restoration.emulateSavedInstanceStateRestore()
        scrollToRows()
        rule.onNode(phone).assertTextContains("456")
        rule.onNode(extension).assertTextContains("202")
        rule.onAllNodes(remove).assertCountEquals(0)
    }
}
