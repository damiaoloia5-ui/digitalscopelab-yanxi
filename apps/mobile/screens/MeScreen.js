/**
 * 我的页（成熟设置页模式）：资料卡 + 分组功能列表（修改密码/昵称走底部弹层），
 * 导出/法律/注销/退出为独立行——敏感操作带确认，开发痕迹零暴露。
 */
import { useEffect, useState } from "react";
import { Alert, Image, StyleSheet, Text, TextInput, View } from "react-native";
import { Ionicons } from "@expo/vector-icons";
import * as ImagePicker from "expo-image-picker";
import * as FileSystem from "expo-file-system";
import * as Sharing from "expo-sharing";
import { http, setToken, getBase } from "../api";
import { loadPrefs, savePrefs } from "../lib/prefs";
import { C, R } from "../theme";
import { Badge, Button, Card, Chip, FadeIn, PrimaryButton, SectionTitle, Sheet, TouchableScale } from "../components/ui";

export function MeScreen({ onLogout, onOpenLegal }) {
  const [me, setMe] = useState(null);
  const [base, setBase] = useState("");
  const [msg, setMsg] = useState("");
  const [busy, setBusy] = useState(false);
  // 弹层：null | nick | password | schemes
  const [sheet, setSheet] = useState(null);
  const [nick, setNick] = useState("");
  const [oldPw, setOldPw] = useState("");
  const [newPw, setNewPw] = useState("");
  const [newPw2, setNewPw2] = useState("");
  // 备考科目（选科）：方案按考试分组（数据驱动，未来加科目自动出现）
  const [schemeGroups, setSchemeGroups] = useState([]);
  const [picked, setPicked] = useState([]);
  // 阅读偏好（同步 Web 外观设置）：字号/行距，做题与解析即时生效
  const [prefs, setPrefsState] = useState({ fontSize: 15.5, lineHeight: 1.75 });

  const loadMe = () => http.get("/auth/me").then((m) => { setMe(m); setNick(m.nickname); setPicked((m.targetSchemeIds ?? []).map(Number)); }).catch(() => setMe(null));
  useEffect(() => {
    loadMe();
    loadPrefs().then(setPrefsState);
    getBase().then((b) => {
      global.__base = b;
      setBase(b);
    });
  }, []);
  const avatarUri = me?.avatarUrl && base ? base + me.avatarUrl : null;

  // 科目体系：挂载即拉（行内 sub 要解析所选科目名；弹层复用缓存）
  useEffect(() => {
    if (schemeGroups.length) return;
    http.get("/exams").then(async (exams) => {
      const groups = await Promise.all(
        exams.map(async (e) => ({
          exam: e.name,
          schemes: (await http.get(`/exams/${e.id}/schemes`).catch(() => [])).map((s) => ({ id: Number(s.id), name: s.name })),
        })),
      );
      setSchemeGroups(groups.filter((g) => g.schemes.length));
    }).catch(() => setSchemeGroups([]));
  }, [schemeGroups.length]);

  const pickedNames = schemeGroups.flatMap((g) => g.schemes).filter((s) => picked.includes(s.id)).map((s) => s.name);

  async function toggleScheme(id) {
    const next = picked.includes(id) ? picked.filter((x) => x !== id) : [...picked, id];
    setPicked(next);
    setMsg("");
    try {
      const saved = await http.patch("/me/schemes", { schemeIds: next });
      setPicked((saved.targetSchemeIds ?? []).map(Number));
      setMsg("备考科目已更新");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "保存失败，请重试");
    }
  }

  async function applyPrefs(patch) {
    const next = await savePrefs(patch);
    setPrefsState(next);
  }

  async function pickAvatar() {
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      setMsg("未授权访问相册，请在系统设置中开启");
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
      setMsg(e instanceof Error ? e.message : "上传失败，请重试");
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
      setSheet(null);
      setMsg("昵称已更新");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "保存失败，请重试");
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
      setSheet(null);
      setMsg("密码已修改，其他设备需重新登录");
      setOldPw(""); setNewPw(""); setNewPw2("");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "修改失败，请重试");
    } finally {
      setBusy(false);
    }
  }

  async function exportData() {
    setBusy(true);
    setMsg("");
    try {
      const res = await http.get("/account/export");
      const body = typeof res === "string" ? res : JSON.stringify(res, null, 2);
      const file = `${FileSystem.cacheDirectory}yanxi-data-export.json`;
      await FileSystem.writeAsStringAsync(file, body, { encoding: FileSystem.EncodingType.UTF8 });
      if (await Sharing.isAvailableAsync()) {
        await Sharing.shareAsync(file, { mimeType: "application/json", dialogTitle: "导出我的数据" });
        setMsg("数据文件已生成");
      } else {
        setMsg(`数据文件已保存：${file}`);
      }
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "导出失败，请重试");
    } finally {
      setBusy(false);
    }
  }

  function deactivate() {
    Alert.alert(
      "注销账号",
      "注销后账号将被停用并脱敏，此操作不可恢复。确定要注销吗？",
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
    <View style={{ gap: 16 }}>
      {/* 资料卡 */}
      <FadeIn delay={0}>
        <Card style={{ flexDirection: "row", gap: 14, alignItems: "center" }}>
          <TouchableScale onPress={pickAvatar} disabled={busy}>
            <View>
              {avatarUri ? (
                <Image source={{ uri: avatarUri }} style={st.avatar} />
              ) : (
                <View style={[st.avatar, { backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" }]}>
                  <Text style={{ fontSize: 26, fontWeight: "800", color: C.primary }}>{(me?.nickname || "·")[0].toUpperCase()}</Text>
                </View>
              )}
              <View style={st.avatarHint}>
                <Ionicons name="camera" size={12} color="#FFFEFB" />
              </View>
            </View>
          </TouchableScale>
          <View style={{ flex: 1, gap: 3 }}>
            <Text style={{ fontSize: 19, fontWeight: "800", color: C.ink }}>{me?.nickname ?? "…"}</Text>
            <Text style={{ fontSize: 12.5, color: C.inkSoft }}>{me?.email ?? ""}</Text>
            <View style={{ flexDirection: "row", gap: 6, marginTop: 3 }}>
              <Badge text={ROLE_LABEL[me?.role] ?? "普通用户"} tone="primary" />
            </View>
          </View>
          <Button title="编辑资料" variant="ghost" size="sm" onPress={() => { setNick(me?.nickname ?? ""); setSheet("nick"); }} />
        </Card>
      </FadeIn>

      {msg ? (
        <FadeIn delay={0}>
          <View style={st.toast}>
            <Ionicons name="information-circle-outline" size={15} color={C.primary} />
            <Text style={{ fontSize: 12.5, color: C.inkSoft, flex: 1 }}>{msg}</Text>
          </View>
        </FadeIn>
      ) : null}

      {/* 账号安全 */}
      <FadeIn delay={60}>
        <SectionTitle title="账号与安全" />
        <Card style={st.group}>
          <Row icon="create-outline" title="修改昵称" sub="更改个人昵称" onPress={() => { setNick(me?.nickname ?? ""); setSheet("nick"); }} />
          <Divider />
          <Row icon="lock-closed-outline" title="修改密码" sub="定期更换密码更安全" onPress={() => setSheet("password")} />
        </Card>
      </FadeIn>

      {/* 学习偏好：备考科目（选科，数据驱动）+ 阅读字号/行距 */}
      <FadeIn delay={90}>
        <SectionTitle title="学习偏好" />
        <Card style={st.group}>
          <Row
            icon="library-outline"
            title="备考科目"
            sub={pickedNames.length ? pickedNames.join(" · ") : "未选择——首页与训练展示全部科目"}
            onPress={() => setSheet("schemes")}
          />
          <Divider />
          <View style={{ flexDirection: "row", alignItems: "center", gap: 12, paddingVertical: 13 }}>
            <View style={{ width: 34, height: 34, borderRadius: 11, backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center" }}>
              <Ionicons name="text-outline" size={16} color={C.primary} />
            </View>
            <View style={{ flex: 1, gap: 10, paddingVertical: 2 }}>
              <Stepper
                label="阅读字号"
                value={prefs.fontSize}
                fmt={(v) => `${v.toFixed(1)}px`}
                onStep={(dir) => applyPrefs({ fontSize: Math.round((prefs.fontSize + dir * 0.5) * 10) / 10 })}
                min={14}
                max={20}
              />
              <Stepper
                label="阅读行距"
                value={prefs.lineHeight}
                fmt={(v) => v.toFixed(1)}
                onStep={(dir) => applyPrefs({ lineHeight: Math.round((prefs.lineHeight + dir * 0.1) * 10) / 10 })}
                min={1.4}
                max={2.4}
              />
              <Text style={{ fontSize: 11.5, color: C.inkSoft, lineHeight: (prefs.lineHeight ?? 1.75) * 14 }}>
                预览：设函数 f(x) 在区间上连续，则 ∫f(x)dx 的几何意义为曲边梯形的面积。
              </Text>
            </View>
          </View>
        </Card>
      </FadeIn>

      {/* 数据与服务 */}
      <FadeIn delay={120}>
        <SectionTitle title="数据与服务" />
        <Card style={st.group}>
          <Row icon="download-outline" title="导出我的数据" sub="作答记录、错题本与学习画像" onPress={exportData} disabled={busy} />
          <Divider />
          <Row icon="document-text-outline" title="法律信息" sub="用户协议与隐私政策" onPress={onOpenLegal} />
        </Card>
      </FadeIn>

      {/* 危险区 */}
      <FadeIn delay={180}>
        <Card style={st.group}>
          <Row icon="log-out-outline" title="退出登录" danger onPress={async () => { await setToken(null); onLogout(); }} />
          <Divider />
          <Row icon="warning-outline" title="注销账号" sub="不可恢复，请谨慎操作" danger onPress={deactivate} />
        </Card>
      </FadeIn>

      <Text style={{ textAlign: "center", fontSize: 11, color: C.inkFaint, marginTop: 4 }}>研析 · 让每一道真题都有价值</Text>

      {/* 修改昵称 */}
      <Sheet visible={sheet === "nick"} onClose={() => setSheet(null)} title="修改昵称">
        <View style={{ gap: 12 }}>
          <TextInput style={st.input} value={nick} onChangeText={setNick} maxLength={32} placeholder="输入新昵称" placeholderTextColor={C.inkFaint} />
          <PrimaryButton title={busy ? "保存中…" : "保存"} loading={busy} onPress={saveNick} disabled={busy || !nick.trim() || nick.trim() === me?.nickname} />
        </View>
      </Sheet>

      {/* 备考科目（选科） */}
      <Sheet visible={sheet === "schemes"} onClose={() => setSheet(null)} title="备考科目">
        <View style={{ gap: 14 }}>
          {schemeGroups.length === 0 ? (
            <Text style={{ fontSize: 13, color: C.inkFaint, textAlign: "center", paddingVertical: 12 }}>科目加载中…</Text>
          ) : (
            schemeGroups.map((g) => (
              <View key={g.exam} style={{ gap: 8 }}>
                <Text style={{ fontSize: 11.5, fontWeight: "700", color: C.inkFaint, letterSpacing: 0.4 }}>{g.exam}</Text>
                <View style={{ flexDirection: "row", flexWrap: "wrap", gap: 8 }}>
                  {g.schemes.map((s) => (
                    <Chip key={s.id} label={s.name} on={picked.includes(s.id)} onPress={() => toggleScheme(s.id)} />
                  ))}
                </View>
              </View>
            ))
          )}
          <Text style={{ fontSize: 11.5, color: C.inkFaint, textAlign: "center" }}>可多选（如 数学二 + 408）；点击即保存，首页与训练默认聚焦所选科目</Text>
        </View>
      </Sheet>

      {/* 修改密码 */}
      <Sheet visible={sheet === "password"} onClose={() => setSheet(null)} title="修改密码">
        <View style={{ gap: 12 }}>
          <TextInput style={st.input} placeholder="当前密码" value={oldPw} onChangeText={setOldPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <TextInput style={st.input} placeholder="新密码（至少 8 位）" value={newPw} onChangeText={setNewPw} secureTextEntry placeholderTextColor={C.inkFaint} />
          <TextInput style={st.input} placeholder="再次输入新密码" value={newPw2} onChangeText={setNewPw2} secureTextEntry placeholderTextColor={C.inkFaint} />
          <PrimaryButton title={busy ? "提交中…" : "确认修改"} loading={busy} onPress={savePw} disabled={busy || !oldPw || newPw.length < 8 || !newPw2} />
          <Text style={{ fontSize: 11.5, color: C.inkFaint, textAlign: "center" }}>修改成功后，其他设备需要重新登录</Text>
        </View>
      </Sheet>
    </View>
  );
}

const ROLE_LABEL = { USER: "普通用户", REVIEWER: "审核员", ADMIN: "管理员", SUPER_ADMIN: "超级管理员" };

function Row({ icon, title, sub, onPress, danger, disabled }) {
  return (
    <TouchableScale onPress={onPress} disabled={disabled}>
      <View style={{ flexDirection: "row", alignItems: "center", gap: 12, paddingVertical: 13 }}>
        <View style={{ width: 34, height: 34, borderRadius: 11, backgroundColor: danger ? C.dangerSoft : C.primarySoft, alignItems: "center", justifyContent: "center" }}>
          <Ionicons name={icon} size={16} color={danger ? C.danger : C.primary} />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={{ fontSize: 14.5, fontWeight: "600", color: danger ? C.danger : C.ink }}>{title}</Text>
          {sub ? <Text style={{ fontSize: 11.5, color: C.inkFaint, marginTop: 1 }}>{sub}</Text> : null}
        </View>
        <Ionicons name="chevron-forward" size={15} color={C.inkFaint} />
      </View>
    </TouchableScale>
  );
}

function Divider() {
  return <View style={{ height: StyleSheet.hairlineWidth, backgroundColor: C.hairline, marginLeft: 46 }} />;
}

/** 阅读偏好步进器：−/+ 微调（移动端不用滑条，步进更适合粗手指）。 */
function Stepper({ label, value, fmt, onStep, min, max }) {
  return (
    <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
      <Text style={{ fontSize: 13, fontWeight: "600", color: C.ink, flex: 1 }}>{label}</Text>
      <TouchableScale onPress={() => value > min && onStep(-1)} disabled={value <= min}>
        <View style={{ width: 30, height: 30, borderRadius: 15, backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center", opacity: value <= min ? 0.4 : 1 }}>
          <Ionicons name="remove" size={15} color={C.primary} />
        </View>
      </TouchableScale>
      <Text style={{ fontSize: 13, color: C.inkSoft, minWidth: 46, textAlign: "center" }}>{fmt(value)}</Text>
      <TouchableScale onPress={() => value < max && onStep(1)} disabled={value >= max}>
        <View style={{ width: 30, height: 30, borderRadius: 15, backgroundColor: C.primarySoft, alignItems: "center", justifyContent: "center", opacity: value >= max ? 0.4 : 1 }}>
          <Ionicons name="add" size={15} color={C.primary} />
        </View>
      </TouchableScale>
    </View>
  );
}

const st = StyleSheet.create({
  avatar: { width: 68, height: 68, borderRadius: 34 },
  avatarHint: {
    position: "absolute", right: -2, bottom: -2, backgroundColor: C.primary, borderRadius: 11,
    width: 22, height: 22, alignItems: "center", justifyContent: "center", borderWidth: 2, borderColor: "#FFFEFB",
  },
  editBtn: { paddingHorizontal: 13, paddingVertical: 7, borderRadius: R.pill, backgroundColor: C.primarySoft },
  group: { paddingTop: 4, paddingBottom: 4 },
  toast: {
    flexDirection: "row", alignItems: "center", gap: 8, backgroundColor: C.primarySoft,
    borderRadius: R.md, paddingHorizontal: 12, paddingVertical: 10,
  },
  input: {
    borderWidth: 1, borderColor: C.line, borderRadius: R.md, padding: 13, fontSize: 16,
    color: C.ink, backgroundColor: "#FFFEFB",
  },
});
