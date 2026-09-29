/**
 * 研析 YanXi · Android v2（纸墨设计系统 + 动效体系）
 * Tab：首页 / 训练 / 错题 / 数据 / 我的。在线模式（离线 P13）。
 * 公式渲染：WebView 复用 Web KaTeX 结果（RN 原生 Text 降级显示 LaTeX 源码——保真红线不丢内容）。
 * v2 视觉：暖纸底/卡片阴影/交错入场/按压缩放/浮动 Tab 栏/环形进度。
 */
import { useEffect, useRef, useState } from "react";
import { Alert, Image, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { StatusBar } from "expo-status-bar";
import { LinearGradient } from "expo-linear-gradient";
import { Ionicons } from "@expo/vector-icons";
import * as ImagePicker from "expo-image-picker";
import { http, getToken, setToken, getBase } from "./api";
import { C, R, SHADOW, STAGGER } from "./theme";
import { FadeIn, TouchableScale, ProgressRing, Card, Badge, SectionTitle, PrimaryButton } from "./components/ui";
import { TabBar } from "./components/TabBar";

export default function App() {
  const [tab, setTab] = useState("home");
  const [token, setTok] = useState(null);
  const [dueCount, setDueCount] = useState(0);
  useEffect(() => {
    getToken().then(setTok);
    getBase().then((b) => { global.__base = b; });
  }, []);
  // TodoCard 等深层组件的切 Tab 通道
  useEffect(() => {
    global.__nav = setTab;
  }, []);
  // 待复习角标（登录后拉一次）
  useEffect(() => {
    if (token) {
      http.get("/wrongbook/today-review").then((d) => setDueCount(Array.isArray(d) ? d.length : 0)).catch(() => {});
    } else {
      setDueCount(0);
    }
  }, [token]);
  return (
    <View style={s.root}>
      <StatusBar style="dark" />
      <ScrollView style={s.body} contentContainerStyle={{ padding: 16, paddingBottom: 120 }} showsVerticalScrollIndicator={false}>
        {!token ? (
          <Login onDone={(t) => { setTok(t); setTab("home"); }} />
        ) : (
          <>
            <Screen key={tab}>{tab === "home" ? <Home /> : tab === "train" ? <Train /> : tab === "wrong" ? <WrongBook /> : tab === "stats" ? <Stats /> : <Me onLogout={() => setTok(null)} />}</Screen>
          </>
        )}
      </ScrollView>
      {token ? <TabBar active={tab} onChange={setTab} badges={{ due: dueCount }} /> : null}
    </View>
  );
}

/** 切 Tab 时重挂载 → 触发交错入场动效。 */
function Screen({ children }) {
  return <View>{children}</View>;
}

/* ===================== 登录 ===================== */

function Login({ onDone }) {
  const [email, setEmail] = useState("");
  const [pass, setPass] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState("");
  const login = async () => {
    setBusy(true);
    setErr("");
    try {
      const r = await http.post("/auth/login", { email, password: pass });
      await setToken(r.accessToken);
      onDone(r.accessToken);
    } catch (e) {
      setErr(e instanceof Error ? e.message : "登录失败");
    } finally {
      setBusy(false);
    }
  };
  return (
    <View style={{ gap: 18, paddingTop: 36 }}>
      <FadeIn delay={0}>
        <LinearGradient colors={C.gradHero} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={s.brandHero}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
            <Text style={s.brandMark}>研析</Text>
            <View style={s.seal} />
          </View>
          <Text style={s.brandSlogan}>考研真题智能训练平台</Text>
          <Text style={s.brandPoints}>原卷题库 · 逐题批改 · SM-2 间隔复习 · 掌握度画像</Text>
        </LinearGradient>
      </FadeIn>
      <FadeIn delay={STAGGER * 2}>
        <Card style={{ gap: 12 }}>
          <View style={{ gap: 6 }}>
            <Text style={s.label}>邮箱</Text>
            <TextInput style={s.input} placeholder="you@example.com" value={email} onChangeText={setEmail} autoCapitalize="none" keyboardType="email-address" placeholderTextColor={C.inkFaint} />
          </View>
          <View style={{ gap: 6 }}>
            <Text style={s.label}>密码</Text>
            <TextInput style={s.input} placeholder="输入密码" value={pass} onChangeText={setPass} secureTextEntry placeholderTextColor={C.inkFaint} />
          </View>
          {err ? <Text style={{ color: C.danger, fontSize: 13 }}>{err}</Text> : null}
          <PrimaryButton title={busy ? "登录中…" : "登 录"} onPress={login} disabled={busy || !email || !pass} />
          <Text style={{ textAlign: "center", fontSize: 12, color: C.inkFaint }}>注册请前往网页版 login 页 · 数据多端同步</Text>
        </Card>
      </FadeIn>
    </View>
  );
}

/* ===================== 首页 ===================== */

function Home() {
  const [data, setData] = useState(null);
  const [me, setMe] = useState(null);
  useEffect(() => {
    http.get("/stats/overview").then(setData).catch(() => setData(null));
    http.get("/auth/me").then(setMe).catch(() => setMe(null));
  }, []);
  const acc = data ? Math.round((data.accuracy ?? 0) * 100) : 0;
  const hour = new Date().getHours();
  const greet = hour < 6 ? "夜深了" : hour < 12 ? "早上好" : hour < 18 ? "下午好" : "晚上好";
  return (
    <View style={{ gap: 16 }}>
      {/* 问候 + 渐变数据卡 */}
      <FadeIn delay={0}>
        <LinearGradient colors={C.gradHero} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={s.hero}>
          <View style={{ flexDirection: "row", alignItems: "center" }}>
            <View style={{ flex: 1 }}>
              <Text style={{ color: "rgba(255,253,248,0.85)", fontSize: 13 }}>{greet}，继续加油</Text>
              <Text style={{ color: "#FFFDF8", fontSize: 22, fontWeight: "800", marginTop: 2 }}>
                {me?.nickname ?? "研析学员"}
              </Text>
            </View>
            {me?.avatarUrl ? (
              <Image source={{ uri: (global.__base || "") + me.avatarUrl }} style={s.heroAvatar} />
            ) : (
              <View style={[s.heroAvatar, { backgroundColor: "rgba(255,253,248,0.25)", alignItems: "center", justifyContent: "center" }]}>
                <Text style={{ color: "#FFFDF8", fontSize: 18, fontWeight: "800" }}>
                  {(me?.nickname || "研")[0]}
                </Text>
              </View>
            )}
          </View>
          <View style={s.heroStats}>
            <View style={s.heroStat}>
              <Text style={s.heroNum}>{data?.totalQuestions ?? "—"}</Text>
              <Text style={s.heroCap}>累计做题</Text>
            </View>
            <View style={{ width: 1, backgroundColor: "rgba(255,253,248,0.25)" }} />
            <View style={s.heroStat}>
              <Text style={s.heroNum}>{acc}%</Text>
              <Text style={s.heroCap}>正确率</Text>
            </View>
            <View style={{ width: 1, backgroundColor: "rgba(255,253,248,0.25)" }} />
            <View style={s.heroStat}>
              <Text style={s.heroNum}>{data?.todayReviewCount ?? "—"}</Text>
              <Text style={s.heroCap}>今日待复习</Text>
            </View>
          </View>
        </LinearGradient>
      </FadeIn>

      <FadeIn delay={STAGGER}>
        <SectionTitle title="今日要务" />
        <View style={{ flexDirection: "row", gap: 10 }}>
          <TodoCard delay={STAGGER * 1} icon="repeat" tone="seal" title={`待复习 ${data?.todayReviewCount ?? 0} 题`} sub="SM-2 间隔到期" tab="wrong" />
          <TodoCard delay={STAGGER * 2} icon="flash" tone="primary" title="来一组真题" sub="数一/二/三·408" tab="train" />
        </View>
      </FadeIn>

      <FadeIn delay={STAGGER * 3}>
        <SectionTitle title="学习概览" />
        <Card style={{ flexDirection: "row", alignItems: "center", gap: 14 }}>
          <ProgressRing size={88} stroke={9} ratio={acc / 100} label={`${acc}%`} sub="正确率" color="#FFFDF8" track="rgba(255,253,248,0)" />
          <View style={{ flex: 1, gap: 8 }}>
            <Meter label="错题档案" value={data?.wrongEntries ?? 0} max={Math.max(data?.wrongEntries ?? 1, 10)} tone="danger" />
            <Meter label="未掌握" value={data?.unmasteredCount ?? 0} max={Math.max(data?.unmasteredCount ?? 1, 10)} tone="warning" />
            <Meter label="累计学习" value={data?.totalStudyMs ? Math.round(data.totalStudyMs / 60000) : 0} max={Math.max(data?.totalStudyMs ? Math.round(data.totalStudyMs / 60000) : 1, 120)} tone="success" unit="分" />
          </View>
        </Card>
      </FadeIn>
    </View>
  );
}

function TodoCard({ delay, icon, tone, title, sub, tab }) {
  const tones = { seal: { bg: "#F7E8E2", fg: C.seal }, primary: { bg: C.primarySoft, fg: C.primary } };
  const t = tones[tone];
  return (
    <FadeIn delay={delay} style={{ flex: 1 }}>
      <TouchableScale onPress={() => global.__nav?.(tab)} style={[s.todoCard, { backgroundColor: t.bg }]}>
        <Ionicons name={icon} size={20} color={t.fg} />
        <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink, marginTop: 8 }}>{title}</Text>
        <Text style={{ fontSize: 12, color: C.inkSoft, marginTop: 2 }}>{sub}</Text>
      </TouchableScale>
    </FadeIn>
  );
}

