package com.rancho.assistant
//DOMENICO ALEJANDRO - https://domenico.ar/
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

sealed class Command {
    object GetTime : Command()
    data class SetReminder(val calendar: Calendar?, val message: String?) : Command()
    data class SendSms(val contactName: String, val body: String) : Command()
    data class SendWhatsApp(val contactName: String, val body: String) : Command()
    data class SendEmail(val contactName: String, val subject: String?, val body: String?) : Command()
    object ReadNews : Command()
    object Unknown : Command()
}

object CommandParser {

    // Palabras clave
    private val timeWords = listOf("hora es", "qué hora", "que hora")
    private val reminderWords = listOf(
        "agend", "recorda", "recordame", "recordar",
        "poner alarma", "poné alarma", "poneme una alarma"
    )
    private val newsWords = listOf("noticias", "diario", "leeme las noticias", "buscame el diario")

    private val smsIntentWords = listOf(
        "sms", "mensaje", "mensajito",
        "enviar", "envia", "enviá",
        "mandar", "manda", "mandá", "mandale",
        "escribir", "escribi", "escribí", "escribile"
    )
    private val waIntentWords = listOf(
        "whatsapp", "wsp", "wasap", "guasap", "guazap",
        "por whatsapp", "x whatsapp"
    )
    private val emailIntentWords = listOf("correo", "mail", "email", "gmail", "e-mail")

    // Stopwords que no deben quedar pegadas al nombre
    private val trailingStopwords = setOf(
        "con","de","para","por","el","la","los","las","al","del",
        "asunto","cuerpo"
    )

    fun parse(text: String): Command {
        val t = text.lowercase(Locale.getDefault()).trim()
            .replace(Regex("\\s+"), " ")

        // Hora / Noticias
        if (timeWords.any { t.contains(it) }) return Command.GetTime
        if (newsWords.any { t.contains(it) }) return Command.ReadNews

        // WhatsApp explícito
        if (waIntentWords.any { t.contains(it) }) {
            parseWhatsapp(t)?.let { (name, body) -> return Command.SendWhatsApp(name, body) }
        }

        // Email explícito
        if (emailIntentWords.any { t.contains(it) }) {
            parseEmail(t)?.let { (name, subj, body) -> return Command.SendEmail(name, subj, body) }
        }

        // SMS / “mensaje”
        if (smsIntentWords.any { t.contains(it) }) {
            parseSms(t)?.let { (name, body) -> return Command.SendSms(name, body) }
        }

        // Recordatorios
        if (reminderWords.any { t.contains(it) } || t.contains("agendame") || t.contains("agendá")) {
            val cal = extractTime(t)
            val msg = extractMessageForReminder(t)
            return Command.SetReminder(cal, msg)
        }

        return Command.Unknown
    }

