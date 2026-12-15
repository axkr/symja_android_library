package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.StringWriter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.TeXUtilities;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.tex.TeXFormFactory;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

public class TeXFormTest extends ExprEvaluatorTestCase {

  @Override
  public void check(String evalString, String expectedResult) {
    check(evaluator, evalString, expectedResult, "", -1);
  }

  @Test
  public void testMatrixFormOfANonList() {
    // MatrixForm of something which is no matrix displays it as it is
    check("TeXForm(MatrixForm(x^2))", //
        "{x}^{2}");
  }

  @Test
  public void testTableFormOfANonList() {
    // TableForm of something which is no table displays it as it is
    check("TeXForm(TableForm(Framed(\"hi\")))", //
        "\\boxed{\\textnormal{hi}}");
    check("TeXForm(Pane(x^2))", //
        "{x}^{2}");
  }

  @Test
  public void testGeneratedConstant() {
    // the constant C(k) of DSolve, Integrate and Reduce is typeset as a subscripted c
    check("TeXForm(C(1))", //
        "c_1");
    check("TeXForm(C(n))", //
        "c_n");
    check("TeXForm(C(12))", //
        "c_{12}");
    check("TeXForm(2*C(1)+x*C(2))", //
        "2 \\cdot c_1 + x \\cdot c_2");
    check("TeXForm(C(1)^2)", //
        "{c_1}^{2}");
    // not the generated constant
    check("TeXForm(C(1,2))", //
        "C(1,2)");
  }

  @Test
  public void testEvaluatesItsArgument() {
    check("TeXForm(1+1)", //
        "2");
    check("TeXForm(DSolve(y'(x)==y(x),y(x),x))", //
        "\\{\\{y(x)\\to {e}^{x} \\cdot c_1\\}\\}");
    // HoldForm still keeps its argument unevaluated
    check("TeXForm(HoldForm(1+1))", //
        "1 + 1");
    // an ordinary function: Attributes[TeXForm] is {Protected}
    check("Attributes(TeXForm)", //
        "{Protected}");
    check("TeXForm(Unevaluated(1+1))", //
        "1 + 1");
  }

  @Test
  public void testBeta() {
    check("TeXForm(Beta(a,b))", //
        "B(a,b)");
    check("TeXForm(beta)", //
        "\\beta");
  }

  @Test
  public void testBesselI() {
    check("TeXForm(BesselI(a,b))", //
        "I_a(b)");
  }

  @Test
  public void testBesselJ() {
    check("TeXForm(BesselJ(a,b))", //
        "J_a(b)");
  }

  @Test
  public void testBesselK() {
    check("TeXForm(BesselK(a,b))", //
        "K_a(b)");
  }

  @Test
  public void testBesselY() {
    check("TeXForm(BesselY(a,b))", //
        "Y_a(b)");
  }

  @Test
  public void testBetaRegularized() {
    check("TeXForm(BetaRegularized(a,b,c))", //
        "I_a(b,c)");
  }


  @Test
  public void testCarlsonRC() {
    check("TeXForm(CarlsonRC(a,b))", //
        "R_C(a,b)");
  }

  @Test
  public void testCarlsonRD() {
    check("TeXForm(CarlsonRD(a,b,c))", //
        "R_D(a,b,c)");
  }

  @Test
  public void testCarlsonRG() {
    check("TeXForm(CarlsonRG(a,b,c))", //
        "R_G(a,b,c)");
  }

  @Test
  public void testCarlsonRJ() {
    check("TeXForm(CarlsonRJ(a,b,c,d))", //
        "R_J(a,b,c,d)");
  }

  @Test
  public void testFresnelStirling() {
    check("TeXForm(FresnelS(t))", //
        "S(t)");
    check("TeXForm(FresnelC(t))", //
        "C(t)");
    check("TeXForm(StirlingS1(m, 3))", //
        "S_{m}^{(3)}");
    check("TeXForm(StirlingS2(m, j))", //
        "\\mathcal{S}_{m}^{(j)}");
  }

  @Test
  public void testChebyshevT() {
    check("TeXForm(ChebyshevT(a,b))", //
        "T_a(b)");
  }

