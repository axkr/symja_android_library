package org.matheclipse.core.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.function.IntFunction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Tests for the uniform type flags of {@link IAST} arguments.
 *
 * @see UniformFlags
 */
class UniformFlagsTest {

  @BeforeAll
  static void initSymja() {
    F.initSymja();
  }

  @Test
  void testArrayConstructorDoubles() {
    // built with the AST(IExpr, IExpr...) constructor, which doesn't accumulate the flags
    IAST list = F.List(1.0, 2.0, 3.0, 4.0);
    assertTrue(list.isUniform());
    assertTrue(list.isUniform(UniformFlags.DOUBLE));
    assertTrue(list.isUniform(UniformFlags.REAL));
    assertTrue(list.isUniform(UniformFlags.NUMBER));
    assertFalse(list.isUniform(UniformFlags.INTEGER));
  }

  @Test
  void testArrayConstructorIntegers() {
    IAST list = F.List(1, 2, 3, 4);
    assertTrue(list.isUniform(UniformFlags.INT));
    assertTrue(list.isUniform(UniformFlags.INTEGER));
    assertFalse(list.isUniform(UniformFlags.DOUBLE));
  }

  @Test
  void testArrayConstructorMixedIntegerSize() {
    // a[0] is an IntegerSym, the last argument is a BigIntegerSym, so the list is uniform
    // INTEGER but not uniform INT
    IAST list = F.List(1L, 2L, 3L, 5_000_000_000L);
    assertTrue(list.isUniform(UniformFlags.INTEGER));
    assertFalse(list.isUniform(UniformFlags.INT));
  }

  @Test
  void testArrayConstructorStrings() {
    IAST list = F.List("a", "b", "c", "d");
    assertTrue(list.isUniform(UniformFlags.STRING));
    assertFalse(list.isUniform(UniformFlags.NUMBER));
  }

  @Test
  void testNewInstanceFromDoubleArray() {
    IAST list = AST.newInstance(S.List, new double[] {1.0, 2.0, 3.0});
    assertTrue(list.isUniform(UniformFlags.DOUBLE));
  }

  @Test
  void testInitNullAndSet() {
    // the arguments are assigned with set() only, the flags start out as UNKNOWN
    IASTAppendable list = AST.newInstance(3, S.List, true);
    list.set(1, F.ZZ(7));
    list.set(2, F.ZZ(8));
    list.set(3, F.ZZ(9));
    assertTrue(list.isUniform(UniformFlags.INTEGER));
    assertFalse(list.isUniform(UniformFlags.DOUBLE));
  }

  @Test
  void testInitNullAndSetNotUniform() {
    IASTAppendable list = AST.newInstance(3, S.List, true);
    list.set(1, F.ZZ(7));
    list.set(2, F.List(F.ZZ(8)));
    list.set(3, F.ZZ(9));
    assertFalse(list.isUniform());
  }

  @Test
  void testAppendKeepsFlagsAccurate() {
    IASTAppendable list = F.ListAlloc(4);
    list.append(F.ZZ(1));
    list.append(F.ZZ(2));
    assertTrue(list.isUniform(UniformFlags.INTEGER));
    list.append(F.num(3.0));
    assertFalse(list.isUniform(UniformFlags.INTEGER));
    assertTrue(list.isUniform(UniformFlags.NUMBER));
    list.append(F.x);
    // a symbol is still an atom, so only the NUMBER bit is lost
    assertFalse(list.isUniform(UniformFlags.NUMBER));
    assertTrue(list.isUniform(UniformFlags.ATOM));
    list.append(F.List(F.C1));
    assertFalse(list.isUniform());
  }

  @Test
  void testSetInvalidatesFlags() {
    IASTMutable list = (IASTMutable) F.List(1, 2, 3, 4);
    assertTrue(list.isUniform(UniformFlags.INTEGER));
    list.set(2, F.x);
    assertFalse(list.isUniform(UniformFlags.INTEGER));
    assertTrue(list.isUniform(UniformFlags.ATOM));
    list.set(3, F.List(F.C1));
    assertFalse(list.isUniform());
  }

  @Test
  void testNestedListIsNotUniform() {
    IAST list = F.List(F.List(1, 2), F.List(3, 4), F.List(5, 6), F.List(7, 8));
    assertFalse(list.isUniform());
  }

  @Test
  void testEmptyArgumentsAreNotUniform() {
    assertFalse(F.ListAlloc(4).isUniform());
  }

  @Test
  void testCopyKeepsFlags() {
    IAST list = F.List(1.0, 2.0, 3.0, 4.0);
    assertTrue(list.copy().isUniform(UniformFlags.DOUBLE));
    assertTrue(list.copyAppendable().isUniform(UniformFlags.DOUBLE));
  }

