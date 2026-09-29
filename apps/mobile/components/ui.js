/**
 * 研析移动端 UI 组件库（动效核心）：
 * - FadeIn：交错入场（上移+淡入，spring 曲线）
 * - Button：按钮体系（5 变体 × 3 尺寸，涟漪+触感+加载态）
 * - TouchableScale：按压缩放（快计时——跟手不拖沓）
 * - ProgressRing：SVG 环形进度（Animated 插值）
 * - Card / Badge / SectionTitle：纸墨视觉原子
 * - ScreenHeader：安全区顶栏（避开状态栏/刘海——上架级适配）
 * - Skeleton：骨架屏（内容加载态）
 */
import React, { useEffect, useRef, memo } from "react";
import { ActivityIndicator, Animated, Pressable, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import * as Haptics from "expo-haptics";
import Svg, { Circle } from "react-native-svg";
import { C, R, SHADOW } from "../theme";

const Spring = { friction: 7, tension: 40, useNativeDriver: true };

/** 轻触感（真机生效；模拟器/不支持时静默）。 */
function tapHaptic() {
  try {
    Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light).catch(() => {});
  } catch {}
}

/** 交错入场容器：delay 毫秒后上移+淡入。 */
export function FadeIn({ delay = 0, y = 18, children, style }) {
  const v = useRef(new Animated.Value(0)).current;
  const ty = useRef(new Animated.Value(y)).current;
  useEffect(() => {
    const t = setTimeout(() => {
      Animated.parallel([
        Animated.timing(v, { toValue: 1, duration: 460, useNativeDriver: true }),
        Animated.spring(ty, { toValue: 0, friction: 7, tension: 42, useNativeDriver: true }),
      ]).start();
    }, delay);
    return () => clearTimeout(t);
  }, [v, ty, delay]);
  return (
    <Animated.View style={[{ opacity: v, transform: [{ translateY: ty }] }, style]}>
      {children}
    </Animated.View>
  );
}

/** 按压缩放（快计时 80/180ms——跟手；慢弹簧是"发肉"手感的根源）。 */
export function TouchableScale({ onPress, disabled, style, scaleTo = 0.98, haptic = false, children, ...rest }) {
  const s = useRef(new Animated.Value(1)).current;
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      onPressIn={() => {
        if (haptic) tapHaptic();
        Animated.timing(s, { toValue: scaleTo, duration: 80, useNativeDriver: true }).start();
      }}
      onPressOut={() => Animated.timing(s, { toValue: 1, duration: 180, useNativeDriver: true }).start()}
      {...rest}
    >
      <Animated.View style={[style, { transform: [{ scale: s }] }]}>{children}</Animated.View>
    </Pressable>
  );
}

// ---------- 按钮体系（观感与手感的核心） ----------

const BTN_VARIANTS = {
  /** 主操作：一屏至多一个 */
  primary: { bg: C.primary, fg: "#FFFEFB", ripple: "rgba(255,255,255,0.22)", shadow: true },
  /** 次操作：主操作的轻量伴随（预览/保存/继续类） */
  soft: { bg: C.primarySoft, fg: C.primary, ripple: "rgba(58,88,197,0.12)" },
  /** 弱操作/导航：描边轻量 */
  ghost: { bg: "#FFFEFB", fg: C.ink, border: true, ripple: "rgba(38,42,50,0.07)" },
  /** 危险/终结操作：交卷、注销 */
  danger: { bg: C.seal, fg: "#FFFEFB", ripple: "rgba(255,255,255,0.22)", shadow: true },
  dangerSoft: { bg: "#F7E8E2", fg: C.seal, ripple: "rgba(181,72,45,0.12)" },
  /** 纯文字链接 */
  text: { bg: "transparent", fg: C.primary },
};

const BTN_SIZES = {
  lg: { h: 52, px: 18, fs: 16, gap: 8 },
  md: { h: 46, px: 16, fs: 14.5, gap: 7 },
  sm: { h: 36, px: 14, fs: 13, gap: 6 },
};

