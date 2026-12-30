package com.music.musicflame.data

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.music.musicflame.R
import com.music.musicflame.voice.JarvisAccessibilityService
import com.music.musicflame.voice.VoiceSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Resultado de una herramienta de teléfono. [ok] = false → Jarvis NO debe decir que lo hizo. */
class PhoneResult(val ok: Boolean, val line: String)

/**
 * Ejecuta las herramientas de teléfono de [JarvisTool] (nivel 1, 2 y 3). Cada herramienta mapea a código fijo;
 * jamás se ejecuta texto del modelo. Si falta un permiso se dice claro y se abre la pantalla para concederlo.
 */
object JarvisPhone {
    private const val MAX_CHOICES = 5

    /**
     * Texto de [id] en el idioma de Jarvis ([lang]), que puede ser distinto del idioma de la app.
     * Idioma desconocido = español, igual que [JarvisLang.pick].
     */
    private fun s(ctx: Context, lang: String, @StringRes id: Int, vararg args: Any?): String {
        val locale = when (lang) {
            "en", "zh", "hi", "ar" -> if (lang == "zh") Locale.SIMPLIFIED_CHINESE else Locale(lang)
            "pt" -> Locale("pt", "BR")
            else -> Locale("es")
        }
        val config = Configuration(ctx.resources.configuration).apply { setLocale(locale) }
        val res = ctx.createConfigurationContext(config).resources
        return if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
    }

