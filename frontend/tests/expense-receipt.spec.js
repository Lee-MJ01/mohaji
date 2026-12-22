import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/api/rooms', () => ({
  roomsApi: {
    receiptImageUrl: (id, path) => (path ? `/api/rooms/${id}/expenses/receipt-image?path=${encodeURIComponent(path)}` : ''),
    expenses: vi.fn(),
    addExpense: vi.fn(),
    updateExpense: vi.fn(),
    removeExpense: vi.fn(),
    scanReceipt: vi.fn(),
  },
}));

import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import ExpenseBoard from '@/components/room/ExpenseBoard.vue';
import { applyReceiptResult, itemsGapNote, receiptFileProblem } from '@/utils/receipt';

describe('영수증 보조 함수', () => {
  it('이미지가 아니거나 5MB를 넘으면 문구를 돌려준다', () => {
    expect(receiptFileProblem(null)).toContain('골라');
    expect(receiptFileProblem({ type: 'application/pdf', size: 10 })).toContain('사진 파일');
    expect(receiptFileProblem({ type: 'image/png', size: 6 * 1024 * 1024 })).toContain('5MB');
    expect(receiptFileProblem({ type: 'image/jpeg', size: 1000 })).toBe('');
  });

  it('읽은 칸만 폼에 채우고, 못 읽었으면 건드리지 않는다', () => {
    const form = { title: '', amount: '', spentDate: '', category: 'FOOD' };
    const filled = applyReceiptResult(form, {
      aiRead: true, title: '해운대 횟집', amount: 59000, spentDate: '2026-12-05', category: 'FOOD',
    });
    expect(form).toMatchObject({ title: '해운대 횟집', amount: '59000', spentDate: '2026-12-05', category: 'FOOD' });
    expect(filled).toEqual(['title', 'amount', 'date', 'category']);

    const untouched = { title: '내가 쓴 것', amount: '100', spentDate: '', category: 'ETC' };
    expect(applyReceiptResult(untouched, { aiRead: false, title: 'x', amount: 5 })).toEqual([]);
    expect(untouched.title).toBe('내가 쓴 것');
  });

  it('품목 합과 금액이 다르면 안내 문구를 만든다', () => {
    const items = [{ name: 'a', amount: 40000 }, { name: 'b', amount: 15000 }];
    expect(itemsGapNote(items, 55000)).toBe('');
    expect(itemsGapNote(items, 59000)).toContain('4,000원 차이');
    expect(itemsGapNote([], 59000)).toBe('');
  });
});