  @Test
  void testIsUniformUsesAndSemantics() {
    // NUMBER and STRING are mutually exclusive, so the "and" test can never succeed
    IAST strings = F.List("a", "b", "c", "d");
    assertFalse(strings.isUniform(UniformFlags.NUMBER | UniformFlags.STRING));
    assertTrue(strings.isUniformAny(UniformFlags.NUMBER | UniformFlags.STRING));

    IAST numbers = F.List(1, 2, 3, 4);
    assertFalse(numbers.isUniform(UniformFlags.NUMBER | UniformFlags.STRING));
    assertTrue(numbers.isUniformAny(UniformFlags.NUMBER | UniformFlags.STRING));

    IAST symbols = F.List(F.a, F.b, F.c, F.d);
    assertTrue(symbols.isUniform(UniformFlags.SYMBOL));
    assertFalse(symbols.isUniformAny(UniformFlags.NUMBER | UniformFlags.STRING));
  }

  @Test
  void testIsFreeOnUniformArguments() {
    IAST numbers = F.List(1, 2, 3, 4);
    assertTrue(numbers.isFree(F.x, true));
    assertTrue(numbers.isFree(F.stringx("a"), true));
    assertFalse(numbers.isFree(F.C2, true));
    // the head is still tested
    assertFalse(numbers.isFree(S.List, true));
    assertTrue(numbers.isFree(S.List, false));

    IAST strings = F.List("a", "b", "c", "d");
    assertTrue(strings.isFree(F.x, true));
    assertTrue(strings.isFree(F.C2, true));
    assertFalse(strings.isFree(F.stringx("c"), true));

    IAST symbols = F.List(F.a, F.b, F.c, F.d);
    assertFalse(symbols.isFree(F.c, true));
    assertTrue(symbols.isFree(F.x, true));
    assertTrue(symbols.isFree(F.C2, true));
    assertTrue(symbols.isFree(F.stringx("a"), true));
  }

  @Test
  void testIsFreeOnMixedAtomArguments() {
    // uniform in ATOM only, so the specialization must not fire
    IAST mixed = F.List(F.C1, F.C2, F.x, F.C3);
    assertTrue(mixed.isUniform(UniformFlags.ATOM));
    assertFalse(mixed.isFree(F.x, true));
    assertFalse(mixed.isFree(F.C2, true));
    assertTrue(mixed.isFree(F.y, true));
  }

  @Test
  void testIsFreeWithNestedArgumentAndPattern() {
    IAST nested = F.List(F.C1, F.C2, F.Sin(F.x), F.C3);
    assertFalse(nested.isFree(F.x, true));
    assertFalse(nested.isFree(S.Sin, true));

    // a pattern can match any type, so the specialization must not fire
    IAST numbers = F.List(1, 2, 3, 4);
    assertFalse(numbers.isFree(F.$p("p"), true));
    assertFalse(numbers.isFree(F.$b(), true));
  }

  @Test
  void testHasOnUniformArguments() {
    IAST numbers = F.List(1, 2, 3, 4);
    assertFalse(numbers.has(F.x, true));
    assertFalse(numbers.has(F.stringx("a"), true));
    // the pattern type is not excluded, so the specialization must not fire
    assertTrue(numbers.has(F.C2, true));
    // the head is still tested
    assertTrue(numbers.has(S.List, true));
    assertFalse(numbers.has(S.List, false));

    IAST strings = F.List("a", "b", "c", "d");
    assertFalse(strings.has(F.x, true));
    assertFalse(strings.has(F.C1, true));
    assertTrue(strings.has(F.stringx("d"), true));

    IAST symbols = F.List(F.a, F.b, F.c, F.d);
    assertFalse(symbols.has(F.C1, true));
    assertFalse(symbols.has(F.stringx("a"), true));
    assertTrue(symbols.has(F.d, true));

    // a nested argument must still be searched
    IAST nested = F.List(F.C1, F.C2, F.Sin(F.x), F.C3);
    assertTrue(nested.has(F.x, true));
  }

