package com.saqoula.tv.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 0.45.0 — فحص وجود فهرس IPTV على القرص قبل قراءة أي صفحة.
 *
 * ليه: `IptvRepository.page()` بترجع صفحة فاضية في تلات حالات مختلفة (الفهرس مش
 * موجود / القراءة فشلت / الجروب فاضي فعلًا)، فالشاشة كانت بتعرض نفس الكلام في
 * التلاتة. الفحص ده بيفرّق بين «مفيش قائمة» و«فيه فهرس بس القراءة رجعت فاضية».
 *
 * المسارات هنا نفس مسارات IptvRepository (filesDir/iptv-index) — الفحص قراءة بس،
 * بيشتغل على Dispatchers.IO، ومابيلمسش أي ملف.
 */
object IptvIndex {

    private const val DIR = "iptv-index"
    private const val DATA = "channels.dat"
    private const val OFFSETS = "channels.off"
    private const val GROUP_IDS = "channels.gid"
    private const val META = "meta.json"

    /** true لو كل ملفات الفهرس الأربعة موجودة وملف القنوات مش فاضي. */
    suspend fun present(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, DIR)
            val data = File(dir, DATA)
            val meta = File(dir, META)
            meta.isFile && meta.length() > 0L &&
                data.isFile && data.length() > 0L &&
                File(dir, OFFSETS).isFile &&
                File(dir, GROUP_IDS).isFile
        }.getOrDefault(false)
    }
}
