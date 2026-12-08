package com.leonardo.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.SearchManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class JarvisService : Service(), TextToSpeech.OnInitListener {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speaking = false
    private var offline = true
    private var awakeUntil = 0L
    private val wake = Regex("\\b(jarvis|yarvis|jarbis|harvis|garvis|yarbis)\\b")
    private val listenTask = Runnable { listen() }
    private val prefs by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }
    private val jokes = listOf(
        "¿Por qué los programadores confunden Halloween con Navidad? Porque treinta y uno de octubre es igual a veinticinco de diciembre.",
        "¿Qué le dice un bit a otro? Nos vemos en el bus.",
        "¿Cómo se despiden los químicos? Ácido un placer."
    )

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startFg()
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("jarvis", "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "jarvis")
            .setContentTitle("Jarvis activo")
            .setContentText("Di “Jarvis” para dar una orden")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
    }

    // ---------- Voz ----------
    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val t = tts ?: return
        t.language = if (t.isLanguageAvailable(Locale("es", "PE")) >= TextToSpeech.LANG_AVAILABLE) Locale("es", "PE") else Locale("es", "ES")
        t.setPitch(0.7f)
        t.setSpeechRate(0.95f)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { handler.post { speaking = false; again(300) } }
            override fun onError(id: String?) { handler.post { speaking = false; again(300) } }
        })
        ttsReady = true
        handler.post { listen() }
    }

    private fun speak(s: String) {
        if (!ttsReady) return
        speaking = true
        recognizer?.cancel()
        tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, "j" + System.nanoTime())
    }

    // ---------- Escucha ----------
    private fun again(ms: Long) {
        handler.removeCallbacks(listenTask)
        handler.postDelayed(listenTask, ms)
    }

    private fun listen() {
        if (speaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { speak("Este celular no tiene reconocimiento de voz."); return }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(listener) }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        recognizer?.startListening(i)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(b: Bundle?) {}
        override fun onEvent(t: Int, b: Bundle?) {}
        override fun onError(e: Int) {
            if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { stopSelf(); return }
            if (e == 12 || e == 13) offline = false   // idioma sin conexión no disponible: usar en línea
            if (!speaking) again(if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500 else 400)
        }
        override fun onResults(b: Bundle?) {
            val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (t != null) handle(t)
            if (!speaking) again(300)
        }
    }

    // ---------- Palabra clave ----------
    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[¿?¡!.,]"), "")
        .replace(Regex("(?<=\\d)\\s+(?=\\d)"), "").trim()

    private fun handle(raw: String) {
        var t = norm(raw)
        val m = wake.find(t)
        val now = System.currentTimeMillis()
        if (m != null) {
            t = t.substring(m.range.last + 1).trim(' ', ',')
            if (t.isEmpty()) { awakeUntil = now + 10000; speak("Dime."); return }
            awakeUntil = 0
        } else if (now < awakeUntil) awakeUntil = 0
        else return
        run(t)
    }

    private fun has(t: String, p: String) = Regex(p).containsMatchIn(t)

    private fun run(t: String) {
        var m: MatchResult?
        when {
            has(t, "^(callate|silencio|basta)$") -> { tts?.stop(); speaking = false }
            has(t, "estas despierto|me escuchas|me oyes|despierta") -> speak("Despierto y a tu servicio. ¿En qué te ayudo?")
            has(t, "linterna") -> { val on = !t.contains("apaga"); torch(on); speak(if (on) "Linterna encendida." else "Linterna apagada.") }
            has(t, "sube.*volumen|mas volumen") -> vol(AudioManager.ADJUST_RAISE)
            has(t, "baja.*volumen|menos volumen") -> vol(AudioManager.ADJUST_LOWER)
            has(t, "notificaciones") -> readNotifs()
            has(t, "alarma") -> alarm(t)
            has(t, "temporizador|cuenta regresiva") -> timer(t)
            has(t, "\\bhora\\b") && !t.contains("ahora") -> { val n = LocalTime.now(); speak("Son las ${n.hour} con ${n.minute}.") }
            has(t, "\\b(dia|fecha)\\b|a cuanto estamos") ->
                speak("Hoy es " + LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale("es", "PE"))) + ".")
            Regex("whatsapp.*?(\\d{9,})\\s*(.*)").find(t).also { m = it } != null -> {
                var n = m!!.groupValues[1]; if (n.length == 9) n = "51$n"
                val txt = m!!.groupValues[2]
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n" + if (txt.isNotEmpty()) "?text=" + Uri.encode(txt) else "")))
                speak("Abriendo WhatsApp.")
            }
            Regex("(?:mensaje|sms)\\s+(?:a|al)\\s*(\\d{6,})\\s*(.*)").find(t).also { m = it } != null -> {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + m!!.groupValues[1])).putExtra("sms_body", m!!.groupValues[2])
                open(i); speak("Preparando el mensaje.")
            }
            Regex("llama(?:r)?\\s+(?:a|al)?\\s*(.+)").find(t).also { m = it } != null -> {
                val who = m!!.groupValues[1].trim()
                val num = if (Regex("^\\+?\\d{6,}$").matches(who)) who else findNumber(who)
                if (num == null) speak("No encontré a $who en tus contactos.")
                else {
                    val ok = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                    open(Intent(if (ok) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))))
                    speak("Llamando a $who.")
                }
            }
            Regex("^(?:llevame a|navega a|como llego a|ruta a)\\s+(.+)").find(t).also { m = it } != null -> {
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(m!!.groupValues[1]))))
                speak("Abriendo la ruta a ${m!!.groupValues[1]}.")
            }
            Regex("^(?:reproduce|pon|ponme|poner|escuchar)\\s+(.+)").find(t).also { m = it } != null -> {
                val q = m!!.groupValues[1]
                if (q.contains("spotify")) open(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q.replace(Regex("\\s*en spotify"), "")))))
                else open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q.replace(Regex("\\s*en youtube"), "")))))
                speak("Buscando $q.")
            }
            Regex("^(?:abre|abrir|abreme|inicia|ejecuta)\\s+(.+)").find(t).also { m = it } != null -> {
                val name = m!!.groupValues[1].replace(Regex("^(la |el |mi |aplicacion de |app de )+"), "").trim()
                if (openApp(name)) speak("Abriendo $name.") else speak("No encontré la aplicación $name.")
            }
            has(t, "clima|temperatura|va a llover") -> {
                val c = Regex("\\ben\\s+(.+)$").find(t)?.groupValues?.get(1) ?: "Lima"
                open(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "clima en $c")); speak("Te muestro el clima de $c.")
            }
            Regex("^(?:busca|buscar|buscame|investiga|googlea)\\s+(.+)").find(t).also { m = it } != null -> {
                open(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, m!!.groupValues[1])); speak("Buscando ${m!!.groupValues[1]}.")
            }
            Regex("^(?:anota|apunta|guarda)\\s+(?:una\\s+)?(?:nota\\s+)?(?:que\\s+)?(.+)").find(t).also { m = it } != null -> {
                val n = (prefs.getString("notes", "") ?: "").split("\n").filter { it.isNotBlank() } + m!!.groupValues[1]
                prefs.edit().putString("notes", n.joinToString("\n")).apply(); speak("Anotado: ${m!!.groupValues[1]}.")
            }
            has(t, "(lee|dime|cuales son).*notas") -> {
                val n = (prefs.getString("notes", "") ?: "").split("\n").filter { it.isNotBlank() }
                speak(if (n.isEmpty()) "No tienes notas guardadas." else "Tienes ${n.size} notas: " + n.mapIndexed { i, s -> "${i + 1}, $s" }.joinToString(". "))
            }
            has(t, "(borra|elimina|limpia).*notas") -> { prefs.edit().remove("notes").apply(); speak("Notas borradas.") }
            Regex("^(?:cuanto es|cuanto da|calcula|calcular|resuelve)\\s+(.+)").find(t).also { m = it } != null || has(t, "^\\d+\\s+(mas|menos|por|entre|dividido)\\s+\\d+") -> {
                val r = calc(m?.groupValues?.get(1) ?: t)
                speak(if (r == null) "No pude calcular eso." else "El resultado es $r.")
            }
            has(t, "chiste|hazme reir") -> speak(jokes.random())
            has(t, "quien eres|como te llamas") -> speak("Soy Jarvis, tu asistente personal. Puedo abrir tus aplicaciones, llamar, buscar, calcular, tomar notas y leer tus notificaciones.")
            has(t, "como estas") -> speak("Funcionando al cien por ciento. ¿En qué te ayudo?")
            has(t, "gracias") -> speak("Para eso estoy.")
            has(t, "^(hola|buenos dias|buenas tardes|buenas noches|hey)") -> speak("Hola. ¿En qué te ayudo?")
            else -> speak("No tengo una orden para eso. Puedo buscarlo si dices: Jarvis, busca, y lo que quieras.")
        }
    }

    // ---------- Acciones ----------
    private fun open(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(i) } catch (e: Exception) { speak("No pude abrir eso.") }
    }

    private fun openApp(name: String): Boolean {
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = pm.queryIntentActivities(main, 0).firstOrNull { norm(it.loadLabel(pm).toString()).contains(name) } ?: return false
        val i = pm.getLaunchIntentForPackage(app.activityInfo.packageName) ?: return false
        open(i); return true
    }

    private fun findNumber(name: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        contentResolver.query(p, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) if (norm(c.getString(0) ?: "").contains(name)) return c.getString(1)
        }
        return null
    }

    private fun timer(t: String) {
        val m = Regex("(\\d+)\\s*(hora|minuto|min|segundo|seg)").find(t) ?: return speak("¿De cuánto tiempo?")
        val v = m.groupValues[1].toInt()
        val sec = v * when { m.groupValues[2].startsWith("h") -> 3600; m.groupValues[2].startsWith("m") -> 60; else -> 1 }
        open(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, sec).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        speak("Temporizador de ${m.groupValues[1]} ${m.groupValues[2]}s listo.")
    }

    private fun alarm(t: String) {
        val m = Regex("(\\d{1,2})(?:\\s*(?:y|con|:)?\\s*(\\d{2}))?").find(t) ?: return speak("¿A qué hora?")
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (h < 12 && (t.contains("tarde") || t.contains("noche"))) h += 12
        open(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, min).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        speak("Alarma puesta a las $h con $min.")
    }

    private fun torch(on: Boolean) {
        try {
            val cm = getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return
            cm.setTorchMode(id, on)
        } catch (e: Exception) { }
    }

    private fun vol(dir: Int) {
        getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        speak("Hecho.")
    }

    private fun readNotifs() {
        val l = synchronized(JarvisNotifications.recent) { JarvisNotifications.recent.take(5) }
        speak(if (l.isEmpty()) "No tengo notificaciones recientes. Revisa que el acceso a notificaciones esté activado." else l.joinToString(". "))
    }

    // ---------- Calculadora ----------
    private class Parser(val s: String) {
        var p = 0
        fun parse(): Double { val v = expr(); if (p < s.length) throw RuntimeException(); return v }
        fun peek() = if (p < s.length) s[p] else '\u0000'
        fun expr(): Double { var v = term(); while (peek() == '+' || peek() == '-') { val o = s[p++]; val r = term(); v = if (o == '+') v + r else v - r }; return v }
        fun term(): Double { var v = factor(); while (peek() == '*' || peek() == '/') { val o = s[p++]; val r = factor(); v = if (o == '*') v * r else v / r }; return v }
        fun factor(): Double {
            if (peek() == '-') { p++; return -factor() }
            if (peek() == '(') { p++; val v = expr(); if (peek() != ')') throw RuntimeException(); p++; return v }
            val st = p
            while (peek().isDigit() || peek() == '.') p++
            if (st == p) throw RuntimeException()
            return s.substring(st, p).toDouble()
        }
    }

    private fun calc(raw: String): String? {
        val s = raw.replace("por ciento", "/100").replace("%", "/100")
            .replace(Regex("\\bmas\\b"), "+").replace(Regex("\\bmenos\\b"), "-")
            .replace(Regex("\\b(por|x)\\b"), "*").replace(Regex("(dividido entre|dividido por|dividido|entre)"), "/")
            .replace(",", ".").replace(" ", "")
        if (!Regex("^[\\d+\\-*/().]+$").matches(s)) return null
        return try {
            val r = Parser(s).parse()
            if (r.isNaN() || r.isInfinite()) null
            else if (r % 1.0 == 0.0) r.toLong().toString()
            else String.format(Locale.US, "%.4f", r).trimEnd('0').trimEnd('.')
        } catch (e: Exception) { null }
    }
}
