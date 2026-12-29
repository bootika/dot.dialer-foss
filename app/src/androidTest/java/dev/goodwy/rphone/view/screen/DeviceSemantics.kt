package dev.goodwy.rphone.view.screen

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.*

internal fun find(node: SemanticsNode, predicate: (SemanticsNode) -> Boolean): SemanticsNode? =
    if (predicate(node)) node else node.children.firstNotNullOfOrNull { find(it, predicate) }
internal fun composeView(view: View): View? = when {
    view.javaClass.name.endsWith("AndroidComposeView") -> view
    view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { composeView(view.getChildAt(it)) }
    else -> null
}
internal fun root(view: View): SemanticsNode =
    (view.javaClass.methods.first { it.name.startsWith("getSemanticsOwner") }.invoke(view) as SemanticsOwner).rootSemanticsNode
