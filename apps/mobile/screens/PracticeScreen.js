/**
 * 做题屏（与 Web /practice/[sessionId] 功能对齐）：
 * 逐题加载（savedAnswer 回填）/ 答题卡 / 客观选择 + 主观文本作答 / KaTeX 公式渲染 /
 * 原题截图切换 / 公式保真图 / AI 讲解 / 分级提示 / 15s 兜底自动保存 / clientOpId 幂等。
 * 雪花 ID 一律字符串（禁止 Number()——精度红线）。
 */
import { useCallback, useEffect, useRef, useState } from "react";
import { ActivityIndicator, Alert, BackHandler, Image, Modal, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Ionicons } from "@expo/vector-icons";
import { http, getBase } from "../api";
import { C, R } from "../theme";
import { Badge, Button, Card, Chip, FadeIn, Segmented, Sheet, TouchableScale } from "../components/ui";
import { KatexView, QuestionKatexView } from "../components/KatexView";
import { currentPrefs } from "../lib/prefs";

export function PracticeScreen({ sessionId, onClose, onSubmitted }) {
  const [session, setSession] = useState(null);
  const [order, setOrder] = useState(1);
  const [q, setQ] = useState(null);
  const [answer, setAnswer] = useState(null);
  const [saveState, setSaveState] = useState("idle");
  const [formulaUrls, setFormulaUrls] = useState({});
  const [originals, setOriginals] = useState([]);
  const [viewMode, setViewMode] = useState("modern");
  const [aiOn, setAiOn] = useState(false);
  const [aiPanel, setAiPanel] = useState(null);
  const [aiBusy, setAiBusy] = useState(false);
  const [hintLevel, setHintLevel] = useState(0);
  const [hintBlocks, setHintBlocks] = useState(null);
  const [cardOpen, setCardOpen] = useState(false);
  const [zoomImg, setZoomImg] = useState(null);
  const enterAt = useRef(Date.now());
  const dirty = useRef(false);
  const answerRef = useRef(null);
  const [error, setError] = useState("");
  // U2 用时计时（同步 Web）：进入做题起累计，>10 分钟琥珀色提示
  const sessionStart = useRef(Date.now());
  const [elapsed, setElapsed] = useState(0);
  answerRef.current = answer;

  useEffect(() => {
    const t = setInterval(() => setElapsed(Math.floor((Date.now() - sessionStart.current) / 1000)), 1000);
    return () => clearInterval(t);
  }, []);
  const mm = String(Math.floor(elapsed / 60)).padStart(2, "0");
  const ss = String(elapsed % 60).padStart(2, "0");
  const overtime = elapsed > 600;

  // Q1 硬件返回键拦截（同步 Web beforeunload 语义：作答自动保存，确认后才离开）
  useEffect(() => {
    const sub = BackHandler.addEventListener("hardwareBackPress", () => {
      Alert.alert("离开确认", "作答已自动保存，随时可从「最近训练」继续。", [
        { text: "继续做题", style: "cancel" },
        { text: "离开", onPress: onClose },
      ]);
      return true;
    });
    return () => sub.remove();
  }, [onClose]);

  useEffect(() => {
    http.get("/ai/status").then((s) => setAiOn(Boolean(s?.flags?.AI_ENABLED && s?.flags?.AI_EXPLANATION_ENABLED))).catch(() => {});
  }, []);

  const loadSession = useCallback(async () => {
    let s = await http.get(`/sessions/${sessionId}`);
    if (s.status === "CREATED") {
      await http.post(`/sessions/${sessionId}/start`);
      s = await http.get(`/sessions/${sessionId}`);
    }
    setSession(s);
    return s;
  }, [sessionId]);

  const loadQuestion = useCallback(async (ord) => {
    setQ(null);
    setFormulaUrls({});
    setOriginals([]);
    setAiPanel(null);
    setHintBlocks(null);
    setHintLevel(0);
    setError("");
    try {
      const view = await http.get(`/sessions/${sessionId}/questions/${ord}`);
      setQ(view);
      setAnswer(view.savedAnswer ?? null);
      dirty.current = false;
      enterAt.current = Date.now();
      // 公式保真图（fallbackFormulaId → 服务端键 → 公开流式端点；预签名 host 内网不可达）
      const fids = collectFallbackIds(view.snapshot);
      if (view.questionId && fids.length > 0) {
        const base = global.__base || (await getBase());
        const pairs = await Promise.all(
          fids.map(async (fid) => {
            try {
              const r = await http.get(`/questions/${view.questionId}/formula-image/${fid}`);
              return r.storageKey ? [fid, `${base}/api/v1/content-images/${r.storageKey}`] : null;
            } catch { return null; }
          }),
        );
        setFormulaUrls(Object.fromEntries(pairs.filter(Boolean)));
      }
      if (view.questionId) {
        http.get(`/questions/${view.questionId}/attachments?kind=ORIGINAL_CROP`)
          .then((atts) => setOriginals(atts.filter((a) => a.storageKey)))
          .catch(() => setOriginals([]));
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "加载失败");
    }
  }, [sessionId]);

  useEffect(() => { loadSession(); }, [loadSession]);
  useEffect(() => {
    if (session && (session.status === "RUNNING" || session.status === "PAUSED" || session.status === "CREATED")) {
      loadQuestion(order);
    }
  }, [order, session, loadQuestion]);

  const save = useCallback(async (ans) => {
    if (!q || ans == null || ans === "") return;
    setSaveState("saving");
    try {
      await http.post(`/sessions/${sessionId}/answers`, {
        instanceId: q.instanceId,
        answer: ans,
        dwellMs: Date.now() - enterAt.current,
        clientOpId: `m-${q.instanceId}-${Date.now()}`,
      });
      dirty.current = false;
      setSaveState("saved");
      loadSession(); // 刷新答题卡已答状态
    } catch (e) {
      setSaveState("idle");
      setError(e instanceof Error ? e.message : "保存失败");
    }
  }, [q, sessionId, loadSession]);

  // 主观题 15s 兜底自动保存
  useEffect(() => {
    const t = setInterval(() => {
      if (q && dirty.current && answerRef.current != null) save(answerRef.current);
    }, 15000);
    return () => clearInterval(t);
  }, [q, save]);

  async function choose(key) {
    setAnswer(key);
    dirty.current = false; // 选择题即时保存
    await save(key);
  }

  async function submitPaper() {
    if (dirty.current && q && answer != null) await save(answer);
    Alert.alert("交卷确认", `确定交卷吗？共 ${session?.questions?.length ?? 0} 题，交卷后进入结算。`, [
      { text: "再想想", style: "cancel" },
      {
        text: "交卷",
        style: "destructive",
        onPress: async () => {
          try {
            await http.post(`/sessions/${sessionId}/submit`);
            onSubmitted(sessionId);
          } catch (e) {
            Alert.alert("交卷失败", e instanceof Error ? e.message : String(e));
          }
        },
      },
    ]);
  }

  async function askExplain(kind) {
    if (!q?.questionId) return;
    setAiBusy(true);
    setAiPanel(null);
    try {
      const r = await http.post(`/questions/${q.questionId}/explain`, {
        kind,
        userAnswer: answer ?? undefined,
      });
      const body = r?.structured?.explanation ?? "（无内容）";
      const steps = (r?.structured?.keySteps ?? []).map((st, i) => `${i + 1}. ${st}`).join("\n");
      setAiPanel(`${r?.mock ? "【MOCK 输出】\n" : ""}${body}${steps ? `\n\n${steps}` : ""}`);
    } catch (e) {
      setAiPanel(`AI 讲解不可用：${e instanceof Error ? e.message : "未知错误"}`);
    } finally {
      setAiBusy(false);
    }
  }

  async function askHint() {
    if (!q?.questionId) return;
    const lv = hintLevel + 1;
    try {
      const h = await http.post(`/questions/${q.questionId}/hint`, { level: lv });
      setHintLevel(lv);
      setHintBlocks(Array.isArray(h?.contentBlocks) ? h.contentBlocks : [{ type: "text", text: JSON.stringify(h?.contentBlocks ?? h) }]);
    } catch (e) {
      setHintBlocks([{ type: "text", text: e instanceof Error ? e.message : "提示不可用" }]);
    }
  }

  const total = session?.questions?.length ?? 0;
  const answeredCount = (session?.questions ?? []).filter((x) => x.status === "ANSWERED").length;
  const insets = useSafeAreaInsets();

  return (
    <View style={st.root}>
      {/* 顶栏（安全区） */}
      <View style={[st.topbar, { paddingTop: insets.top + 8 }]}>
        <TouchableScale onPress={() => Alert.alert("离开确认", "作答已自动保存，随时可从「最近训练」继续。", [
          { text: "继续做题", style: "cancel" },
          { text: "离开", onPress: onClose },
        ])}>
          <Ionicons name="close" size={24} color={C.ink} />
        </TouchableScale>
        <View style={{ flex: 1, alignItems: "center" }}>
          <Text style={{ fontSize: 15, fontWeight: "800", color: C.ink }}>
            第 {q?.displayOrder ?? order} 题 <Text style={{ color: C.inkFaint, fontWeight: "400", fontSize: 12 }}>/ 共 {total} 题</Text>
            <Text style={{ color: overtime ? "#B5482D" : C.inkFaint, fontWeight: "600", fontSize: 12, marginLeft: 8 }}>⏱ {mm}:{ss}</Text>
          </Text>
          <Text style={{ fontSize: 11, color: saveState === "saved" ? C.success : C.inkFaint, marginTop: 1 }}>
            {saveState === "saving" ? "保存中…" : saveState === "saved" ? "✓ 已保存" : `已答 ${answeredCount}/${total}`}
          </Text>
        </View>
        <Button title="答题卡" variant="soft" size="sm" onPress={() => setCardOpen(true)} />
      </View>

      {/* U3 进度条（同步 Web：4px 渐变轨道，已答/总数） */}
      <View style={{ height: 4, backgroundColor: C.line, flexDirection: "row" }}>
        <View style={{
          flex: Math.max(answeredCount, 0.001),
          backgroundColor: C.primary,
        }} />
        <View style={{ flex: Math.max(total - answeredCount, 0.001) }} />
      </View>

      <ScrollView style={{ flex: 1 }} contentContainerStyle={{ padding: 16, paddingBottom: 40 }} showsVerticalScrollIndicator={false}>
        {error && !q ? (
          <Card deep style={{ padding: 20 }}><Text style={{ color: C.danger, fontSize: 13 }}>{error}</Text></Card>
        ) : !q ? (
          <View style={{ padding: 60, alignItems: "center" }}>
            <ActivityIndicator color={C.primary} size="large" />
            <Text style={{ color: C.inkSoft, fontSize: 13, marginTop: 12 }}>正在加载题目…</Text>
          </View>
        ) : (
          <View style={{ gap: 12 }}>
            <FadeIn key={`${q.instanceId}-${viewMode}`}>
              <Card style={{ gap: 10 }}>
                <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                  <Badge text={`${q.scoreWeight} 分`} tone="primary" />
                  {originals.length > 0 && (
                    <Segmented
                      style={{ flex: 1, maxWidth: 200 }}
                      options={[{ value: "modern", label: "现代排版" }, { value: "original", label: "原题截图" }]}
                      value={viewMode}
                      onChange={setViewMode}
                    />
                  )}
                </View>
                {error ? <Text style={{ color: C.danger, fontSize: 12 }}>{error}</Text> : null}
                {viewMode === "original" ? (
                  originals.length === 0 ? (
                    <Text style={{ color: C.inkSoft, fontSize: 13 }}>该题没有原始试卷截图（可能为人工录入题）。</Text>
                  ) : (
                    originals.map((a) => (
                      <TouchableScale key={a.id} onPress={() => setZoomImg(`${global.__base}/api/v1/content-images/${a.storageKey}`)}>
                        <Card deep style={{ padding: 8 }}>
                          <AutoImage uri={`${global.__base}/api/v1/content-images/${a.storageKey}`} page={a.sourcePage} />
                        </Card>
                      </TouchableScale>
                    ))
                  )
                ) : q.snapshot.options ? (
                  /* D4：题干+选项合并单个 WebView（此前 1+N 个、每个重复加载 KaTeX CDN） */
                  <QuestionKatexView
                    blocks={q.snapshot.contentBlocks ?? []}
                    options={q.snapshot.options}
                    formulaUrls={formulaUrls}
                    answer={answer}
                    onPick={choose}
                    fontSize={currentPrefs().fontSize}
                    lineHeight={currentPrefs().lineHeight}
                  />
                ) : (
                  <KatexView blocks={q.snapshot.contentBlocks ?? []} formulaUrls={formulaUrls} fontSize={currentPrefs().fontSize} lineHeight={currentPrefs().lineHeight} />
                )}
              </Card>
            </FadeIn>

            {/* 选项（客观题）——原卷模式下选项仍是 RN 原生交互（D4 合并渲染仅排版模式） */}
            {q.snapshot.options && viewMode === "original" && (
              <FadeIn delay={70} style={{ gap: 8 }}>
                {q.snapshot.options.map((opt) => {
                  const picked = answer === opt.key;
                  return (
                    <TouchableScale key={opt.key} onPress={() => choose(opt.key)}>
                      <View style={[st.option, picked && st.optionPicked]}>
                        <View style={[st.optionKey, picked && { backgroundColor: C.primary, borderColor: C.primary }]}>
                          <Text style={{ color: picked ? "#FFFDF8" : C.inkSoft, fontWeight: "700", fontSize: 13 }}>{opt.key}</Text>
                        </View>
                        <View style={{ flex: 1 }}>
                          <KatexView blocks={opt.blocks ?? []} formulaUrls={formulaUrls} fontSize={14.5} />
                        </View>
                      </View>
                    </TouchableScale>
                  );
                })}
              </FadeIn>
            )}

            {/* 主观题作答 + 提示 */}
            {!q.snapshot.options && (
              <FadeIn delay={70}>
                <Card style={{ gap: 10 }}>
                  <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>作答</Text>
                  <TextInput
                    style={st.ta}
                    multiline
                    value={answer ?? ""}
                    onChangeText={(t) => { setAnswer(t); dirty.current = true; }}
                    placeholder="输入作答（支持 LaTeX：$...$），可分步骤书写"
                    placeholderTextColor={C.inkFaint}
                    textAlignVertical="top"
                  />
                  <View style={{ flexDirection: "row", gap: 8, alignItems: "center" }}>
                    <Button title={`提示 L${hintLevel + 1}`} variant="soft" size="sm" onPress={askHint} />
                    <Button title="保存作答" variant="ghost" size="sm" onPress={() => save(answer)} />
                  </View>
                  {hintBlocks && (
                    <View style={st.hintBox}>
                      <KatexView blocks={hintBlocks} fontSize={13.5} />
                    </View>
                  )}
                </Card>
              </FadeIn>
            )}

            {/* AI 讲解 */}
            {aiOn && (
              <FadeIn delay={140}>
                <Card style={{ gap: 10 }}>
                  <View style={{ flexDirection: "row", gap: 8, alignItems: "center" }}>
                    <Ionicons name="sparkles" size={16} color={C.primary} />
                    <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink, flex: 1 }}>AI 助教</Text>
                    {aiBusy && <ActivityIndicator size="small" color={C.primary} />}
                  </View>
                  <View style={{ flexDirection: "row", gap: 8, flexWrap: "wrap" }}>
                    <Chip label="AI 讲解" onPress={() => askExplain("CONCEPT")} />
                    <Chip label={answer ? "为什么我错了" : "为什么是这个答案"} onPress={() => askExplain(answer ? "WHY_WRONG" : "WHY_CORRECT")} />
                  </View>
                  {aiPanel && <Text style={st.aiPanel}>{aiPanel}</Text>}
                </Card>
              </FadeIn>
            )}

            <FadeIn delay={200} style={{ flexDirection: "row", gap: 8, marginTop: 4 }}>
              <Button title="上一题" variant="ghost" size="md" onPress={() => setOrder(order - 1)} disabled={order <= 1} style={{ flex: 1 }} />
              <Button
                title="下一题"
                variant="soft"
                size="md"
                onPress={() => setOrder(order + 1)}
                disabled={order >= total}
                style={{ flex: 1 }}
              />
              <Button title="交卷" variant="danger" size="md" onPress={submitPaper} style={{ flex: 1 }} />
            </FadeIn>
          </View>
        )}
      </ScrollView>

      {/* 答题卡 */}
      <Sheet visible={cardOpen} onClose={() => setCardOpen(false)} title={`答题卡 · 已答 ${answeredCount}/${total}`}>
        <View style={{ flexDirection: "row", flexWrap: "wrap", gap: 8 }}>
          {(session?.questions ?? []).map((item) => {
            const cur = item.displayOrder === order;
            const done = item.status === "ANSWERED";
            return (
              <TouchableScale key={item.instanceId} onPress={() => { setCardOpen(false); setOrder(item.displayOrder); }}>
                <View style={[st.ansCell, done && { backgroundColor: C.primary, borderColor: C.primary }, cur && { borderWidth: 2.5, borderColor: C.seal }]}>
                  <Text style={{ color: done ? "#FFFDF8" : C.inkSoft, fontWeight: "700", fontSize: 13 }}>{item.displayOrder}</Text>
                </View>
              </TouchableScale>
            );
          })}
        </View>
        <View style={{ flexDirection: "row", gap: 14, marginTop: 14 }}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 5 }}>
            <View style={{ width: 12, height: 12, borderRadius: 4, backgroundColor: C.primary }} />
            <Text style={{ fontSize: 11, color: C.inkSoft }}>已答</Text>
          </View>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 5 }}>
            <View style={{ width: 12, height: 12, borderRadius: 4, backgroundColor: C.bgDeep, borderWidth: 1, borderColor: C.line }} />
            <Text style={{ fontSize: 11, color: C.inkSoft }}>未答</Text>
          </View>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 5 }}>
            <View style={{ width: 12, height: 12, borderRadius: 4, borderWidth: 2, borderColor: C.seal }} />
            <Text style={{ fontSize: 11, color: C.inkSoft }}>当前</Text>
          </View>
        </View>
      </Sheet>

      {/* 原图放大 */}
      <Modal visible={!!zoomImg} transparent onRequestClose={() => setZoomImg(null)}>
        <Pressable style={st.zoomMask} onPress={() => setZoomImg(null)}>
          <ScrollView
            style={{ flex: 1 }}
            contentContainerStyle={{ flexGrow: 1, justifyContent: "center" }}
            maximumZoomScale={3}
            showsVerticalScrollIndicator={false}
          >
            {zoomImg && <AutoImage uri={zoomImg} />}
          </ScrollView>
          <Text style={{ color: "rgba(255,253,248,0.8)", textAlign: "center", padding: 16, fontSize: 12 }}>点按任意处关闭 · 双指缩放</Text>
        </Pressable>
      </Modal>
    </View>
  );
}

