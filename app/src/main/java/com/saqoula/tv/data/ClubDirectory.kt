package com.saqoula.tv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.util.Locale

/** نادي من docs/data/clubs.json: الاسم بالإنجليزي والعربي والشعار. */
data class ClubBadge(
    val name: String,
    val nameAr: String?,
    val logoUrl: String?,
)

/**
 * دليل الأندية: بيحوّل أي اسم فريق (عربي أو إنجليزي) لشعاره واسمه العربي.
 *
 * البيانات بتتحمّل مرة واحدة في MainActivity. الفهرس متخزن في state، فأي شاشة
 * قرأت منه بتتحدّث لوحدها أول ما الشعارات توصل من الشبكة.
 */
object ClubDirectory {

    private var index by mutableStateOf<Map<String, ClubBadge>>(emptyMap())

    fun parse(text: String): List<ClubBadge> {
        val array = JSONArray(text)
        val badges = mutableListOf<ClubBadge>()
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            val name = item.optString("name").trim()
            if (name.isBlank()) continue
            badges += ClubBadge(
                name = name,
                nameAr = item.optString("name_ar").trim().ifBlank { null },
                logoUrl = item.optString("logo_url").trim().ifBlank { null },
            )
        }
        return badges
    }

    fun load(badges: List<ClubBadge>) {
        if (badges.isEmpty()) return
        val next = HashMap<String, ClubBadge>(badges.size * 2)
        badges.forEach { badge ->
            next[keyOf(badge.name)] = badge
            badge.nameAr?.let { arabic -> next[keyOf(arabic)] = badge }
        }
        index = next
    }

    /** أول اسم بيلاقي له شعار، بالترتيب اللي بتديه له. */
    fun logoFor(vararg names: String?): String? = names
        .asList()
        .firstNotNullOfOrNull { name -> name?.let { raw -> find(raw)?.logoUrl } }

    /** أول اسم بيلاقي له اسم عربي في الدليل. */
    fun arabicFor(vararg names: String?): String? = names
        .asList()
        .firstNotNullOfOrNull { name -> name?.let { raw -> find(raw)?.nameAr } }

    /** أول اسم بيلاقي له نادي كامل في الدليل (محتاجه في مطابقة أسماء المفضلة). */
    fun badgeFor(vararg names: String?): ClubBadge? = names
        .asList()
        .firstNotNullOfOrNull { name -> name?.let { raw -> find(raw) } }

    private fun find(raw: String): ClubBadge? {
        val key = keyOf(raw)
        return if (key.isBlank()) null else index[key]
    }

    private fun keyOf(raw: String): String = raw.trim().lowercase(Locale.ROOT)
}
