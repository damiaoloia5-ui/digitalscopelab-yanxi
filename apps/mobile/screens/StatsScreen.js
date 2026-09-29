/**
 * 数据屏（与 Web /stats 对齐）：
 * 总览 + 近 30 天柱状 + 掌握较好/薄弱 + 模考历史 + 发起薄弱点训练。
 */
import { useEffect, useState } from "react";
import { Alert, StyleSheet, Text, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C } from "../theme";
import { Badge, Card, CardSkeleton, EmptyState, FadeIn, PrimaryButton, ProgressRing, SectionTitle, TouchableScale } from "../components/ui";

export function StatsScreen({ onStartSession }) {
  const [ov, setOv] = useState(null);
  const [mocks, setMocks] = useState(null);
  useEffect(() => {
    http.get("/stats/overview").then(setOv).catch(() => setOv(null));
    http.get("/stats/mock-history?page=1&size=20").then((m) => setMocks(Array.isArray(m) ? m : [])).catch(() => setMocks([]));
  }, []);

  async function startWeakness() {
    try {
      const r = await http.post("/weakness/session");
      await http.post(`/sessions/${r.sessionId}/start`);
      onStartSession(String(r.sessionId));
    } catch (e) {
      Alert.alert("创建失败", e.message);
    }
  }

  if (!ov) {
    return (
      <View style={{ gap: 14, marginTop: 4 }}>
        <CardSkeleton lines={2} />
        <CardSkeleton lines={3} />
        <CardSkeleton lines={3} />
      </View>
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
          <StatChip value={ov.totalQuestions} label="累计做题" icon="checkmark-circle" />
          <StatChip value={`${acc}%`} label="正确率" icon="target" />
          <StatChip value={ov.totalStudyMs ? Math.round(ov.totalStudyMs / 60000) : "—"} label="学习(分)" icon="time" />
          <StatChip value={ov.todayReviewCount} label="待复习" icon="repeat" />
        </View>
      </FadeIn>

      <FadeIn delay={70}>
        <Card style={{ alignItems: "center", gap: 10 }}>
          <ProgressRing size={110} stroke={11} ratio={acc / 100} label={`${acc}%`} sub="总正确率" />
          <Text style={{ fontSize: 12, color: C.inkSoft }}>错题 {ov.wrongEntries} · 未掌握 {ov.unmasteredCount}</Text>
        </Card>
      </FadeIn>

      <FadeIn delay={130}>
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

      <FadeIn delay={190}>
        <SectionTitle title="知识点掌握度" />
        <View style={{ gap: 10 }}>
          <MasteryCard title="掌握较好" tone={C.success} list={ov.masteryTop ?? []} />
          <Card style={{ gap: 10 }}>
            <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>薄弱知识点</Text>
            {(ov.masteryWeak ?? []).length === 0 ? (
              <Text style={{ color: C.inkSoft, fontSize: 13 }}>样本不足（每个知识点至少 3 次作答）</Text>
            ) : (
              (ov.masteryWeak ?? []).slice(0, 6).map((m) => <MasteryRow key={m.kp_node_id} m={m} tone={C.danger} />)
            )}
            <TouchableScale onPress={startWeakness} style={st.weakBtn}>
              <Ionicons name="flame" size={14} color={C.seal} />
              <Text style={{ color: C.seal, fontSize: 13, fontWeight: "700", marginLeft: 6 }}>发起今日薄弱点训练</Text>
            </TouchableScale>
          </Card>
        </View>
      </FadeIn>

      <FadeIn delay={250}>
        <SectionTitle title="模考历史" action={<Text style={{ fontSize: 11, color: C.inkFaint }}>随机训练·交卷后反馈=模考</Text>} />
        <Card style={{ gap: 6 }}>
          {(mocks ?? []).length === 0 ? (
            <EmptyState glyph="卷" text="暂无模考记录——去随机训练选「交卷后反馈」来一次模考" />
          ) : (
            mocks.map((m) => (
              <View key={m.id} style={{ flexDirection: "row", alignItems: "center", gap: 8, paddingVertical: 7 }}>
                <Text style={{ fontSize: 12, color: C.inkSoft, flex: 1 }}>
                  {m.submitted_at ? new Date(m.submitted_at).toLocaleString() : "未提交"}
                </Text>
                <Badge text={m.status === "SUBMITTED" ? "已交卷" : m.status} tone={m.status === "SUBMITTED" ? "success" : "neutral"} />
                <Text style={{ fontSize: 13, fontWeight: "700", color: C.ink }}>{m.total_score ?? "—"}</Text>
              </View>
            ))
          )}
        </Card>
      </FadeIn>
    </View>
  );
}

function MasteryCard({ title, tone, list }) {
  return (
    <Card style={{ gap: 10 }}>
      <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>{title}</Text>
      {list.length === 0 ? (
        <Text style={{ color: C.inkSoft, fontSize: 13 }}>样本不足（每个知识点至少 3 次作答）</Text>
      ) : (
        list.slice(0, 5).map((m) => <MasteryRow key={m.kp_node_id} m={m} tone={tone} />)
      )}
    </Card>
  );
}

function MasteryRow({ m, tone }) {
  return (
    <View style={{ gap: 4 }}>
      <View style={{ flexDirection: "row", justifyContent: "space-between" }}>
        <Text style={{ fontSize: 13, color: C.ink }}>KP #{String(m.kp_node_id).slice(-5)}</Text>
        <Text style={{ fontSize: 12, color: C.inkSoft }}>{m.mastery_display} 分 · {m.sample_count} 次</Text>
      </View>
      <View style={{ height: 6, borderRadius: 4, backgroundColor: C.bgDeep, overflow: "hidden" }}>
        <View style={{ height: 6, borderRadius: 4, width: `${Math.min(100, m.mastery_display)}%`, backgroundColor: tone }} />
      </View>
    </View>
  );
}

function StatChip({ value, label, icon }) {
  return (
    <FadeIn style={{ flex: 1 }}>
      <Card style={{ alignItems: "center", gap: 4, paddingVertical: 14, paddingHorizontal: 4 }}>
        <Ionicons name={icon} size={16} color={C.primary} />
        <Text style={{ fontSize: 16, fontWeight: "800", color: C.ink }}>{value}</Text>
        <Text style={{ fontSize: 10, color: C.inkSoft }}>{label}</Text>
      </Card>
    </FadeIn>
  );
}

const st = StyleSheet.create({
  weakBtn: {
    flexDirection: "row", alignItems: "center", justifyContent: "center", paddingVertical: 10,
    borderRadius: 999, backgroundColor: "#F7E8E2", marginTop: 2,
  },
});
