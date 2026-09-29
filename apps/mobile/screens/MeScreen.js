/**
 * 我的屏（与 Web /profile 对齐）：
 * 头像（相册上传）/昵称/改密 + 数据导出（分享 JSON）/注销账号（二次确认）/法律信息。
 */
import { useEffect, useState } from "react";
import { Alert, Image, StyleSheet, Text, TextInput, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import * as ImagePicker from "expo-image-picker";
import * as FileSystem from "expo-file-system";
import * as Sharing from "expo-sharing";
import { http, getToken, setToken, getBase } from "../api";
import { C, R } from "../theme";
import { Badge, Card, FadeIn, PrimaryButton, SectionTitle, TouchableScale } from "../components/ui";

export function MeScreen({ onLogout, onOpenLegal }) {
  const [ver, setVer] = useState(null);
  const [me, setMe] = useState(null);
  const [base, setBase] = useState("");
  const [nick, setNick] = useState("");
  const [msg, setMsg] = useState("");
  const [busy, setBusy] = useState(false);
  const [oldPw, setOldPw] = useState("");
  const [newPw, setNewPw] = useState("");
  const [newPw2, setNewPw2] = useState("");

  const loadMe = () => http.get("/auth/me").then((m) => { setMe(m); setNick(m.nickname); }).catch(() => setMe(null));
  useEffect(() => {
    loadMe();
    getBase().then((b) => {
      global.__base = b;
      setBase(b);
      fetch(b + "/version").then((r) => r.json()).then(setVer).catch(() => setVer(null));
    });
  }, []);
  const avatarUri = me?.avatarUrl && base ? base + me.avatarUrl : null;

  async function pickAvatar() {
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      setMsg("未授权访问相册");
      return;
    }
    const r = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ["images"], quality: 0.85, allowsMultipleSelection: false });
    const asset = r.assets?.[0];
    if (r.canceled || !asset) return;
    setBusy(true);
    setMsg("");
    try {
      const name = asset.fileName || "avatar.jpg";
      const type = name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
      const res = await http.upload("/me/avatar", { uri: asset.uri, name, type });
      setMe({ ...me, avatarUrl: res.avatarUrl });
      setMsg("头像已更新");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "上传失败");
    } finally {
      setBusy(false);
    }
  }

  async function saveNick() {
    setBusy(true);
    setMsg("");
    try {
      const next = await http.patch("/me", { nickname: nick.trim() });
      setMe(next);
      setMsg("昵称已保存");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "保存失败");
    } finally {
      setBusy(false);
    }
  }

  async function savePw() {
    if (newPw !== newPw2) {
      setMsg("两次输入的新密码不一致");
      return;
    }
    setBusy(true);
    setMsg("");
    try {
      await http.put("/me/password", { oldPassword: oldPw, newPassword: newPw });
      setMsg("密码已修改（其他设备需重新登录）");
      setOldPw(""); setNewPw(""); setNewPw2("");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "修改失败");
    } finally {
      setBusy(false);
    }
  }

  async function exportData() {
    setBusy(true);
    setMsg("");
    try {
      const res = await http.get("/account/export");
      // GET 导出返回裸 JSON（无 Result 封套）——序列化成文件分享
      const body = typeof res === "string" ? res : JSON.stringify(res, null, 2);
      const file = `${FileSystem.cacheDirectory}yanxi-account-export.json`;
      await FileSystem.writeAsStringAsync(file, body, { encoding: FileSystem.EncodingType.UTF8 });
      if (await Sharing.isAvailableAsync()) {
        await Sharing.shareAsync(file, { mimeType: "application/json", dialogTitle: "导出我的数据" });
        setMsg("已生成导出文件");
      } else {
        setMsg(`导出文件：${file}`);
      }
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "导出失败");
    } finally {
      setBusy(false);
    }
  }

  function deactivate() {
    Alert.alert(
      "注销账号",
      "该操作不可恢复：账号将被停用并脱敏，训练数据保留用于统计。确定注销吗？",
      [
        { text: "取消", style: "cancel" },
        {
          text: "确认注销",
          style: "destructive",
          onPress: async () => {
            try {
              await http.post("/account/deactivate", undefined, { headers: { "X-Confirm": "DELETE-ACCOUNT" } });
              await setToken(null);
              onLogout();
            } catch (e) {
              Alert.alert("注销失败", e.message);
            }
          },
        },
      ],
    );
  }

  return (
    <View style={{ gap: 14 }}>
      <FadeIn delay={0}>
        <Card style={{ flexDirection: "row", gap: 14, alignItems: "center" }}>
          <TouchableScale onPress={pickAvatar} disabled={busy}>
            <View>
              {avatarUri ? (
                <Image source={{ uri: avatarUri }} style={st.avatar} />
              ) : (
                <View style={[st.avatar, { backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" }]}>
                  <Text style={{ fontSize: 26, fontWeight: "800", color: C.primary }}>{(me?.nickname || "?")[0].toUpperCase()}</Text>
                </View>
              )}
              <View style={st.avatarHint}>
                <Text style={{ color: "#FFFDF8", fontSize: 10 }}>{busy ? "…" : "换"}</Text>
              </View>
            </View>
          </TouchableScale>
          <View style={{ flex: 1, gap: 3 }}>
            <Text style={{ fontSize: 18, fontWeight: "800", color: C.ink }}>{me?.nickname ?? "…"}</Text>
            <Text style={{ fontSize: 12, color: C.inkSoft }}>{me?.email ?? ""}</Text>
            <View style={{ flexDirection: "row", gap: 6, marginTop: 2 }}>
              <Badge text={ROLE_LABEL[me?.role] ?? me?.role ?? ""} tone="primary" />
              <Badge text="纸墨 v2" tone="seal" />
            </View>
          </View>
        </Card>
      </FadeIn>

      <FadeIn delay={70}>
        <Card style={{ gap: 10 }}>
          <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>昵称</Text>
          <View style={{ flexDirection: "row", gap: 8 }}>
            <TextInput style={[st.input, { flex: 1 }]} value={nick} onChangeText={setNick} maxLength={32} placeholderTextColor={C.inkFaint} />
            <PrimaryButton title="保存" onPress={saveNick} disabled={busy || !nick.trim() || nick.trim() === me?.nickname} style={{ paddingHorizontal: 20 }} />
          </View>
        </Card>
      </FadeIn>

      <FadeIn delay={130}>
        <Card style={{ gap: 10 }}>
          <Text style={{ fontSize: 14, fontWeight: "700", color: C.ink }}>修改密码</Text>
          <TextInput style={st.input} placeholder="原密码" value={oldPw} onChangeText={setOldPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <TextInput style={st.input} placeholder="新密码（至少 8 位）" value={newPw} onChangeText={setNewPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <TextInput style={st.input} placeholder="确认新密码" value={newPw2} onChangeText={setNewPw2} secureTextEntry placeholderTextColor={C.inkFaint} />
          <PrimaryButton title="修改密码" onPress={savePw} disabled={busy || !oldPw || newPw.length < 8 || !newPw2} />
          <Text style={{ fontSize: 11, color: C.inkFaint }}>修改成功后其他设备需重新登录</Text>
        </Card>
      </FadeIn>

      <FadeIn delay={190}>
        <SectionTitle title="账号与数据" />
        <Card style={{ gap: 4 }}>
          <Row icon="download" title="导出我的全部数据" sub="作答/错题/画像 JSON" onPress={exportData} disabled={busy} />
          <Row icon="document-text" title="法律信息" sub="用户协议与隐私政策" onPress={onOpenLegal} />
          <Row icon="warning" title="注销账号（不可恢复）" sub="停用并脱敏，数据保留用于统计" danger onPress={deactivate} />
        </Card>
      </FadeIn>

      {msg ? (
        <FadeIn delay={0}>
          <Card deep style={{ padding: 10 }}>
            <Text style={{ fontSize: 13, color: C.inkSoft }}>{msg}</Text>
          </Card>
        </FadeIn>
      ) : null}

      {ver ? (
        <FadeIn delay={250}>
          <Text style={{ fontSize: 11, color: C.inkFaint, textAlign: "center" }}>
            v{ver.version} · {String(ver.commit).slice(0, 8)} · {ver.environment}
          </Text>
        </FadeIn>
      ) : null}
      <FadeIn delay={300}>
        <PrimaryButton title="退出登录" tone="seal" onPress={async () => { await setToken(null); onLogout(); }} />
      </FadeIn>
    </View>
  );
}

const ROLE_LABEL = { USER: "普通用户", REVIEWER: "审核员", ADMIN: "管理员", SUPER_ADMIN: "超级管理员" };

function Row({ icon, title, sub, onPress, danger, disabled }) {
  return (
    <TouchableScale onPress={onPress} disabled={disabled}>
      <View style={{ flexDirection: "row", alignItems: "center", gap: 12, paddingVertical: 12 }}>
        <View style={{ width: 34, height: 34, borderRadius: 11, backgroundColor: danger ? "#F7E8E2" : C.primarySoft, alignItems: "center", justifyContent: "center" }}>
          <Ionicons name={icon} size={16} color={danger ? C.seal : C.primary} />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={{ fontSize: 14, fontWeight: "600", color: danger ? C.danger : C.ink }}>{title}</Text>
          {sub ? <Text style={{ fontSize: 11, color: C.inkFaint, marginTop: 1 }}>{sub}</Text> : null}
        </View>
        <Ionicons name="chevron-forward" size={15} color={C.inkFaint} />
      </View>
    </TouchableScale>
  );
}

const st = StyleSheet.create({
  avatar: { width: 72, height: 72, borderRadius: 36 },
  avatarHint: { position: "absolute", right: 0, bottom: 0, backgroundColor: C.primary, borderRadius: 11, width: 22, height: 22, alignItems: "center", justifyContent: "center", borderWidth: 2, borderColor: "#FFFDF8" },
  input: { borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 12, fontSize: 15, color: C.ink, backgroundColor: "#FFFDF8" },
});
