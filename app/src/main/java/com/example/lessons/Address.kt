package com.example.lessons

// يحلل العنوان المكتوب ويحدد أدق مستوى متوفر: المنطقة ← القطعة ← الشارع
class Addr(val area: String, val block: String, val street: String, val house: String) {
    val level: String
        get() = when {
            street.isNotEmpty() -> "الشارع"
            block.isNotEmpty() -> "القطعة"
            area.isNotEmpty() -> "المنطقة"
            else -> ""
        }

    // نص البحث على خرائط جوجل: من الأدق للأعم
    fun query(): String {
        val p = mutableListOf<String>()
        if (street.isNotEmpty()) p.add("شارع $street")
        if (block.isNotEmpty()) p.add("قطعة $block")
        if (area.isNotEmpty()) p.add(area)
        p.add(AddrParser.COUNTRY)
        return p.joinToString("، ")
    }

    fun summary(): String = listOfNotNull(
        area.takeIf { it.isNotEmpty() }?.let { "المنطقة: $it" },
        block.takeIf { it.isNotEmpty() }?.let { "قطعة $it" },
        street.takeIf { it.isNotEmpty() }?.let { "شارع $it" }
    ).joinToString(" · ")
}

object AddrParser {
    const val COUNTRY = "الكويت"   // يُضاف لنص البحث لتحسين الدقة

    private val OPT = RegexOption.IGNORE_CASE
    private val BLOCK = Regex("""(?<!\p{L})(?:قطعة|قطعه|block|blk|ق)\s*\.?\s*:?\s*(\d+)""", OPT)
    private val HOUSE = Regex("""(?<!\p{L})(?:منزل|بيت|house|م)\s*\.?\s*:?\s*(?:رقم\s*)?(\d+)""", OPT)
    private val STREET_NUM = Regex("""(?<!\p{L})(?:شارع|street|st|ش)\s*\.?\s*:?\s*(?:رقم\s*)?(\d+)""", OPT)
    private val STREET_NAME = Regex("""(?<!\p{L})(?:شارع|street)\s*\.?\s*:?\s*([^\d،,\n]+)""", OPT)

    private fun norm(s: String) = buildString {
        for (ch in s) append(when (ch) {
            in '٠'..'٩' -> '0' + (ch - '٠')
            in '۰'..'۹' -> '0' + (ch - '۰')
            else -> ch
        })
    }

    // أمثلة: "السالمية" ← منطقة | "السالمية ق4" ← قطعة | "السالمية قطعة 4 شارع 10 منزل 5" ← شارع
    fun parse(raw: String): Addr {
        var t = norm(raw)
        fun take(r: Regex): String {
            val m = r.find(t) ?: return ""
            t = t.removeRange(m.range)
            return m.groupValues[1].trim()
        }
        val block = take(BLOCK)
        val house = take(HOUSE)
        var street = take(STREET_NUM)
        if (street.isEmpty()) street = take(STREET_NAME)
        val area = t.replace(Regex("""[،,\-:.]+"""), " ").replace(Regex("""\s+"""), " ").trim()
        return Addr(area, block, street, house)
    }
}
