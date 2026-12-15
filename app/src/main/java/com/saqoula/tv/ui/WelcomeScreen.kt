package com.saqoula.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.R
import com.saqoula.tv.data.DEFAULT_USER_NAME
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة الترحيب — 0.21.0
 *
 * بتظهر أول مرة بس (مفتاح welcomeSeen في إعدادات التطبيق): شعار سقولة الكبير،
 * سطر ترحيب، خلفية الاسم اللي بيتحفظ ويظهر في هيدر الرئيسية، وزرار «يلا نبدأ».
 * الفوكس بيبدأ على الزرار مش على الحقل، عشان اللي معاه ريموت بس يقدر يبدأ
 * على طول بالاسم الافتراضي، واللي عايز يكتب يطلع لفوق بالريموت.
 *
 * الاختيار مقصود: الحقل هو BasicTextField زي حقل الاسم في الإعدادات (نفس شكل
 * لوحة مفاتيح النظام)، ومفيش أي حاجة بتتحمّل من النت جوه الشاشة دي.
 */
@Composable
fun WelcomeScreen(defaultName: String, onStart: (String) -> Unit) {
    var name by remember {
        mutableStateOf(if (defaultName == DEFAULT_USER_NAME) "" else defaultName)
    }
    val startFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { startFocus.requestFocus() } }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S48),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_mark),
                contentDescription = null,
                modifier = Modifier.size(160.dp),
            )
            Spacer(Modifier.height(SaqoulaSpace.S16))
            Text(
                text = "سقولة TV",
                color = Gold,
                fontSize = SaqoulaType.headline,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(SaqoulaSpace.S4))
            Text(
                text = "كورة، صلاة، قرآن، أخبار ووسائط — كلها في مكان واحد",
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(SaqoulaSpace.S24))

            Column(
                modifier = Modifier.fillMaxWidth(0.55f),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Text(
                    text = "اسمك إيه؟",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                        .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                        .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S12),
                ) {
                    if (name.isBlank()) {
                        Text(
                            text = "اكتب اسمك، أو سيبها فاضية",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { typed -> if (typed.length <= 24) name = typed },
                        singleLine = true,
                        textStyle = TextStyle(color = SoftWhite, fontSize = SaqoulaType.body),
                        cursorBrush = SolidColor(Gold),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(SaqoulaSpace.S8))
                ChipButton(
                    label = "يلا نبدأ",
                    modifier = Modifier.focusRequester(startFocus),
                    onAction = { onStart(name.trim().ifBlank { DEFAULT_USER_NAME }) },
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S24))
            Text(
                text = "تقدر تغيّر الاسم والمدينة والثيم في أي وقت من الإعدادات",
                color = Muted,
                fontSize = SaqoulaType.caption,
                textAlign = TextAlign.Center,
            )
        }
    }
}
