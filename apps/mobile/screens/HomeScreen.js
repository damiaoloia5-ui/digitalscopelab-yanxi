/**
 * 首页屏（与 Web 训练台对齐）：
 * 渐变问候卡 + 今日要务 + 快速开始（模式+科目）+ 学习概览 + 最近训练（继续/结果）。
 */
import { useEffect, useState } from "react";
import { Alert, Image, StyleSheet, Text, View } from "react-native";
import { LinearGradient } from "expo-linear-gradient";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R, SHADOW, STAGGER } from "../theme";
import { Badge, Card, CardSkeleton, FadeIn, PrimaryButton, ProgressRing, SectionTitle, Segmented, TouchableScale } from "../components/ui";

const MODE_LABEL = { SPECIAL: "专项", CUSTOM: "自定义", RANDOM: "随机", REVIEW: "复习", WEAKNESS: "薄弱", MOCK: "模考", PAPER: "原卷" };
const STATUS_LABEL = { CREATED: { label: "未开始", tone: "neutral" }, RUNNING: { label: "进行中", tone: "primary" }, PAUSED: { label: "已暂停", tone: "warning" }, SUBMITTED: { label: "已交卷", tone: "success" } };

export function HomeScreen({ refreshKey, onStartSession, onOpenSessionResult, onNav }) {
  const [data, setData] = useState(null);
  const [me, setMe] = useState(null);
  const [sessions, setSessions] = useState(null);
  const [schemes, setSchemes] = useState([]);
  const [schemeId, setSchemeId] = useState(null);
  const [mode, setMode] = useState("SPECIAL");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    http.get("/stats/overview").then(setData).catch(() => setData(null));
    http.get("/auth/me").then(setMe).catch(() => setMe(null));
    http.get("/sessions?page=1").then((s) => setSessions(Array.isArray(s) ? s : [])).catch(() => setSessions([]));
    http.get("/exams").then(async (exams) => {
      const all = await Promise.all(exams.map((e) => http.get(`/exams/${e.id}/schemes`).catch(() => [])));
      const flat = all.flat();
      setSchemes(flat);
      setSchemeId((prev) => prev ?? flat.find((s) => s.name.includes("数学一"))?.id ?? flat[0]?.id ?? null);
    }).catch(() => setSchemes([]));
  }, [refreshKey]);

  async function startTraining() {
    setBusy(true);
    try {
      const created = await http.post("/sessions", { mode, schemeId });
      await http.post(`/sessions/${created.sessionId}/start`);
      onStartSession(String(created.sessionId));
    } catch (e) {
      Alert.alert("创建失败", e.message);
    } finally {
      setBusy(false);
    }
  }

  const acc = data ? Math.round((data.accuracy ?? 0) * 100) : 0;
  const hour = new Date().getHours();
  const greet = hour < 6 ? "夜深了" : hour < 12 ? "早上好" : hour < 18 ? "下午好" : "晚上好";
  const now = new Date();
  const dateLine = `${now.getMonth() + 1}月${now.getDate()}日 ${["周日","周一","周二","周三","周四","周五","周六"][now.getDay()]}`;
  return (
    <View style={{ gap: 16 }}>
      <FadeIn delay={0}>
        <LinearGradient colors={C.gradHero} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={st.hero}>
          <View style={{ flexDirection: "row", alignItems: "center" }}>
            <View style={{ flex: 1 }}>
              <Text style={{ color: "rgba(255,253,248,0.78)", fontSize: 12, letterSpacing: 0.4 }}>
                {dateLine} · {greet}
              </Text>
              <Text style={{ color: "#FFFDF8", fontSize: 23, fontWeight: "800", marginTop: 3, letterSpacing: 0.3 }}>
                {me?.nickname ?? "研析学员"}
              </Text>
            </View>
            {me?.avatarUrl ? (
              <Image source={{ uri: (global.__base || "") + me.avatarUrl }} style={st.heroAvatar} />
            ) : (
              <View style={[st.heroAvatar, { backgroundColor: "rgba(255,253,248,0.25)", alignItems: "center", justifyContent: "center" }]}>
                <Text style={{ color: "#FFFDF8", fontSize: 18, fontWeight: "800" }}>{(me?.nickname || "研")[0]}</Text>
              </View>
            )}
          </View>
          <View style={st.heroStats}>
            <View style={st.heroStat}>
              <Text style={st.heroNum}>{data?.totalQuestions ?? "—"}</Text>
              <Text style={st.heroCap}>累计做题</Text>
            </View>
            <View style={{ width: 1, backgroundColor: "rgba(255,253,248,0.25)" }} />
            <View style={st.heroStat}>
              <Text style={st.heroNum}>{acc}%</Text>
              <Text style={st.heroCap}>正确率</Text>
            </View>
            <View style={{ width: 1, backgroundColor: "rgba(255,253,248,0.25)" }} />
            <View style={st.heroStat}>
              <Text style={st.heroNum}>{data?.todayReviewCount ?? "—"}</Text>
              <Text style={st.heroCap}>今日待复习</Text>
            </View>
          </View>
        </LinearGradient>
      </FadeIn>

      <FadeIn delay={STAGGER}>
        <SectionTitle title="今日要务" />
        <View style={{ flexDirection: "row", gap: 10 }}>
          <TodoCard icon="repeat" tone="seal" title={`待复习 ${data?.todayReviewCount ?? 0} 题`} sub="SM-2 间隔到期" onPress={() => onNav("wrong")} />
          <TodoCard icon="flash" tone="primary" title="来一组真题" sub="数一/二/三·408" onPress={() => onNav("train")} />
        </View>
      </FadeIn>

      <FadeIn delay={STAGGER * 2}>
        <SectionTitle title="快速开始" />
        {!data ? <CardSkeleton lines={3} /> : (
        <Card style={{ gap: 12 }}>
          <Segmented
            options={[{ value: "SPECIAL", label: "专项训练" }, { value: "CUSTOM", label: "自定义训练" }]}
            value={mode}
            onChange={setMode}
          />
          <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
            {schemes.map((s) => (
              <SchemeChip key={s.id} s={s} on={schemeId === s.id} onPress={() => setSchemeId(s.id)} />
            ))}
          </View>
          <PrimaryButton title={busy ? "创建中…" : "开始训练"} loading={busy} onPress={startTraining} disabled={busy || !schemeId} />
          <Text style={{ fontSize: 11, color: C.inkFaint, textAlign: "center" }}>只练所选科目的已发布真题——数一/数二/数三/408 互不混卷</Text>
        </Card>
        )}
      </FadeIn>

      <FadeIn delay={STAGGER * 3}>
        <SectionTitle title="学习概览" />
        {!data ? <CardSkeleton lines={3} /> : (
        <Card style={{ flexDirection: "row", alignItems: "center", gap: 14 }}>
          <ProgressRing size={88} stroke={9} ratio={acc / 100} label={`${acc}%`} sub="正确率" color="#FFFDF8" track="rgba(255,253,248,0)" />
          <View style={{ flex: 1, gap: 8 }}>
            <Meter label="错题档案" value={data?.wrongEntries ?? 0} max={Math.max(data?.wrongEntries ?? 1, 10)} tone="danger" />
            <Meter label="未掌握" value={data?.unmasteredCount ?? 0} max={Math.max(data?.unmasteredCount ?? 1, 10)} tone="warning" />
            <Meter label="累计学习" value={data?.totalStudyMs ? Math.round(data.totalStudyMs / 60000) : 0} max={Math.max(data?.totalStudyMs ? Math.round(data.totalStudyMs / 60000) : 1, 120)} tone="success" unit="分" />
          </View>
        </Card>
        )}
      </FadeIn>

      <FadeIn delay={STAGGER * 4}>
        <SectionTitle title="最近训练" action={<Text style={{ fontSize: 12, color: C.inkFaint }}>最近 10 次</Text>} />
        {sessions === null ? (
          <CardSkeleton lines={4} />
        ) : sessions.length === 0 ? (
          <Card deep style={{ alignItems: "center", padding: 24, gap: 6 }}>
            <Text style={{ fontSize: 26, color: C.inkFaint, fontFamily: "serif" }}>练</Text>
            <Text style={{ color: C.inkSoft, fontSize: 13 }}>还没有训练记录——点上方「开始训练」来第一组</Text>
          </Card>
        ) : (
          <Card style={{ gap: 4 }}>
            {sessions.slice(0, 10).map((s) => {
              const stl = STATUS_LABEL[s.status] ?? { label: s.status, tone: "neutral" };
              return (
                <View key={s.sessionId} style={{ flexDirection: "row", alignItems: "center", gap: 8, paddingVertical: 9 }}>
                  <Badge text={MODE_LABEL[s.mode] ?? s.mode} />
                  <Badge text={stl.label} tone={stl.tone} />
                  <Text style={{ fontSize: 12, color: C.inkFaint, flex: 1 }}>{s.questionCount} 题</Text>
                  {s.status !== "SUBMITTED" && (
                    <Text style={{ color: C.primary, fontSize: 12, fontWeight: "700" }} onPress={() => onStartSession(String(s.sessionId))}>继续</Text>
                  )}
                  <Text style={{ color: C.inkSoft, fontSize: 12, fontWeight: "600", marginLeft: 10 }} onPress={() => onOpenSessionResult(String(s.sessionId))}>结果</Text>
                </View>
              );
            })}
          </Card>
        )}
      </FadeIn>
    </View>
  );
}

