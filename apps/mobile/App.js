/**
 * 研析 YanXi · Android v4（纸墨设计系统 + 动效体系 + Web 全功能对齐 + 安全区适配）
 * Tab：首页 / 训练 / 错题 / 数据 / 我的；overlay 路由栈：做题 / 结果 / 专项 / 随机 / 法律。
 * 在线模式（离线同步 P13）。公式 KaTeX WebView 渲染（保真红线）。
 * v4：SafeAreaProvider 贯穿——内容避开状态栏/刘海与底部手势条（上架级适配）。
 */
import { useEffect, useState } from "react";
import { ScrollView, View } from "react-native";
import { StatusBar } from "expo-status-bar";
import { SafeAreaProvider, useSafeAreaInsets } from "react-native-safe-area-context";
import { http, getToken, getBase } from "./api";
import { loadPrefs } from "./lib/prefs";
import { C } from "./theme";
import { Screen } from "./components/nav";
import { TabBar } from "./components/TabBar";
import { LoginScreen } from "./screens/LoginScreen";
import { HomeScreen } from "./screens/HomeScreen";
import { TrainScreen } from "./screens/TrainScreen";
import { WrongBookScreen } from "./screens/WrongBookScreen";
import { StatsScreen } from "./screens/StatsScreen";
import { MeScreen } from "./screens/MeScreen";
import { PracticeScreen } from "./screens/PracticeScreen";
import { ResultScreen } from "./screens/ResultScreen";
import { SpecialScreen } from "./screens/SpecialScreen";
import { RandomScreen } from "./screens/RandomScreen";
import { LegalScreen } from "./screens/LegalScreen";

export default function App() {
  return (
    <SafeAreaProvider>
      <AppShell />
    </SafeAreaProvider>
  );
}

function AppShell() {
  const [tab, setTab] = useState("home");
  const [token, setTok] = useState(null);
  const [dueCount, setDueCount] = useState(0);
  // overlay 路由栈：{name: practice|result|special|random|legal, sessionId?}
  const [route, setRoute] = useState(null);
  // 交卷/离开 overlay 后刷新 tab 屏数据
  const [refreshKey, setRefreshKey] = useState(0);
  const bumpRefresh = () => setRefreshKey((k) => k + 1);

  useEffect(() => {
    getToken().then(setTok);
    getBase().then((b) => { global.__base = b; });
    loadPrefs(); // 阅读偏好（字号/行距）——做题页 currentPrefs() 直接读缓存
  }, []);
  useEffect(() => {
    global.__nav = (t) => { setRoute(null); setTab(t); };
    global.__onAuthExpired = () => { setRoute(null); setTok(null); };
  }, []);
  useEffect(() => {
    if (token) {
      http.get("/wrongbook/today-review").then((d) => setDueCount(Array.isArray(d) ? d.length : 0)).catch(() => {});
    } else {
      setDueCount(0);
    }
  }, [token, refreshKey]);

  const openRoute = (r) => setRoute(r);
  const closeRoute = () => { setRoute(null); bumpRefresh(); };
  const startSession = (sessionId) => setRoute({ name: "practice", sessionId });
  const submitted = (sessionId) => { setRoute({ name: "result", sessionId }); bumpRefresh(); };

  // ---- overlay 屏（全屏，覆盖 Tab 壳）----
  if (route) {
    if (route.name === "practice") {
      return (
        <View style={{ flex: 1, backgroundColor: C.bg }}>
          <StatusBar style="dark" />
          <PracticeScreen
            key={route.sessionId}
            sessionId={route.sessionId}
            onClose={closeRoute}
            onSubmitted={submitted}
          />
        </View>
      );
    }
    if (route.name === "result") {
      return (
        <View style={{ flex: 1, backgroundColor: C.bg }}>
          <StatusBar style="dark" />
          <ResultScreen
            key={route.sessionId}
            sessionId={route.sessionId}
            onClose={closeRoute}
            onGoWrongbook={() => { setRoute(null); setTab("wrong"); bumpRefresh(); }}
          />
        </View>
      );
    }
    if (route.name === "special") {
      return (
        <View style={{ flex: 1, backgroundColor: C.bg }}>
          <StatusBar style="dark" />
          <SpecialScreen onClose={closeRoute} onStart={startSession} />
        </View>
      );
    }
    if (route.name === "random") {
      return (
        <View style={{ flex: 1, backgroundColor: C.bg }}>
          <StatusBar style="dark" />
          <RandomScreen onClose={closeRoute} onStart={startSession} />
        </View>
      );
    }
    if (route.name === "legal") {
      return (
        <View style={{ flex: 1, backgroundColor: C.bg }}>
          <StatusBar style="dark" />
          <LegalScreen onClose={closeRoute} />
        </View>
      );
    }
  }

  // ---- Tab 壳 ----
  return <TabShell {...{ tab, setTab, token, dueCount, refreshKey, openRoute, closeRoute, startSession, setRoute, setTok, bumpRefresh }} />;
}

function TabShell({ tab, setTab, token, dueCount, refreshKey, openRoute, startSession, setRoute, setTok, bumpRefresh }) {
  const insets = useSafeAreaInsets();
  return (
    <View style={s.root}>
      <StatusBar style="dark" />
      <ScrollView
        style={s.body}
        contentContainerStyle={{
          paddingHorizontal: 16,
          paddingTop: insets.top + 12,
          paddingBottom: 132,
        }}
        showsVerticalScrollIndicator={false}
      >
        {!token ? (
          <LoginScreen onDone={(t) => { setTok(t); setTab("home"); }} />
        ) : (
          <Screen key={tab}>
            {tab === "home" ? (
              <HomeScreen
                refreshKey={refreshKey}
                onStartSession={startSession}
                onOpenSessionResult={(sid) => setRoute({ name: "result", sessionId: sid })}
                onNav={(t) => setTab(t)}
              />
            ) : tab === "train" ? (
              <TrainScreen onOpenRoute={openRoute} />
            ) : tab === "wrong" ? (
              <WrongBookScreen key={refreshKey} onStartSession={startSession} />
            ) : tab === "stats" ? (
              <StatsScreen key={refreshKey} onStartSession={startSession} />
            ) : (
              <MeScreen
                onLogout={() => { setTok(null); bumpRefresh(); }}
                onOpenLegal={() => setRoute({ name: "legal" })}
              />
            )}
          </Screen>
        )}
      </ScrollView>
      {token ? <TabBar active={tab} onChange={setTab} badges={{ due: dueCount }} /> : null}
    </View>
  );
}

const s = {
  root: { flex: 1, backgroundColor: C.bg },
  body: { flex: 1 },
};
