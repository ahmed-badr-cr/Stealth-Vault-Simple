package com.stealth.vaultnotes

/**
 * Escapes a value for safe use inside a double-quoted HTML attribute.
 */
fun escapeHtmlAttribute(value: String): String = buildString(value.length) {
    value.forEach { character ->
        append(
            when (character) {
                '&' -> "&amp;"
                '"' -> "&quot;"
                '\'' -> "&#39;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                else -> character.toString()
            }
        )
    }
}

fun isEditorRtl(textDirection: String?): Boolean =
    !textDirection.equals("ltr", ignoreCase = true)

fun isImeOpen(imeBottomPx: Int, navBarBottomPx: Int): Boolean =
    imeBottomPx > navBarBottomPx && imeBottomPx > 0

fun shouldShowToolbarStartFade(scrollValue: Int): Boolean = scrollValue > 0

fun shouldShowToolbarEndFade(scrollValue: Int, maxScrollValue: Int): Boolean =
    maxScrollValue > 0 && scrollValue < maxScrollValue

fun editorPlaceholderText(isArabic: Boolean): String =
    if (isArabic) "ابدأ الكتابة..." else "Start writing..."
