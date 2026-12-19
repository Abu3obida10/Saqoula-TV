package com.saqoula.tv.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.saqoula.tv.MainActivity
import com.saqoula.tv.R
import com.saqoula.tv.data.PrayerRule
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 0.65.0 — تنبيهات الصلوات الكاملة: «تنبيه قبل»، الأذان بصوت ملف مختار،
 * الإقامة بعدّاد تنازلي، وتكرار تنبيه الفجر.
 *
 * كل حاجة بتتجدول بـAlarmManager exact على مواقيت PrayerAlerts المحفوظة على الجهاز
 * (نفس مواقيت الشاشة الرئيسية)، وبتتعاد الجدولة تلقائيًا بعد كل تنبيه وعند فتح
 * التطبيق وبعد ريستارت الجهاز.
 *
 * الصوت: قناة إشعار مخصصة لكل ملف أذان (أندرويد مايسمحش بتغيير صوت قناة موجودة،
 * فبنعمل قناة جديدة لكل ملف) — والملفات نفسها في res/raw.
 */
object PrayerAdhan {

    const val ACTION_PRE = "com.saqoula.tv.action.PRAYER_PRE"
    const val ACTION_ADHAN = "com.saqoula.tv.action.PRAYER_ADHAN"
    const val ACTION_IQAMA = "com.saqoula.tv.action.PRAYER_IQAMA"
    const val ACTION_FAJR_REPEAT = "com.saqoula.tv.action.PRAYER_FAJR_REPEAT"
    const val ACTION_FAJR_STOP = "com.saqoula.tv.action.PRAYER_FAJR_STOP"
    const val ACTION_BOOT = "com.saqoula.tv.action.PRAYER_ADHAN_BOOT"

    const val EXTRA_PRAYER = "prayer_name"
    const val EXTRA_DAY = "prayer_day"
    const val EXTRA_AT = "prayer_at"
    const val EXTRA_INDEX = "prayer_repeat_index"

    private const val CHANNEL_PRE = "saqoula_prayer_pre"
    private const val CHANNEL_IQAMA = "saqoula_iqama"
    private const val CHANNEL_FALLBACK = "saqoula_adhan_default"
    private const val CHANNEL_PREFIX = "saqoula_adhan_"
    private const val CHANNEL_DEVICE_PREFIX = "saqoula_prayer_device_"
    private const val CHANNEL_VIBRATE = "saqoula_prayer_vibrate"

    private const val ID_PRE_BASE = 2_620
    private const val ID_ADHAN_BASE = 2_630
    private const val ID_IQAMA_BASE = 2_640

    /** أقصى عدد تكرارات لتنبيه الفجر في الصلاة الواحدة. */
    private const val MAX_REPEATS = 6