/**
 * 按钮统一组件。
 * - 手感：原生涟漪（android_ripple）+ 80ms 快缩放 + 轻触感（真机）；
 * - 状态：disabled 只降透明度（保留色彩身份，不脏灰）；loading 换指示器并锁定按压；
 * - 层级：primary 一屏一个，其余用 soft/ghost——满屏实底按钮是"重"的根源。
 */
export function Button({
  title,
  onPress,
  variant = "primary",
  size = "md",
  disabled = false,
  loading = false,
  icon,
  block = false,
  style,
  textStyle,
}) {
  const v = BTN_VARIANTS[variant] ?? BTN_VARIANTS.primary;
  const s = BTN_SIZES[size] ?? BTN_SIZES.md;
  const off = disabled || loading;
  const sc = useRef(new Animated.Value(1)).current;
  return (
    <Pressable
      onPress={onPress}
      disabled={off}
      onPressIn={() => {
        if (!off) {
          tapHaptic();
          Animated.timing(sc, { toValue: 0.97, duration: 80, useNativeDriver: true }).start();
        }
      }}
      onPressOut={() => Animated.timing(sc, { toValue: 1, duration: 180, useNativeDriver: true }).start()}
      android_ripple={variant === "text" || off ? undefined : { color: v.ripple, foreground: true }}
    >
      <Animated.View
        style={[
          {
            height: s.h,
            paddingHorizontal: s.px,
            borderRadius: variant === "text" ? R.sm : 14,
            backgroundColor: v.bg,
            borderWidth: v.border ? 1.5 : 0,
            borderColor: v.border ? C.line : "transparent",
            alignItems: "center",
            justifyContent: "center",
            flexDirection: "row",
            gap: s.gap,
            alignSelf: block ? "stretch" : "auto",
            opacity: disabled ? 0.4 : 1,
            overflow: "hidden",
          },
          v.shadow && !off && SHADOW.card,
          style,
        ]}
      >
        {loading ? (
          <ActivityIndicator size="small" color={v.fg} />
        ) : (
          <>
            {icon}
            <Text style={[{ color: v.fg, fontSize: s.fs, fontWeight: "700", letterSpacing: 0.3 }, textStyle]} numberOfLines={1}>
              {title}
            </Text>
          </>
        )}
      </Animated.View>
    </Pressable>
  );
}

/** 兼容别名：旧调用（PrimaryButton）自动获得新手感；新代码请用 Button + variant。 */
export function PrimaryButton(props) {
  return <Button {...props} tone={undefined} variant={props.tone === "seal" ? "danger" : "primary"} />;
}

/** SVG 环形进度（正确率/掌握度）。 */
export function ProgressRing({ size = 84, stroke = 8, ratio = 0, color = C.primary, track = C.bgDeep, label, sub }) {
  const anim = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    Animated.timing(anim, { toValue: ratio, duration: 900, useNativeDriver: false }).start();
  }, [ratio, anim]);
  const r0 = (size - stroke) / 2;
  const circ = 2 * Math.PI * r0;
  return (
    <View style={{ width: size, height: size, alignItems: "center", justifyContent: "center" }}>
      <Svg width={size} height={size}>
        <Circle cx={size / 2} cy={size / 2} r={r0} stroke={track} strokeWidth={stroke} fill="none" />
        <AnimatedCircle
          cx={size / 2}
          cy={size / 2}
          r={r0}
          stroke={color}
          strokeWidth={stroke}
          fill="none"
          strokeCap="round"
          strokeDasharray={`${circ} ${circ}`}
          strokeDashoffset={anim.interpolate({ inputRange: [0, 1], outputRange: [circ, circ * (1 - ratio)] })}
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
        />
      </Svg>
      <View style={{ position: "absolute", alignItems: "center" }}>
        <Text style={{ fontSize: size > 60 ? 18 : 13, fontWeight: "700", color: C.ink }}>{label}</Text>
        {sub ? <Text style={{ fontSize: 10, color: C.inkFaint }}>{sub}</Text> : null}
      </View>
    </View>
  );
}

