import { describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import MascotDog from '@/components/common/MascotDog.vue';

describe('MascotDog', () => {
  it('기본값은 wave 포즈, 96px, animated=true, 장식용 aria-hidden이다', () => {
    const w = mount(MascotDog);
    const svg = w.get('svg.mascot-dog');

    expect(svg.attributes('data-pose')).toBe('wave');
    expect(svg.classes()).toContain('pose-wave');
    expect(svg.classes()).toContain('is-animated');
    expect(svg.attributes('viewBox')).toBe('0 0 160 160');
    expect(svg.attributes('width')).toBe('96');
    expect(svg.attributes('height')).toBe('96');
    expect(svg.attributes('aria-hidden')).toBe('true');
    expect(svg.attributes('role')).toBeUndefined();
    expect(svg.attributes('aria-label')).toBeUndefined();
  });

  it.each([
    ['wave', '.dog-wave-paw', '0 0 160 160', '96'],
    ['peek', '.dog-peek-paws', '0 0 160 112', '67.2'],
    ['sit', '.dog-prop-carrier', '0 0 160 160', '96'],
    ['lost', '.dog-prop-map', '0 0 160 160', '96'],
    ['think', '.dog-thought-bubble', '0 0 160 160', '96'],
  ])('%s 포즈별 전용 요소와 공용 귀·스카프를 렌더링한다', (pose, selector, expectedViewBox, expectedHeight) => {
    const w = mount(MascotDog, { props: { pose } });
    const svg = w.get('svg.mascot-dog');

    expect(svg.attributes('data-pose')).toBe(pose);
    expect(svg.classes()).toContain(`pose-${pose}`);
    expect(svg.attributes('viewBox')).toBe(expectedViewBox);
    expect(svg.attributes('height')).toBe(expectedHeight);
    expect(w.find(selector).exists()).toBe(true);
    expect(w.find('.dog-ear').exists()).toBe(true);
    expect(w.find('.dog-scarf').exists()).toBe(true);
    if (pose === 'think') {
      expect(w.findAll('.dog-dot')).toHaveLength(3);
    }
    if (pose === 'lost') {
      expect(w.find('.dog-lost-mark').exists()).toBe(true);
    }
  });

  it('label이 있으면 role="img"와 aria-label을 제공하고 aria-hidden을 제거한다', () => {
    const w = mount(MascotDog, {
      props: { pose: 'sit', label: '  캐리어 옆에 앉은 마스코트 강아지  ' },
    });
    const svg = w.get('svg.mascot-dog');

    expect(svg.attributes('role')).toBe('img');
    expect(svg.attributes('aria-label')).toBe('캐리어 옆에 앉은 마스코트 강아지');
    expect(svg.attributes('aria-hidden')).toBeUndefined();
  });

  it('label이 비어 있거나 공백뿐이면 장식용 aria-hidden="true"로 처리한다', () => {
    const w = mount(MascotDog, { props: { label: '   ' } });
    const svg = w.get('svg.mascot-dog');

    expect(svg.attributes('aria-hidden')).toBe('true');
    expect(svg.attributes('role')).toBeUndefined();
    expect(svg.attributes('aria-label')).toBeUndefined();
  });

  it('size와 animated prop을 반영하고 peek 소수 높이를 유지한다', () => {
    const w = mount(MascotDog, {
      props: { pose: 'peek', size: 120, animated: false },
    });
    const svg = w.get('svg.mascot-dog');

    expect(svg.attributes('width')).toBe('120');
    expect(svg.attributes('height')).toBe('84');
    expect(svg.classes()).not.toContain('is-animated');

    const tiny = mount(MascotDog, { props: { pose: 'peek', size: 0.5 } });
    expect(tiny.get('svg.mascot-dog').attributes('width')).toBe('0.5');
    expect(tiny.get('svg.mascot-dog').attributes('height')).toBe('0.35');
  });

  it('잘못된 pose·size·비문자열 label이 들어와도 안전하게 폴백한다', () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
    try {
      const badPose = mount(MascotDog, { props: { pose: 'jump' } });
      expect(badPose.get('svg.mascot-dog').attributes('data-pose')).toBe('wave');
      expect(badPose.find('.dog-wave-paw').exists()).toBe(true);

      for (const badSize of [0, -24, 'not-a-number']) {
        const w = mount(MascotDog, { props: { size: badSize } });
        expect(w.get('svg.mascot-dog').attributes('width')).toBe('96');
        expect(w.get('svg.mascot-dog').attributes('height')).toBe('96');
      }

      const numLabel = mount(MascotDog, { props: { label: 123 } });
      const svg = numLabel.get('svg.mascot-dog');
      expect(svg.attributes('aria-hidden')).toBe('true');
      expect(svg.attributes('role')).toBeUndefined();
      expect(svg.attributes('aria-label')).toBeUndefined();
    } finally {
      warn.mockRestore();
    }
  });
});
