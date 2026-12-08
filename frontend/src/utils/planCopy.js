export const planCopyPath = (id) => `/plans/${id}?copy=1`;

export function isPlanCopyPath(path) {
  return /^\/plans\/\d+\?copy=1$/.test(path);
}

export async function resumePlanCopy(route, replace, copy) {
  if (route.query.copy !== '1') return;
  const query = { ...route.query };
  delete query.copy;
  if (await replace({ path: route.path, query, hash: route.hash })) return;
  await copy();
}
