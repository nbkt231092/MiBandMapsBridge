package com.miband.mapsbridge

import android.app.Notification
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import java.text.Normalizer
import java.util.Locale

data class NavInstruction(
    val directionTag: String,
    val distanceText: String,
    val distanceMeters: Int?,
    val instruction: String,
    val nextInstruction: String = "",
    val etaText: String = ""
) {
    /** Key đại diện cho ngã rẽ hiện tại (không phụ thuộc khoảng cách đang đếm ngược). */
    val turnKey: String
        get() = "${directionTag}|${instruction.lowercase(Locale.ROOT).trim()}|${nextInstruction.lowercase(Locale.ROOT).trim()}"
}

object NavigationParser {

    private val distanceRegex = Regex(
        """(\d+(?:[.,]\d+)?)\s*(km|m|mi|ft)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(context: Context, notification: Notification, useArrows: Boolean): NavInstruction? {
        val extras = notification.extras
        val rawParts = mutableListOf<String>()

        fun addIfNotBlank(cs: CharSequence?) {
            val s = cs?.toString()?.trim()
            if (!s.isNullOrEmpty() && !rawParts.contains(s)) {
                rawParts.add(s)
            }
        }

        addIfNotBlank(extras.getCharSequence(Notification.EXTRA_TITLE))
        addIfNotBlank(extras.getCharSequence(Notification.EXTRA_TEXT))
        addIfNotBlank(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        addIfNotBlank(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))

        // Google Maps thường dùng custom RemoteViews cho thanh điều hướng
        @Suppress("DEPRECATION")
        val remoteViewsList = listOfNotNull(
            notification.bigContentView,
            notification.contentView
        )
        for (rv in remoteViewsList) {
            extractTextsFromRemoteViews(context, rv).forEach { addIfNotBlank(it) }
        }

        if (rawParts.isEmpty()) return null

        // Lọc bỏ các nút hành động mặc định của Google Maps
        val filtered = rawParts.filterNot { line ->
            val lower = line.lowercase(Locale.ROOT)
            lower == "thoát điều hướng" ||
                lower == "exit navigation" ||
                lower == "thoát" ||
                lower == "exit" ||
                lower == "google maps" ||
                lower == "maps"
        }

        if (filtered.isEmpty()) return null

        var distanceText = ""
        var distanceMeters: Int? = null
        var etaText = ""
        var nextInstruction = ""
        val instructionLines = mutableListOf<String>()

        for (line in filtered) {
            val distMatch = distanceRegex.find(line)
            if (distanceMeters == null && distMatch != null && line.length <= 24) {
                distanceText = distMatch.value.trim()
                distanceMeters = toMeters(distMatch.groupValues[1], distMatch.groupValues[2])
                continue
            }

            if (etaText.isEmpty() && looksLikeEta(line)) {
                etaText = line
                continue
            }

            if (nextInstruction.isEmpty() && looksLikeNextTurn(line)) {
                val nextDir = detectDirectionTag(line, useArrows)
                nextInstruction = "$nextDir $line".trim()
                continue
            }

            instructionLines.add(line)
        }

        // Nếu khoảng cách nằm chung dòng với chỉ dẫn (ví dụ: "200 m - Rẽ trái vào Nguyễn Trãi")
        if (distanceMeters == null && instructionLines.isNotEmpty()) {
            val firstMatch = distanceRegex.find(instructionLines[0])
            if (firstMatch != null) {
                distanceText = firstMatch.value.trim()
                distanceMeters = toMeters(firstMatch.groupValues[1], firstMatch.groupValues[2])
            }
        }

        val mainInstruction = instructionLines.joinToString(" · ").trim()
        if (mainInstruction.isEmpty() && distanceText.isEmpty()) return null

        val combinedForDirection = "$mainInstruction ${filtered.joinToString(" ")}"
        val directionTag = detectDirectionTag(combinedForDirection, useArrows)

        return NavInstruction(
            directionTag = directionTag,
            distanceText = distanceText,
            distanceMeters = distanceMeters,
            instruction = mainInstruction.ifEmpty { "Tiếp tục đi" },
            nextInstruction = nextInstruction,
            etaText = etaText
        )
    }

    fun formatForBand(nav: NavInstruction, stripAccents: Boolean): Pair<String, String> {
        val titleParts = mutableListOf<String>()
        if (nav.directionTag.isNotEmpty()) titleParts.add(nav.directionTag)
        if (nav.distanceText.isNotEmpty()) titleParts.add(nav.distanceText)
        val rawTitle = if (titleParts.isEmpty()) "Chỉ đường" else titleParts.joinToString(" ")

        val rawBody = buildString {
            append("1. ")
            append(nav.instruction)
            if (nav.nextInstruction.isNotEmpty()) {
                append("\n2. ")
                append(nav.nextInstruction)
            }
            if (nav.etaText.isNotEmpty()) {
                append("\n")
                append(nav.etaText)
            }
        }.trim()

        return if (stripAccents) {
            removeVietnameseAccents(rawTitle) to removeVietnameseAccents(rawBody)
        } else {
            rawTitle to rawBody
        }
    }

    private fun extractTextsFromRemoteViews(context: Context, rv: RemoteViews): List<String> {
        val texts = mutableListOf<String>()
        try {
            val container = FrameLayout(context)
            val view = rv.apply(context, container)
            collectTextViews(view, texts)
        } catch (_: Throwable) {
            // Bỏ qua nếu không inflate được RemoteViews của tiến trình khác
        }
        return texts
    }

    private fun collectTextViews(view: View, out: MutableList<String>) {
        if (view is TextView) {
            val t = view.text?.toString()?.trim()
            if (!t.isNullOrEmpty() && !out.contains(t)) {
                out.add(t)
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }

    private fun toMeters(valueStr: String, unit: String): Int? {
        val num = valueStr.replace(',', '.').toDoubleOrNull() ?: return null
        return when (unit.lowercase(Locale.ROOT)) {
            "km" -> (num * 1000.0).toInt()
            "m" -> num.toInt()
            "mi" -> (num * 1609.34).toInt()
            "ft" -> (num * 0.3048).toInt()
            else -> null
        }
    }

    private fun looksLikeEta(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        return (lower.contains("phút") || lower.contains("min") || lower.contains("giờ") || lower.contains("hr")) &&
            (lower.contains("·") || lower.contains("•") || lower.contains("đến") || lower.contains("eta") || lower.contains("km"))
    }

    private fun looksLikeNextTurn(text: String): Boolean {
        val lower = removeVietnameseAccents(text).lowercase(Locale.ROOT).trim()
        return lower.startsWith("sau do") ||
            lower.startsWith("tiep theo") ||
            lower.startsWith("then ") ||
            lower.startsWith("after that")
    }

    private fun detectDirectionTag(text: String, useArrows: Boolean): String {
        val lower = removeVietnameseAccents(text).lowercase(Locale.ROOT)
        return when {
            lower.contains("quay dau") || lower.contains("u-turn") || lower.contains("make a u") ->
                if (useArrows) "↺" else "[QUAY DAU]"
            lower.contains("vong xuyen") || lower.contains("bung binh") || lower.contains("roundabout") ->
                if (useArrows) "↻" else "[VONG XUYEN]"
            lower.contains("chech sang trai") || lower.contains("di ve ben trai") || lower.contains("slight left") || lower.contains("keep left") ->
                if (useArrows) "↖" else "[CHECH TRAI]"
            lower.contains("chech sang phai") || lower.contains("di ve ben phai") || lower.contains("slight right") || lower.contains("keep right") ->
                if (useArrows) "↗" else "[CHECH PHAI]"
            lower.contains("re trai") || lower.contains("turn left") || lower.contains("sharp left") ->
                if (useArrows) "←" else "[RE TRAI]"
            lower.contains("re phai") || lower.contains("turn right") || lower.contains("sharp right") ->
                if (useArrows) "→" else "[RE PHAI]"
            lower.contains("dich den") || lower.contains("da den") || lower.contains("arrive") || lower.contains("destination") ->
                if (useArrows) "★" else "[DICH DEN]"
            lower.contains("di thang") || lower.contains("tiep tuc") || lower.contains("continue") || lower.contains("straight") || lower.contains("head ") ->
                if (useArrows) "↑" else "[DI THANG]"
            else ->
                if (useArrows) "➤" else "[DI]"
        }
    }

    fun removeVietnameseAccents(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }
}