  @Test
  void testIsMemberOnUniformArguments() {
    IAST numbers = F.List(1, 2, 3, 4);
    assertFalse(numbers.isMember(F.x, false, null));
    assertFalse(numbers.isMember(F.stringx("a"), false, null));
    assertTrue(numbers.isMember(F.C3, false, null));
    // the header element is only tested with heads == true
    assertTrue(numbers.isMember(S.List, true, null));
    assertFalse(numbers.isMember(S.List, false, null));

    IAST strings = F.List("a", "b", "c", "d");
    assertFalse(strings.isMember(F.C1, false, null));
    assertTrue(strings.isMember(F.stringx("b"), false, null));

    IAST symbols = F.List(F.a, F.b, F.c, F.d);
    assertFalse(symbols.isMember(F.C1, false, null));
    assertTrue(symbols.isMember(F.c, false, null));

    // isMember() only operates at level 1, a nested match must not be reported
    IAST nested = F.List(F.C1, F.C2, F.Sin(F.x), F.C3);
    assertFalse(nested.isMember(F.x, false, null));
  }

  /** Only the list implementations which track the argument types report uniform arguments. */
  @Test
  void testFixedSizeASTsAreNotUniform() {
    IAST three = F.list(F.C1, F.C2, F.C3);
    assertFalse(three.isUniform());
    assertFalse(three.isUniform(UniformFlags.INTEGER));
    assertFalse(three.isUniformAny(UniformFlags.INTEGER | UniformFlags.STRING));
    IAST copy = three.copyAppendable();
    assertTrue(copy.isUniform(UniformFlags.INTEGER));
    assertTrue(copy.isUniformAny(UniformFlags.INTEGER | UniformFlags.STRING));
  }

  @Test
  void testAppendArgsFromUniformList() {
    IASTAppendable result = F.ListAlloc(8);
    result.appendArgs(F.List(1, 2, 3, 4));
    assertTrue(result.isUniform(UniformFlags.INTEGER));
    result.appendArgs(F.List(5.0, 6.0, 7.0, 8.0));
    assertFalse(result.isUniform(UniformFlags.INTEGER));
    assertTrue(result.isUniform(UniformFlags.NUMBER));
  }

  /** The sizes of lists stored in an array and of a list stored in an {@link ASTRRBTree}. */
  private static final int[] SIZES = {4, 33, Config.MIN_LIMIT_PERSISTENT_LIST + 1};

  private static IASTAppendable plusOf(int n, IntFunction<IExpr> element) {
    IASTAppendable sum = F.ast(S.Plus, n);
    for (int i = 1; i <= n; i++) {
      sum.append(element.apply(i));
    }
    return sum;
  }

  @Test
  void testLongSumsOfMachineAndExactNumbers() {
    for (int n : SIZES) {
      IAST integers = plusOf(n, i -> F.ZZ(3 * i - 7));
      IAST reals = plusOf(n, i -> F.num(0.25 * i - 3.0));
      IAST complexes = plusOf(n, i -> F.complexNum(0.5 * i, -1.5));
      IAST realsAndComplexes = plusOf(n, i -> i % 3 == 0 ? F.complexNum(1.0, 0.5 * i) : F.num(i));
      IAST realsAndIntegers = plusOf(n, i -> i % 2 == 0 ? F.ZZ(i) : F.num(i + 0.5));
      assertEquals(n > Config.MIN_LIMIT_PERSISTENT_LIST, reals instanceof ASTRRBTree);

      assertTrue(integers.isUniform(UniformFlags.INTEGER | UniformFlags.INT));
      assertFalse(integers.isUniformAny(UniformFlags.REAL | UniformFlags.COMPLEX));

      assertTrue(reals.isUniform(UniformFlags.DOUBLE | UniformFlags.REAL | UniformFlags.NUMBER));
      assertFalse(reals.isUniformAny(UniformFlags.INTEGER | UniformFlags.COMPLEX));

      assertTrue(complexes.isUniform(UniformFlags.DOUBLECOMPLEX | UniformFlags.COMPLEX));
      assertFalse(complexes.isUniformAny(UniformFlags.REAL | UniformFlags.INTEGER));

      assertTrue(realsAndComplexes.isUniform(UniformFlags.NUMBER));
      assertFalse(realsAndComplexes.isUniformAny(
          UniformFlags.REAL | UniformFlags.DOUBLE | UniformFlags.COMPLEX | UniformFlags.DOUBLECOMPLEX));

      assertTrue(realsAndIntegers.isUniform(UniformFlags.NUMBER | UniformFlags.ATOM));
      assertFalse(realsAndIntegers.isUniformAny(UniformFlags.REAL | UniformFlags.INTEGER));

      assertTrue(complexes.copy().isUniform(UniformFlags.DOUBLECOMPLEX));
      assertTrue(reals.removeAtCopy(n / 2).isUniform(UniformFlags.REAL));
    }
  }

