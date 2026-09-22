"""P7 公式金集（计划书 44.6 + 15.1 构造清单全覆盖，200+ 条）。

设计：
- 13 类构造 × 每类 12~20 条，含考研数学真实风格复合公式；
- 金集 = LaTeX 已知正确的「构造金集」（测 KaTeX 渲染/round-trip/视觉 hash 快照），
  区别于 D2 的「识别金集」（截图→LaTeX 人工 GT，49 项，TD-006 继续扩充）；
- 每条附 category 便于失败归因。

使用：eval/formula_golden.py 被 tests/test_formula_golden.py 消费（node katex 校验）。
"""

GOLDEN: list[dict[str, str]] = []


def _add(category: str, formulas: list[str]) -> None:
    for f in formulas:
        GOLDEN.append({"category": category, "latex": f})


# 1. 上下标（含嵌套）
_add("sup_sub", [
    r"x^{2}", r"a^{n+1}", r"2^{2^{2}}", r"e^{x^2}", r"x_1+x_2+x_3",
    r"a_{ij}^{2}", r"(\frac{a}{b})^{n}", r"x^{-(m+n)}", r"10^{-5}", r"y_{n+1}-y_n",
    r"x^{a^{b^{c}}}", r"\sum_{i=1}^{n} i^2", r"e^{-\frac{x^2}{2}}", r"a^{T}b", r"f^{(n)}(x)",
    r"x^{2}_{max}", r"2^{n}-1",
    r"a_{11}x_{1}^{2}+a_{22}x_{2}^{2}", r"e^{i\pi}+1=0", r"x_{1}^{2}+x_{2}^{2}=1",
    r"3^{2x}=27", r"y_{1}^{\prime}+y_{2}^{\prime}", r"n^{n-1}",
])

# 2. 分式
_add("fraction", [
    r"\frac{a}{b}", r"\frac{1}{2}", r"\frac{x^2-1}{x+1}", r"\frac{\partial f}{\partial x}",
    r"\frac{d y}{d x}", r"\frac{\sqrt{2}}{2}",
    r"\cfrac{1}{1+\cfrac{1}{x}}", r"\frac{a+b}{a-b}\cdot\frac{a-b}{a+b}"
    r"\frac{n!}{k!(n-k)!}", r"-\frac{b}{2a}", r"\frac{\sin x}{\cos x}=\tan x", r"\frac{x}{1+x^{2}}",
    r"\tfrac{1}{2}+\tfrac{1}{3}", r"\frac{a_1}{q}+\frac{a_2}{q^2}",
])

# 3. 根式
_add("radical", [
    r"\sqrt{2}", r"\sqrt{x+1}", r"\sqrt[3]{8}", r"\sqrt[n]{x^n}", r"\sqrt{a^2+b^2}",
    r"\sqrt{\frac{1-x}{1+x}}", r"2\sqrt{3}-\sqrt{12}", r"\sqrt{2}+\sqrt{3}", r"\sqrt[4]{16x^4}",
    r"\frac{\sqrt{x}}{x}", r"\sqrt{x^2+2x+1}", r"\sqrt{1-\sin^2\theta}=\cos\theta", r"\sqrt{5}",
    r"\sqrt{2+\sqrt{3}}",
    r"\sqrt{x^{2}+y^{2}+z^{2}}", r"\sqrt{3x-1}+2", r"\frac{1}{\sqrt{n^{2}+1}}",
    r"\sqrt{2x-3}-\sqrt{5x-6}=0", r"\sqrt{a^{2}}=|a|", r"\sqrt[3]{x^{3}}=x",
])

# 4. 极限
_add("limit", [
    r"\lim_{x \to 0} \frac{\sin x}{x}", r"\lim_{x \to \infty} (1+\frac{1}{x})^x",
    r"\lim_{n \to \infty} \frac{n}{n+1}", r"\lim_{x \to 0^+} x \ln x", r"\lim_{x \to a} f(x)",
    r"\lim_{h \to 0} \frac{f(x+h)-f(x)}{h}", r"\lim_{x \to 0} \frac{e^x-1}{x}",
    r"\lim_{n \to \infty} (1+\frac{1}{n})^n = e", r"\limsup_{n \to \infty} a_n",
    r"\liminf_{n \to \infty} a_n"
    r"\lim_{x \to \frac{\pi}{2}} \tan x", r"\lim_{x \to 0} \frac{1-\cos x}{x^2}",
    r"\lim_{n\to\infty}\sum_{i=1}^{n}\frac{1}{i^2}", r"\lim_{x \to -\infty} e^{x}",
])

