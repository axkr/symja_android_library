package org.matheclipse.compile.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Tests for the functions <code>Compile</code> has typed code for: code which uses machine numbers
 * and packed arrays only.
 */
public class TypedCompileTest extends AbstractTestCase {

  @Override
  public void setUp() {
    super.setUp();
    ToggleFeature.COMPILE = true;
    ToggleFeature.COMPILE_PRINT = true;
    // CompilePrint returns a long string
    Config.SHORTEN_STRING_LENGTH = 100000;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  private String source(String parameters, String body) {
    return evaluator.eval("CompilePrint({" + parameters + "}, " + body + ")").toString();
  }

  private static boolean isTyped(String source) {
    return source.contains("Typed code");
  }

  /** Check the value of a compiled function, whose code doesn't call the evaluator. */
  private void typed(String parameters, String body, String arguments, String expected) {
    String source = source(parameters, body);
    assertTrue(isTyped(source) && !source.contains("F.eval("), source);
    check("Compile({" + parameters + "}, " + body + ")[" + arguments + "]", expected);
  }

  /** Check the value of a compiled function which calls the evaluator for a part of a known type. */
  private void external(String parameters, String body, String arguments, String expected) {
    String source = source(parameters, body);
    assertTrue(isTyped(source) && source.contains("F.eval("), source);
    check("Compile({" + parameters + "}, " + body + ")[" + arguments + "]", expected);
  }

  private static final String X = "{x, _Real}";
  private static final String N = "{n, _Integer}";
  private static final String V = "{v, _Real, 1}";
  private static final String M = "{m, _Real, 2}";
  private static final String Z = "{z, _Complex}";

  @Test
  public void testArithmetic() {
    typed(X, "(x^2 - 3*x + 1)/(x + 2)", "4.", "0.833333");
    typed(N, "n^3 - 2*n", "7", "329");
    // the quotient of two integers is a real number
    typed(N, "n/2", "7", "3.5");
    typed(X, "x^(-1/2) + x^2.5 + 2^x", "4.", "48.5");
    // the divisor doesn't fit in a machine integer
    typed(N, "Sum(1/k^8, {k, n})", "1000", "1.00408");
    typed(N, "n^(-20)*1.0*10.0^20", "10", "1.0");
    typed(Z, "z^2 + 1/z", "I*2", "-4.0+I*(-0.5)");
    typed(X, "Max(x, 2, 0.5) + Min(x, 2)", "3.5", "5.5");
    typed(N, "Max(n, 4) - Min({n, 9, 12})", "10", "1");
  }

  @Test
  public void testArcTanOfTwoArguments() {
    // the angle of the point (x,y)
    typed("{x, _Real}, {y, _Real}", "ArcTan(x, y)", "-1.5, 0.5", "2.81984");
    typed("{x, _Real}, {y, _Real}", "ArcTan(x, y)", "0.5, -1.5", "-1.24905");
    typed(X, "ArcCot(x)", "-2.", "-0.463648");
    // foo has no typed code
    check("Compile({{x, _Real}, {y, _Real}}, foo(ArcTan(x, y)))[-1.5, 0.5]", "foo(2.81984)");
    check("Compile({{x, _Real}}, foo(ArcCot(x)))[-2.]", "foo(-0.463648)");
    check("Compile({{x, _Real}, {y, _Real}}, foo(Log(x, y)))[2., 8.]", "foo(3.0)");
  }

  @Test
  public void testElementaryFunctions() {
    typed(X, "Sin(x)^2 + Cos(x)^2 + Sec(x)*Cos(x) + Coth(x)*Tanh(x)", "0.7", "3.0");
    typed(X, "Log(x) - Log(10, x)*Log(10) + Log2(x) + Log10(x)", "100.", "8.64386");
    typed(X, "ArcSinh(x) + ArcCosh(x) + ArcCoth(x)", "2.", "3.3099");
    typed(X, "Haversine(x) + InverseHaversine(x) + Gudermannian(x) + InverseGudermannian(x)", "0.5",
        "2.63462");
    typed(X, "Sinc(x) + LogisticSigmoid(x) + Erf(x) + Erfc(x) + Gamma(x)", "3.", "3.99961");
    typed(Z, "{Re(z), Im(z), Abs(z), Arg(z)}", "3 + 4*I", "{3.0,4.0,5.0,0.927295}");
    typed(Z, "Exp(z)*Conjugate(z)", "I*1.", "0.841471+I*(-0.540302)");
    typed(X, "{Im(x), Im(Sqrt(x))}", "4.", "{0,0}");
  }

  @Test
  public void testImaginaryPartOfARealArgument() {
    // Sqrt(x) has no value of the type real: the call is evaluated without the compiled code
    check("Compile({{x, _Real}}, Im(Sqrt(x)))[-4.]", "2.0");
    check("Compile({{x, _Real}}, Im(Log(x)))[-1.]", "3.14159");
  }

  @Test
  public void testRounding() {
    // the rounded value is an integer
    typed(X, "{Floor(x), Ceiling(x), Round(x), IntegerPart(x), Sign(x)}", "-2.5", "{-3,-2,-2,-2,-1}");
    typed(X, "Floor(x, 0.5) + Ceiling(x, 2)", "3.7", "7.5");
    typed(X, "FractionalPart(x)", "-2.25", "-0.25");
    typed("{x, _Real}, {y, _Real}", "Mod(x, y)", "-3.5, 0.7", "0.7");
    typed("{a, _Integer}, {b, _Integer}", "{Mod(a, b), Quotient(a, b), Mod(a, b, 1)}", "-9, 4",
        "{3,-3,3}");
    typed(X, "{UnitStep(x), Boole(x > 1), Unitize(x)}", "0.5", "{1,0,1}");
    typed(X, "Clip(x) + Clip(x, {-3, 3}) + Chop(x*10^(-20)) + Ramp(-x)", "7.", "4.0");
  }

  @Test
  public void testIntegerFunctions() {
    typed("{a, _Integer}, {b, _Integer}",
        "{BitAnd(a, b), BitOr(a, b), BitXor(a, b), BitNot(a), BitShiftLeft(a, 3)}", "12, 10",
        "{8,14,6,-13,96}");
    typed(N, "Fibonacci(n) + LucasL(n)", "20", "21892");
    typed(N, "IntegerDigits(n, 2)", "37", "{1,0,0,1,0,1}");
    typed(N, "FromDigits(Reverse(IntegerDigits(n)))", "4710", "174");
    external(N, "GCD(n, 42) + Binomial(n, 2)", "28", "392");
    external(N, "Select(Range(n), PrimeQ)", "20", "{2,3,5,7,11,13,17,19}");
  }

  /** An integer which leaves the machine range is computed by the uncompiled expression. */
  @Test
  public void testIntegerOverflow() {
    typed(N, "Product(i, {i, n})", "20", "2432902008176640000");
    typed(N, "Product(i, {i, n})", "22", "1124000727777607680000");
    typed(N, "2^n", "62", "4611686018427387904");
    typed(N, "2^n", "64", "18446744073709551616");
    typed(N, "2^n", "-3", "1/8");
  }

  @Test
  public void testComparisonAndLogic() {
    typed("{x, _Real}, {y, _Real}", "x < y <= 3 && !(x == y) || x != x", "1., 3.", "True");
    typed(N, "{Boole(EvenQ(n)), Boole(OddQ(n)), Boole(Positive(n))}", "6", "{1,0,1}");
    typed(X, "Xor(x > 1, x > 2, x > 3)", "2.5", "False");
    typed(X, "Implies(x > 1, x > 2) && Nand(x > 1, x < 0) && !Nor(x > 1, x < 0)", "2.5", "True");
    typed(V, "VectorQ(v) && !MatrixQ(v) && v == Sort(v) && v === v", "{1., 2.}", "True");
    // the second operand has no value here
    typed(V, "Length(v) > 3 && v[[4]] > 0", "{1., 2.}", "False");
    typed("{b, True|False}, {x, _Real}", "If(b, x, -x)", "False, 2.5", "-2.5");
  }

  @Test
  public void testConditionals() {
    String which = "Which(x < 0, -1, x < 1, 0, True, 1)";
    typed(X, which, "0.5", "0");
    typed(X, which, "-7.", "-1");
    typed(X, "Piecewise({{x^2, x < 0}, {x, x < 10}}, 0)", "-3.", "9.0");
    String cases = "Switch(n, 1, 100, 2 | 3, 200, _?EvenQ, 300, _, 400)";
    typed(N, cases, "1", "100");
    typed(N, cases, "3", "200");
    typed(N, cases, "8", "300");
    typed(N, cases, "9", "400");
    // no condition is True
    typed(X, "Which(x > 0, 1, x < -5, 2)", "-1.", "");
  }

  @Test
  public void testLoops() {
    typed(N, "Module({s = 0, i = 0}, While(True, i++; If(i > n, Break()); If(EvenQ(i), Continue());"
        + " s += i); s)", "9", "25");
    typed(N, "Module({s = 0, i}, For(i = 1, i <= n, i++, If(Mod(i, 3) == 0, Continue()); s += i);"
        + " s)", "7", "19");
    typed(N, "Module({s = 0}, Do(If(i + j == 5, Break()); s += i*j, {i, n}, {j, i, n}); s)", "4",
        "6");
    typed(X, "Module({s = 0.}, Do(s += t, {t, x, x + 1, 0.25}); s)", "1.", "7.5");
    typed(V, "Module({s = 0.}, Do(s += t^2, {t, v}); s)", "{1., 2., 3.}", "14.0");
    typed(N, "Module({a = 0, b = 1}, Do({a, b} = {b, a + b}, {n}); a)", "50", "12586269025");
  }

  @Test
  public void testLeavingABlock() {
    typed(X, "Catch(Do(If(i^2 > x, Throw(i)), {i, 100}); -1)", "50.", "8");
    typed(X, "Catch(Do(If(i^2 > x, Throw(i)), {i, 3}); -1)", "50.", "-1");
    typed(X, "Do(If(i > x, Return(i)), {i, 10})", "4.5", "5");
    typed(X, "Do(If(i > x, Return(i)), {i, 3})", "4.5", "");
    // the length of the Collatz sequence
    typed(N, "Module({k = n, c = 0}, Label(start); If(k == 1, Goto(end));"
        + " k = If(EvenQ(k), Quotient(k, 2), 3*k + 1); c++; Goto(start); Label(end); c)", "27",
        "111");
  }

  /** The type of a variable is the widest one of its values. */
  @Test
  public void testVariableTypes() {
    typed(N, "Module({s = 0}, Do(s = s + 1/i, {i, n}); s)", "4", "2.08333");
    typed(X, "Module({w = 0, k = 0}, While(Abs(w) < 2 && k < 40, w = w^2 + x + I/2; k++); k)",
        "0.5", "5");
    typed(X, "Module({y}, If(x > 0, y = x, y = -1); y)", "-3.", "-1.0");
    typed(X, "Module({p = {1, 2, 3}, q}, q = p; q[[1]] = x; {p, q})", "0.5",
        "{{1.0,2.0,3.0},{0.5,2.0,3.0}}");
    typed(X, "Block({y = x}, With({t = 2*y}, y = 10.; t + y))", "3.", "16.0");
    typed(X, "Module({f = Function(t, t^2 + 1)}, f(f(x)))", "1.", "5.0");
  }

  @Test
  public void testAssignments() {
    typed(X, "Module({y = x}, y += 2; y *= 3; y -= 1; y /= 2; y)", "2.", "5.5");
    typed(N, "Module({k = n, a, b}, a = k++; b = ++k; {a, b, k--, --k})", "5", "{5,7,7,5}");
    typed(M, "Module({a = m}, a[[1]] = a[[2]]; a[[All, 1]] = 0.; a[[2, 2]] *= 2; a)",
        "{{1., 2.}, {3., 4.}}", "{{0.0,4.0},{0.0,8.0}}");
    typed(V, "Module({w = {}}, Do(If(t > 0, AppendTo(w, t)), {t, v}); PrependTo(w, -1); w)",
        "{1., -2., 3.}", "{-1.0,1.0,3.0}");
  }

  @Test
  public void testParts() {
    typed(V, "{First(v), Last(v), v[[2]], v[[-2]]}", "{1., 2., 3., 4.}", "{1.0,4.0,2.0,3.0}");
    typed(M, "m[[All, 1]] + m[[2, 1 ;; 2]] + m[[1, {2, 1}]]", "{{1., 2.}, {3., 4.}}",
        "{6.0,8.0}");
    typed(V, "Join(Rest(v), Most(v), Take(v, -2), Drop(v, {2}), v[[3 ;; 1 ;; -1]])",
        "{1., 2., 3.}", "{2.0,3.0,1.0,2.0,2.0,3.0,1.0,3.0,3.0,2.0,1.0}");
    typed(V, "Compile`GetElement(v, 2) + Indexed(v, 3)", "{1., 2., 4.}", "6.0");
    typed("{t, _Integer, 3}", "t[[2, 1, 2]] + Total(Flatten(t))",
        "{{{1, 2}, {3, 4}}, {{5, 6}, {7, 8}}}", "42");
    check("Compile`GetElement({a, b, c}, 2)", "b");
  }

  @Test
  public void testListStructure() {
    typed(V, "Insert(Delete(Append(Prepend(v, 0), 9), 2), 7, -1)", "{1., 2., 3.}",
        "{0.0,2.0,3.0,9.0,7.0}");
    typed(V, "Join(Reverse(v), RotateLeft(v), RotateRight(v, 2), PadLeft(v, 4), PadRight(v, 2))",
        "{1., 2., 3.}", "{3.0,2.0,1.0,2.0,3.0,1.0,2.0,3.0,1.0,0.0,1.0,2.0,3.0,1.0,2.0}");
    typed(V, "Partition(v, 2, 1)", "{1., 2., 3.}", "{{1.0,2.0},{2.0,3.0}}");
    typed(M, "Flatten(Transpose(m))", "{{1., 2., 3.}, {4., 5., 6.}}", "{1.0,4.0,2.0,5.0,3.0,6.0}");
    typed(M, "Join(Dimensions(m), {Length(m), ArrayDepth(m), TensorRank(m)})",
        "{{1., 2., 3.}, {4., 5., 6.}}", "{2,3,2,2,2}");
    typed(N, "ReplacePart(ConstantArray(7, n), 2 -> n)", "4", "{7,4,7,7}");
    typed(N, "IdentityMatrix(n) + DiagonalMatrix(Range(n))", "2", "{{2,0},{0,3}}");
    typed(X, "Range(0, 1, x)", "0.25", "{0.0,0.25,0.5,0.75,1.0}");
  }

  @Test
  public void testOrderAndMembership() {
    typed(V, "Join(Sort(v), Union(v), DeleteDuplicates(v))", "{3., 1., 3., 2.}",
        "{1.0,2.0,3.0,3.0,1.0,2.0,3.0,3.0,1.0,2.0}");
    typed("{a, _Integer, 1}, {b, _Integer, 1}",
        "Join(Intersection(a, b), Complement(a, b), Ordering(a))", "{5, 3, 4, 1}, {4, 5, 6}",
        "{4,5,1,3,4,2,3,1}");
    typed("{a, _Integer, 1}", "Tally(a)", "{4, 2, 4, 4}", "{{4,3},{2,1}}");
    typed("{a, _Integer, 1}",
        "{Boole(MemberQ(a, 2)), Boole(FreeQ(a, 2)), Boole(OrderedQ(a)), Signature(a)}",
        "{4, 2, 7}", "{1,0,0,-1}");
    typed("{a, _Integer, 1}", "Count(a, 4) + 10*Count(a, _?OddQ) + 100*Position(a, 7)[[1, 1]]",
        "{4, 5, 7, 4}", "322");
    typed("{a, _Integer, 1}", "Cases(a, k_ /; k > 4 :> k^2)", "{4, 5, 7, 4}", "{25,49}");
    typed("{a, _Integer, 1}", "Join(Cases(a, 4), DeleteCases(a, 4), Select(a, # > 4 &, 1))",
        "{4, 5, 7, 4}", "{4,4,5,7,5}");
  }

  @Test
  public void testFunctionals() {
    typed(V, "Map(#^2 + 1 &, v)", "{1., 2.}", "{2.0,5.0}");
    typed(M, "Map(Total, m) + (#1 - #2 &) @@@ m", "{{1., 2.}, {3., 5.}}", "{2.0,6.0}");
    typed(M, "Map(Sqrt, m, {2})", "{{1., 4.}, {9., 16.}}", "{{1.0,2.0},{3.0,4.0}}");
    typed(V, "MapIndexed(#1*First(#2) &, v) + MapThread(#1 - 2*#2 &, {v, Reverse(v)})",
        "{1., 5., 3.}", "{-4.0,5.0,10.0}");
    typed(V, "MapAt(-# &, v, 2) + ComposeList({# + 1 &, # * 2 &}, First(v))", "{1., 5., 3.}",
        "{2.0,-3.0,7.0}");
    typed(V, "Module({s = 0.}, Scan((s += #) &, v); s) + Apply(Plus, v) + Times @@ v",
        "{1., 5., 3.}", "33.0");
    typed(V, "Fold(2*#1 + #2 &, 0, v) + Last(FoldList(Plus, v))", "{1., 0., 1.}", "7.0");
    typed(V, "Outer(If(#1 < #2, 1, 0) &, v, v)", "{1., 5., 3.}", "{{0,1,1},{0,0,0},{0,1,0}}");
    typed(N, "Array(10*#1 + #2 &, {2, n})", "3", "{{11,12,13},{21,22,23}}");
    // a compiled function in a compiled function
    check("thirdpower = Compile({{t, _Real}}, t^3);", "");
    typed(V, "Map(thirdpower, v)", "{1., 2.}", "{1.0,8.0}");
    // the argument is a real number there
    typed(N, "Map(thirdpower, Range(n))", "2", "{1.0,8.0}");
    // a local variable hides the compiled function
    typed(V, "With({thirdpower = # + 1 &}, Map(thirdpower, v))", "{1., 2.}", "{2.0,3.0}");
  }

  @Test
  public void testRepeatedApplication() {
    typed(X, "Nest(# / 2 &, x, 3) + Total(NestList(# + 1 &, x, 2))", "8.", "28.0");
    typed(X, "NestWhileList(# / 2 &, x, # > 1 &)", "5.", "{5.0,2.5,1.25,0.625}");
    typed(X, "NestWhile(# + 1 &, x, # < 10 &, 1, 3)", "1.", "4.0");
    typed(X, "FixedPoint((# + x/#)/2 &, x)", "9.", "3.0");
    typed(X, "FixedPointList(Floor(# / 2) &, 10)", "9.", "{10,5,2,1,0,0}");
    typed(X, "FixedPoint(Cos, x, SameTest -> (Abs(#1 - #2) < 0.001 &))", "1.", "0.73876");
  }

  @Test
  public void testTables() {
    typed(N, "Table(i*j, {i, n}, {j, 2})", "3", "{{1,2},{2,4},{3,6}}");
    typed(N, "Table(i + j, {i, n}, {j, i, i + 2})", "2", "{{2,3,4},{4,5,6}}");
    typed(N, "Table({i, 1/i}, {i, n})", "2", "{{1.0,1.0},{2.0,0.5}}");
    typed(N, "Sum(i*j, {i, n}, {j, i}) + Product(k, {k, 2, 4})", "4", "89");
    typed(N, "Sum({i, i^2}, {i, n})", "3", "{6,14}");
    // the rows have different lengths: the uncompiled expression is evaluated
    typed(N, "Table(1, {i, n}, {j, i})", "2", "{{1},{1,1}}");
  }

  @Test
  public void testTotalsAndLinearAlgebra() {
    typed(V, "{Total(v), Mean(v), Variance(v), StandardDeviation(v), Median(v), Norm(v)}",
        "{1., 2., 4., 5.}", "{12.0,3.0,3.33333,1.82574,3.0,6.78233}");
    typed(V, "Join(Accumulate(v), Differences(v), Ratios(v))", "{1., 2., 8.}",
        "{1.0,3.0,11.0,1.0,6.0,2.0,4.0}");
    typed("{m, _Real, 2}, {v, _Real, 1}", "m.v + LinearSolve(m, {2., 4.}) + v.m",
        "{{2., 0.}, {0., 4.}}, {1., 1.}", "{5.0,9.0}");
    typed(M, "Det(m) + Tr(m) + Total(m, 2)", "{{2., 1.}, {1., 4.}}", "21.0");
    typed(M, "Inverse(m)", "{{2., 0.}, {0., 4.}}", "{{0.5,0.0},{0.0,0.25}}");
    typed("{a, _Integer, 1}, {b, _Integer, 1}", "Cross(a, b)", "{1, 2, 3}, {3, 0, 1}",
        "{2,8,-6}");
    // a singular matrix has no inverse
    check("Head(Compile({{m, _Real, 2}}, Inverse(m))[{{1., 2.}, {2., 4.}}])", "Inverse");
  }

  @Test
  public void testBag() {
    typed(V, "Module({b = Internal`Bag()}, Do(Internal`StuffBag(b, t^2), {t, v});"
        + " Join(Internal`BagPart(b, All), {Internal`BagLength(b), Internal`BagPart(b, 2)}))",
        "{1., 3.}", "{1.0,9.0,2.0,9.0}");
    typed(X, "Internal`Square(x) + Internal`Log1p(0.*x) + Internal`Expm1(0.*x)"
        + " + Internal`ReciprocalSqrt(x) + Compile`Mod1(x)", "4.", "16.5");
  }

  @Test
  public void testRandomNumbers() {
    typed(N, "Module({p = Range(n), k, t}, Do(k = RandomInteger({1, i}); t = p[[i]];"
        + " p[[i]] = p[[k]]; p[[k]] = t, {i, n, 2, -1}); Sort(p))", "6", "{1,2,3,4,5,6}");
    typed(N, "With({r = RandomReal({2, 3}, {n, 4})}, Min(r) >= 2 && Max(r) <= 3 &&"
        + " Dimensions(r) == {n, 4})", "5", "True");
    external(V, "Sort(RandomSample(v))", "{3., 1., 2.}", "{1.0,2.0,3.0}");
    external(N, "Length(RandomVariate(NormalDistribution(), n))", "5", "5");
  }

  /** A statement whose value isn't used is evaluated with the values of the variables. */
  @Test
  public void testExternalStatement() {
    external(X, "Module({y = x}, SeedRandom(7); y++; Sow(y); y)", "1.", "2.0");
  }

  /** An expression with a part of an unknown type is compiled to symbolic code. */
  @Test
  public void testSymbolicFallback() {
    assertFalse(isTyped(source(X, "foo(x) + 1")));
    check("Compile({{x, _Real}}, foo(x) + 1)[2.]", "1+foo(2.0)");
    check("Compile({{v, _Real, 1}}, foo(v[[-1]], v[[2 ;;]]))[{1., 2., 3.}]", "foo(3.0,{2.0,3.0})");
    check("Compile({{x, _Real}}, foo(Switch(x, 1., 100, _, 300)))[2.]", "foo(300)");
    check("Compile({{x, _Real}}, foo(Floor(x, 0.5)))[1.3]", "foo(1.0)");
  }

  /** The value assigned to a part may be the array itself. */
  @Test
  public void testAssignArrayToItsParts() {
    typed(V, "Module({a = v}, a[[3 ;; 1 ;; -1]] = a; a)", "{4., 5., 7.}", "{7.0,5.0,4.0}");
    typed(V, "Module({a = v}, a[[{2, 3, 1}]] = a; a)", "{4., 5., 7.}", "{7.0,4.0,5.0}");
  }

  /** A loop and a function see the list as it was at the start. */
  @Test
  public void testListChangedWhileItIsRead() {
    typed(V, "Module({a = v, s = 0.}, Do(a[[2]] = 20.; s += t, {t, a}); {s, a[[2]]})",
        "{1., 2., 4.}", "{7.0,20.0}");
    typed(V, "Module({a = v}, Outer((a[[2]] = 50.; #1*#2) &, a, {1., 3.}))", "{1., 2.}",
        "{{1.0,3.0},{2.0,6.0}}");
    typed(V, "Module({a = v}, Count(a, _?((a[[3]] = 0.; # > 2) &)))", "{1., 2., 4.}", "1");
    typed(V, "Module({a = v}, Position(a, _?((a[[3]] = 0.; # > 2) &)))", "{1., 2., 4.}", "{{3}}");
    typed(V, "Module({a = v}, Cases(a, _?((a[[3]] = 0.; # > 2) &)))", "{1., 2., 4.}", "{4.0}");
    typed(V, "Module({a = v}, FreeQ(a, _?((a[[3]] = 0.; # > 2) &)))", "{1., 2., 4.}", "False");
  }

  @Test
  public void testArgumentIsEvaluatedOnce() {
    typed(V, "Module({a = v, k}, k = Length(AppendTo(a, 9.)); {k, Length(a)})", "{1., 2.}",
        "{3,3}");
    typed(V, "Module({a = v, k}, k = Dimensions(AppendTo(a, 9.)); {k[[1]], Length(a)})",
        "{1., 2.}", "{3,3}");
    typed(X, "Module({k = 0, r}, r = Norm(k++; x); {r, k})", "-2.5", "{2.5,1.0}");
    typed(V, "Module({a = v, k = 0}, Do(k++, {t, AppendTo(a, 9.)}); {k, Length(a)})", "{1., 2.}",
        "{3,3}");
  }

  /** The free symbols of a local function don't mean the local variables where it is called. */
  @Test
  public void testLocalFunctionWithOuterVariable() {
    String xy = "{x, _Real}, {y, _Real}";
    typed(xy, "Module({y = 30., f = (# + y) &}, f(x) + y)", "1., 2.", "33.0");
    typed(xy, "With({y = 30., f = (# + y) &}, f(x) + y)", "1., 2.", "33.0");
    typed(xy, "Module({f = (# + y) &}, Module({y = 30.}, f(x) + y))", "1., 2.", "33.0");
    typed(xy, "Module({f = (# + y) &}, Map(Function(y, f(y)*x), {1., 4.}))", "1., 2.",
        "{3.0,6.0}");
    // foo has no typed code
    check("Compile({" + xy + "}, Module({y = 30., f = (# + y) &}, foo(f(x), y)))[1., 2.]",
        "foo(3.0,30.0)");
  }

  @Test
  public void testDelayedDefinition() {
    check("Compile({{n, _Integer}}, Module({t, k = 1}, t := k^2; k = n; t))[6]", "36");
    check("Compile({{v, _Real, 1}}, Module({t, k = 1}, t := k*v; k = 3; t))[{1., 2.}]",
        "{3.0,6.0}");
    check("Compile({{n, _Integer}}, Module({f}, f(u_) := u^2; f(n) + f(0.5)))[3]", "9.25");
    // a constant has the same value whenever it is used
    typed(N, "Module({t, k = 1}, t := 3; k = n; t + k)", "6", "9");
  }

  /** The values of an overflow can't be compared: the uncompiled expression is evaluated. */
  @Test
  public void testComparisonAfterOverflow() {
    typed("{x, _Real}, {y, _Real}", "If(Exp(x) < Exp(y), 1, 2)", "1200., 1201.", "1");
    typed("{x, _Real}, {y, _Real}", "If(Exp(x) >= Exp(y), 1, 2)", "1200., 1201.", "2");
    typed(X, "If(Exp(x) - Exp(x) == 0, 1, 2)", "1200.", "1");
    typed(X, "Sign(Exp(x) - Exp(x))", "1200.", "0");
    typed(X, "UnitStep(Exp(x) - Exp(x))", "1200.", "1");
    typed(X, "If(NonNegative(Exp(x) - Exp(x)), 1, 2)", "1200.", "1");
    typed(X, "Unitize(Exp(x) - Exp(x))", "1200.", "0");
    check("Compile({{x, _Real}, {y, _Real}}, If(Exp(x) < Exp(y), 1, 2),"
        + " RuntimeOptions -> {\"CompareWithTolerance\" -> False})[1200., 1201.]", "1");
    // finite numbers
    typed("{x, _Real}, {y, _Real}", "{Boole(x < y), Boole(x == y), Sign(x), UnitStep(y)}",
        "-1., 2.", "{1,0,-1,1}");
  }

  @Test
  public void testRealMinusOne() {
    typed(N, "-1.0*n", "7", "-7.0");
    typed(N, "-1*n", "7", "-7");
    typed(N, "Module({t = -1.0*n}, t/2)", "7", "-3.5");
  }

  /** An integer isn't the same as a real number. */
  @Test
  public void testIntegerPatternAndRealNumber() {
    typed(X, "Switch(x, 3, 10, _, 30)", "3.", "30");
    typed(X, "Switch(x, 3., 10, _, 30)", "3.", "10");
    check("Compile({{x, _Real}}, foo(Switch(x, 3, 10, _, 30)))[3.]", "foo(30)");
    typed(V, "{Count(v, 2), Boole(MemberQ(v, 2)), Boole(FreeQ(v, 2))}", "{1., 2., 2.}",
        "{0,0,1}");
    check("Compile({{v, _Real, 1}}, Position(v, 2))[{1., 2., 2.}]", "{}");
    typed(V, "{Count(v, 2.), Length(Position(v, 2.)), Boole(MemberQ(v, 2.)),"
        + " Boole(FreeQ(v, 2.))}", "{1., 2., 2.}", "{2,2,1,0}");
    check("Compile({{v, _Real, 1}}, Cases(v, 2))[{1., 2., 2.}]", "{}");
    check("Compile({{v, _Integer, 1}}, DeleteCases(v, 2.))[{1, 2, 2}]", "{1,2,2}");
    // the pattern is evaluated although it can't match
    typed(V, "Module({k = 0}, {Count(v, k++; 2), k})", "{1., 2.}", "{0,1}");
  }

  /** A negative length pads the list on the other side. */
  @Test
  public void testPadWithNegativeLength() {
    typed(V, "PadRight(v, -5)", "{1., 2., 3.}", "{0.0,0.0,1.0,2.0,3.0}");
    typed(V, "PadLeft(v, -5)", "{1., 2., 3.}", "{1.0,2.0,3.0,0.0,0.0}");
    typed(V, "PadRight(v, -4, 7.)", "{1., 2., 3.}", "{7.0,1.0,2.0,3.0}");
    typed(V, "{PadLeft(v, -2), PadRight(v, -2)}", "{1., 2., 3.}", "{{1.0,2.0},{2.0,3.0}}");
    typed(V, "PadLeft(v, 0)", "{1., 2., 3.}", "{}");
  }

  @Test
  public void testExtremumOfEmptyList() {
    typed(V, "Max(v)", "{}", "-Infinity");
    typed("{v, _Integer, 1}", "Min(v)", "{}", "Infinity");
    typed(M, "Max(m)", "{{}, {}}", "-Infinity");
    typed(M, "{Max(m), Min(m)}", "{{3., 5.}, {2., 4.}}", "{5.0,2.0}");
  }

  @Test
  public void testUnusedBag() {
    typed(X, "Module({b = Internal`Bag()}, Internal`BagLength(b))", "1.", "0");
    typed(X, "Module({b = Internal`Bag()}, Internal`BagPart(b, All))", "1.", "{}");
    typed(X, "Module({b = Internal`Bag()}, If(x > 5, Internal`StuffBag(b, x));"
        + " Internal`BagLength(b))", "1.", "0");
    // two names of one bag have no typed code
    assertFalse(isTyped(source(X, "Module({b = Internal`Bag(), c}, c = b;"
        + " Internal`StuffBag(c, x); Internal`BagLength(b))")));
  }

  /** Whether a compiled function which is an argument is replaced by its definition. */
  @Test
  public void testInlineFunctionArgument() {
    String map = "Compile({{v, _Real, 1}}, Map(g, v)";
    check("g = Compile({{x, _Real}}, x + 1); h = " + map + "); h2 = " + map
        + ", CompilationOptions -> {\"InlineCompiledFunctions\" -> False});"
        + " g = Compile({{x, _Real}}, x + 100); {h[{1., 2.}], h2[{1., 2.}]}",
        "{{2.0,3.0},{101.0,102.0}}");
  }

  @Test
  public void testCompilerFunctions() {
    check("SubsetQ(Compile`CompilerFunctions(), {Abs, FoldList, Which, Xor, Compile`GetElement})",
        "True");
    check("Length(Compile`CompilerFunctions()) > 200", "True");
  }

  /** More than two dimensions, and an argument which doesn't have them. */
  @Test
  public void testArrayArguments() {
    typed("{t, _Real, 3}", "Total(t, 3)", "{{{1., 2.}}, {{3., 4.}}}", "10.0");
    check("Compile({{t, _Real, 3}}, Total(t, Infinity))[{{1., 2.}, {3., 4.}}]", "10.0");
    check("Compile({{x, _Real}, {x, _Real}}, x)", "Compile({{x,_Real},{x,_Real}},x)");
  }

  @Test
  public void testPackedConstant() {
    String source = source("{i, _Integer}", "Range(100, 105)[[i]] + {7001, 7002, 7003}[[i]]"
        + " + {7001, 7002, 7003}[[i]]");
    assertEquals(source.indexOf("7002L"), source.lastIndexOf("7002L"));
    typed("{i, _Integer}", "{{1, 2.5}, {3, 4}}[[i, 2]]", "2", "4.0");
  }
}
