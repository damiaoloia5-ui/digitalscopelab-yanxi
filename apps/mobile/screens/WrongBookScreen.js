/**
 * 错题本屏（与 Web /wrongbook 对齐）：
 * 今日待复习（一键复习）+ 筛选（状态/排序/错误类型）+ 错因标注（Sheet 多选）+ 单题重练直达做题。
 */
import { useCallback, useEffect, useState } from "react";
import { Alert, Text, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R } from "../theme";
import { Badge, Button, Card, CardSkeleton, Chip, EmptyState, FadeIn, SectionTitle, Sheet } from "../components/ui";

const ERROR_TYPES = ["概念错误", "计算错误", "审题错误", "记忆错误", "方法错误", "步骤遗漏", "粗心", "时间不足"];

/** error_types 归一化：接口可能返回数组或 JSON 字符串（MySQL JSON 列直出），一律转数组。 */
function normTypes(v) {
  if (Array.isArray(v)) return v.filter(Boolean);
  if (typeof v === "string" && v.trim()) {
    try {
      const parsed = JSON.parse(v);
      if (Array.isArray(parsed)) return parsed.filter(Boolean);
    } catch {}
    return v.split(/[、,，]/).map((s) => s.trim()).filter(Boolean);
  }
  return [];
}

export function WrongBookScreen({ onStartSession }) {
  const [rows, setRows] = useState(null);
  const [due, setDue] = useState(null);
  const [status, setStatus] = useState("");
  const [errorType, setErrorType] = useState("");
  const [sort, setSort] = useState("RECENT");
  const [annotating, setAnnotating] = useState(null);
  const [picked, setPicked] = useState([]);

  const load = useCallback(() => {
    const params = new URLSearchParams({ sort, page: "1", size: "50" });
    if (status) params.set("status", status);
    if (errorType) params.set("errorType", errorType);
    http.get(`/wrongbook?${params}`).then(setRows).catch(() => setRows([]));
    http.get("/wrongbook/today-review").then(setDue).catch(() => setDue([]));
  }, [status, errorType, sort]);
  useEffect(load, [load]);

  async function startReview(ids) {
    try {
      const created = await http.post("/wrongbook/review-session", ids ? { questionIds: ids } : {});
      await http.post(`/sessions/${created.sessionId}/start`);
      onStartSession(String(created.sessionId));
    } catch (e) {
      Alert.alert("创建失败", e.message);
    }
  }

  async function saveTypes() {
    try {
      await http.patch(`/wrongbook/${annotating}/error-types`, picked);
      Alert.alert("已保存", "错误类型已更新");
      setAnnotating(null);
      load();
    } catch (e) {
      Alert.alert("保存失败", e.message);
    }
  }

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
              <Text style={{ fontSize: 12, color: C.inkSoft }}>{due ? `${due.length} 题到期 · SM-2 间隔（1/3/7/14/30 天）` : "加载中…"}</Text>
            </View>
            {due?.length > 0 ? <Button title="开始复习" variant="soft" size="sm" onPress={() => startReview()} /> : null}
          </View>
          {due?.length > 0 && (
            <View style={{ gap: 6 }}>
              {due.slice(0, 5).map((d) => (
                <View key={d.question_id} style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                  <Text style={{ fontSize: 12, color: C.inkFaint, fontFamily: "monospace" }}>#{String(d.question_id).slice(-6)}</Text>
                  <Badge text={`错 ${d.wrong_count} 次`} tone="danger" />
                  <Badge text={`间隔 ${d.sm_interval} 天`} />
                  <View style={{ flex: 1 }} />
                  <Text style={{ color: C.primary, fontSize: 12, fontWeight: "600" }} onPress={() => startReview([d.question_id])}>重练本题</Text>
                </View>
              ))}
              {due.length > 5 && <Text style={{ fontSize: 11, color: C.inkFaint }}>…共 {due.length} 题</Text>}
            </View>
          )}
        </Card>
      </FadeIn>

      <FadeIn delay={70}>
        <SectionTitle title="筛选" />
        <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
          <Chip label="全部状态" on={!status} onPress={() => setStatus("")} />
          <Chip label="未掌握" on={status === "UNMASTERED"} onPress={() => setStatus("UNMASTERED")} />
          <Chip label="已掌握" on={status === "MASTERED"} onPress={() => setStatus("MASTERED")} />
          <Chip label="最近错误" on={sort === "RECENT"} onPress={() => setSort("RECENT")} />
          <Chip label="高频错题" on={sort === "FREQ"} onPress={() => setSort("FREQ")} />
          <Chip label={errorType ? `错因·${errorType}` : "全部错误类型"} on={!!errorType} onPress={() => setAnnotating("FILTER")} />
        </View>
      </FadeIn>

      <FadeIn delay={130}>
        <SectionTitle title="错题档案" action={<Text style={{ fontSize: 12, color: C.inkFaint }}>{rows?.length ?? 0} 条</Text>} />
        {rows === null ? (
          <CardSkeleton lines={4} />
        ) : rows.length === 0 ? (
          <Card deep><EmptyState glyph="赞" text="暂无错题记录——保持全对也不错" /></Card>
        ) : (
          <View style={{ gap: 8 }}>
            {Object.entries(
              rows.reduce((acc, e) => {
                const key = e.scheme_name ?? "未分科";
                (acc[key] ??= []).push(e);
                return acc;
              }, {}),
            ).map(([schemeName, group]) => (
              <View key={schemeName} style={{ gap: 8 }}>
                <View style={{ flexDirection: "row", alignItems: "center", gap: 8, paddingVertical: 2 }}>
                  <View style={{ paddingHorizontal: 10, paddingVertical: 3, borderRadius: R.pill, backgroundColor: C.primarySoft }}>
                    <Text style={{ fontSize: 12, fontWeight: "700", color: C.primary }}>{schemeName}</Text>
                  </View>
                  <Text style={{ fontSize: 11, color: C.inkFaint }}>{group.length} 题</Text>
                </View>
                {group.map((e) => (
                  <FadeIn key={e.question_id} delay={20}>
                    <Card style={{ gap: 8, padding: 12 }}>
                      <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                        <Text style={{ fontSize: 12, color: C.inkFaint, fontFamily: "monospace" }}>#{String(e.question_id).slice(-6)}</Text>
                        <Badge text={`错 ${e.wrong_count} 次`} tone="danger" />
                        {e.consecutive_wrong >= 2 ? <Badge text="连错" tone="seal" /> : null}
                        <View style={{ flex: 1 }} />
                        <Badge text={e.status === "MASTERED" ? "已掌握" : "未掌握"} tone={e.status === "MASTERED" ? "success" : "warning"} />
                      </View>
                      <View style={{ flexDirection: "row", alignItems: "center", gap: 6 }}>
                        <Text style={{ fontSize: 11, color: C.inkSoft, flex: 1 }} numberOfLines={1}>
                          {normTypes(e.error_types).length ? normTypes(e.error_types).join("、") : e.status === "MASTERED" ? "已掌握" : e.next_review_at ? `下次复习 ${new Date(e.next_review_at).toLocaleDateString()}` : "等待复习安排"}
                        </Text>
                        <Button title="重练" variant="soft" size="sm" onPress={() => startReview([e.question_id])} />
                        <Button title="标错因" variant="ghost" size="sm" onPress={() => { setAnnotating(e.question_id); setPicked(normTypes(e.error_types)); }} />
                      </View>
                    </Card>
                  </FadeIn>
                ))}
              </View>
            ))}
          </View>
        )}
      </FadeIn>

      {/* 错因标注 / 错因筛选 Sheet */}
      <Sheet
        visible={annotating != null}
        onClose={() => { if (annotating === "FILTER") setErrorType(""); setAnnotating(null); }}
        title={annotating === "FILTER" ? "按错误类型筛选" : `题 #${annotating} 的错误原因`}
      >
        <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
          {ERROR_TYPES.map((t) => {
            const on = annotating === "FILTER" ? errorType === t : picked.includes(t);
            return (
              <Chip
                key={t}
                label={t}
                on={on}
                onPress={() => {
                  if (annotating === "FILTER") setErrorType(errorType === t ? "" : t);
                  else setPicked(on ? picked.filter((x) => x !== t) : [...picked, t]);
                }}
              />
            );
          })}
        </View>
        <View style={{ flexDirection: "row", gap: 10, marginTop: 14 }}>
          {annotating !== "FILTER" && (
            <Button title="保存" variant="primary" size="lg" onPress={saveTypes} style={{ flex: 1 }} />
          )}
          <Button
            title={annotating === "FILTER" ? "确定" : "取消"}
            variant="ghost"
            size="lg"
            onPress={() => setAnnotating(null)}
            style={{ flex: 1 }}
          />
        </View>
      </Sheet>
    </View>
  );
}