const AnimatedCircle = Animated.createAnimatedComponent(Circle);

/** 纸墨卡片。 */
export function Card({ style, children, deep = false }) {
  return (
    <View style={[st.card, deep && { backgroundColor: C.bgDeep }, style]}>{children}</View>
  );
}

/** 徽章（状态/计数）。 */
export function Badge({ text, tone = "neutral", style }) {
  const tones = {
    neutral: { bg: C.bgDeep, fg: C.inkSoft },
    primary: { bg: C.primarySoft, fg: C.primary },
    success: { bg: C.successSoft, fg: C.success },
    danger: { bg: C.dangerSoft, fg: C.danger },
    warning: { bg: C.warningSoft, fg: C.warning },
    seal: { bg: "#F7E8E2", fg: C.seal },
  };
  const t = tones[tone] ?? tones.neutral;
  return (
    <View style={[st.badge, { backgroundColor: t.bg }, style]}>
      <Text style={{ color: t.fg, fontSize: 11, fontWeight: "600" }}>{text}</Text>
    </View>
  );
}

/** 区块标题（竖签装饰 + 标题 + 可选动作）。 */
export function SectionTitle({ title, action }) {
  return (
    <View style={{ flexDirection: "row", alignItems: "center", marginBottom: 10 }}>
      <View style={{ width: 4, height: 16, borderRadius: 2, backgroundColor: C.primary, marginRight: 8 }} />
      <Text style={{ fontSize: 16, fontWeight: "700", color: C.ink, flex: 1 }}>{title}</Text>
      {action}
    </View>
  );
}

/** 分段切换（登录/注册、专项/随机等二到多段）。 */
export function Segmented({ options, value, onChange, style }) {
  return (
    <View style={[st.seg, style]}>
      {options.map((o) => {
        const on = o.value === value;
        return (
          <TouchableScale key={String(o.value)} onPress={() => onChange(o.value)} style={{ flex: 1 }}>
            <View style={[st.segBtn, on && { backgroundColor: C.bgCard, ...SHADOW.card }]}>
              <Text style={{ color: on ? C.primary : C.inkSoft, fontSize: 13, fontWeight: "700", textAlign: "center" }}>
                {o.label}
              </Text>
            </View>
          </TouchableScale>
        );
      })}
    </View>
  );
}

/** 可选胶囊（多选/单选集合）。 */
export function Chip({ label, on, onPress, style }) {
  return (
    <TouchableScale onPress={onPress} disabled={!onPress} style={[st.chip, on && st.chipOn, style]}>
      <Text style={{ color: on ? C.primary : C.inkSoft, fontSize: 12.5, fontWeight: "600" }}>{label}</Text>
    </TouchableScale>
  );
}

/** 底部弹层（答题卡/错因标注/选择器）。 */
export function Sheet({ visible, onClose, title, children }) {
  if (!visible) return null;
  return (
    <View style={st.sheetMask}>
      <Pressable style={{ flex: 1 }} onPress={onClose} />
      <FadeIn y={60} style={st.sheet}>
        <View style={{ flexDirection: "row", alignItems: "center", marginBottom: 12 }}>
          <View style={{ width: 4, height: 16, borderRadius: 2, backgroundColor: C.primary, marginRight: 8 }} />
          <Text style={{ fontSize: 16, fontWeight: "700", color: C.ink, flex: 1 }}>{title}</Text>
          <TouchableScale onPress={onClose} style={{ padding: 4 }}>
            <Text style={{ color: C.inkFaint, fontSize: 18 }}>✕</Text>
          </TouchableScale>
        </View>
        {children}
      </FadeIn>
    </View>
  );
}

