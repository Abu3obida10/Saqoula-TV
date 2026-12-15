package com.saqoula.tv.ui

import android.app.Activity
import android.content.Intent
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.MediaFile
import com.saqoula.tv.data.MediaLibrary
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.NavyDeepLine
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/** مقدار التقديم/التأخير بضغطة يمين أو شمال. */
private const val SEEK_STEP_MS = 10_000

/** ماسك مشغل الفيديو عشان يتقفل عند الخروج أو لما التطبيق يروح للخلفية. */
private class MediaHolder {
    var view: VideoView? = null
}

/**
 * شاشة «الوسائط»: مشغل فيديو وصوت لملفات الجهاز (فلاشة أو تخزين داخلي).
 *
 * ملفات مفيش أي إذن تخزين: المستخدم بيختار المجلد مرة واحدة بمستكشف ملفات النظام
 * (Storage Access Framework)، والإذن بيتحفظ (MediaLibrary) فبيفضل شغال بعد إعادة
 * تشغيل التطبيق. الملفات بتتعرض في قايمة، والضغط بيشغل الملف على الشاشة كلها
 * بـVideoView (فيديو وصوت)، والريموت: OK تشغيل/إيقاف، يمين/شمال 10 ثواني، رجوع يقفل.
 * ملف تالف أو صيغة مش مدعومة بتظهر رسالة عربية بدل أي كراش.
 */
