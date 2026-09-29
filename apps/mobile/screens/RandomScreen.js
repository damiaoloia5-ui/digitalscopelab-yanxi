/**
 * 随机训练屏（与 Web /random 对齐）：
 * 方案/年份/题量/策略/反馈/反记忆/冷却 全配置 + 预览题池 + 生成 + 预设。
 */
import { useEffect, useState } from "react";
import { Alert, ScrollView, StyleSheet, Text, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R } from "../theme";
import { Card, Chip, FadeIn, PrimaryButton, SectionTitle, Segmented, TouchableScale } from "../components/ui";
import { TopBack } from "./ResultScreen";

export function RandomScreen({ onClose, onStart }) {
  const [schemes, setSchemes] = useState([]);
  const [schemeId, setSchemeId] = useState(null);
  const [types, setTypes] = useState([]);
  const [typeIds, setTypeIds] = useState([]);
  const [count, setCount] = useState(10);
  const [strategy, setStrategy] = useState("UNIFORM");
  const [shuffleOrder, setShuffleOrder] = useState(true);
  const [shuffleOptions, setShuffleOptions] = useState(true);
  const [cooldownDays, setCooldownDays] = useState(7);
  const [feedbackPolicy, setFeedbackPolicy] = useState("IMMEDIATE");
  const [yearFrom, setYearFrom] = useState(2009);
  const [yearTo, setYearTo] = useState(2026);
  const [preview, setPreview] = useState(null);
  const [presets, setPresets] = useState([]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    // /schemes 端点 500（web 同样问题）——用可用的 考试→方案 链路
    http.get("/exams").then(async (exams) => {
      const all = await Promise.all(exams.map((e) => http.get(`/exams/${e.id}/schemes`).catch(() => [])));
      setSchemes(all.flat());
    }).catch(() => setSchemes([]));
    http.get("/question-types").then((ts) => setTypes((ts ?? []).filter((t) => !String(t.code).includes("E2E")))).catch(() => {});
    http.get("/quiz/presets").then((p) => setPresets(Array.isArray(p) ? p : [])).catch(() => {});
  }, []);

  function body() {
    return {
      schemeId, nodeId: null, patternId: null,
      questionTypeIds: typeIds.length > 0 ? typeIds : null,
      yearFrom, yearTo, difficultyMin: null, difficultyMax: null,
      count, strategy, shuffleOrder, shuffleOptions, cooldownDays, feedbackPolicy,
      durationMinutes: null, seed: null,
    };
  }

  async function doPreview() {
    try {
      const p = await http.post("/quiz/preview", body());
      setPreview(p);
    } catch (e) {
      Alert.alert("预览失败", e.message);
    }
  }

  async function generate() {
    setBusy(true);
    try {
      const r = await http.post("/quiz/generate", body());
      await http.post(`/sessions/${r.sessionId}/start`);
      onStart(String(r.sessionId));
    } catch (e) {
      Alert.alert("生成失败", e.message);
      setBusy(false);
    }
  }

  function applyPreset(cfg) {
    if (cfg.schemeId != null) setSchemeId(cfg.schemeId);
    if (cfg.count != null) setCount(cfg.count);
    if (cfg.strategy != null) setStrategy(cfg.strategy);
    if (cfg.feedbackPolicy != null) setFeedbackPolicy(cfg.feedbackPolicy);
    if (cfg.shuffleOrder != null) setShuffleOrder(cfg.shuffleOrder);
    if (cfg.shuffleOptions != null) setShuffleOptions(cfg.shuffleOptions);
    if (cfg.cooldownDays != null) setCooldownDays(cfg.cooldownDays);
    if (cfg.yearFrom != null) setYearFrom(cfg.yearFrom);
    if (cfg.yearTo != null) setYearTo(cfg.yearTo);
  }

  return (
    <View style={st.root}>
      <TopBack onClose={onClose} title="随机训练" />
      <ScrollView style={{ flex: 1 }} contentContainerStyle={{ paddingBottom: 40 }} showsVerticalScrollIndicator={false}>
        <FadeIn>
          <Text style={st.desc}>多维筛选 + 反记忆洗牌——防背题、防手熟。</Text>
        </FadeIn>
      <FadeIn delay={60}>
        <Card style={{ gap: 14 }}>
          <View>
            <SectionTitle title="考试方案" />
            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
              {schemes.map((s) => (
                <Chip key={s.id} label={s.name} on={schemeId === s.id} onPress={() => setSchemeId(s.id)} />
              ))}
            </View>
          </View>

          <View>
            <SectionTitle title={`年份 ${yearFrom} – ${yearTo}`} />
            <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
              <Stepper label="起" value={yearFrom} setValue={(v) => setYearFrom(Math.min(v, yearTo))} min={2009} max={2026} />
              <Text style={{ color: C.inkFaint }}>—</Text>
              <Stepper label="止" value={yearTo} setValue={(v) => setYearTo(Math.max(v, yearFrom))} min={2009} max={2026} />
            </View>
          </View>

          <View>
            <SectionTitle title="题量" />
            <View style={{ flexDirection: "row" }}>
              {[5, 10, 20, 30].map((n) => (
                <Chip key={n} label={`${n} 题`} on={count === n} onPress={() => setCount(n)} />
              ))}
            </View>
          </View>

          <View>
            <SectionTitle title="抽题策略" />
            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
              <Chip label="全部随机" on={strategy === "UNIFORM"} onPress={() => setStrategy("UNIFORM")} />
              <Chip label="未做优先" on={strategy === "UNSEEN_FIRST"} onPress={() => setStrategy("UNSEEN_FIRST")} />
              <Chip label="薄弱优先" on={strategy === "WEAKNESS_BIASED"} onPress={() => setStrategy("WEAKNESS_BIASED")} />
            </View>
          </View>

          <View>
            <SectionTitle title={typeIds.length > 0 ? `题型 · 已选 ${typeIds.length} 类` : "题型（不选=全部）"} />
            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
              {types.map((t) => (
                <Chip
                  key={t.id}
                  label={t.name}
                  on={typeIds.includes(t.id)}
                  onPress={() => setTypeIds(typeIds.includes(t.id) ? typeIds.filter((x) => x !== t.id) : [...typeIds, t.id])}
                />
              ))}
            </View>
          </View>

          <View>
            <SectionTitle title="反馈方式" />
            <Segmented
              options={[{ value: "IMMEDIATE", label: "逐题反馈（练习）" }, { value: "AFTER_SUBMIT", label: "交卷后反馈（模拟）" }]}
              value={feedbackPolicy}
              onChange={setFeedbackPolicy}
            />
          </View>

          <View>
            <SectionTitle title="反记忆（防背题）" />
            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
              <Chip label="打乱题目顺序" on={shuffleOrder} onPress={() => setShuffleOrder(!shuffleOrder)} />
              <Chip label="安全打乱选项" on={shuffleOptions} onPress={() => setShuffleOptions(!shuffleOptions)} />
            </View>
            <View style={{ flexDirection: "row", flexWrap: "wrap", marginTop: 4 }}>
              {[0, 1, 3, 7, 14, 30].map((d) => (
                <Chip key={d} label={d === 0 ? "不排除" : `排除近 ${d} 天`} on={cooldownDays === d} onPress={() => setCooldownDays(d)} />
              ))}
            </View>
          </View>

          {preview && (
            <View style={[st.alert, { backgroundColor: preview.shortage ? C.warningSoft : C.successSoft }]}>
              <Text style={{ color: preview.shortage ? C.warning : C.success, fontSize: 13 }}>
                当前条件可选真题：{preview.poolSize} 题{preview.shortage ? "（不足所需题量——宁缺毋滥，不重复填充）" : ""}
              </Text>
            </View>
          )}

          <View style={{ flexDirection: "row", gap: 10 }}>
            <TouchableScale onPress={doPreview} disabled={!schemeId} style={[st.ghost, { flex: 1 }]}>
              <Text style={{ color: schemeId ? C.primary : C.inkFaint, textAlign: "center", fontWeight: "600", fontSize: 14 }}>预览题池</Text>
            </TouchableScale>
            <PrimaryButton title={busy ? "生成中…" : "生成训练"} onPress={generate} disabled={!schemeId || busy} style={{ flex: 1.4 }} />
          </View>
        </Card>
      </FadeIn>

      {presets.length > 0 && (
        <FadeIn delay={130} style={{ marginTop: 16, paddingBottom: 40 }}>
          <SectionTitle title="我的预设" action={<Text style={{ fontSize: 11, color: C.inkFaint }}>点击复用</Text>} />
          <Card style={{ gap: 4 }}>
            {presets.map((p) => (
              <TouchableScale key={p.id} onPress={() => applyPreset(p.config || {})}>
                <View style={{ flexDirection: "row", alignItems: "center", gap: 8, paddingVertical: 9 }}>
                  <Ionicons name="bookmark" size={14} color={C.primary} />
                  <Text style={{ fontSize: 14, color: C.ink, fontWeight: "600", flex: 1 }}>{p.name}</Text>
                  <Text style={{ fontSize: 11, color: C.inkFaint }}>{String(p.config?.count ?? "")} 题 · {String(p.config?.strategy ?? "")}</Text>
                </View>
              </TouchableScale>
            ))}
          </Card>
        </FadeIn>
      )}
      </ScrollView>
    </View>
  );
}

