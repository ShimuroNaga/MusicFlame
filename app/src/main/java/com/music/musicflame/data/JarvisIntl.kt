package com.music.musicflame.data

/**
 * Órdenes de fábrica SIN IA en chino, hindi y árabe, y nombres de presets del ecualizador.
 * Sin dependencias de Android. Las órdenes cortas exigen que la frase COMPLETA coincida, para no
 * confundir el título de una canción con una orden.
 */
object JarvisIntl {
    enum class Control { PAUSE, RESUME, NEXT, PREVIOUS }
    enum class Talk { THANKS, UNDO, NOW_PLAYING, PLAYLISTS }

    private val RE_HAN = Regex("\\p{IsHan}")

    /** [JarvisBrain.fold] + variantes habituales del reconocedor (nukta, ى/ي, ة/ه, dígitos, chino sin espacios). */
    fun norm(s: String): String {
        var t = JarvisBrain.fold(s).replace("\u093C", "").replace('ى', 'ي').replace('ة', 'ه')
        t = buildString { for (c in t) append(if (c.isDigit()) c.digitToInt().toString() else c.toString()) }
        return if (RE_HAN.containsMatchIn(t)) t.replace(" ", "") else t
    }

    private fun set(vararg w: String) = w.map { norm(it) }.toSet()

    private val COURTESY = listOf("请", "帮我", "一下", "吧", "jarvis", "कृपया", "ज़रा", "من فضلك", "لو سمحت").map { norm(it) }

    private fun bare(text: String): String {
        var t = norm(text)
        for (c in COURTESY) t = if (RE_HAN.containsMatchIn(c)) t.replace(c, "") else " $t ".replace(" $c ", " ").trim()
        return t.trim()
    }

    private val PAUSE = set("暂停", "暂停播放", "暂停音乐", "停止播放", "停", "रोको", "रोक दो", "गाना रोको", "संगीत रोको", "पॉज़", "पॉज़ करो", "أوقف", "أوقف الموسيقى", "إيقاف", "إيقاف مؤقت", "توقف")
    private val RESUME = set("继续", "继续播放", "恢复播放", "播放", "चलाओ", "जारी रखो", "फिर से चलाओ", "बजाओ", "استمر", "تابع", "استئناف", "شغل", "أكمل")
    private val NEXT = set("下一首", "下一曲", "下一个", "切歌", "换一首", "跳过", "अगला", "अगला गाना", "अगला गाना चलाओ", "التالي", "الأغنية التالية", "التالية", "تخطى")
    private val PREVIOUS = set("上一首", "上一曲", "上一个", "पिछला", "पिछला गाना", "पिछला गाना चलाओ", "السابق", "الأغنية السابقة", "السابقة")
    private val THANKS = set("谢谢", "再见", "没事了", "धन्यवाद", "शुक्रिया", "अलविदा", "बस इतना ही", "شكرا", "مع السلامة", "وداعا")
    private val UNDO = set("撤销", "撤消", "取消刚才的操作", "पूर्ववत करो", "वापस करो", "تراجع", "ألغ آخر إجراء")
    private val NOW = set("现在播放的是什么", "这是什么歌", "现在放的是什么", "कौन सा गाना चल रहा है", "क्या चल रहा है", "ما الذي يعمل الآن", "ما هذه الأغنية", "ماذا يعمل الآن")
    private val LISTS = set("我的播放列表", "有哪些播放列表", "मेरी प्लेलिस्ट", "कौन सी प्लेलिस्ट हैं", "قوائمي", "قوائم التشغيل", "ما قوائم التشغيل")

    fun control(text: String): Control? = bare(text).let {
        when (it) { in PAUSE -> Control.PAUSE; in RESUME -> Control.RESUME; in NEXT -> Control.NEXT; in PREVIOUS -> Control.PREVIOUS; else -> null }
    }

    fun talk(text: String): Talk? = bare(text).let {
        when (it) { in THANKS -> Talk.THANKS; in UNDO -> Talk.UNDO; in NOW -> Talk.NOW_PLAYING; in LISTS -> Talk.PLAYLISTS; else -> null }
    }

