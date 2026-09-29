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

export async function request(path, { method = "GET", body, raw } = {}) {
  const base = await getBase();
  const token = await getToken();
  const headers = {};
  // raw=true 时 body 为 FormData：Content-Type 由运行时按 boundary 自动生成
  if (!raw) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(base + "/api/v1" + path, {
    method,
    headers,
    body: body === undefined ? undefined : raw ? body : JSON.stringify(body),
  });
  const payload = await res.json();
  if (!res.ok || payload.code !== 0) {
    throw new Error(payload.message || `HTTP ${res.status}`);
  }
  return payload.data;
}

export const http = {
  get: (path) => request(path),
  post: (path, body) => request(path, { method: "POST", body }),
  patch: (path, body) => request(path, { method: "PATCH", body }),
  put: (path, body) => request(path, { method: "PUT", body }),
  /** 文件上传（multipart）——file 为 { uri, name, type } */
  upload: (path, file) => {
    const fd = new FormData();
    fd.append("file", file);
    return request(path, { method: "POST", body: fd, raw: true });
  },
};
