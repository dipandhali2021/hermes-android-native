package com.dipandhali.hermesnative.data.settings

object PinnedPanelsCodec {
    fun decode(raw: String?): List<String> =
        raw.orEmpty()
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()

    fun encode(names: List<String>): String =
        names.map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .joinToString(",")
}
