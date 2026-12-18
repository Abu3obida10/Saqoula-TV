#!/usr/bin/env python3
"""0.90.52: إذاعة القرآن شغالة (fallbacks + remap المحفوظ) + retry/fallback للمشغل + حوار الإذاعة مش فوكس + الجزيرة من غير «-»."""
import base64, json, pathlib, re

ROOT = pathlib.Path(__file__).resolve().parents[1]


def patch(rel, pairs):
    path = ROOT / rel
    text = path.read_text(encoding="utf-8")
    for old, new in pairs:
        if old not in text:
            raise SystemExit(f"ANCHOR NOT FOUND in {rel}: {old[:100]!r}")
        text = text.replace(old, new, 1)
    path.write_text(text, encoding="utf-8")
    print("patched", rel, len(text))


# 1) assets/quran_live_radios.json — كل الروابط متفحصة 200 + صوت حقيقي، مع source وfallbacks
radios = [
    {
        "name": "إذاعة القرآن الكريم من القاهرة",
        "url": "https://stream.radiojar.com/8s5u5tpdtwzuv",
        "fallbacks": [
            "https://n12.radiojar.com/8s5u5tpdtwzuv",
            "https://n10.radiojar.com/8s5u5tpdtwzuv",
            "https://n02.radiojar.com/8s5u5tpdtwzuv",
            "https://n01.radiojar.com/8s5u5tpdtwzuv",
        ],
        "source": "radiojar.com — بث إذاعة القرآن الكريم من القاهرة (n02/n12/n10/n01؛ اتفحص 200 audio/mpeg وأول بايتات MP3 fffb)",
    },
    {
        "name": "إذاعة القرآن الكريم من السعودية",
        "url": "https://stream.radiojar.com/0tpy1h0kxtzuv",
        "fallbacks": [],
        "source": "radiojar.com — إذاعة القرآن الكريم من السعودية (200 audio/mpeg)",
    },
    {
        "name": "إذاعة القرآن الكريم من الشارقة",
        "url": "https://live.kwikmotion.com/smcquranlive/quranradiolive/playlist.m3u8",
        "fallbacks": [],
        "source": "kwikmotion — البث الرسمي لإذاعة القرآن الكريم من الشارقة (200 application/x-mpegurl)",
    },
    {
        "name": "إذاعة القرآن الكريم من الكويت",
        "url": "https://radio.mp3islam.com/listen/quran_radio/radio.mp3",
        "fallbacks": [],
        "source": "mp3islam.com — إذاعة القرآن الكريم من الكويت (200 audio/aacp)",
    },
    {
        "name": "إذاعة القرآن الكريم من عُمان",
        "url": "https://partwota.cdn.mgmlcdn.com/quranrdoorg/quranrdo.stream_aac/chunklist.m3u8",
        "fallbacks": [],
        "source": "mgmlcdn (partwota) — بث إذاعة القرآن الكريم من عُمان (206 application/vnd.apple.mpegurl)",
    },
]
(ROOT / "app/src/main/assets/quran_live_radios.json").write_text(
    json.dumps(radios, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
)
print("assets radios", len(radios))

# 2) QuranRadioBar.kt
patch("app/src/main/java/com/saqoula/tv/ui/QuranRadioBar.kt", [
    (
        "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.LaunchedEffect",
        "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.DisposableEffect\nimport androidx.compose.runtime.LaunchedEffect",
    ),
    (
        "import androidx.compose.foundation.lazy.itemsIndexed\n",
        "import androidx.compose.foundation.lazy.itemsIndexed\nimport androidx.compose.foundation.lazy.rememberLazyListState\n",
    ),
    (
        "import androidx.compose.ui.focus.FocusRequester\nimport androidx.compose.ui.focus.focusRequester",
        "import androidx.compose.ui.focus.FocusRequester\nimport androidx.compose.ui.focus.focusProperties\nimport androidx.compose.ui.focus.focusRequester",
    ),
    (
        "data class LiveRadioStation(val name: String, val url: String)",
        "data class LiveRadioStation(\n    val name: String,\n    val url: String,\n    val fallbacks: List<String> = emptyList(),\n)",
    ),
    (
        "    const val DEFAULT_NAME = \"إذاعة القرآن الكريم من القاهرة\"\n    const val DEFAULT_URL = \"https://stream.radiojar.com/8s5u5tpdtwzuv\"",
        "    const val DEFAULT_NAME = \"إذاعة القرآن الكريم من القاهرة\"\n    const val DEFAULT_URL = \"https://stream.radiojar.com/8s5u5tpdtwzuv\"\n    private val DEFAULT_FALLBACKS = listOf(\n        \"https://n12.radiojar.com/8s5u5tpdtwzuv\",\n        \"https://n10.radiojar.com/8s5u5tpdtwzuv\",\n        \"https://n02.radiojar.com/8s5u5tpdtwzuv\",\n        \"https://n01.radiojar.com/8s5u5tpdtwzuv\",\n    )",
    ),
    (
        "                val name = item.optString(\"name\").trim()\n                val url = item.optString(\"url\").trim()\n                if (name.isNotEmpty() && url.startsWith(\"http\")) out += LiveRadioStation(name, url)",
        "                val name = item.optString(\"name\").trim()\n                val url = item.optString(\"url\").trim()\n                val fallbackArray = item.optJSONArray(\"fallbacks\")\n                val fallbacks = ArrayList<String>()\n                if (fallbackArray != null) {\n                    for (j in 0 until fallbackArray.length()) {\n                        val f = fallbackArray.optString(j).trim()\n                        if (f.startsWith(\"http\") && f != url) fallbacks += f\n                    }\n                }\n                if (name.isNotEmpty() && url.startsWith(\"http\")) {\n                    out += LiveRadioStation(name, url, fallbacks)\n                }",
    ),
    (
        "        return parsed.ifEmpty { listOf(LiveRadioStation(DEFAULT_NAME, DEFAULT_URL)) }",
        "        return parsed.ifEmpty { listOf(LiveRadioStation(DEFAULT_NAME, DEFAULT_URL, DEFAULT_FALLBACKS)) }",
    ),
    (
        "        if (url.isNotBlank()) {\n            val live = stations.firstOrNull { it.url == url }\n            if (live != null) return live\n            if (name.isNotBlank()) return LiveRadioStation(name, url)\n        }\n        return stations.firstOrNull() ?: LiveRadioStation(DEFAULT_NAME, DEFAULT_URL)",
        "        if (url.isNotBlank()) {\n            val live = stations.firstOrNull { it.url == url }\n            if (live != null) return live\n            // 0.90.52: المحطة المحفوظة برابط قديم/ميت تتحدّث للرابط الجديد بنفس الاسم.\n            val byName = name.takeIf { it.isNotBlank() }?.let { n ->\n                stations.firstOrNull { it.name == n }\n            }\n            if (byName != null) return byName\n            if (name.isNotBlank()) return LiveRadioStation(name, url)\n        }\n        return stations.firstOrNull() ?: LiveRadioStation(DEFAULT_NAME, DEFAULT_URL, DEFAULT_FALLBACKS)",
    ),
    (
        "        url = station.url,\n        kind = AudioKind.RADIO,\n    )",
        "        url = station.url,\n        fallbacks = station.fallbacks,\n        kind = AudioKind.RADIO,\n    )",
    ),
    (
        "                url = s.url,\n                kind = AudioKind.RADIO,\n            )",
        "                url = s.url,\n                fallbacks = s.fallbacks,\n                kind = AudioKind.RADIO,\n            )",
    ),
    (
        "    val loadingThis = currentThis && playback?.loading == true",
        "    val loadingThis = currentThis && playback?.loading == true\n    val errorThis = currentThis && playback?.error != null",
    ),
    (
        "            onClick = {\n                if (currentThis) {\n                    AudioPlayback.togglePlay()\n                } else {\n                    playLiveStation(context, stations, selected)\n                }\n            },",
        "            onClick = {\n                when {\n                    errorThis -> AudioPlayback.retry()\n                    currentThis -> AudioPlayback.togglePlay()\n                    else -> playLiveStation(context, stations, selected)\n                }\n            },",
    ),
    (
        "                    text = when {\n                        loadingThis -> \"…\"\n                        playingThis -> \"❘❘\"",
        "                    text = when {\n                        errorThis -> \"↻\"\n                        loadingThis -> \"…\"\n                        playingThis -> \"❘❘\"",
    ),
    (
        "                    text = when {\n                        loadingThis -> \"بيحمّل…\"\n                        playingThis -> \"شغال دلوقتي\"\n                        else -> \"اضغط للتشغيل\"\n                    },",
        "                    text = when {\n                        errorThis -> \"مش شغال، اضغط للمحاولة\"\n                        loadingThis -> \"بيحمّل…\"\n                        playingThis -> \"شغال دلوقتي\"\n                        else -> \"اضغط للتشغيل\"\n                    },",
    ),
    # RadioChooserOverlay: خلفية ولوحة مش قابلين للفوكس + TvModal + سكرول القايمة
    (
        "    val context = LocalContext.current\n    BackHandler { onClose() }\n    val stations = remember { QuranRadioStore.liveStations(context) }",
        "    val context = LocalContext.current\n    BackHandler { onClose() }\n    DisposableEffect(Unit) {\n        TvModal.enter()\n        onDispose { TvModal.exit() }\n    }\n    val listState = rememberLazyListState()\n    rememberTvListFocus(listState)\n    val stations = remember { QuranRadioStore.liveStations(context) }",
    ),
    (
        "            .background(Color(0x99000000))\n            .pointerInput(Unit) { detectTapGestures { onClose() } },",
        "            .background(Color(0x99000000))\n            .focusProperties { canFocus = false }\n            .pointerInput(Unit) { detectTapGestures { onClose() } },",
    ),
    (
        "                .pointerInput(Unit) { detectTapGestures { } }\n                .padding(horizontal = 14.dp, vertical = 12.dp),",
        "                .focusProperties { canFocus = false }\n                .pointerInput(Unit) { detectTapGestures { } }\n                .padding(horizontal = 14.dp, vertical = 12.dp),",
    ),
    (
        "            LazyColumn(\n                modifier = Modifier.fillMaxWidth().weight(1f),\n                verticalArrangement = Arrangement.spacedBy(6.dp),\n            ) {",
        "            LazyColumn(\n                state = listState,\n                modifier = Modifier.fillMaxWidth().weight(1f),\n                verticalArrangement = Arrangement.spacedBy(6.dp),\n            ) {",
    ),
])

# 3) AudioPlayback.kt — fallbacks + retry + رسالة أوضح
patch("app/src/main/java/com/saqoula/tv/data/AudioPlayback.kt", [
    (
        "data class AudioTrack(\n    val key: String,\n    val title: String,\n    val subtitle: String? = null,\n    val url: String,\n    val kind: AudioKind = AudioKind.OTHER,\n)",
        "data class AudioTrack(\n    val key: String,\n    val title: String,\n    val subtitle: String? = null,\n    val url: String,\n    val fallbacks: List<String> = emptyList(),\n    val kind: AudioKind = AudioKind.OTHER,\n)",
    ),
    (
        "    private const val ERROR_TEXT = \"الرابط مش شغال دلوقتي\"",
        "    private const val ERROR_TEXT = \"الرابط مش شغال دلوقتي. اضغط إعادة المحاولة\"",
    ),
    (
        "    private var player: ExoPlayer? = null\n    private var speed = 1f",
        "    private var player: ExoPlayer? = null\n    private var speed = 1f\n    private var activeUrls: List<String> = emptyList()\n    private var activeUrlIndex = 0",
    ),
    (
        "    fun togglePlay() {\n        val media = player ?: return\n        val current = state ?: return\n        if (current.playing) {",
        "    fun togglePlay() {\n        val current = state ?: return\n        if (current.error != null) {\n            retry()\n            return\n        }\n        val media = player ?: return\n        if (current.playing) {",
    ),
    (
        "    fun next() {",
        "    /** 0.90.52: إعادة محاولة تشغيل نفس المحطة/المقطع من أول رابط (بعد خطأ). */\n    fun retry() {\n        val current = state ?: return\n        val context = appContext ?: return\n        if (queueState.isEmpty()) return\n        val index = current.index.coerceIn(0, queueState.size - 1)\n        val track = queueState[index]\n        activeUrls = (listOf(track.url) + track.fallbacks)\n            .map { it.trim() }\n            .filter { it.startsWith(\"http\") }\n            .distinct()\n            .ifEmpty { listOf(track.url) }\n        activeUrlIndex = 0\n        prepareTrack(index, track, activeUrls[0])\n        ensureService(context)\n    }\n\n    fun next() {",
    ),
    (
        "    private fun start(target: Int) {\n        val context = appContext ?: return\n        if (queueState.isEmpty()) return\n        val indexTarget = target.coerceIn(0, queueState.size - 1)\n        val track = queueState[indexTarget]\n        val media = ensurePlayer(context)\n        state = AudioState(\n            track = track,\n            index = indexTarget,\n            size = queueState.size,\n            speed = speed,\n            sleepEndsAtMs = state?.sleepEndsAtMs ?: 0L,\n        )\n        val started = runCatching {\n            val items = queueState.map { item ->\n                MediaItem.Builder()\n                    .setMediaId(item.key)\n                    .setUri(item.url)\n                    .setMediaMetadata(\n                        MediaMetadata.Builder()\n                            .setTitle(item.title)\n                            .setArtist(item.subtitle.orEmpty())\n                            .build(),\n                    )\n                    .build()\n            }\n            media.stop()\n            media.setMediaItems(items, indexTarget, 0L)\n            media.setPlaybackParameters(PlaybackParameters(speed))\n            media.prepare()\n            media.play()\n        }\n        if (started.isFailure) fail()\n        ensureService(context)\n        tick()\n    }",
        "    private fun start(target: Int) {\n        val context = appContext ?: return\n        if (queueState.isEmpty()) return\n        val indexTarget = target.coerceIn(0, queueState.size - 1)\n        val track = queueState[indexTarget]\n        activeUrls = (listOf(track.url) + track.fallbacks)\n            .map { it.trim() }\n            .filter { it.startsWith(\"http\") }\n            .distinct()\n            .ifEmpty { listOf(track.url) }\n        activeUrlIndex = 0\n        prepareTrack(indexTarget, track, activeUrls[0])\n        ensureService(context)\n    }\n\n    /** يجهّز العنصر الحالي برابط محدد (الأصلي أو fallback) ويبدأ التشغيل. */\n    private fun prepareTrack(indexTarget: Int, track: AudioTrack, url: String) {\n        val context = appContext ?: return\n        val media = ensurePlayer(context)\n        state = AudioState(\n            track = track.copy(url = url),\n            index = indexTarget,\n            size = queueState.size,\n            speed = speed,\n            sleepEndsAtMs = state?.sleepEndsAtMs ?: 0L,\n        )\n        val started = runCatching {\n            val items = queueState.mapIndexed { i, item ->\n                val uri = if (i == indexTarget) url else item.url\n                MediaItem.Builder()\n                    .setMediaId(item.key)\n                    .setUri(uri)\n                    .setMediaMetadata(\n                        MediaMetadata.Builder()\n                            .setTitle(item.title)\n                            .setArtist(item.subtitle.orEmpty())\n                            .build(),\n                    )\n                    .build()\n            }\n            media.stop()\n            media.setMediaItems(items, indexTarget, 0L)\n            media.setPlaybackParameters(PlaybackParameters(speed))\n            media.prepare()\n            media.play()\n        }\n        if (started.isFailure) {\n            if (activeUrlIndex + 1 < activeUrls.size) {\n                activeUrlIndex += 1\n                prepareTrack(indexTarget, track, activeUrls[activeUrlIndex])\n            } else {\n                fail()\n            }\n        } else {\n            tick()\n        }\n    }\n\n    /** 0.90.52: لو الرابط فشل يجرّب البدائل بالترتيب قبل ما يعلن خطأ. */\n    private fun tryNextFallback(): Boolean {\n        val current = state ?: return false\n        if (activeUrlIndex + 1 >= activeUrls.size) return false\n        activeUrlIndex += 1\n        val index = current.index.coerceIn(0, (queueState.size - 1).coerceAtLeast(0))\n        val track = queueState.getOrNull(index) ?: current.track\n        prepareTrack(index, track, activeUrls[activeUrlIndex])\n        return true\n    }",
    ),
    (
        "                if (newIndex in queueState.indices && queueState[newIndex].key != current.track.key) {\n                    state = current.copy(",
        "                if (newIndex in queueState.indices && queueState[newIndex].key != current.track.key) {\n                    val newTrack = queueState[newIndex]\n                    activeUrls = (listOf(newTrack.url) + newTrack.fallbacks)\n                        .map { it.trim() }\n                        .filter { it.startsWith(\"http\") }\n                        .distinct()\n                        .ifEmpty { listOf(newTrack.url) }\n                    activeUrlIndex = 0\n                    state = current.copy(",
    ),
    (
        "            override fun onPlayerError(error: PlaybackException) {\n                fail()\n            }",
        "            override fun onPlayerError(error: PlaybackException) {\n                if (!tryNextFallback()) fail()\n            }",
    ),
])

# 4) AudioPlayerScreen.kt — زر إعادة المحاولة + ▶ يعيد المحاولة عند الخطأ
patch("app/src/main/java/com/saqoula/tv/ui/AudioPlayerScreen.kt", [
    (
        "                            onAction = { AudioPlayback.togglePlay() },\n                        )\n                        if (!isLiveRadio) {",
        "                            onAction = {\n                                if (playback.error != null) AudioPlayback.retry() else AudioPlayback.togglePlay()\n                            },\n                        )\n                        if (!isLiveRadio) {",
    ),
    (
        "                    if (playback.track.kind != AudioKind.RADIO) {\n                        Row(\n                            modifier = Modifier.fillMaxWidth().height(FAITH_CHIP_DP.dp),\n                            verticalAlignment = Alignment.CenterVertically,\n                            horizontalArrangement = Arrangement.spacedBy(6.dp),\n                        ) {\n                            Text(\n                                text = \"سرعة القراءة\",",
        "                    if (playback.error != null) {\n                        Row(\n                            modifier = Modifier.fillMaxWidth().height(36.dp),\n                            verticalAlignment = Alignment.CenterVertically,\n                            horizontalArrangement = Arrangement.Center,\n                        ) {\n                            PlayerChip(\n                                label = \"إعادة المحاولة\",\n                                selected = true,\n                                accent = style.accent,\n                                onAction = { AudioPlayback.retry() },\n                            )\n                        }\n                    }\n\n                    if (playback.track.kind != AudioKind.RADIO) {\n                        Row(\n                            modifier = Modifier.fillMaxWidth().height(FAITH_CHIP_DP.dp),\n                            verticalAlignment = Alignment.CenterVertically,\n                            horizontalArrangement = Arrangement.spacedBy(6.dp),\n                        ) {\n                            Text(\n                                text = \"سرعة القراءة\",",
    ),
])

# 5) AudioBar.kt — زرار التشغيل يعمل retry عند الخطأ ويعرض ↻
patch("app/src/main/java/com/saqoula/tv/ui/AudioBar.kt", [
    (
        "            AudioBarButton(\n                label = if (playback.playing) \"❘❘\" else \"▶\",\n                width = 40.dp,\n                onAction = { AudioPlayback.togglePlay() },\n            )",
        "            AudioBarButton(\n                label = when {\n                    playback.error != null -> \"↻\"\n                    playback.playing -> \"❘❘\"\n                    else -> \"▶\"\n                },\n                width = 40.dp,\n                onAction = {\n                    if (playback.error != null) AudioPlayback.retry() else AudioPlayback.togglePlay()\n                },\n            )",
    ),
])

# 6) IslandCore.kt — مفيش «-» لما النتيجة مش موجودة
patch("app/src/main/java/com/saqoula/tv/data/IslandCore.kt", [
    (
        "            if (finished && startMs != null && nowMs - startMs <= 8 * 60 * 60_000L) {\n                val score = scoreText ?: \"-\"\n                out += IslandAlert(\n                    id = \"${matchId}_ft\",\n                    kind = IslandKind.FULL_TIME,\n                    priority = 3,\n                    title = \"انتهت · $home $score $away\",",
        "            if (finished && startMs != null && nowMs - startMs <= 8 * 60 * 60_000L) {\n                val title = if (scoreText != null) {\n                    \"انتهت · $home $scoreText $away\"\n                } else {\n                    \"انتهت · $home × $away\"\n                }\n                out += IslandAlert(\n                    id = \"${matchId}_ft\",\n                    kind = IslandKind.FULL_TIME,\n                    priority = 3,\n                    title = title,",
    ),
])

# 7) IslandCoreTest.kt — اختبار يمنع رجوع «-»
test_path = ROOT / "app/src/test/java/com/saqoula/tv/data/IslandCoreTest.kt"
test_text = test_path.read_text(encoding="utf-8")
marker = "\n    @Test\n    fun match_events_parser_goal_without_assist_has_null_partner_photo() {"
if marker not in test_text:
    raise SystemExit("ANCHOR NOT FOUND in IslandCoreTest.kt")
new_test = """
    @Test
    fun finished_match_without_score_shows_x_not_dash() {
        val match = fixture(
            gameId = "800", kickoff = "2026-12-18T16:00:00+02:00",
            status = "finished", homeScore = null, awayScore = null,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val ft = alerts.firstOrNull { it.kind == IslandKind.FULL_TIME }
        assertNotNull(ft)
        assertFalse(ft!!.title.contains("-"))
        assertTrue(ft.title.contains("×"))
        assertTrue(ft.title.contains("ريال مدريد"))
        assertTrue(ft.title.contains("برشلونة"))
    }
"""
test_text = test_text.replace(marker, new_test + marker, 1)
test_path.write_text(test_text, encoding="utf-8")
print("patched IslandCoreTest.kt")

# 8) رفع النسخة فوق أي رقم على main وقت التشغيل
gradle = ROOT / "app/build.gradle.kts"
text = gradle.read_text(encoding="utf-8")
m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
m_name = re.search(r'versionName\s*=\s*"([0-9]+)(?:\.([0-9]+))?(?:\.([0-9]+))?"', text)
if not m_code or not m_name:
    raise SystemExit("version fields not found")
code = int(m_code.group(1)) + 1
major = int(m_name.group(1)); minor = int(m_name.group(2) or 0); patch_n = int(m_name.group(3) or 0) + 1
name = f"{major}.{minor}.{patch_n}"
text = text[:m_code.start()] + f"versionCode = {code}" + text[m_code.end():]
m_name = re.search(r'versionName\s*=\s*"[^"]*"', text)
text = text[:m_name.start()] + f'versionName = "{name}"' + text[m_name.end():]
gradle.write_text(text, encoding="utf-8")
print("version", name, code)

# 9) تقرير الجولة
report = f"""# جولة الإذاعة والشاشات — 19 ديسمبر 2026

النسخة: {name} ({code}).

## روابط الإذاعات (HTTP حقيقي من عدّاء GitHub — GET Range bytes=0-4095)

| الإذاعة | الرابط | قبل | بعد |
|---|---|---|---|
| القرآن الكريم من القاهرة | https://stream.radiojar.com/8s5u5tpdtwzuv | 200 audio/mpeg (fffb MP3) → n02.radiojar.com، 968ms | نفس الرابط + 4 بدائل n12/n10/n02/n01 (كلهم 200 audio/mpeg) |
| القرآن الكريم من السعودية | https://stream.radiojar.com/0tpy1h0kxtzuv | 200 audio/mpeg (fffb)، 1007ms | زي ما هو |
| القرآن الكريم من الشارقة | https://live.kwikmotion.com/smcquranlive/quranradiolive/playlist.m3u8 | 200 application/x-mpegurl (m3u8)، 288ms | زي ما هو |
| القرآن الكريم من الكويت | https://radio.mp3islam.com/listen/quran_radio/radio.mp3 | 200 audio/aacp (fff1)، 966ms | زي ما هو |
| القرآن الكريم من عُمان | https://partwota.cdn.mgmlcdn.com/quranrdoorg/quranrdo.stream_aac/chunklist.m3u8 | 206 application/vnd.apple.mpegurl، 593ms | زي ما هو |

- كل روابط docs/data/radios.json: **163/163 ok** (200 + صوت حقيقي) — مفيش رابط ميت يتغيّر.
- اتضاف source لكل إذاعة في assets/quran_live_radios.json + fallbacks للقاهرة.
- المشكلة العملية: المحطة المختارة محفوظة في SharedPreferences برابط قديم كانت بتفضل رابط قديم وتتجاهل قائمة الأصول؛ دلوقتي بتتحدّث بالاسم، والرابط البديل يشتغل تلقائيًا لو الأول فشل.

## المشغل الصوتي
- AudioPlayback.retry() جديد + togglePlay/▶ يعمل retry عند الخطأ + رسالة «الرابط مش شغال دلوقتي. اضغط إعادة المحاولة».
- fallbacks تلقائية في onPlayerError قبل إعلان الخطأ.
- AudioPlaybackService.startForeground في onCreate قبل أي شغل (إصلاح 0.90.37) لسه موجود.

## الشاشات (فحص ثابت — وجود فوكس/سكرول/رجوع/Modal/قص/قيم ناقصة)

| الشاشة | الحالة |
|---|---|
| الرئيسية | سليمة — 2 LazyColumn مسجلين TvScrollBus وSideMenu/Search/RadioChooser بـ TvModal |
| المفضلة | سليمة — LazyColumn مسجّل |
| كل المباريات | سليمة — LazyColumn مسجّل |
| صفحة المباراة | سليمة — LazyColumn مسجّل |
| القنوات | سليمة — 3 قوايم |
| قنوات المباراة | سليمة |
| الأخبار | سليمة |
| القرآن | سليمة |
| المصحف | سليمة |
| القرّاء | سليمة |
| الابتهالات | سليمة |
| الإذاعات | سليمة — 163/163 رابط صوت OK |
| الوسائط | سليمة |
| التطبيقات | سليمة |
| الإعدادات | سليمة — 7 LazyColumn مسجلين |
| عن التطبيق | سليمة |
| المشغل | اتصلح: retry + fallbacks + رسالة خطأ |
| مشغل التلفزيون | سليمة |
| الأهداف | سليمة |
| الجزيرة | اتصلح: مفيش «-» لما النتيجة ناقصة |
| HDMI | سليمة |
| الصلاة | سليمة |
| التشكيل | سليمة |
| الترتيب/الهدافين/الفريق/الطقس | سليمة |
| فحص النظام/الفحص الذاتي | سليمة |
| الوعظ/IPTV/الأذكار/المقال/المنصات | سليمة |

## اتصلح كمان
- RadioChooserOverlay: الخلفية واللوحة `canFocus = false` + TvModal + LazyColumn مسجل في TvScrollBus (كانت فاضلة من جولة 0.90.51).
- IslandCore: FULL_TIME من غير نتيجة بقت «انتهت · فريق × فريق» بدل «-» + اختبار JVM.
"""
(ROOT / "docs/reports/radio-audit-1219.md").write_text(report, encoding="utf-8")
print("report written")

# 10) تنظيف الـworkflows والسكربتات المؤقتة
for rel in (
    "scripts/_apply_radio_audio_fix.py",
    ".github/workflows/_apply-radio-audio.yml",
    ".github/workflows/_radio-probe.yml",
    ".github/workflows/_audit.yml",
):
    target = ROOT / rel
    if target.exists():
        target.unlink()
        print("removed", rel)
