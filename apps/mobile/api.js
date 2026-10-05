/**
 * 移动端 API 客户端（P12：在线模式——同步协议 P13）。
 * - 服务端地址从 AsyncStorage 读（默认生产站；本机联调时 adb 侧改 storage 或临时改 DEFAULT_BASE）；
 * - 与 Web 相同的 Result 封装与 Bearer 令牌；
 * - 令牌存 SecureStore（Android Keystore 加密——AsyncStorage 是明文 XML，不符敏感数据要求）；
 * - 刷新令牌静默续期（同步 Web D2）：401/过期 → 单飞 refresh → 原请求重发一次；
 *   刷新失败才回登录页（做题中途不再被 15min access TTL 打断）；
 * - fetch 原生无超时：统一 AbortController 20s 兜底，网络层错误映射中文提示
 *   （真机连不上服务器时不再"点登录无反应"）。
 */
import AsyncStorage from "@react-native-async-storage/async-storage";
import * as SecureStore from "expo-secure-store";

const BASE_KEY = "@yanxi/apiBase";
const ACCESS_KEY = "yanxi.access";
const REFRESH_KEY = "yanxi.refresh";
const LEGACY_TOKEN_KEY = "@yanxi/access"; // 旧版明文存储，首读迁移后清除
const TIMEOUT_MS = 20000;

export const DEFAULT_BASE = "https://yanxi.digitalscopelab.com"; // 生产站（真机/模拟器通用）

export async function getBase() {
  return (await AsyncStorage.getItem(BASE_KEY)) || DEFAULT_BASE;
}

export async function setBase(url) {
  await AsyncStorage.setItem(BASE_KEY, url.replace(/\/$/, ""));
}

/** 旧明文令牌一次性迁移进 SecureStore（迁移成功即销毁明文副本）。 */
async function migrateLegacy() {
  const legacy = await AsyncStorage.getItem(LEGACY_TOKEN_KEY);
  if (legacy) {
    await SecureStore.setItemAsync(ACCESS_KEY, legacy);
    await AsyncStorage.removeItem(LEGACY_TOKEN_KEY);
  }
}

export async function getToken() {
  await migrateLegacy().catch(() => {});
  return SecureStore.getItemAsync(ACCESS_KEY);
}

/** 登录/刷新后写入双令牌（refresh 可为 null=清空）。 */
export async function setTokens(access, refresh) {
  if (access) await SecureStore.setItemAsync(ACCESS_KEY, access);
  else await SecureStore.deleteItemAsync(ACCESS_KEY);
  if (refresh) await SecureStore.setItemAsync(REFRESH_KEY, refresh);
  else await SecureStore.deleteItemAsync(REFRESH_KEY);
}

/** 兼容旧签名：只设 access（登出传 null 清全部）。 */
export async function setToken(token) {
  await setTokens(token, null);
}

async function getRefreshToken() {
  return SecureStore.getItemAsync(REFRESH_KEY);
}

// 单飞刷新锁：并发请求同时 401 时只发一次 /auth/refresh
let refreshing = null;
async function tryRefresh() {
  refreshing ??= (async () => {
    try {
      const refresh = await getRefreshToken();
      if (!refresh) return false;
      const base = await getBase();
      const res = await fetchWithTimeout(base + "/api/v1/auth/refresh", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken: refresh }),
      });
      if (!res.ok) return false;
      const payload = await res.json();
      if (payload?.code !== 0 || !payload.data?.accessToken) return false;
      await setTokens(payload.data.accessToken, payload.data.refreshToken ?? refresh);
      return true;
    } catch {
      return false;
    } finally {
      // 下一个过期窗口重新允许刷新
      setTimeout(() => (refreshing = null), 100);
    }
  })();
  return refreshing;
}

/** 网络层 fetch + 20s 超时 + 中文错误映射（RN fetch 无超时，真机不可达会挂到系统 TCP 超时）。 */
async function fetchWithTimeout(url, options) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), TIMEOUT_MS);
  try {
    return await fetch(url, { ...options, signal: ctrl.signal });
  } catch (e) {
    if (e?.name === "AbortError") throw new Error("连接服务器超时，请检查网络后重试");
    // RN 网络失败统一是 TypeError: Network request failed（无更多细节）
    throw new Error("无法连接服务器，请检查网络连接后重试");
  } finally {
    clearTimeout(timer);
  }
}

export async function request(path, { method = "GET", body, raw, headers: extraHeaders, _retried } = {}) {
  const base = await getBase();
  const token = await getToken();
  const headers = {};
  // raw=true 时 body 为 FormData：Content-Type 由运行时按 boundary 自动生成
  if (!raw) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;
  Object.assign(headers, extraHeaders);
  const res = await fetchWithTimeout(base + "/api/v1" + path, {
    method,
    headers,
    body: body === undefined ? undefined : raw ? body : JSON.stringify(body),
  });
  if ((res.headers.get("content-type") || "").includes("json")) {
    const payload = await res.json();
    // 401/未认证：access 过期——先尝试刷新续期重发一次；刷新失败才清令牌回登录
    const unauthorized = res.status === 401 || payload?.code === 1200;
    if (unauthorized) {
      if (!_retried && (await tryRefresh())) {
        return request(path, { method, body, raw, headers: extraHeaders, _retried: true });
      }
      await setTokens(null, null);
      global.__onAuthExpired?.();
      throw new Error(payload?.message || "登录已过期，请重新登录");
    }
    if (!res.ok) throw new Error(payload?.message || `HTTP ${res.status}`);
    // Result 封套 {code,message,data}；数据导出等返回裸 JSON（无 code 字段）原样返回
    if (payload && typeof payload === "object" && "code" in payload) {
      if (payload.code !== 0) throw new Error(payload.message || `HTTP ${res.status}`);
      return payload.data;
    }
    return payload;
  }
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res;
}

export const http = {
  get: (path) => request(path),
  post: (path, body, opts) => request(path, { method: "POST", body, ...opts }),
  patch: (path, body, opts) => request(path, { method: "PATCH", body, ...opts }),
  put: (path, body, opts) => request(path, { method: "PUT", body, ...opts }),
  /** 文件上传（multipart）——file 为 { uri, name, type } */
  upload: (path, file) => {
    const fd = new FormData();
    fd.append("file", file);
    return request(path, { method: "POST", body: fd, raw: true });
  },
};
