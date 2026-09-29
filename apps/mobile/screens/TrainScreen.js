/**
 * 训练中心 Tab：专项训练 / 随机训练入口 + 原卷训练（按试卷 ID）。
 */
import { useState } from "react";
import { Alert, StyleSheet, Text, TextInput, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { http } from "../api";
import { C, R, SHADOW } from "../theme";
import { Card, FadeIn, PrimaryButton, SectionTitle, TouchableScale } from "../components/ui";

export function TrainScreen({ onOpenRoute }) {
  const [paperId, setPaperId] = useState("");
  const [busy, setBusy] = useState(false);

  async function openPaper() {
    setBusy(true);
    try {
      const r = await http.post("/sessions", { mode: "PAPER", paperId: Number(paperId) });
      await http.post(`/sessions/${r.sessionId}/start`);
      onOpenRoute({ name: "practice", sessionId: String(r.sessionId) });
    } catch (e) {
      Alert.alert("创建失败", e.message);
    } finally {
      setBusy(false);
    }
  }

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
        <SectionTitle title="原卷训练" />
        <Card style={{ gap: 12 }}>
          <Text style={{ fontSize: 13, color: C.inkSoft }}>输入试卷 ID，按原卷顺序整卷开练（试卷 ID 在后台「试卷」页查看）。</Text>
          <TextInput style={st.input} placeholder="试卷 ID（如 8001）" value={paperId} onChangeText={setPaperId} keyboardType="number-pad" placeholderTextColor={C.inkFaint} />
          <PrimaryButton title={busy ? "创建中…" : "开始原卷训练"} onPress={openPaper} disabled={!paperId || busy} />
        </Card>
      </FadeIn>

      <FadeIn delay={240}>
        <Card deep style={{ gap: 6 }}>
          <Text style={{ fontSize: 12, color: C.inkFaint }}>金集夹具卷 8001-8003；支持公式 KaTeX 渲染与原题截图切换。</Text>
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
  input: { borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 12, fontSize: 15, color: C.ink, backgroundColor: "#FFFDF8" },
});
