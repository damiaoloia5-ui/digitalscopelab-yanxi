/**
 * 法律信息屏（与 Web /legal 对齐）：用户协议/隐私政策入口与说明（正式文本待法务提供）。
 */
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { C } from "../theme";
import { Card, FadeIn, SectionTitle } from "../components/ui";
import { TopBack } from "./ResultScreen";

export function LegalScreen({ onClose }) {
  return (
    <View style={st.root}>
      <TopBack onClose={onClose} title="法律信息" />
      <ScrollView style={{ flex: 1 }} contentContainerStyle={{ padding: 16, paddingBottom: 40 }}>
        <FadeIn>
          <Card style={{ gap: 12 }}>
            <SectionTitle title="用户协议（要点）" />
            <Text style={st.p}>· 本平台提供的历年真题训练内容仅用于个人学习与备考；</Text>
            <Text style={st.p}>· 账号仅限本人使用，请妥善保管密码；</Text>
            <Text style={st.p}>· 禁止爬取、批量导出题库内容用于商业用途；</Text>
            <Text style={st.p}>· 平台按「尽力而为」提供 AI 讲解等辅助功能，不构成对考试结果的承诺。</Text>
          </Card>
        </FadeIn>
        <FadeIn delay={70}>
          <Card style={{ gap: 12, marginTop: 14 }}>
            <SectionTitle title="隐私政策（要点）" />
            <Text style={st.p}>· 我们收集：邮箱（登录标识）、昵称、作答记录、错题与学习画像——均用于提供训练服务；</Text>
            <Text style={st.p}>· 数据存储于平台服务器，不做第三方共享（除法律要求）；</Text>
            <Text style={st.p}>· 你可随时在「我的 → 导出我的全部数据」获取全部数据副本；</Text>
            <Text style={st.p}>· 注销账号后，邮箱与昵称即脱敏，脱敏统计行保留用于聚合报表。</Text>
          </Card>
        </FadeIn>
        <FadeIn delay={140}>
          <Card deep style={{ marginTop: 14, padding: 14 }}>
            <Text style={{ fontSize: 12, color: C.inkFaint, lineHeight: 20 }}>
              正式协议全文将由法务审定的文本替换本要点页（与 Web 端 /legal 同步）。如有疑问可通过运营邮箱联系我们。
            </Text>
          </Card>
        </FadeIn>
      </ScrollView>
    </View>
  );
}

const st = StyleSheet.create({
  root: { flex: 1, backgroundColor: C.bg },
  p: { fontSize: 13.5, lineHeight: 23, color: C.ink },
});