    // ---------------- WhatsApp ----------------
    private fun parseWhatsapp(t: String): Pair<String, String>? {
        val text = t
        val patterns = listOf(
            // enviar/enviá… un whatsapp a {nombre} que diga/diciendo {cuerpo}
            Regex("""(?:envi(?:ar|a|á)(?:le)?)\s+(?:un\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo|que\s+dice)\s+(.+)$"""),
            // mandale un whatsapp a {nombre} "cuerpo"
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:un\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            // mandale un whatsapp a {nombre} que diga {cuerpo}
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:un\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            // escribile por whatsapp a {nombre} "cuerpo"
            Regex("""escrib(?:ir|i|í)(?:le)?\s+(?:por\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            // escribile por whatsapp a {nombre} que diga {cuerpo}
            Regex("""escrib(?:ir|i|í)(?:le)?\s+(?:por\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            // atajos
            Regex("""(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            Regex("""(?:whatsapp|wsp|wasap|guasap)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            // ultra simple: mandale a {nombre} por whatsapp {cuerpo}
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:a|para)\s+(.+?)\s+(?:por\s+)?(?:whatsapp|wsp|wasap|guasap)\s+(.+)$""")
        )
        for (rx in patterns) {
            rx.find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim()
                if (name.isNotBlank() && body.isNotBlank()) return name to body
            }
        }
        return null
    }

    // ---------------- SMS ----------------
    private fun parseSms(t: String): Pair<String, String>? {
        val text = t
        val patterns = listOf(
            Regex("""(?:envi(?:ar|a|á)(?:le)?)\s+(?:un\s+)?(?:mensaje|sms)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo|que\s+dice)\s+(.+)$"""),
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:un\s+)?(?:mensaje|sms)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:un\s+)?(?:mensaje|sms)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            Regex("""escrib(?:ir|i|í)(?:le)?\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            Regex("""escrib(?:ir|i|í)(?:le)?\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            Regex("""(?:mensaje|sms)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$"""),
            Regex("""(?:mensaje|sms)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo)\s+(.+)$"""),
            // ultra simple
            Regex("""mand(?:ar|a|á)(?:le)?\s+(?:a|para)\s+(.+?)\s+(.+)$""")
        )
        for (rx in patterns) {
            rx.find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim()
                if (name.isNotBlank() && body.isNotBlank() && body.length >= 2 && !body.startsWith("un mensaje")) {
                    return name to body
                }
            }
        }
        return null
    }

    // ---------------- EMAIL ----------------
    private fun parseEmail(t: String): Triple<String, String?, String?>? {
        val text = t

        // 1) “… a {nombre} (con) asunto {subj} (con) cuerpo {body}”
        Regex("""(?:envi(?:ar|a|á)(?:le)?)\s+(?:un\s+)?(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(?:con\s+)?asunto\s+(.+?)\s+(?:con\s+)?cuerpo\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val subj = m.groupValues[2].trim().ifBlank { null }
                val body = m.groupValues[3].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, subj, body)
            }

        // 2) “correo/mail/email a {nombre} (con) asunto {subj} (con) cuerpo {body}”
        Regex("""(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(?:con\s+)?asunto\s+(.+?)\s+(?:con\s+)?cuerpo\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val subj = m.groupValues[2].trim().ifBlank { null }
                val body = m.groupValues[3].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, subj, body)
            }

        // 3) “… a {nombre} "body"”
        Regex("""(?:envi(?:ar|a|á)(?:le)?\s+)?(?:un\s+)?(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+["“](.+?)["”]$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, null, body)
            }

        // 4) “… a {nombre} que diga/diciendo {body}”
        Regex("""(?:envi(?:ar|a|á)(?:le)?\s+)?(?:un\s+)?(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(?:que\s+diga|diciendo|que\s+dice)\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, null, body)
            }

        // 5) “… a {nombre} (con) cuerpo {body}”
        Regex("""(?:envi(?:ar|a|á)(?:le)?\s+)?(?:un\s+)?(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(?:con\s+)?cuerpo\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, null, body)
            }

        // 6) “… a {nombre} (con) asunto {subj}”
        Regex("""(?:envi(?:ar|a|á)(?:le)?\s+)?(?:un\s+)?(?:correo|mail|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(?:con\s+)?asunto\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val subj = m.groupValues[2].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, subj, null)
            }

        // 7) ATAJO ultra simple: “mail/correo/email a {nombre} {body}”
        Regex("""(?:mail|correo|email|gmail|e-mail)\s+(?:a|para)\s+(.+?)\s+(.+)$""")
            .find(text)?.let { m ->
                val name = cleanContactName(m.groupValues[1])
                val body = m.groupValues[2].trim().ifBlank { null }
                if (name.isNotBlank()) return Triple(name, null, body)
            }

        return null
    }

    // ---------------- utils ----------------

    private fun cleanContactName(raw: String): String {
        var s = raw
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', ',', ';', ':', '-', '“', '”', '"', '\'')
        val parts = s.split(" ").toMutableList()
        while (parts.isNotEmpty() && trailingStopwords.contains(parts.last())) {
            parts.removeAt(parts.size - 1)
        }
        s = parts.joinToString(" ")
        return s.trim()
    }

    // ====== Recordatorios ======

    private fun extractMessageForReminder(t: String): String? {
        val beforeTime = t.substringBeforeLast(" a las ", missingDelimiterValue = t)
        val msg = beforeTime
            .replace("agendame", "")
            .replace("agendá", "")
            .replace("agenda", "")
            .replace("recordame", "")
            .replace("recordar", "")
            .replace("recordá", "")
            .replace("poneme una alarma", "")
            .replace("poner alarma", "")
            .replace("poné alarma", "")
            .trim()
        return msg.ifBlank { null }
    }

    private fun extractTime(t: String): Calendar? {
        // Soporta “a las HH” o “a las HH:MM”
        val p1 = Pattern.compile("""a las (\d{1,2})(?::(\d{2}))?""")
        val m = p1.matcher(t)
        if (m.find()) {
            val hour = m.group(1)?.toIntOrNull() ?: return null
            val minute = m.group(2)?.toIntOrNull() ?: 0

            val now = Calendar.getInstance()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Si la hora ya pasó hoy, agenda para mañana
            if (cal.timeInMillis <= now.timeInMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal
        }
        return null
    }
}
