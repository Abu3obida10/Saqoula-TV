package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** 0.90.53: فتح مدخل HDMI رقم 1 أو 2 نفسه (مش شاشة المدخلات اللي بتقف على 1). */
internal object TvInputLauncher {
    fun openInput(context: Context, input: String): Boolean {
        val wanted = input.trim().takeIf { it == "1" || it == "2" } ?: return false
        return try {
            val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                ?: return false
            val info = manager.tvInputList.firstOrNull { item ->
                item.type == TvInputInfo.TYPE_HDMI && matchesInput(item.id, wanted)
            } ?: return false
            val uri = TvContract.buildChannelUriForPassthroughInput(info.id)
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            true
        } catch (error: Exception) {
            false
        }
    }

    private fun matchesInput(id: String?, wanted: String): Boolean {
        val raw = id?.trim()?.lowercase() ?: return false
        val n = raw.replace("-", "").replace("_", "").replace(" ", "")
        return n.endsWith("hdmi$wanted") || n.endsWith(":$wanted") ||
            n.endsWith("/$wanted") || n.endsWith("in$wanted")
    }
}
