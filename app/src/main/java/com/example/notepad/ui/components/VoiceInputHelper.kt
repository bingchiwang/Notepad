package com.example.notepad.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher

/**
 * 系統原生語音轉文字（RecognizerIntent）啟動與結果解析工具
 *
 * - 預設使用繁體中文（台灣 `zh-TW`），無需額外錄音權限或第三方語音模型套件
 * - 若裝置未安裝系統語音辨識服務，安全攔截異常並透過 Toast 提示使用者
 */
object VoiceInputHelper {

    const val DEFAULT_LANGUAGE_TAG = "zh-TW"

    /**
     * 建立語音辨識系統 Intent
     */
    fun createSpeechIntent(
        prompt: String = "請開始說話（繁體中文）...",
        languageTag: String = DEFAULT_LANGUAGE_TAG
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }
    }

    /**
     * 安全啟動語音辨識；若裝置不支援或未安裝語音服務則提示使用者而不閃退
     */
    fun launchSpeechRecognizer(
        context: Context,
        launcher: ActivityResultLauncher<Intent>,
        prompt: String = "請開始說話（繁體中文）..."
    ) {
        try {
            launcher.launch(createSpeechIntent(prompt = prompt))
        } catch (_: ActivityNotFoundException) {
            showFeedback(context, "此裝置尚未安裝或啟用系統語音辨識服務")
        } catch (e: Exception) {
            showFeedback(context, "無法啟動語音輸入: ${e.localizedMessage ?: "發生錯誤"}")
        }
    }

    /**
     * 從 [ActivityResult] 擷取最精準之非空白辨識文字
     */
    fun extractTranscript(result: ActivityResult): String? {
        if (result.resultCode != Activity.RESULT_OK) return null
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        return matches?.firstOrNull { it.isNotBlank() }?.trim()
    }
}
