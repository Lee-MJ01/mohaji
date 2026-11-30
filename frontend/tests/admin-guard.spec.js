import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/admin/api/adminApi', () => ({
  adminAuthApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn(), changePassword: vi.fn() },
  adminApi: {},
}));

import { adminAuthApi } from '@/admin/api/adminApi';
import { adminGuard, routes, safeRedirect } from '@/admin/router';
import { useAdminAuthStore } from '@/admin/stores/adminAuth';

const to = (meta, fullPath = '/notices', name = 'notices', query = {}) => ({ meta, fullPath, name, query });

describe('관리자 라우터 가드', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('비로그인이 관리자 화면에 가면 /login + redirect', async () => {
    adminAuthApi.me.mockRejectedValue(Object.assign(new Error('x'), { status: 401 }));
    expect(await adminGuard(to({}))).toEqual({ name: 'login', query: { redirect: '/notices' } });
  });

  it('로그인 화면은 비로그인도 들어간다', async () => {
    adminAuthApi.me.mockRejectedValue(new Error('401'));
    expect(await adminGuard(to({ public: true }, '/login', 'login'))).toBe(true);
  });

  it('로그인한 관리자는 통과하고, 로그인 화면에 오면 돌아갈 주소로 보낸다', async () => {
    adminAuthApi.me.mockResolvedValue({ userId: 'admin', role: 'ADMIN' });
    expect(await adminGuard(to({}))).toBe(true);
    expect(await adminGuard(to({ public: true }, '/login', 'login', { redirect: '/qna' }))).toBe('/qna');
    expect(await adminGuard(to({ public: true }, '/login', 'login', { redirect: '//evil.com' }))).toBe('/');
  });

  it('로그인 상태 확인은 첫 진입에서 한 번만', async () => {
    adminAuthApi.me.mockResolvedValue({ userId: 'admin', role: 'ADMIN' });
    await adminGuard(to({}));
    await adminGuard(to({}));
    expect(adminAuthApi.me).toHaveBeenCalledTimes(1);
    expect(useAdminAuthStore().loaded).toBe(true);
  });
});

describe('관리자 로그인 상태 저장소', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('로그인하면 user 가 채워지고 로그아웃하면 비워진다', async () => {
    adminAuthApi.login.mockResolvedValue({ userId: 'admin', userName: '관리자' });
    adminAuthApi.logout.mockResolvedValue({});
    const s = useAdminAuthStore();
    await s.login('admin', 'pw');
    expect(s.isLoggedIn).toBe(true);
    await s.logout();
    expect(s.isLoggedIn).toBe(false);
  });

  it('401 로 비우면 loaded 는 true 로 남는다', () => {
    const s = useAdminAuthStore();
    s.clear();
    expect(s.user).toBeNull();
    expect(s.loaded).toBe(true);
  });
});

describe('관리자 라우트 구성', () => {
  it('메뉴 7개의 목록 화면이 모두 있다', () => {
    const names = routes.flatMap((r) => r.children || []).map((r) => r.name);
    ['dashboard', 'notices', 'qna', 'contents', 'attractions', 'news', 'accounts'].forEach((n) => expect(names).toContain(n));
  });

  it('safeRedirect 는 내부 경로만 허용한다', () => {
    expect(safeRedirect('/qna/1')).toBe('/qna/1');
    expect(safeRedirect('https://evil.com')).toBe('/');
  });
});