/** 空状态（字 + 说明）。 */
export function EmptyState({ glyph = "空", text }) {
  return (
    <View style={{ alignItems: "center", padding: 26, gap: 6 }}>
      <Text style={{ fontSize: 28, color: C.inkFaint, fontFamily: "serif" }}>{glyph}</Text>
      <Text style={{ color: C.inkSoft, fontSize: 13, textAlign: "center" }}>{text}</Text>
    </View>
  );
}

/**
 * 安全区顶栏（overlay 屏统一）：自动避开状态栏/刘海；标题 + 左侧可选返回 + 右侧动作。
 * 替代各屏手写 paddingTop——状态栏重叠问题的统一解。
 */
export function ScreenHeader({ title, onClose, closeLabel = "完成", right }) {
  const insets = useSafeAreaInsets();
  return (
    <View style={[st.header, { paddingTop: insets.top + 10 }]}>
      <Text style={st.headerTitle} numberOfLines={1}>{title}</Text>
      {right ?? (onClose ? (
        <Text onPress={onClose} style={st.headerAction}>{closeLabel}</Text>
      ) : null)}
    </View>
  );
}

/** 骨架屏（加载态）：脉冲呼吸的占位块。 */
export function Skeleton({ width = "100%", height = 16, radius = 8, style }) {
  const op = useRef(new Animated.Value(0.45)).current;
  useEffect(() => {
    const loop = Animated.loop(Animated.sequence([
      Animated.timing(op, { toValue: 1, duration: 700, useNativeDriver: true }),
      Animated.timing(op, { toValue: 0.45, duration: 700, useNativeDriver: true }),
    ]));
    loop.start();
    return () => loop.stop();
  }, [op]);
  return (
    <Animated.View
      style={[{ width, height, borderRadius: radius, backgroundColor: C.bgDeep, opacity: op }, style]}
    />
  );
}

/** 列表骨架（整卡占位）。 */
export function CardSkeleton({ lines = 3 }) {
  return (
    <Card style={{ gap: 10 }}>
      {Array.from({ length: lines }).map((_, i) => (
        <Skeleton key={i} width={i === lines - 1 ? "60%" : "100%"} height={14} />
      ))}
    </Card>
  );
}

const st = StyleSheet.create({
  card: {
    backgroundColor: C.bgCard,
    borderRadius: R.lg,
    padding: 16,
    ...SHADOW.card,
  },
  badge: {
    paddingHorizontal: 9,
    paddingVertical: 3,
    borderRadius: R.pill,
    alignSelf: "flex-start",
  },
  seg: {
    flexDirection: "row",
    backgroundColor: C.bgDeep,
    borderRadius: R.md,
    padding: 3,
    gap: 3,
  },
  segBtn: { paddingVertical: 8, borderRadius: 11, alignItems: "center" },
  chip: {
    paddingHorizontal: 13,
    paddingVertical: 7,
    borderRadius: R.pill,
    backgroundColor: C.bgDeep,
    marginRight: 8,
    marginBottom: 8,
  },
  chipOn: { backgroundColor: C.primarySoft, borderWidth: 1, borderColor: "rgba(58,88,197,0.35)" },
  sheetMask: {
    position: "absolute", left: 0, right: 0, top: 0, bottom: 0,
    backgroundColor: "rgba(27,30,40,0.45)", justifyContent: "flex-end", zIndex: 100,
  },
  sheet: {
    backgroundColor: C.bg, borderTopLeftRadius: R.xl, borderTopRightRadius: R.xl,
    padding: 20, paddingBottom: 40, maxHeight: "78%", ...SHADOW.float,
  },
  header: {
    flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 12,
    backgroundColor: C.bgCard, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: C.hairline,
  },
  headerTitle: { fontSize: 17, fontWeight: "800", color: C.ink, letterSpacing: 0.3, flex: 1 },
  headerAction: { color: C.primary, fontSize: 14, fontWeight: "600", padding: 6 },
});
