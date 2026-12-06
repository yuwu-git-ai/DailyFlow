package com.example.util

import java.math.BigDecimal

data class ParsedAmountTerm(
    val amountCents: Long,
    val itemNote: String = ""
)

data class ParsedAmountExpression(
    val isValid: Boolean,
    val totalCents: Long = 0L,
    val splitAmountsCents: List<Long> = emptyList(),
    val splitItems: List<ParsedAmountTerm> = emptyList(),
    val isMultiAddSplit: Boolean = false,
    val normalizedExpression: String = "",
    val errorMessage: String? = null
)

/**
 * Evaluates arithmetic amount expressions such as "10+20(午餐)+30.5" or "50-12.5" into exact cents (分).
 * Supports per-term parenthesized notes in both half-width (...) and full-width （...）.
 * When an expression consists strictly of multiple additions, it preserves individual terms and their
 * notes in [splitItems] so callers can save them as independent records.
 */
object AmountExpressionParser {

    fun parse(rawInput: String): ParsedAmountExpression {
        val normalized = normalizeOperatorsOutsideParens(rawInput.trim())
        if (normalized.isEmpty()) {
            return ParsedAmountExpression(
                isValid = false,
                errorMessage = "请输入金额"
            )
        }

        // Tokenize into raw term strings and top-level operators (+ / -) outside parentheses
        val rawTerms = mutableListOf<String>()
        val operators = mutableListOf<Char>()
        val currentToken = StringBuilder()
        var parenDepth = 0

        for (ch in normalized) {
            when {
                ch == '(' -> {
                    parenDepth++
                    if (parenDepth > 1) {
                        return ParsedAmountExpression(
                            isValid = false,
                            normalizedExpression = normalized,
                            errorMessage = "备注括号暂不支持多层嵌套"
                        )
                    }
                    currentToken.append(ch)
                }
                ch == ')' -> {
                    parenDepth--
                    if (parenDepth < 0) {
                        return ParsedAmountExpression(
                            isValid = false,
                            normalizedExpression = normalized,
                            errorMessage = "括号不匹配，请检查多出的 )"
                        )
                    }
                    currentToken.append(ch)
                }
                (ch == '+' || ch == '-') && parenDepth == 0 -> {
                    val tokenStr = currentToken.toString().trim()
                    if (tokenStr.isEmpty()) {
                        return ParsedAmountExpression(
                            isValid = false,
                            normalizedExpression = normalized,
                            errorMessage = if (rawTerms.isEmpty()) "算式不能以 + 或 - 开头" else "运算符不能连续输入"
                        )
                    }
                    rawTerms.add(tokenStr)
                    operators.add(ch)
                    currentToken.clear()
                }
                else -> currentToken.append(ch)
            }
        }

        if (parenDepth != 0) {
            return ParsedAmountExpression(
                isValid = false,
                normalizedExpression = normalized,
                errorMessage = "备注括号未闭合，请补全 )"
            )
        }

        val lastToken = currentToken.toString().trim()
        if (lastToken.isEmpty()) {
            return ParsedAmountExpression(
                isValid = false,
                normalizedExpression = normalized,
                errorMessage = "算式结尾缺少数字"
            )
        }
        rawTerms.add(lastToken)

        val parsedTerms = mutableListOf<ParsedAmountTerm>()
        for (rawTerm in rawTerms) {
            val parsedTerm = parseSingleTerm(rawTerm)
                ?: return ParsedAmountExpression(
                    isValid = false,
                    normalizedExpression = normalized,
                    errorMessage = "金额格式有误，示例：10+20(午餐)+30.5"
                )
            parsedTerms.add(parsedTerm)
        }

        var runningTotal = parsedTerms[0].amountCents
        var hasMinus = false
        for (i in operators.indices) {
            val op = operators[i]
            val next = parsedTerms[i + 1].amountCents
            if (op == '+') {
                runningTotal += next
            } else {
                hasMinus = true
                runningTotal -= next
            }
        }

        if (runningTotal <= 0L) {
            return ParsedAmountExpression(
                isValid = false,
                totalCents = runningTotal,
                normalizedExpression = normalized,
                errorMessage = "计算后的金额必须大于 0"
            )
        }

        val isMultiAddSplit = !hasMinus && parsedTerms.size > 1
        val finalSplitItems = if (isMultiAddSplit) {
            parsedTerms
        } else if (parsedTerms.size == 1) {
            listOf(ParsedAmountTerm(runningTotal, parsedTerms[0].itemNote))
        } else {
            val mergedNote = parsedTerms.mapNotNull { it.itemNote.takeIf(String::isNotBlank) }
                .joinToString(" · ")
            listOf(ParsedAmountTerm(runningTotal, mergedNote))
        }

        return ParsedAmountExpression(
            isValid = true,
            totalCents = runningTotal,
            splitAmountsCents = finalSplitItems.map { it.amountCents },
            splitItems = finalSplitItems,
            isMultiAddSplit = isMultiAddSplit,
            normalizedExpression = normalized
        )
    }

    private fun normalizeOperatorsOutsideParens(input: String): String {
        val sb = StringBuilder(input.length)
        var depth = 0
        for (ch in input) {
            val mapped = when (ch) {
                '（' -> '('
                '）' -> ')'
                else -> ch
            }
            if (mapped == '(') {
                depth++
                sb.append('(')
                continue
            }
            if (mapped == ')') {
                depth = (depth - 1).coerceAtLeast(0)
                sb.append(')')
                continue
            }
            if (depth == 0) {
                when (mapped) {
                    ' ', ',', '¥', '￥' -> Unit // Ignore spaces & currency symbols outside parens
                    '＋' -> sb.append('+')
                    '－' -> sb.append('-')
                    '。' -> sb.append('.')
                    else -> sb.append(mapped)
                }
            } else {
                sb.append(mapped)
            }
        }
        return sb.toString()
    }

    private fun parseSingleTerm(rawTerm: String): ParsedAmountTerm? {
        val openIdx = rawTerm.indexOf('(')
        if (openIdx < 0) {
            val cents = parsePositiveCents(rawTerm) ?: return null
            return ParsedAmountTerm(amountCents = cents, itemNote = "")
        }

        val closeIdx = rawTerm.lastIndexOf(')')
        if (openIdx == 0 || closeIdx != rawTerm.length - 1 || closeIdx <= openIdx) {
            return null
        }

        val numPart = rawTerm.substring(0, openIdx).trim()
        val notePart = rawTerm.substring(openIdx + 1, closeIdx).trim()
        val cents = parsePositiveCents(numPart) ?: return null
        return ParsedAmountTerm(amountCents = cents, itemNote = notePart)
    }

    private fun parsePositiveCents(token: String): Long? {
        if (token.isEmpty()) return null
        if (token.any { it !in '0'..'9' && it != '.' }) return null
        if (token.count { it == '.' } > 1) return null
        if (token == ".") return null
        val parts = token.split('.')
        if (parts.size == 2 && parts[1].length > 2) return null
        return try {
            val bd = BigDecimal(token)
            if (bd <= BigDecimal.ZERO) return null
            bd.multiply(BigDecimal(100)).longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}