function Meter({ label, value, max, tone, unit = "" }) {
  const colors = { danger: C.danger, warning: C.warning, success: C.success };
  return (
    <View style={{ gap: 4 }}>
      <View style={{ flexDirection: "row", justifyContent: "space-between" }}>
        <Text style={{ fontSize: 12, color: C.inkSoft }}>{label}</Text>
        <Text style={{ fontSize: 12, color: C.ink, fontWeight: "600" }}>{value}{unit}</Text>
      </View>
      <View style={{ height: 6, borderRadius: 4, backgroundColor: C.bgDeep, overflow: "hidden" }}>
        <View style={{ height: 6, borderRadius: 4, width: `${Math.min(100, (value / max) * 100)}%`, backgroundColor: colors[tone] }} />
      </View>
    </View>
  );
}

/* ===================== 训练 ===================== */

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
      <View style={{ gap: 14 }}>
        <FadeIn delay={0}>
          <SectionTitle title="原卷训练" />
          <Card style={{ gap: 12 }}>
            <Text style={{ fontSize: 13, color: C.inkSoft }}>输入试卷 ID 按原卷顺序开练（专项/随机入口随后续迭代）。</Text>
            <TextInput style={s.input} placeholder="试卷 ID（如 90001）" value={paperId} onChangeText={setPaperId} keyboardType="number-pad" placeholderTextColor={C.inkFaint} />
            <PrimaryButton title="开始训练" onPress={open} disabled={!paperId} />
          </Card>
        </FadeIn>
        <FadeIn delay={STAGGER * 2}>
          <Card deep style={{ gap: 6 }}>
            <Text style={{ fontSize: 12, color: C.inkFaint }}>提示：试卷 ID 在后台「试卷」页查看；金集夹具卷 8001-8003。</Text>
          </Card>
        </FadeIn>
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
    <View style={{ gap: 12 }}>
      <FadeIn delay={0}>
        <View style={{ flexDirection: "row", alignItems: "center" }}>
          <Text style={{ fontSize: 17, fontWeight: "800", color: C.ink, flex: 1 }}>
            第 {sessions.idx + 1}/{sessions.questions.length} 题
          </Text>
          <Badge text={`卷 ${sessions.id}`} tone="primary" />
        </View>
      </FadeIn>
      <FadeIn delay={STAGGER}>
        <Card>{<QuestionBody view={q} />}</Card>
      </FadeIn>
      <FadeIn delay={STAGGER * 2} style={{ gap: 8 }}>
        {(q.snapshot.options ?? []).map((opt) => {
          const picked = sessions.answers[q.instanceId] === opt.key;
          return (
            <TouchableScale
              key={opt.key}
              onPress={() => {
                setSessions({ ...sessions, answers: { ...sessions.answers, [q.instanceId]: opt.key } });
                http.post(`/sessions/${sessions.id}/answers`, { instanceId: q.instanceId, answer: opt.key, dwellMs: 3000 }).catch(() => {});
              }}
              style={[s.option, picked && s.optionPicked]}
            >
              <View style={[s.optionKey, picked && { backgroundColor: C.primary, borderColor: C.primary }]}>
                <Text style={{ color: picked ? "#FFFDF8" : C.inkSoft, fontWeight: "700", fontSize: 13 }}>{opt.key}</Text>
              </View>
              <Text style={{ flex: 1, color: C.ink, fontSize: 14 }}>
                {(opt.blocks ?? []).map((b) => b.text ?? b.latex ?? "").join(" ")}
              </Text>
            </TouchableScale>
          );
        })}
      </FadeIn>
      <FadeIn delay={STAGGER * 3} style={{ flexDirection: "row", gap: 8 }}>
        <PrimaryButton title="上一题" onPress={() => setSessions({ ...sessions, idx: sessions.idx - 1 })} disabled={sessions.idx === 0} style={{ flex: 1 }} />
        <PrimaryButton title="下一题" onPress={() => setSessions({ ...sessions, idx: sessions.idx + 1 })} disabled={sessions.idx >= sessions.questions.length - 1} style={{ flex: 1 }} />
        <PrimaryButton title="交卷" tone="seal" onPress={submit} style={{ flex: 1 }} />
      </FadeIn>
    </View>
  );
}