    private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))

    fun adhanNotificationId(name: String): Int =
        ID_ADHAN_BASE + PrayerSettings.PRAYERS.indexOf(name).coerceAtLeast(0)

    fun preNotificationId(name: String): Int =
        ID_PRE_BASE + PrayerSettings.PRAYERS.indexOf(name).coerceAtLeast(0)

    fun iqamaNotificationId(name: String): Int =
        ID_IQAMA_BASE + PrayerSettings.PRAYERS.indexOf(name).coerceAtLeast(0)

    /** بيتنادى عند فتح التطبيق: بينشئ القنوات ويجدول كل حاجة. */
    fun start(context: Context) {
        PrayerSettings.load(context)
        ensureStaticChannels(context)
        schedule(context)
    }

    /**
     * بيعيد بناء كل المنبهات من مواقيت الصلوات المحفوظة (PrayerAlerts.slots).
     * آمن يتنادى كل مرة: المنبه اللي وقته عدّى بيتلغي، والباقي بيتظبط من جديد.
     */
    fun schedule(context: Context) {
        val now = System.currentTimeMillis()
        val state = PrayerSettings.state
        val slots = runCatching { PrayerAlerts.slots(context) }.getOrDefault(emptyList())

        slots.forEach { slot ->
            val rule = state.rule(slot.name)

            // 1) تنبيه قبل الصلاة
            val preCode = codeOf("pre", slot.day, slot.name)
            if (rule.preMinutes > 0) {
                val at = slot.atMillis - rule.preMinutes * 60_000L
                arm(context, preCode, ACTION_PRE, at, now, slot.name, slot.day, slot.atMillis)
            } else {
                Alarms.cancel(context, intentOf(context, preCode, ACTION_PRE, slot.name, slot.day, slot.atMillis))
            }

            // 2) وقت الصلاة (الأذان)
            val adhanCode = codeOf("adhan", slot.day, slot.name)
            if (rule.adhanOn) {
                arm(context, adhanCode, ACTION_ADHAN, slot.atMillis, now, slot.name, slot.day, slot.atMillis)
            } else {
                Alarms.cancel(context, intentOf(context, adhanCode, ACTION_ADHAN, slot.name, slot.day, slot.atMillis))
            }

            // 3) الإقامة بعد الأذان
            val iqamaCode = codeOf("iqama", slot.day, slot.name)
            if (rule.iqamaOn && rule.iqamaMinutes > 0) {
                val at = slot.atMillis + rule.iqamaMinutes * 60_000L
                arm(context, iqamaCode, ACTION_IQAMA, at, now, slot.name, slot.day, slot.atMillis)
            } else {
                Alarms.cancel(context, intentOf(context, iqamaCode, ACTION_IQAMA, slot.name, slot.day, slot.atMillis))
            }

            // 4) تكرار تنبيه الفجر كل شوية لحد ما يتوقف
            for (index in 0 until MAX_REPEATS) {
                val repeatCode = codeOf("fajr$index", slot.day, slot.name)
                Alarms.cancel(
                    context,
                    intentOf(context, repeatCode, ACTION_FAJR_REPEAT, slot.name, slot.day, slot.atMillis),
                )
            }
        }
    }

    private fun arm(
        context: Context,
        requestCode: Int,
        action: String,
        atMillis: Long,
        now: Long,
        name: String,
        day: String,
        slotAt: Long,
    ) {
        val pending = intentOf(context, requestCode, action, name, day, slotAt)
        if (atMillis <= now + 3_000L) {
            Alarms.cancel(context, pending)
        } else {
            Alarms.set(context, atMillis, pending)
        }
    }

    private fun codeOf(kind: String, day: String, name: String): Int =
        "adhan|$kind|$day|$name".hashCode()

    private fun intentOf(
        context: Context,
        requestCode: Int,
        action: String,
        name: String,
        day: String,
        slotAt: Long,
    ): PendingIntent = Alarms.broadcast(
        context = context,
        requestCode = requestCode,
        action = action,
        target = PrayerAdhanReceiver::class.java,
        extras = mapOf(
            EXTRA_PRAYER to name,
            EXTRA_DAY to day,
            EXTRA_AT to slotAt.toString(),
        ),
    )

    // ------------------------------------------------------------------
    // التنبيهات نفسها (بتتنادى من الـReceiver)
    // ------------------------------------------------------------------

    /** تنبيه ما قبل الصلاة: نغمة خفيفة ورسالة بالدقايق الفاضلة. */
    fun postPre(context: Context, name: String, atMillis: Long) {
        val rule = PrayerSettings.state.rule(name)
        if (rule.preMinutes <= 0) return
        val vibrateOnly = rule.soundMode == PrayerSounds.MODE_VIBRATE
        val channel = if (vibrateOnly) ensureVibrateChannel(context) else ensurePreChannel(context)
        show(
            context = context,
            id = preNotificationId(name),
            channel = channel,
            title = "فاضل ${rule.preMinutes} دقيقة لصلاة $name",
            text = timeText(context, name, atMillis) + " • " + locationLine(),
            silent = false,
        )
    }

    /** وقت الصلاة: الأذان بصوت الملف المختار، ومعه عدّاد الإقامة لو مفتوحة. */
    fun postAdhan(context: Context, name: String, atMillis: Long) {
        ensureStaticChannels(context)
        val rule = PrayerSettings.state.rule(name)
        if (rule.adhanOn) {
            val channel = channelForRule(context, rule, iqama = false)
            show(
                context = context,
                id = adhanNotificationId(name),
                channel = channel,
                title = "أذان $name",
                text = "حان الآن وقت صلاة $name" +
                    timeText(context, name, atMillis) + " • " + locationLine(),
                silent = isSilentRule(rule.soundMode, rule.soundId),
                stopRepeats = true,
            )
        }

        // عدّاد الإقامة التنازلي
        if (rule.iqamaOn && rule.iqamaMinutes > 0) {
            showIqamaCountdown(
                context = context,
                name = name,
                target = atMillis + rule.iqamaMinutes * 60_000L,
                minutes = rule.iqamaMinutes,
            )
        }

        // تكرار الفجر
        if (name == "الفجر" && rule.repeatFajr && rule.adhanOn) {
            armFajrRepeats(context, atMillis, rule)
        }
    }

    /** لحظة الإقامة: بيحوّل إشعار العدّاد لرسالة «أقيمت الصلاة». */
    fun postIqama(context: Context, name: String, atMillis: Long) {
        ensureStaticChannels(context)
        val rule = PrayerSettings.state.rule(name)
        if (!rule.iqamaOn) return
        show(
            context = context,
            id = iqamaNotificationId(name),
            channel = channelForRule(context, rule, iqama = true),
            title = "الإقامة — $name",
            text = "أقيمت صلاة $name" + timeText(context, name, atMillis),
            silent = isSilentRule(rule.iqamaSoundMode, rule.iqamaSoundId),
        )
    }

    /** تكرار تنبيه الفجر كل 5 دقايق لحد ما يتوقف. */
    private fun armFajrRepeats(context: Context, atMillis: Long, rule: PrayerRule) {
        val every = PrayerSettings.state.fajrRepeatMinutes.coerceIn(5, 15) * 60_000L
        val limit = if (rule.iqamaOn && rule.iqamaMinutes > 0) {
            atMillis + rule.iqamaMinutes * 60_000L
        } else {
            atMillis + MAX_REPEATS * every
        }
        for (index in 0 until MAX_REPEATS) {
            val at = atMillis + (index + 1) * every
            if (at >= limit) break
            val requestCode = codeOf("fajr$index", dayOf(atMillis), "الفجر")
            val pending = intentOf(context, requestCode, ACTION_FAJR_REPEAT, "الفجر", dayOf(atMillis), atMillis)
                .let { Alarms.broadcast(
                    context = context,
                    requestCode = requestCode,
                    action = ACTION_FAJR_REPEAT,
                    target = PrayerAdhanReceiver::class.java,
                    extras = mapOf(
                        EXTRA_PRAYER to "الفجر",
                        EXTRA_DAY to dayOf(atMillis),
                        EXTRA_AT to atMillis.toString(),
                        EXTRA_INDEX to index.toString(),
                    ),
                ) }
            Alarms.set(context, at, pending)
        }
    }

    fun postFajrRepeat(context: Context, atMillis: Long) {
        ensureStaticChannels(context)
        val rule = PrayerSettings.state.rule("الفجر")
        if (!rule.repeatFajr || !rule.adhanOn) return
        val channel = channelForRule(context, rule, iqama = false)
        show(
            context = context,
            id = adhanNotificationId("الفجر"),
            channel = channel,
            title = "تذكير — صلاة الفجر",
            text = "لسه فاضل وقت للإجابة • اضغط «إيقاف التكرار» لو صحيت",
            silent = isSilentRule(rule.soundMode, rule.soundId),
            stopRepeats = true,
        )
    }

    /** زرار «إيقاف التكرار» في الإشعار: بيلغي كل تكرارات الفجر الجاية. */
    fun stopFajrRepeats(context: Context) {
        val slots = runCatching { PrayerAlerts.slots(context) }.getOrDefault(emptyList())
        slots.filter { it.name == "الفجر" }.forEach { slot ->
            for (index in 0 until MAX_REPEATS) {
                val requestCode = codeOf("fajr$index", slot.day, slot.name)
                Alarms.cancel(
                    context,
                    intentOf(context, requestCode, ACTION_FAJR_REPEAT, slot.name, slot.day, slot.atMillis),
                )
            }
        }
        SaqoulaNotifications.cancel(context, adhanNotificationId("الفجر"))
    }

    // ------------------------------------------------------------------
    // الإشعارات والقنوات
    // ------------------------------------------------------------------

    private fun showIqamaCountdown(context: Context, name: String, target: Long, minutes: Int) {
        val builder = baseBuilder(
            context = context,
            channel = CHANNEL_IQAMA,
            title = "الإقامة بعد $minutes دقيقة — $name",
            text = "العدّاد بيعد تنازلي لحد الإقامة",
            id = iqamaNotificationId(name),
        )
        builder.setWhen(target)
        builder.setUsesChronometer(true)
        builder.setChronometerCountDown(true)
        builder.setOnlyAlertOnce(true)
        builder.setSilent(true)
        runCatching { NotificationManagerCompat.from(context).notify(iqamaNotificationId(name), builder.build()) }
    }

    private fun show(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        text: String,
        silent: Boolean,
        stopRepeats: Boolean = false,
    ) {
        if (!SaqoulaNotifications.permissionGranted(context)) return
        val builder = baseBuilder(context, channel, title, text, id)
        if (silent) builder.setSilent(true)
        if (stopRepeats) {
            val stopIntent = Intent(context, PrayerAdhanReceiver::class.java).setAction(ACTION_FAJR_STOP)
            val pending = PendingIntent.getBroadcast(
                context,
                7_701,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "إيقاف التكرار", pending)
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, builder.build()) }
    }

    private fun baseBuilder(
        context: Context,
        channel: String,
        title: String,
        text: String,
        id: Int,
    ): NotificationCompat.Builder {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.logo_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
    }

    /** قناة تنبيه «قبل الصلاة». */
    private fun ensurePreChannel(context: Context): String {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_PRE
        val channel = NotificationChannel(
            CHANNEL_PRE,
            "تنبيه قبل الصلاة",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "تنبيه قبل دخول وقت الصلاة بالدقايق اللي تختارها"
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_PRE
    }

    /** قناة الإقامة (من غير صوت — عدّاد بس). */
    private fun ensureStaticChannels(context: Context): String {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_IQAMA
        val iqama = NotificationChannel(
            CHANNEL_IQAMA,
            "الإقامة",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "عدّاد تنازلي للإقامة بعد الأذان، وإشعار لحظة الإقامة"
            setSound(null, null)
        }
        manager.createNotificationChannel(iqama)
        ensurePreChannel(context)
        return CHANNEL_IQAMA
    }

    private fun isSilentRule(mode: String, soundId: String): Boolean =
        mode == PrayerSounds.MODE_ADHAN && soundId == PrayerSounds.SILENT_ID

    /** قناة الإشعار حسب نوع الصوت المختار للصلاة (أذان / نغمة جهاز / اهتزاز). */
    fun channelForRule(context: Context, rule: PrayerRule, iqama: Boolean): String {
        val mode = if (iqama) rule.iqamaSoundMode else rule.soundMode
        val soundId = if (iqama) rule.iqamaSoundId else rule.soundId
        val deviceUri = if (iqama) rule.iqamaDeviceSoundUri else rule.deviceSoundUri
        return when (PrayerSettings.normalizeMode(mode)) {
            PrayerSounds.MODE_VIBRATE -> ensureVibrateChannel(context)
            PrayerSounds.MODE_DEVICE -> channelForDeviceSound(context, deviceUri)
            else -> channelForSound(context, soundId)
        }
    }

    private fun ensureVibrateChannel(context: Context): String {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_VIBRATE
        val channel = NotificationChannel(
            CHANNEL_VIBRATE,
            "تنبيهات الصلاة بالاهتزاز",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيهات الصلاة بالاهتزاز من غير صوت"
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 600L, 350L, 600L)
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_VIBRATE
    }

    /** قناة تنبيه بنغمة جهاز المستخدم (Ringtone/Notification) — قناة لكل رابط نغمة. */
    private fun channelForDeviceSound(context: Context, uriText: String): String {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return channelForSound(context, PrayerSounds.DEFAULT_ID)
        ensureStaticChannels(context)
        val raw = uriText.trim()
        val uri = if (raw.isBlank()) {
            runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
        } else {
            runCatching { Uri.parse(raw) }.getOrNull()
        }
        if (uri == null) return channelForSound(context, PrayerSounds.DEFAULT_ID)
        val safeId = Integer.toHexString(uri.toString().hashCode())
        val channelId = CHANNEL_DEVICE_PREFIX + safeId
        if (manager.getNotificationChannel(channelId) != null) return channelId
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            channelId,
            "تنبيه الصلاة — نغمة من الجهاز",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيه وقت الصلاة بنغمة مختارة من نغمات الجهاز"
            setSound(uri, attributes)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
        return channelId
    }

    private var previewPlayer: MediaPlayer? = null
    private var previewRingtone: android.media.Ringtone? = null

    /** بيشغل الصوت المختار مرة واحدة عشان المستخدم يسمعه قبل الحفظ. */
    fun preview(context: Context, mode: String, soundId: String, deviceUri: String = "") {
        stopPreview()
        when (PrayerSettings.normalizeMode(mode)) {
            PrayerSounds.MODE_VIBRATE -> {
                vibrateNow(context)
                return
            }
            PrayerSounds.MODE_DEVICE -> {
                val raw = deviceUri.trim()
                val uri = if (raw.isBlank()) {
                    runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
                } else {
                    runCatching { Uri.parse(raw) }.getOrNull()
                }
                playUri(context, uri)
            }
            else -> {
                val sound = PrayerSounds.find(context, soundId)
                val rawId = PrayerSounds.rawId(context, sound?.rawName)
                val uri = when {
                    rawId != 0 -> Uri.parse("android.resource://" + context.packageName + "/" + rawId)
                    soundId == PrayerSounds.DEFAULT_ID || soundId == PrayerSounds.SILENT_ID -> null
                    else -> runCatching {
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    }.getOrNull()
                }
                if (uri == null) vibrateNow(context) else playUri(context, uri)
            }
        }
    }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        runCatching { previewRingtone?.stop() }
        previewRingtone = null
    }

    private fun playUri(context: Context, uri: Uri?) {
        if (uri == null) {
            vibrateNow(context)
            return
        }
        val started = runCatching {
            val player = MediaPlayer()
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            player.setAudioAttributes(attributes)
            player.setDataSource(context, uri)
            player.setOnCompletionListener { done ->
                runCatching { done.release() }
                if (previewPlayer === done) previewPlayer = null
            }
            player.prepare()
            player.start()
            previewPlayer = player
        }.isSuccess
        if (!started) {
            runCatching {
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone.play()
                previewRingtone = ringtone
            }.onFailure { vibrateNow(context) }
        }
    }

    private fun vibrateNow(context: Context) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(700L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(700L)
                }
            }
        }
    }

    /**
     * قناة الصوت للأذان: قناة لكل ملف أذان، لأن أندرويد مايسمحش بتغيير صوت
     * قناة اتعملت من قبل. لو الملف مش موجود في res/raw بنرجع للنغمة الافتراضية.
     */
    fun channelForSound(context: Context, soundId: String): String {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return CHANNEL_FALLBACK
        ensureStaticChannels(context)
        if (soundId == PrayerSounds.SILENT_ID) return CHANNEL_IQAMA

        val sound = PrayerSounds.find(context, soundId)
        val rawId = PrayerSounds.rawId(context, sound?.rawName)
        if (rawId == 0) {
            val fallback = NotificationChannel(
                CHANNEL_FALLBACK,
                "تنبيهات الأذان",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "تنبيه وقت الصلاة بنغمة النظام"
                enableVibration(true)
            }
            manager.createNotificationChannel(fallback)
            return CHANNEL_FALLBACK
        }

        val safeId = soundId.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]+"), "_")
        val channelId = CHANNEL_PREFIX + safeId
        val uri = Uri.parse("android.resource://" + context.packageName + "/" + rawId)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            channelId,
            "الأذان — " + (sound?.label ?: "صوت"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "أذان وقت الصلاة بالصوت المختار"
            setSound(uri, attributes)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
        return channelId
    }

    private fun timeText(context: Context, name: String, atMillis: Long): String {
        val slot = runCatching { PrayerAlerts.slots(context) }
            .getOrDefault(emptyList())
            .firstOrNull { it.name == name && it.atMillis == atMillis }
        val millis = slot?.atMillis ?: atMillis
        val clock = runCatching {
            clockFormat.format(
                Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime(),
            )
        }.getOrNull().orEmpty()
        return if (clock.isBlank()) "" else " • $clock"
    }

    private fun locationLine(): String = "بني مزار"

    private fun dayOf(atMillis: Long): String =
        Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}