  @Test
  public void testChebyshevU() {
    check("TeXForm(ChebyshevU(a,b))", //
        "U_a(b)");
  }

  @Test
  public void testCosIntegral() {
    check("TeXForm(CosIntegral(a))", //
        "\\text{Ci}(a)");
  }

  @Test
  public void testCoshIntegral() {
    check("TeXForm(CoshIntegral(a))", //
        "\\text{Chi}(a)");
  }

  @Test
  public void testEllipticE() {
    check("TeXForm(EllipticE(a))", //
        "E(a)");
    check("TeXForm(EllipticE(a,b))", //
        "E(a,b)");
  }

  @Test
  public void testEllipticF() {
    check("TeXForm(EllipticF(a,b))", //
        "F(a|b)");
  }

  @Test
  public void testEllipticK() {
    check("TeXForm(EllipticK(a))", //
        "K(a)");
  }

  @Test
  public void testEllipticPi() {
    check("TeXForm(EllipticPi(a,b))", //
        "\\Pi (a|b)");
    check("TeXForm(EllipticPi(a,b,c))", //
        "\\Pi (a;b|c)");
  }

  @Test
  public void testEulerE() {
    check("TeXForm(EulerE(n))", //
        "E_n");
    check("TeXForm(EulerE(n,x))", //
        "E_n(x)");
  }

  @Test
  public void testEllipticTheta() {
    check("TeXForm(EllipticTheta(a,b))", //
        "\\vartheta _a(b)");
    check("TeXForm(EllipticTheta(a,b,c))", //
        "\\vartheta _a(b,c)");
  }

  @Test
  public void testErf() {
    check("TeXForm(Erf(a))", //
        "\\text{erf}(a)");
  }

  @Test
  public void testErfc() {
    check("TeXForm(Erfc(a))", //
        "\\text{erfc}(a)");
  }

  @Test
  public void testFactorialPower() {
    check("TeXForm(FactorialPower(a,b))", //
        "a^{(b)}");
    check("TeXForm(FactorialPower(a,b,c))", //
        "a^{(b,c)}");
  }

  @Test
  public void testGammaRegularized() {
    check("TeXForm(GammaRegularized(a,b))", //
        "Q(a,b)");
    check("TeXForm(GammaRegularized(a,b,c))", //
        "Q(a,b,c)");
  }

  @Test
  public void testGudermannian() {
    check("TeXForm(Gudermannian(a))", //
        "\\text{gd}(a)");
  }

  @Test
  public void testHankelH1() {
    check("TeXForm(HankelH1(a,b))", //
        "H_a^{(1)}(b)");
  }

  @Test
  public void testHankelH2() {
    check("TeXForm(HankelH2(a,b))", //
        "H_a^{(2)}(b)");
  }

  @Test
  public void testHermiteH() {
    check("TeXForm(HermiteH(a,b))", //
        "H_a(b)");
  }

  @Test
  public void testHypergeometric0F1() {
    check("TeXForm(f*g(Hypergeometric0F1(a,b)))", //
        "f \\cdot g(\\,_0F_1(;a;b))");
  }

  @Test
  public void testHypergeometric1F1() {
    check("TeXForm(Hypergeometric1F1(a,b,c))", //
        "\\,_1F_1(a,b,c)");
  }

  @Test
  public void testHypergeometricU() {
    check("TeXForm(HypergeometricU(a,b,c))", //
        "U(a,b,c)");
  }

  @Test
  public void testIntervalData() {
    check("TeXForm(IntervalData())", //
        "\\emptyset ");

    check("TeXForm(IntervalData({1,LessEqual,LessEqual,2},{5/2,LessEqual,LessEqual,42}))", //
        "\\left[1, 2\\right] \\cup \\left[\\frac{5}{2}, 42\\right] ");
    check("TeXForm(IntervalData({-42,Less,Less,3/4}))", //
        "\\left(-42, \\frac{3}{4}\\right) ");
    check("TeXForm(IntervalData({-Infinity,LessEqual,LessEqual,Infinity}))", //
        "\\left(-\\infty, \\infty\\right) ");
  }

