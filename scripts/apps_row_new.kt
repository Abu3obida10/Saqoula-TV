/** تطبيق معروف بيظهر في صف الرئيسية حتى لو لسه مش متثبت على الجهاز. */
private data class KnownApp(val label: String, val glyph: String, val packageName: String)

// 0.63.0: تسع تطبيقات بأسماء عربية كاملة وبنفس الترتيب دايًا — الخانة بتفضل موجودة
// حتى لو التطبيق مش متثبت، بس بتبقى باهتة ومعاها «تثبيت».
private val knownApps = listOf(
    KnownApp("يوتيوب", "▶", "com.google.android.youtube.tv"),
    KnownApp("نتفليكس", "🎬", "com.netflix.ninja"),
    KnownApp("شاهد", "🎥", "com.shahid.mbc.androidtv"),
    KnownApp("ستارزبلاي", "★", "com.starzplay.tv"),
    KnownApp("تود", "⚽", "com.tod.tv"),
    KnownApp("بي إن", "🏆", "com.beinsports.androidtv"),
    KnownApp("ثمانية", "🎙", "com.thmanyah.tv"),
    KnownApp("إس إس سي", "⚑", "com.ssc.tv"),
    KnownApp("برايم", "🎞", "com.amazon.amazonvideo.factory.tv"),
)

/** خانة تطبيق: التطبيق المعروف، ولو متثبت على الجهاز بناخد منه الأيقونة. */
private data class AppSlot(
    val label: String,
    val glyph: String,
    val packageName: String,
    val installed: DeviceApp?,
) {
    val key: String get() = "known:$packageName"
}

/**
 * 0.63.0: الخانات التسعة هي المعروفة بالاسم والترتيب — التطبيقات اللي على الجهاز
 * بتدخل بس لو هي واحدة من التسعة دي. قبل كده أي تطبيق متثبت كان بياخد خانة
 * ويطرد واحد من التسعة، فاللي كان بيظهر مش التسعة المطلوبين.
 */
private fun appSlots(installed: List<DeviceApp>): List<AppSlot> = knownApps.map { known ->
    AppSlot(
        label = known.label,
        glyph = known.glyph,
        packageName = known.packageName,
        installed = installed.firstOrNull { it.packageName == known.packageName },
    )
}

/**
 * صف التطبيقات 0.63.0: 13 خانة في صف واحد دايًا — 4 أبواب دين وبعدهم 9 تطبيقات.
 *
 * كل خانة `weight(1f)` وارتفاعها ارتفاع الباند، ومفيش فواصل بين الخانات: الصف
 * كله بيتقسم على 13 بالتساوي على أي مقاس شاشة، فمفيش خانة أعرض من التانية ولا فراغ.
 */
@Composable
private fun FaithAppsRow(
    apps: List<DeviceApp>,
    context: Context,
    onOpenRoute: (String) -> Unit,
) {
    val slots = remember(apps) { appSlots(apps) }
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        faithDoors.forEach { door ->
            key(door.route) {
                FaithTile(
                    door = door,
                    onOpen = { onOpenRoute(door.route) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        slots.forEach { slot ->
            key(slot.key) {
                val app = slot.installed
                AppTile(
                    label = slot.label,
                    glyph = slot.glyph,
                    icon = app?.icon,
                    installed = app != null,
                    onOpen = {
                        if (app != null) {
                            AppsRepository.launch(context, app.packageName)
                        } else {
                            openStore(context, slot.packageName, slot.label)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * بيفتح متجر بلاي على صفحة التطبيق نفسه (وبالاحتياطي على نتايج البحث باسمه)،
 * ولو المتجر مش متاح خالص رسالة عربية بدل الكراش.
 */
private fun openStore(context: Context, packageName: String, label: String) {
    val search = Uri.encode(label)
    val attempts = listOf(
        "market://details?id=$packageName",
        "https://play.google.com/store/apps/details?id=$packageName",
        "market://search?q=$search",
        "https://play.google.com/store/search?q=$search",
    )
    for (url in attempts) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return
        } catch (error: Exception) {
            // بنجرب اللي بعده
        }
    }
    Toast.makeText(context, "المتجر مش متاح", Toast.LENGTH_SHORT).show()
}

/**
 * خانة في صف التطبيقات 0.63.0: خلفية زي باقي كروت الرئيسية بالظبط (CardNavy ونفس
 * الحواف)، إطار 2dp بيتلوّن ذهبي بالفوكس، والأيقونة 28dp والاسم 12sp في سطر واحد.
 *
 * مفيش focusLift هنا: الفوكس ما بيكبّرش الخانة ولا بيزقّ الصف، والإطار هو اللي
 * بيوضّح الفوكس. الخلفية زيها زي أي كارت، والفرق في التطبيق اللي مش متثبت هو
 * باهتان الأيقونة وسطر «تثبيت» تحته.
 */
@Composable
private fun FaithTile(door: FaithDoor, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .pressBounce()
            .background(CardNavy, shape)
            .border(2.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = door.glyph,
                fontSize = 22.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(3.dp))
        OneLineText(
            text = door.label,
            color = if (focused) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * خانة تطبيق 0.63.0: أيقونة 28dp والاسم 12sp في سطر واحد (ellipsis لو طويل).
 * التطبيق اللي مش متثبت: الخانة زي ما هي، الأيقونة باهتة، الاسم عادي، وتحته
 * «تثبيت» 9sp — والضغط بيفتح المتجر.
 */
@Composable
private fun AppTile(
    label: String,
    glyph: String,
    icon: ImageBitmap?,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .pressBounce()
            .background(CardNavy, shape)
            .border(2.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(HomeMetrics.APPS_ICON_DP.dp)
                        .alpha(if (installed) 1f else 0.45f),
                )
            } else {
                Text(
                    text = glyph,
                    color = if (installed) Gold else Muted.copy(alpha = 0.6f),
                    fontSize = 22.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!installed) {
            Text(
                text = "تثبيت",
                color = Gold.copy(alpha = 0.75f),
                fontSize = 9.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
