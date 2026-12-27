package com.music.musicflame.data

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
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
import com.music.musicflame.voice.JarvisAccessibilityService
import com.music.musicflame.voice.VoiceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Resultado de una herramienta de teléfono. [ok] = false → Jarvis NO debe decir que lo hizo. */
class PhoneResult(val ok: Boolean, val line: String)

/**
 * Ejecuta las herramientas de teléfono de [JarvisTool] (nivel 1, 2 y 3). Cada herramienta mapea a código fijo;
 * jamás se ejecuta texto del modelo. Si falta un permiso se dice claro y se abre la pantalla para concederlo.
 */
object JarvisPhone {
    private const val MAX_CHOICES = 5

    private fun t(lang: String, es: String, en: String, pt: String, zh: String, hi: String, ar: String) =
        JarvisLang.pick(lang, es, en, pt, zh, hi, ar)

    private fun launch(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); false }

    private fun granted(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ preparar (resolver, sin efectos)

    fun missingText(tool: JarvisTool, lang: String): String = when (tool) {
        JarvisTool.OPEN_APP -> t(lang, "¿Qué app quieres abrir?", "Which app should I open?", "Qual app você quer abrir?", "要打开哪个应用？", "कौन-सा ऐप खोलूँ?", "أي تطبيق تريد فتحه؟")
        JarvisTool.FLASHLIGHT -> t(lang, "¿Enciendo o apago la linterna?", "Should I turn the flashlight on or off?", "Ligo ou desligo a lanterna?", "打开还是关闭手电筒？", "टॉर्च चालू करूँ या बंद?", "هل أشغّل المصباح أم أطفئه؟")
        JarvisTool.SET_ALARM -> t(lang, "¿A qué hora pongo la alarma?", "What time should the alarm be?", "Para que horas coloco o alarme?", "闹钟设在几点？", "अलार्म कितने बजे का लगाऊँ?", "في أي وقت أضبط المنبّه؟")
        JarvisTool.SET_TIMER -> t(lang, "¿De cuánto tiempo es el temporizador?", "How long should the timer be?", "De quanto tempo é o timer?", "计时器要多长时间？", "टाइमर कितनी देर का हो?", "ما مدة المؤقّت؟")
        JarvisTool.CALL -> t(lang, "¿A quién llamo?", "Who should I call?", "Para quem eu ligo?", "打给谁？", "किसे कॉल करूँ?", "بمن أتصل؟")
        JarvisTool.SEND_SMS -> t(lang, "¿A quién se lo mando y qué digo?", "Who should I text and what should it say?", "Para quem mando e o que digo?", "发给谁，内容是什么？", "किसे भेजूँ और क्या लिखूँ?", "لمن أرسلها وماذا أكتب؟")
        JarvisTool.OPEN_SETTINGS -> t(lang, "¿Qué ajustes quieres abrir? Puedo abrir wifi, bluetooth, pantalla, sonido, batería, apps, accesibilidad o notificaciones.", "Which settings? I can open wifi, bluetooth, display, sound, battery, apps, accessibility or notifications.", "Quais ajustes? Posso abrir wifi, bluetooth, tela, som, bateria, apps, acessibilidade ou notificações.", "要打开哪项设置？我可以打开 Wi-Fi、蓝牙、显示、声音、电池、应用、无障碍或通知。", "कौन-सी सेटिंग खोलूँ? मैं वाई-फ़ाई, ब्लूटूथ, डिस्प्ले, ध्वनि, बैटरी, ऐप, सुलभता या सूचनाएँ खोल सकता हूँ।", "أي إعدادات تريد؟ يمكنني فتح الواي فاي أو البلوتوث أو الشاشة أو الصوت أو البطارية أو التطبيقات أو إمكانية الوصول أو الإشعارات.")
        JarvisTool.BRIGHTNESS -> t(lang, "¿Qué brillo quieres? Dime un porcentaje, o si lo subo o lo bajo.", "What brightness? Give me a percentage, or say up or down.", "Qual brilho? Diga uma porcentagem, ou se aumento ou diminuo.", "要多亮？说一个百分比，或者调高、调低。", "कितनी चमक चाहिए? प्रतिशत बताइए, या बढ़ाऊँ/घटाऊँ?", "ما السطوع المطلوب؟ قل نسبة مئوية، أو هل أرفعه أم أخفضه.")
        JarvisTool.SCREEN_TIMEOUT -> t(lang, "¿Cuántos segundos debe tardar la pantalla en apagarse?", "How many seconds before the screen turns off?", "Quantos segundos até a tela apagar?", "屏幕多少秒后关闭？", "स्क्रीन कितने सेकंड बाद बंद हो?", "بعد كم ثانية تنطفئ الشاشة؟")
        JarvisTool.DND -> t(lang, "¿Activo o desactivo No molestar?", "Should I turn Do Not Disturb on or off?", "Ativo ou desativo o Não perturbe?", "开启还是关闭勿扰模式？", "‘परेशान न करें’ चालू करूँ या बंद?", "هل أفعّل «عدم الإزعاج» أم أوقفه؟")
        JarvisTool.SCROLL -> t(lang, "¿Hacia arriba o hacia abajo?", "Up or down?", "Para cima ou para baixo?", "向上还是向下？", "ऊपर या नीचे?", "للأعلى أم للأسفل؟")
        JarvisTool.TAP -> t(lang, "¿Qué texto toco en la pantalla?", "Which text should I tap on the screen?", "Qual texto eu toco na tela?", "要点击屏幕上的哪个文字？", "स्क्रीन पर किस टेक्स्ट पर टैप करूँ?", "على أي نص أنقر في الشاشة؟")
        else -> ""
    }

    suspend fun prepare(ctx: Context, lang: String, c: JarvisCall): JarvisStep = withContext(Dispatchers.Default) {
        if (!JarvisPhoneSpec.isComplete(c)) return@withContext JarvisStep(c, problem = missingText(c.tool, lang))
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
            near.isEmpty() -> JarvisStep(c, problem = t(lang, "No encontré una app llamada «${c.name}».", "I couldn't find an app called «${c.name}».", "Não encontrei um app chamado «${c.name}».", "找不到名为“${c.name}”的应用。", "«${c.name}» नाम का ऐप नहीं मिला।", "لم أجد تطبيقًا باسم «${c.name}»."))
            near.size == 1 -> JarvisStep(c, label = near[0].label, target = near[0].pkg)
            else -> {
                val list = near.take(MAX_CHOICES)
                val names = list.joinToString(", ") { it.label }
                JarvisStep(c, choices = list.map { it.label to it.pkg },
                    ask = t(lang, "Hay varias: $names. ¿Cuál abro?", "There are several: $names. Which one?", "Há vários: $names. Qual eu abro?", "有多个：$names。打开哪个？", "कई हैं: $names। कौन-सा खोलूँ?", "هناك عدة: $names. أيّها أفتح؟"))
            }
        }
    }

    private fun resolveRecipient(ctx: Context, lang: String, c: JarvisCall): JarvisStep {
        c.args["number"]?.let { n -> return JarvisStep(c, label = n, target = n) }
        val name = c.args["contact"].orEmpty()
        if (!granted(ctx, Manifest.permission.READ_CONTACTS))
            return JarvisStep(c, problem = t(lang, "Para buscar a «$name» necesito el permiso de contactos. Puedes darlo en los ajustes de la app, o dime el número.",
                "To look up «$name» I need the contacts permission. You can grant it in the app settings, or tell me the number.",
                "Para procurar «$name» preciso da permissão de contatos. Você pode dar nos ajustes do app, ou me diga o número.", "查找“$name”需要通讯录权限。可在应用设置中授权，或直接告诉我号码。", "«$name» को ढूँढने के लिए संपर्क अनुमति चाहिए। ऐप सेटिंग्स में दें, या नंबर बताइए।", "للبحث عن «$name» أحتاج إذن جهات الاتصال. امنحه من إعدادات التطبيق، أو أخبرني بالرقم."))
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
            return JarvisStep(c, problem = t(lang, "No pude leer tus contactos.", "I couldn't read your contacts.", "Não consegui ler seus contatos.", "无法读取通讯录。", "आपके संपर्क पढ़ नहीं पाया।", "تعذّرت قراءة جهات اتصالك."))
        }
        val exact = all.filter { JarvisBrain.fold(it.name) == q }
        val hits = if (exact.isNotEmpty()) exact else all.filter { h ->
            val words = JarvisBrain.fold(h.name).split(' ')
            qWords.isNotEmpty() && qWords.all { w -> words.any { it.startsWith(w) } }
        }
        val unique = hits.distinctBy { it.number }
        if (unique.isEmpty()) return JarvisStep(c, problem = t(lang, "No encontré a «$name» en tus contactos.", "I couldn't find «$name» in your contacts.", "Não encontrei «$name» nos seus contatos.", "通讯录中找不到“$name”。", "आपके संपर्कों में «$name» नहीं मिला।", "لم أجد «$name» في جهات اتصالك."))
        if (unique.size == 1) return JarvisStep(c, label = unique[0].name, target = unique[0].number)
        val list = unique.take(MAX_CHOICES)
        val names = list.map { it.name }
        val choices = list.map { h -> (if (names.count { it == h.name } > 1) "${h.name} (${h.type})" else h.name) to h.number }
        val spoken = choices.joinToString(", ") { it.first }
        return JarvisStep(c, choices = choices,
            ask = t(lang, "Encontré varios: $spoken. ¿A cuál?", "I found several: $spoken. Which one?", "Encontrei vários: $spoken. Qual?", "找到多个：$spoken。是哪一个？", "कई मिले: $spoken। किसे?", "وجدت عدة: $spoken. أيّهم؟"))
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
        fun ok(es: String, en: String, pt: String, zh: String, hi: String, ar: String) =
            PhoneResult(true, t(lang, es, en, pt, zh, hi, ar))
        fun no(es: String, en: String, pt: String, zh: String, hi: String, ar: String) =
            PhoneResult(false, t(lang, es, en, pt, zh, hi, ar))
        try {
            when (c.tool) {
                JarvisTool.OPEN_APP -> {
                    val pkg = s.target ?: return@withContext no("No sé cuál app abrir.", "I don't know which app to open.", "Não sei qual app abrir.", "我不知道要打开哪个应用。", "पता नहीं कौन-सा ऐप खोलना है।", "لا أعرف أي تطبيق أفتح.")
                    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                    if (i != null && launch(ctx, i)) ok("Abriendo ${s.label}", "Opening ${s.label}", "Abrindo ${s.label}", "正在打开 ${s.label}", "${s.label} खोल रहा हूँ", "جارٍ فتح ${s.label}")
                    else no("No pude abrir ${s.label ?: "esa app"}.", "I couldn't open ${s.label ?: "that app"}.", "Não consegui abrir ${s.label ?: "esse app"}.", "无法打开 ${s.label ?: "该应用"}。", "${s.label ?: "वह ऐप"} नहीं खोल पाया।", "تعذّر فتح ${s.label ?: "ذلك التطبيق"}.")
                }
                JarvisTool.FLASHLIGHT -> flashlight(ctx, lang, a["state"] ?: "toggle")
                JarvisTool.SET_ALARM -> {
                    val h = a["hour"]?.toIntOrNull() ?: return@withContext no(missingText(c.tool, "es"), missingText(c.tool, "en"), missingText(c.tool, "pt"), missingText(c.tool, "zh"), missingText(c.tool, "hi"), missingText(c.tool, "ar"))
                    val m = a["minute"]?.toIntOrNull() ?: 0
                    val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    a["label"]?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    val hhmm = "%02d:%02d".format(h, m)
                    if (launch(ctx, i)) ok("Le pedí al reloj la alarma de las $hhmm", "I asked the clock app for the $hhmm alarm", "Pedi ao relógio o alarme das $hhmm", "已让时钟应用设置 $hhmm 的闹钟", "घड़ी ऐप से $hhmm का अलार्म लगाने को कहा", "طلبت من تطبيق الساعة ضبط منبّه $hhmm")
                    else no("No encontré una app de reloj para poner la alarma.", "I couldn't find a clock app to set the alarm.", "Não encontrei um app de relógio para o alarme.", "找不到可设置闹钟的时钟应用。", "अलार्म लगाने के लिए घड़ी ऐप नहीं मिला।", "لم أجد تطبيق ساعة لضبط المنبّه.")
                }
                JarvisTool.SET_TIMER -> {
                    val sec = a["seconds"]?.toIntOrNull() ?: return@withContext no(missingText(c.tool, "es"), missingText(c.tool, "en"), missingText(c.tool, "pt"), missingText(c.tool, "zh"), missingText(c.tool, "hi"), missingText(c.tool, "ar"))
                    val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, sec).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    a["label"]?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    val txt = if (sec % 60 == 0) "${sec / 60} min" else "$sec s"
                    if (launch(ctx, i)) ok("Le pedí al reloj un temporizador de $txt", "I asked the clock app for a $txt timer", "Pedi ao relógio um timer de $txt", "已让时钟应用设置 $txt 的计时器", "घड़ी ऐप से $txt का टाइमर लगाने को कहा", "طلبت من تطبيق الساعة مؤقّتًا لمدة $txt")
                    else no("No encontré una app de reloj para el temporizador.", "I couldn't find a clock app for the timer.", "Não encontrei um app de relógio para o timer.", "找不到可设置计时器的时钟应用。", "टाइमर के लिए घड़ी ऐप नहीं मिला।", "لم أجد تطبيق ساعة للمؤقّت.")
                }
                JarvisTool.CALL -> {
                    val num = s.target ?: return@withContext no("No sé a quién llamar.", "I don't know who to call.", "Não sei para quem ligar.", "我不知道要打给谁。", "पता नहीं किसे कॉल करना है।", "لا أعرف بمن أتصل.")
                    if (!granted(ctx, Manifest.permission.CALL_PHONE))
                        return@withContext no("No tengo permiso para llamar. Puedes darlo en los ajustes de la app.", "I don't have permission to place calls. You can grant it in the app settings.", "Não tenho permissão para ligar. Você pode dar nos ajustes do app.", "没有拨打电话的权限。可在应用设置中授权。", "कॉल की अनुमति नहीं है। ऐप सेटिंग्स में दें।", "ليس لدي إذن الاتصال. امنحه من إعدادات التطبيق.")
                    if (launch(ctx, Intent(Intent.ACTION_CALL, Uri.fromParts("tel", num, null)))) ok("Llamando a ${s.label}", "Calling ${s.label}", "Ligando para ${s.label}", "正在呼叫 ${s.label}", "${s.label} को कॉल कर रहा हूँ", "جارٍ الاتصال بـ ${s.label}")
                    else no("No pude iniciar la llamada.", "I couldn't start the call.", "Não consegui iniciar a ligação.", "无法发起通话。", "कॉल शुरू नहीं हो पाई।", "تعذّر بدء المكالمة.")
                }
                JarvisTool.SEND_SMS -> {
                    val num = s.target ?: return@withContext no("No sé a quién mandarlo.", "I don't know who to text.", "Não sei para quem mandar.", "我不知道要发给谁。", "पता नहीं किसे भेजना है।", "لا أعرف لمن أرسلها.")
                    val text = a["text"] ?: return@withContext no(missingText(c.tool, "es"), missingText(c.tool, "en"), missingText(c.tool, "pt"), missingText(c.tool, "zh"), missingText(c.tool, "hi"), missingText(c.tool, "ar"))
                    if (!granted(ctx, Manifest.permission.SEND_SMS))
                        return@withContext no("No tengo permiso para mandar SMS. Puedes darlo en los ajustes de la app.", "I don't have permission to send texts. You can grant it in the app settings.", "Não tenho permissão para mandar SMS. Você pode dar nos ajustes do app.", "没有发送短信的权限。可在应用设置中授权。", "SMS भेजने की अनुमति नहीं है। ऐप सेटिंग्स में दें।", "ليس لدي إذن إرسال الرسائل. امنحه من إعدادات التطبيق.")
                    val sms = ctx.getSystemService(SmsManager::class.java)
                    val parts = sms.divideMessage(text)
                    if (parts.size > 1) sms.sendMultipartTextMessage(num, null, parts, null, null) else sms.sendTextMessage(num, null, text, null, null)
                    ok("Mandé el SMS a ${s.label}", "I sent the text to ${s.label}", "Mandei o SMS para ${s.label}", "短信已发送给 ${s.label}", "${s.label} को SMS भेज दिया", "أرسلت الرسالة إلى ${s.label}")
                }
                JarvisTool.OPEN_SETTINGS -> {
                    val page = a["page"] ?: return@withContext no(missingText(c.tool, "es"), missingText(c.tool, "en"), missingText(c.tool, "pt"), missingText(c.tool, "zh"), missingText(c.tool, "hi"), missingText(c.tool, "ar"))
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
                        "display" -> t(lang, "pantalla", "display", "tela", "显示", "डिस्प्ले", "الشاشة"); "sound" -> t(lang, "sonido", "sound", "som", "声音", "ध्वनि", "الصوت")
                        "battery" -> t(lang, "batería", "battery", "bateria", "电池", "बैटरी", "البطارية"); "apps" -> "apps"
                        "accessibility" -> t(lang, "accesibilidad", "accessibility", "acessibilidade", "无障碍", "सुलभता", "إمكانية الوصول")
                        else -> t(lang, "notificaciones", "notifications", "notificações", "通知", "सूचना", "الإشعارات")
                    }
                    if (launch(ctx, Intent(action))) ok("Abriendo los ajustes de $label", "Opening $label settings", "Abrindo os ajustes de $label", "正在打开${label}设置", "$label सेटिंग खोल रहा हूँ", "جارٍ فتح إعدادات $label")
                    else no("No pude abrir esa pantalla de ajustes.", "I couldn't open that settings screen.", "Não consegui abrir essa tela de ajustes.", "无法打开该设置页面。", "वह सेटिंग स्क्रीन नहीं खोल पाया।", "تعذّر فتح شاشة الإعدادات تلك.")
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
                        ok("Brillo al $pct%", "Brightness at $pct%", "Brilho em $pct%", "亮度 $pct%", "चमक $pct% पर", "السطوع $pct%")
                    } else no("No pude cambiar el brillo.", "I couldn't change the brightness.", "Não consegui mudar o brilho.", "无法调整亮度。", "चमक नहीं बदल पाया।", "تعذّر تغيير السطوع.")
                }
                JarvisTool.SCREEN_TIMEOUT -> {
                    if (!Settings.System.canWrite(ctx)) return@withContext needWriteSettings(ctx, lang)
                    val sec = a["seconds"]?.toIntOrNull() ?: return@withContext no(missingText(c.tool, "es"), missingText(c.tool, "en"), missingText(c.tool, "pt"), missingText(c.tool, "zh"), missingText(c.tool, "hi"), missingText(c.tool, "ar"))
                    if (Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000)) {
                        val txt = if (sec % 60 == 0) "${sec / 60} min" else "$sec s"
                        ok("La pantalla se apagará a los $txt", "The screen will turn off after $txt", "A tela vai apagar em $txt", "屏幕将在 $txt 后关闭", "स्क्रीन $txt बाद बंद होगी", "ستنطفئ الشاشة بعد $txt")
                    } else no("No pude cambiar el tiempo de pantalla.", "I couldn't change the screen timeout.", "Não consegui mudar o tempo de tela.", "无法更改屏幕超时时间。", "स्क्रीन टाइमआउट नहीं बदल पाया।", "تعذّر تغيير مهلة الشاشة.")
                }
                JarvisTool.DND -> {
                    val nm = ctx.getSystemService(NotificationManager::class.java)
                    if (!nm.isNotificationPolicyAccessGranted) {
                        launch(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        return@withContext no("Para cambiar No molestar necesito acceso a esa configuración. Te abrí la pantalla para que lo des.",
                            "To change Do Not Disturb I need access to that setting. I opened the screen so you can grant it.",
                            "Para mudar o Não perturbe preciso de acesso a essa configuração. Abri a tela para você dar.", "更改勿扰模式需要相应权限。我已打开页面供你授权。", "‘परेशान न करें’ बदलने के लिए उस सेटिंग की पहुँच चाहिए। अनुमति देने के लिए स्क्रीन खोल दी है।", "لتغيير «عدم الإزعاج» أحتاج الوصول إلى ذلك الإعداد. فتحت لك الشاشة لتمنحه.")
                    }
                    val on = a["state"] == "on"
                    nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                    if (on) ok("No molestar activado", "Do Not Disturb on", "Não perturbe ativado", "勿扰模式已开启", "‘परेशान न करें’ चालू", "وضع عدم الإزعاج مفعّل") else ok("No molestar desactivado", "Do Not Disturb off", "Não perturbe desativado", "勿扰模式已关闭", "‘परेशान न करें’ बंद", "وضع عدم الإزعاج متوقف")
                }
                JarvisTool.BACK, JarvisTool.HOME, JarvisTool.RECENTS, JarvisTool.NOTIFICATIONS, JarvisTool.QUICK_SETTINGS,
                JarvisTool.SCROLL, JarvisTool.TAP, JarvisTool.SCREENSHOT -> accessibility(ctx, lang, s)
                else -> no("Esa herramienta no es de teléfono.", "That isn't a phone tool.", "Essa ferramenta não é de telefone.", "这不是手机功能。", "यह फ़ोन का टूल नहीं है।", "هذه ليست أداة خاصة بالهاتف.")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            PhoneResult(false, t(lang, "Algo falló con esa acción (${e.javaClass.simpleName}).", "Something failed with that action (${e.javaClass.simpleName}).", "Algo deu errado com essa ação (${e.javaClass.simpleName}).", "该操作出错了（${e.javaClass.simpleName}）。", "उस काम में कुछ गड़बड़ हुई (${e.javaClass.simpleName})।", "حدث خطأ في هذا الإجراء (${e.javaClass.simpleName})."))
        }
    }

    private fun needWriteSettings(ctx: Context, lang: String): PhoneResult {
        launch(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        return PhoneResult(false, t(lang, "Para eso necesito el permiso de modificar los ajustes del sistema. Te abrí la pantalla para que lo des.",
            "For that I need the permission to modify system settings. I opened the screen so you can grant it.",
            "Para isso preciso da permissão de modificar os ajustes do sistema. Abri a tela para você dar.", "这需要修改系统设置的权限。我已打开页面供你授权。", "इसके लिए सिस्टम सेटिंग बदलने की अनुमति चाहिए। देने के लिए स्क्रीन खोल दी है।", "لهذا أحتاج إذن تعديل إعدادات النظام. فتحت لك الشاشة لتمنحه."))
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
        } ?: return PhoneResult(false, t(lang, "Este teléfono no tiene linterna disponible.", "This phone has no flashlight available.", "Este telefone não tem lanterna disponível.", "本机没有可用的手电筒。", "इस फ़ोन में टॉर्च उपलब्ध नहीं है।", "لا يتوفر مصباح في هذا الهاتف."))
        val on = when (state) { "on" -> true; "off" -> false; else -> !(torchState(cm, id) ?: false) }
        cm.setTorchMode(id, on)
        return if (on) PhoneResult(true, t(lang, "Linterna encendida", "Flashlight on", "Lanterna ligada", "手电筒已打开", "टॉर्च चालू", "المصباح مشغّل"))
        else PhoneResult(true, t(lang, "Linterna apagada", "Flashlight off", "Lanterna desligada", "手电筒已关闭", "टॉर्च बंद", "المصباح مطفأ"))
    }

    private suspend fun accessibility(ctx: Context, lang: String, s: JarvisStep): PhoneResult {
        val c = s.call
        val switchOn = VoiceSettings(ctx).isA11yEnabled()
        val svc = JarvisAccessibilityService.instance
        if (!switchOn) return PhoneResult(false, t(lang,
            "El control de la pantalla está apagado. Actívalo en Ajustes, IA, Control de pantalla de Jarvis.",
            "Screen control is off. Turn it on in Settings, AI, Jarvis screen control.",
            "O controle da tela está desligado. Ative em Ajustes, IA, Controle de tela do Jarvis.", "屏幕控制已关闭。请在“设置 > AI > Jarvis 屏幕控制”中开启。", "स्क्रीन कंट्रोल बंद है। सेटिंग्स, AI, Jarvis स्क्रीन कंट्रोल में चालू करें।", "التحكم بالشاشة متوقف. فعّله من الإعدادات، الذكاء الاصطناعي، تحكم Jarvis بالشاشة."))
        if (svc == null) {
            launch(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return PhoneResult(false, t(lang,
                "El servicio de Accesibilidad de Jarvis no está activo. Te abrí Ajustes de Accesibilidad para que lo enciendas.",
                "Jarvis' Accessibility service isn't active. I opened Accessibility settings so you can turn it on.",
                "O serviço de Acessibilidade do Jarvis não está ativo. Abri os ajustes de Acessibilidade para você ligar.", "Jarvis 的无障碍服务未启用。我已打开无障碍设置供你开启。", "Jarvis की सुलभता सेवा चालू नहीं है। चालू करने के लिए सुलभता सेटिंग खोल दी है।", "خدمة إمكانية الوصول لـ Jarvis غير مفعّلة. فتحت لك إعدادات إمكانية الوصول لتشغيلها."))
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
            JarvisTool.TAP -> if (a["text"] != null) t(lang, "No vi «${a["text"]}» en la pantalla.", "I didn't see «${a["text"]}» on the screen.", "Não vi «${a["text"]}» na tela.", "屏幕上没看到“${a["text"]}”。", "स्क्रीन पर «${a["text"]}» नहीं दिखा।", "لم أرَ «${a["text"]}» على الشاشة.")
                else t(lang, "No pude tocar ahí.", "I couldn't tap there.", "Não consegui tocar ali.", "无法点击那里。", "वहाँ टैप नहीं कर पाया।", "تعذّر النقر هناك.")
            else -> t(lang, "El sistema no aceptó esa acción.", "The system didn't accept that action.", "O sistema não aceitou essa ação.", "系统未接受该操作。", "सिस्टम ने वह काम स्वीकार नहीं किया।", "لم يقبل النظام ذلك الإجراء.")
        })
        return PhoneResult(true, when (c.tool) {
            JarvisTool.BACK -> t(lang, "Atrás", "Back", "Voltar", "返回", "पीछे", "رجوع"); JarvisTool.HOME -> t(lang, "Inicio", "Home", "Início", "主屏幕", "होम", "الرئيسية")
            JarvisTool.RECENTS -> t(lang, "Apps recientes", "Recent apps", "Apps recentes", "最近应用", "हाल के ऐप", "التطبيقات الأخيرة")
            JarvisTool.NOTIFICATIONS -> t(lang, "Notificaciones", "Notifications", "Notificações", "通知", "सूचनाएँ", "الإشعارات")
            JarvisTool.QUICK_SETTINGS -> t(lang, "Ajustes rápidos", "Quick settings", "Ajustes rápidos", "快捷设置", "त्वरित सेटिंग्स", "الإعدادات السريعة")
            JarvisTool.SCREENSHOT -> t(lang, "Captura pedida", "Screenshot requested", "Captura pedida", "已请求截图", "स्क्रीनशॉट का अनुरोध किया", "طُلبت لقطة الشاشة")
            JarvisTool.SCROLL -> if (c.direction == "up") t(lang, "Desplazado hacia arriba", "Scrolled up", "Rolado para cima", "已向上滚动", "ऊपर स्क्रॉल किया", "تم التمرير للأعلى") else t(lang, "Desplazado hacia abajo", "Scrolled down", "Rolado para baixo", "已向下滚动", "नीचे स्क्रॉल किया", "تم التمرير للأسفل")
            else -> t(lang, "Listo, toqué ahí", "Done, I tapped it", "Pronto, toquei", "好了，已点击", "हो गया, टैप कर दिया", "تم، نقرت هناك")
        })
    }
}
