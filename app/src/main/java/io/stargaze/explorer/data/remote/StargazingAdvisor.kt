package io.stargaze.explorer.data.remote

/** Fixed rules for when a night is worth a reminder. */
object StargazingAdvisor {

    /** Cloud cover (%) at or below which a night counts as worth a reminder. */
    const val GOOD_NIGHT_MAX_CLOUD_COVER = 30.0

    /**
     * Title and body of the nightly reminder, or null when the sky is too cloudy
     * (or unknown) to be worth a notification.
     */
    fun goodNightMessage(locationName: String, cloudCover: Double?, temperature: Double?): Pair<String, String>? {
        if (cloudCover == null || cloudCover > GOOD_NIGHT_MAX_CLOUD_COVER) return null
        val temperatureText = temperature?.let { ", 기온 ${it}°C" }.orEmpty()
        return "오늘 밤은 별 보기 좋아요" to
            "$locationName 구름 ${cloudCover.toInt()}%$temperatureText (Open-Meteo 예보)"
    }

    /** A reminder that was delayed until morning or daytime is no longer useful. */
    fun isNightReminderHour(hourOfDay: Int): Boolean = hourOfDay >= 17 || hourOfDay < 3

    /** How a share of cloud reads in words. */
    /** Steps follow the national forecast: up to five tenths counts as fair, nine tenths and more as overcast. */
    fun cloudWords(cloudCover: Double): String = when {
        cloudCover < 20 -> "맑아요"
        cloudCover < 55 -> "구름이 조금 있어요"
        cloudCover < 85 -> "구름이 많아요"
        else -> "흐려요"
    }
}
