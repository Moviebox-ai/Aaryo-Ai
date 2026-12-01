package com.example.device

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.E
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure Kotlin recursive-descent mathematical expression evaluator supporting
 * +, -, *, /, ^, %, parentheses, unary minus, and scientific functions (sqrt, sin, cos, tan, log, ln, pi, e).
 */
object ExpressionEvaluator {

    fun evaluate(expression: String): Result<String> {
        val sanitized = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .trim()
        if (sanitized.isEmpty()) return Result.failure(IllegalArgumentException("Enter an expression"))

        return runCatching {
            val parser = Parser(sanitized)
            val value = parser.parseExpression()
            parser.expectEnd()
            if (value.isNaN() || value.isInfinite()) {
                throw ArithmeticException("Undefined result")
            }
            formatNumber(value)
        }
    }

    private fun formatNumber(value: Double): String {
        val longVal = value.toLong()
        return if (value == longVal.toDouble() && kotlin.math.abs(value) < 1e14) {
            longVal.toString()
        } else {
            "%.8f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun expectEnd() {
            skipWhitespace()
            if (pos < input.length) {
                throw IllegalArgumentException("Unexpected character '${input[pos]}'")
            }
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                skipWhitespace()
                x = when {
                    eat('+') -> x + parseTerm()
                    eat('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                skipWhitespace()
                x = when {
                    eat('*') -> x * parsePower()
                    eat('/') -> {
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x / divisor
                    }
                    eat('%') -> {
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Modulo by zero")
                        x % divisor
                    }
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipWhitespace()
            return if (eat('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            return when {
                eat('+') -> parseUnary()
                eat('-') -> -parseUnary()
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (eat('(')) {
                val x = parseExpression()
                if (!eat(')')) throw IllegalArgumentException("Missing closing parenthesis")
                return x
            }

            val start = pos
            if (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                return input.substring(start, pos).toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number")
            }

            if (pos < input.length && input[pos].isLetter()) {
                while (pos < input.length && input[pos].isLetter()) pos++
                val name = input.substring(start, pos).lowercase()
                return when (name) {
                    "pi" -> PI
                    "e" -> E
                    "sqrt" -> {
                        val arg = parseFunctionArg()
                        if (arg < 0.0) throw ArithmeticException("Square root of negative number")
                        sqrt(arg)
                    }
                    "sin" -> sin(Math.toRadians(parseFunctionArg()))
                    "cos" -> cos(Math.toRadians(parseFunctionArg()))
                    "tan" -> tan(Math.toRadians(parseFunctionArg()))
                    "log" -> {
                        val arg = parseFunctionArg()
                        if (arg <= 0.0) throw ArithmeticException("Logarithm domain error")
                        log10(arg)
                    }
                    "ln" -> {
                        val arg = parseFunctionArg()
                        if (arg <= 0.0) throw ArithmeticException("Natural log domain error")
                        ln(arg)
                    }
                    else -> throw IllegalArgumentException("Unknown function '$name'")
                }
            }

            throw IllegalArgumentException("Invalid syntax near position $pos")
        }

        private fun parseFunctionArg(): Double {
            skipWhitespace()
            return if (eat('(')) {
                val value = parseExpression()
                if (!eat(')')) throw IllegalArgumentException("Missing ')'")
                value
            } else {
                parseUnary()
            }
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun eat(ch: Char): Boolean {
            skipWhitespace()
            if (pos < input.length && input[pos] == ch) {
                pos++
                return true
            }
            return false
        }
    }
}
