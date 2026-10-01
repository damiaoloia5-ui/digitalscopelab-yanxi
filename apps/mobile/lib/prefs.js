/**
 * 阅读偏好（同步 Web lib/prefs 语义）：字号/行距，做题与解析渲染共用。
 * AsyncStorage 持久化 + global.__prefs 内存缓存（屏幕免 await 读取）。
 */
import AsyncStorage from "@react-native-async-storage/async-storage";

const KEY = "@yanxi/prefs";

export const DEFAULT_PREFS = { fontSize: 15.5, lineHeight: 1.75 };

export async function loadPrefs() {
  try {
    const raw = await AsyncStorage.getItem(KEY);
    const parsed = raw ? JSON.parse(raw) : {};
    const next = {
      fontSize: clamp(parsed.fontSize, 14, 20, DEFAULT_PREFS.fontSize),
      lineHeight: clamp(parsed.lineHeight, 1.4, 2.4, DEFAULT_PREFS.lineHeight),
    };
    global.__prefs = next;
    return next;
  } catch {
    global.__prefs = { ...DEFAULT_PREFS };
    return global.__prefs;
  }
}

export async function savePrefs(patch) {
  const prev = global.__prefs ?? DEFAULT_PREFS;
  const next = {
    fontSize: clamp(patch.fontSize ?? prev.fontSize, 14, 20, DEFAULT_PREFS.fontSize),
    lineHeight: clamp(patch.lineHeight ?? prev.lineHeight, 1.4, 2.4, DEFAULT_PREFS.lineHeight),
  };
  global.__prefs = next;
  await AsyncStorage.setItem(KEY, JSON.stringify(next));
  return next;
}

export function currentPrefs() {
  return global.__prefs ?? { ...DEFAULT_PREFS };
}

function clamp(v, min, max, fallback) {
  const n = Number(v);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, Math.round(n * 10) / 10));
}