describe('ExpenseBoard 영수증 올리기', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    globalThis.URL.createObjectURL = vi.fn(() => 'blob:preview');
    globalThis.URL.revokeObjectURL = vi.fn();
  });

  function setup() {
    const pinia = createPinia();
    setActivePinia(pinia);
    const room = useRoomStore();
    room.snapshot = {
      room: { roomId: 'r1', title: '부산 여행', budgetPerPerson: 200000, tripStart: '2026-12-20' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [{ userId: 'u1', userName: '민수' }, { userId: 'u2', userName: '지영' }],
      wishes: [], tasks: [], messages: [], availability: {},
    };
    roomsApi.expenses.mockResolvedValue({
      totalAmount: 0, count: 0, perPersonAvg: 0, budgetPerPerson: 200000,
      expenses: [], balances: [], transfers: [],
    });
    return pinia;
  }

  async function openForm(w) {
    await flushPromises();
    await w.get('.summary-box button').trigger('click');
  }

  async function pick(w, file) {
    const input = w.get('#exp-receipt-file');
    Object.defineProperty(input.element, 'files', { value: [file], configurable: true });
    await input.trigger('change');
    await flushPromises();
  }

  it.each([[12000, true], [12001, true], [1, true], [0, false], [-1, false], [1.5, false]])(
    '%s원 입력에서 브라우저 검증과 저장 검증이 일치한다',
    async (amount, valid) => {
      const w = mount(ExpenseBoard, { global: { plugins: [setup()] } });
      await openForm(w);
      await w.get('#exp-title').setValue('카페');
      const input = w.get('#exp-amount');
      await input.setValue(amount);
      expect(input.element.checkValidity()).toBe(valid);
      await w.get('form.exp-form').trigger('submit');
      if (valid) expect(roomsApi.addExpense).toHaveBeenCalledWith('r1', expect.objectContaining({ amount }));
      else expect(roomsApi.addExpense).not.toHaveBeenCalled();
      await flushPromises();
      w.unmount();
    },
  );

  it('사진을 올리면 제목·금액·날짜가 채워지고 영수증 경로가 저장 요청에 실린다', async () => {
    const pinia = setup();
    roomsApi.scanReceipt.mockResolvedValue({
      receiptPath: '/uploads/receipts/2026/12/a.png', aiRead: true, storeName: '해운대 횟집',
      title: '해운대 횟집', amount: 59000, spentDate: '2026-12-05', category: 'FOOD',
      items: [{ name: '모듬회', amount: 45000 }], message: '',
    });
    roomsApi.addExpense.mockResolvedValue({ expenseId: 3 });

    const w = mount(ExpenseBoard, { global: { plugins: [pinia] } });
    await openForm(w);
    await pick(w, new File(['x'], 'r.png', { type: 'image/png' }));

    expect(roomsApi.scanReceipt).toHaveBeenCalledWith('r1', expect.any(File));
    expect(w.get('#exp-title').element.value).toBe('해운대 횟집');
    expect(w.get('#exp-amount').element.value).toBe('59000');
    expect(w.get('#exp-date').element.value).toBe('2026-12-05');
    expect(w.text()).toContain('AI가 채웠어요');
    expect(w.text()).toContain('영수증 품목 1개');

    await w.get('form.exp-form').trigger('submit');
    await flushPromises();
    expect(roomsApi.addExpense).toHaveBeenCalledWith('r1', expect.objectContaining({
      title: '해운대 횟집', amount: 59000, receiptPath: '/uploads/receipts/2026/12/a.png',
    }));
  });

  it('AI가 못 읽어도 사진은 붙고 직접 입력 안내가 나온다', async () => {
    const pinia = setup();
    roomsApi.scanReceipt.mockResolvedValue({
      receiptPath: '/uploads/receipts/2026/12/b.png', aiRead: false, amount: null, items: [],
      message: '영수증을 읽지 못했어요. 금액을 직접 적어 주세요.',
    });
    const w = mount(ExpenseBoard, { global: { plugins: [pinia] } });
    await openForm(w);
    await pick(w, new File(['x'], 'r.png', { type: 'image/png' }));

    expect(w.text()).toContain('영수증을 읽지 못했어요. 금액을 직접 적어 주세요.');
    expect(w.get('#exp-amount').element.value).toBe('');
    expect(w.find('img.receipt-thumb').exists()).toBe(true);
  });

  it('이미지가 아닌 파일은 서버에 보내지 않는다', async () => {
    const pinia = setup();
    const w = mount(ExpenseBoard, { global: { plugins: [pinia] } });
    await openForm(w);
    await pick(w, new File(['x'], 'a.txt', { type: 'text/plain' }));
    expect(roomsApi.scanReceipt).not.toHaveBeenCalled();
  });

  it('지출 목록의 영수증 아이콘을 누르면 크게 보인다', async () => {
    const pinia = setup();
    roomsApi.expenses.mockResolvedValue({
      totalAmount: 59000, count: 1, perPersonAvg: 29500, budgetPerPerson: 200000,
      expenses: [{
        expenseId: 1, title: '횟집', category: 'FOOD', amount: 59000, payerId: 'u1', payerName: '민수',
        receiptPath: '/uploads/receipts/2026/12/a.png', shares: [],
      }],
      balances: [], transfers: [],
    });
    const w = mount(ExpenseBoard, { global: { plugins: [pinia] } });
    await flushPromises();
    await w.get('.receipt-btn').trigger('click');
    expect(w.get('.lightbox-img').attributes('src')).toBe('/api/rooms/r1/expenses/receipt-image?path=%2Fuploads%2Freceipts%2F2026%2F12%2Fa.png');
    await w.get('.lightbox .btn').trigger('click');
    expect(w.find('.lightbox').exists()).toBe(false);
  });
});