# 5. 积分（不定/定/重）
_add("integral", [
    r"\int x \, dx", r"\int_0^1 x^2 \, dx", r"\int_{-\infty}^{\infty} e^{-x^2} \, dx",
    r"\int \frac{1}{x} \, dx = \ln|x| + C", r"\int_a^b f(x) \, dx", r"\int_0^{2\pi} \sin x \, dx",
    r"\iint_D f(x,y) \, dxdy", r"\iint_D d\sigma", r"\int_0^1 \int_0^x xy \, dy \, dx",
    r"\int \sqrt{1-x^2} \, dx", r"\int e^x \sin x \, dx", r"\oint_L P\,dx+Q\,dy",
    r"\int_1^{e} \frac{1}{x} \, dx", r"\int_0^{+\infty} \frac{1}{1+x^2} \, dx", r"\iiint_\Omega dV",
    r"\int_{-\pi}^{\pi} \cos^2 x \, dx",
    r"\int_0^{1} \arctan x \, dx", r"\int_{0}^{\frac{\pi}{2}} \sin^n x \, dx",
    r"\int \ln x \, dx = x\ln x - x + C", r"\int_0^{a} \frac{1}{\sqrt{a^2-x^2}}dx",
    r"\int_{1}^{2}\int_{0}^{1}(x+y)\,dxdy", r"\int_{-1}^{1}|x|\,dx=1",
])

# 6. 求和
_add("summation", [
    r"\sum_{i=1}^{n} i", r"\sum_{k=0}^{n} \binom{n}{k}", r"\sum_{n=1}^{\infty} \frac{1}{n^2}",
    r"\sum_{i=1}^{n} a_i", r"\sum_{k=1}^{n} k^2 = \frac{n(n+1)(2n+1)}{6}",
    r"\sum_{n=0}^{\infty} \frac{x^n}{n!}", r"\sum_{i\neq j} a_{ij}",
    r"\sum_{k=1}^{n} \frac{1}{k(k+1)}"
    r"\sum_{i=1}^{m}\sum_{j=1}^{n} a_{ij}", r"\sum_{n=1}^{\infty} \frac{(-1)^{n-1}}{n}",
    r"\sum_{k=1}^{n} k^3", r"\sum_{i=1}^{n}(a_i+b_i)", r"\sum_{n=2}^{\infty} \frac{1}{n\ln n}",
])

# 7. 连乘
_add("product", [
    r"\prod_{i=1}^{n} i", r"\prod_{k=1}^{n} a_k", r"\prod_{i=1}^{n} x_i",
    r"n! = \prod_{k=1}^{n} k", r"\prod_{i<j} (x_i - x_j)", r"\prod_{n=1}^{\infty} (1+\frac{1}{n})",
    r"\prod_{k=0}^{n} 2^k", r"\prod_{i=1}^{n} \frac{i}{i+1}", r"\prod_{j=1}^{m} b_j",
    r"\prod_{n=1}^{\infty} \frac{4n^2}{4n^2-1}", r"\prod_{k=1}^{n} (1+x^k)",
    r"\prod_{i=1}^{n} (x-a_i)",
])

# 8. 矩阵
_add("matrix", [
    r"\begin{pmatrix} a & b \\ c & d \end{pmatrix}",
    r"\begin{bmatrix} 1 & 0 \\ 0 & 1 \end{bmatrix}",
    r"\begin{pmatrix} 1 & 2 & 3 \\ 4 & 5 & 6 \end{pmatrix}",
    r"A = \begin{pmatrix} a_{11} & a_{12} \\ a_{21} & a_{22} \end{pmatrix}",
    r"\begin{pmatrix} \lambda_1 & 0 \\ 0 & \lambda_2 \end{pmatrix}",
    r"\begin{bmatrix} 1 & 2 \\ 3 & 4 \end{bmatrix} \begin{bmatrix} x \\ y \end{bmatrix}",
    r"\begin{pmatrix} \cos\theta & -\sin\theta \\ \sin\theta & \cos\theta \end{pmatrix}",
    r"\left( \begin{array}{cc} 1 & 0 \\ 0 & 1 \end{array} \right)",
    r"\begin{pmatrix} x_1 \\ x_2 \end{pmatrix}",
    r"\begin{pmatrix} 0 & 1 \\ -1 & 0 \end{pmatrix}^{2} = -E",
    r"\operatorname{rank}(A)", r"AB = \begin{pmatrix} 0 & 0 \\ 0 & 0 \end{pmatrix}",
    r"\begin{pmatrix} 1 & 1 \\ 1 & 1 \end{pmatrix} \sim \begin{pmatrix} 1 & 1 \\ 0 & 0 \end{pmatrix}",
])

# 9. 行列式
_add("determinant", [
    r"\begin{vmatrix} a & b \\ c & d \end{vmatrix}",
    r"\begin{vmatrix} 1 & 2 \\ 3 & 4 \end{vmatrix} = -2",
    r"\left| \begin{array}{ccc} 1 & 0 & 0 \\ 0 & 1 & 0 \\ 0 & 0 & 1 \end{array} \right| = 1",
    r"\begin{vmatrix} a_{11} & a_{12} & a_{13} \\ a_{21} & a_{22} & a_{23} \\ a_{31} & a_{32} & a_{33} \end{vmatrix}",
    r"\det(A)", r"|A| = \begin{vmatrix} 1 & 2 \\ 2 & 4 \end{vmatrix} = 0",
    r"D_n = \begin{vmatrix} a & b \\ b & a \end{vmatrix}^{n}",
    r"\begin{vmatrix} x & 1 \\ 1 & x \end{vmatrix} = x^2 - 1",
    r"\begin{Vmatrix} 1 \\ 2 \end{Vmatrix}",
    r"\begin{vmatrix} 1 & 1 & 1 \\ 1 & 2 & 3 \\ 1 & 3 & 6 \end{vmatrix}",
    r"\det(A-\lambda E) = 0", r"\begin{vmatrix} a_1 & & \\ & a_2 & \\ & & a_3 \end{vmatrix}",
])

