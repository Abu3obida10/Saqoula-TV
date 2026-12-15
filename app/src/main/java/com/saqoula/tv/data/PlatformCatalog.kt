package com.saqoula.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * منصة بث رياضية واحدة من assets/platforms.json — معلومات عامة بس: الاسم، وصف سطر
 * واحد، الدوريات اللي بتنقلها، الرابط الرسمي، وملاحظة قصيرة. مفيش أسعار ولا أي
 * تفاصيل بتتغير في الملف ده (شوف 0.33.0 في docs/README.md).
 */
data class BroadcastPlatform(
    val id: String,
    val nameAr: String,
    val nameEn: String?,
    val tagline: String,
    val covers: List<String>,
    val url: String,
    val note: String?,
    /** كلمات بتطابق أسماء القنوات اللي بتيجي في fixtures.json (beIN، شاهد، ثمانية…). */
    val channels: List<String>,
)

/**
 * قراءة platforms.json ومطابقة أسماء القنوات بالمنصات (0.33.0).
 *
 * كل حاجة هنا متسامحة عن قصد: أي ملف ناقص أو حقل غلط بيرجع قايمة فاضية بدل كراش،
 * وأي عنصر مالوش اسم أو رابط بيتشال. الوكيل بتاع البيانات بيوسّع fixtures.json كل
 * يوم، فأي قناة جديدة مالهاش تطابق واضح مابتظهرلهاش منصة خالص — ما بنخمّنش.
 */
object PlatformCatalog {

    private const val ASSET = "platforms.json"

    @Volatile
    private var cached: List<BroadcastPlatform>? = null

    /** القايمة محفوظة في الذاكرة بعد أول قراءة — الشاشة بتتقرى كل مرة تفتح. */
    fun load(context: Context): List<BroadcastPlatform> {
        cached?.let { return it }
        val text = runCatching {
            context.assets.open(ASSET).bufferedReader().use { it.readText() }
        }.getOrNull().orEmpty()
        val parsed = parse(text)
        cached = parsed
        return parsed
    }

    /** نفس الشكل {platforms: [...]} أو مصفوفة مباشرة؛ أي شكل تاني بيرجع فاضي. */
    fun parse(text: String): List<BroadcastPlatform> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("platforms") ?: return emptyList()
        }

        val result = mutableListOf<BroadcastPlatform>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val nameAr = item.optString("name_ar").trim()
            val url = item.optString("url").trim()
            if (nameAr.isBlank() || url.isBlank()) continue
            result += BroadcastPlatform(
                id = item.optString("id").trim().ifBlank { "platform-$index" },
                nameAr = nameAr,
                nameEn = item.optString("name_en").trim().ifBlank { null },
                tagline = item.optString("tagline_ar").trim(),
                covers = readStrings(item.optJSONArray("covers")),
                url = url,
                note = item.optString("note_ar").trim().ifBlank { null },
                channels = readStrings(item.optJSONArray("channels")),
            )
        }
        return result
    }

    private fun readStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val items = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val value = array.optString(index).trim()
            if (value.isNotEmpty()) items += value
        }
        return items
    }

    /**
     * اسم القناة زي ما هو في fixtures.json («بى ان سبورت 3 HD»، «beIN SPORTS 1»،
     * «‎MBC Action»، «ثمانية 2»…) والقايمة اللي في الملف.
     *
     * المطابقة بعد التطبيع (حروف صغيرة + شيل المسافات والعلامات الخفية)، وأول منصة
     * كلمة منها موجودة في اسم القناة هي اللي بترجع. لو مفيش تطابق واضح → null،
     * وما بنكتبش أي «المنصة:» في الشاشة.
     */
    fun platformForChannel(
        platforms: List<BroadcastPlatform>,
        channel: String?,
    ): BroadcastPlatform? {
        val key = normalize(channel.orEmpty())
        if (key.isEmpty()) return null
        return platforms.firstOrNull { platform ->
            platform.channels.any { pattern ->
                val clean = normalize(pattern)
                clean.isNotEmpty() && key.contains(clean)
            }
        }
    }

    /** حروف صغيرة، من غير مسافات ولا شرط ولا علامات اتجاه (LRM/RLM) اللي بتيجي في المصدر. */
    private fun normalize(raw: String): String = buildString {
        raw.lowercase().forEach { char ->
            when {
                char.isWhitespace() -> Unit
                char == '-' || char == '_' || char == '.' || char == ':' || char == '(' || char == ')' -> Unit
                char.code == 0xA0 -> Unit
                char.code in 0x200B..0x200F -> Unit
                char.code in 0x202A..0x202E -> Unit
                char.code in 0x2066..0x2069 -> Unit
                else -> append(char)
            }
        }
    }
}
