import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

vi.mock('@/api/members', () => ({
  membersApi: {
    me: vi.fn(), update: vi.fn(),
  },
}));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(() => Promise.resolve([])), guguns: vi.fn(() => Promise.resolve([])) } }));

import { membersApi } from '@/api/members';
import { useToastStore } from '@/stores/toast';
import ModifyView from '@/views/member/ModifyView.vue';

async function open() {
  const pinia = createPinia();
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ModifyView }, { path: '/members/mypage', component: { template: '<div />' } }] });
  router.push('/');
  await router.isReady();
  const w = mount(ModifyView, { global: { plugins: [pinia, router] } });
  await flushPromises();
  return { w, pinia };
}

describe('ModifyView 현재 비밀번호', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    membersApi.me.mockResolvedValue({ userId: 'u1', userName: '이름', emailId: 'a', emailDomain: 'b.com', sidoCode: null, gugunCode: null });
  });

  it('새 비밀번호를 입력하기 전에는 현재 비밀번호 칸이 없다', async () => {
    const { w } = await open();
    expect(w.find('#currentPw').exists()).toBe(false);
  });

  it('새 비밀번호를 입력하면 필수 현재 비밀번호 칸이 label 과 함께 보인다', async () => {
    const { w } = await open();
    await w.find('#userPw').setValue('newpass123');
    const input = w.find('#currentPw');
    expect(input.exists()).toBe(true);
    expect(input.attributes('required')).toBeDefined();
    expect(input.attributes('autocomplete')).toBe('current-password');
    expect(w.find('label[for="currentPw"]').text()).toContain('현재 비밀번호');
  });

  it('새 비밀번호만 쓰고 현재 비밀번호가 비면 저장을 보내지 않는다', async () => {
    const { w, pinia } = await open();
    await w.find('#userPw').setValue('newpass123');
    await w.find('#userPw2').setValue('newpass123');
    await w.find('form').trigger('submit');
    await flushPromises();
    expect(membersApi.update).not.toHaveBeenCalled();
    expect(useToastStore(pinia).items.some((t) => t.message.includes('현재 비밀번호'))).toBe(true);
  });

  it('현재 비밀번호와 함께 제출하면 서버에 전달하고 400 오류 메시지를 표시한다', async () => {
    membersApi.update.mockRejectedValueOnce(new Error('현재 비밀번호가 맞지 않아요.'));
    const { w, pinia } = await open();
    await w.find('#userPw').setValue('newpass123');
    await w.find('#userPw2').setValue('newpass123');
    await w.find('#currentPw').setValue('wrongpass');
    await w.find('form').trigger('submit');
    await flushPromises();
    expect(membersApi.update).toHaveBeenCalledWith(expect.objectContaining({
      userPw: 'newpass123',
      currentPw: 'wrongpass',
    }));
    expect(useToastStore(pinia).items.some((t) => t.message === '현재 비밀번호가 맞지 않아요.')).toBe(true);
  });

  it('이메일을 바꾸면 현재 비밀번호를 묻고, 되돌리면 칸이 사라진다', async () => {
    const { w } = await open();
    const email = w.findComponent({ name: 'EmailInput' });
    email.vm.$emit('update:emailId', 'new');
    await flushPromises();
    expect(w.find('#currentPw').exists()).toBe(true);
    await w.find('form').trigger('submit');
    await flushPromises();
    expect(membersApi.update).not.toHaveBeenCalled();
    email.vm.$emit('update:emailId', 'a');
    await flushPromises();
    expect(w.find('#currentPw').exists()).toBe(false);
  });
});