function SchemeChip({ s, on, onPress }) {
  return (
    <TouchableScale onPress={onPress} style={[st.schemeChip, on && st.schemeChipOn]}>
      <Text style={{ color: on ? C.primary : C.inkSoft, fontSize: 12.5, fontWeight: "600" }}>{s.name}</Text>
    </TouchableScale>
  );
}

function TodoCard({ icon, tone, title, sub, onPress }) {
  const tones = { seal: { bg: "#F7E8E2", fg: C.seal }, primary: { bg: C.primarySoft, fg: C.primary } };
  const t = tones[tone];
  return (
    <TouchableScale onPress={onPress} style={[st.todoCard, { backgroundColor: t.bg }]}>
      <Ionicons name={icon} size={20} color={t.fg} />
      <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink, marginTop: 8 }}>{title}</Text>
      <Text style={{ fontSize: 12, color: C.inkSoft, marginTop: 2 }}>{sub}</Text>
    </TouchableScale>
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

const st = StyleSheet.create({
  hero: { borderRadius: R.xl, padding: 20, gap: 16, ...SHADOW.float },
  heroAvatar: { width: 52, height: 52, borderRadius: 26 },
  heroStats: { flexDirection: "row", alignItems: "center", backgroundColor: "rgba(255,253,248,0.14)", borderRadius: R.lg, paddingVertical: 12 },
  heroStat: { flex: 1, alignItems: "center", gap: 2 },
  heroNum: { color: "#FFFDF8", fontSize: 21, fontWeight: "800" },
  heroCap: { color: "rgba(255,253,248,0.75)", fontSize: 11 },
  todoCard: { borderRadius: R.lg, padding: 14, flex: 1, borderWidth: 1, borderColor: "rgba(62,68,110,0.05)", backgroundColor: C.primarySoft },
  schemeChip: { paddingHorizontal: 13, paddingVertical: 7, borderRadius: R.pill, backgroundColor: C.bgDeep, marginRight: 8, marginBottom: 8 },
  schemeChipOn: { backgroundColor: C.primarySoft, borderWidth: 1, borderColor: "rgba(58,88,197,0.35)" },
});
