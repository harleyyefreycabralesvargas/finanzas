package com.arley.finanzas.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Muestra "1234567" como "1.234.567" SIN cambiar el texto real (solo dígitos).
 * El cursor se mapea entre ambos, así escribir o borrar en cualquier posición no lo hace saltar.
 */
object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        return TransformedText(AnnotatedString(Thousands.format(digits)), Thousands.mapping(digits.length))
    }
}

/** Lógica pura (probada en ThousandsTest). */
object Thousands {
    /** ¿Va un punto justo antes del dígito i (0-based) en un número de n dígitos? */
    private fun dotBefore(i: Int, n: Int) = i in 1 until n && (n - i) % 3 == 0

    fun format(digits: String): String {
        val n = digits.length
        val sb = StringBuilder()
        for (i in 0 until n) {
            if (dotBefore(i, n)) sb.append('.')
            sb.append(digits[i])
        }
        return sb.toString()
    }

    fun mapping(n: Int) = object : OffsetMapping {
        // Cursor en `o` (antes del dígito o): cuenta los puntos que quedan a su izquierda.
        override fun originalToTransformed(offset: Int): Int {
            val o = offset.coerceIn(0, n)
            var dots = 0
            for (i in 1 until o) if (dotBefore(i, n)) dots++
            if (o == n) dots = if (n > 0) (n - 1) / 3 else 0
            return o + dots
        }

        override fun transformedToOriginal(offset: Int): Int {
            var o = 0
            while (o < n && originalToTransformed(o + 1) <= offset) o++
            return o
        }
    }
}

/** Deja solo dígitos (máx. 12) y sin ceros a la izquierda. */
fun moneyDigits(input: String): String = input.filter { it.isDigit() }.take(12).trimStart('0')
