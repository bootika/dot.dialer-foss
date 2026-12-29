package dev.goodwy.rphone.view.screen

/** Keep draft ownership, analytics and Compose state at the call site. */
internal inline fun insertDialpadText(
    number: String,
    cursor: Int,
    text: String,
    applyEdit: (String, Int) -> Unit,
) {
    val at = cursor.coerceIn(0, number.length)
    applyEdit(number.substring(0, at) + text + number.substring(at), at + text.length)
}

internal inline fun eraseDialpadDigit(
    number: String,
    cursor: Int,
    applyEdit: (String, Int) -> Unit,
) {
    val at = cursor.coerceIn(0, number.length)
    if (at > 0) applyEdit(number.removeRange(at - 1, at), at - 1)
}
