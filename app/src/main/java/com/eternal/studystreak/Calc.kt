package com.eternal.studystreak

import kotlin.math.*

/**
 * Works out arithmetic on the phone, so numbers in an AI answer are calculated rather than guessed.
 * Handles + - * / ^, brackets, sqrt cbrt sin cos tan (degrees) asin acos atan log ln exp abs, pi and e.
 */
object Calc {
    fun eval(expr: String): Double? = try {
        val p = Parser(expr.lowercase().replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "").take(200))
        val v = p.sum()
        if (p.done() && v.isFinite()) v else null
    } catch (e: Exception) {
        null
    }

    fun format(v: Double): String = when {
        v == 0.0 -> "0"
        abs(v) >= 1e9 || abs(v) < 1e-4 -> "%.4e".format(java.util.Locale.US, v)
        else -> java.math.BigDecimal(v).round(java.math.MathContext(6)).stripTrailingZeros().toPlainString()
    }

    private class Parser(val s: String) {
        var i = 0
        fun done() = i == s.length
        private fun eat(c: Char): Boolean = if (i < s.length && s[i] == c) { i++; true } else false

        fun sum(): Double {
            var v = product()
            while (true) v = when {
                eat('+') -> v + product()
                eat('-') -> v - product()
                else -> return v
            }
        }

        private fun product(): Double {
            var v = signed()
            while (true) v = when {
                eat('*') -> v * signed()
                eat('/') -> v / signed()
                // 2pi and 3(4+1) mean multiplication
                i < s.length && (s[i] == '(' || s[i].isLetter()) -> v * signed()
                else -> return v
            }
        }

        // the minus sign binds looser than a power, as in school: -2^2 is -4
        private fun signed(): Double = if (eat('-')) -signed() else if (eat('+')) signed() else power()

        private fun power(): Double {
            val base = atom()
            return if (eat('^')) base.pow(signed()) else base
        }

        private fun atom(): Double {
            if (eat('(')) return sum().also { require(eat(')')) }
            if (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                // scientific notation such as 3e8 or 1.6e-19
                if (i + 1 < s.length && s[i] == 'e' && (s[i + 1].isDigit() || (s[i + 1] == '-' && i + 2 < s.length))) {
                    i += 2
                    while (i < s.length && s[i].isDigit()) i++
                }
                return s.substring(start, i).toDouble()
            }
            val start = i
            while (i < s.length && s[i].isLetter()) i++
            val name = s.substring(start, i)
            if (name == "pi") return PI
            if (name == "e") return E
            require(eat('('))
            val x = sum()
            require(eat(')'))
            val rad = Math.toRadians(x)
            return when (name) {
                "sqrt" -> sqrt(x)
                "cbrt" -> Math.cbrt(x)
                "sin" -> sin(rad)
                "cos" -> cos(rad)
                "tan" -> tan(rad)
                "asin" -> Math.toDegrees(asin(x))
                "acos" -> Math.toDegrees(acos(x))
                "atan" -> Math.toDegrees(atan(x))
                "log" -> log10(x)
                "ln" -> ln(x)
                "exp" -> exp(x)
                "abs" -> abs(x)
                else -> throw IllegalArgumentException(name)
            }
        }
    }
}
