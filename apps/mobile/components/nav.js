import { View } from "react-native";

/** 切 Tab 时重挂载 → 触发交错入场动效。 */
export function Screen({ children }) {
  return <View>{children}</View>;
}
