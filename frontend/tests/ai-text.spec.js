import { describe, expect, it } from 'vitest';
import { cleanAnswer } from '@/utils/aiText';

const id = '12345678-abcd-1234-abcd-123456789abc';
const tag = '[초안 ' + id + ']';

describe('도우미 답변 정리', () => {
  it('맨 앞과 중간, 끝에 나온 번호는 지우고 본문을 보존한다', () => {
    expect(cleanAnswer(tag + ' 부산 ' + tag + '일정을 짰어요. ' + tag)).toBe('부산 일정을 짰어요.');
  });

  it('저장된 초안 요약 문단만 지운다', () => {
    expect(cleanAnswer(tag + ' 일정을 짰어요.\n\n' + tag + ' 부산 1일차', id)).toBe('일정을 짰어요.');
    expect(cleanAnswer('\n\n' + tag + ' 부산 1일차', id)).toBe('');
    expect(cleanAnswer(tag + ' 일정을 짰어요.\n\n' + tag + ' 부산 1일차')).toBe('일정을 짰어요.');
  });

  it('본문 문단 뒤에 설명이 이어지는 답은 보존한다', () => {
    expect(cleanAnswer('부산에 가요.\n\n' + tag + '해운대부터 들러요.', null)).toBe('부산에 가요.\n\n해운대부터 들러요.');
  });

  it('비어 있거나 번호가 없는 답을 처리한다', () => {
    expect(cleanAnswer(null)).toBe('');
    expect(cleanAnswer('즐거운 여행 되세요!')).toBe('즐거운 여행 되세요!');
  });

  it('마크다운 굵게·제목 기호를 지우고 글자는 남긴다', () => {
    expect(cleanAnswer('## 추천\n- **강원 삼척** — __부산__ 바다\n2 * 3 = 6', null))
      .toBe('추천\n- 강원 삼척 — 부산 바다\n2 * 3 = 6');
  });
});
