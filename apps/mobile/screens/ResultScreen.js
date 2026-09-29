/**
 * 结果屏（与 Web /practice/[sessionId]/result 对齐）：
 * 总分 / 正确率 / 对错待批 / 用时 + 每题状态 + 大题对照自评 + 去错题本/返回。
 */
import { useEffect, useState } from "react";
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { http } from "../api";
import { C, R, SHADOW } from "../theme";
import { Badge, Button, Card, FadeIn, SectionTitle, TouchableScale } from "../components/ui";
import { KatexView } from "../components/KatexView";

const RESULT_BADGE = {
  CORRECT: { label: "正确", tone: "success" },
  WRONG: { label: "错误", tone: "danger" },
  UNGRADED: { label: "待批改", tone: "warning" },
  PARTIAL: { label: "半对", tone: "warning" },
  NEEDS_RUBRIC: { label: "待自评", tone: "warning" },
  PENDING_MANUAL: { label: "待自评", tone: "warning" },
  PENDING_REVIEW: { label: "待自评", tone: "warning" },
};

// 可对照自评的状态：未批 + P9 主观批改的"待人工"态
const SELFABLE = new Set(["UNGRADED", "PARTIAL", "NEEDS_RUBRIC", "PENDING_MANUAL", "PENDING_REVIEW"]);

function ansText(v) {
  if (v == null) return "（未作答）";
  if (typeof v === "string") return v;
  try {
    return JSON.stringify(v);
  } catch {
    return String(v);
  }
}

export function ResultScreen({ sessionId, onClose, onGoWrongbook }) {
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  const [selfOpen, setSelfOpen] = useState(null);
  const [reveal, setReveal] = useState(null);
  const [selfBusy, setSelfBusy] = useState(false);
  useEffect(() => {
    http.get(`/sessions/${sessionId}/result`).then(setResult).catch((e) => setError(e.message ?? "加载失败"));
  }, [sessionId]);

  async function openSelf(index, instanceId) {
    if (selfOpen === instanceId) {
      setSelfOpen(null);
      return;
    }
    setSelfOpen(instanceId);
    setReveal(null);
    try {
      const r = await http.get(`/sessions/${sessionId}/questions/${index + 1}/reveal`);
      setReveal(r);
    } catch {
      setReveal({});
    }
  }

  async function submitSelf(instanceId, grade) {
    setSelfBusy(true);
    try {
      const r = await http.post(`/sessions/${sessionId}/instances/${instanceId}/self-grade`, { result: grade });
      setResult((prev) => prev ? {
        ...prev,
        totalScore: r.sessionTotalScore,
        ungradedCount: Math.max(0, prev.ungradedCount - 1),
        correctCount: grade === "CORRECT" ? prev.correctCount + 1 : prev.correctCount,
        wrongCount: grade === "WRONG" ? prev.wrongCount + 1 : prev.wrongCount,
        items: prev.items.map((it) => (it.instanceId === instanceId ? { ...it, result: grade, score: r.score } : it)),
      } : prev);
      setSelfOpen(null);
    } catch (e) {
      setError(e.message ?? "自评失败");
    } finally {
      setSelfBusy(false);
    }
  }

  if (error && !result) {
    return (
      <View style={st.root}>
        <TopBack onClose={onClose} title="训练结果" />
        <View style={{ padding: 24 }}><Text style={{ color: C.danger }}>{error}</Text></View>
      </View>
    );
  }
  if (!result) {
    return (
      <View style={[st.root, { alignItems: "center", justifyContent: "center" }]}>
        <ActivityIndicator size="large" color={C.primary} />
        <Text style={{ color: C.inkSoft, marginTop: 12 }}>正在结算…</Text>
      </View>
    );
  }

  const dur = result.durationSeconds;
  return (
    <View style={st.root}>
      <TopBack onClose={onClose} title="训练结果" />
      <ScrollView style={{ flex: 1 }} contentContainerStyle={{ padding: 16, paddingBottom: 120 }} showsVerticalScrollIndicator={false}>
        <FadeIn>
          <Card style={{ alignItems: "center", gap: 4, paddingVertical: 26 }}>
            <Text style={{ fontSize: 13, color: C.inkSoft }}>总分</Text>
            <Text style={{ fontSize: 46, fontWeight: "900", color: C.ink, fontFamily: "serif" }}>{result.totalScore}</Text>
            <View style={{ flexDirection: "row", gap: 8, marginTop: 10 }}>
              <MiniStat label="正确率" value={`${Math.round((result.accuracy ?? 0) * 100)}%`} />
              <MiniStat label="对/错/待批" value={`${result.correctCount}/${result.wrongCount}/${result.ungradedCount}`} />
              <MiniStat label="用时" value={dur ? `${Math.floor(dur / 60)}′${dur % 60}″` : "—"} />
            </View>
          </Card>
        </FadeIn>

        <FadeIn delay={80}>
          <View style={{ marginTop: 18 }}>
            <SectionTitle title="每题状态" action={<Text style={{ fontSize: 11, color: C.inkFaint }}>待批题可对照自评</Text>} />
            <Card style={{ gap: 6 }}>
              {result.items.map((it, i) => {
                const b = RESULT_BADGE[it.result] ?? { label: it.result, tone: "neutral" };
                const selfable = SELFABLE.has(it.result);
                return (
                  <View key={it.instanceId} style={{ gap: 6, paddingVertical: 7, borderBottomWidth: i < result.items.length - 1 ? 1 : 0, borderBottomColor: C.line }}>
                    <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
                      <Text style={{ fontSize: 13, color: C.ink, fontWeight: "600", width: 52 }}>第 {i + 1} 题</Text>
                      <Badge text={b.label} tone={b.tone} />
                      <Text style={{ fontSize: 12, color: C.inkSoft, flex: 1, textAlign: "right" }}>
                        {it.score ?? 0} / {it.maxScore} 分
                      </Text>
                      {selfable ? (
                        <TouchableScale onPress={() => openSelf(i, it.instanceId)}>
                          <View style={st.selfBtn}>
                            <Text style={{ color: C.primary, fontSize: 11, fontWeight: "700" }}>{selfOpen === it.instanceId ? "收起" : "对照自评"}</Text>
                          </View>
                        </TouchableScale>
                      ) : null}
                    </View>
                    {selfOpen === it.instanceId && (
                      <View style={st.selfBox}>
                        <Text style={st.selfLabel}>我的作答</Text>
                        <Text style={st.selfText}>{reveal == null ? "加载中…" : ansText(reveal.userAnswer)}</Text>
                        <Text style={st.selfLabel}>标准答案</Text>
                        <Text style={st.selfText}>{reveal == null ? "加载中…" : ansText(reveal.correctAnswer)}</Text>
                        {reveal?.explanationBlocks?.length > 0 && (
                          <View style={{ marginTop: 4 }}>
                            <Text style={st.selfLabel}>解析</Text>
                            <KatexView blocks={reveal.explanationBlocks} fontSize={13.5} />
                          </View>
                        )}
                        <View style={{ flexDirection: "row", gap: 8, marginTop: 10 }}>
                          <TouchableScale disabled={selfBusy} onPress={() => submitSelf(it.instanceId, "CORRECT")} style={[st.gradeBtn, { borderColor: C.success }]}>
                            <Text style={{ color: C.success, fontSize: 12, fontWeight: "700" }}>做对了</Text>
                          </TouchableScale>
                          <TouchableScale disabled={selfBusy} onPress={() => submitSelf(it.instanceId, "PARTIAL")} style={st.gradeBtn}>
                            <Text style={{ color: C.inkSoft, fontSize: 12, fontWeight: "700" }}>半对</Text>
                          </TouchableScale>
                          <TouchableScale disabled={selfBusy} onPress={() => submitSelf(it.instanceId, "WRONG")} style={[st.gradeBtn, { borderColor: C.danger }]}>
                            <Text style={{ color: C.danger, fontSize: 12, fontWeight: "700" }}>做错了</Text>
                          </TouchableScale>
                        </View>
                      </View>
                    )}
                  </View>
                );
              })}
            </Card>
          </View>
        </FadeIn>

        <FadeIn delay={150} style={{ flexDirection: "row", gap: 10, marginTop: 20 }}>
          <Button title="去错题本复习" variant="primary" size="lg" onPress={onGoWrongbook} style={{ flex: 1 }} />
          <Button title="返回" variant="ghost" size="lg" onPress={onClose} style={{ flex: 1 }} />
        </FadeIn>
      </ScrollView>
    </View>
  );
}

