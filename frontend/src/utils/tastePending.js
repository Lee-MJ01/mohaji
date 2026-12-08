const KEY = 'enjoytrip.tastePending';

export function keepTasteAnswers(answers, storage = sessionStorage) {
  storage.setItem(KEY, answers);
}

export async function savePendingTaste(save, storage = sessionStorage) {
  const answers = storage.getItem(KEY);
  if (!answers) return null;
  const profile = await save(answers);
  if (storage.getItem(KEY) === answers) storage.removeItem(KEY);
  return profile;
}