/** مستقبل منبهات الصلوات: قبل الصلاة والأذان والإقامة وتكرار الفجر وإعادة الجدولة. */
class PrayerAdhanReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(PrayerAdhan.EXTRA_PRAYER).orEmpty()
        val at = intent.getStringExtra(PrayerAdhan.EXTRA_AT)?.toLongOrNull() ?: 0L
        when (intent.action) {
            PrayerAdhan.ACTION_PRE -> {
                if (name.isNotBlank() && at > 0L) PrayerAdhan.postPre(context, name, at)
            }

            PrayerAdhan.ACTION_ADHAN -> {
                if (name.isNotBlank() && at > 0L) PrayerAdhan.postAdhan(context, name, at)
            }

            PrayerAdhan.ACTION_IQAMA -> {
                if (name.isNotBlank() && at > 0L) PrayerAdhan.postIqama(context, name, at)
            }

            PrayerAdhan.ACTION_FAJR_REPEAT -> {
                if (at > 0L) PrayerAdhan.postFajrRepeat(context, at)
            }

            PrayerAdhan.ACTION_FAJR_STOP -> PrayerAdhan.stopFajrRepeats(context)

            PrayerAdhan.ACTION_BOOT -> PrayerAdhan.start(context)
        }
        // إعادة الجدولة بعد أي تنبيه: الباقي بيتظبط واللي فات بيتنضف.
        runCatching { PrayerAdhan.schedule(context) }
    }
}
