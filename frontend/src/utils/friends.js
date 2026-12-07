/** 친구 목록에서 아직 방에 없는 사람만 (이름 순) — 여행방 "친구 초대" 창 */
export function invitableFriends(friends = [], members = []) {
  const inRoom = new Set(members.map((m) => m.userId.toLowerCase()));
  return friends
    .filter((f) => !inRoom.has(f.userId.toLowerCase()))
    .sort((a, b) => a.userName.localeCompare(b.userName, 'ko'));
}

/** 추천 목록에서 방금 요청한 사람·이미 목록에 있는 사람 빼기 */
export function freshSuggestions(suggestions = [], list = { friends: [], received: [], sent: [] }) {
  const known = new Set([...list.friends, ...list.received, ...list.sent].map((f) => f.userId.toLowerCase()));
  return suggestions.filter((s) => !known.has(s.userId.toLowerCase()));
}