@Composable
fun MediaScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var folder by remember { mutableStateOf(MediaLibrary.savedFolder(context)) }
    var folderName by remember { mutableStateOf(MediaLibrary.savedName(context)) }
    var files by remember { mutableStateOf<List<MediaFile>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<MediaFile?>(null) }
    var refresh by remember { mutableStateOf(0) }

    BackHandler(enabled = playing == null) { onBack() }

    DisposableEffect(Unit) {
        onDispose { SaqoulaAudio.stop() }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val persisted = MediaLibrary.remember(context, uri)
            folder = uri
            folderName = MediaLibrary.savedName(context)
            note = if (persisted) null else {
                "النظام مدّاش إذن دائم للمجلد — هتحتاج تختاره تاني بعد ما التطبيق يتقفل"
            }
        }
    }

    val openPicker: () -> Unit = {
        note = null
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        val opened = runCatching { picker.launch(intent) }.isSuccess
        if (!opened) note = "مستكشف ملفات النظام مش موجود على التلفزيون"
    }

    // فحص المجلد على خيط الخلفية: أول ما الشاشة تفتح، أو لما المستخدم يغيّر المجلد.
    LaunchedEffect(folder, refresh) {
        val tree = folder
        if (tree == null) {
            files = emptyList()
            return@LaunchedEffect
        }
        scanning = true
        val found = withContext(Dispatchers.IO) {
            runCatching { MediaLibrary.scan(context, tree) }.getOrDefault(emptyList())
        }
        files = found
        scanning = false
        if (found.isEmpty() && note == null) {
            note = "مفيش فيديو ولا صوت في المجلد ده — جرّب مجلد تاني (أو اختار المجلد تاني لو الإذن اتلغى)"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                    ) {
                        ChipButton(label = "رجوع", onAction = onBack)
                        Column {
                            Text(
                                text = "الوسائط",
                                color = Gold,
                                fontSize = SaqoulaType.title,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = when {
                                    folder == null -> "مفيش مجلد مختار"
                                    scanning -> "بنقرا المجلد…"
                                    else -> "${files.size} ملف • ${folderName ?: "مجلد مختار"}"
                                },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                        ChipButton(label = "اختار مجلد", onAction = openPicker)
                        if (folder != null) {
                            ChipButton(label = "تحديث", onAction = { refresh += 1 })
                            ChipButton(
                                label = "حذف المجلد",
                                onAction = {
                                    MediaLibrary.forget(context)
                                    folder = null
                                    folderName = null
                                    files = emptyList()
                                    note = "المجلد وإذنه اتحذفوا من التطبيق"
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(SaqoulaSpace.S12))

                val hint = note
                if (hint != null) {
                    Text(
                        text = hint,
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(SaqoulaSpace.S8))
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        folder == null -> EmptyMediaCard(
                            title = "مفيش مجلد مختار",
                            text = "اختار مجلد الفلاشة أو التخزين مرة واحدة، وهنفتكر الإذن بعد كده",
                            primary = "اختار مجلد",
                            onPrimary = openPicker,
                        )

                        scanning -> Text(
                            text = "بنقرا المجلد وبنلمّ الفيديو والصوت…",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )

                        files.isEmpty() -> EmptyMediaCard(
                            title = "المجلد فاضي",
                            text = "مفيش ملفات فيديو أو صوت في المجلد ده",
                            primary = "اختار مجلد تاني",
                            onPrimary = openPicker,
                        )

                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            itemsIndexed(items = files) { index, file ->
                                MediaRow(
                                    file = file,
                                    index = index,
                                    onPlay = { playing = file },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        val file = playing
        if (file != null) {
            MediaPlayerOverlay(file = file, onClose = { playing = null })
        }
    }
}

@Composable
private fun EmptyMediaCard(
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(SaqoulaSpace.S24))
        ChipButton(label = primary, onAction = onPrimary)
    }
}

@Composable
private fun MediaRow(
    file: MediaFile,
    index: Int,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Row(
        modifier = modifier
            .entranceStagger(index.coerceAtMost(8))
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Box(
            modifier = Modifier
                .background(Gold.copy(alpha = 0.18f), RoundedCornerShape(SaqoulaRadius.Xs))
                .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S4),
        ) {
            Text(
                text = if (file.isVideo) "فيديو" else "صوت",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sizeText(file.sizeBytes),
                color = Muted,
                fontSize = SaqoulaType.caption,
            )
        }
        Text(
            text = if (focused) "تشغيل ‹" else "",
            color = Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * المشغل: الشاشة كلها سطح واحد بياخد التركيز، فالريموت بيشتغل من غير ما تتنقل بين أزرار.
 * VideoView (مش مكتبة جديدة) بيتعامل مع الفيديو والصوت، وأي خطأ بيعرض رسالة عربية.
 */
@Composable
private fun MediaPlayerOverlay(file: MediaFile, onClose: () -> Unit) {
    val holder = remember { MediaHolder() }
    val focus = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current

    var ready by remember(file.uri) { mutableStateOf(false) }
    var paused by remember(file.uri) { mutableStateOf(false) }
    var failure by remember(file.uri) { mutableStateOf<String?>(null) }
    var position by remember(file.uri) { mutableStateOf(0) }
    var duration by remember(file.uri) { mutableStateOf(0) }

    BackHandler { onClose() }

    LaunchedEffect(file.uri) {
        SaqoulaAudio.stop()
        runCatching { focus.requestFocus() }
    }

    // تحديث شريط التقدم مرة كل ثانية بس — مش كل إطار.
    LaunchedEffect(file.uri) {
        while (true) {
            val view = holder.view
            if (view != null && runCatching { view.isPlaying }.getOrDefault(false)) {
                position = runCatching { view.currentPosition }.getOrDefault(0)
                duration = runCatching { view.duration }.getOrDefault(0)
            }
            delay(1000)
        }
    }

    // مفيش تشغيل في الخلفية: HOME بيوقّف، والخروج من الشاشة بيقفل المشغل.
    DisposableEffect(lifecycleOwner, file.uri) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val view = holder.view
                if (view != null) runCatching { view.pause() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val view = holder.view
            holder.view = null
            if (view != null) runCatching { view.stopPlayback() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val view = holder.view
                if (view == null) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        val wasPlaying = runCatching { view.isPlaying }.getOrDefault(false)
                        runCatching { if (wasPlaying) view.pause() else view.start() }
                        paused = wasPlaying
                        true
                    }

                    Key.DirectionRight -> {
                        val total = runCatching { view.duration }.getOrDefault(0)
                        val target = runCatching { view.currentPosition }.getOrDefault(0) + SEEK_STEP_MS
                        val safe = if (total > 0) target.coerceAtMost(total) else target
                        runCatching { view.seekTo(safe) }
                        position = safe
                        true
                    }

                    Key.DirectionLeft -> {
                        val target = runCatching { view.currentPosition }.getOrDefault(0) - SEEK_STEP_MS
                        val safe = target.coerceAtLeast(0)
                        runCatching { view.seekTo(safe) }
                        position = safe
                        true
                    }

                    else -> false
                }
            }
            .focusable(),
    ) {
        key(file.uri) {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        setOnPreparedListener { prepared ->
                            ready = true
                            prepared.start()
                            duration = runCatching { prepared.duration }.getOrDefault(0)
                        }
                        setOnCompletionListener {
                            paused = true
                            position = duration
                        }
                        setOnErrorListener { _, _, _ ->
                            failure = "الملف ده مش صالح أو صيغته مش مدعومة على الجهاز"
                            true
                        }
                        val started = runCatching { setVideoURI(file.uri) }.isSuccess
                        if (!started) failure = "مش قادرين نفتح الملف ده"
                        holder.view = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xCC000000))
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = SoftWhite,
                    fontSize = SaqoulaType.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "OK تشغيل/إيقاف • يمين وشمال 10 ثواني • رجوع يقفل",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${clockText(position)} / ${clockText(duration)}",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            if (paused && failure == null) {
                Text(
                    text = "متوقف",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }
        }

        // شريط تقدم رفيع تحت الشريط العلوي.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .padding(top = 0.dp)
                .background(NavyDeepLine),
        ) {
            val fraction = if (duration > 0) {
                (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Gold),
            )
        }

        val problem = failure
        if (problem != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(SaqoulaSpace.S48),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    Text(
                        text = problem,
                        color = AlertRedSoft,
                        fontSize = SaqoulaType.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "اضغط رجوع في الريموت واختار ملف تاني",
                        color = SoftWhite,
                        fontSize = SaqoulaType.body,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (!ready) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "بنشغّل الملف…",
                    color = SoftWhite,
                    fontSize = SaqoulaType.bodyLarge,
                )
            }
        }
    }
}

/** 83:05 لدقيقة وثانية. */
private fun clockText(milliseconds: Int): String {
    val total = (milliseconds / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun sizeText(bytes: Long): String {
    if (bytes <= 0L) return "مقاس غير معروف"
    val kilo = bytes / 1024.0
    val mega = kilo / 1024.0
    val giga = mega / 1024.0
    return when {
        giga >= 1.0 -> String.format(Locale.US, "%.1f جيجا", giga)
        mega >= 1.0 -> String.format(Locale.US, "%.0f ميجا", mega)
        else -> String.format(Locale.US, "%.0f كيلو", kilo)
    }
}
