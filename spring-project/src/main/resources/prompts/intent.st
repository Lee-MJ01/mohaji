다음 여행 도우미 질문을 분석해 항목을 채워라. 질문에 없는 내용을 추측하지 않는다.

질문: {question}

항목 설명
- region : 질문에 나온 시도 이름(예: 부산, 강원). 없으면 빈 값
- keyword : 장소 이름 키워드(예: 해운대). 없으면 빈 값
- contentType : 관광지, 문화시설, 축제공연행사, 여행코스, 레포츠, 숙박, 쇼핑, 음식점 중 하나 또는 빈 값
- useMyRegion : "내 관심 지역", "우리 동네"처럼 회원의 관심 지역을 뜻하면 true
- wantAttractions, wantWeather, wantChargers, wantNearby, wantNews, wantMyPlans : 관광지, 날씨, 전기차 충전소, 주변 장소, 여행 뉴스, 내 여행 계획 정보가 필요하면 true
- 관광, 날씨, 충전소, 뉴스, 내 계획과 관계없는 질문이면 모든 불리언 항목을 false 로 둔다
