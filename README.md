# Casio fx-991CN X Android Replica

高还原度复刻 **Casio fx-991CN X（中文版 ClassWiz）** 的原生安卓 App（Kotlin + Jetpack Compose）。

## 核心特性

- **1:1 复刻 50 键实体布局**：包含顶部 4 格太阳能电池板、金属椭圆四向方向键、下沉式「开机」键、金属蓝 `DEL`/`AC` 键，以及金色 `SHIFT`、玫红 `ALPHA`、紫色复数（`i`）、蓝色基数（`DEC/HEX/BIN/OCT`）丝印。
- **4 款经典官方配色**：雅典黑、珍珠白、海洋蓝、樱花粉（可在 `SHIFT + 菜单 (设置)` 实时切换）。
- **真·自然书写显示（Natural-V.P.A.M.）**：2D 树状 AST 数学公式编辑器，支持堆叠分数/带分数、自动伸缩根号/`n` 次方根、上标幂、对数底数、绝对值、定积分 `∫`、数值求导 `d/dx`、求和 `∑`、前置数字自动上提分子、四向键穿梭与多步撤销。
- **精确符号数学引擎**：有理数精确运算、二次根式化简与分母有理化、特殊角精确三角函数、`S⇔D` / `ab/c⇔d/c`、度分秒 `° ' "`、质因数分解 `FACT`、余数除法 `÷R`、工学词头 `ENG`、Gauss-Kronrod 数值定积分、Richardson 数值求导、牛顿法 `SOLVE` 与 `CALC`。
- **完整 10 大模式**：
  1. `1: 计算`（含 47 项科学常数 `SHIFT+7` 与 40 项单位转换 `SHIFT+8`）
  2. `2: 复数`（`a+bi` / `r∠θ`、`arg / Conjg / ReP / ImP`）
  3. `3: 基数`（32 位有符号 `DEC/HEX/BIN/OCT` 及位运算 `and/or/xor/xnor/Not/Neg`）
  4. `4: 矩阵`（`MatA–D` 最高 `4×4`、行列式、逆矩阵、转置、单位阵）
  5. `5: 向量`（`VctA–D` 2D/3D、点积、叉积、夹角、单位向量、模长）
  6. `6: 统计`（1-变量 13 项指标 + 7 种回归模型 + 可选频数列）
  7. `7: 表格`（`f(x)`、`g(x)` 双函数数值表）
  8. `8: 方程/函数`（2~4 元线性方程组 + 2~4 次多项式实/复数根 + 二次函数最值顶点）
  9. `9: 不等式`（2~4 次多项式不等式区间解集）
  10. `0: 比例`（`A:B=X:D`、`A:B=C:X`）

## 构建与测试

```bash
# 运行全部单元测试
gradle testDebugUnitTest

# 构建 Debug APK
gradle assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`。
