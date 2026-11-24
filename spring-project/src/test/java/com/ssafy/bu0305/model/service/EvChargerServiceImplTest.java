package com.ssafy.bu0305.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.config.EnjoyTripProperties;
import com.ssafy.bu0305.external.EvChargerClient;
import com.ssafy.bu0305.model.dto.EvChargerResponse;
import com.ssafy.bu0305.model.dto.EvStation;
import com.ssafy.bu0305.model.dto.RawCharger;

/** 네트워크 없이 샘플 JSON(classpath:sample/ev-sample.json)으로 묶기·상태 계산을 검증 */
class EvChargerServiceImplTest {

    private final EvChargerClient client = new EvChargerClient(null);
    private final List<RawCharger> sample = client.loadSample();

    @Test
    void 샘플_JSON을_읽어_충전기_수만큼_행을_만든다() {
        assertEquals(61, sample.size());
        assertEquals("SAMPLE001", sample.get(0).statId());
    }

    @Test
    void 반경_안의_충전소만_거리순으로_충전기를_묶어_돌려준다() {
        // 강릉 안목(37.7726, 128.9473) 기준 3km : 안목 + 경포(약 5km 이상이면 제외)
        List<EvStation> list = EvChargerServiceImpl.group(sample, 37.7726, 128.9473, 3);

        assertEquals(1, list.size());
        EvStation s = list.get(0);
        assertEquals("강릉 안목 공영주차장", s.statNm());
        assertEquals(4, s.total());
        assertEquals(3, s.available());   // 상태 2(충전대기) 3대
        assertEquals(1, s.charging());    // 상태 3(충전중) 1대
        assertEquals("ok", s.state());
        assertTrue(s.fast());
    }

    @Test
    void 모두_점검중이고_완속뿐이면_off_이고_급속이_아니다() {
        List<EvStation> list = EvChargerServiceImpl.group(sample, 37.7960, 128.9040, 1);

        assertEquals(1, list.size());
        EvStation s = list.get(0);
        assertEquals(2, s.broken());
        assertEquals("off", s.state());
        assertFalse(s.fast());
    }

    @Test
    void 서비스는_키가_없으면_mock_표시와_함께_샘플을_돌려준다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", false), new EnjoyTripProperties.Upload("./uploads"));
        EvChargerServiceImpl service = new EvChargerServiceImpl(client, props, null);

        EvChargerResponse res = service.stations(37.5775, 126.9769, 5);

        assertTrue(res.mock());
        assertFalse(res.stations().isEmpty());
        assertEquals("경복궁 주변 공영주차장", res.stations().get(0).statNm());
    }

    @Test
    void 반경은_1에서_20_사이로_보정된다() {
        EnjoyTripProperties props = new EnjoyTripProperties(
                new EnjoyTripProperties.Api("", "", true), new EnjoyTripProperties.Upload("./uploads"));
        EvChargerServiceImpl service = new EvChargerServiceImpl(client, props, null);

        // 서울 시내 3곳이 20km 안, 반경 999 를 줘도 20km 로 보정 (부산 등 멀리 있는 충전소는 제외)
        List<EvStation> near = service.stations(37.5665, 126.9780, 999).stations();
        assertTrue(near.stream().allMatch(s -> s.distanceKm() <= 20));
        assertTrue(near.size() >= 3);
    }
}