function MiniStat({ label, value }) {
  return (
    <View style={{ alignItems: "center", backgroundColor: C.bgDeep, borderRadius: R.md, paddingHorizontal: 14, paddingVertical: 8 }}>
      <Text style={{ fontSize: 15, fontWeight: "800", color: C.ink }}>{value}</Text>
      <Text style={{ fontSize: 10, color: C.inkSoft }}>{label}</Text>
    </View>
  );
}

export function TopBack({ onClose, title, right }) {
  const insets = useSafeAreaInsets();
  return (
    <View style={[st.topbar, { paddingTop: insets.top + 10 }]}>
      <Text style={{ fontSize: 17, fontWeight: "800", color: C.ink, letterSpacing: 0.3, flex: 1 }} numberOfLines={1}>{title}</Text>
      {right ?? (
        <Text onPress={onClose} style={{ color: C.primary, fontSize: 14, fontWeight: "600", padding: 6 }}>完成</Text>
      )}
    </View>
  );
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  topbar: {
    flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 12,
    backgroundColor: C.bgCard, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: C.hairline,
  },
  selfBtn: { paddingHorizontal: 10, paddingVertical: 5, borderRadius: R.pill, backgroundColor: C.primarySoft },
  selfBox: { backgroundColor: C.bgDeep, borderRadius: R.md, padding: 12, gap: 4 },
  selfLabel: { fontSize: 11, fontWeight: "700", color: C.inkSoft, marginTop: 4 },
  selfText: { fontSize: 13, color: C.ink, lineHeight: 21 },
  gradeBtn: { flex: 1, alignItems: "center", paddingVertical: 9, borderRadius: R.pill, borderWidth: 1.5, borderColor: C.line, backgroundColor: C.bgCard },
});
