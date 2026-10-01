/**
 * 训练中心 Tab：专项训练 / 随机训练入口 + 整卷训练（科目切换→套卷列表→开始）。
 * 整卷选择对齐市面真题 App 模式（考研帮/粉笔：科目 → 年份套卷列表）——不再让用户输卷 ID。
 */
import { useEffect, useState } from "react";
import { Alert, StyleSheet, Text, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R } from "../theme";
import { Card, Chip, EmptyState, FadeIn, SectionTitle, TouchableScale } from "../components/ui";

export function TrainScreen({ onOpenRoute }) {
  const [busy, setBusy] = useState(false);
  const [schemes, setSchemes] = useState([]);
  const [schemeId, setSchemeId] = useState(null);
  const [papers, setPapers] = useState(null);
  const [me, setMe] = useState(null);

  useEffect(() => {
    http.get("/auth/me").then(setMe).catch(() => setMe(null));
    http.get("/exams").then(async (exams) => {
      const all = await Promise.all(exams.map((e) => http.get(`/exams/${e.id}/schemes`).catch(() => [])));
      setSchemes(all.flat());
    }).catch(() => setSchemes([]));
  }, []);

  // 默认科目：备考科目第一项 > 科目体系第一项（数据驱动）
  useEffect(() => {
    if (!schemes.length || schemeId != null) return;
    const tids = (me?.targetSchemeIds ?? []).map(Number);
    const pick = tids.map((id) => schemes.find((s) => Number(s.id) === id)).find(Boolean);
    setSchemeId(pick?.id ?? schemes[0]?.id ?? null);
  }, [schemes, me, schemeId]);

  useEffect(() => {
    if (schemeId == null) return;
    setPapers(null);
    http.get(`/papers?schemeId=${schemeId}`).then((p) => setPapers(Array.isArray(p) ? p : [])).catch(() => setPapers([]));
  }, [schemeId]);

  async function startPaper(paperId) {
    setBusy(true);
    try {
      const r = await http.post("/sessions", { mode: "PAPER", paperId: Number(paperId) });
      await http.post(`/sessions/${r.sessionId}/start`);
      onOpenRoute({ name: "practice", sessionId: String(r.sessionId) });
    } catch (e) {
      Alert.alert("开始失败", e instanceof Error ? e.message : "请稍后再试");
    } finally {
      setBusy(false);
    }
  }

  const activeName = schemes.find((s) => s.id === schemeId)?.name;

  return (
    <View style={{ gap: 14 }}>
      <FadeIn delay={0}>
        <SectionTitle title="训练方式" />
        <View style={{ gap: 10 }}>
          <EntryCard
            delay={40}
            icon="layers"
            tint={C.primary}
            bg={C.primarySoft}
            title="专项训练"
            desc="考试方案 → 学科 → 逐层进入，各个击破"
            onPress={() => onOpenRoute({ name: "special" })}
          />
          <EntryCard
            delay={110}
            icon="shuffle"
            tint={C.seal}
            bg="#F7E8E2"
            title="随机训练"
            desc="多维筛选 + 反记忆洗牌 + 模拟组卷，随时来一组"
            onPress={() => onOpenRoute({ name: "random" })}
          />
        </View>
      </FadeIn>

      <FadeIn delay={180}>
        <SectionTitle
          title="整卷训练"
          action={papers && papers.length > 0 ? <Text style={{ fontSize: 11, color: C.inkFaint}}>{papers.length} 套可练</Text> : null}
        />
        <Card style={{ gap: 12 }}>
          <Text style={{ fontSize: 13, color: C.inkSoft, lineHeight: 19 }}>
            选一份完整试卷，按考试原顺序限时作答——适合阶段自测与考前模拟。
          </Text>
          {schemes.length > 0 && (
            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
              {schemes.map((s) => (
                <Chip key={s.id} label={s.name} on={schemeId === s.id} onPress={() => setSchemeId(s.id)} />
              ))}
            </View>
          )}

          {papers === null ? (
            <Card deep style={{ alignItems: "center", padding: 18 }}>
              <Text style={{ color: C.inkFaint, fontSize: 12.5 }}>正在获取套卷…</Text>
            </Card>
          ) : papers.length === 0 ? (
            <Card deep>
              <EmptyState
                glyph="卷"
                text={`「${activeName ?? "该科目"}」暂无可练套卷——套卷由管理端导入真题后自动出现`}
              />
            </Card>
          ) : (
            <View style={{ gap: 8 }}>
              {papers.map((p, i) => (
                <FadeIn key={p.id} delay={Math.min(i, 6) * 45}>
                  <TouchableScale onPress={() => startPaper(p.id)} disabled={busy}>
                    <View style={st.paperRow}>
                      <View style={st.yearBadge}>
                        <Text style={st.yearText}>{String(p.year).slice(2)}</Text>
                      </View>
                      <View style={{ flex: 1, gap: 2 }}>
                        <Text style={{ fontSize: 14.5, fontWeight: "700", color: C.ink }} numberOfLines={1}>{p.name}</Text>
                        <Text style={{ fontSize: 11.5, color: C.inkSoft }}>
                          {p.question_count} 题 · 卷面 {Math.round(Number(p.total_score ?? 0))} 分 · 按原卷顺序
                        </Text>
                      </View>
                      <Ionicons name="chevron-forward" size={16} color={C.inkFaint} />
                    </View>
                  </TouchableScale>
                </FadeIn>
              ))}
            </View>
          )}
        </Card>
      </FadeIn>
    </View>
  );
}

function EntryCard({ delay, icon, tint, bg, title, desc, onPress }) {
  return (
    <FadeIn delay={delay}>
      <TouchableScale onPress={onPress}>
        <Card style={{ flexDirection: "row", alignItems: "center", gap: 14 }}>
          <View style={{ width: 46, height: 46, borderRadius: 15, backgroundColor: bg, alignItems: "center", justifyContent: "center" }}>
            <Ionicons name={icon} size={22} color={tint} />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={{ fontSize: 16, fontWeight: "800", color: C.ink }}>{title}</Text>
            <Text style={{ fontSize: 12, color: C.inkSoft, marginTop: 2 }}>{desc}</Text>
          </View>
          <Ionicons name="chevron-forward" size={18} color={C.inkFaint} />
        </Card>
      </TouchableScale>
    </FadeIn>
  );
}

const st = StyleSheet.create({
  paperRow: {
    flexDirection: "row", alignItems: "center", gap: 12, borderWidth: 1, borderColor: C.line,
    borderRadius: R.md, padding: 12, backgroundColor: "#FFFEFB",
  },
  yearBadge: {
    width: 46, height: 46, borderRadius: 13, backgroundColor: C.bgDeep,
    alignItems: "center", justifyContent: "center",
  },
  yearText: { fontSize: 17, fontWeight: "800", color: C.ink, fontVariant: ["tabular-nums"] },
});
