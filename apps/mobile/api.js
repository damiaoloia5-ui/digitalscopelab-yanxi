/**
 * 移动端 API 客户端（P12：在线模式——同步协议 P13）。
 * - 服务端地址从 AsyncStorage 读（设置页可改；默认本机 API）；
 * - 与 Web 相同的 Result 封装与 Bearer 令牌；仅站内相对路径拼接。
 */
import AsyncStorage from "@react-native-async-storage/async-storage";

const BASE_KEY = "@yanxi/apiBase";
const TOKEN_KEY = "@yanxi/access";

export const DEFAULT_BASE = "http://10.0.2.2:80"; // Android 模拟器宿主机回环（staging 单入口 Nginx :80）

export async function getBase() {
  return (await AsyncStorage.getItem(BASE_KEY)) || DEFAULT_BASE;
}

export async function setBase(url) {
  await AsyncStorage.setItem(BASE_KEY, url.replace(/\/$/, ""));
}

export async function getToken() {
  return AsyncStorage.getItem(TOKEN_KEY);
}

export async function setToken(token) {
  if (token) await AsyncStorage.setItem(TOKEN_KEY, token);
  else await AsyncStorage.removeItem(TOKEN_KEY);
}

export async function request(path, { method = "GET", body, raw, headers: extraHeaders } = {}) {
  const base = await getBase();
  const token = await getToken();
  const headers = {};
  // raw=true 时 body 为 FormData：Content-Type 由运行时按 boundary 自动生成
  if (!raw) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;
  Object.assign(headers, extraHeaders);
  const res = await fetch(base + "/api/v1" + path, {
    method,
    headers,
    body: body === undefined ? undefined : raw ? body : JSON.stringify(body),
  });
  if ((res.headers.get("content-type") || "").includes("json")) {
    const payload = await res.json();
    // 401/未认证：令牌过期——清令牌并通知 App 回登录页
    const unauthorized = res.status === 401 || payload?.code === 1200;
    if (unauthorized) {
      if (token) { await setToken(null); global.__onAuthExpired?.(); }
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
