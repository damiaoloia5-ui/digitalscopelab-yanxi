/**
 * 结果屏（与 Web /practice/[sessionId]/result 对齐）：
 * 总分 / 正确率 / 对错待批 / 用时 + 每题状态 + 去错题本/返回。
 */
import { useEffect, useState } from "react";
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from "react-native";
import { http } from "../api";
import { C, R, SHADOW } from "../theme";
import { Badge, Card, FadeIn, PrimaryButton, SectionTitle } from "../components/ui";

const RESULT_BADGE = {
  CORRECT: { label: "正确", tone: "success" },
  WRONG: { label: "错误", tone: "danger" },
  UNGRADED: { label: "待批改", tone: "warning" },
};

export function ResultScreen({ sessionId, onClose, onGoWrongbook }) {
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  useEffect(() => {
    http.get(`/sessions/${sessionId}/result`).then(setResult).catch((e) => setError(e.message ?? "加载失败"));
  }, [sessionId]);

  if (error) {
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
            <SectionTitle title="每题状态" action={<Text style={{ fontSize: 11, color: C.inkFaint }}>错题已自动进入错题本</Text>} />
            <Card style={{ gap: 6 }}>
              {result.items.map((it, i) => {
                const b = RESULT_BADGE[it.result] ?? { label: it.result, tone: "neutral" };
                return (
                  <View key={it.instanceId} style={{ flexDirection: "row", alignItems: "center", gap: 10, paddingVertical: 7, borderBottomWidth: i < result.items.length - 1 ? 1 : 0, borderBottomColor: C.line }}>
                    <Text style={{ fontSize: 13, color: C.ink, fontWeight: "600", width: 52 }}>第 {i + 1} 题</Text>
                    <Badge text={b.label} tone={b.tone} />
                    <Text style={{ fontSize: 12, color: C.inkSoft, flex: 1, textAlign: "right" }}>
                      {it.score ?? 0} / {it.maxScore} 分
                    </Text>
                    <Text style={{ fontSize: 12, color: C.inkFaint, width: 46, textAlign: "right" }}>
                      {it.timeSpentMs ? `${(it.timeSpentMs / 1000).toFixed(1)}s` : "—"}
                    </Text>
                  </View>
                );
              })}
            </Card>
          </View>
        </FadeIn>

        <FadeIn delay={150} style={{ flexDirection: "row", gap: 10, marginTop: 20 }}>
          <PrimaryButton title="去错题本复习" onPress={onGoWrongbook} style={{ flex: 1 }} />
          <PrimaryButton title="返回" tone="ink" onPress={onClose} style={{ flex: 1 }} />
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

export function TopBack({ onClose, title }) {
  return (
    <View style={st.topbar}>
      <Text style={{ fontSize: 16, fontWeight: "800", color: C.ink }}>{title}</Text>
      <View style={{ flex: 1 }} />
      <Text onPress={onClose} style={{ color: C.primary, fontSize: 14, fontWeight: "600", padding: 6 }}>完成</Text>
    </View>
  );
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  topbar: {
    flexDirection: "row", alignItems: "center", paddingTop: 54, paddingHorizontal: 16, paddingBottom: 10,
    backgroundColor: C.bgCard, borderBottomWidth: 1, borderBottomColor: C.line,
  },
});
