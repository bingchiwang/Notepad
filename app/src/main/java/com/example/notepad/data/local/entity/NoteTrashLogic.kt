package com.example.notepad.data.local.entity

import kotlin.math.ceil

/**
 * 記事回收桶核心業務規則（預設保留 30 天後自動永久清除）
 */
object NoteTrashLogic {

    /** 回收桶自動保留天數 */
    const val RETENTION_DAYS = 30

    /** 一日毫秒數 */
    const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    /** 回收桶保留總毫秒數（30 天） */
    const val RETENTION_MILLIS = RETENTION_DAYS * MILLIS_PER_DAY

    /**
     * 計算回收桶到期清除的截止時間戳；凡 `deletedAt <= cutoffMillis` 皆視為已逾期可永久清除
     */
    fun expirationCutoffMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return nowMillis - RETENTION_MILLIS
    }

    /**
     * 判斷回收桶中的記事是否已超過保留期限
     */
    fun isExpired(deletedAt: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (deletedAt == null) return false
        return nowMillis - deletedAt >= RETENTION_MILLIS
    }

    /**
     * 計算距離自動永久清除的剩餘天數（未到期最少回傳 1 天，已到期回傳 0 天）
     */
    fun remainingDays(deletedAt: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val remainingMillis = (deletedAt + RETENTION_MILLIS) - nowMillis
        if (remainingMillis <= 0L) return 0
        return ceil(remainingMillis.toDouble() / MILLIS_PER_DAY.toDouble())
            .toInt()
            .coerceIn(1, RETENTION_DAYS)
    }

    /**
     * 格式化回收桶卡片顯示之剩餘天數提示
     */
    fun formatRemainingLabel(deletedAt: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val days = remainingDays(deletedAt, nowMillis)
        return if (days <= 0) {
            "即將自動永久清除"
        } else {
            "剩餘 $days 天自動清除"
        }
    }
}