  @Test
  public void testIntervalData001() {
    TeXFormFactory fTeXFactory = new TeXFormFactory();
    StringBuilder sb = new StringBuilder();
    fTeXFactory.convert(sb,
        F.eval(F.IntervalIntersection(F.IntervalData(F.List(F.ZZ(0), F.Less, F.Less, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1))))),
        0);
    Assertions.assertEquals("\\emptyset ", sb.toString());
  }

  @Test
  public void testIntervalData002() {
    TeXFormFactory fTeXFactory = new TeXFormFactory();
    StringBuilder sb = new StringBuilder();
    fTeXFactory.convert(sb,
        F.eval(
            F.IntervalComplement(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(2))),
                F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1))))),
        0);
    Assertions.assertEquals("\\left[0, 1\\right) \\cup \\left(1, 2\\right] ", sb.toString());
  }

  @Test
  public void testIntervalData003() {
    TeXFormFactory fTeXFactory = new TeXFormFactory();
    StringBuilder sb = new StringBuilder();
    fTeXFactory.convert(sb,
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.LessEqual, F.ZZ(-1))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(2), F.Less, F.Less, F.ZZ(4))),
            F.IntervalData(F.List(F.ZZ(6), F.LessEqual, F.LessEqual, F.ZZ(9))))),
        0);
    Assertions.assertEquals( //
        "\\left(-\\infty, -1\\right] \\cup \\left[1, 2\\right) \\cup \\left(2, 4\\right) \\cup \\left[6, 9\\right] ", //
        sb.toString());
  }

  @Test
  public void testInverseBetaRegularized() {
    check("TeXForm(InverseBetaRegularized(a,b,c))", //
        "I_a^{-1}(b,c)");
  }

  @Test
  public void testInverseErf() {
    check("TeXForm(InverseErf(a))", //
        "\\text{erf}^{-1}(a)");
  }

  @Test
  public void testInverseErfc() {
    check("TeXForm(InverseErfc(a))", //
        "\\text{erfc}^{-1}(a)");
  }

  @Test
  public void testInverseGammaRegularized() {
    check("TeXForm(InverseGammaRegularized(a,b))", //
        "Q^{-1}(a,b)");
  }

  @Test
  public void testInverseGudermannian() {
    check("TeXForm(InverseGudermannian(a))", //
        "\\text{gd}^{-1}(a)");
  }

  @Test
  public void testLegendreP() {
    check("TeXForm(LegendreP(a,b))", //
        "P_a(b)");
    check("TeXForm(LegendreP(a,b,c))", //
        "P_a^b(c)");
  }

  @Test
  public void testSphericalHarmonicY() {
    // the degree and the order as subscript and superscript, in braces if longer than a character
    check("TeXForm(SphericalHarmonicY(l, m, t, w))", //
        "Y_l^m(t,w)");
    check("TeXForm(SphericalHarmonicY(2*l, m - 1, t, w))", //
        "Y_{2 \\cdot l}^{-1 + m}(t,w)");
  }

  @Test
  public void testLegendreQ() {
    check("TeXForm(LegendreQ(a,b))", //
        "Q_a(b)");
    check("TeXForm(LegendreQ(a,b,c))", //
        "Q_a^b(c)");
  }

  @Test
  public void testPochhammer() {
    check("TeXForm(f*Pochhammer(a,b)*z(a,b))", //
        "f \\cdot (a)_b \\cdot z(a,b)");
  }

  @Test
  public void testPlusReversed001() {
    TeXFormFactory fTeXFactory = new TeXFormFactory(true, -1, -1, " \\cdot ");
    IExpr expr = evaluator.eval("1+x-x^2");
    StringBuilder sb = new StringBuilder();
    fTeXFactory.convert(sb, expr);
    Assertions.assertEquals(" - {x}^{2} + x + 1", sb.toString());
  }

  @Test
  public void testPlusReversed002() {
    // issue #753
    TeXFormFactory teXFormFactory = new TeXFormFactory(true, -1, -1, " \\cdot ");
    IExpr term = F.Plus(F.ZZ(-6), S.a);
    IASTAppendable ast = F.PlusAlloc(2);
    ast.append(term);
    ast.append(F.Style(F.ZZ(4), S.Red));
    StringBuilder buffer = new StringBuilder();
    teXFormFactory.convert(buffer, ast);
    assertEquals(buffer.toString(), "\\textcolor{red}{4} + a-6");
  }

  @Test
  public void testPlusReversed003() {
    // issue #753
    TeXFormFactory teXFormFactory = new TeXFormFactory(true, -1, -1, " \\cdot ");
    IExpr[] args = new IExpr[] {F.Style(F.ZZ(4), S.Red), F.ZZ(-6), S.a};
    IExpr term = F.ast(args, S.Plus);
    StringBuilder buffer = new StringBuilder();
    teXFormFactory.convert(buffer, term);
    assertEquals(buffer.toString(), //
        "a-6 + \\textcolor{red}{4}");
  }

  @Test
  public void testSinIntegral() {
    check("TeXForm(SinIntegral(a))", //
        "\\text{Si}(a)");
  }

  @Test
  public void testSinhIntegral() {
    check("TeXForm(SinhIntegral(a))", //
        "\\text{Shi}(a)");
  }

  @Test
  public void testWhittakerM() {
    check("TeXForm(WhittakerM(a,b,c))", //
        "M_{a,b}(c)");
  }

  @Test
  public void testWhittakerW() {
    check("TeXForm(WhittakerW(a,b,c))", //
        "W_{a,b}(c)");
  }

  @Test
  public void testTeXForm1() {
    check("TeXForm({{a, b}, {c}})", //
        "\\{\\{a,b\\},\\{c\\}\\}");
    check("TeXForm /@ {Subscript(x, a), x^a, Subsuperscript(x,a,b)}", //
        "{{x}_{a},{x}^{a},{x}_{a}^{b}}");
    check("TeXForm /@ {Subscript(x, 2*k+1), x^(2*k+1)}", //
        "{{x}_{1+2 \\cdot k},{x}^{\\left( 1+2 \\cdot k\\right) }}");
    check("TeXForm({a,b,c})", //
        "\\{a,b,c\\}");
    // a plain list stays a list even when its elements have the shape of a matrix; only
    // MatrixForm asks for an array
    check("TeXForm({{a, b, c}, {d, e, f}})", //
        "\\{\\{a,b,c\\},\\{d,e,f\\}\\}");
    check("TeXForm(MatrixForm({{a, b, c}, {d, e, f}}))", //
        "\\left(\n" //
            + "\\begin{array}{ccc}\n" //
            + "a & b & c \\\\\n" //
            + "d & e & f \\\\\n" //
            + "\\end{array}\n" //
            + "\\right) ");
    check("TeXForm(Expand((x + y)^3))", //
        "{x}^{3}+3 \\cdot {x}^{2} \\cdot y+3 \\cdot x \\cdot {y}^{2} + {y}^{3}");
  }

  @Test
  public void testTeXForm2() {
    check("TeXForm(Hold(2^3*3*5*11))", //
        "\\text{Hold}({2}^{3} \\cdot 3 \\cdot 5 \\cdot 11)");
    check("TeXForm(Hold(D(Sin(x),{x,3})))", //
        "\\text{Hold}(\\frac{\\partial ^3 \\sin (x)}{\\partial x^3})");
    check("TeXForm(Hold(D(Sin(x),x)))", //
        "\\text{Hold}(\\frac{\\partial \\sin (x)}{\\partial x})");
    check("TeXForm(Hold(Integrate(Sin(x),x)))", //
        "\\text{Hold}(\\int  \\sin (x)\\,\\mathrm{d}x)");
    check("TeXForm(-2.12 * x )", //
        "-2.12 \\cdot x");
    check("TeXForm( f(#,#3)&  )", //
        "f(\\text{$\\#$1},\\text{$\\#$3})\\&");
    check("TeXForm( f(#,#3)*2&  )", //
        "f(\\text{$\\#$1},\\text{$\\#$3}) \\cdot 2\\&");
    check("TeXForm(N(1.1+Pi*I,30))", //
        "1.10000000000000008 + 3.14159265358979312\\,i ");
    check("TeXForm(N(Pi,2))", //
        "3.1");
    check("TeXForm(N(Pi,30))", //
        "3.14159265358979323846264338328");
    check("TeXForm(Infinity)", //
        "\\infty");
    check("TeXForm(-Infinity)", //
        "-\\infty");
    check("TeXForm(Hold(GoldenRatio))", //
        "\\text{Hold}(\\phi)");
    check("TeXForm(GoldenRatio)", //
        "\\phi");
    check("TeXForm(2+I*3)", //
        "2 + 3\\,i ");
    check("TeXForm(a+b^2)", //
        "a + {b}^{2}");
    check("TeXForm(3*a+b^2)", //
        "3 \\cdot a + {b}^{2}");
    check("TeXForm(x/Sqrt(5))", //
        "\\frac{x}{\\sqrt{5}}");
    check("TeXForm(x^(1/3))", //
        "\\sqrt[3]{x}");
    check("TeXForm(alpha)", //
        "\\alpha");

    check("TeXForm(Integrate(f(x),x))", //
        "\\int  f(x)\\,\\mathrm{d}x");
    check("TeXForm(Limit(f(x), x ->Infinity))", //
        "\\lim_{x\\to {\\infty} }\\,{f(x)}");
    check("TeXForm(Sum(f(n), {n, 1, m}))", //
        "\\sum_{n = 1}^{m} {f(n)}");
    check("TeXForm(Product(f(n), {n, 1, m}))", //
        "\\prod_{n = 1}^{m} {f(n)}");
    check("TeXForm(Subscript(a,b))", //
        "{a}_{b}");
    check("TeXForm(Superscript(a,b))", //
        "{a}^{b}");
    check("TeXForm(Subscript(x,2*k+1))", //
        "{x}_{1+2 \\cdot k}");
    check("TeXForm(Subsuperscript(a,b,c))", //
        "{a}_{b}^{c}");
    check("TeXForm(HarmonicNumber(n))", //
        "H_n");
    check("TeXForm(HarmonicNumber(m,n))", //
        "H_m^{(n)}");
    check("TeXForm(HurwitzZeta(m,n))", //
        "\\zeta (m,n)");
    check("TeXForm(Zeta(m,n))", //
        "\\zeta (m,n)");

    check("TeXForm(fgh(a,b))", //
        "\\text{fgh}(a,b)");
  }

  @Test
  public void testTeXFormNegativeFraction() {
    check("TeXForm(a/2+Tan(x)/4-Tan(x)^2/3+12)", //
        "12 + \\frac{a}{2} + \\frac{\\tan (x)}{4} - \\frac{{\\tan (x)}^{2}}{3}");
  }

  @Test
  public void testWeierstrassHalfPeriods() {
    check("TeXForm(WeierstrassHalfPeriods(a))", //
        "\\text{WeierstrassHalfPeriods}(a)");
  }

  @Test
  public void testTeXFormIntersection() {
    check("TeXForm(Intersection(a,b,c))", //
        "a \\cap b \\cap c");
  }

  @Test
  public void testTeXFormUnion() {
    check("TeXForm(Union(a,b,c))", //
        "a \\cup b \\cup c");
  }

  @Test
  public void testTeXFormLogisticSigmoid() {
    check("TeXForm(LogisticSigmoid(a+(b*c)))", //
        "\\sigma (a + b \\cdot c)");
  }

  @Test
  public void testTeXFormPlusMinus() {
    check("TeXForm(PlusMinus(a,(b*c)))", //
        "a \\pm b \\cdot c");
    check("TeXForm(PlusMinus(a,b)*c)", //
        "c \\cdot \\left( a \\pm b\\right) ");
    check("TeXForm(PlusMinus(a)*c)", //
        "c \\cdot \\left( \\pm{a}\\right) ");
    check("TeXForm(PlusMinus(a)+c)", //
        "c + \\pm{a}");
  }

  @Test
  public void testTeXDivide() {
    check("TeXForm((x+1)/( 3- 2x))", //
        "\\frac{1 + x}{3-2 \\cdot x}");
    check("TeXForm(a/b)", //
        "\\frac{a}{b}");
  }


  @Test
  public void testMapIndexed() {
    String input = "MapIndexed(f, {{a, b, c}, {x, y, z}})";

    ExprEvaluator exprEvaluator = new ExprEvaluator();
    TeXUtilities teXUtilities = new TeXUtilities(exprEvaluator.getEvalEngine(), true);
    StringWriter buf = new StringWriter();
    teXUtilities.toTeX(exprEvaluator.parse(input), buf);
    String latex = buf.toString();
    // the nested list is a list, not a matrix
    assertEquals("\\text{MapIndexed}(f,\\{\\{a,b,c\\},\\{x,y,z\\}\\})", //
        latex);
  }


  @Test
  public void testNonNegativePower() {
    IExpr input = F.Times(F.a, F.Power(F.x, F.HoldForm(F.Plus(F.C1, F.CN1))));

    ExprEvaluator exprEvaluator = new ExprEvaluator();
    TeXUtilities teXUtilities = new TeXUtilities(exprEvaluator.getEvalEngine(), true);
    StringWriter buf = new StringWriter();
    teXUtilities.toTeX(input, buf);
    String latex = buf.toString();
    assertEquals(latex, //
        "a \\cdot {x}^{-1 + 1}");
  }

  @Test
  public void testUnderscriptOverscriptAndUnderoverscript() {
    // the underset and overset commands are what both LaTeX and KaTeX understand
    check("TeXForm(Underscript(x,a))", //
        "\\underset{a}{x}");
    check("TeXForm(Overscript(x,a))", //
        "\\overset{a}{x}");
    // TeX has no single command placing both, so the two are nested
    check("TeXForm(Underoverscript(x,a,b))", //
        "\\underset{a}{\\overset{b}{x}}");
  }

  @Test
  public void testTeXFormMatrix() {
    check("TeXForm(Hold({{1^(1+1),1^(1+2)},\n" //
        + "     {1^(1+2),1^(2+2)}}))", //
        "\\text{Hold}(\\{\\{{1}^{\\left( 1 + 1\\right) },{1}^{\\left( 1 + 2\\right) }\\}," //
            + "\\{{1}^{\\left( 1 + 2\\right) },{1}^{\\left( 2 + 2\\right) }\\}\\})");
    check("TeXForm(MatrixForm({{a,b},{c,d}}))", //
        "\\left(\n" //
            + "\\begin{array}{cc}\n" //
            + "a & b \\\\\n" //
            + "c & d \\\\\n" //
            + "\\end{array}\n" //
            + "\\right) ");
  }

  @Test
  public void testMinusOnePower() {
    // issue #770
    IExpr ast = F.Power(F.CN1, F.Plus(F.ZZ(1), F.ZZ(2)));
    TeXFormFactory teXFormFactory = new TeXFormFactory(false, -1, -1, " \\cdot ");
    StringBuilder buffer = new StringBuilder();
    teXFormFactory.convert(buffer, ast);
    assertEquals(buffer.toString(), //
        "{\\left( -1\\right) }^{\\left( 1 + 2\\right) }");
  }

  @Test
  public void testTeXFormRow() {
    // a row stays a row, so its elements are typeset with the separator between them
    check("TeXForm(Row({1,2,3,4}, \", \"))", //
        "1\\textnormal{, }2\\textnormal{, }3\\textnormal{, }4");
  }

  @Test
  public void testTeXFormSubtract() {
    check("TeXForm(Hold(Subtract(1+1/2,3+4/5)))", //
        "\\text{Hold}(\\left( 1 + \\frac{1}{2}\\right)  - \\left( 3 + \\frac{4}{5}\\right) )");
  }

  @Test
  public void testTeXFormHoldForm() {
    check("TeXForm(HoldForm(1/2)*(1/3))", //
        "\\frac{1}{3} \\cdot \\frac{1}{2}");
  }

  /**
   * The operators built from the Mathics3 tables get their LaTeX from {@code OperatorMarkup} rather
   * than from a line of their own in {@code TeXFormFactory}, so these check the wiring, not each of
   * the 182 macros.
   */
  @Test
  public void testOperatorTableInfix() {
    check("TeXForm(Proportional(a,b))", //
        "a \\propto b");
    check("TeXForm(Subset(a,b))", //
        "a \\subset b");
    check("TeXForm(Precedes(a,b))", //
        "a \\prec b");
    // a flat operator keeps collecting arguments
    check("TeXForm(CirclePlus(a,b,c))", //
        "a \\oplus b \\oplus c");
    // Mathics3 records "\\\\" for Backslash, which is a line break in LaTeX; OperatorMarkup
    // corrects it to the set-minus slash the character means.
    check("TeXForm(Backslash(a,b))", //
        "a \\setminus b");
  }

  @Test
  public void testOperatorFormWrappers() {
    // Infix, Prefix and Postfix are written as their row of operands and operators
    check("TeXForm(Infix({p, q, r}, \"*\"))", //
        "p*q*r");
    check("TeXForm(Infix({p, q}, w^3))", //
        "p{w}^{3}q");
    check("TeXForm(Infix(g(p, q)))", //
        "p\\sim g\\sim q");
    // a string math mode doesn't show as it is is written as text
    check("TeXForm(Infix({p, q}, \"&\"))", //
        "p\\textnormal{\\&}q");
    check("TeXForm(Postfix(g(p), \"!\"))", //
        "p!");
  }

  @Test
  public void testOperatorTablePrefix() {
    check("TeXForm(Del(f))", //
        "\\nabla f");
    check("TeXForm(PartialD(x))", //
        "\\partial x");
    check("TeXForm(NotExists(x))", //
        "\\nexists x");
    // only a one-argument call is a prefix form
    check("TeXForm(Del(f,g))", //
        "\\text{Del}(f,g)");
  }

  @Test
  public void testOperatorTableParseOnlyHeadsStayFunctions() {
    // Xnor's only spelling is a private-use character, so it has no operator form in any
    // output format - see OperatorTable.Row#outputForm.
    check("TeXForm(Xnor(a,b))", //
        "\\text{Xnor}(a,b)");
    // A hand-written converter always wins over the table.
    check("TeXForm(Conjugate(a))", //
        "a^*");
    check("TeXForm(Union(a,b))", //
        "a \\cup b");
  }

  @Override
  public void setUp() {
    super.setUp();
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    }
  }

  @Test
  public void testTrigonometricFunctionNames() {
    // LaTeX only defines \arccos, \arcsin, \arctan and the direct functions up to \coth; the other
    // names are no commands of LaTeX, KaTeX or MathJax
    check("TeXForm({ArcCot(x), ArcSec(x), ArcCsc(x), Coth(x), Sech(x), Csch(x)})", //
        "\\{\\operatorname{arccot}(x),\\operatorname{arcsec}(x),\\operatorname{arccsc}(x),"
            + "\\coth (x),\\operatorname{sech}(x),\\operatorname{csch}(x)\\}");
    check("TeXForm({ArcSinh(x), ArcCosh(x), ArcTanh(x), ArcCoth(x), ArcSech(x), ArcCsch(x)})", //
        "\\{\\operatorname{arcsinh}(x),\\operatorname{arccosh}(x),\\operatorname{arctanh}(x),"
            + "\\operatorname{arccoth}(x),\\operatorname{arcsech}(x),\\operatorname{arccsch}(x)\\}");
    check("TeXForm({Sin(x), ArcTan(x), Tanh(x)})", //
        "\\{\\sin (x),\\arctan (x),\\tanh (x)\\}");
    // the new form and the old one are both read back
    check("ToExpression(\"\\\\operatorname{sech}(x)+\\\\operatorname{arcsinh}(y)\", TeXForm)", //
        "ArcSinh(y)+Sech(x)");
    check("ToExpression(\"\\\\arccot (x)\", TeXForm)", //
        "ArcCot(x)");
  }

  /** The root sign delimits its radicand: WMA writes \\sqrt{f+g}, without parentheses. */
  @Test
  public void testRootWithoutParentheses() {
    check("TeXForm(Sqrt(f + g))", //
        "\\sqrt{f + g}");
    check("TeXForm(a/(b*Sqrt(f + g)))", //
        "\\frac{a}{b \\cdot \\sqrt{f + g}}");
    check("TeXForm((f + g)^(1/3))", //
        "\\sqrt[3]{f + g}");
    // a power of a sum keeps its parentheses
    check("TeXForm((f + g)^2)", //
        "{\\left( f + g\\right) }^{2}");
  }

  /**
   * A product led by a complex number inside a sum. The operator before the term used to be lost
   * ("1i \sqrt{3}" for 1+I*Sqrt(3), "1\left( - i \right) \sqrt{3}" for 1-I*Sqrt(3)), which changed
   * the meaning. https://github.com/axkr/symja_android_library/issues/1599
   */
  @Test
  public void testPowerMoreArguments() {
    // a held Power with more than 2 arguments prints as the tower of binary powers
    check("TeXForm(Hold(Power(a,b,c)))", //
        "\\text{Hold}({a}^{{b}^{c}})");
    check("TeXForm(Hold(Power(a,b,c,d)))", //
        "\\text{Hold}({a}^{{b}^{{c}^{d}}})");
    check("TeXForm(Hold(Power(a,b+1,c)))", //
        "\\text{Hold}({a}^{{\\left( b + 1\\right) }^{c}})");
  }

  @Test
  public void testRationalCoefficientInFraction() {
    // one fraction, not \frac{5}{3} \cdot \frac{1}{d}
    check("TeXForm(-5/(3*d))", //
        " - \\frac{5}{3 \\cdot d}");
    check("TeXForm(7*x/(4*y))", //
        "\\frac{7 \\cdot x}{4 \\cdot y}");
    check("TeXForm(a - 3/(2*d))", //
        "a - \\frac{3}{2 \\cdot d}");
  }

  @Test
  public void testComplexFactorInSum() {
    check("TeXForm((1+I*Sqrt(3))/2)", //
        "\\frac{1}{2} \\cdot \\left( 1 + i  \\cdot \\sqrt{3}\\right) ");
    check("TeXForm((1-I*Sqrt(3))/2)", //
        "\\frac{1}{2} \\cdot \\left( 1 - i  \\cdot \\sqrt{3}\\right) ");
    check("TeXForm(Roots(3*x^3-5*x^2+5*x-2==0,x))", //
        "x == \\frac{2}{3} \\lor x == \\frac{1}{2} \\cdot \\left( 1 - i  \\cdot \\sqrt{3}\\right)  \\lor x == \\frac{1}{2} \\cdot \\left( 1 + i  \\cdot \\sqrt{3}\\right) ");
    // the sign of b*I is the operator of the sum
    check("TeXForm(1+2*I*x)", //
        "1 + 2\\,i  \\cdot x");
    check("TeXForm(1-3*I*x)", //
        "1 - 3\\,i  \\cdot x");
    check("TeXForm(x-I*y)", //
        "x - i  \\cdot y");
    check("TeXForm(x+I*y)", //
        "x + i  \\cdot y");
    check("TeXForm(1-I/2*x)", //
        "1 - \\frac{1}{2}\\,i  \\cdot x");
    check("TeXForm(a+b*I*x-c*I*y)", //
        "a + i  \\cdot b \\cdot x - i  \\cdot c \\cdot y");
    // a+b*I is a sum itself: always in parentheses as a factor, with " + " before it in a sum
    check("TeXForm(x+(1+2*I)*y)", //
        "x + \\left( 1 + 2\\,i \\right)  \\cdot y");
    check("TeXForm(x+(-1+2*I)*y)", //
        "x + \\left( -1 + 2\\,i \\right)  \\cdot y");
    check("TeXForm((1+2*I)*y)", //
        "\\left( 1 + 2\\,i \\right)  \\cdot y");
    // at the start of a product the sign is written as before
    check("TeXForm(-I*x)", //
        " - i  \\cdot x");
    check("TeXForm(-3*I*x)", //
        "-3\\,i  \\cdot x");
    // machine complex numbers
    check("TeXForm(1-N(I)*x)", //
        "1 - i  \\cdot x");
    check("TeXForm(1+N(2*I)*x)", //
        "1 + 2.0\\,i  \\cdot x");
    check("TeXForm(1-N(2*I)*x)", //
        "1 - 2.0\\,i  \\cdot x");
    check("TeXForm(x+N(1+2*I)*y)", //
        "x + \\left( 1.0 + 2.0\\,i \\right)  \\cdot y");
  }
}
