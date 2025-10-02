package com.rancho.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import kotlinx.coroutines.cancel
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.rancho.assistant.reminders.ReminderScheduler
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.net.URLEncoder

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var speechRecognizer: SpeechRecognizer? = null

    private lateinit var tvStatus: TextView
    private lateinit var tvHeard: TextView
    private lateinit var tvOutput: TextView
    private lateinit var btnMic: Button

    private val scope = MainScope()

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val mic = grants[Manifest.permission.RECORD_AUDIO] == true
        if (!mic) speak("Necesito permiso de micrófono para escucharte.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvHeard  = findViewById(R.id.tvHeard)
        tvOutput = findViewById(R.id.tvOutput)
        btnMic   = findViewById(R.id.btnMic)

        tts = TextToSpeech(this, this)

        ensureReminderChannel()
        askBasePermissions()

        btnMic.setOnClickListener { startListening() }
    }

    private fun ensureReminderChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "reminders", "Recordatorios", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Notificaciones de recordatorios" }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun askBasePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        perms += Manifest.permission.READ_CONTACTS
        requestPermissions.launch(perms.toTypedArray())
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
        speechRecognizer?.destroy()
        scope.cancel()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("es", "AR")
            speak("Hola, soy tu asistente, la rancha. Decime qué necesitás.")
        }
    }

    private fun speak(text: String) {
        tvOutput.append("\n• $text")
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, "utterance")
    }

    private fun startListening() {
        tvStatus.text = "Preparando micrófono..."
        if (tts.isSpeaking) tts.stop()
        scope.launch { delay(200) }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("El reconocimiento de voz no está disponible en este dispositivo.")
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { tvStatus.text = "Escuchando..." }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onEndOfSpeech() { tvStatus.text = "Procesando..." }
                override fun onError(error: Int) {
                    tvStatus.text = "Error de reconocimiento: $error"
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        speak("No te escuché bien. Probá de nuevo.")
                    }
                }
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    tvHeard.text = "Entendí: ${heard ?: ""}"
                    if (heard != null) {
                        handleCommand(heard.lowercase(Locale.getDefault()))
                    } else {
                        speak("No te escuché bien.")
                    }
                }
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Hablá ahora")
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: IllegalStateException) {
            speechRecognizer?.destroy()
            speechRecognizer = null
            tvStatus.text = "Reiniciá el micrófono e intentá de nuevo."
        }
    }

    // ===== Lógica de comandos =====

    private fun handleCommand(text: String) {
        when (val cmd = CommandParser.parse(text)) {
            is Command.GetTime -> {
                val now = Calendar.getInstance()
                speak("Son las %02d:%02d".format(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)))
            }

            is Command.SetReminder -> {
                var time = cmd.calendar
                val msg  = cmd.message?.ifBlank { null }
                if (time == null) time = SpanishTimeParser.parseDateTimeEs(text)

                when {
                    time == null && msg == null -> speak("Decime qué querés que te recuerde y a qué hora.")
                    msg == null -> speak("¿Qué te recuerdo?")
                    time == null -> speak("¿Para qué hora? Podés decir: 'a las nueve y media', 'cuatro menos cuarto', 'mañana a las 9', o '16:20'.")
                    else -> {
                        ReminderScheduler.schedule(this, time.timeInMillis, msg)
                        speak("Listo. Te voy a recordar ${msg} a las %02d:%02d".format(
                            time.get(Calendar.HOUR_OF_DAY), time.get(Calendar.MINUTE)
                        ))
                    }
                }
            }

            is Command.SendSms -> {
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                    speak("Necesito permiso de contactos para buscar el número.")
                    return
                }
                val phone = ContactsHelper.findBestMatchPhone(this, cmd.contactName)?.second
                if (phone == null) {
                    // Fallback: no hay número → igual abrimos SMS sin destinatario
                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("smsto:") // vacío
                        putExtra("sms_body", cmd.body)
                    }
                    speak("No encontré el contacto ${cmd.contactName}. Te abro SMS para que completes.")
                    startActivity(smsIntent)
                } else {
                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("smsto:$phone")
                        putExtra("sms_body", cmd.body)
                    }
                    speak("Abriendo SMS para ${cmd.contactName}.")
                    startActivity(smsIntent)
                }
            }

            is Command.SendWhatsApp -> {
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                    speak("Necesito permiso de contactos para buscar el número.")
                    return
                }
                val match = ContactsHelper.findBestMatchPhone(this, cmd.contactName)
                if (match == null) {
                    // Fallback: si no hay número, abrimos wa.me sin número (no soportado), así que abrimos WhatsApp general
                    speak("No encontré el contacto ${cmd.contactName}. Abro WhatsApp para que elijas.")
                    try {
                        val launch = packageManager.getLaunchIntentForPackage("com.whatsapp")
                            ?: packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                        if (launch != null) startActivity(launch) else speak("No pude abrir WhatsApp. ¿Está instalado?")
                    } catch (_: Exception) { speak("No pude abrir WhatsApp. ¿Está instalado?") }
                } else {
                    val (displayName, rawPhone) = match
                    val ok = openWhatsAppWithText(rawPhone, cmd.body)
                    if (ok) {
                        speak("Abriendo WhatsApp para $displayName.")
                    } else {
                        speak("No pude abrir WhatsApp. ¿Está instalado?")
                    }
                }
            }

            is Command.SendEmail -> {
                // Permiso (por si querés buscar por nombre). Si no lo tiene, igual hacemos fallback sin contactos.
                val hasContacts = ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

                var email: String? = null
                var displayName = cmd.contactName
                if (hasContacts) {
                    ContactsHelper.findBestMatchEmail(this, cmd.contactName)?.let {
                        displayName = it.first
                        email = it.second
                    }
                }

                val ok = openEmailFlexible(email, cmd.subject, cmd.body)
                if (ok) {
                    if (email != null) speak("Abriendo correo para $displayName.")
                    else speak("No encontré el correo de $displayName. Te abro el correo para que completes el destinatario.")
                } else {
                    speak("No pude abrir el cliente de correo.")
                }
            }

            is Command.ReadNews -> {
                scope.launch {
                    speak("Buscando noticias de hoy...")
                    val rss = RssFetcher.fetch("https://www.clarin.com/rss/lo-ultimo/")
                    if (rss.isEmpty()) {
                        speak("No pude obtener noticias en este momento.")
                    } else {
                        rss.take(5).forEachIndexed { i, item -> speak("Noticia ${i + 1}: ${item.title}") }
                    }
                }
            }

            is Command.Unknown -> {
                speak(
                    "No entendí. Comandos: ¿qué hora es?, " +
                            "agendá ir al doctor a las 16, " +
                            "enviá un mensaje a Juan que diga 'llego en una hora', " +
                            "mandale un WhatsApp a Laura diciendo 'ya salgo', " +
                            "o enviá un correo a Pedro con asunto Reunión y cuerpo Mañana 9hs."
                )
            }
        }
    }

    // ===== Utilidades =====

    private fun openWhatsAppWithText(phoneRaw: String, body: String): Boolean {
        val phone = ContactsHelper.formatNumberForWa(phoneRaw) ?: return false
        val enc = try { URLEncoder.encode(body, "UTF-8") } catch (_: Exception) { return false }
        val uri = Uri.parse("https://wa.me/$phone?text=$enc")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply { `package` = "com.whatsapp" }
        return try {
            startActivity(intent); true
        } catch (_: Exception) {
            try { startActivity(Intent(Intent.ACTION_VIEW, uri)); true } catch (_: Exception) { false }
        }
    }

    /**
     * Abre el compositor de correo aunque NO tengamos email.
     * - Si hay email: usa ACTION_SENDTO con mailto:
     * - Si NO hay email: usa ACTION_SEND (message/rfc822) con asunto/cuerpo y destinatario vacío.
     */
    private fun openEmailFlexible(email: String?, subject: String?, body: String?): Boolean {
        return try {
            if (email.isNullOrBlank()) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "message/rfc822"
                    putExtra(Intent.EXTRA_EMAIL, arrayOf<String>()) // vacío, para completar
                    subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                    body?.let { putExtra(Intent.EXTRA_TEXT, it) }
                }
                startActivity(Intent.createChooser(intent, "Enviar correo…"))
                true
            } else {
                val uri = Uri.parse("mailto:$email")
                val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                    subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                    body?.let { putExtra(Intent.EXTRA_TEXT, it) }
                }
                startActivity(Intent.createChooser(intent, "Enviar correo…"))
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