  /** Replacing the only argument of another type makes the list uniform again. */
  @Test
  void testSetBackToTheCommonTypeWidensFlags() {
    for (int n : SIZES) {
      IASTMutable reals = plusOf(n, i -> F.num(1.5 * i));
      reals.set(n / 2, F.Sin(F.x));
      assertFalse(reals.isUniform(UniformFlags.NUMBER));
      reals.set(n / 2, F.num(-2.5));
      assertTrue(reals.isUniform(UniformFlags.REAL));
      assertTrue(reals.copy().isUniform(UniformFlags.REAL));

      IASTMutable complexes = plusOf(n, i -> F.complexNum(i, 2.0));
      complexes.set(1, F.ZZ(4));
      assertTrue(complexes.isUniform(UniformFlags.NUMBER));
      assertFalse(complexes.isUniform(UniformFlags.COMPLEX));
      complexes.set(1, F.complexNum(-1.0, 0.25));
      assertTrue(complexes.isUniform(UniformFlags.DOUBLECOMPLEX));

      // a machine number in a list of integers: only NUMBER is common
      IASTMutable integers = plusOf(n, i -> F.ZZ(i));
      integers.set(n, F.num(0.5));
      assertTrue(integers.isUniform(UniformFlags.NUMBER));
      assertFalse(integers.isUniformAny(UniformFlags.INTEGER | UniformFlags.REAL));
      // replacing it with a nested list keeps the list non-uniform
      integers.set(n, F.List(F.C1));
      assertFalse(integers.isUniform());
    }
  }

  /** Removing the only argument of another type makes the list uniform again. */
  @Test
  void testRemoveWidensFlags() {
    for (int n : SIZES) {
      IASTAppendable reals = plusOf(n, i -> i == 2 ? F.x : F.num(0.5 * i));
      assertFalse(reals.isUniform(UniformFlags.NUMBER));
      reals.remove(2);
      assertTrue(reals.isUniform(UniformFlags.REAL));

      IASTAppendable complexes =
          plusOf(n, i -> i >= 2 && i <= 3 ? F.stringx("s" + i) : F.complexNum(i, -i));
      assertFalse(complexes.isUniform(UniformFlags.NUMBER));
      complexes.removeRange(2, 4);
      assertTrue(complexes.isUniform(UniformFlags.DOUBLECOMPLEX));

      complexes.removeRange(1, complexes.size());
      assertFalse(complexes.isUniform());
    }
    IASTAppendable two = F.ListAlloc(F.C1, F.C2);
    two.remove(2);
    assertTrue(two.isUniform(UniformFlags.INTEGER));
    two.remove(1);
    assertFalse(two.isUniform());
  }

  /** Machine numeric evaluation replaces the arguments one by one; the result is uniform. */
  @Test
  void testMachineNumericResultsAreUniform() {
    ExprEvaluator evaluator = new ExprEvaluator(new EvalEngine(true), true, (short) 100);
    IAST complexes = (IAST) evaluator.eval("N(Range(40) + 3*I)");
    assertTrue(complexes.isUniform(UniformFlags.DOUBLECOMPLEX));
    IAST shortComplexes = (IAST) evaluator.eval("N({1 + I, 2 - I, 3 + 2*I, 1/2 + I})");
    assertTrue(shortComplexes.isUniform(UniformFlags.DOUBLECOMPLEX));
    IAST reals = (IAST) evaluator.eval("N(Range(300) / 7)");
    assertTrue(reals.isUniform(UniformFlags.DOUBLE));
    IAST mixed = (IAST) evaluator.eval("N(Table(If(OddQ(k), k, k + I), {k, 50}))");
    assertTrue(mixed.isUniform(UniformFlags.NUMBER));
    assertFalse(mixed.isUniformAny(UniformFlags.REAL | UniformFlags.COMPLEX));
  }

  /** A failed set leaves the list and its flags unchanged. */
  @Test
  void testFailedSetKeepsFlags() {
    IASTMutable reals = plusOf(40, i -> F.num(0.5 * i));
    assertTrue(reals.isUniform(UniformFlags.REAL));
    assertThrows(IndexOutOfBoundsException.class, () -> reals.set(100, F.ZZ(1)));
    assertTrue(reals.isUniform(UniformFlags.REAL));
  }

  /** The uniform rows of a matrix with ignored non-list rows go to the right result rows. */
  @Test
  void testUniformRowsAfterIgnoredRows() {
    IAST matrix = F.List(F.x, F.ListAlloc(F.num(1.5), F.num(2.5)),
        F.ListAlloc(F.num(3.5), F.num(4.5)));
    double[][] values = matrix.toDoubleMatrixIgnore();
    assertEquals(2, values.length);
    assertEquals(1.5, values[0][0]);
    assertEquals(2.5, values[0][1]);
    assertEquals(3.5, values[1][0]);
    assertEquals(4.5, values[1][1]);
  }
}
