import re

REPO = "."
src_path = REPO + "/app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt"
text = open(src_path, encoding="utf-8").read()

i0 = text.index("            Column(\n                modifier = Modifier\n                    .fillMaxSize()\n                    .padding(horizontal = HomeLayout.SIDE_DP.dp)")
i1 = text.index("            if (menuOpen) {")
NEW_ROOT = '''            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // 0.60.1: كل حاجة بتتحسب من مقاس الشاشة — مفيش رقم ثابت على العمود.
                val screenHeightDp = maxHeight.value
                val screenWidthDp = maxWidth.value
                // الهامش الأفقي: 8dp أو 0.5% من العرض، الأصغر (كان 46dp).
                val sidePadDp = minOf(8f, screenWidthDp * 0.005f)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = sidePadDp.dp),
                ) {
                    // 1) الهيدر — 10% من الشاشة، من أول بكسل فوق.
                    HomeBand(
                        weight = HomeBands.HEADER,
                        refDp = HomeBands.HEADER_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        HeaderBar(
                            name = SaqoulaSettings.state.userName,
                            prayer = prayer,
                            notice = cacheAge,
                            refreshing = RefreshBus.working,
                            onRefresh = refresh,
                            onMenu = { menuOpen = true },
                            onSearch = { searchOpen = true },
                        )
                    }

                    // 2) كروت المباريات — 42%: 3 كروت متساوية في العرض والارتفاع.
                    HomeBand(
                        weight = HomeBands.CARDS,
                        refDp = HomeBands.CARDS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(HomeLayout.CARD_GAP_DP.dp),
                        ) {
                            val shown = matches.take(3)
                            if (shown.isEmpty()) {
                                repeat(3) { slot ->
                                    key("loading-$slot") {
                                        MatchCardPlaceholder(
                                            index = slot + 1,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            } else {
                                shown.forEachIndexed { index, match ->
                                    key(match.clubId.ifBlank { match.home + match.away }) {
                                        HomeMatchCard(
                                            data = refCardForFollowed(match, scorerPhotos),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .entranceStagger(index),
                                            onClick = { onOpenMatch(match) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BandGap(HomeBands.GAP_CARDS_TO_WEATHER)

                    // 3) الطقس (650) والصلاة (904) — 16%.
                    HomeBand(
                        weight = HomeBands.WEATHER_PRAYER,
                        refDp = HomeBands.WEATHER_PRAYER_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            WeatherCard(
                                weather = weather,
                                onClick = onOpenWeather,
                                modifier = Modifier.weight(HomeLayout.WEATHER_WEIGHT),
                            )
                            Spacer(Modifier.width(HomeLayout.WEATHER_PRAYER_GAP_DP.dp))
                            PrayerCard(
                                prayer = prayer,
                                modifier = Modifier.weight(HomeLayout.PRAYER_WEIGHT),
                            )
                        }
                    }
                    BandGap(HomeBands.GAP_WEATHER_TO_APPS)

                    // 4) صف التطبيقات — 13%: 4 أبواب دين + 9 تطبيقات في صف واحد.
                    HomeBand(
                        weight = HomeBands.APPS,
                        refDp = HomeBands.APPS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        FaithAppsRow(
                            apps = apps,
                            context = context,
                            onOpenRoute = onOpenRoute,
                        )
                    }
                    BandGap(HomeBands.GAP_APPS_TO_VERSE)

                    // 5) شريط الآية — 5%، آية كل ساعة.
                    HomeBand(
                        weight = HomeBands.VERSE,
                        refDp = HomeBands.VERSE_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        VerseBar(verse = verse, modifier = Modifier.fillMaxSize())
                    }
                    BandGap(HomeBands.GAP_VERSE_TO_NEWS)

                    // 6) شريط الأخبار — 4%، آخر باند لآخر بكسل في الشاشة.
                    HomeBand(
                        weight = HomeBands.NEWS,
                        refDp = HomeBands.NEWS_REF_DP,
                        screenHeightDp = screenHeightDp,
                    ) {
                        NewsTicker(
                            news = news,
                            onClick = onOpenNews,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

'''
text = text[:i0] + NEW_ROOT + text[i1:]
open(src_path, "w", encoding="utf-8").write(text)
print("root replaced, chars:", len(text))
if "verticalScroll" in text or "rememberScrollState" in text:
    raise SystemExit("FAIL scroll still present")

# ---------- version bump ----------
gradle_path = REPO + "/app/build.gradle.kts"
gradle = open(gradle_path, encoding="utf-8").read()
found = re.search(r"versionCode = (\d+)", gradle)
if not found:
    raise SystemExit("FAIL versionCode not found")
current = int(found.group(1))
gradle = gradle.replace("versionCode = %d" % current, "versionCode = %d" % (current + 1), 1)
gradle = re.sub(r'versionName = "[^"]*"', 'versionName = "0.60.1"', gradle, count=1)
open(gradle_path, "w", encoding="utf-8").write(gradle)
print("versionCode", current, "->", current + 1)