    private val VOL_UP = set("大声点", "大声一点", "调大音量", "音量调大", "增大音量", "提高音量", "आवाज़ बढ़ाओ", "आवाज़ तेज़ करो", "वॉल्यूम बढ़ाओ", "ارفع الصوت", "علي الصوت", "زد الصوت")
    private val VOL_DOWN = set("小声点", "小声一点", "调小音量", "音量调小", "减小音量", "降低音量", "आवाज़ कम करो", "आवाज़ घटाओ", "वॉल्यूम कम करो", "اخفض الصوت", "وطي الصوت", "قلل الصوت")
    private val VOL_WORD = set("音量", "आवाज़", "वॉल्यूम", "الصوت")
    private val TIMER_WORD = set("定时", "后停止", "后关闭", "后暂停", "计时", "睡眠", "टाइमर", "बाद बंद", "مؤقت", "مؤقت النوم", "أوقف", "إيقاف", "نم")
    private val CANCEL_WORD = set("取消", "关闭", "रद्द", "हटाओ", "बंद करो", "ألغ", "إلغاء", "أوقف")
    private val TIMER_NAME = set("定时", "定时器", "计时器", "टाइमर", "المؤقت", "مؤقت")
    private val RE_MINUTES = Regex("([0-9]{1,3}|[零一二两三四五六七八九十百]{1,4}) ?(分钟|分|मिनट|دقيقه|دقايق|دقايقه|دقائق)")
    private val RE_NUMBER = Regex("[0-9]{1,3}")

    /** 十 = 10, 二十五 = 25, 一百 = 100. */
    fun number(s: String): Int? {
        s.toIntOrNull()?.let { return it }
        val digits = "零一二三四五六七八九"
        var total = 0; var current = 0
        for (c in s) {
            val d = if (c == '两') 2 else digits.indexOf(c)
            when {
                d >= 0 -> current = d
                c == '十' -> { total += (if (current == 0) 1 else current) * 10; current = 0 }
                c == '百' -> { total += (if (current == 0) 1 else current) * 100; current = 0 }
                else -> return null
            }
        }
        return total + current
    }

    /** Volumen, temporizador de sueño y ecualizador (lo demás va por [control] y [talk]). */
    fun quickCall(text: String): JarvisCall? {
        val t = bare(text)
        if (t.isEmpty() || t.length > 60) return null
        control(t)?.let {
            return JarvisCall(when (it) { Control.PAUSE -> JarvisTool.PAUSE; Control.RESUME -> JarvisTool.RESUME; Control.NEXT -> JarvisTool.NEXT; Control.PREVIOUS -> JarvisTool.PREVIOUS })
        }
        if (t in VOL_UP) return JarvisCall(JarvisTool.VOLUME, direction = "up")
        if (t in VOL_DOWN) return JarvisCall(JarvisTool.VOLUME, direction = "down")
        val timerNamed = TIMER_NAME.any { it in t }
        val minutes = RE_MINUTES.find(t)?.let { number(it.groupValues[1]) }
        if (minutes != null && minutes > 0 && TIMER_WORD.any { it in t }) return JarvisCall(JarvisTool.SLEEP_TIMER, value = minutes)
        if (minutes == null && timerNamed && CANCEL_WORD.any { it in t }) return JarvisCall(JarvisTool.CANCEL_SLEEP_TIMER)
        if (VOL_WORD.any { it in t }) RE_NUMBER.find(t)?.value?.toIntOrNull()?.takeIf { it <= 100 }
            ?.let { return JarvisCall(JarvisTool.VOLUME, value = it) }
        if (EQ_WORD.any { it in t }) presetId(t)?.let { return JarvisCall(JarvisTool.EQ_PRESET, name = it) }
        return null
    }

    private val PLAYLIST_WORD = set("播放列表", "歌单", "प्लेलिस्ट", "قائمه تشغيل", "قائمه")
    private val RANDOM_WORD = set("随机", "रैंडम", "कोई भी", "عشوايي", "عشوائي", "عشوائيه")
    private val MAKE_WORD = set("创建", "建", "做", "生成", "来", "बनाओ", "बना दो", "أنشئ", "اصنع", "اعمل", "سوي")

    /** "crea una playlist aleatoria de N canciones" → cuántas canciones; null si no es ese pedido. */
    fun randomPlaylistCount(text: String): Int? {
        val t = bare(text)
        if (PLAYLIST_WORD.none { it in t } || RANDOM_WORD.none { it in t } || MAKE_WORD.none { it in t }) return null
        return Regex("([0-9]{1,3}|[两二三四五六七八九十百]{1,4}) ?(首|गाने|गानों|اغنيه|اغاني)").find(t)?.let { number(it.groupValues[1]) } ?: 20
    }

