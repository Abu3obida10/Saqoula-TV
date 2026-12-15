package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.weight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.NavyDeepLine
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay

/** ماسك الـWebView عشان يتدمر مرة واحدة لما الشاشة تقفل (مفيش تسريب ذاكرة). */
private class ArticleHolder {
    var view: WebView? = null
}

/**
 * شاشة قراءة الخبر جوه التطبيق.
 *
 * WebView بجافاسكريبت مقفول تمامًا وبمحتوى بسيط (مفيش نوافذ ولا تخزين ولا ملفات محلية)،
 * وفوق منه شريط فيه عنوان الخبر و«فتح في المتصفح» و«رجوع». لو التحميل فشل أو عدّى
 * 25 ثانية من غير ما الصفحة تخلص، بتظهر رسالة عربية وزر «فتح في المتصفح» برضه.
 *
 * المهم على جهاز 1 جيجا: الـWebView بيتدمر (destroy) في DisposableEffect وقت الخروج،
 * ومعاه بيتشال من الـViewGroup، فمفيش نسخة بتفضل في الرام بعد ما تسيب الخبر.
 */
@Composable
fun ArticleScreen(title: String, link: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val safeLink = remember(link) {
        if (link.startsWith("http://") || link.startsWith("https://")) link else "https://$link"
    }
    val holder = remember { ArticleHolder() }

    var progress by remember(safeLink) { mutableStateOf(0) }
    var finished by remember(safeLink) { mutableStateOf(false) }
    var failure by remember(safeLink) { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    // مهلة: لو الصفحة ما خلصتش في 25 ثانية بنقول للمستخدم بدل ما يفضل قدام شاشة فاضية.
    LaunchedEffect(safeLink) {
        delay(25_000)
        if (!finished) {
            failure = "الخبر مش راضي يفتح (النت ممكن يكون ضعيف أو الموقع رافض العرض)"
        }
    }

    // التدمير: وقف التحميل، فضي الصفحة، اشيله من الشجرة، وبعدها destroy.
    DisposableEffect(safeLink) {
        onDispose {
            val web = holder.view
            holder.view = null
            if (web != null) {
                runCatching { web.stopLoading() }
                runCatching { web.loadUrl("about:blank") }
                runCatching { (web.parent as? ViewGroup)?.removeView(web) }
                runCatching { web.destroy() }
            }
        }
    }

    val shape = RoundedCornerShape(SaqoulaRadius.M)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Gold,
                        fontSize = SaqoulaType.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "قراءة جوه التطبيق • بدون جافاسكريبت",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ChipButton(
                    label = "فتح في المتصفح",
                    onAction = { openInBrowser(context, safeLink) },
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S12))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(CardNavy, shape)
                    .border(1.dp, Line, shape),
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(0xFF0B1220.toInt())
                            settings.javaScriptEnabled = false
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.domStorageEnabled = false
                            settings.databaseEnabled = false
                            settings.setGeolocationEnabled(false)
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.loadsImagesAutomatically = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.textZoom = 140
                            isVerticalScrollBarEnabled = true
                            setOnLongClickListener { true }
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?,
                                ) {
                                    progress = 0
                                    finished = false
                                    failure = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    finished = true
                                    progress = 100
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request == null || request.isForMainFrame) {
                                        finished = true
                                        failure = "الخبر مش راح يفتح جوه التطبيق"
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                    if (newProgress >= 100) finished = true
                                }
                            }
                            holder.view = this
                            runCatching { loadUrl(safeLink) }
                        }
                    },
                    modifier = Modifier.fillMaxSize().padding(1.dp),
                )

                if (failure == null && progress in 1..99) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(NavyDeepLine),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress / 100f)
                                .fillMaxHeight()
                                .background(Gold),
                        )
                    }
                }

                val problem = failure
                if (problem != null) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color(0xF00B1220)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(SaqoulaSpace.S48),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S16),
                        ) {
                            Text(
                                text = problem,
                                color = AlertRedSoft,
                                fontSize = SaqoulaType.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "افتحه في متصفح الجهاز، أو جرّب تاني",
                                color = SoftWhite,
                                fontSize = SaqoulaType.body,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
                                ChipButton(
                                    label = "إعادة المحاولة",
                                    onAction = {
                                        failure = null
                                        finished = false
                                        progress = 0
                                        holder.view?.let { web ->
                                            runCatching { web.loadUrl(safeLink) }
                                        }
                                    },
                                )
                                ChipButton(
                                    label = "فتح في المتصفح",
                                    onAction = { openInBrowser(context, safeLink) },
                                )
                                ChipButton(label = "رجوع", onAction = onBack)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** اللينك ممكن ييجي من غير بروتوكول، ولو مفيش متصفح على التلفزيون مفيش كراش. */
internal fun openInBrowser(context: Context, link: String) {
    val clean = if (link.startsWith("http://") || link.startsWith("https://")) {
        link
    } else {
        "https://$link"
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        // مفيش تطبيق متصفح على الجهاز: الشاشة بتفضل زي ما هي والضغطة بتتجاهل.
    }
}
