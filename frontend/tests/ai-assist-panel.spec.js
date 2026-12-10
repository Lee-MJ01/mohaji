import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';

vi.mock('@/api/ai', () => ({
  aiApi: { recommend: vi.fn() },
}));

import { aiApi } from '@/api/ai';
import AiAssistPanel from '@/components/ai/AiAssistPanel.vue';

const samplePick = {
  attractionNo: 58727,
  name: '부산 감천문화마을',
  contentType: '관광지',
  reason: '골목 풍경과 야경이 잘 어울려요.',
  image: 'https://example.com/gamcheon.jpg',
  lat: 35.097,
  lng: 129.01,
  addr: '부산 사하구 감내2로 203',
  contentTypeId: 12,
  areaCode: 6,
  siGunGuCode: 10,
  sidoName: '부산광역시',
  gugunName: '사하구',
};

describe('AiAssistPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('서랍 열기 → 칩 클릭 시 요청 본문을 보내고 결과를 렌더한 뒤 action을 내보낸다', async () => {
    aiApi.recommend.mockResolvedValue({
      message: '분위기 좋은 곳을 골라 봤어요 ✨',
      items: [samplePick],
      ai: true,
    });
    const wrapper = mount(AiAssistPanel, {
      props: {
        page: 'editor',
        title: 'AI 장소 추천',
        actionLabel: '＋ 담기',
        chips: ['2일차 점심 먹을 곳', '근처 카페'],
        context: {
          sidoCode: 6,
          gugunCode: 10,
          near: { lat: 35.1, lng: 129.01 },
          excludeNos: [100],
          contextNote: '부산 1박 2일',
        },
      },
    });

    await wrapper.get('.ai-assist-fab').trigger('click');
    const drawer = wrapper.get('[role="dialog"]');
    expect(drawer.attributes('aria-modal')).toBe('false');
    expect(drawer.attributes('aria-label')).toBe('AI 장소 추천');

    await wrapper.findAll('.ai-chip')[0].trigger('click');
    await flushPromises();

    expect(aiApi.recommend).toHaveBeenCalledTimes(1);
    const [body, opts] = aiApi.recommend.mock.calls[0];
    expect(body).toMatchObject({
      query: '2일차 점심 먹을 곳',
      page: 'editor',
      sidoCode: 6,
      gugunCode: 10,
      nearLat: 35.1,
      nearLng: 129.01,
      excludeNos: [100],
      contextNote: '부산 1박 2일',
      limit: 6,
    });
    expect(opts.signal).toBeInstanceOf(AbortSignal);
    expect(wrapper.text()).toContain('부산 감천문화마을');
    expect(wrapper.text()).toContain('골목 풍경과 야경이 잘 어울려요.');
    const img = wrapper.get('.ai-card img');
    expect(img.attributes('width')).toBe('64');
    expect(img.attributes('height')).toBe('64');
    expect(wrapper.get('.ai-card-detail').attributes('href')).toBe('/attractions/58727');

    // 같은 칩 연타는 중복 호출하지 않는다
    await wrapper.findAll('.ai-chip')[0].trigger('click');
    await flushPromises();
    expect(aiApi.recommend).toHaveBeenCalledTimes(1);

    await wrapper.get('.ai-card-actions button').trigger('click');
    expect(wrapper.emitted('action')?.[0]).toEqual([samplePick]);
    expect(wrapper.emitted('results')?.[0]?.[0]).toEqual([samplePick]);
  });

  it('ai:false이면 규칙 대체 안내 문구를 보여 주고, 이미 담은 곳은 담았어요 ✓ 로 표시한다', async () => {
    aiApi.recommend.mockResolvedValue({
      message: '지금은 AI 대신 조건에 맞는 곳을 골랐어요.',
      items: [samplePick],
      ai: false,
    });
    const wrapper = mount(AiAssistPanel, {
      props: {
        page: 'editor',
        inline: true,
        chips: ['야경 명소'],
        addedNos: [58727],
      },
    });

    await wrapper.get('.ai-chip').trigger('click');
    await flushPromises();

    expect(wrapper.get('.ai-assist-fallback').text()).toContain('AI 대신 조건에 맞는 곳을 골랐어요.');
    const actionBtn = wrapper.get('.ai-card-actions button');
    expect(actionBtn.text()).toBe('담았어요 ✓');
    expect(actionBtn.attributes('disabled')).toBeDefined();
  });

  it('결과 0개와 Esc 닫기를 처리한다', async () => {
    aiApi.recommend.mockResolvedValue({ message: '', items: [], ai: true });
    const wrapper = mount(AiAssistPanel, {
      props: { page: 'editor', chips: ['비 오는 날 실내'] },
    });

    await wrapper.get('.ai-assist-fab').trigger('click');
    await wrapper.get('.ai-chip').trigger('click');
    await flushPromises();

    expect(wrapper.text()).toContain('조건에 맞는 곳을 못 찾았어요. 지역을 넓혀 보거나 다르게 물어봐 주세요.');
    await wrapper.get('[role="dialog"]').trigger('keydown.escape');
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false);
    expect(wrapper.emitted('close')).toHaveLength(1);
  });
  it('인라인은 챗봇처럼 첫 인사 → 내 말풍선 → 입력 중 점 → 봇 답 말풍선 순서로 보여 준다', async () => {
    let resolve;
    aiApi.recommend.mockReturnValue(new Promise((r) => { resolve = r; }));
    const wrapper = mount(AiAssistPanel, {
      props: { page: 'attractions', inline: true, hideResults: true, chips: ['야경 명소'], title: '여행 이야기' },
    });
    expect(wrapper.text()).toContain('어떤 여행을 하고 싶어요?');
    expect(wrapper.text()).toContain('이렇게 물어봐도 돼요');
    expect(wrapper.get('.aic-send').attributes('disabled')).toBeDefined();

    await wrapper.get('.aic-input').setValue('바다 보이는 카페');
    await wrapper.get('.aic-form').trigger('submit');
    await flushPromises();

    expect(wrapper.get('.aic-row.user .aic-bubble').text()).toBe('바다 보이는 카페');
    expect(wrapper.find('.aic-bubble.typing').exists()).toBe(true);
    expect(wrapper.get('.aic-input').element.value).toBe('');

    resolve({ message: '', ai: true, items: [samplePick, { ...samplePick, attractionNo: 2 }] });
    await flushPromises();

    expect(wrapper.find('.aic-bubble.typing').exists()).toBe(false);
    const bots = wrapper.findAll('.aic-row.bot .aic-bubble');
    expect(bots.at(-1).text()).toBe("말씀하신 '바다 보이는 카페'에 맞는 곳 2곳을 찾았어요. 지도와 목록에 보여 드릴게요!");
    expect(wrapper.emitted('results')).toHaveLength(1);

    // 새로 묻기 → 대화가 비워진다
    await wrapper.get('.aic-new').trigger('click');
    expect(wrapper.find('.aic-row.user').exists()).toBe(false);
  });

  it('인라인 대화창은 오류와 결과 없음도 봇 말풍선으로 알려 주고 최근 4턴만 남긴다', async () => {
    aiApi.recommend.mockRejectedValueOnce(new Error('잠시 후 다시 시도해 주세요.'));
    const wrapper = mount(AiAssistPanel, { props: { page: 'attractions', inline: true, hideResults: true } });
    await wrapper.get('.aic-input').setValue('질문 0');
    await wrapper.get('.aic-form').trigger('submit');
    await flushPromises();
    expect(wrapper.findAll('.aic-row.bot .aic-bubble').at(-1).text()).toBe('앗, 잠시 후 다시 시도해 주세요.');

    aiApi.recommend.mockResolvedValue({ message: '', items: [], ai: true });
    for (let i = 1; i <= 5; i += 1) {
      await wrapper.get('.aic-input').setValue(`질문 ${i}`);
      await wrapper.get('.aic-form').trigger('submit');
      await flushPromises();
    }
    expect(wrapper.findAll('.aic-row.user')).toHaveLength(4);
    expect(wrapper.text()).not.toContain('질문 0');
    expect(wrapper.findAll('.aic-row.bot .aic-bubble').at(-1).text()).toContain('못 찾았어요');
  });
});
