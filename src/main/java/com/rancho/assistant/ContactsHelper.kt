package com.rancho.assistant

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import java.text.Normalizer
import kotlin.math.min

object ContactsHelper {

    private val stopwords = setOf(
        "con","de","para","por","el","la","los","las","al","del",
        "asunto","cuerpo"
    )

    // ===== TELÉFONOS =====
    fun findBestMatchPhone(context: Context, query: String): Pair<String, String>? {
        val (wanted, tokens) = normalizeAndTokenize(query)
        val all = getAllContactPhones(context)
        if (all.isEmpty()) return null

        // 1) Exacto
        all.firstOrNull { normalizeString(it.first).first == wanted }?.let { return it }

        // 2) Contiene TODOS los tokens
        all.firstOrNull { contact ->
            val nameTokens = normalizeString(contact.first).second
            tokens.all { it in nameTokens }
        }?.let { return it }

        // 3) Contiene la MAYOR cantidad de tokens
        var partialBest: Pair<String, String>? = null
        var partialScore = -1
        for (c in all) {
            val nameTokens = normalizeString(c.first).second
            val count = tokens.count { it in nameTokens }
            if (count > partialScore) {
                partialScore = count
                partialBest = c
            }
        }
        if (partialBest != null && partialScore > 0) return partialBest

        // 4) Difuso (Levenshtein)
        var best: Pair<String, String>? = null
        var bestScore = Int.MAX_VALUE
        for (c in all) {
            val nameNorm = normalizeString(c.first).first
            val d = levenshtein(nameNorm, wanted)
            val threshold = when {
                wanted.length <= 5 -> 1
                wanted.length <= 8 -> 2
                else -> 3
            }
            if (d <= threshold && d < bestScore) {
                best = c
                bestScore = d
            }
        }
        return best
    }

    private fun getAllContactPhones(context: Context): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val cursor: Cursor? = context.contentResolver.query(
            uri, projection, null, null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )
        cursor?.use {
            val idxName = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val idxNum  = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                val name = it.getString(idxName) ?: continue
                val num  = it.getString(idxNum) ?: continue
                if (num.isNotBlank()) list.add(name to num)
            }
        }
        return list
    }

    // ===== EMAILS =====
    fun findBestMatchEmail(context: Context, query: String): Pair<String, String>? {
        val (wanted, tokens) = normalizeAndTokenize(query)
        val all = getAllContactEmails(context)
        if (all.isEmpty()) return null

        // 1) Exacto
        all.firstOrNull { normalizeString(it.first).first == wanted }?.let { return it }

        // 2) Contiene TODOS los tokens
        all.firstOrNull { contact ->
            val nameTokens = normalizeString(contact.first).second
            tokens.all { it in nameTokens }
        }?.let { return it }

        // 3) Contiene la MAYOR cantidad de tokens
        var partialBest: Pair<String, String>? = null
        var partialScore = -1
        for (c in all) {
            val nameTokens = normalizeString(c.first).second
            val count = tokens.count { it in nameTokens }
            if (count > partialScore) {
                partialScore = count
                partialBest = c
            }
        }
        if (partialBest != null && partialScore > 0) return partialBest

        // 4) Difuso
        var best: Pair<String, String>? = null
        var bestScore = Int.MAX_VALUE
        for (c in all) {
            val nameNorm = normalizeString(c.first).first
            val d = levenshtein(nameNorm, wanted)
            val threshold = when {
                wanted.length <= 5 -> 1
                wanted.length <= 8 -> 2
                else -> 3
            }
            if (d <= threshold && d < bestScore) {
                best = c
                bestScore = d
            }
        }
        return best
    }

    private fun getAllContactEmails(context: Context): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val uri = ContactsContract.CommonDataKinds.Email.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Email.ADDRESS
        )
        val cursor: Cursor? = context.contentResolver.query(
            uri, projection, null, null,
            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME + " ASC"
        )
        cursor?.use {
            val idxName = it.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
            val idxEmail  = it.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            while (it.moveToNext()) {
                val name = it.getString(idxName) ?: continue
                val email  = it.getString(idxEmail) ?: continue
                if (email.isNotBlank()) list.add(name to email)
            }
        }
        return list
    }

    // ===== Utilidades =====

    fun formatNumberForWa(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        if (digits.isBlank()) return null
        return when {
            digits.startsWith("0") -> digits.trimStart('0')
            else -> digits
        }
    }

    /**
     * Normaliza y tokeniza una frase de contacto.
     * - minúsculas, sin tildes, sin puntuación
     * - tokens separados por espacio
     * - quita stopwords finales (p. ej. "con", "asunto", "cuerpo")
     */
    private fun normalizeAndTokenize(s: String): Pair<String, List<String>> {
        val (norm, tokensAll) = normalizeString(s)
        val trimmedTokens = tokensAll.dropLastWhile { it in stopwords }
        val trimmed = trimmedTokens.joinToString(" ")
        return trimmed to trimmedTokens
    }

    /**
     * Devuelve (cadena normalizada, tokens)
     */
    private fun normalizeString(s: String): Pair<String, List<String>> {
        val base = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^\\p{Alnum}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val tokens = if (base.isEmpty()) emptyList() else base.split(" ")
        return base to tokens
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
