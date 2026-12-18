package com.example.data.importer

import com.example.data.repository.DraftRecipientInput
import java.math.BigDecimal

object PhoneUtils {

    /**
     * Converts Persian/Arabic numerals to ASCII digits and cleans whitespace/punctuation.
     */
    fun toAsciiDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Handles Excel numeric formatting such as 9.123456789E9 or 9123456789.0 -> "9123456789"
     */
    fun cleanExcelNumericCell(raw: String): String {
        val trimmed = toAsciiDigits(raw).trim()
        if (trimmed.isEmpty()) return ""
        val looksScientificOrDecimal = trimmed.matches(Regex("^[+-]?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$"))
        if (looksScientificOrDecimal && (trimmed.contains('.') || trimmed.contains('e', ignoreCase = true))) {
            return runCatching {
                BigDecimal(trimmed).stripTrailingZeros().toPlainString()
            }.getOrDefault(trimmed)
        }
        return trimmed
    }

    /**
     * Normalizes a phone number string. Returns null if invalid.
     * Automatically restores leading '0' on 10-digit Iranian mobile numbers (e.g. 9123456789 -> 09123456789)
     * since Excel frequently strips leading zeros from numeric cells.
     */
    fun normalizePhone(rawInput: String): String? {
        val cleanedNumeric = cleanExcelNumericCell(rawInput)
            .replace("\u200C", "")
            .replace("\u200F", "")
            .replace("\u200E", "")
            .trim()

        if (cleanedNumeric.isEmpty()) return null

        val hasLeadingPlus = cleanedNumeric.startsWith("+")
        val digitsOnly = cleanedNumeric.filter { it.isDigit() }
        if (digitsOnly.length < 7 || digitsOnly.length > 15) return null

        return when {
            hasLeadingPlus -> "+$digitsOnly"
            digitsOnly.startsWith("00") && digitsOnly.length >= 11 -> "+${digitsOnly.drop(2)}"
            digitsOnly.length == 10 && digitsOnly.startsWith("9") -> "0$digitsOnly"
            digitsOnly.length == 12 && digitsOnly.startsWith("989") -> "0${digitsOnly.drop(2)}"
            else -> digitsOnly
        }
    }

    fun looksLikePhone(raw: String): Boolean = normalizePhone(raw) != null

    /**
     * Parses free-form pasted text containing numbers (one per line or comma/semicolon separated,
     * optionally with a name like "09121234567, علی رضایی" or "علی رضایی: 09121234567").
     */
    fun parseRawPhoneList(text: String): Pair<List<DraftRecipientInput>, Int> {
        val lines = text.split('\n', '\r')
        val seen = HashSet<String>()
        val valid = mutableListOf<DraftRecipientInput>()
        var invalidCount = 0

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            // Check if line contains multiple comma/semicolon separated pure numbers
            val parts = line.split(',', '،', ';', '\t').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2 && parts.all { looksLikePhone(it) }) {
                for (part in parts) {
                    val normalized = normalizePhone(part)
                    if (normalized != null) {
                        if (seen.add(normalized)) {
                            valid += DraftRecipientInput(phoneNumber = normalized, rawPhone = part)
                        }
                    } else {
                        invalidCount++
                    }
                }
            } else if (parts.size >= 2) {
                val phoneIdx = parts.indexOfFirst { looksLikePhone(it) }
                if (phoneIdx >= 0) {
                    val normalized = normalizePhone(parts[phoneIdx])!!
                    val name = parts.filterIndexed { idx, _ -> idx != phoneIdx }.joinToString(" ")
                    if (seen.add(normalized)) {
                        valid += DraftRecipientInput(
                            phoneNumber = normalized,
                            rawPhone = parts[phoneIdx],
                            contactName = name,
                        )
                    }
                } else {
                    invalidCount++
                }
            } else {
                // Single token or "Name 0912..."
                val spaceTokens = line.split(' ', ':').map { it.trim() }.filter { it.isNotEmpty() }
                val phoneToken = spaceTokens.firstOrNull { looksLikePhone(it) } ?: line
                val normalized = normalizePhone(phoneToken)
                if (normalized != null) {
                    val name = spaceTokens.filter { it != phoneToken }.joinToString(" ")
                    if (seen.add(normalized)) {
                        valid += DraftRecipientInput(
                            phoneNumber = normalized,
                            rawPhone = phoneToken,
                            contactName = name,
                        )
                    }
                } else {
                    invalidCount++
                }
            }
        }
        return valid to invalidCount
    }

    fun renderMessage(template: String, contactName: String, phoneNumber: String): String {
        val safeName = contactName.ifBlank { "دوست گرامی" }
        return template
            .replace("{name}", safeName, ignoreCase = true)
            .replace("{نام}", safeName)
            .replace("{phone}", phoneNumber, ignoreCase = true)
            .replace("{شماره}", phoneNumber)
    }

    fun formatPersianDigits(value: Int): String = formatPersianDigits(value.toString())

    fun formatPersianDigits(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch in '0'..'9') {
                sb.append(('۰'.code + (ch.code - '0'.code)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
}
