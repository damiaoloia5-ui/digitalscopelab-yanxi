/**
 * YanXi Android v1（48.P12：26.2 信息架构——底部 Tab / 单题流 / Sheet 解析为 Web 子集）。
 * Tab：首页 / 训练 / 错题 / 数据 / 我的。在线模式（离线 P13）。
 * 公式渲染：WebView 复用 Web KaTeX 渲染结果（RN 原生 Text 降级显示 LaTeX 源码——保真红线不丢内容）。
 */
import { useEffect, useState } from "react";
import { Alert, FlatList, Image, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { StatusBar } from "expo-status-bar";
import * as ImagePicker from "expo-image-picker";
import { http, getToken, setToken, getBase } from "./api";

const TABS = [
  { key: "home", label: "首页" },
  { key: "train", label: "训练" },
  { key: "wrong", label: "错题" },
  { key: "stats", label: "数据" },
  { key: "me", label: "我的" },
];

export default function App() {
  const [tab, setTab] = useState("home");
  const [token, setTok] = useState(null);
  useEffect(() => {
    getToken().then(setTok);
  }, []);
  return (
    <View style={s.root}>
      <StatusBar style="dark" />
      <ScrollView style={s.body} contentContainerStyle={{ padding: 16, paddingBottom: 40 }}>
        {!token ? <Login onDone={setTok} /> : tab === "home" ? <Home /> : tab === "train" ? <Train /> : tab === "wrong" ? <WrongBook /> : tab === "stats" ? <Stats /> : <Me onLogout={() => setTok(null)} />}
      </ScrollView>
      <View style={s.tabbar}>
        {TABS.map((t) => (
          <Pressable key={t.key} onPress={() => setTab(t.key)} style={s.tab}>
            <Text style={[s.tabText, tab === t.key && s.tabActive]}>{t.label}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

function Login({ onDone }) {
  const [email, setEmail] = useState("");
  const [pass, setPass] = useState("");
  const [busy, setBusy] = useState(false);
  const login = async () => {
    setBusy(true);
    try {
      const r = await http.post("/auth/login", { email, password: pass });
      await setToken(r.accessToken);
      onDone(r.accessToken);
    } catch (e) {
      Alert.alert("登录失败", e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <View style={{ gap: 12 }}>
      <Text style={s.h1}>研析 · 考研真题训练</Text>
      <TextInput style={s.input} placeholder="邮箱" value={email} onChangeText={setEmail} autoCapitalize="none" keyboardType="email-address" />
      <TextInput style={s.input} placeholder="密码" value={pass} onChangeText={setPass} secureTextEntry />
      <Pressable style={s.btn} onPress={login} disabled={busy}>
        <Text style={s.btnText}>{busy ? "登录中…" : "登录"}</Text>
      </Pressable>
    </View>
  );
}

function Home() {
  const [data, setData] = useState(null);
  useEffect(() => {
    http.get("/stats/overview").then(setData).catch(() => setData(null));
  }, []);
  return (
    <View style={{ gap: 12 }}>
      <Text style={s.h1}>今日</Text>
      {data ? (
        <View style={s.cardRow}>
          <Card label="累计做题" value={String(data.totalQuestions)} />
          <Card label="正确率" value={`${Math.round((data.accuracy ?? 0) * 100)}%`} />
          <Card label="待复习" value={String(data.todayReviewCount ?? 0)} />
        </View>
      ) : (
        <Text style={s.dim}>加载中或暂无数据</Text>
      )}
    </View>
  );
}

function Train() {
  const [sessions, setSessions] = useState(null);
  const [paperId, setPaperId] = useState("");
  const open = async () => {
    try {
      const r = await http.post("/sessions", { mode: "PAPER", paperId: Number(paperId) });
      await http.post(`/sessions/${r.sessionId}/start`);
      const detail = await http.get(`/sessions/${r.sessionId}`);
      setSessions({ id: r.sessionId, questions: detail.questions, idx: 0, answers: {} });
    } catch (e) {
      Alert.alert("创建失败", e.message);
    }
  };
  if (!sessions) {
    return (
      <View style={{ gap: 12 }}>
        <Text style={s.h1}>训练</Text>
        <Text style={s.dim}>原卷模式（专项/随机入口随后续迭代）</Text>
        <TextInput style={s.input} placeholder="试卷 ID（如 90001）" value={paperId} onChangeText={setPaperId} keyboardType="number-pad" />
        <Pressable style={s.btn} onPress={open}>
          <Text style={s.btnText}>开始训练</Text>
        </Pressable>
      </View>
    );
  }
  const q = sessions.questions[sessions.idx];
  const submit = async () => {
    try {
      await http.post(`/sessions/${sessions.id}/submit`);
      Alert.alert("已交卷", "结果请在 Web/数据页查看");
      setSessions(null);
    } catch (e) {
      Alert.alert("交卷失败", e.message);
    }
  };
  return (
    <View style={{ gap: 10 }}>
      <Text style={s.h2}>
        第 {sessions.idx + 1}/{sessions.questions.length} 题
      </Text>
      <QuestionBody view={q} />
      <View style={{ gap: 8 }}>
        {(q.snapshot.options ?? []).map((opt) => (
          <Pressable
            key={opt.key}
            style={[s.option, sessions.answers[q.instanceId] === opt.key && s.optionPicked]}
            onPress={() => {
              setSessions({ ...sessions, answers: { ...sessions.answers, [q.instanceId]: opt.key } });
              http.post(`/sessions/${sessions.id}/answers`, {
                instanceId: q.instanceId,
                answer: opt.key,
                dwellMs: 3000,
              }).catch(() => {});
            }}
          >
            <Text>
              {opt.key}. {(opt.blocks ?? []).map((b) => b.text ?? b.latex ?? "").join(" ")}
            </Text>
          </Pressable>
        ))}
      </View>
      <View style={{ flexDirection: "row", gap: 8 }}>
        <Pressable style={s.btn} disabled={sessions.idx === 0} onPress={() => setSessions({ ...sessions, idx: sessions.idx - 1 })}>
          <Text style={s.btnText}>上一题</Text>
        </Pressable>
        <Pressable style={s.btn} disabled={sessions.idx >= sessions.questions.length - 1} onPress={() => setSessions({ ...sessions, idx: sessions.idx + 1 })}>
          <Text style={s.btnText}>下一题</Text>
        </Pressable>
        <Pressable style={[s.btn, s.btnWarn]} onPress={submit}>
          <Text style={s.btnText}>交卷</Text>
        </Pressable>
      </View>
    </View>
  );
}

/** 单题流内容：公式块显示 LaTeX 源码（保真不丢内容；KaTeX WebView 渲染随后续迭代）。 */
function QuestionBody({ view }) {
  return (
    <View style={s.stem}>
      {(view.snapshot.contentBlocks ?? []).map((b, i) => (
        <Text key={i} style={s.text}>
          {b.type === "latex" ? `[公式] ${b.latex}` : b.text}
        </Text>
      ))}
    </View>
  );
}

function WrongBook() {
  const [rows, setRows] = useState(null);
  const [due, setDue] = useState(null);
  useEffect(() => {
    http.get("/wrongbook?size=30").then(setRows).catch(() => setRows([]));
    http.get("/wrongbook/today-review").then(setDue).catch(() => setDue([]));
  }, []);
  return (
    <View style={{ gap: 10 }}>
      <Text style={s.h1}>错题本</Text>
      <Text style={s.dim}>今日待复习：{due ? due.length : "…"} 题</Text>
      {/* 列表小（size=30）直接 map——FlatList 嵌套 ScrollView 会卡死手势（P12 模拟器实测） */}
      {(rows ?? []).map((item) => (
        <View key={item.question_id} style={s.row}>
          <Text>题 #{String(item.question_id).slice(-6)}</Text>
          <Text style={s.dim}>
            错 {item.wrong_count} 次 · {item.status === "MASTERED" ? "已掌握" : "未掌握"}
          </Text>
        </View>
      ))}
      {rows?.length === 0 && <Text style={s.dim}>暂无错题</Text>}
    </View>
  );
}

function Stats() {
  const [ov, setOv] = useState(null);
  useEffect(() => {
    http.get("/stats/overview").then(setOv).catch(() => setOv(null));
  }, []);
  if (!ov) return (
    <View>
      <Text style={s.h1}>数据</Text>
      <Text style={s.dim}>加载中或未登录</Text>
    </View>
  );
  return (
    <View style={{ gap: 10 }}>
      <Text style={s.h1}>学习数据</Text>
      <View style={s.cardRow}>
        <Card label="做题" value={String(ov.totalQuestions)} />
        <Card label="正确率" value={`${Math.round((ov.accuracy ?? 0) * 100)}%`} />
        <Card label="错题" value={String(ov.wrongEntries)} />
      </View>
      <Text style={s.h2}>薄弱知识点</Text>
      {(ov.masteryWeak ?? []).slice(0, 8).map((m) => (
        <View key={m.kp_node_id} style={s.row}>
          <Text>KP #{String(m.kp_node_id).slice(-5)}</Text>
          <Text style={s.dim}>{m.mastery_display} 分 · {m.sample_count} 次</Text>
        </View>
      ))}
    </View>
  );
}

/** 我的（个人中心 v2）：头像（相册选择上传）/昵称/改密码 + 版本 + 退出。 */
function Me({ onLogout }) {
  const [ver, setVer] = useState(null);
  const [me, setMe] = useState(null);
  const [base, setBase] = useState("");
  const [nick, setNick] = useState("");
  const [msg, setMsg] = useState("");
  const [busy, setBusy] = useState(false);
  const [oldPw, setOldPw] = useState("");
  const [newPw, setNewPw] = useState("");

  const loadMe = () => http.get("/auth/me").then((m) => { setMe(m); setNick(m.nickname); }).catch(() => setMe(null));
  useEffect(() => {
    loadMe();
    getBase().then((b) => {
      setBase(b);
      fetch(b + "/version")
        .then((r) => r.json())
        .then(setVer)
        .catch(() => setVer(null));
    });
  }, []);
  // 头像是相对路径（/api/v1/avatar/...），需拼 API 基址
  const avatarUri = me?.avatarUrl && base ? base + me.avatarUrl : null;

  async function pickAvatar() {
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      setMsg("未授权访问相册");
      return;
    }
    const r = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ["images"],
      quality: 0.85,
      allowsMultipleSelection: false,
    });
    const asset = r.assets?.[0];
    if (r.canceled || !asset) return;
    setBusy(true);
    setMsg("");
    try {
      const name = asset.fileName || "avatar.jpg";
      const type = name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
      const res = await http.upload("/me/avatar", { uri: asset.uri, name, type });
      setMe({ ...me, avatarUrl: res.avatarUrl });
      setMsg("头像已更新");    } catch (e) {
      setMsg(e instanceof Error ? e.message : "上传失败");
    } finally {
      setBusy(false);
    }
  }

  async function saveNick() {
    setBusy(true);
    setMsg("");
    try {
      const next = await http.patch("/me", { nickname: nick.trim() });
      setMe(next);
      setMsg("昵称已保存");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "保存失败");
    } finally {
      setBusy(false);
    }
  }

  async function savePw() {
    setBusy(true);
    setMsg("");
    try {
      await http.put("/me/password", { oldPassword: oldPw, newPassword: newPw });
      setMsg("密码已修改（其他设备需重新登录）");
      setOldPw("");
      setNewPw("");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "修改失败");
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={{ gap: 14 }}>
      <Text style={s.h1}>我的</Text>

      {/* 头像 + 基本信息 */}
      <Pressable style={s.meCard} onPress={pickAvatar} disabled={busy}>
        <View style={s.avatarWrap}>
          {avatarUri ? (
            <Image source={{ uri: avatarUri }} style={s.avatar} />
          ) : (
            <View style={[s.avatar, s.avatarFallback]}>
              <Text style={s.avatarLetter}>{(me?.nickname || "?").slice(0, 1).toUpperCase()}</Text>
            </View>
          )}
          <Text style={s.avatarHint}>{busy ? "上传中…" : "点击换头像"}</Text>
        </View>
        <View style={{ flex: 1, gap: 4 }}>
          <Text style={{ fontSize: 17, fontWeight: "700" }}>{me?.nickname ?? "…"}</Text>
          <Text style={s.dim}>{me?.email ?? ""}</Text>
          <Text style={s.dim}>{me?.role === "USER" ? "普通用户" : me?.role ?? ""}</Text>
        </View>
      </Pressable>

      {/* 昵称 */}
      <View style={{ gap: 8 }}>
        <Text style={s.h2}>昵称</Text>
        <View style={{ flexDirection: "row", gap: 8 }}>
          <TextInput style={[s.input, { flex: 1 }]} value={nick} onChangeText={setNick} maxLength={32} />
          <Pressable style={[s.btn, { flex: 0 }]} onPress={saveNick} disabled={busy || !nick.trim() || nick.trim() === me?.nickname}>
            <Text style={s.btnText}>保存</Text>
          </Pressable>
        </View>
      </View>

      {/* 修改密码 */}
      <View style={{ gap: 8 }}>
        <Text style={s.h2}>修改密码</Text>
        <TextInput style={s.input} placeholder="原密码" value={oldPw} onChangeText={setOldPw} secureTextEntry />
        <TextInput style={s.input} placeholder="新密码（至少 8 位）" value={newPw} onChangeText={setNewPw} secureTextEntry />
        <Pressable style={[s.btn, { flex: 0 }]} onPress={savePw} disabled={busy || !oldPw || newPw.length < 8}>
          <Text style={s.btnText}>修改密码</Text>
        </Pressable>
      </View>

      {msg ? <Text style={s.dim}>{msg}</Text> : null}

      {ver && (
        <Text style={s.dim}>
          v{ver.version} · {String(ver.commit).slice(0, 8)} · {ver.buildTime} · {ver.environment}
        </Text>
      )}
      <Pressable
        style={[s.btn, s.btnWarn]}
        onPress={async () => {
          await setToken(null);
          onLogout();
        }}
      >
        <Text style={s.btnText}>退出登录</Text>
      </Pressable>
    </View>
  );
}

function Card({ label, value }) {
  return (
    <View style={s.card}>
      <Text style={s.dim}>{label}</Text>
      <Text style={s.cardValue}>{value}</Text>
    </View>
  );
}

const s = StyleSheet.create({
  root: { flex: 1, backgroundColor: "#fff", paddingTop: 32 },
  body: { flex: 1 },
  tabbar: { flexDirection: "row", borderTopWidth: 1, borderTopColor: "#eee", paddingBottom: 144, backgroundColor: "#fff" },
  tab: { flex: 1, alignItems: "center", paddingVertical: 10 },
  tabText: { color: "#888" },
  tabActive: { color: "#1677ff", fontWeight: "700" },
  h1: { fontSize: 22, fontWeight: "700" },
  h2: { fontSize: 17, fontWeight: "600", marginTop: 6 },
  dim: { color: "#999", fontSize: 13 },
  text: { fontSize: 16, lineHeight: 26 },
  input: { borderWidth: 1, borderColor: "#d9d9d9", borderRadius: 8, padding: 12, fontSize: 15 },
  btn: { backgroundColor: "#1677ff", borderRadius: 8, paddingVertical: 12, alignItems: "center", flex: 1 },
  btnWarn: { backgroundColor: "#cf1322" },
  btnText: { color: "#fff", fontSize: 15 },
  stem: { borderWidth: 1, borderColor: "#eee", borderRadius: 8, padding: 12, gap: 6 },
  option: { borderWidth: 1, borderColor: "#d9d9d9", borderRadius: 8, padding: 12 },
  optionPicked: { borderColor: "#1677ff", backgroundColor: "#e6f4ff" },
  cardRow: { flexDirection: "row", gap: 8 },
  card: { flex: 1, borderWidth: 1, borderColor: "#eee", borderRadius: 8, padding: 10, alignItems: "center" },
  cardValue: { fontSize: 20, fontWeight: "700" },
  row: { flexDirection: "row", justifyContent: "space-between", paddingVertical: 8, borderBottomWidth: 1, borderBottomColor: "#f5f5f5" },
  /* 个人中心 */
  meCard: { flexDirection: "row", gap: 14, alignItems: "center", borderWidth: 1, borderColor: "#eee", borderRadius: 12, padding: 14, backgroundColor: "#fff" },
  avatarWrap: { alignItems: "center", gap: 6 },
  avatar: { width: 72, height: 72, borderRadius: 36 },
  avatarFallback: { backgroundColor: "#ecf0fa", justifyContent: "center", alignItems: "center" },
  avatarLetter: { fontSize: 26, fontWeight: "700", color: "#3a58c5" },
  avatarHint: { fontSize: 11, color: "#999" },
});
