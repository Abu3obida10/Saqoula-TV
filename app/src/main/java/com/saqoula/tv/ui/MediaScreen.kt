package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.MediaFile
import com.saqoula.tv.data.MediaLibrary
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** مقدار التقديم/التأخير بضغطة يمين أو شمال. */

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
        val listState = rememberLazyListState()
        rememberTvListFocus(listState)
    GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
            ) {
CollapsibleBand(listState = listState) {
                                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(1f)
                        .clipToBounds()
                        .background(DeepNavy),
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

                Box(modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                    when {
                        folder == null -> EmptyMediaCard(
                            icon = "📁",
                            title = "مفيش مجلد مختار",
                            text = "اختار مجلد الفلاشة أو التخزين مرة واحدة، وهنفتكر الإذن بعد كده",
                            primary = "اختار مجلد",
                            onPrimary = openPicker,
                        )

                        scanning -> TvLoadingState(
                            label = "بنقرا المجلد وبنلمّ الفيديو والصوت…",
                            rows = 7,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        files.isEmpty() -> EmptyMediaCard(
                            icon = "🎬",
                            title = "المجلد فاضي",
                            text = "مفيش ملفات فيديو أو صوت في المجلد ده",
                            primary = "اختار مجلد تاني",
                            onPrimary = openPicker,
                        )

                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().clipToBounds(),
                            contentPadding = PaddingValues(top = 0.dp),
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
            TvPlayerScreen(
                title = file.name,
                subtitle = sizeText(file.sizeBytes),
                url = file.uri.toString(),
                isLive = false,
                onClose = { playing = null },
                closeLabel = "ملف تاني",
            )
        }
    }
}

@Composable
private fun EmptyMediaCard(
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    icon: String = "🎬",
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
        Box(
            modifier = Modifier
                .size(76.dp)
                .background(Gold.copy(alpha = 0.12f), RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M)),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = icon, fontSize = 34.sp, maxLines = 1)
        }
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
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

private fun sizeText(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kilo = bytes / 1024.0
    val mega = kilo / 1024.0
    val giga = mega / 1024.0
    return when {
        giga >= 1.0 -> String.format(Locale.US, "%.1f جيجا", giga)
        mega >= 1.0 -> String.format(Locale.US, "%.0f ميجا", mega)
        else -> String.format(Locale.US, "%.0f كيلو", kilo)
    }
}
