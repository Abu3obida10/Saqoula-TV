# ---------- header ----------
h0 = text.index("@Composable\nprivate fun HeaderBar(")
h1 = text.index("@Composable\nprivate fun RefreshButton(")
NEW_HEADER = '''/**
 * الهيدر 0.60.1 — باند واحد بارتفاعه النسبي: الاسم والتاريخ على اليمين، وعلى
 * الشمال من القائمة: قائمة، HDMI 1، HDMI 2، بحث، عدّاد الصلاة، تحديث، الساعة.
 * شريط حالة الصلاة القديم (سطر + شريط بعرض الشاشة) اتشال، ومكانه العدّاد الصغير.
 */
@Composable
private fun HeaderBar(
    name: String,
    prayer: PrayerTimes,
    notice: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onMenu: () -> Unit,
    onSearch: () -> Unit,
) {
    val now = rememberMinuteClock()
    val today = now.toLocalDate()
    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        "$gregorian • $hijri".isolated()
    }
    val progress = prayerProgress(prayer.times, now.toLocalTime())

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            OneLineText(
                text = name,
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 24.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OneLineText(text = dateLine, color = Muted, size = 12.sp)
                if (notice != null) {
                    OneLineText(text = notice.isolated(), color = Live, size = 11.sp)
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 10.dp),
        ) {
            MenuButton(onMenu)
            HdmiButton(input = "1")
            HdmiButton(input = "2")
            SearchButton(onSearch = onSearch)
            PrayerCountdownBar(progress = progress)
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            OneLineText(
                text = clockFormat.format(now).isolated(),
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 40.sp,
            )
        }
    }
}

/**
 * زر مدخل HDMI — ACTION_VIEW على tvinput://hdmi/1 و 2. لو الجهاز مش عنده مدخل
 * أو مش بيدعم النيّة، رسالة «المدخل مش متاح» بدل الكراش.
 */
@Composable
private fun HdmiButton(input: String) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(width = 46.dp, height = 32.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { openHdmiInput(context, input) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "HDMI $input",
            color = if (focused) Gold else SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun openHdmiInput(context: Context, input: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("tvinput://hdmi/$input"))
    try {
        context.startActivity(intent)
    } catch (error: Exception) {
        Toast.makeText(context, "المدخل مش متاح", Toast.LENGTH_SHORT).show()
    }
}

/** زر البحث — بيفتح لوحة البحث على أقسام الرئيسية. */
@Composable
private fun SearchButton(onSearch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .size(32.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSearch() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔍",
            color = SoftWhite,
            fontSize = 14.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * عدّاد الصلاة 0.60.1 — 180dp عرض و8dp ارتفاع: الشريط الذهبي بيتقلّص مع الوقت
 * المتبقي، وفوقه سطر 10sp «العشاء بعد 1:19». بيتحدّث مع ساعة الدقيقة.
 */
@Composable
private fun PrayerCountdownBar(progress: PrayerProgress?) {
    Column(
        modifier = Modifier.width(180.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        OneLineText(
            text = if (progress == null) {
                "المواقيت لسه مش متاحة"
            } else {
                "${progress.nextName} بعد ${countdownText(progress.minutesLeft)}".isolated()
            },
            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 10.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(NavyDeepLine, RoundedCornerShape(SaqoulaRadius.Pill)),
        ) {
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((1f - progress.fraction).coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(Gold, RoundedCornerShape(SaqoulaRadius.Pill)),
                )
            }
        }
    }
}

/** «1:19» أو «19 د» — الوقت المتبقي على الصلاة بصيغة قصيرة. */
private fun countdownText(minutes: Long): String {
    if (minutes <= 0L) return "دلوقتي"
    val hours = minutes / 60L
    val rest = minutes % 60L
    return if (hours > 0L) "$hours:${rest.toString().padStart(2, '0')}" else "$rest د"
}

/** لوحة البحث: خانة كتابة وقايمة أقسام بتتفلتر وهي بتتكتب. */
@Composable
private fun SearchOverlay(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val results = remember(query) {
        val words = query.trim()
        if (words.isBlank()) menuItems else menuItems.filter { it.title.contains(words) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(SaqoulaRadius.M))
                .padding(14.dp)
                .clickable { },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "🔍", fontSize = 16.sp, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = SoftWhite, fontSize = 14.sp),
                    cursorBrush = SolidColor(Gold),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = results) { item ->
                    MenuRow(
                        item = item,
                        onOpen = {
                            onClose()
                            item.route?.let(onOpenRoute)
                        },
                    )
                }
            }
        }
    }
}

'''
text = text[:h0] + NEW_HEADER + text[h1:]