    private fun launch(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); false }

    private fun granted(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ preparar (resolver, sin efectos)

    fun missingText(ctx: Context, tool: JarvisTool, lang: String): String = when (tool) {
        JarvisTool.OPEN_APP -> s(ctx, lang, R.string.jp_which_app_should_i_open)
        JarvisTool.FLASHLIGHT -> s(ctx, lang, R.string.jp_should_i_turn_the_flashlight)
        JarvisTool.SET_ALARM -> s(ctx, lang, R.string.jp_what_time_should_the_alarm)
        JarvisTool.SET_TIMER -> s(ctx, lang, R.string.jp_how_long_should_the_timer)
        JarvisTool.CALL -> s(ctx, lang, R.string.jp_who_should_i_call)
        JarvisTool.SEND_SMS -> s(ctx, lang, R.string.jp_who_should_i_text_and)
        JarvisTool.OPEN_SETTINGS -> s(ctx, lang, R.string.jp_which_settings_i_can_open)
        JarvisTool.BRIGHTNESS -> s(ctx, lang, R.string.jp_what_brightness_give_me_a)
        JarvisTool.SCREEN_TIMEOUT -> s(ctx, lang, R.string.jp_how_many_seconds_before_the)
        JarvisTool.DND -> s(ctx, lang, R.string.jp_should_i_turn_do_not)
        JarvisTool.SCROLL -> s(ctx, lang, R.string.jp_up_or_down)
        JarvisTool.TAP -> s(ctx, lang, R.string.jp_which_text_should_i_tap)
        else -> ""
    }

    suspend fun prepare(ctx: Context, lang: String, c: JarvisCall): JarvisStep = withContext(Dispatchers.Default) {
        if (!JarvisPhoneSpec.isComplete(c)) return@withContext JarvisStep(c, problem = missingText(ctx, c.tool, lang))
        when (c.tool) {
            JarvisTool.OPEN_APP -> resolveApp(ctx, lang, c)
            JarvisTool.CALL, JarvisTool.SEND_SMS -> resolveRecipient(ctx, lang, c)
            else -> JarvisStep(c)
        }
    }

    private class AppEntry(val label: String, val pkg: String)

    private fun resolveApp(ctx: Context, lang: String, c: JarvisCall): JarvisStep {
        val q = JarvisBrain.fold(c.name.orEmpty())
        val pm = ctx.packageManager
        val apps = try {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                .distinctBy { it.pkg }
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); emptyList() }
        val exact = apps.filter { JarvisBrain.fold(it.label) == q }
        val near = if (exact.isNotEmpty()) exact else apps.filter {
            val f = JarvisBrain.fold(it.label)
            f.isNotEmpty() && (f.contains(q) || (f.length >= 3 && q.contains(f)))
        }.sortedBy { it.label.length }
        return when {
            near.isEmpty() -> JarvisStep(c, problem = s(ctx, lang, R.string.jp_i_couldn_t_find_an, c.name))
            near.size == 1 -> JarvisStep(c, label = near[0].label, target = near[0].pkg)
            else -> {
                val list = near.take(MAX_CHOICES)
                val names = list.joinToString(", ") { it.label }
                JarvisStep(c, choices = list.map { it.label to it.pkg },
                    ask = s(ctx, lang, R.string.jp_there_are_several, names))
            }
        }
    }

    private fun resolveRecipient(ctx: Context, lang: String, c: JarvisCall): JarvisStep {
        c.args["number"]?.let { n -> return JarvisStep(c, label = n, target = n) }
        val name = c.args["contact"].orEmpty()
        if (!granted(ctx, Manifest.permission.READ_CONTACTS))
            return JarvisStep(c, problem = s(ctx, lang, R.string.jp_to_look_up, name))
        val q = JarvisBrain.fold(name)
        val qWords = q.split(' ').filter { it.isNotEmpty() }
        class Hit(val name: String, val number: String, val type: String)
        val all = ArrayList<Hit>()
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL),
                null, null, null
            )?.use { cur ->
                var n = 0
                while (cur.moveToNext() && n++ < 6000) {
                    val num = JarvisPhoneSpec.cleanNumber(cur.getString(1) ?: continue) ?: continue
                    val tl = ContactsContract.CommonDataKinds.Phone.getTypeLabel(ctx.resources, cur.getInt(2), cur.getString(3)).toString()
                    all += Hit(cur.getString(0) ?: continue, num, tl)
                }
            }
        } catch (_err: SecurityException) { com.music.musicflame.data.AppLog.caught(_err);
            return JarvisStep(c, problem = s(ctx, lang, R.string.jp_i_couldn_t_read_your))
        }
        val exact = all.filter { JarvisBrain.fold(it.name) == q }
        val hits = if (exact.isNotEmpty()) exact else all.filter { h ->
            val words = JarvisBrain.fold(h.name).split(' ')
            qWords.isNotEmpty() && qWords.all { w -> words.any { it.startsWith(w) } }
        }
        val unique = hits.distinctBy { it.number }
        if (unique.isEmpty()) return JarvisStep(c, problem = s(ctx, lang, R.string.jp_i_couldn_t_find, name))
        if (unique.size == 1) return JarvisStep(c, label = unique[0].name, target = unique[0].number)
        val list = unique.take(MAX_CHOICES)
        val names = list.map { it.name }
        val choices = list.map { h -> (if (names.count { it == h.name } > 1) "${h.name} (${h.type})" else h.name) to h.number }
        val spoken = choices.joinToString(", ") { it.first }
        return JarvisStep(c, choices = choices,
            ask = s(ctx, lang, R.string.jp_i_found_several, spoken))
    }

    /** El usuario eligió una de [JarvisStep.choices]: devuelve el paso ya resuelto. */
    fun withChoice(s: JarvisStep, picked: Pair<String, String>): JarvisStep =
        JarvisStep(s.call, label = picked.first, target = picked.second)

    /** Permisos de runtime que hacen falta justo antes de ejecutar (solo cuando se usa la herramienta). */
    fun runtimePermissions(s: JarvisStep): List<String> = when (s.call.tool) {
        JarvisTool.CALL -> listOf(Manifest.permission.CALL_PHONE)
        JarvisTool.SEND_SMS -> listOf(Manifest.permission.SEND_SMS)
        else -> emptyList()
    }

    /** Permiso de contactos: se pide antes de preparar, y solo si la llamada o el SMS nombran a un contacto. */
    fun needsContactsPermission(c: JarvisCall): Boolean =
        (c.tool == JarvisTool.CALL || c.tool == JarvisTool.SEND_SMS) && c.args["number"] == null && c.args["contact"] != null

    /** Herramientas que actúan sobre la app que está debajo: la pantalla de voz se aparta antes de ejecutarlas. */
    fun needsScreenFree(tool: JarvisTool): Boolean = tool in JarvisPhoneSpec.A11Y_TOOLS

    // ------------------------------------------------------------------ deshacer

    /** Captura el estado ANTES de ejecutar. null = esta herramienta no se deshace (o no hay permiso, así que no cambiará nada). */
    fun captureUndo(ctx: Context, tool: JarvisTool): (suspend () -> Unit)? = try {
        when (tool) {
            JarvisTool.BRIGHTNESS -> if (!Settings.System.canWrite(ctx)) null else {
                val cr = ctx.contentResolver
                val b = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                val m = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                val undo: suspend () -> Unit = {
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, b)
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, m)
                }
                undo
            }
            JarvisTool.SCREEN_TIMEOUT -> if (!Settings.System.canWrite(ctx)) null else {
                val cr = ctx.contentResolver
                val before = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
                val undo: suspend () -> Unit = { Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, before) }
                undo
            }
            JarvisTool.DND -> {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (!nm.isNotificationPolicyAccessGranted) null else {
                    val before = nm.currentInterruptionFilter
                    val undo: suspend () -> Unit = { if (before != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) nm.setInterruptionFilter(before) }
                    undo
                }
            }
            else -> null
        }
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); null }

    // ------------------------------------------------------------------ ejecutar

    suspend fun execute(ctx: Context, lang: String, s: JarvisStep): PhoneResult = withContext(Dispatchers.Main.immediate) {
        val c = s.call
        val a = c.args
        fun ok(@StringRes id: Int, vararg args: Any?) = PhoneResult(true, s(ctx, lang, id, *args))
        fun no(@StringRes id: Int, vararg args: Any?) = PhoneResult(false, s(ctx, lang, id, *args))
        try {
            when (c.tool) {
                JarvisTool.OPEN_APP -> {
                    val pkg = s.target ?: return@withContext no(R.string.jp_i_don_t_know_which)
                    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                    if (i != null && launch(ctx, i)) ok(R.string.jp_opening, s.label)
                    else no(R.string.jp_i_couldn_t_open, s.label ?: s(ctx, lang, R.string.jp_that_app))
                }
                JarvisTool.FLASHLIGHT -> flashlight(ctx, lang, a["state"] ?: "toggle")
                JarvisTool.SET_ALARM -> {
                    val h = a["hour"]?.toIntOrNull() ?: return@withContext PhoneResult(false, missingText(ctx, c.tool, lang))
                    val m = a["minute"]?.toIntOrNull() ?: 0
                    val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    a["label"]?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    val hhmm = "%02d:%02d".format(h, m)
                    if (launch(ctx, i)) ok(R.string.jp_i_asked_the_clock_app, hhmm)
                    else no(R.string.jp_i_couldn_t_find_a)
                }
                JarvisTool.SET_TIMER -> {
                    val sec = a["seconds"]?.toIntOrNull() ?: return@withContext PhoneResult(false, missingText(ctx, c.tool, lang))
                    val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, sec).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    a["label"]?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    val txt = if (sec % 60 == 0) "${sec / 60} min" else "$sec s"
                    if (launch(ctx, i)) ok(R.string.jp_i_asked_the_clock_app_2, txt)
                    else no(R.string.jp_i_couldn_t_find_a_2)
                }
                JarvisTool.CALL -> {
                    val num = s.target ?: return@withContext no(R.string.jp_i_don_t_know_who)
                    if (!granted(ctx, Manifest.permission.CALL_PHONE))
                        return@withContext no(R.string.jp_i_don_t_have_permission)
                    if (launch(ctx, Intent(Intent.ACTION_CALL, Uri.fromParts("tel", num, null)))) ok(R.string.jp_calling, s.label)
                    else no(R.string.jp_i_couldn_t_start_the)
                }
                JarvisTool.SEND_SMS -> {
                    val num = s.target ?: return@withContext no(R.string.jp_i_don_t_know_who_2)
                    val text = a["text"] ?: return@withContext PhoneResult(false, missingText(ctx, c.tool, lang))
                    if (!granted(ctx, Manifest.permission.SEND_SMS))
                        return@withContext no(R.string.jp_i_don_t_have_permission_2)
                    when (val code = sendSms(ctx, num, text)) {
                        Activity.RESULT_OK -> ok(R.string.jp_i_sent_the_text_to, s.label)
                        null -> no(R.string.jp_sms_unconfirmed, s.label)
                        SmsManager.RESULT_ERROR_RADIO_OFF -> no(R.string.jp_sms_radio_off)
                        SmsManager.RESULT_ERROR_NO_SERVICE -> no(R.string.jp_sms_no_service)
                        else -> no(R.string.jp_sms_failed, code)
                    }
                }
                JarvisTool.OPEN_SETTINGS -> {
                    val page = a["page"] ?: return@withContext PhoneResult(false, missingText(ctx, c.tool, lang))
                    val action = when (page) {
                        "wifi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        "sound" -> Settings.ACTION_SOUND_SETTINGS
                        "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
                        "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                        "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                        else -> "android.settings.NOTIFICATION_SETTINGS"
                    }
                    val label = when (page) {
                        "wifi" -> "wifi"; "bluetooth" -> "bluetooth"
                        "display" -> s(ctx, lang, R.string.jp_display); "sound" -> s(ctx, lang, R.string.jp_sound)
                        "battery" -> s(ctx, lang, R.string.jp_battery); "apps" -> "apps"
                        "accessibility" -> s(ctx, lang, R.string.jp_accessibility)
                        else -> s(ctx, lang, R.string.jp_notifications)
                    }
                    if (launch(ctx, Intent(action))) ok(R.string.jp_opening_2, label)
                    else no(R.string.jp_i_couldn_t_open_that)
                }
                JarvisTool.BRIGHTNESS -> {
                    if (!Settings.System.canWrite(ctx)) return@withContext needWriteSettings(ctx, lang)
                    val cr = ctx.contentResolver
                    val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                    val target = when {
                        c.value != null -> (c.value.coerceIn(0, 100) * 255 / 100)
                        c.direction == "down" -> cur - 26
                        else -> cur + 26
                    }.coerceIn(1, 255)
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    if (Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, target)) {
                        val pct = target * 100 / 255
                        ok(R.string.jp_brightness_at, pct)
                    } else no(R.string.jp_i_couldn_t_change_the)
                }
                JarvisTool.SCREEN_TIMEOUT -> {
                    if (!Settings.System.canWrite(ctx)) return@withContext needWriteSettings(ctx, lang)
                    val sec = a["seconds"]?.toIntOrNull() ?: return@withContext PhoneResult(false, missingText(ctx, c.tool, lang))
                    if (Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000)) {
                        val txt = if (sec % 60 == 0) "${sec / 60} min" else "$sec s"
                        ok(R.string.jp_the_screen_will_turn_off, txt)
                    } else no(R.string.jp_i_couldn_t_change_the_2)
                }
                JarvisTool.DND -> {
                    val nm = ctx.getSystemService(NotificationManager::class.java)
                    if (!nm.isNotificationPolicyAccessGranted) {
                        launch(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        return@withContext no(R.string.jp_to_change_do_not_disturb)
                    }
                    val on = a["state"] == "on"
                    nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                    if (on) ok(R.string.jp_do_not_disturb_on) else ok(R.string.jp_do_not_disturb_off)
                }
                JarvisTool.BACK, JarvisTool.HOME, JarvisTool.RECENTS, JarvisTool.NOTIFICATIONS, JarvisTool.QUICK_SETTINGS,
                JarvisTool.SCROLL, JarvisTool.TAP, JarvisTool.SCREENSHOT -> accessibility(ctx, lang, s)
                else -> no(R.string.jp_that_isn_t_a_phone)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            PhoneResult(false, s(ctx, lang, R.string.jp_something_failed_with_that_action, e.javaClass.simpleName))
        }
    }

    /**
     * Manda el SMS y espera lo que responda Android por cada parte.
     * Devuelve [Activity.RESULT_OK] si salieron todas, el código del primer error, o null si no hubo
     * respuesta a tiempo. "Enviado" significa que salió del teléfono, no que el destinatario lo recibió.
     */
    private suspend fun sendSms(ctx: Context, num: String, text: String): Int? {
        val app = ctx.applicationContext
        val sms = app.getSystemService(SmsManager::class.java)
        val parts = sms.divideMessage(text)
        // Acción única por envío: una respuesta atrasada de otro SMS no puede contar para este.
        val action = "${app.packageName}.SMS_SENT.${System.nanoTime()}"
        val result = CompletableDeferred<Int>()
        var pendingParts = parts.size
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) result.complete(resultCode)
                else if (--pendingParts == 0) result.complete(Activity.RESULT_OK)
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            val sent = ArrayList<PendingIntent>(parts.size)
            for (i in 0 until parts.size) {
                sent.add(PendingIntent.getBroadcast(app, i, Intent(action).setPackage(app.packageName), PendingIntent.FLAG_IMMUTABLE))
            }
            if (parts.size > 1) sms.sendMultipartTextMessage(num, null, parts, sent, null)
            else sms.sendTextMessage(num, null, text, sent[0], null)
            return withTimeoutOrNull(30_000) { result.await() }
        } finally {
            app.unregisterReceiver(receiver)
        }
    }

    private fun needWriteSettings(ctx: Context, lang: String): PhoneResult {
        launch(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        return PhoneResult(false, s(ctx, lang, R.string.jp_for_that_i_need_the))
    }

    private suspend fun torchState(cm: CameraManager, id: String): Boolean? = withTimeoutOrNull(800) {
        suspendCancellableCoroutine { cont ->
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == id) { cm.unregisterTorchCallback(this); if (cont.isActive) cont.resume(enabled) }
                }
                override fun onTorchModeUnavailable(cameraId: String) {
                    if (cameraId == id) { cm.unregisterTorchCallback(this); if (cont.isActive) cont.resume(false) }
                }
            }
            cm.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
            cont.invokeOnCancellation { cm.unregisterTorchCallback(cb) }
        }
    }

    private suspend fun flashlight(ctx: Context, lang: String, state: String): PhoneResult {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            val ch = cm.getCameraCharacteristics(it)
            ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return PhoneResult(false, s(ctx, lang, R.string.jp_this_phone_has_no_flashlight))
        val on = when (state) { "on" -> true; "off" -> false; else -> !(torchState(cm, id) ?: false) }
        cm.setTorchMode(id, on)
        return if (on) PhoneResult(true, s(ctx, lang, R.string.jp_flashlight_on))
        else PhoneResult(true, s(ctx, lang, R.string.jp_flashlight_off))
    }

    private suspend fun accessibility(ctx: Context, lang: String, s: JarvisStep): PhoneResult {
        val c = s.call
        val switchOn = VoiceSettings(ctx).isA11yEnabled()
        val svc = JarvisAccessibilityService.instance
        if (!switchOn) return PhoneResult(false, s(ctx, lang, R.string.jp_screen_control_is_off_turn))
        if (svc == null) {
            launch(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return PhoneResult(false, s(ctx, lang, R.string.jp_jarvis_accessibility_service_isn_t))
        }
        val a = c.args
        val done: Boolean = when (c.tool) {
            JarvisTool.BACK -> svc.global("back")
            JarvisTool.HOME -> svc.global("home")
            JarvisTool.RECENTS -> svc.global("recents")
            JarvisTool.NOTIFICATIONS -> svc.global("notifications")
            JarvisTool.QUICK_SETTINGS -> svc.global("quick_settings")
            JarvisTool.SCREENSHOT -> svc.global("screenshot")
            JarvisTool.SCROLL -> svc.scroll(c.direction ?: "down")
            else -> {   // TAP
                val txt = a["text"]
                if (txt != null) svc.tapText(txt)
                else svc.tapAt(a["x"]?.toIntOrNull() ?: -1, a["y"]?.toIntOrNull() ?: -1)
            }
        }
        if (!done) return PhoneResult(false, when (c.tool) {
            JarvisTool.TAP -> if (a["text"] != null) s(ctx, lang, R.string.jp_i_didn_t_see, a["text"])
                else s(ctx, lang, R.string.jp_i_couldn_t_tap_there)
            else -> s(ctx, lang, R.string.jp_the_system_didn_t_accept)
        })
        return PhoneResult(true, when (c.tool) {
            JarvisTool.BACK -> s(ctx, lang, R.string.jp_back); JarvisTool.HOME -> s(ctx, lang, R.string.jp_home)
            JarvisTool.RECENTS -> s(ctx, lang, R.string.jp_recent_apps)
            JarvisTool.NOTIFICATIONS -> s(ctx, lang, R.string.jp_notifications_2)
            JarvisTool.QUICK_SETTINGS -> s(ctx, lang, R.string.jp_quick_settings)
            JarvisTool.SCREENSHOT -> s(ctx, lang, R.string.jp_screenshot_requested)
            JarvisTool.SCROLL -> if (c.direction == "up") s(ctx, lang, R.string.jp_scrolled_up) else s(ctx, lang, R.string.jp_scrolled_down)
            else -> s(ctx, lang, R.string.jp_done_i_tapped_it)
        })
    }
}