# 10. 分段函数 / cases
_add("cases", [
    r"f(x) = \begin{cases} x^2, & x \geq 0 \\ -x^2, & x < 0 \end{cases}",
    r"|x| = \begin{cases} x, & x \ge 0 \\ -x, & x < 0 \end{cases}",
    r"\begin{cases} x + y = 3 \\ x - y = 1 \end{cases}",
    r"f(x)=\begin{cases} 1, & x \in \mathbb{Q} \\ 0, & x \notin \mathbb{Q} \end{cases}",
    r"\begin{cases} 2x + y = 5 \\ 3x - 2y = 4 \end{cases}",
    r"\operatorname{sgn}(x) = \begin{cases} 1 & x>0 \\ 0 & x=0 \\ -1 & x<0 \end{cases}",
    r"\begin{cases} a_1 x + b_1 y = c_1 \\ a_2 x + b_2 y = c_2 \end{cases}",
    r"f^{(n)}(0)=\begin{cases} 0, & n \text{ 为奇数} \\ (n)!, & n \text{ 为偶数} \end{cases}",
    r"\begin{cases} \frac{df}{dt} = f \\ f(0) = 1 \end{cases}",
    r"\begin{cases} x_1 + x_2 + x_3 = 6 \\ x_1 x_2 x_3 = 6 \end{cases}",
    r"\max(x,y) = \begin{cases} x & x \ge y \\ y & x < y \end{cases}",
    r"\begin{cases} y' = y^2 \\ y(0)=1 \end{cases}",
])

# 11. 向量
_add("vector", [
    r"\vec{a} + \vec{b}", r"\vec{AB} = \vec{B} - \vec{A}", r"\mathbf{v} = (v_1, v_2, v_3)",
    r"\|\vec{a}\|", r"\vec{a} \cdot \vec{b}", r"\vec{a} \times \vec{b}",
    r"\overrightarrow{OA}", r"\boldsymbol{\alpha} + \boldsymbol{\beta}",
    r"\vec{a} = (a_1, a_2), \vec{b} = (b_1, b_2)", r"\cos\langle \vec{a}, \vec{b} \rangle",
    r"\vec{i}, \vec{j}, \vec{k}", r"\left| \vec{a} \right| = \sqrt{a_1^2 + a_2^2}",
    r"\vec{0}", r"\lambda \vec{a} + \mu \vec{b}", r"|\vec{a}| + |\vec{b}| \geq |\vec{a} + \vec{b}|",
])

# 12. 希腊字符
_add("greek", [
    r"\alpha + \beta = \gamma", r"\theta, \vartheta", r"\lambda_1, \lambda_2",
    r"\mu, \sigma^2", r"\pi \approx 3.14159", r"\rho_{xy}",
    r"\Sigma_{i=1}^{n}", r"\Gamma(n)", r"\varphi(x)", r"\omega = 2\pi f",
    r"\Delta x \to 0", r"\varepsilon > 0",
    r"\Phi(x) = \frac{1}{\sqrt{2\pi}}\int_{-\infty}^{x} e^{-\frac{t^2}{2}}dt"
    r"\eta, \zeta, \xi", r"\tau = \frac{L}{R}",
])

# 13. 多层括号 / 大定界符 / 联立 / 特殊符号
_add("delimiters_special", [
    r"\left( \frac{a}{b} \right)^{2}", r"\left[ x^2 + 1 \right]", r"\left\{ x \mid x > 0 \right\}",
    r"\left( \left( x+1 \right)^2 + 1 \right)^2", r"\left\| A \right\|_2",
    r"\forall \varepsilon > 0, \exists \delta > 0", r"x \in (a, b)", r"a \notin S",
    r"\partial u / \partial t", r"\nabla f", r"\ell(\theta)",
    r"f: A \to B", r"g \circ f", r"x \mapsto x^2",
    r"\left\{\begin{aligned} & 2x+y-5z=0 \\ & 4x+2y-10z=0 \end{aligned}\right.",
    r"\begin{aligned} f(x) &= (x+1)^2 \\ &= x^2+2x+1 \end{aligned}",
    r"P(A \mid B) = \frac{P(AB)}{P(B)}", r"\hat{\theta}",
    r"\overline{X} = \frac{1}{n}\sum_{i=1}^{n} X_i"
])

assert len(GOLDEN) >= 200, f"金集不足 200：{len(GOLDEN)}"
