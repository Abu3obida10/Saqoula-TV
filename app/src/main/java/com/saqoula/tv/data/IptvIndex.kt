package com.saqoula.tv.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * فحص وجود فهرس IPTV لمصدر واحد على القرص قبل قراءة أي صفحة.
 *
 * ليه: `IptvRepository.page()` بترجع صفحة فاضية في تلات حالات مختلفة (الفهرس مش
 * موجود / القراءة فشلت / الجروب فاضي فعلًا)، فالشاشة كانت بتعرض نفس الكلام في
 * التلاتة. الفحص ده بيفرّق بين «مفيش قائمة» و«فيه فهرس بس القراءة رجعت فاضية».
 *
 * المسارات هنا نفس مسارات IptvSources (filesDir/iptv-index/<id>) — الفحص قراءة بس،
 * بيشتغل على Dispatchers.IO، ومابيلمسش أي ملف.
 */
object IptvIndex {

    private const val DIR = "iptv-index"
    private const val DATA = "channels.dat"
    private const val OFFSETS = "channels.off"
    private const val GROUP_IDS = "channels.gid"
    private const val META = "meta.json"

    /** true لو كل ملفات فهرس المصدر موجودة وملف القنوات مش فاضي. */
    suspend fun present(
        context: Context,
        sourceId: String = IptvSources.LEGACY_ID,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(File(context.filesDir, DIR), sourceId)
            val data = File(dir, DATA)
            val meta = File(dir, META)
            meta.isFile && meta.length() > 0L &&
                data.isFile && data.length() > 0L &&
                File(dir, OFFSETS).isFile &&
                File(dir, GROUP_IDS).isFile
        }.getOrDefault(false)
    }
}
