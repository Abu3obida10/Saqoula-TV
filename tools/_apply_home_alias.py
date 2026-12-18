import base64, gzip, re, os

NEW_FILES = {'app/src/main/java/com/saqoula/tv/home/HomeAliasManager.kt': 'H4sIABWkJWsC/81XX0/bVhR/z6e465NdUYPUp1WjkxsMRE0chE0nniw3uQFvjh3sG7YIIQ0aoIv2so8wVWpYRIcobB37JNffZufY14ltEmjhZZESX98/557zO7/zJx278YO9RUnDbyuhveN3XVthu8q236alktPu+AEjttcMfKepNHyPUY8pZR/mPRjpNuyauQmeP7FZy5X4MWu101bWEsVqtge/QXFjJ/B3nSYNFIMy5nhbYak0//hxiTwmC8rXC8rTp88IH0Z9PuIfojfREYkOokE8E/28Wq9pxHYdOyT8FDYM+XW69xM/jQbRoYJy4qkrWL3ifyQvF/x9NOCX8IWJ0+iQj4jdYM6uw3pPEnnSFBSVVfhRcVkm0VF0HB3wv0AYiLiOjoVKVXVDL69q6/xXvBl24OwRvwSV/uTnqD5oxc/5BQ7eRodgzQkfEhgOQKszMAAkDqNj0PVC2AICQAz/mLy+wzsBAVSA8H/xGIxBRN5wEqt3GZ3APXDzCFFDMOZL/uvvaYORsS3CLWSvVCLwAb+FjOzaLlGrFdWwdBUwXiSPbsXjUXK21fWQfQmjpEZCm2dE8EfGUYZuZDE+hJ/cfHpQ6SS8wbm5jDZychmQhLCgC2JusgHAOQCn/Bb1icTfRW8J/yCwPElwGsL6CAAf8r9jEiRoJr4C9AHBA/SZrCBiqWlOqHn2a5c2p5n2wvddanugTdD1yjZrbAOXAdTURES0LaBeJAUT09BIN/+4TT0iie3KFmVjgIQGIlakG2jLspy5FD/56FPK9dpaXdd009J09UVVW7IMUzW19I08eR6jeh8RSxUjfp17yGFrw9DWHyhBNytVlBNb07LdMG8OhQlcyeCriuiveC1/CqhzZEFWaAL9WNR+PNrH4/VgibbsrsskxC5DUAxGfs0/Rf35OC5TVk5jbD6c4zwxElszCS1LyJCyWYycI0LdMTM/k6MhsxnGlNMikhDxMEZN8EqA33uIbwvgi4Q1JZSUcHbQ5BSY4uzceozHrXxcqoO6LyvVqqWurU12yuPROJ4KXImZeTObaWHHIeYrEp1g4kKiFCpCLnkRqCp9rCRAlkEhXYmLME3fN2U5cRWHLUmVl5KHopbNSl23ampFlxW72YTTdMsPeul6GZy2Ul/ftJDi8h2+yoGrBDT03V2aRqSUaDBXRL2mmuVVa0lbVjeqplXXq5tyTs63ip2J6cJSprIUVuhOF7wyvQQ5W54f0LIdopfiQCeLi5/tXajclxjZ/PfEi6fw+wY6gTOYGqVRHtce0aXEZR5bC/Aw9giTFibbvkgxwrivH/2SiDnD7fxjjgw+26YBEkHAGE4jBATINwYLgAXP/2ek2OnSoJeIEcRwwIR7UkNp2x3dZ3rXdckecViOKTlyZNJMfLDluAxbJfIVnPpCqhREMR/QluRpzKHtDuvFqzeTA3Y24PcroBM2gZnMIMgzjQlpYRGZpZAl6p7buztFzCSQrEBfhBpLGW3jUgcde4a0w7gNHcDz4o6OfNLhH/N/4HmUkNwyNNOs6CsGdMsQPddpWCTBdA7S3kf9fMfmd6hn9EJG26h5+gfjNkPzRG/AnxSnCTQOAQHXCVm9la8eIgBSyWkI5NQtFJQZR2qqrq5oY9ZCKTG+UMKU3RPet/yAiHiB8M0YVizuaDbCRpszU0AxcKFEBqyQrzH+l10bwBbBv1xVVyzU9FXF3LR07TvLVI2Xcj4y94FLRrfRoGGYm8dmJFFKJgFl3cDLN6mT2BKrk6Zvv7Rf+g++LY//Gg8AAA==', 'app/src/main/java/com/saqoula/tv/home/TvHomeOverrideService.kt': 'H4sIABWkJWsC/51WS2/bRhC+61eML4FkuLQC99AKdg1Flh+ILRkiEyMnYU2tJcYUyZArGUZhIH7IFtxcgvbYW9HKVvyok/Th9pZfsbzml3R2KcokJR1SGZao3W9mvm92ZlYO0XdJnYJuNxWPvLJbJlFYW2nYTZpKGU3HdhkQq+baRk0huk49z9g2TIPte9RtGzpV8tFFNVhMGuq2xajFlDX5kdy1PUXd9xhtFkxb303utg26F48cD1lsR1wmVGwQw8rrzGgjLpWanZ5OwTRklW++VrI54Df81u/wS+C3/Mbv+ifAL/gH/5z/JdYuxIN/gp9nvAf8I+/h/yV8elf0HAO05+FS3z8G3kPgHf8NTYT95ad/4fPrn0Qsv8uv8P82cHIhAR1+Df4J/nX4B94PWIB/7h/ye/8tLguo3/FPMRb/FR+O0f2pcBvEGZDFGOi4z/9G/F2wc4OEuwj7/POPCgYPtH6bVebmciL2Ee8L0v/4byX6EmTEE/8HjId0hfo+qugh8EI69E/x/ZD/Hkb+BRn3kJCgkmb7Dt0yrJq9pzLCaKFBrDqtZfibQDZadwOrPj4eYqreAzq/wuD3gfOYekQj5Aq19P2zQTT+By7LWPgNU4DcUWg/yEZGqBew8GCSZxDI6fF79Ig6JKtOmGMhvuuf+eeBmVAppfM/hSl/E+ZC0kVCSOR1eO4iVUj+TvpAk2s8EXw8xvp5nAX+TvI6Fa4vpM5jJHAumN8LrnisIotChzgR5C6+v8fNK34pTm02pZvE80Brr2ILltvUdY0aHfQV5GBcu6Uz8H0qBfhyXKONpwFt4gK6YRXKWq6VZ7AA2fURhM0a1BVhvByolM2rzDWs+ncIpk1HeGfpzIiRmAyeqhPLorXQsQTZA66w07LAtgbcCjYCdUZrkiQMXl7Loa4yDvQAwRCSW3rHdlH6AjC3RYP9g7ERxXRx3ZaDrBH9zDLYWNjo9EhT8Z7IrdxZjJJuExP0luviukiR2IfFHLgyx0OUsQPpAUqRGA07BaYWxnhXtBebxerWWmmpvFVVtbxWrBZW86WV4lIm6VXEdnbrGDf07QSDu0SadFFhdnB2qHyU0eysbDAIKxir8xCbJOgz0WM4CQatgC1yNJiKoluwcD8CVnhPVCfaYTN0ggmlxPQiM4W+ahHTS0dozYBRt2yXFog3PL7MJHKjM6HrH2GvHsKXtDmkcUp1RUthX03q74xQIqxxzImRg7NJ9LjMwbXkcRaXNyXqMG8axNsgFopzFcMrWmTbxIJlDcMbVTXJaonukJbJxM4Ey9Gy38G00kwy3zBlWJEGHvqJVYxl76GDyOWqUJM4Hq1VKDGZgSTifmMjY0q0Njx6JL18FR8n81Apas8qpaq2Wilr2nqxuqGOp7Dt2q16QzSM27IKhOkNLNNIU0nNjLgsvKfTsS3xCn41yHzNQPRKz+XkrFRekjbJKMRxzP2E5/BFarVlk9S99NjdhyDK8np+pZovaGvP17QX1VJxq6rl1adguxMNJxqra6UVTIxW3vxf5pViubJUrKB9dblSLmkzY11kRlYP4sAHwAHWn9qSQyhep4MjyiRyFzsvwHmNBdlcMe1tYooDsK30ynr5SX5dUi6XqqvljWIGR/Mw3vApcRNhPUWneHi5iOmcqP4cPLFtkxIrOYa/tLCngmYaFnPiEpsHQb6qFvKlaCGHHkauvFCBvF2GPYgbIy0/3N0M5qIXtP04/fjb1SEW5hXs7Zd4G0Yk4+9nj0nho22HUR9nq9ns4H6Pw6OyEDgXAR6kDlL/Aa0yYkT9CwAA', 'app/src/main/java/com/saqoula/tv/ui/HomeAliasPanel.kt': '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'}

