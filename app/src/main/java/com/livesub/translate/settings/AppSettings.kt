package com.livesub.translate.settings

import com.livesub.translate.translate.BaiduTranslator
import com.livesub.translate.translate.OpenAiCompatTranslator
import com.livesub.translate.translate.QwenMtTranslator
import com.livesub.translate.translate.Translator

enum class Engine(val key: String) {
    BAIDU("baidu"), QWEN("qwen"), DEEPSEEK("deepseek"), CUSTOM("custom");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: BAIDU
    }
}

/**
 * Target languages and how each engine names them.
 * @property llmName used in prompts for Qwen-MT and chat models.
 */
enum class TargetLang(val key: String, val baiduCode: String, val llmName: String, val nativeName: String) {
    ZH_HANS("zh", "zh", "Simplified Chinese", "简体中文"),
    ZH_HANT("zh-Hant", "cht", "Traditional Chinese", "繁體中文"),
    EN("en", "en", "English", "English"),
    JA("ja", "jp", "Japanese", "日本語"),
    KO("ko", "kor", "Korean", "한국어"),
    ES("es", "spa", "Spanish", "Español"),
    FR("fr", "fra", "French", "Français"),
    DE("de", "de", "German", "Deutsch");

    /** How translated sentences are glued into one line: no spaces in Chinese/Japanese. */
    val sentenceJoiner get() = if (this == ZH_HANS || this == ZH_HANT || this == JA) "" else " "

    /** Qwen-MT expects plain "Chinese" for Simplified. */
    val qwenName get() = if (this == ZH_HANS) "Chinese" else llmName

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: ZH_HANS
    }
}

enum class SubtitleColor(val key: String, val argb: Int) {
    WHITE("white", 0xFFFFFFFF.toInt()),
    AMBER("amber", 0xFFFFE066.toInt()),
    CYAN("cyan", 0xFF80F0FF.toInt()),
    MINT("mint", 0xFF98F5B1.toInt()),
    ROSE("rose", 0xFFFFC2D4.toInt());

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: WHITE
    }
}

enum class SubtitleAlign(val key: String) {
    CENTER("center"), START("start");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: CENTER
    }
}

data class CustomPreset(
    val name: String,
    val baseUrl: String,
    val model: String,
)

enum class ThemeMode(val key: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""), ZH("zh"), EN("en");

    companion object {
        fun of(tag: String?) = entries.firstOrNull { it.tag == tag } ?: SYSTEM
    }
}