function Stepper({ label, value, setValue, min, max }) {
  return (
    <View style={st.step}>
      <TouchableScale onPress={() => setValue(Math.max(min, value - 1))} style={st.stepBtn}>
        <Text style={{ color: C.primary, fontSize: 17, fontWeight: "800" }}>−</Text>
      </TouchableScale>
      <Text style={{ fontSize: 15, fontWeight: "800", color: C.ink, minWidth: 46, textAlign: "center" }}>{value}</Text>
      <TouchableScale onPress={() => setValue(Math.min(max, value + 1))} style={st.stepBtn}>
        <Text style={{ color: C.primary, fontSize: 17, fontWeight: "800" }}>＋</Text>
      </TouchableScale>
      <Text style={{ fontSize: 11, color: C.inkFaint, marginLeft: 2 }}>{label}</Text>
    </View>
  );
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg, paddingHorizontal: 16 },
  desc: { fontSize: 12.5, color: C.inkSoft, paddingVertical: 12 },
  alert: { borderRadius: R.md, padding: 10 },
  ghost: { backgroundColor: C.primarySoft, borderRadius: R.md, paddingVertical: 13 },
  step: { flexDirection: "row", alignItems: "center", gap: 8, backgroundColor: C.bgDeep, borderRadius: R.md, paddingHorizontal: 8, paddingVertical: 5 },
  stepBtn: { width: 30, height: 30, borderRadius: 15, backgroundColor: C.bgCard, alignItems: "center", justifyContent: "center" },
});
