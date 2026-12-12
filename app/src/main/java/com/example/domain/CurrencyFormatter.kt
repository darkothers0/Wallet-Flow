package com.example.domain

import kotlin.math.abs
import kotlin.math.roundToLong

object CurrencyFormatter {

    fun formatInr(paise: Long, masked: Boolean = false, showPlus: Boolean = false): String {
        if (masked) return "₹•••••"
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()

        val sb = StringBuilder(20)
        if (isNegative) {
            sb.append("-₹")
        } else if (showPlus && paise > 0L) {
            sb.append("+₹")
        } else {
            sb.append('₹')
        }
        appendIndianInteger(sb, rupees)
        if (remPaise > 0) {
            sb.append('.')
            if (remPaise < 10) sb.append('0')
            sb.append(remPaise)
        }
        return sb.toString()
    }

    fun formatCompactInr(paise: Long, masked: Boolean = false): String {
        if (masked) return "₹•••"
        val isNegative = paise < 0L
        val rupees = abs(paise) / 100.0
        val sign = if (isNegative) "-" else ""
        return when {
            rupees >= 10_000_000.0 -> "${sign}₹${oneDecimal(rupees / 10_000_000.0)}Cr"
            rupees >= 100_000.0 -> "${sign}₹${oneDecimal(rupees / 100_000.0)}L"
            rupees >= 1_000.0 -> "${sign}₹${oneDecimal(rupees / 1_000.0)}K"
            else -> formatInr(paise, masked = false)
        }
    }

    private fun oneDecimal(value: Double): String {
        val tenths = (value * 10.0).roundToLong()
        return "${tenths / 10L}.${tenths % 10L}"
    }

    fun formatIndianInteger(value: Long): String {
        val sb = StringBuilder(16)
        appendIndianInteger(sb, value)
        return sb.toString()
    }

    private fun appendIndianInteger(sb: StringBuilder, value: Long) {
        val str = value.toString()
        val len = str.length
        if (len <= 3) {
            sb.append(str)
            return
        }
        val prefixLen = len - 3
        var pos = 0
        if (prefixLen % 2 == 1) {
            sb.append(str[0])
            sb.append(',')
            pos = 1
        }
        while (pos < prefixLen) {
            sb.append(str, pos, pos + 2)
            sb.append(',')
            pos += 2
        }
        sb.append(str, prefixLen, len)
    }

    fun rupeesInputToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toDoubleOrNull() ?: return null
        if (parsed < 0.0) return null
        return (parsed * 100.0).roundToLong()
    }

    fun paiseToEditableString(paise: Long): String {
        if (paise <= 0L) return ""
        val rupees = paise / 100L
        val rem = paise % 100L
        return if (rem == 0L) {
            rupees.toString()
        } else if (rem < 10L) {
            "$rupees.0$rem"
        } else {
            "$rupees.$rem"
        }
    }
}
