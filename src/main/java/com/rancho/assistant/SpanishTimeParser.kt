package com.rancho.assistant

import java.util.Calendar
import java.util.Locale

object SpanishTimeParser {

    private val palabrasANumero = mapOf(
        "cero" to 0, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4,
        "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9,
        "diez" to 10, "once" to 11, "doce" to 12
    )

    fun parseDateTimeEs(text: String, now: Calendar = Calendar.getInstance()): Calendar? {
        val t = text.lowercase(Locale("es","AR")).trim()

        val esManana = Regex("\\bmañana\\b").containsMatchIn(t)
        val esPasado = Regex("\\bpasado (mañana|manana)\\b").containsMatchIn(t)
        val amPm = when {
            Regex("\\b(am|de la mañana)\\b").containsMatchIn(t) -> "AM"
            Regex("\\b(pm|de la tarde|de la noche|del mediodía|del mediodia)\\b").containsMatchIn(t) -> "PM"
            else -> null
        }

        Regex("\\b(\\d{1,2}):(\\d{2})\\b").find(t)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            return composeCalendar(now, h, min, esManana, esPasado, amPm)
        }

        Regex("\\b(\\d{1,2})\\s*(y\\s*)?(\\d{1,2})\\b").find(t)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[3].toInt()
            if (h in 0..23 && min in 0..59) {
                return composeCalendar(now, h, min, esManana, esPasado, amPm)
            }
        }

        Regex("\\b((\\d{1,2})|(${palabrasANumero.keys.joinToString("|")}))\\s*y\\s*(media|cuarto|\\d{1,2})\\b").find(t)?.let { m ->
            val horaStr = m.groupValues[1]
            val h = horaStr.toIntOrNull() ?: palabrasANumero[horaStr] ?: return null
            val mm = when (val suf = m.groupValues[4]) {
                "media" -> 30
                "cuarto" -> 15
                else -> suf.toIntOrNull() ?: return null
            }
            return composeCalendar(now, h, mm, esManana, esPasado, amPm)
        }

        Regex("\\b((\\d{1,2})|(${palabrasANumero.keys.joinToString("|")}))\\s*menos\\s*(cuarto|\\d{1,2})\\b").find(t)?.let { m ->
            val horaStr = m.groupValues[1]
            val hBase = horaStr.toIntOrNull() ?: palabrasANumero[horaStr] ?: return null
            val restaMin = if (m.groupValues[4] == "cuarto") 15 else m.groupValues[4].toIntOrNull() ?: return null
            val h = ((hBase - 1).takeIf { it >= 0 } ?: 23)
            val mm = 60 - restaMin
            return composeCalendar(now, h, mm, esManana, esPasado, amPm)
        }

        Regex("\\b(a\\s*las|para\\s*las)\\s*((\\d{1,2})|(${palabrasANumero.keys.joinToString("|")}))\\b").find(t)?.let { m ->
            val h = m.groupValues[2].toIntOrNull() ?: palabrasANumero[m.groupValues[2]] ?: return null
            return composeCalendar(now, h, 0, esManana, esPasado, amPm)
        }

        return null
    }

    private fun composeCalendar(
        now: Calendar,
        hourRaw: Int,
        minute: Int,
        esManana: Boolean,
        esPasado: Boolean,
        amPm: String?
    ): Calendar {
        var hour = hourRaw

        if (amPm == "PM" && hour in 1..11) hour += 12
        if (amPm == "AM" && hour == 12) hour = 0

        val cal = now.clone() as Calendar
        if (esManana) cal.add(Calendar.DAY_OF_YEAR, 1)
        if (esPasado) cal.add(Calendar.DAY_OF_YEAR, 2)

        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.set(Calendar.HOUR_OF_DAY, hour % 24)
        cal.set(Calendar.MINUTE, minute)

        val final = cal.clone() as Calendar
        if (!esManana && !esPasado && final.timeInMillis <= now.timeInMillis) {
            final.add(Calendar.DAY_OF_YEAR, 1)
        }
        return final
    }
}
