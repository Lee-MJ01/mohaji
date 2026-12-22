export const TASTE_PENDING_KEY = 'enjoytrip.tastePending';

export function keepTasteAnswers(answers, storage = sessionStorage) {
  storage.setItem(TASTE_PENDING_KEY, answers);
}

export function clearPendingTaste(storage = sessionStorage) {
  try {
    storage?.removeItem?.(TASTE_PENDING_KEY);
  } catch {
    // 저장소 접근 불가 무시
  }
}

export async function savePendingTaste(save, storage = sessionStorage) {
  const answers = storage.getItem(TASTE_PENDING_KEY);
  if (!answers) return null;
  const profile = await save(answers);
  if (storage.getItem(TASTE_PENDING_KEY) === answers) storage.removeItem(TASTE_PENDING_KEY);
  return profile;
}
