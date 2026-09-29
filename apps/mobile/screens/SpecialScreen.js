/**
 * 专项训练屏（与 Web /special 对齐）：
 * 方案 chips → 学科列表（题量/已做/首次正确率）→ 发起训练。
 */
import { useEffect, useState } from "react";
import { ActivityIndicator, Alert, ScrollView, StyleSheet, Text, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R } from "../theme";
import { Badge, Card, Chip, EmptyState, FadeIn, PrimaryButton, SectionTitle, TouchableScale } from "../components/ui";
import { TopBack } from "./ResultScreen";

export function SpecialScreen({ onClose, onStart }) {
  const [schemes, setSchemes] = useState(null);
  const [selected, setSelected] = useState(null);
  const [disciplines, setDisciplines] = useState(null);
  const [stats, setStats] = useState({});
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    http.get("/exams").then(async (exams) => {
      const all = await Promise.all(
        exams.map((e) => http.get(`/exams/${e.id}/schemes`).catch(() => [])),
      );
      setSchemes(all.flat());
    }).catch(() => setSchemes([]));
  }, []);

  useEffect(() => {
    if (selected == null) return;
    setDisciplines(null);
    http.get(`/special/schemes/${selected}/disciplines`).then(async (ds) => {
      setDisciplines(ds);
      const entries = await Promise.all(
        ds.map(async (d) => {
          try {
            const s = await http.get(`/special/nodes/${d.id}/stats`);
            return [d.id, s];
          } catch {
            return [d.id, { questionCount: 0, attemptedCount: 0, firstAttemptAccuracy: 0 }];
          }
        }),
      );
      setStats(Object.fromEntries(entries));
    }).catch(() => setDisciplines([]));
  }, [selected]);

  async function startTraining(nodeId) {
    setBusy(true);
    try {
      const r = await http.post(`/special/sessions?nodeId=${nodeId}`);
      await http.post(`/sessions/${r.sessionId}/start`);
      onStart(String(r.sessionId));
    } catch (e) {
      Alert.alert("创建失败", e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={st.root}>
      <TopBack onClose={onClose} title="专项训练" />
      <ScrollView style={{ flex: 1 }} contentContainerStyle={{ paddingHorizontal: 16, paddingBottom: 40 }} showsVerticalScrollIndicator={false}>
        <FadeIn>
          <Text style={st.desc}>考试方案 → 学科 → 逐层进入、各个击破。</Text>
        </FadeIn>
        <FadeIn delay={60}>
          <View style={{ marginTop: 4 }}>
            <SectionTitle title="选择考试方案" />
            {!schemes ? (
              <Card><ActivityIndicator color={C.primary} /></Card>
            ) : schemes.length === 0 ? (
              <Card><EmptyState glyph="案" text="暂无考试方案数据" /></Card>
            ) : (
              <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
                {schemes.map((s) => (
                  <Chip key={s.id} label={s.name} on={selected === s.id} onPress={() => setSelected(s.id)} />
                ))}
              </View>
            )}
          </View>
        </FadeIn>
        {selected != null && (
          <FadeIn delay={120} style={{ marginTop: 8 }}>
            <SectionTitle title="学科" action={<Text style={{ fontSize: 11, color: C.inkFaint }}>正确率为首次作答口径</Text>} />
            {disciplines === null ? (
              <Card><ActivityIndicator color={C.primary} /></Card>
            ) : disciplines.length === 0 ? (
              <Card><EmptyState glyph="科" text="该方案暂无已发布题目的学科数据。" /></Card>
            ) : (
              <View style={{ gap: 10 }}>
                {disciplines.map((d, i) => {
                  const s = stats[d.id];
                  const acc = s ? Math.round((s.firstAttemptAccuracy ?? 0) * 100) : 0;
                  return (
                    <FadeIn key={d.id} delay={i * 50}>
                      <Card style={{ gap: 10 }}>
                        <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                          <View style={st.discIcon}><Ionicons name="layers" size={17} color={C.primary} /></View>
                          <Text style={{ fontSize: 15, fontWeight: "700", color: C.ink, flex: 1 }}>{d.name}</Text>
                          <TouchableScale onPress={() => startTraining(d.id)} disabled={busy} style={st.goBtn}>
                            <Text style={{ color: "#FFFDF8", fontSize: 12, fontWeight: "700" }}>{busy ? "…" : "开始"}</Text>
                          </TouchableScale>
                        </View>
                        <View style={{ flexDirection: "row", gap: 6 }}>
                          <Badge text={`${s?.questionCount ?? 0} 道真题`} />
                          <Badge text={`已做 ${s?.attemptedCount ?? 0}`} tone="primary" />
                          <View style={{ flex: 1 }} />
                          <Text style={{ fontSize: 12, color: acc >= 60 ? C.success : acc > 0 ? C.danger : C.inkFaint, fontWeight: "700" }}>{acc}% 正确</Text>
                        </View>
                        <View style={{ height: 6, borderRadius: 4, backgroundColor: C.bgDeep, overflow: "hidden" }}>
                          <View style={{ height: 6, borderRadius: 4, width: `${acc}%`, backgroundColor: acc >= 60 ? C.success : acc > 0 ? C.danger : C.line }} />
                        </View>
                      </Card>
                    </FadeIn>
                  );
                })}
              </View>
            )}
          </FadeIn>
        )}
      </ScrollView>
    </View>
  );
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  desc: { fontSize: 12.5, color: C.inkSoft, paddingVertical: 12 },
  discIcon: { width: 34, height: 34, borderRadius: 11, backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" },
  goBtn: { backgroundColor: C.primary, borderRadius: R.pill, paddingHorizontal: 16, paddingVertical: 7 },
});