EDITS = [
    ("app/src/main/AndroidManifest.xml",
     """            <!-- 0.84.0: HOME مع DEFAULT و LAUNCHER — Espi TV هو شاشة التلفزيون الأساسية -->
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
""",
     """            <!-- 0.90.33: HOME اتنقل لـactivity-alias تحت عشان نقدر نوقفه بأمان من الإعدادات -->
"""),
    ("app/src/main/AndroidManifest.xml",
     """            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
""",
     """            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- 0.90.33: HOME على activity-alias لوحده — بيتعطّل من الإعدادات من غير ما
             التطبيق نفسه يختفي، فيقدر المستخدم يرجع لانشر التلفاز الأصلي بأمان. -->
        <activity-alias
            android:name=".home.HomeAlias"
            android:enabled="true"
            android:exported="true"
            android:label="@string/app_name"
            android:targetActivity=".MainActivity">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity-alias>
"""),
    ("app/src/main/res/xml/accessibility_service_config.xml",
     """    android:notificationTimeout="100"
    android:description="@string/app_name" />""",
     """    android:notificationTimeout="100"
    android:canRetrieveWindowContent="false"
    android:description="@string/accessibility_service_description" />"""),
    ("app/src/main/res/values/strings.xml",
     """    <string name="app_name">Espi TV</string>
</resources>""",
     """    <string name="app_name">Espi TV</string>
    <string name="accessibility_service_description">الخدمة دي بتخلي Espi TV يفضل الشاشة الرئيسية — بتفتحه تاني لو التلفاز رجّعك للنظام</string>
</resources>"""),
    ("app/src/main/java/com/saqoula/tv/ui/HomeSetupScreen.kt",
     "import com.saqoula.tv.ui.theme.CardNavy",
     "import com.saqoula.tv.home.HomeAliasManager\nimport com.saqoula.tv.ui.theme.CardNavy"),
    ("app/src/main/java/com/saqoula/tv/ui/HomeSetupScreen.kt",
     """    /** 0.90.27: true = خدمة «إمكانية الدخول» (TvHomeOverrideService) مفعّلة. */
    var accessibilityActive by mutableStateOf(false)
        private set

    fun refresh(context: Context) {
        val app = context.applicationContext
        isDefaultHome = runCatching {
            defaultHomePackage(app)?.equals(app.packageName, ignoreCase = true) == true
        }.getOrDefault(false)
        overlayAllowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        accessibilityActive = accessibilityEnabled(app)
    }
""",
     """    /** 0.90.27: true = خدمة «إمكانية الدخول» (TvHomeOverrideService) مفعّلة. */
    var accessibilityActive by mutableStateOf(false)
        private set

    /** 0.90.33: true = الـHOME alias بتاعنا مفعّل (ممكن يوقف من الإعدادات). */
    var homeAliasEnabled by mutableStateOf(true)
        private set

    fun refresh(context: Context) {
        val app = context.applicationContext
        isDefaultHome = runCatching {
            defaultHomePackage(app)?.equals(app.packageName, ignoreCase = true) == true
        }.getOrDefault(false)
        overlayAllowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        accessibilityActive = accessibilityEnabled(app)
        homeAliasEnabled = HomeAliasManager.isEnabled(app)
    }

    /** 0.90.33: وقف الشاشة الرئيسية بتاعتنا بأمان (الـHOME alias بس، التطبيق نفسه يفضل). */
    fun disableHomeAlias(context: Context): Boolean {
        val ok = HomeAliasManager.setEnabled(context.applicationContext, false)
        refresh(context)
        return ok
    }

    /** 0.90.33: رجّع شاشة Espi TV الرئيسية تاني. */
    fun enableHomeAlias(context: Context): Boolean {
        val ok = HomeAliasManager.setEnabled(context.applicationContext, true)
        refresh(context)
        return ok
    }

    /** 0.90.33: true = مفيش لانشر تاني على الجهاز غير Espi TV. */
    fun isOnlyHome(context: Context): Boolean =
        HomeAliasManager.isOnlyHome(context.applicationContext)
"""),
    ("app/src/main/java/com/saqoula/tv/ui/HomeSetupScreen.kt",
     """                        hint = "فعّلها من «إمكانية الدخول» عشان زر الهوم يرجع لـEspi TV من أي مكان.",
                        actionLabel = "تفعيل إمكانية الدخول",
                        onAction = { HomeLauncher.requestAccessibility(context) },
                    )
                }""",
     """                        hint = "الخدمة دي بتخلي Espi TV يفضل الشاشة الرئيسية — بتفتحه تاني لو التلفاز رجّعك للنظام",
                        actionLabel = "تفعيل إمكانية الدخول",
                        onAction = { HomeLauncher.requestAccessibility(context) },
                    )
                }
                item {
                    HomeAliasCard()
                }"""),
    ("app/src/main/java/com/saqoula/tv/ui/SettingsScreen.kt",
     """                            SettingsCard(title = "إمكانية الدخول") {
                                Text(
                                    text = "الشاشة الرئيسية مش هتبقى ثابتة غير لما خدمة «إمكانية الدخول» تتفعّل. اضغط الزر وهتفتح شاشة النظام — فعّل Espi TV من القايمة.",
                                    color = Muted,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AccessibilityShortcut(enabled = accessibility)
                            }""",
     """                            SettingsCard(title = "إمكانية الدخول") {
                                Text(
                                    text = HOME_ACCESSIBILITY_EXPLANATION + ". فعّلها من القايمة واختار Espi TV.",
                                    color = Muted,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AccessibilityShortcut(enabled = accessibility)
                            }"""),
    ("app/src/main/java/com/saqoula/tv/ui/SettingsScreen.kt",
     """        AccessibilityShortcut(enabled = accessibility)
        ChipButton(label = "فعّل الشاشة الرئيسية", onAction = onOpenHomeSetup)
    }

    SettingsCard(title = "فحص النظام") {""",
     """        AccessibilityShortcut(enabled = accessibility)
        ChipButton(label = "فعّل الشاشة الرئيسية", onAction = onOpenHomeSetup)
    }

    HomeAliasCard()

    SettingsCard(title = "فحص النظام") {"""),
]

for path, data in NEW_FILES.items():
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(gzip.decompress(base64.b64decode(data)))

for path, old, new in EDITS:
    s = open(path, encoding="utf-8").read()
    if new in s and old not in s:
        continue
    assert old in s, (path, old[:50])
    assert s.count(old) == 1, (path, old[:50], s.count(old))
    open(path, "w", encoding="utf-8").write(s.replace(old, new))

# Bump version from whatever main has right now.
p = "app/build.gradle.kts"
s = open(p, encoding="utf-8").read()
m = re.search(r"versionCode = (\d+)", s)
n = re.search(r'versionName = "([^"]+)"', s)
assert m and n
code = int(m.group(1)) + 1
parts = n.group(1).split(".")
parts[-1] = str(int(parts[-1]) + 1)
name = ".".join(parts)
s = s[:m.start()] + f"versionCode = {code}" + s[m.end():]
s = s.replace(f'versionName = "{n.group(1)}"', f'versionName = "{name}"', 1)
open(p, "w", encoding="utf-8").write(s)
print("applied", name, code)
