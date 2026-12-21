import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/api/auth', () => ({
  authApi: { session: vi.fn(), login: vi.fn(), logout: vi.fn() },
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
    authApi.session.mockResolvedValue(null);
    const r = await authGuard(to({ requiresAuth: true }));
    expect(r).toEqual({ name: 'login', query: { redirect: '/plans/new' } });
  });

  it('로그인했으면 통과한다', async () => {
    authApi.session.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    expect(await authGuard(to({ requiresAuth: true }))).toBe(true);
  });

  it('로그인 상태 확인은 첫 진입에서 한 번만', async () => {
    authApi.session.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    await authGuard(to({}));
    await authGuard(to({}));
    expect(authApi.session).toHaveBeenCalledTimes(1);
    expect(useAuthStore().loaded).toBe(true);
  });

  it('이미 로그인한 상태로 login 화면에 가면 safeRedirect 경로로 보낸다', async () => {
    authApi.session.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    const r1 = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login?redirect=/plans', query: { redirect: '/plans' } });
    expect(r1).toBe('/plans');

    const r2 = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login', query: {} });
    expect(r2).toBe('/');

    const r3 = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login', query: { redirect: '//evil.com' } });
    expect(r3).toBe('/');
  });

  it('로그인 상태에서 redirect가 로그인 경로 자신이면 / 로 보낸다 (무한 이동 방지)', async () => {
    authApi.session.mockResolvedValue({ userId: 'ssafy', role: 'USER' });
    const r1 = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login', query: { redirect: '/members/login' } });
    expect(r1).toBe('/');

    const r2 = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login', query: { redirect: '/members/login?redirect=/plans' } });
    expect(r2).toBe('/');
  });

  it('비로그인 상태에서는 login 화면을 통과시킨다', async () => {
    authApi.session.mockResolvedValue(null);
    const r = await authGuard({ name: 'login', meta: {}, fullPath: '/members/login', query: { redirect: '/plans' } });
    expect(r).toBe(true);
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