/** 单题流内容：公式块显示 LaTeX 源码（保真不丢内容；KaTeX WebView 渲染随后续迭代）。 */
function QuestionBody({ view }) {
  return (
    <View style={{ gap: 8 }}>
      {(view.snapshot.contentBlocks ?? []).map((b, i) => (
        <Text key={i} style={{ fontSize: 15, lineHeight: 26, color: C.ink }}>
          {b.text ?? (b.latex ? `[公式] ${b.latex}` : b.type === "image" ? "[公式图·点击放大见 Web 版]" : "")}
        </Text>
      ))}
    </View>
  );
}

/* ===================== 错题本 ===================== */

function WrongBook() {
  const [rows, setRows] = useState(null);
  const [due, setDue] = useState(null);
  useEffect(() => {
    http.get("/wrongbook?size=30").then(setRows).catch(() => setRows([]));
    http.get("/wrongbook/today-review").then(setDue).catch(() => setDue([]));
  }, []);
  const startReview = async (ids) => {
    try {
      const created = await http.post("/wrongbook/review-session", ids ? { questionIds: ids } : {});
      await http.post(`/sessions/${created.sessionId}/start`);
      Alert.alert("复习已开始", "请在训练页继续作答");
    } catch (e) {
      Alert.alert("创建失败", e.message);
    }
  };
  return (
    <View style={{ gap: 14 }}>
      <FadeIn delay={0}>
        <Card style={{ gap: 12, borderLeftWidth: 4, borderLeftColor: C.primary }}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
            <View style={{ width: 36, height: 36, borderRadius: 12, backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" }}>
              <Ionicons name="time" size={18} color={C.primary} />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={{ fontSize: 15, fontWeight: "700", color: C.ink }}>今日待复习</Text>
              <Text style={{ fontSize: 12, color: C.inkSoft }}>{due ? `${due.length} 题到期` : "加载中…"}</Text>
            </View>
            {due?.length > 0 ? <PrimaryButton title="开始复习" onPress={() => startReview()} style={{ paddingHorizontal: 16, paddingVertical: 8 }} /> : null}
          </View>
        </Card>
      </FadeIn>
      <FadeIn delay={STAGGER * 2}>
        <SectionTitle title="错题档案" action={<Text style={{ fontSize: 12, color: C.inkFaint }}>{rows?.length ?? 0} 条</Text>} />
        {(rows ?? []).length === 0 ? (
          <Card deep style={{ alignItems: "center", padding: 28, gap: 6 }}>
            <Text style={{ fontSize: 28, color: C.inkFaint, fontFamily: "serif" }}>赞</Text>
            <Text style={{ color: C.inkSoft, fontSize: 13 }}>暂无错题——保持全对也不错</Text>
          </Card>
        ) : (
          <View style={{ gap: 8 }}>
            {rows.map((e, i) => (
              <FadeIn key={e.question_id} delay={STAGGER * 2 + i * 40}>
                <Card style={{ flexDirection: "row", alignItems: "center", gap: 10, padding: 12 }}>
                  <Text style={{ fontSize: 12, color: C.inkFaint, fontFamily: "monospace" }}>#{String(e.question_id).slice(-6)}</Text>
                  <View style={{ flex: 1, flexDirection: "row", gap: 6 }}>
                    <Badge text={`错 ${e.wrong_count} 次`} tone="danger" />
                    {e.consecutive_wrong >= 2 ? <Badge text="连错" tone="seal" /> : null}
                  </View>
                  <Badge text={e.status === "MASTERED" ? "已掌握" : "未掌握"} tone={e.status === "MASTERED" ? "success" : "warning"} />
                  <TouchableScale onPress={() => startReview([e.question_id])} style={{ paddingHorizontal: 12, paddingVertical: 6, borderRadius: R.pill, backgroundColor: C.primarySoft }}>
                    <Text style={{ color: C.primary, fontSize: 12, fontWeight: "700" }}>重练</Text>
                  </TouchableScale>
                </Card>
              </FadeIn>
            ))}
          </View>
        )}
      </FadeIn>
    </View>
  );
}

/* ===================== 数据 ===================== */

function Stats() {
  const [ov, setOv] = useState(null);
  useEffect(() => {
    http.get("/stats/overview").then(setOv).catch(() => setOv(null));
  }, []);
  if (!ov) {
    return (
      <Card deep style={{ alignItems: "center", padding: 32, gap: 8, marginTop: 20 }}>
        <Text style={{ fontSize: 13, color: C.inkSoft }}>加载中或未登录</Text>
      </Card>
    );
  }
  const acc = Math.round((ov.accuracy ?? 0) * 100);
  const daily = (ov.recentDaily ?? []).slice().reverse();
  const maxC = Math.max(1, ...daily.map((d) => d.questions_count));
  return (
    <View style={{ gap: 14 }}>
      <FadeIn delay={0}>
        <SectionTitle title="总览" />
        <View style={{ flexDirection: "row", gap: 10 }}>
          <StatChip delay={STAGGER} value={ov.totalQuestions} label="累计做题" icon="checkmark-circle" />
          <StatChip delay={STAGGER * 2} value={`${acc}%`} label="正确率" icon="target" />
          <StatChip delay={STAGGER * 3} value={ov.todayReviewCount} label="待复习" icon="repeat" />
        </View>
      </FadeIn>
      <FadeIn delay={STAGGER * 2}>
        <Card style={{ alignItems: "center", gap: 10 }}>
          <ProgressRing size={110} stroke={11} ratio={acc / 100} label={`${acc}%`} sub="总正确率" />
          <Text style={{ fontSize: 12, color: C.inkSoft }}>错题 {ov.wrongEntries} · 未掌握 {ov.unmasteredCount}</Text>
        </Card>
      </FadeIn>
      <FadeIn delay={STAGGER * 3}>
        <SectionTitle title="近 30 天" />
        <Card style={{ gap: 8 }}>
          {daily.length === 0 ? (
            <Text style={{ color: C.inkSoft, fontSize: 13, textAlign: "center", padding: 12 }}>暂无记录——做完第一组训练后这里会出现轨迹</Text>
          ) : (
            <View style={{ flexDirection: "row", alignItems: "flex-end", gap: 3, height: 90 }}>
              {daily.map((d, i) => (
                <View key={d.stat_date} style={{ flex: 1, justifyContent: "flex-end" }}>
                  <View style={{ height: Math.max(3, (d.questions_count / maxC) * 90), borderRadius: 3, backgroundColor: i === daily.length - 1 ? C.primary : C.primarySoft, borderWidth: 1, borderColor: "rgba(58,88,197,0.25)" }} />
                </View>
              ))}
            </View>
          )}
          <Text style={{ fontSize: 10, color: C.inkFaint }}>柱高 = 当日做题数</Text>
        </Card>
      </FadeIn>
      <FadeIn delay={STAGGER * 4}>
        <SectionTitle title="薄弱知识点" />
        <Card style={{ gap: 10 }}>
          {(ov.masteryWeak ?? []).slice(0, 6).length === 0 ? (
            <Text style={{ color: C.inkSoft, fontSize: 13 }}>样本不足（每个知识点至少 3 次作答）</Text>
          ) : (
            (ov.masteryWeak ?? []).slice(0, 6).map((m) => (
              <View key={m.kp_node_id} style={{ gap: 4 }}>
                <View style={{ flexDirection: "row", justifyContent: "space-between" }}>
                  <Text style={{ fontSize: 13, color: C.ink }}>KP #{String(m.kp_node_id).slice(-5)}</Text>
                  <Text style={{ fontSize: 12, color: C.inkSoft }}>{m.mastery_display} 分 · {m.sample_count} 次</Text>
                </View>
                <View style={{ height: 6, borderRadius: 4, backgroundColor: C.bgDeep, overflow: "hidden" }}>
                  <View style={{ height: 6, borderRadius: 4, width: `${Math.min(100, m.mastery_display)}%`, backgroundColor: C.danger }} />
                </View>
              </View>
            ))
          )}
        </Card>
      </FadeIn>
    </View>
  );
}

function StatChip({ delay, value, label, icon }) {
  return (
    <FadeIn delay={delay} style={{ flex: 1 }}>
      <Card style={{ alignItems: "center", gap: 4, paddingVertical: 14 }}>
        <Ionicons name={icon} size={18} color={C.primary} />
        <Text style={{ fontSize: 19, fontWeight: "800", color: C.ink }}>{value}</Text>
        <Text style={{ fontSize: 11, color: C.inkSoft }}>{label}</Text>
      </Card>
    </FadeIn>
  );
}

/* ===================== 我的 ===================== */

/** 我的（个人中心）：头像（相册选择上传）/昵称/改密码 + 版本 + 退出。 */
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
      global.__base = b;
      setBase(b);
      fetch(b + "/version").then((r) => r.json()).then(setVer).catch(() => setVer(null));
    });
  }, []);
  const avatarUri = me?.avatarUrl && base ? base + me.avatarUrl : null;

  async function pickAvatar() {
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      setMsg("未授权访问相册");
      return;
    }
    const r = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ["images"], quality: 0.85, allowsMultipleSelection: false });
    const asset = r.assets?.[0];
    if (r.canceled || !asset) return;
    setBusy(true);
    setMsg("");
    try {
      const name = asset.fileName || "avatar.jpg";
      const type = name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
      const res = await http.upload("/me/avatar", { uri: asset.uri, name, type });
      setMe({ ...me, avatarUrl: res.avatarUrl });
      setMsg("头像已更新");
    } catch (e) {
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
      <FadeIn delay={0}>
        <Card style={{ flexDirection: "row", gap: 14, alignItems: "center" }}>
          <TouchableScale onPress={pickAvatar} disabled={busy}>
            <View>
              {avatarUri ? (
                <Image source={{ uri: avatarUri }} style={s.avatar} />
              ) : (
                <View style={[s.avatar, { backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" }]}>
                  <Text style={{ fontSize: 26, fontWeight: "800", color: C.primary }}>{(me?.nickname || "?")[0].toUpperCase()}</Text>
                </View>
              )}
              <View style={s.avatarHint}>
                <Text style={{ color: "#FFFDF8", fontSize: 10 }}>{busy ? "…" : "换"}</Text>
              </View>
            </View>
          </TouchableScale>
          <View style={{ flex: 1, gap: 3 }}>
            <Text style={{ fontSize: 18, fontWeight: "800", color: C.ink }}>{me?.nickname ?? "…"}</Text>
            <Text style={{ fontSize: 12, color: C.inkSoft }}>{me?.email ?? ""}</Text>
            <View style={{ flexDirection: "row", gap: 6, marginTop: 2 }}>
              <Badge text={me?.role === "USER" ? "普通用户" : me?.role ?? ""} tone="primary" />
              <Badge text="纸墨 v2" tone="seal" />
            </View>
          </View>
        </Card>
      </FadeIn>

      <FadeIn delay={STAGGER * 2}>
        <Card style={{ gap: 10 }}>
          <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>昵称</Text>
          <View style={{ flexDirection: "row", gap: 8 }}>
            <TextInput style={[s.input, { flex: 1 }]} value={nick} onChangeText={setNick} maxLength={32} placeholderTextColor={C.inkFaint} />
            <PrimaryButton title="保存" onPress={saveNick} disabled={busy || !nick.trim() || nick.trim() === me?.nickname} style={{ paddingHorizontal: 20 }} />
          </View>
        </Card>
      </FadeIn>

      <FadeIn delay={STAGGER * 3}>
        <Card style={{ gap: 10 }}>
          <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>修改密码</Text>
          <TextInput style={s.input} placeholder="原密码" value={oldPw} onChangeText={setOldPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <TextInput style={s.input} placeholder="新密码（至少 8 位）" value={newPw} onChangeText={setNewPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <PrimaryButton title="修改密码" onPress={savePw} disabled={busy || !oldPw || newPw.length < 8} />
        </Card>
      </FadeIn>

      {msg ? (
        <FadeIn delay={0}>
          <Card deep style={{ padding: 10 }}>
            <Text style={{ fontSize: 13, color: C.inkSoft }}>{msg}</Text>
          </Card>
        </FadeIn>
      ) : null}

      {ver ? (
        <FadeIn delay={STAGGER * 4}>
          <Text style={{ fontSize: 11, color: C.inkFaint, textAlign: "center" }}>
            v{ver.version} · {String(ver.commit).slice(0, 8)} · {ver.environment}
          </Text>
        </FadeIn>
      ) : null}
      <FadeIn delay={STAGGER * 5}>
        <PrimaryButton title="退出登录" tone="seal" onPress={async () => { await setToken(null); onLogout(); }} />
      </FadeIn>
    </View>
  );
}

/* ===================== 基础样式 ===================== */

const s = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  body: { flex: 1 },
  brandHero: { borderRadius: R.xl, padding: 26, gap: 8, ...SHADOW.float },
  brandMark: { color: "#FFFDF8", fontSize: 40, fontWeight: "800", letterSpacing: 6 },
  seal: { width: 10, height: 10, borderRadius: 3, backgroundColor: "#E8A590", transform: [{ rotate: "45deg" }] },
  brandSlogan: { color: "rgba(255,253,248,0.9)", fontSize: 15, marginTop: 6 },
  brandPoints: { color: "rgba(255,253,248,0.6)", fontSize: 12, marginTop: 2 },
  hero: { borderRadius: R.xl, padding: 20, gap: 16, ...SHADOW.float },
  heroAvatar: { width: 52, height: 52, borderRadius: 26 },
  heroStats: { flexDirection: "row", alignItems: "center", backgroundColor: "rgba(255,253,248,0.14)", borderRadius: R.lg, paddingVertical: 12 },
  heroStat: { flex: 1, alignItems: "center", gap: 2 },
  heroNum: { color: "#FFFDF8", fontSize: 21, fontWeight: "800" },
  heroCap: { color: "rgba(255,253,248,0.75)", fontSize: 11 },
  label: { fontSize: 12, color: C.inkSoft, fontWeight: "600" },
  input: { borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 12, fontSize: 15, color: C.ink, backgroundColor: "#FFFDF8" },
  option: { flexDirection: "row", gap: 10, alignItems: "center", borderWidth: 1.5, borderColor: C.line, borderRadius: R.md, padding: 12, backgroundColor: "#FFFDF8" },
  optionPicked: { borderColor: C.primary, backgroundColor: C.primarySoft },
  optionKey: { width: 26, height: 26, borderRadius: 13, borderWidth: 1.5, borderColor: C.line, alignItems: "center", justifyContent: "center" },
  avatar: { width: 72, height: 72, borderRadius: 36 },
  avatarHint: { position: "absolute", right: 0, bottom: 0, backgroundColor: C.primary, borderRadius: 11, width: 22, height: 22, alignItems: "center", justifyContent: "center", borderWidth: 2, borderColor: "#FFFDF8" },
  todoCard: { borderRadius: R.lg, padding: 14, flex: 1, borderWidth: 1, borderColor: "rgba(62,68,110,0.05)", backgroundColor: C.primarySoft },
});
