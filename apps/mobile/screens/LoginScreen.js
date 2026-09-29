/**
 * 登录/注册屏（与 Web /login 对齐）：注册成功后自动登录。
 */
import { useState } from "react";
import { Text, TextInput, View } from "react-native";
import { LinearGradient } from "expo-linear-gradient";
import { http, setToken } from "../api";
import { C, R, SHADOW, STAGGER } from "../theme";
import { Card, FadeIn, PrimaryButton, Segmented } from "../components/ui";

export function LoginScreen({ onDone }) {
  const [mode, setMode] = useState("login");
  const [email, setEmail] = useState("");
  const [pass, setPass] = useState("");
  const [nick, setNick] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState("");

  const submit = async () => {
    setBusy(true);
    setErr("");
    try {
      if (mode === "register") {
        await http.post("/auth/register", {
          email,
          password: pass,
          nickname: nick || email.split("@")[0],
        });
      }
      const r = await http.post("/auth/login", { email, password: pass });
      await setToken(r.accessToken);
      onDone(r.accessToken);
    } catch (e) {
      setErr(e instanceof Error ? e.message : "操作失败");
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={{ gap: 18, paddingTop: 12 }}>
      <FadeIn delay={0}>
        <LinearGradient colors={C.gradHero} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={st.brandHero}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
            <Text style={st.brandMark}>研析</Text>
            <View style={st.seal} />
          </View>
          <Text style={st.brandSlogan}>考研真题智能训练平台</Text>
          <Text style={st.brandPoints}>原卷题库 · 逐题批改 · SM-2 间隔复习 · 掌握度画像</Text>
        </LinearGradient>
      </FadeIn>
      <FadeIn delay={STAGGER * 2}>
        <Card style={{ gap: 12 }}>
          <Segmented
            options={[{ value: "login", label: "登录" }, { value: "register", label: "注册" }]}
            value={mode}
            onChange={(v) => { setMode(v); setErr(""); }}
          />
          <View style={{ gap: 6 }}>
            <Text style={st.label}>邮箱</Text>
            <TextInput style={st.input} placeholder="you@example.com" value={email} onChangeText={setEmail} autoCapitalize="none" keyboardType="email-address" placeholderTextColor={C.inkFaint} />
          </View>
          <View style={{ gap: 6 }}>
            <Text style={st.label}>密码</Text>
            <TextInput style={st.input} placeholder={mode === "register" ? "至少 8 位，含字母与数字" : "输入密码"} value={pass} onChangeText={setPass} secureTextEntry placeholderTextColor={C.inkFaint} />
          </View>
          {mode === "register" && (
            <View style={{ gap: 6 }}>
              <Text style={st.label}>昵称（可选）</Text>
              <TextInput style={st.input} placeholder="怎么称呼你" value={nick} onChangeText={setNick} maxLength={32} placeholderTextColor={C.inkFaint} />
            </View>
          )}
          {err ? <Text style={{ color: C.danger, fontSize: 13 }}>{err}</Text> : null}
          <PrimaryButton title={busy ? "处理中…" : mode === "register" ? "注册并登录" : "登 录"} onPress={submit} disabled={busy || !email || !pass} />
          <Text style={{ textAlign: "center", fontSize: 12, color: C.inkFaint }}>数据多端同步 · Web 与 App 功能一致</Text>
        </Card>
      </FadeIn>
    </View>
  );
}

const st = {
  brandHero: { borderRadius: R.xl, padding: 26, gap: 8, ...SHADOW.float },
  brandMark: { color: "#FFFDF8", fontSize: 40, fontWeight: "800", letterSpacing: 6 },
  seal: { width: 10, height: 10, borderRadius: 3, backgroundColor: "#E8A590", transform: [{ rotate: "45deg" }] },
  brandSlogan: { color: "rgba(255,253,248,0.9)", fontSize: 15, marginTop: 6 },
  brandPoints: { color: "rgba(255,253,248,0.6)", fontSize: 12, marginTop: 2 },
  label: { fontSize: 12, color: C.inkSoft, fontWeight: "600" },
  input: { borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 12, fontSize: 15, color: C.ink, backgroundColor: "#FFFDF8" },
};