    private val ZH_PLAY = Regex("^(?:请|帮我)?(?:播放|放一下|我想听|来一首)\\s*(.+)$")
    private val HI_PLAY = Regex("^(.+?)\\s+(?:चलाओ|बजाओ|सुनाओ|चला दो|बजा दो)$")
    private val AR_PLAY = Regex("^(?:شغّل|شغل|شَغِّل|أسمعني|اسمعني)\\s+(?:لي\\s+)?(.+)$")

    /** Lo que se pidió reproducir, con su escritura original. */
    fun playQuery(text: String): String? {
        val t = text.trim().trimEnd('。', '.', '！', '!', '؟', '?', '।')
        return listOf(ZH_PLAY, HI_PLAY, AR_PLAY).firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1)?.trim() }?.takeIf { it.isNotEmpty() }
    }

    private val EQ_WORD = set("均衡器", "音效", "इक्वलाइज़र", "المعادل", "معادل")

    // id interno (en español, así se guarda) -> es, en, pt, zh, hi, ar
    private val PRESETS: Map<String, List<String>> = mapOf(
        "Flat" to listOf("Flat", "Flat", "Flat", "平直", "फ़्लैट", "مسطح"),
        "Rock" to listOf("Rock", "Rock", "Rock", "摇滚", "रॉक", "روك"),
        "Pop" to listOf("Pop", "Pop", "Pop", "流行", "पॉप", "بوب"),
        "Hip hop" to listOf("Hip hop", "Hip hop", "Hip hop", "嘻哈", "हिप हॉप", "هيب هوب"),
        "Jazz" to listOf("Jazz", "Jazz", "Jazz", "爵士", "जैज़", "جاز"),
        "Classical" to listOf("Classical", "Classical", "Clássica", "古典", "शास्त्रीय", "كلاسيكي"),
        "Electronico" to listOf("Electrónico", "Electronic", "Eletrônico", "电子", "इलेक्ट्रॉनिक", "إلكتروني"),
        "Refuerzo de graves" to listOf("Refuerzo de graves", "Bass boost", "Reforço de graves", "低音增强", "बेस बूस्ट", "تعزيز الجهير"),
        "Refuerzo de agudos" to listOf("Refuerzo de agudos", "Treble boost", "Reforço de agudos", "高音增强", "ट्रेबल बूस्ट", "تعزيز الحاد"),
        "Vocales" to listOf("Vocales", "Vocals", "Vocais", "人声", "वोकल", "الأصوات البشرية")
    )
    private val BANDS: Map<String, List<String>> = mapOf(
        "bass" to listOf("de graves", "bass", "de graves", "低音", "बेस", "الجهير"),
        "low_mid" to listOf("de medios graves", "low-mid", "de médios graves", "中低音", "लो-मिड", "المتوسط المنخفض"),
        "mid" to listOf("de medios", "mid", "de médios", "中音", "मिड", "المتوسط"),
        "high_mid" to listOf("de medios agudos", "high-mid", "de médios agudos", "中高音", "हाई-मिड", "المتوسط العالي"),
        "treble" to listOf("de agudos", "treble", "de agudos", "高音", "ट्रेबल", "الحاد")
    )
    private val ORDER = listOf("es", "en", "pt", "zh", "hi", "ar")

    /** Nombre visible de un preset; los que creó el usuario se dejan tal cual. */
    fun presetLabel(lang: String, id: String): String = PRESETS[id]?.get(ORDER.indexOf(lang).coerceAtLeast(0)) ?: id

    fun bandLabel(lang: String, id: String?): String? =
        BANDS[id]?.get(ORDER.indexOf(lang).coerceAtLeast(0)) ?: id?.replace('_', ' ')

    /** Preset nombrado en chino, hindi o árabe dentro de [text]; el más largo gana. */
    fun presetId(text: String): String? {
        val t = norm(text)
        return PRESETS.entries.flatMap { (id, names) -> names.drop(3).map { id to norm(it) } }
            .filter { it.second in t }.maxByOrNull { it.second.length }?.first
    }
}
