import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/api/auth', () => ({
  authApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() },
}));

import { authApi } from '@/api/auth';
import { authGuard, safeRedirect } from '@/router';
import { useAuthStore } from '@/stores/auth';

const to = (meta, fullPath = '/plans/new') => ({ meta, fullPath });

describe('라우터 가드', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('비로그인이 로그인 필요 화면에 가면 login + redirect', async () => {
    authApi.me.mockRejectedValue(Object.assign(new Error('x'), { status: 401 }));
    const r = await authGuard(to({ requiresAuth: true }));
    expect(r).toEqual({ name: 'login', query: { redirect: '/plans/new' } });
  });

  it('로그인했으면 통과한다', async () => {
    authApi.me.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    expect(await authGuard(to({ requiresAuth: true }))).toBe(true);
  });

  it('일반 회원이 관리자 화면에 가면 403 화면', async () => {
    authApi.me.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    expect(await authGuard(to({ requiresAdmin: true }, '/admin'))).toEqual({ name: 'forbidden' });
  });

  it('비로그인이 관리자 화면에 가면 로그인 화면', async () => {
    authApi.me.mockRejectedValue(new Error('401'));
    const r = await authGuard(to({ requiresAdmin: true }, '/admin'));
    expect(r.name).toBe('login');
  });

  it('관리자는 관리자 화면에 들어간다', async () => {
    authApi.me.mockResolvedValue({ userId: 'admin', role: 'ADMIN' });
    expect(await authGuard(to({ requiresAdmin: true }, '/admin'))).toBe(true);
  });

  it('로그인 상태 확인은 첫 진입에서 한 번만', async () => {
    authApi.me.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    await authGuard(to({}));
    await authGuard(to({}));
    expect(authApi.me).toHaveBeenCalledTimes(1);
    expect(useAuthStore().loaded).toBe(true);
  });
});

describe('safeRedirect (오픈 리다이렉트 방지)', () => {
  it('내부 경로만 허용한다', () => {
    expect(safeRedirect('/qna/1?page=2')).toBe('/qna/1?page=2');
    expect(safeRedirect('//evil.com')).toBe('/');
    expect(safeRedirect('https://evil.com')).toBe('/');
    expect(safeRedirect(undefined)).toBe('/');
  });
});
