package dev.drewett.vista.data.system

enum class AppearanceColor { FOCUS, GRADIENT_START, GRADIENT_END }

data class AppearanceSettings(
    val focus:String="#A7C8FF",
    val gradientStart:String="#14232F",
    val gradientEnd:String="#092329",
    val customGradient:Boolean=false,
    /** Scales the whole interface (layout and text). 1.0 = the original design size. */
    val interfaceScale:Float=1f,
    /** Scales text only, on top of [interfaceScale]. */
    val textScale:Float=1f,
)

object AppearanceSizes {
    val interfaceScales=listOf(0.8f,0.9f,1f,1.1f)
    val textScales=listOf(0.85f,1f,1.15f)
    fun clamp(value:Float,options:List<Float>)=options.minBy { kotlin.math.abs(it-value) }
    fun label(value:Float)="${(value*100).toInt()}%"
}

object AppearanceColors {
    fun normalize(raw:String):String? {
        val value=raw.trim().removePrefix("#")
        return value.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }?.uppercase(java.util.Locale.ROOT)?.let { "#$it" }
    }
    fun argb(value:String):Long = 0xFF000000L or requireNotNull(normalize(value)).drop(1).toLong(16)
}
