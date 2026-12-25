package io.stargaze.explorer.data.remote

/**
 * Rule-based observing advice built on the device from the current cloud cover, temperature
 * and season. It is a fixed set of templates, not a language model, and the text says so.
 */
object StargazingAdvisor {

    /** Cloud cover (%) at or below which a night counts as worth a reminder. */
    const val GOOD_NIGHT_MAX_CLOUD_COVER = 30.0

    /**
     * @param month 1-12
     * @param temperature °C, or null when the weather could not be fetched
     * @param cloudCover %, or null when the weather could not be fetched
     * @param eventLines already formatted lines about upcoming sky events, may be empty
     */
    fun buildOfflineRecommendation(
        locationName: String,
        temperature: Double?,
        cloudCover: Double?,
        month: Int,
        eventLines: List<String> = emptyList(),
    ): String {
        val season = when (month) {
            in 3..5 -> "봄"
            in 6..8 -> "여름"
            in 9..11 -> "가을"
            else -> "겨울"
        }

        val score = when {
            cloudCover == null -> "알 수 없음 (날씨 정보를 불러오지 못했습니다. 하늘을 직접 확인해 주세요)"
            cloudCover < 10 -> "S+ (구름이 거의 없습니다)"
            cloudCover < 20 -> "S (구름이 적습니다)"
            cloudCover < 40 -> "A (대체로 맑습니다)"
            cloudCover < 60 -> "B (구름이 절반쯤 덮여 밝은 별 위주로 보입니다)"
            cloudCover < 80 -> "C (구름이 많아 구름 사이로만 보입니다)"
            else -> "D (하늘이 대부분 구름에 덮여 관측이 어렵습니다)"
        }

        val (constellations, howToFind) = when (season) {
            "봄" -> "목동자리 · 처녀자리" to
                "북두칠성 손잡이의 곡선을 그대로 이어 가면 주황빛 아크투루스, 이어서 흰빛 스피카가 나옵니다(봄의 대곡선)."
            "여름" -> "거문고자리 · 백조자리" to
                "머리 위 높이 뜬 밝은 별 직녀성(베가)을 먼저 찾고, 그 옆 은하수 위에 십자 모양으로 놓인 백조자리의 데네브를 찾아보세요."
            "가을" -> "페가수스자리 · 안드로메다자리" to
                "머리 위의 큰 사각형(페가수스)을 먼저 찾고, 한 꼭짓점에서 북동쪽으로 뻗은 별줄기 옆에서 안드로메다은하(M31)를 찾아보세요."
            else -> "오리온자리 · 황소자리" to
                "남쪽 하늘에 나란한 세 별(삼태성)이 오리온의 허리입니다. 그 오른쪽 위로 주황빛 알데바란과 플레이아데스성단이 이어집니다."
        }

        val clothing = when {
            temperature == null -> "기온을 알 수 없습니다. 밤에는 기온이 크게 떨어지니 겉옷을 넉넉히 챙겨 주세요."
            temperature < 0 -> "현재 ${temperature}°C로 영하입니다. 두꺼운 외투와 장갑, 핫팩을 챙겨 주세요."
            temperature < 8 -> "현재 ${temperature}°C로 춥습니다. 방풍 외투와 담요를 챙겨 주세요."
            temperature < 15 -> "현재 ${temperature}°C로 쌀쌀합니다. 가만히 서 있으면 금방 식으니 겉옷을 한 겹 더 입어 주세요."
            temperature < 22 -> "현재 ${temperature}°C입니다. 얇은 겉옷 한 벌이면 충분합니다."
            else -> "현재 ${temperature}°C로 따뜻합니다. 풀숲에서는 모기 기피제를 챙겨 주세요."
        }

        val lines = mutableListOf(
            "[$locationName] 오늘 밤 관측 안내 (규칙 기반 자동 안내)",
            "- 관측 등급: $score",
            "- 이달 ($season) 추천 별자리: $constellations",
            "- 찾는 법: $howToFind",
            "- 옷차림: $clothing",
        )
        eventLines.forEach { lines += "- 가까운 유성우: $it" }
        lines += "※ 등급은 구름량만으로 매긴 것이며 달빛·습도·광공해는 반영하지 않습니다."
        return lines.joinToString("\n")
    }

    /**
     * Title and body of the nightly reminder, or null when the sky is too cloudy
     * (or unknown) to be worth a notification.
     */
    fun goodNightMessage(locationName: String, cloudCover: Double?, temperature: Double?): Pair<String, String>? {
        if (cloudCover == null || cloudCover > GOOD_NIGHT_MAX_CLOUD_COVER) return null
        val temperatureText = temperature?.let { ", 기온 ${it}°C" }.orEmpty()
        return "오늘 밤은 별 보기 좋습니다" to
            "$locationName 구름 ${cloudCover.toInt()}%$temperatureText (Open-Meteo 기준)"
    }

    /** A reminder that was delayed until morning or daytime is no longer useful. */
    fun isNightReminderHour(hourOfDay: Int): Boolean = hourOfDay >= 17 || hourOfDay < 3
}