data class AppSettings(
    val engine: Engine = Engine.BAIDU,
    val target: TargetLang = TargetLang.ZH_HANS,

    val baiduAppId: String = "",
    val baiduKey: String = "",
    val qwenKey: String = "",
    val qwenModel: String = QwenMtTranslator.DEFAULT_MODEL,
    val qwenIntl: Boolean = false,
    val deepseekKey: String = "",
    val deepseekModel: String = OpenAiCompatTranslator.DEEPSEEK_MODEL,
    val customBaseUrl: String = "",
    val customKey: String = "",
    val customModel: String = "",
    /** Optional glossary or tone hint forwarded to Qwen-MT and LLM engines. */
    val customPrompt: String = "",

    /** Overlay height, in subtitle lines; older lines scroll off the top. */
    val displayCount: Int = 4,
    val fontSp: Float = 14f,
    val bgAlpha: Int = 160,
    val showSource: Boolean = true,
    val subtitleColor: SubtitleColor = SubtitleColor.WHITE,
    val boldTranslation: Boolean = false,
    val subtitleAlign: SubtitleAlign = SubtitleAlign.CENTER,
    /** Touches pass through the overlay to the app underneath (can't be dragged). */
    val overlayLocked: Boolean = false,
    /** Start translating as soon as Live Caption shows up. */
    val autoStart: Boolean = false,
    /**
     * Overlay position in portrait: centre offset from the screen centre as a
     * fraction of screen width, and top edge as a fraction of screen height.
     * NaN = default. Landscape has its own pair, like the width.
     */
    val overlayX: Float = Float.NaN,
    val overlayY: Float = Float.NaN,
    val overlayXLandscape: Float = Float.NaN,
    val overlayYLandscape: Float = Float.NaN,
    /**
     * Overlay width as a fraction of the screen width, kept separately per
     * orientation. NaN = automatic: the box hugs the text. Once set, the box
     * has a fixed size (this width × [displayCount] lines), like Live Caption's.
     */
    val overlayWidthPortrait: Float = Float.NaN,
    val overlayWidthLandscape: Float = Float.NaN,

    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
) {
    val hasCredentials: Boolean
        get() = hasCredentialsFor(engine)

    fun hasCredentialsFor(e: Engine): Boolean = when (e) {
        Engine.BAIDU -> baiduAppId.isNotBlank() && baiduKey.isNotBlank()
        Engine.QWEN -> qwenKey.isNotBlank()
        Engine.DEEPSEEK -> deepseekKey.isNotBlank()
        // Local OpenAI-compatible servers (Ollama, LM Studio, llama.cpp) often need no API key.
        Engine.CUSTOM -> customBaseUrl.isNotBlank() && customModel.isNotBlank()
    }

    /** Everything a translator depends on; a change here means rebuilding it. */
    fun translatorConfig(): List<Any> = when (engine) {
        Engine.BAIDU -> listOf(engine, target, baiduAppId, baiduKey)
        Engine.QWEN -> listOf(engine, target, qwenKey, qwenModel, qwenIntl, customPrompt)
        Engine.DEEPSEEK -> listOf(engine, target, deepseekKey, deepseekModel, customPrompt)
        Engine.CUSTOM -> listOf(engine, target, customBaseUrl, customKey, customModel, customPrompt)
    }

    fun createTranslator(): Translator = when (engine) {
        Engine.BAIDU -> BaiduTranslator(baiduAppId.trim(), baiduKey.trim(), target.baiduCode)
        Engine.QWEN -> QwenMtTranslator(qwenKey.trim(), qwenModel.trim(), target.qwenName, qwenIntl, customPrompt)
        Engine.DEEPSEEK -> OpenAiCompatTranslator(
            OpenAiCompatTranslator.DEEPSEEK_BASE,
            deepseekKey.trim(),
            deepseekModel.trim().ifBlank { OpenAiCompatTranslator.DEEPSEEK_MODEL },
            target.llmName,
            requireKey = true,
            customPrompt = customPrompt,
        )
        Engine.CUSTOM -> OpenAiCompatTranslator(
            customBaseUrl,
            customKey.trim(),
            customModel.trim(),
            target.llmName,
            requireKey = false,
            customPrompt = customPrompt,
        )
    }

    fun overlayWidth(landscape: Boolean) = if (landscape) overlayWidthLandscape else overlayWidthPortrait

    fun overlayPosition(landscape: Boolean) =
        if (landscape) overlayXLandscape to overlayYLandscape else overlayX to overlayY

    fun withOverlayPosition(landscape: Boolean, fx: Float, fy: Float) =
        if (landscape) copy(overlayXLandscape = fx, overlayYLandscape = fy) else copy(overlayX = fx, overlayY = fy)

    /** Default size and position in both orientations. */
    fun withDefaultOverlayFrame() = copy(
        overlayX = Float.NaN,
        overlayY = Float.NaN,
        overlayXLandscape = Float.NaN,
        overlayYLandscape = Float.NaN,
        overlayWidthPortrait = Float.NaN,
        overlayWidthLandscape = Float.NaN,
        displayCount = AppSettings().displayCount,
    )

    fun withOverlayWidth(landscape: Boolean, fraction: Float) =
        if (landscape) copy(overlayWidthLandscape = fraction) else copy(overlayWidthPortrait = fraction)

    companion object {
        const val MIN_FONT = 12f
        const val MAX_FONT = 32f
        val DISPLAY_RANGE = 1..8
        const val MIN_WIDTH = 0.2f
        const val MAX_WIDTH = 1f

        val CUSTOM_PRESETS = listOf(
            CustomPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
            CustomPreset("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
            CustomPreset("Ollama", "http://192.168.1.100:11434/v1", "qwen2.5:7b"),
            CustomPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
        )
    }
}