/** 自适应宽度图片（按原图宽高比，铺满 92% 屏宽）。 */
function AutoImage({ uri, page }) {
  const [size, setSize] = useState(null);
  useEffect(() => {
    Image.getSize(uri, (w, h) => setSize({ w, h }), () => setSize({ w: 1080, h: 800 }));
  }, [uri]);
  return (
    <View style={{ alignItems: "center", gap: 4 }}>
      {size ? (
        <Image source={{ uri }} style={{ width: "92%", aspectRatio: size.w / size.h, resizeMode: "contain", borderRadius: 8 }} />
      ) : (
        <View style={{ height: 120, alignItems: "center", justifyContent: "center" }}>
          <ActivityIndicator color={C.inkFaint} />
        </View>
      )}
      {page != null && <Text style={{ fontSize: 11, color: C.inkFaint }}>原卷第 {page} 页</Text>}
    </View>
  );
}

function collectFallbackIds(snapshot) {
  const out = new Set();
  function walk(blocks) {
    if (!Array.isArray(blocks)) return;
    for (const b of blocks) {
      if (b && typeof b === "object") {
        if (b.type === "latex" && typeof b.fallbackFormulaId === "number") out.add(b.fallbackFormulaId);
        if (Array.isArray(b.blocks)) walk(b.blocks);
      }
    }
  }
  if (snapshot) {
    walk(snapshot.contentBlocks);
    walk(snapshot.options);
  }
  return [...out];
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  topbar: {
    flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 10,
    backgroundColor: C.bgCard, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: C.hairline,
  },
  cardBtn: { paddingHorizontal: 12, paddingVertical: 7, borderRadius: R.pill, backgroundColor: C.primarySoft },
  option: {
    flexDirection: "row", gap: 10, alignItems: "center", borderWidth: 1.5, borderColor: C.line,
    borderRadius: R.md, padding: 12, backgroundColor: C.bgCard,
  },
  optionPicked: { borderColor: C.primary, backgroundColor: C.primarySoft },
  optionKey: {
    width: 26, height: 26, borderRadius: 13, borderWidth: 1.5, borderColor: C.line,
    alignItems: "center", justifyContent: "center", backgroundColor: C.bgCard,
  },
  ta: {
    borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 12, fontSize: 15, color: C.ink,
    backgroundColor: "#FFFDF8", minHeight: 160, lineHeight: 24,
  },
  ghostBtn: { paddingHorizontal: 14, paddingVertical: 8, borderRadius: R.pill, backgroundColor: C.primarySoft },  hintBox: { backgroundColor: C.bgDeep, borderRadius: R.md, padding: 10 },
  aiPanel: { fontSize: 13.5, lineHeight: 22, color: C.ink, backgroundColor: "#F0F2FB", borderRadius: R.md, padding: 12 },
  ansCell: {
    width: 44, height: 44, borderRadius: 12, borderWidth: 1, borderColor: C.line, backgroundColor: C.bgCard,
    alignItems: "center", justifyContent: "center",
  },
  zoomMask: { flex: 1, backgroundColor: "rgba(20,22,30,0.94)" },
});
