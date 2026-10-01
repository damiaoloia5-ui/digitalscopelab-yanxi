/**
 * 登录/注册屏（主流成熟模式）：品牌区 + 大标题表单 + 主按钮 + 底部切换链接。
 * 注册成功自动登录。
 */
import { useState } from "react";
import { Text, TextInput, View } from "react-native";
import { LinearGradient } from "expo-linear-gradient";
import { http, setTokens } from "../api";
import { C, R, SHADOW, STAGGER } from "../theme";
import { Card, FadeIn, PrimaryButton, TouchableScale } from "../components/ui";

export function LoginScreen({ onDone }) {
  const [mode, setMode] = useState("login");
  const [email, setEmail] = useState("");
  const [pass, setPass] = useState("");
  const [nick, setNick] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState("");

  const isLogin = mode === "login";

  const submit = async () => {
    setBusy(true);
    setErr("");
    try {
      if (!isLogin) {
        await http.post("/auth/register", {
          email,
          password: pass,
          nickname: nick || email.split("@")[0],
        });
      }
      const r = await http.post("/auth/login", { email, password: pass });
      await setTokens(r.accessToken, r.refreshToken);
      onDone(r.accessToken);
    } catch (e) {
      setErr(e instanceof Error ? e.message : "操作失败，请稍后再试");
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={{ gap: 18, paddingTop: 8 }}>
      <FadeIn delay={0}>
        <LinearGradient colors={C.gradHero} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={st.brandHero}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
            <Text style={st.brandMark}>研析</Text>
            <View style={st.seal} />
          </View>
          <Text style={st.brandSlogan}>考研真题智能训练平台</Text>
          <Text style={st.brandPoints}>历年真题 · 专项突破 · 智能复习</Text>
        </LinearGradient>
      </FadeIn>

      <FadeIn delay={STAGGER}>
        <Card style={{ gap: 14 }}>
          <View style={{ gap: 2 }}>
            <Text style={st.title}>{isLogin ? "欢迎回来" : "创建账号"}</Text>
            <Text style={st.subtitle}>{isLogin ? "登录后继续你的训练计划" : "一个账号，训练记录多端同步"}</Text>
          </View>

          <View style={{ gap: 6 }}>
            <Text style={st.label}>邮箱</Text>
            <TextInput
              style={st.input}
              placeholder="请输入邮箱"
              value={email}
              onChangeText={setEmail}
              autoCapitalize="none"
              keyboardType="email-address"
              placeholderTextColor={C.inkFaint}
            />
          </View>

          <View style={{ gap: 6 }}>
            <Text style={st.label}>密码</Text>
            <TextInput
              style={st.input}
              placeholder={isLogin ? "请输入密码" : "设置密码（至少 8 位）"}
              value={pass}
              onChangeText={setPass}
              secureTextEntry
              placeholderTextColor={C.inkFaint}
            />
          </View>

          {!isLogin && (
            <View style={{ gap: 6 }}>
              <Text style={st.label}>昵称（选填）</Text>
              <TextInput
                style={st.input}
                placeholder="怎么称呼你"
                value={nick}
                onChangeText={setNick}
                maxLength={32}
                placeholderTextColor={C.inkFaint}
              />
            </View>
          )}

          {err ? <Text style={{ color: C.danger, fontSize: 13, lineHeight: 19 }}>{err}</Text> : null}

          <PrimaryButton
            title={busy ? (isLogin ? "登录中…" : "创建中…") : isLogin ? "登录" : "注册并登录"}
            loading={busy}
            size="lg"
            block
            onPress={submit}
            disabled={busy || !email || !pass}
          />

          <TouchableScale onPress={() => { setMode(isLogin ? "register" : "login"); setErr(""); }} style={{ alignItems: "center", paddingVertical: 6 }}>
            <Text style={{ color: C.inkSoft, fontSize: 13.5 }}>
              {isLogin ? "还没有账号？" : "已有账号？"}
              <Text style={{ color: C.primary, fontWeight: "700" }}>{isLogin ? "立即注册" : "去登录"}</Text>
            </Text>
          </TouchableScale>
        </Card>
      </FadeIn>

      <FadeIn delay={STAGGER * 2}>
        <Text style={{ textAlign: "center", fontSize: 11.5, color: C.inkFaint, lineHeight: 17 }}>
          登录即代表同意《用户协议》与《隐私政策》{"\n"}可在「我的-法律信息」中查看
        </Text>
      </FadeIn>
    </View>
  );
}

const st = {
  brandHero: { borderRadius: R.xl, padding: 26, gap: 8, ...SHADOW.float },
  brandMark: { color: "#FFFEFB", fontSize: 38, fontWeight: "800", letterSpacing: 6 },
  seal: { width: 10, height: 10, borderRadius: 3, backgroundColor: "#E8A590", transform: [{ rotate: "45deg" }] },
  brandSlogan: { color: "rgba(255,254,251,0.92)", fontSize: 15, marginTop: 6 },
  brandPoints: { color: "rgba(255,254,251,0.62)", fontSize: 12, marginTop: 2 },
  title: { fontSize: 24, fontWeight: "800", color: C.ink, letterSpacing: 0.3 },
  subtitle: { fontSize: 13.5, color: C.inkSoft, lineHeight: 19 },
  label: { fontSize: 13, color: C.ink, fontWeight: "600" },
  input: {
    borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 13, fontSize: 16,
    color: C.ink, backgroundColor: "#FFFEFB",
  },
};
