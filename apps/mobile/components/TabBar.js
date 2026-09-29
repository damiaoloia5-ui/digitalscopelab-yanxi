/**
 * 浮动 Tab 栏（纸墨风）：圆角悬浮 + 图标 + 活跃胶囊指示 + 待复习角标。
 * 活跃图标带弹性放大，切 Tab 有指示条滑动动画。
 */
import React, { useEffect, useRef } from "react";
import { Animated, Dimensions, Pressable, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Ionicons } from "@expo/vector-icons";
import { C, SHADOW } from "../theme";

const { width } = Dimensions.get("window");

const TABS = [
  { key: "home", label: "首页", icon: "home-outline", iconOn: "home" },
  { key: "train", label: "训练", icon: "grid-outline", iconOn: "grid" },
  { key: "wrong", label: "错题", icon: "book-outline", iconOn: "book", badgeKey: "due" },
  { key: "stats", label: "数据", icon: "stats-chart-outline", iconOn: "stats-chart" },
  { key: "me", label: "我的", icon: "person-outline", iconOn: "person" },
];

export function TabBar({ active, onChange, badges = {} }) {
  const idx = TABS.findIndex((t) => t.key === active);
  const slide = useRef(new Animated.Value(idx)).current;
  const insets = useSafeAreaInsets();
  useEffect(() => {
    Animated.spring(slide, { toValue: idx, friction: 8, tension: 44, useNativeDriver: true }).start();
  }, [idx, slide]);

  const tabW = (width - 32) / TABS.length;

  return (
    <View style={[st.wrap, { paddingBottom: Math.max(insets.bottom, 12) }]}>
      <View style={st.bar}>
        {/* 活跃胶囊背景（滑动）：与 Tab 槽位一一对齐——left=外距16+内距6，步长=槽宽 tabW */}
        <Animated.View
          style={{
            position: "absolute",
            top: 6,
            left: 6,
            width: tabW - 12,
            height: 46,
            borderRadius: 16,
            backgroundColor: C.primarySoft,
            transform: [{ translateX: slide.interpolate({ inputRange: [0, TABS.length - 1], outputRange: [0, tabW * (TABS.length - 1)] }) }],
          }}
        />
        {TABS.map((t) => {
          const on = t.key === active;
          const badge = t.badgeKey ? badges[t.badgeKey] : null;
          return (
            <Pressable key={t.key} style={st.tab} onPress={() => onChange(t.key)} hitSlop={4}>
              <View>
                <Ionicons
                  name={on ? t.iconOn : t.icon}
                  size={22}
                  color={on ? C.primary : C.inkFaint}
                />
                {badge > 0 ? (
                  <View style={st.dot}>
                    <Text style={{ color: "#FFFDF8", fontSize: 9, fontWeight: "700" }}>
                      {badge > 99 ? "99+" : badge}
                    </Text>
                  </View>
                ) : null}
              </View>
              <Text style={[st.label, on && { color: C.primary, fontWeight: "700" }]}>{t.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const st = StyleSheet.create({
  wrap: {
    position: "absolute",
    left: 0,
    right: 0,
    bottom: 0,
    paddingBottom: 20,
    paddingHorizontal: 16,
    backgroundColor: "transparent",
  },
  bar: {
    flexDirection: "row",
    backgroundColor: "#FFFDF8",
    borderRadius: 22,
    padding: 6,
    ...SHADOW.float,
    borderWidth: 1,
    borderColor: "rgba(62,68,110,0.06)",
  },
  tab: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 2,
    paddingVertical: 6,
  },
  label: {
    fontSize: 11,
    color: C.inkFaint,
  },
  dot: {
    position: "absolute",
    top: -4,
    right: -8,
    backgroundColor: C.seal,
    borderRadius: 8,
    minWidth: 16,
    height: 16,
    paddingHorizontal: 3,
    alignItems: "center",
    justifyContent: "center",
  },
});
