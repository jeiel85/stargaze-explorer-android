package io.stargaze.explorer.data.model

/**
 * Places to observe from. Ids 1 to 4 existed before 2.0 and keep their reviews.
 * Addresses and heights were checked against public tourism pages in January 2027. Coordinates are
 * good to a few hundred metres, enough for the sky; maps are opened by address.
 */
object PlaceCatalog {
    val ALL = listOf(
        place(1, "강릉 안반데기", "강원특별자치도 강릉시 왕산면 안반데기길 428", "해발 1,100m", 37.6227, 128.7393,
            "고랭지 배추밭이 펼쳐진 고원 마을이에요. 사방이 트여 있어서 남쪽 지평선 가까이까지 보여요.",
            "주민이 사는 마을이에요. 밤에는 상향등을 끄고 밭에 들어가지 마세요."),
        place(2, "화악터널 쌈지공원", "경기도 가평군 북면 화악리 산228-1", "", 37.9976, 127.5263,
            "화악산을 넘는 터널 앞 쉼터예요. 수도권에서 차로 갈 수 있는 높은 곳이라 은하수를 보러 많이 찾아요.",
            "주차 자리가 적어요. 도로 옆이니 붉은 손전등을 켜고 다니세요."),
        place(3, "양평 벗고개터널", "경기도 양평군 양동면 금왕리 187", "", 37.5032, 127.7312,
            "서울에서 가까운 편이고 산이 마을 불빛을 가려 줘요. 터널을 액자 삼아 은하수를 찍는 곳으로 알려졌어요.",
            "차가 지나는 길이에요. 터널 안과 차로에 삼각대를 세우지 마세요."),
        place(4, "함백산 만항재", "강원특별자치도 정선군 고한읍 함백산로 865", "해발 1,330m", 37.1486, 128.8990,
            "정선, 태백, 영월이 만나는 고개예요. 차로 오를 수 있어요.",
            "여름에도 밤에는 쌀쌀하고 안개가 자주 껴요. 겨울에는 길이 얼어요."),
        place(5, "영월 별마로천문대", "강원특별자치도 영월군 영월읍 천문대길 397", "해발 799.8m", 37.1984, 128.4868,
            "봉래산 꼭대기에 있는 시민 천문대예요. 큰 망원경으로 행성과 성단을 볼 수 있어요.",
            "망원경 관측은 예약하고 가세요."),
        place(6, "화천 조경철천문대", "강원특별자치도 화천군 사내면 천문대길 431", "해발 1,010m", 38.1185, 127.4338,
            "광덕산 정상 가까이에 있는 시민 천문대예요. 천문대 앞마당에서도 하늘이 넓게 보여요.",
            "관측 프로그램은 예약하고 가세요. 겨울에는 길이 미끄러워요."),
        place(7, "영양 반딧불이천문대", "경상북도 영양군 수비면 반딧불이로 129", "", 36.8305, 129.2696,
            "국제밤하늘보호공원으로 지정된 골짜기에 있어요. 둘레에 불빛이 거의 없어요.",
            "보호공원 안에서는 손전등을 아래로 비추세요."),
        place(8, "서귀포천문과학문화관", "제주특별자치도 서귀포시 1100로 506-1", "", 33.2888, 126.4604,
            "한라산 남쪽 기슭이라 남쪽 하늘이 낮은 곳까지 보여요. 겨울이면 노인성 카노푸스가 우리나라에서 가장 높이 떠요.",
            "관측 프로그램은 예약하고 가세요."),
    )

    private fun place(id: Int, name: String, address: String, altitude: String, latitude: Double, longitude: Double, about: String, tip: String) =
        StargazingPlace(id, name, address, about, lightPollution = "", altitude = altitude, tip = tip, latitude = latitude, longitude = longitude)
}

/** Places to set the sky by when the location permission is not given. */
data class City(val name: String, val latitude: Double, val longitude: Double) {
    companion object {
        val ALL = listOf(
            City("서울", 37.57, 126.98), City("인천", 37.46, 126.71), City("수원", 37.26, 127.03), City("춘천", 37.88, 127.73),
            City("강릉", 37.75, 128.88), City("원주", 37.34, 127.92), City("청주", 36.64, 127.49), City("세종", 36.48, 127.29),
            City("대전", 36.35, 127.38), City("전주", 35.82, 127.15), City("광주", 35.16, 126.85), City("목포", 34.81, 126.39),
            City("여수", 34.76, 127.66), City("안동", 36.57, 128.73), City("대구", 35.87, 128.60), City("포항", 36.02, 129.34),
            City("울산", 35.54, 129.31), City("부산", 35.18, 129.08), City("창원", 35.23, 128.68), City("제주", 33.50, 126.53),
        )
    }
}
