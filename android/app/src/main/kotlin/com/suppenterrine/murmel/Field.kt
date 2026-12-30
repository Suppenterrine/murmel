package com.suppenterrine.murmel

import android.text.InputType

fun isPasswordField(inputType: Int): Boolean {
    val variation = inputType and InputType.TYPE_MASK_VARIATION
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}

/**
 * Textfelder ja; Passwörter, Zahlen, Telefonnummern und Nicht-Felder nein.
 *
 * Filterfelder auch nicht: Der Niagara Launcher hält auf dem Homescreen ständig
 * ein unsichtbares aktiv. Der Knopf bliebe dort stehen, und Text ginge verloren.
 */
fun isDictatable(inputType: Int): Boolean =
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        inputType and InputType.TYPE_MASK_VARIATION != InputType.TYPE_TEXT_VARIATION_FILTER &&
        !isPasswordField(inputType)
