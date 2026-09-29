/**
 * YanXi Android v1（48.P12：26.2 信息架构——底部 Tab / 单题流 / Sheet 解析为 Web 子集）。
 * Tab：首页 / 训练 / 错题 / 数据 / 我的。在线模式（离线 P13）。
 * 公式渲染：WebView 复用 Web KaTeX 渲染结果（RN 原生 Text 降级显示 LaTeX 源码——保真红线不丢内容）。
 */
import { useEffect, useState } from "react";
import { Alert, FlatList, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { StatusBar } from "expo-status-bar";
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

function Me({ onLogout }) {
  const [ver, setVer] = useState(null);
  useEffect(() => {
    getBase().then((b) =>
      fetch(b + "/version")
        .then((r) => r.json())
        .then(setVer)
        .catch(() => setVer(null)),
    );
  }, []);
  return (
    <View style={{ gap: 12 }}>
      <Text style={s.h1}>我的</Text>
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
});
