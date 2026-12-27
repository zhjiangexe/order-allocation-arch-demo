import { useEffect, useMemo, useState } from 'react';

import { listUserNames } from '../api/inbound';

const names = new Map<string, string>();

/**
 * 把紀錄上的使用者編號換成姓名。查過的姓名整個操作期間共用；查不到或查詢失敗時顯示編號，不影響紀錄本身。
 */
export function useUserNames(userIds: ReadonlyArray<string | null>): (userId: string | null) => string {
  const [, setLoaded] = useState(0);
  const key = useMemo(
    () => [...new Set(userIds)].filter(userId => userId !== null && !names.has(userId)).sort().join(','), [userIds]);

  useEffect(() => {
    if (key === '') return;
    let cancelled = false;
    listUserNames(key.split(',')).then(users => {
      users.forEach(user => names.set(user.userId, user.displayName));
      if (!cancelled) setLoaded(count => count + 1);
    }).catch(() => { /* 顯示編號即可。 */ });
    return () => { cancelled = true; };
  }, [key]);

  return userId => (userId === null ? '系統' : names.get(userId) ?? userId);
}
