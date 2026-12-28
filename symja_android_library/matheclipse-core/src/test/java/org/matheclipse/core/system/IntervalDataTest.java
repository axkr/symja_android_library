package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

public class IntervalDataTest extends ExprEvaluatorTestCase {

  @Test
  public void testInterval001() {
    check("Interval({-Infinity,0})-Log(3)", //
        "Interval({-Infinity,-Log(3)})");
    check("Interval({-1,1})+Log(3)", //
        "Interval({-1+Log(3),1+Log(3)})");
  }

  @Test
  public void testIntervalData001() {
    check("IntervalData({-Infinity,Less,LessEqual,0})-Log(3)", //
        "IntervalData({-Infinity,Less,LessEqual,-Log(3)})");
    check("IntervalData({-Infinity,Less,Less,0})-Log(3)", //
        "IntervalData({-Infinity,Less,Less,-Log(3)})");
    check("1+IntervalData({-1,Less,Less,1})", //
        "IntervalData({0,Less,Less,2})");
    check("IntervalData({-1,Less,Less,1})+Log(3)", //
        "IntervalData({-1+Log(3),Less,Less,1+Log(3)})");
    check("IntervalData({0,LessEqual,LessEqual,2},Sqrt(2))", //
        "IntervalData({0,LessEqual,LessEqual,2})");
  }

  /**
   * Tests for the sign predicates and the integer valued (rounding) functions. In contrast to
   * <code>Interval</code>, an <code>IntervalData</code> bound can be open (<code>Less</code>) so
   * that a zero boundary is excluded from the value range.
   */
  @Test
  public void testIntervalDataSignAndRounding() {
    // Signs - closed intervals
    check("Positive(IntervalData({1,LessEqual,LessEqual,5}))", //
        "True");
    check("Negative(IntervalData({1,LessEqual,LessEqual,5}))", //
        "False");
    check("NonNegative(IntervalData({1,LessEqual,LessEqual,5}))", //
        "True");
    check("NonPositive(IntervalData({1,LessEqual,LessEqual,5}))", //
        "False");
    check("Positive(IntervalData({-5,LessEqual,LessEqual,-1}))", //
        "False");
    check("Negative(IntervalData({-5,LessEqual,LessEqual,-1}))", //
        "True");
    check("NonNegative(IntervalData({-5,LessEqual,LessEqual,-1}))", //
        "False");
    check("NonPositive(IntervalData({-5,LessEqual,LessEqual,-1}))", //
        "True");

    // Straddling zero stays undecided
    check("Positive(IntervalData({-1,LessEqual,LessEqual,5}))", //
        "Positive(IntervalData({-1,LessEqual,LessEqual,5}))");
    check("Negative(IntervalData({-1,LessEqual,LessEqual,5}))", //
        "Negative(IntervalData({-1,LessEqual,LessEqual,5}))");

    // a union encloses one unknown value (WMA): undecided unless every part decides alike
    check("Positive(IntervalData({-2,LessEqual,LessEqual,-1},{1,LessEqual,LessEqual,2}))", //
        "Positive(IntervalData({-2,LessEqual,LessEqual,-1},{1,LessEqual,LessEqual,2}))");
    check("Positive(IntervalData({1,LessEqual,LessEqual,2},{3,LessEqual,LessEqual,4}))", //
        "True");
    check("Positive(IntervalData({-4,LessEqual,LessEqual,-3},{-2,LessEqual,LessEqual,-1}))", //
        "False");

    // Closed zero boundary includes zero
    check("Positive(IntervalData({0,LessEqual,LessEqual,5}))", //
        "False");
    check("NonNegative(IntervalData({0,LessEqual,LessEqual,5}))", //
        "True");
    check("Negative(IntervalData({-5,LessEqual,LessEqual,0}))", //
        "False");
    check("NonPositive(IntervalData({-5,LessEqual,LessEqual,0}))", //
        "True");

    // Open zero boundary excludes zero
    check("Positive(IntervalData({0,Less,LessEqual,5}))", //
        "True");
    check("NonPositive(IntervalData({0,Less,LessEqual,5}))", //
        "False");
    check("Negative(IntervalData({-5,LessEqual,Less,0}))", //
        "True");
    check("NonNegative(IntervalData({-5,LessEqual,Less,0}))", //
        "False");

    // Rounding
    check("Floor(IntervalData({-1/3,LessEqual,LessEqual,3/4}))", //
        "IntervalData({-1,LessEqual,LessEqual,0})");
    check("Floor(IntervalData({0,LessEqual,LessEqual,1}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
    // the open upper bound excludes the integer 1
    check("Floor(IntervalData({0,LessEqual,Less,1}))", //
        "IntervalData({0,LessEqual,LessEqual,0})");
    check("Floor(IntervalData({-Infinity,Less,LessEqual,3/4}))", //
        "IntervalData({-Infinity,Less,LessEqual,0})");
    check("Ceiling(IntervalData({-1/3,LessEqual,LessEqual,3/4}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
    check("Ceiling(IntervalData({0,Less,LessEqual,1}))", //
        "IntervalData({1,LessEqual,LessEqual,1})");
    check("IntegerPart(IntervalData({-3/2,LessEqual,LessEqual,3/2}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Round(IntervalData({-1/3,LessEqual,LessEqual,3/4}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
  }

  /** Tests for Plus, Times, reciprocals and powers of intervals. */
  @Test
  public void testIntervalDataArithmetic() {
    // Plus / Times
    check("IntervalData({1,LessEqual,LessEqual,2})+IntervalData({3,LessEqual,LessEqual,4})", //
        "IntervalData({4,LessEqual,LessEqual,6})");
    check("IntervalData({1,LessEqual,LessEqual,2})*IntervalData({3,LessEqual,LessEqual,4})", //
        "IntervalData({3,LessEqual,LessEqual,8})");
    check("1+IntervalData({-1,Less,Less,1})", //
        "IntervalData({0,Less,Less,2})");
    check("-IntervalData({1,Less,LessEqual,2})", //
        "IntervalData({-2,LessEqual,Less,-1})");
    check("IntervalData({1,Less,LessEqual,2})-IntervalData({1,LessEqual,LessEqual,2})", //
        "IntervalData({-1,Less,LessEqual,1})");

    // Reciprocal
    check("1/IntervalData({2,LessEqual,LessEqual,4})", //
        "IntervalData({1/4,LessEqual,LessEqual,1/2})");
    check("1/IntervalData({-4,LessEqual,LessEqual,-2})", //
        "IntervalData({-1/2,LessEqual,LessEqual,-1/4})");

    // Integer powers
    check("IntervalData({2,LessEqual,LessEqual,3})^2", //
        "IntervalData({4,LessEqual,LessEqual,9})");
    check("IntervalData({-1,LessEqual,LessEqual,2})^2", //
        "IntervalData({0,LessEqual,LessEqual,4})");
    check("IntervalData({-3,LessEqual,LessEqual,-1})^2", //
        "IntervalData({1,LessEqual,LessEqual,9})");
    check("IntervalData({2,LessEqual,LessEqual,3})^3", //
        "IntervalData({8,LessEqual,LessEqual,27})");
    check("IntervalData({2,Less,LessEqual,3})^2", //
        "IntervalData({4,Less,LessEqual,9})");

    // Interval exponent
    check("IntervalData({2,LessEqual,LessEqual,3})^IntervalData({2,LessEqual,LessEqual,3})", //
        "IntervalData({4,LessEqual,LessEqual,27})");
    check("IntervalData({1/2,LessEqual,LessEqual,2})^IntervalData({2,LessEqual,LessEqual,3})", //
        "IntervalData({1/8,LessEqual,LessEqual,8})");
    check("IntervalData({2,LessEqual,LessEqual,3})^IntervalData({-1,LessEqual,LessEqual,1})", //
        "IntervalData({1/3,LessEqual,LessEqual,3})");
    check("IntervalData({3,LessEqual,LessEqual,5})^IntervalData({-2,LessEqual,LessEqual,-1})", //
        "IntervalData({1/25,LessEqual,LessEqual,1/3})");
    check("IntervalData({0,LessEqual,LessEqual,2})^IntervalData({2,LessEqual,LessEqual,3})", //
        "IntervalData({0,LessEqual,LessEqual,8})");
    // a negative base part is left unevaluated
    check("IntervalData({-2,LessEqual,LessEqual,3})^IntervalData({2,LessEqual,LessEqual,3})", //
        "IntervalData({-2,LessEqual,LessEqual,3})^IntervalData({2,LessEqual,LessEqual,3})");
    check("IntervalData({2,Less,LessEqual,3})^IntervalData({2,LessEqual,LessEqual,3})", //
        "IntervalData({4,Less,LessEqual,27})");
  }

  /** Tests for elementary, hyperbolic and (inverse) trigonometric functions. */
  @Test
  public void testIntervalDataElementaryAndTrigonometricFunctions() {
    // Abs / Sqrt / Log / Exp
    check("Abs(IntervalData({-43,LessEqual,LessEqual,-42}))", //
        "IntervalData({42,LessEqual,LessEqual,43})");
    check("Sqrt(IntervalData({1,LessEqual,LessEqual,4}))", //
        "IntervalData({1,LessEqual,LessEqual,2})");
    check("Log(IntervalData({1,LessEqual,LessEqual,E}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
    check("Exp(IntervalData({0,LessEqual,LessEqual,1}))", //
        "IntervalData({1,LessEqual,LessEqual,E})");

    // Hyperbolic
    check("Sinh(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({-Sinh(1),LessEqual,LessEqual,Sinh(1)})");
    check("Cosh(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({1,LessEqual,LessEqual,Cosh(1)})");
    check("Tanh(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({-Tanh(1),LessEqual,LessEqual,Tanh(1)})");
    check("Sech(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({Sech(1),LessEqual,LessEqual,1})");
    check("Coth(IntervalData({1,LessEqual,LessEqual,2}))", //
        "IntervalData({Coth(2),LessEqual,LessEqual,Coth(1)})");
    // Coth(0+) tends to +Infinity
    check("Coth(IntervalData({0,Less,LessEqual,2}))", //
        "IntervalData({Coth(2),LessEqual,Less,Infinity})");
    check("Coth(IntervalData({-1,LessEqual,LessEqual,2}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Coth(1)},{Coth(2),LessEqual,Less,Infinity})");
    check("Csch(IntervalData({1,LessEqual,LessEqual,2}))", //
        "IntervalData({Csch(2),LessEqual,LessEqual,Csch(1)})");
    check("Csch(IntervalData({0,Less,LessEqual,2}))", //
        "IntervalData({Csch(2),LessEqual,Less,Infinity})");
    // an end at the pole 0 contributes the one-sided infinite limit only
    check("Coth(IntervalData({-2,LessEqual,LessEqual,0}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Coth(2)})");
    check("Csch(IntervalData({-3,LessEqual,Less,0}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Csch(3)})");
    check("ArcCos(IntervalData({-1/2,LessEqual,Less,1/3}))", //
        "IntervalData({ArcCos(1/3),Less,LessEqual,2/3*Pi})");
    check("ArcTanh(IntervalData({-1/2,Less,LessEqual,1/3}))", //
        "IntervalData({-ArcTanh(1/2),Less,LessEqual,ArcTanh(1/3)})");

    // Trigonometric
    check("Sin(IntervalData({0,LessEqual,LessEqual,Pi}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
    check("Cos(IntervalData({0,LessEqual,LessEqual,Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Cos(IntervalData({0,Less,Less,Pi/2}))", //
        "IntervalData({0,Less,Less,1})");
    check("Tan(IntervalData({0,LessEqual,LessEqual,1}))", //
        "IntervalData({0,LessEqual,LessEqual,Tan(1)})");
    check("Cot(IntervalData({1,LessEqual,LessEqual,2}))", //
        "IntervalData({Cot(2),LessEqual,LessEqual,Cot(1)})");
    // crossing a single pole splits the image into two rays
    check("Cot(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Cot(1)},{Cot(1),LessEqual,Less,Infinity})");
    check("Cot(IntervalData({Pi/6,LessEqual,LessEqual,Pi/3}))", //
        "IntervalData({1/Sqrt(3),LessEqual,LessEqual,Sqrt(3)})");

    // Inverse trigonometric
    check("ArcSin(IntervalData({-1,LessEqual,LessEqual,1}))", //
        "IntervalData({-Pi/2,LessEqual,LessEqual,Pi/2})");
    check("ArcCos(IntervalData({0,LessEqual,LessEqual,1/2}))", //
        "IntervalData({Pi/3,LessEqual,LessEqual,Pi/2})");
    check("ArcTan(IntervalData({0,LessEqual,LessEqual,1}))", //
        "IntervalData({0,LessEqual,LessEqual,Pi/4})");
    check("ArcSinh(IntervalData({0,LessEqual,LessEqual,1}))", //
        "IntervalData({0,LessEqual,LessEqual,ArcSinh(1)})");
    check("ArcTanh(IntervalData({0,LessEqual,LessEqual,1/2}))", //
        "IntervalData({0,LessEqual,LessEqual,ArcTanh(1/2)})");
  }

  /** Tests for IntervalMemberQ, the relational operators and equality. */
  @Test
  public void testIntervalDataMembershipAndComparisons() {
    // IntervalMemberQ
    check("IntervalMemberQ(IntervalData({1,LessEqual,LessEqual,5}),3)", //
        "True");
    check("IntervalMemberQ(IntervalData({1,LessEqual,LessEqual,5}),6)", //
        "False");
    check("IntervalMemberQ(IntervalData({1,LessEqual,LessEqual,5}),1)", //
        "True");
    check("IntervalMemberQ(IntervalData({1,Less,Less,5}),1)", //
        "False");
    check("IntervalMemberQ(IntervalData({1,Less,Less,5}),5)", //
        "False");
    check("IntervalMemberQ(IntervalData({1,LessEqual,LessEqual,5}),{2,7})", //
        "{True,False}");

    // Comparisons - disjoint intervals are decidable
    check("Less(IntervalData({1,LessEqual,LessEqual,2}),IntervalData({5,LessEqual,LessEqual,6}))", //
        "True");
    check(
        "Greater(IntervalData({5,LessEqual,LessEqual,6}),IntervalData({1,LessEqual,LessEqual,2}))", //
        "True");
    check("Greater(IntervalData({5,LessEqual,LessEqual,6}),3)", //
        "True");
    check("Less(IntervalData({2,LessEqual,LessEqual,3}),4)", //
        "True");
    check("Less(3,IntervalData({4,LessEqual,LessEqual,5}))", //
        "True");

    // Comparisons - closed bounds that touch
    check("Less(IntervalData({1,LessEqual,LessEqual,2}),IntervalData({2,LessEqual,LessEqual,3}))", //
        "IntervalData({1,LessEqual,LessEqual,2})<IntervalData({2,LessEqual,LessEqual,3})");
    check(
        "LessEqual(IntervalData({1,LessEqual,LessEqual,2}),IntervalData({2,LessEqual,LessEqual,3}))", //
        "True");
    check(
        "GreaterEqual(IntervalData({5,LessEqual,LessEqual,6}),IntervalData({3,LessEqual,LessEqual,4}))", //
        "True");

    // Comparisons - an open bound excludes the touching value, so Less becomes decidable
    check("Less(IntervalData({1,LessEqual,Less,2}),IntervalData({2,LessEqual,LessEqual,3}))", //
        "True");
    check("Less(IntervalData({1,LessEqual,LessEqual,2}),IntervalData({2,Less,LessEqual,3}))", //
        "True");

    // Comparisons - overlapping intervals stay undecided
    check("Less(IntervalData({1,LessEqual,LessEqual,5}),IntervalData({3,LessEqual,LessEqual,7}))", //
        "IntervalData({1,LessEqual,LessEqual,5})<IntervalData({3,LessEqual,LessEqual,7})");

    // Equality
    check("IntervalData({2,LessEqual,LessEqual,3})==IntervalData({4,LessEqual,LessEqual,5})", //
        "False");
    check("IntervalData({2,LessEqual,LessEqual,3})!=IntervalData({4,LessEqual,LessEqual,5})", //
        "True");
    check("IntervalData({2,LessEqual,LessEqual,3})==IntervalData({2,LessEqual,LessEqual,3})", //
        "True");
    // touching but disjoint because the upper bound is open
    check("IntervalData({1,LessEqual,Less,2})==IntervalData({2,LessEqual,LessEqual,3})", //
        "False");
  }

  /** Tests for Min, Max, MinMax and unions/intersections/complements of intervals. */
  @Test
  public void testIntervalDataPropertiesAndSets() {
    // Min / Max / MinMax
    check("Min(IntervalData({3,LessEqual,LessEqual,5}))", //
        "3");
    check("Max(IntervalData({3,LessEqual,LessEqual,5}))", //
        "5");
    check("Min(IntervalData({3,LessEqual,LessEqual,5},{1,LessEqual,LessEqual,2}))", //
        "1");
    check("Max(IntervalData({1,LessEqual,LessEqual,3},{5,LessEqual,LessEqual,7}))", //
        "7");
    check("MinMax(IntervalData({2,LessEqual,LessEqual,7}))", //
        "{2,7}");
    check("MinMax(IntervalData({1,LessEqual,LessEqual,2},{5,LessEqual,LessEqual,8}))", //
        "{1,8}");
    // symbolic bounds are not orderable
    check("MinMax(IntervalData({a,LessEqual,LessEqual,b}))", //
        "MinMax(IntervalData({a,LessEqual,LessEqual,b}))");

    // Union / Intersection / Complement
    check(
        "IntervalUnion(IntervalData({1,LessEqual,LessEqual,3}),IntervalData({5,LessEqual,LessEqual,7}))", //
        "IntervalData({1,LessEqual,LessEqual,3},{5,LessEqual,LessEqual,7})");
    check(
        "IntervalUnion(IntervalData({1,LessEqual,LessEqual,4}),IntervalData({3,LessEqual,LessEqual,7}))", //
        "IntervalData({1,LessEqual,LessEqual,7})");
    check(
        "IntervalIntersection(IntervalData({1,LessEqual,LessEqual,3}),IntervalData({2,LessEqual,LessEqual,5}))", //
        "IntervalData({2,LessEqual,LessEqual,3})");
    check(
        "IntervalIntersection(IntervalData({1,LessEqual,LessEqual,2}),IntervalData({4,LessEqual,LessEqual,5}))", //
        "IntervalData()");
    check(
        "IntervalComplement(IntervalData({0,LessEqual,LessEqual,10}),IntervalData({2,LessEqual,LessEqual,4}))", //
        "IntervalData({0,LessEqual,Less,2},{4,Less,LessEqual,10})");
  }

  @Test
  public void testIntervalDataCos() {
    check("Cos(IntervalData({-Infinity,Less,Less,0}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");

    check("Cos(IntervalData({0,Less,Less,Pi/2}))", //
        "IntervalData({0,Less,Less,1})");
    check("Cos(IntervalData({0,LessEqual,Less,Pi/2}))", //
        "IntervalData({0,Less,LessEqual,1})");
    check("Cos(IntervalData({0,Less,LessEqual,Pi/2}))", //
        "IntervalData({0,LessEqual,Less,1})");
    check("Cos(IntervalData({0,LessEqual,LessEqual,Pi/2}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");

    check("Cos(IntervalData({Pi/2,Less,Less,Pi}))", //
        "IntervalData({-1,Less,Less,0})");
    check("Cos(IntervalData({Pi/2,LessEqual,Less,Pi}))", //
        "IntervalData({-1,Less,LessEqual,0})");
    check("Cos(IntervalData({Pi/2,Less,LessEqual,Pi}))", //
        "IntervalData({-1,LessEqual,Less,0})");
    check("Cos(IntervalData({Pi/2,LessEqual,LessEqual,Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,0})");

    check("Cos(IntervalData({Pi,Less,Less,3/2*Pi}))", //
        "IntervalData({-1,Less,Less,0})");
    check("Cos(IntervalData({Pi,LessEqual,Less,3/2*Pi}))", //
        "IntervalData({-1,LessEqual,Less,0})");
    check("Cos(IntervalData({Pi,Less,LessEqual,3/2*Pi}))", //
        "IntervalData({-1,Less,LessEqual,0})");
    check("Cos(IntervalData({Pi,LessEqual,LessEqual,3/2*Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,0})");
  }

  @Test
  public void testIntervalDataSin() {
    check("Sin(IntervalData({-Infinity,Less,Less,0}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");

    check("Sin(IntervalData({0,Less,Less,Pi/2}))", //
        "IntervalData({0,Less,Less,1})");
    check("Sin(IntervalData({0,LessEqual,Less,Pi/2}))", //
        "IntervalData({0,LessEqual,Less,1})");
    check("Sin(IntervalData({0,Less,LessEqual,Pi/2}))", //
        "IntervalData({0,Less,LessEqual,1})");
    check("Sin(IntervalData({0,LessEqual,LessEqual,Pi/2}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");

    check("Sin(IntervalData({Pi/2,Less,Less,Pi}))", //
        "IntervalData({0,Less,Less,1})");
    check("Sin(IntervalData({Pi/2,LessEqual,Less,Pi}))", //
        "IntervalData({0,Less,LessEqual,1})");
    check("Sin(IntervalData({Pi/2,Less,LessEqual,Pi}))", //
        "IntervalData({0,LessEqual,Less,1})");
    check("Sin(IntervalData({Pi/2,LessEqual,LessEqual,Pi}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");

    check("Sin(IntervalData({Pi,Less,Less,3/2*Pi}))", //
        "IntervalData({-1,Less,Less,0})");
    check("Sin(IntervalData({Pi,LessEqual,Less,3/2*Pi}))", //
        "IntervalData({-1,Less,LessEqual,0})");
    check("Sin(IntervalData({Pi,Less,LessEqual,3/2*Pi}))", //
        "IntervalData({-1,LessEqual,Less,0})");
    check("Sin(IntervalData({Pi,LessEqual,LessEqual,3/2*Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,0})");
  }

  @Test
  public void testIntervalDataSinCosExtrema() {
    // Pi lies inside: the minimum -1 is reached, the maximum is the larger bound value
    check("Cos(IntervalData({1,LessEqual,LessEqual,5}))", //
        "IntervalData({-1,LessEqual,LessEqual,Cos(1)})");
    // 0 lies inside: the maximum 1 is reached, the minimum is the smaller bound value
    check("Cos(IntervalData({-1,LessEqual,LessEqual,3}))", //
        "IntervalData({Cos(3),LessEqual,LessEqual,1})");
    // 0 and Pi lie inside
    check("Cos(IntervalData({-1,LessEqual,LessEqual,4}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Cos(IntervalData({-1,Less,Less,4}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Sin(IntervalData({0,Less,Less,5}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Sin(IntervalData({2,LessEqual,LessEqual,6}))", //
        "IntervalData({-1,LessEqual,LessEqual,Sin(2)})");
    // one extremum inside an open interval is reached, the other bound stays open
    check("Sin(IntervalData({0,Less,Less,3}))", //
        "IntervalData({0,Less,LessEqual,1})");
    check("Cos(IntervalData({2,Less,Less,4}))", //
        "IntervalData({-1,LessEqual,Less,Cos(2)})");
    // the maximum on an open bound is not reached
    check("Sin(IntervalData({Pi/2,Less,Less,3}))", //
        "IntervalData({Sin(3),Less,Less,1})");
    check("Cos(Interval({1,5}))", //
        "Interval({-1,Cos(1)})");
    check("Sin(Interval({-1,3}))", //
        "Interval({-Sin(1),1})");
  }

  @Test
  public void testIntervalPlus() {
    check("Interval({2,7})*x+Interval({3,5})*x", //
        "Interval({5,12})*x");
  }

  @Test
  public void testIntervalDataPlus() {
    check("Interval({2,7})*x+IntervalData({3,LessEqual,Less,5})*x", //
        "IntervalData({5,LessEqual,Less,12})*x");
    check("IntervalData({2,Less,Less,7})*x+IntervalData({3,LessEqual,Less,5})*x", //
        "IntervalData({5,Less,Less,12})*x");
  }

  @Test
  public void testIntervalDataTimes() {
    check("Interval({2,7})*y^2*IntervalData({3,LessEqual,Less,5})*x^3", //
        "IntervalData({6,LessEqual,Less,35})*x^3*y^2");
    check("IntervalData({2,Less,Less,7})*y^2*IntervalData({3,LessEqual,Less,5})*x^3", //
        "IntervalData({6,Less,Less,35})*x^3*y^2");
  }


  @Test
  public void testIntervalPower() {
    check("Interval({-3,2})^4", //
        "Interval({0,81})");
  }



  @Test
  public void testIntervalDataArccos() {
    check("ArcCos(IntervalData({-1,LessEqual,LessEqual,1/2}))", //
        "IntervalData({Pi/3,LessEqual,LessEqual,Pi})");
  }

  @Test
  public void testIntervalDataPower() {
    check("IntervalData({-3,LessEqual,LessEqual,2})^4", //
        "IntervalData({0,LessEqual,LessEqual,81})");
    check("IntervalData({-3,LessEqual,Less,3})^2", //
        "IntervalData({0,LessEqual,LessEqual,9})");
  }

  @Test
  public void testEqual() {
    assertEquals(//
        EvalEngine.get().evaluate(//
            F.Equal(F.IntervalData(F.List(F.ZZ(2), S.Less, S.LessEqual, F.ZZ(5))), //
                F.IntervalData(F.List(F.ZZ(2), S.Less, S.LessEqual, F.ZZ(5)))))
            .isTrue(),
        true);
    check("Equal(IntervalData({2,Less,Less, 5}), IntervalData({2,Less,Less, 5}))", //
        "True");
  }

  /** Check the values of x for which Abs(x) lies in the given interval. */
  private void checkInverseAbs(String intervalData, String expected) {
    IExpr result = IntervalDataSym.inverseAbs((IAST) evaluator.eval(intervalData));
    assertEquals(expected, result.toString());
  }

  @Test
  public void testInverseAbs() {
    // a non-negative interval is mirrored, the open and closed ends swap sides
    checkInverseAbs("IntervalData({2,LessEqual,Less,7})", //
        "IntervalData({-7,Less,LessEqual,-2},{2,LessEqual,Less,7})");
    checkInverseAbs("IntervalData({0,Less,LessEqual,4})", //
        "IntervalData({-4,LessEqual,Less,0},{0,Less,LessEqual,4})");
    // a negative lower bound doesn't restrict Abs(x), the upper bound decides both ends
    checkInverseAbs("IntervalData({-2,Less,LessEqual,7})", //
        "IntervalData({-7,LessEqual,LessEqual,7})");
    checkInverseAbs("IntervalData({-9,LessEqual,Less,4})", //
        "IntervalData({-4,Less,Less,4})");
    checkInverseAbs("IntervalData({-6,Less,LessEqual,6})", //
        "IntervalData({-6,LessEqual,LessEqual,6})");
    checkInverseAbs("IntervalData({-2,Less,Less,Infinity})", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
    checkInverseAbs("IntervalData({-2,Less,LessEqual,0})", //
        "IntervalData({0,LessEqual,LessEqual,0})");
    checkInverseAbs("IntervalData({-2,Less,Less,0})", //
        "IntervalData()");
    // Abs(x) is never negative
    checkInverseAbs("IntervalData({-8,LessEqual,LessEqual,-5})", //
        "IntervalData()");
  }

  @Test
  public void testToIntervalData() {
    check("ToIntervalData(Reals)", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
    check("ToIntervalData(a<42,a)", //
        "IntervalData({-Infinity,Less,Less,42})");

    check("ToIntervalData(a>17||a<42,a)", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
    check("ToIntervalData(a>17&&a<42,a)", //
        "IntervalData({17,Less,Less,42})");
  }

  @Test
  public void testIntervalComplement1() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2)))));

    IExpr iExprExpected = F.IntervalData(F.List(F.ZZ(2), F.Less, F.LessEqual, F.ZZ(3)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement2() {
    IExpr interval1 =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(3), F.LessEqual, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(4), F.LessEqual, F.LessEqual, F.ZZ(4)))));
    System.out.println(interval1.toString());
    IExpr interval2 =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(4), F.LessEqual, F.LessEqual, F.ZZ(4))),
            F.IntervalData(F.List(F.ZZ(3), F.LessEqual, F.LessEqual, F.ZZ(3)))));
    System.out.println(interval2.toString());
    IExpr iExprResult = F.eval(F.IntervalComplement(interval1, interval2));

    IExpr iExprExpected = F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement3() {
    IExpr interval1 =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(3), F.LessEqual, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(4), F.LessEqual, F.LessEqual, F.ZZ(4)))));
    System.out.println(interval1);
    IExpr iExprResult = F.eval(F.IntervalComplement(interval1,
        F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(3)))));

    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.Less, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(4), F.LessEqual, F.LessEqual, F.ZZ(4)))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement4() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(5))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(4)))));

    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.Less, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(4), F.Less, F.LessEqual, F.ZZ(5)))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement5() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)),
            F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.Less, F.CInfinity))));

    IExpr iExprExpected = F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.ZZ(0)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement6() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));

    IExpr iExprExpected = F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.ZZ(2)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement7() {
    IExpr iExprResult =
        F.eval(F.IntervalComplement(F.IntervalData(F.List(F.ZZ(1), F.Less, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));

    IExpr iExprExpected = F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.ZZ(2)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement8() {
    IExpr iExprResult =
        F.eval(F.IntervalComplement(F.IntervalData(F.List(F.ZZ(1), F.Less, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(2), F.Less, F.LessEqual, F.ZZ(3)))));
    IExpr iExprExpected = F.IntervalData(F.List(F.ZZ(1), F.Less, F.LessEqual, F.ZZ(2)));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement9() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1)))));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.Less, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(1), F.Less, F.LessEqual, F.ZZ(2)))));
    System.out.println(iExprExpected.toString());
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement10() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)),
            F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(1)))));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.ZZ(0))),
            F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.CInfinity))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement11() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)),
            F.IntervalData(F.List(F.ZZ(0), F.Less, F.LessEqual, F.ZZ(1)))));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.LessEqual, F.ZZ(0))),
            F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.CInfinity))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement12() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)),
            F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.Less, F.ZZ(1)))));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.ZZ(0))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.CInfinity))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement13() {
    IExpr iExprResult = F.eval(
        F.IntervalComplement(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)),
            F.IntervalData(F.List(F.ZZ(0), F.Less, F.Less, F.ZZ(1)))));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.LessEqual, F.ZZ(0))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.CInfinity))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalComplement14() {
    IExpr interval2 =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));
    System.out.println(interval2.toString());
    IExpr iExprResult = F.eval(F.IntervalComplement(
        F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.CInfinity)), interval2));
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.ZZ(0))),
            F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(3), F.Less, F.Less, F.CInfinity))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }


  @Test
  public void testIntervalDataComplement() {
    // Complement with an empty set as the first argument: The complement of an empty set with any
    // other set is the empty set.
    check("IntervalComplement(IntervalData(),IntervalData({1, LessEqual, LessEqual, 5}))", //
        "IntervalData()");
    // Complement with an empty set as the second argument: The complement of a set with an empty
    // set is the original set.
    check("IntervalComplement(IntervalData({1, LessEqual, LessEqual, 5}),IntervalData())", //
        "IntervalData({1,LessEqual,LessEqual,5})");
    // Complement of two disjoint intervals: If two intervals are disjoint, the complement is the
    // first interval.
    check(
        "IntervalComplement(IntervalData({1, LessEqual, LessEqual, 5}),IntervalData({6, LessEqual, LessEqual,10}))", //
        "IntervalData({1,LessEqual,LessEqual,5})");
    // Second interval is a subset of the first interval: Subtracting a smaller interval from a
    // larger one that contains it.
    check(
        "IntervalComplement(IntervalData({0, LessEqual, LessEqual, 10}),IntervalData({3, LessEqual, LessEqual,7}))", //
        "IntervalData({0,LessEqual,Less,3},{7,Less,LessEqual,10})");
    // First interval is a subset of the second interval: Subtracting a larger interval from a
    // smaller one contained within it results in an empty set.
    check(
        "IntervalComplement(IntervalData({3, LessEqual, LessEqual, 7}),IntervalData({0, LessEqual, LessEqual,10}))", //
        "IntervalData()");
    // Complement of two overlapping intervals: Subtracting an overlapping interval.
    check(
        "IntervalComplement(IntervalData({1, LessEqual, LessEqual, 5}),IntervalData({3, LessEqual, LessEqual,7}))", //
        "IntervalData({1,LessEqual,Less,3})");
    // Complement with open and closed boundaries: Demonstrates correct handling of open (<) and
    // closed (<=) boundaries.
    check(
        "IntervalComplement(IntervalData({0, Less, Less, 10}),IntervalData({3, LessEqual, LessEqual,7}))", //
        "IntervalData({0,Less,Less,3},{7,Less,Less,10})");
    // Complement involving infinity: Subtracting a finite interval from the set of all real
    // numbers.
    check(
        "IntervalComplement(IntervalData({-Infinity, Less, Less, Infinity}),IntervalData({-5, LessEqual, Less,5}))", //
        "IntervalData({-Infinity,Less,Less,-5},{5,LessEqual,Less,Infinity})");
    // Complement with a union of intervals: Subtracting an interval from a union of two other
    // intervals.
    check(
        "IntervalComplement(IntervalData({0, LessEqual, LessEqual, 10},{20, LessEqual, LessEqual, 30}),IntervalData({5, LessEqual, LessEqual,25}))", //
        "IntervalData({0,LessEqual,Less,5},{25,Less,LessEqual,30})");
    // Complement resulting in a single point removal: Subtracting an open interval from a closed
    // interval where the boundaries meet.
    check(
        "IntervalComplement(IntervalData({0, LessEqual, LessEqual, 10}),IntervalData({0, Less, Less,10}))", //
        "IntervalData({0,LessEqual,LessEqual,0},{10,LessEqual,LessEqual,10})");

    check("IntervalComplement(IntervalData({-Infinity, LessEqual, LessEqual, Infinity})," //
        + "IntervalData({-Infinity, Less, Less, Infinity}))", //
        "IntervalData()");
    check("IntervalComplement(IntervalData({-Infinity, LessEqual, LessEqual, Infinity})," //
        + "IntervalData({-Infinity, LessEqual, LessEqual, Infinity}))", //
        "IntervalData()");

    check("IntervalComplement(IntervalData({-3/4, LessEqual, LessEqual, 3/4})," //
        + "IntervalData({-3/4, LessEqual, LessEqual, 3/4}))", //
        "IntervalData()");
    check("IntervalComplement(IntervalData()," //
        + "IntervalData({-42, LessEqual, LessEqual, 42}))", //
        "IntervalData()");
    check("IntervalComplement(IntervalData({-3/4, LessEqual, LessEqual, 3/4})," //
        + "IntervalData( ))", //
        "IntervalData({-3/4,LessEqual,LessEqual,3/4})");

    check("IntervalComplement(IntervalData({-3, Less, Less, 4})," //
        + "IntervalData({-3, LessEqual, LessEqual, 1}))", //
        "IntervalData({1,Less,Less,4})");
    check("IntervalComplement(IntervalData({-3, LessEqual, Less, 4})," //
        + "IntervalData({-3, Less, LessEqual, 1}))", //
        "IntervalData({-3,LessEqual,LessEqual,-3},{1,Less,Less,4})");

    check("IntervalComplement(IntervalData({-3, LessEqual, Less, 4})," //
        + "IntervalData({-3, LessEqual, LessEqual, 1}))", //
        "IntervalData({1,Less,Less,4})");


    check("IntervalComplement(IntervalData({-4, LessEqual, Less, 3})," //
        + "IntervalData({0, LessEqual, LessEqual, 3}))", //
        "IntervalData({-4,LessEqual,Less,0})");
    check("IntervalComplement(IntervalData({-4, LessEqual, LessEqual, 3})," //
        + "IntervalData({0, LessEqual, Less, 3}))", //
        "IntervalData({-4,LessEqual,Less,0},{3,LessEqual,LessEqual,3})");

    check("IntervalComplement(IntervalData({1/2, LessEqual, LessEqual, 3})," //
        + "IntervalData({0, LessEqual, LessEqual, 1}, {E, LessEqual, Less, 4}))", //
        "IntervalData({1,Less,Less,E})");
    check("IntervalComplement(ToIntervalData(Reals)," //
        + "IntervalData({0, LessEqual, LessEqual, 1}, {E, LessEqual, Less, 4}))", //
        "IntervalData({-Infinity,Less,Less,0},{1,Less,Less,E},{4,LessEqual,Less,Infinity})");
  }



  @Test
  public void testIntervalDataNonsense() {
    check("IntervalData(True,2+I,7*Sqrt(2))", //
        "IntervalData(True,2+I,7*Sqrt(2))");
  }

  @Test
  public void testIntervalData() {
    check("Infinity > Infinity", //
        "False");
    check("-Infinity > -Infinity", //
        "False");

    check("IntervalData({-Infinity,Less, Less, Infinity })", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
    // create empty interval for infinit on both sides
    check("IntervalData({Infinity,Less, Less, Infinity })", //
        "IntervalData()");
    check("IntervalData({-Infinity,Less,  Less, -Infinity })", //
        "IntervalData()");

    check("IntervalData({1,LessEqual,  Less, -1 })", //
        "IntervalData({-1,Less,LessEqual,1})");
    check("IntervalData({0,Less,  Less, 0 })", //
        "IntervalData()");



    check("IntervalData({1, LessEqual, LessEqual, 2}, {2, Less, LessEqual, 3})", //
        "IntervalData({1,LessEqual,LessEqual,3})");


    // print message IntervalData: The expression {-1/2,LessEqual} is not a valid interval.
    check("IntervalData({-1/2, LessEqual})", //
        "IntervalData({-1/2,LessEqual})");

    check("IntervalData({-1/2, LessEqual, LessEqual, 1/2}, {2, Less, LessEqual, 3 + 1/2})", //
        "IntervalData({-1/2,LessEqual,LessEqual,1/2},{2,Less,LessEqual,7/2})");
  }

  @Test
  public void testIntervalMemberQ() {
    check("IntervalMemberQ(IntervalData({2,Less,Less, 5}), Pi)", //
        "True");
    check("IntervalMemberQ(IntervalData({2,Less,Less, Pi}), Pi)", //
        "False");
    check("IntervalMemberQ(IntervalData({2,Less,LessEqual, Pi}), Pi)", //
        "True");
  }

  @Test
  public void testIntervalMemberQOfSeveralParts() {
    check("IntervalMemberQ(IntervalData({1,LessEqual,Less,2},{3,Less,Less,5}), IntervalData({1,Less,Less,3/2},{4,Less,Less,5}))", //
        "True");
    check("IntervalMemberQ(IntervalData({1,Less,Less,5}), IntervalData({1,Less,Less,2},{3,LessEqual,LessEqual,4}))", //
        "True");
    check("IntervalMemberQ(IntervalData({1,Less,Less,5}), IntervalData({1,LessEqual,Less,2},{3,Less,Less,4}))", //
        "False");
  }

  @Test
  public void testPlus() {
    check(
        "IntervalData({-1/2, LessEqual, LessEqual, 1/2})+IntervalData( {2, LessEqual, LessEqual, 3 + 1/2})", //
        "IntervalData({3/2,LessEqual,LessEqual,4})");
    check(
        "IntervalData({-1/2, LessEqual, LessEqual, 1/2})+IntervalData( {2, Less, LessEqual, 3 + 1/2})", //
        "IntervalData({3/2,Less,LessEqual,4})");
    check("IntervalData({-1/2, LessEqual, Less, 1/2})+IntervalData( {2, Less, LessEqual, 3 + 1/2})", //
        "IntervalData({3/2,Less,Less,4})");
    check("IntervalData({-1/2, Less, Less, 1/2})+IntervalData( {2, Less, Less, 3 + 1/2})", //
        "IntervalData({3/2,Less,Less,4})");
  }

  @Test
  public void testTimes() {
    check("IntervalData({0,LessEqual,LessEqual,1})*IntervalData({-Infinity,Less,LessEqual,-1})",
        "IntervalData({-Infinity,Less,LessEqual,0})");

    check("IntervalData({0,LessEqual, LessEqual,1})*IntervalData({1,LessEqual, Less,Infinity})", //
        "IntervalData({0,LessEqual,Less,Infinity})");
    check(
        "IntervalData({0,LessEqual, LessEqual,1})*(IntervalData({0,LessEqual, LessEqual,1})^(-1))", //
        "IntervalData({0,LessEqual,Less,Infinity})");

    check("-1/2 * Interval( {2, 3 + 1/2})", //
        "Interval({-7/4,-1})");
    check("-1/2 * IntervalData( {2, Less, LessEqual, 3 + 1/2})", //
        "IntervalData({-7/4,LessEqual,Less,-1})");

    check("IntervalData({1,Less,Less, 6}) * IntervalData({0, Less,Less,2})", //
        "IntervalData({0,Less,Less,12})");
    check(
        "IntervalData({-1/2, LessEqual, LessEqual, 1/2})*IntervalData( {2, Less, LessEqual, 3 +   1/2})", //
        "IntervalData({-7/4,LessEqual,LessEqual,7/4})");
    check(
        "IntervalData({-1/2, LessEqual, Less, 1/2})*IntervalData( {2, Less, LessEqual, 3 +   1/2})", //
        "IntervalData({-7/4,LessEqual,Less,7/4})");
    check("IntervalData({-1/2, Less, Less, 1/2})*IntervalData( {2, Less, Less, 3 +   1/2})", //
        "IntervalData({-7/4,Less,Less,7/4})");

  }

  @Test
  public void testTimesEdgeCases() {
    // Both intervals purely positive
    check("IntervalData({2,LessEqual,LessEqual,3})*IntervalData({4,LessEqual,LessEqual,5})",
        "IntervalData({8,LessEqual,LessEqual,15})");

    // Both intervals purely negative
    check("IntervalData({-5,LessEqual,LessEqual,-2})*IntervalData({-3,LessEqual,LessEqual,-1})",
        "IntervalData({2,LessEqual,LessEqual,15})");

    // One positive, one negative
    check("IntervalData({2,LessEqual,LessEqual,3})*IntervalData({-5,LessEqual,LessEqual,-1})",
        "IntervalData({-15,LessEqual,LessEqual,-2})");

    // Interval containing zero on left boundary (closed)
    check("IntervalData({0,LessEqual,LessEqual,3})*IntervalData({2,LessEqual,LessEqual,5})",
        "IntervalData({0,LessEqual,LessEqual,15})");

    // Interval containing zero on left boundary (open)
    check("IntervalData({0,Less,LessEqual,3})*IntervalData({2,LessEqual,LessEqual,5})",
        "IntervalData({0,Less,LessEqual,15})");

    // Interval straddling zero
    check("IntervalData({-2,LessEqual,LessEqual,3})*IntervalData({4,LessEqual,LessEqual,5})",
        "IntervalData({-10,LessEqual,LessEqual,15})");

    // Both intervals straddling zero
    check("IntervalData({-2,LessEqual,LessEqual,3})*IntervalData({-4,LessEqual,LessEqual,5})",
        "IntervalData({-12,LessEqual,LessEqual,15})");

    // Multiplication with single point interval
    check("IntervalData({3,LessEqual,LessEqual,3})*IntervalData({2,LessEqual,LessEqual,5})",
        "IntervalData({6,LessEqual,LessEqual,15})");

    // Multiplication with zero-width point at zero
    check("IntervalData({0,LessEqual,LessEqual,0})*IntervalData({2,LessEqual,LessEqual,5})",
        "IntervalData({0,LessEqual,LessEqual,0})");

    // Zero point times interval straddling zero
    check("IntervalData({0,LessEqual,LessEqual,0})*IntervalData({-3,LessEqual,LessEqual,5})",
        "IntervalData({0,LessEqual,LessEqual,0})");

    // Infinity on one side
    check("IntervalData({1,LessEqual,Less,Infinity})*IntervalData({2,LessEqual,LessEqual,3})",
        "IntervalData({2,LessEqual,Less,Infinity})");

    // Negative infinity on one side
    check("IntervalData({-Infinity,Less,LessEqual,-1})*IntervalData({2,LessEqual,LessEqual,3})",
        "IntervalData({-Infinity,Less,LessEqual,-2})");

    // Both open boundaries
    check("IntervalData({1,Less,Less,3})*IntervalData({2,Less,Less,4})",
        "IntervalData({2,Less,Less,12})");

    // Mixed open/closed boundaries
    check("IntervalData({1,Less,LessEqual,3})*IntervalData({2,LessEqual,Less,4})",
        "IntervalData({2,Less,Less,12})");

    // Zero times infinity edge case
    check("IntervalData({0,LessEqual,LessEqual,1})*IntervalData({-Infinity,Less,LessEqual,-1})",
        "IntervalData({-Infinity,Less,LessEqual,0})");

    // Negative times negative infinity
    check("IntervalData({-2,LessEqual,LessEqual,-1})*IntervalData({-Infinity,Less,LessEqual,-1})",
        "IntervalData({1,LessEqual,Less,Infinity})");

    // Multiple sub-intervals
    check(
        "IntervalData({1,LessEqual,LessEqual,2},{4,LessEqual,LessEqual,5})*IntervalData({3,LessEqual,LessEqual,3})",
        "IntervalData({3,LessEqual,LessEqual,6},{12,LessEqual,LessEqual,15})");

    // Both have multiple sub-intervals
    check(
        "IntervalData({1,LessEqual,LessEqual,2},{5,LessEqual,LessEqual,6})*IntervalData({1,LessEqual,LessEqual,1},{3,LessEqual,LessEqual,3})",
        "IntervalData({1,LessEqual,LessEqual,2},{3,LessEqual,LessEqual,6},{15,LessEqual,LessEqual,\n" //
            + "18})");

    // Small open interval near zero times large interval
    check("IntervalData({0,Less,Less,1})*IntervalData({0,Less,Less,1})",
        "IntervalData({0,Less,Less,1})");
  }


  @Test
  public void testIssue684_1() {
    EvalEngine engine = EvalEngine.get();
    IExpr iExprResult = engine
        .evaluate(F.IntervalIntersection(F.IntervalData(F.List(F.ZZ(0), F.Less, F.Less, F.num(2))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2)))));
    IExpr iExprExpected =
        engine.evaluate(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.ZZ(2))));
    assertTrue(engine.evaluate(F.Equal(iExprResult, iExprExpected)).isTrue());
  }

  @Test
  public void testIssue684_2() {
    EvalEngine engine = EvalEngine.get();
    IExpr union = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));
    IExpr iExprResult = engine.evaluate(F.IntervalIntersection(
        F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(2))), union));
    // IExpr iExprExpected = engine.evaluate(
    // F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(1))),
    // F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(2)))));

    assertTrue(engine.evaluate(
        F.Equal(iExprResult, F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2)))))
        .isTrue());
  }

  @Test
  public void testIssue684_3() {
    EvalEngine engine = EvalEngine.get();
    IExpr union = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));
    IExpr iExprResult = engine.evaluate(
        F.IntervalIntersection(union, F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.ZZ(2)))));
    assertTrue(iExprResult.isEmpty());
  }

  @Test
  public void testIssue684_4() {
    EvalEngine engine = EvalEngine.get();
    IExpr iExprResult = engine
        .evaluate(F.IntervalIntersection(F.IntervalData(F.List(F.ZZ(0), F.Less, F.Less, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1)))));
    assertTrue(iExprResult.isEmpty());
  }

  @Test
  public void testIssue684_5() {
    EvalEngine engine = EvalEngine.get();
    IExpr union = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(0), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(3)))));
    IExpr iExprResult = engine.evaluate(F.IntervalIntersection(
        F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2))), union));
    IExpr iExprExpected = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(2)))));
    assertTrue(EvalEngine.get().evaluate(F.Equal(iExprResult, iExprExpected)).isTrue());
  }

  // TODO implement IntervalComplement
  // public void testIssue684_6() {
  // EvalEngine engine = EvalEngine.get();
  // IExpr iExprResult = engine.evaluate(F.IntervalComplement(F.ToIntervalData(S.Reals),
  // F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2)))));
  // IExpr iExprExpected = engine
  // .evaluate(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.Less, F.ZZ(1))),
  // F.IntervalData(F.List(F.ZZ(2), F.Less, F.Less, F.CInfinity))));
  // assertTrue(EvalEngine.get().evaluate(F.Equal(iExprResult, iExprExpected)).isTrue());
  // }

  @Test
  public void testIssue684_7() {
    EvalEngine engine = EvalEngine.get();
    IExpr iExprResult = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(1))),
            F.IntervalData(F.List(F.ZZ(1), F.Less, F.Less, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(2), F.LessEqual, F.LessEqual, F.ZZ(2)))));
    IExpr iExprExpected =
        engine.evaluate(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(2))));
    assertTrue(EvalEngine.get().evaluate(F.Equal(iExprResult, iExprExpected)).isTrue());
  }

  @Test
  public void testIssue684_8() {
    EvalEngine engine = EvalEngine.get();
    IExpr iExprResult = engine.evaluate(
        F.IntervalUnion(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.ZZ(2), F.Less, F.Less, F.ZZ(3)))));
    IExpr iExprExpected =
        engine.evaluate(F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.LessEqual, F.ZZ(3))));
    assertTrue(EvalEngine.get().evaluate(F.Equal(iExprResult, iExprExpected)).isTrue());
  }

  @Test
  public void testIntervalDataIntersection() {
    check("IntervalIntersection(IntervalData({1, LessEqual, LessEqual, 2})," //
        + "IntervalData({0,LessEqual,LessEqual,1},{2,LessEqual,LessEqual,3}))", //
        "IntervalData({1,LessEqual,LessEqual,1},{2,LessEqual,LessEqual,2})");
    check("IntervalIntersection(IntervalData({0,LessEqual,LessEqual,1},{2,LessEqual,LessEqual,3})," //
        + "IntervalData({1, LessEqual, LessEqual, 2}))", //
        "IntervalData({1,LessEqual,LessEqual,1},{2,LessEqual,LessEqual,2})");

    check("IntervalIntersection(IntervalData({0,LessEqual,LessEqual,1},{2,LessEqual,LessEqual,3})," //
        + "IntervalData({1, Less, Less, 2}))", //
        "IntervalData()");

    check("IntervalIntersection(IntervalData({0, Less, Less, 2.0})," //
        + "IntervalData({1, LessEqual, LessEqual, 2}))", //
        "IntervalData({1,LessEqual,Less,2.0})");

    check("IntervalIntersection(IntervalData({1, LessEqual, Less, 2.0})," //
        + "IntervalData({1.0, Less, LessEqual, 2}))", //
        "IntervalData({1.0,Less,Less,2.0})");
    check("IntervalIntersection(IntervalData({0, Less, Less, 2.0})," //
        + "IntervalData({1, LessEqual, LessEqual, 2}))", //
        "IntervalData({1,LessEqual,Less,2.0})");

  }

  @Test
  public void testIntervalUnionIssue684() {
    IExpr iExprResult =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.ZZ(3), F.Less, F.Less, F.ZZ(4))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(7), F.LessEqual, F.Less, F.ZZ(8))),
            F.IntervalData(F.List(F.ZZ(6), F.LessEqual, F.LessEqual, F.ZZ(9))),
            F.IntervalData(F.List(F.ZZ(2), F.Less, F.LessEqual, F.ZZ(3))),
            F.IntervalData(F.List(F.CNInfinity, F.Less, F.LessEqual, F.ZZ(-1)))));
    System.out.println(iExprResult.toString());
    IExpr iExprExpected =
        F.eval(F.IntervalUnion(F.IntervalData(F.List(F.CNInfinity, F.Less, F.LessEqual, F.ZZ(-1))),
            F.IntervalData(F.List(F.ZZ(1), F.LessEqual, F.Less, F.ZZ(2))),
            F.IntervalData(F.List(F.ZZ(2), F.Less, F.Less, F.ZZ(4))),
            F.IntervalData(F.List(F.ZZ(6), F.LessEqual, F.LessEqual, F.ZZ(9)))));
    assertEquals(iExprResult.toString(), iExprExpected.toString());
  }

  @Test
  public void testIntervalDataUnion() {
    check("IntervalUnion(IntervalData({1, Less, Less, 1})," //
        + "IntervalData({2, LessEqual, LessEqual, 3}))", //
        "IntervalData({2,LessEqual,LessEqual,3})");

    check("IntervalUnion(IntervalData({1, LessEqual, LessEqual, 3})," //
        + "IntervalData({2, Less, Less, 3}))", //
        "IntervalData({1,LessEqual,LessEqual,3})");

    check("IntervalUnion(IntervalData({1, LessEqual, LessEqual, 1} )," //
        + "IntervalData({1, Less, Less, 2} ),"//
        + "IntervalData({2, LessEqual, LessEqual, 2} ))", //
        "IntervalData({1,LessEqual,LessEqual,2})");

    check(
        "IntervalUnion(IntervalData({-1/2, LessEqual, LessEqual, 1/2}, {2, Less, LessEqual, 3 + 1/2})," //
            + "IntervalData({0, LessEqual, LessEqual, 1}, {E, LessEqual, Less, 4}))", //
        "IntervalData({-1/2,LessEqual,LessEqual,1},{2,Less,Less,4})");

    check("IntervalUnion(IntervalData({1, LessEqual, Less, 2.0})," //
        + "IntervalData({1.0, Less, LessEqual, 2}))", //
        "IntervalData({1,LessEqual,LessEqual,2})");
    check("IntervalUnion(IntervalData({0, Less, Less, 2.0})," //
        + "IntervalData({1, LessEqual, LessEqual, 2}))", //
        "IntervalData({0,Less,LessEqual,2})");
  }

  /**
   * <code>Clip</code> is continuous and non decreasing, so the image of an interval is an
   * interval. The bound relations do not simply carry across, because <code>Clip</code> saturates:
   * a bound that is excluded from the domain can still be attained in the image.
   */
  @Test
  public void testIntervalDataClip() {
    // both bounds saturate, so the image reaches -1 and 1 even though the domain is open
    check("Clip(IntervalData({-3,Less,Less,5}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    // nothing saturates, so the open bounds stay open
    check("Clip(IntervalData({-1/2,Less,Less,1/2}))", //
        "IntervalData({-1/2,Less,Less,1/2})");
    // -1 sits exactly on the clipping bound and does not saturate, so it stays excluded
    check("Clip(IntervalData({-1,Less,Less,5}))", //
        "IntervalData({-1,Less,LessEqual,1})");
    check("Clip(IntervalData({-1,LessEqual,Less,5}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Clip(IntervalData({-Infinity,Less,Less,Infinity}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    // the whole open interval is clipped onto the single point -1, which it therefore attains
    check("Clip(IntervalData({-5,Less,Less,-1}))", //
        "IntervalData({-1,LessEqual,LessEqual,-1})");
    check("Clip(IntervalData({-5,Less,LessEqual,-1}))", //
        "IntervalData({-1,LessEqual,LessEqual,-1})");
    // fully saturated ranges stay intervals, they do not collapse to a number
    check("Clip(IntervalData({3,LessEqual,LessEqual,5}))", //
        "IntervalData({1,LessEqual,LessEqual,1})");
    check("Clip(IntervalData({-5,Less,Less,-2},{3,Less,Less,7}))", //
        "IntervalData({-1,LessEqual,LessEqual,-1},{1,LessEqual,LessEqual,1})");

    check("Clip(IntervalData({-3,Less,Less,5}),{0,2})", //
        "IntervalData({0,LessEqual,LessEqual,2})");
    check("Clip(IntervalData({-3,Less,Less,5}),{0,Infinity})", //
        "IntervalData({0,LessEqual,Less,5})");

    // which side of the range a symbolic bound falls on must not be guessed
    check("Clip(IntervalData({a,LessEqual,LessEqual,b}))", //
        "Clip(IntervalData({a,LessEqual,LessEqual,b}))");
    check("Clip(IntervalData())", //
        "Clip(IntervalData())");

    // with vMin/vMax of its own Clip is no longer monotonic, so the bounds are not mapped
    check("Clip(IntervalData({3,LessEqual,LessEqual,5}),{-1,1},{a,b})", //
        "b");
  }

  /** An empty part must not remove the parts after it. */
  @Test
  public void testEmptyPartKeepsOthers() {
    check("IntervalData({4,Less,Less,4},{6,LessEqual,LessEqual,9})", //
        "IntervalData({6,LessEqual,LessEqual,9})");
    check("IntervalData({-7,LessEqual,Less,-5},{2,Less,LessEqual,2},{3,LessEqual,LessEqual,4},{8,Less,Less,11})", //
        "IntervalData({-7,LessEqual,Less,-5},{3,LessEqual,LessEqual,4},{8,Less,Less,11})");
    check("IntervalUnion(IntervalData({3,Less,Less,3}),IntervalData({5,LessEqual,LessEqual,6}))", //
        "IntervalData({5,LessEqual,LessEqual,6})");
  }

  /** An isolated missing point and the part below a symbolic bound belong to the complement. */
  @Test
  public void testComplementPointAndSymbolicBounds() {
    check("IntervalComplement(IntervalData({-4,LessEqual,LessEqual,7}),IntervalData({-4,LessEqual,Less,3},{3,Less,LessEqual,7}))", //
        "IntervalData({3,LessEqual,LessEqual,3})");
    check("IntervalComplement(IntervalData({-4,LessEqual,LessEqual,7}),IntervalData({-4,LessEqual,Less,3},{3,LessEqual,LessEqual,7}))", //
        "IntervalData()");
    check("ToIntervalData(Not(2<x<6),x)", //
        "IntervalData({-Infinity,Less,LessEqual,2},{6,LessEqual,Less,Infinity})");
    check("ToIntervalData(Not(a<x<b),x)", //
        "ToIntervalData(!a<x<b,x)");
    check("ToIntervalData(Not(a<x<b)&&x>3,x)", //
        "ToIntervalData(!a<x<b&&x>3,x)");
    check("ToIntervalData(Not(a<x<b)||x>3,x)", //
        "ToIntervalData(!a<x<b||x>3,x)");
  }

  /** Reversed bounds are the empty set, a bound with the variable is no bound. */
  @Test
  public void testRelationBounds() {
    check("ToIntervalData(Pi<x<2,x)", //
        "IntervalData()");
    check("ToIntervalData(2<=x<=Pi,x)", //
        "IntervalData({2,LessEqual,LessEqual,Pi})");
    check("ToIntervalData(2>=x>=Pi,x)", //
        "IntervalData()");
    check("ToIntervalData(Inequality(2,Less,x,LessEqual,Pi),x)", //
        "IntervalData({2,Less,LessEqual,Pi})");
    check("ToIntervalData(x>Sin(x),x)", //
        "ToIntervalData(x>Sin(x),x)");
  }

  @Test
  public void testTimesReachedZeroAndSymbolicBounds() {
    check("IntervalData({0,LessEqual,LessEqual,3})*IntervalData({2,Less,Less,5})", //
        "IntervalData({0,LessEqual,Less,15})");
    check("IntervalData({-3,LessEqual,LessEqual,0})*IntervalData({2,Less,Less,5})", //
        "IntervalData({-15,Less,LessEqual,0})");
    check("IntervalData({0,LessEqual,LessEqual,0})*IntervalData({3,Less,Less,8})", //
        "IntervalData({0,LessEqual,LessEqual,0})");
    check("IntervalData({0,Less,Less,3})*IntervalData({2,LessEqual,LessEqual,5})", //
        "IntervalData({0,Less,Less,15})");
    check("IntervalData({-2,Less,LessEqual,2})*IntervalData({-2,Less,LessEqual,2})", //
        "IntervalData({-4,Less,LessEqual,4})");
    check("IntervalData({a,LessEqual,LessEqual,b})*IntervalData({1,LessEqual,LessEqual,3})", //
        "IntervalData({1,LessEqual,LessEqual,3})*IntervalData({a,LessEqual,LessEqual,b})");
  }

  @Test
  public void testPowerReachedBounds() {
    check("IntervalData({-3,Less,Less,0})^2", //
        "IntervalData({0,Less,Less,9})");
    check("IntervalData({-3,Less,LessEqual,0})^2", //
        "IntervalData({0,LessEqual,Less,9})");
    check("IntervalData({-3,Less,Less,1})^4", //
        "IntervalData({0,LessEqual,Less,81})");
    check("0^IntervalData({2,Less,Less,5})", //
        "IntervalData({0,LessEqual,LessEqual,0})");
    check("IntervalData({1,LessEqual,LessEqual,3})^IntervalData({2,Less,Less,4})", //
        "IntervalData({1,LessEqual,Less,81})");
    check("IntervalData({0,LessEqual,LessEqual,3})^IntervalData({2,Less,Less,4})", //
        "IntervalData({0,LessEqual,Less,81})");
    check("IntervalData({2,Less,Less,3})^IntervalData({0,LessEqual,LessEqual,2})", //
        "IntervalData({1,LessEqual,Less,9})");
  }

  @Test
  public void testReciprocal() {
    check("1/IntervalData({0,LessEqual,LessEqual,0})", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
    check("1/IntervalData({2,Less,LessEqual,4})", //
        "IntervalData({1/4,LessEqual,Less,1/2})");
    check("1/IntervalData({-2,LessEqual,Less,5})", //
        "IntervalData({-Infinity,Less,LessEqual,-1/2},{1/5,Less,Less,Infinity})");
    check("Assuming(Element(a|b,Reals),1/IntervalData({a,LessEqual,LessEqual,b}))", //
        "1/IntervalData({a,LessEqual,LessEqual,b})");
  }

  @Test
  public void testCotCscSecPoles() {
    check("Cot(IntervalData({1/3,Less,LessEqual,8/3}))", //
        "IntervalData({Cot(8/3),LessEqual,Less,Cot(1/3)})");
    check("Cot(IntervalData({0,Less,LessEqual,1}))", //
        "IntervalData({Cot(1),LessEqual,Less,Infinity})");
    check("Cot(IntervalData({-1,LessEqual,Less,0}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Cot(1)})");
    check("Cot(IntervalData({2,LessEqual,Less,Pi}))", //
        "IntervalData({-Infinity,Less,LessEqual,Cot(2)})");
    check("Cot(IntervalData({0,LessEqual,LessEqual,0}))", //
        "Cot(IntervalData({0,LessEqual,LessEqual,0}))");
    check("Csc(IntervalData({0,Less,LessEqual,1}))", //
        "IntervalData({Csc(1),LessEqual,Less,Infinity})");
    check("Csc(IntervalData({-1,LessEqual,Less,0}))", //
        "IntervalData({-Infinity,Less,LessEqual,-Csc(1)})");
    check("Sec(IntervalData({-Pi/2,Less,LessEqual,0}))", //
        "IntervalData({1,LessEqual,Less,Infinity})");
    check("Cot(Interval({1/3,8/3}))", //
        "Interval({Cot(8/3),Cot(1/3)})");
  }

  @Test
  public void testArcCotAcrossZero() {
    check("ArcCot(IntervalData({-1,LessEqual,Less,1}))", //
        "IntervalData({-Pi/2,Less,LessEqual,-Pi/4},{Pi/4,Less,LessEqual,Pi/2})");
    check("ArcCot(IntervalData({-1,Less,Less,0}))", //
        "IntervalData({-Pi/2,Less,Less,-Pi/4})");
    check("ArcCot(IntervalData({-1,LessEqual,LessEqual,0}))", //
        "IntervalData({-Pi/2,Less,LessEqual,-Pi/4},{Pi/2,LessEqual,LessEqual,Pi/2})");
  }

  @Test
  public void testCoshSechBounds() {
    check("Cosh(IntervalData({-1,Less,LessEqual,3}))", //
        "IntervalData({1,LessEqual,LessEqual,Cosh(3)})");
    check("Cosh(IntervalData({-3,LessEqual,Less,0}))", //
        "IntervalData({1,Less,LessEqual,Cosh(3)})");
    check("Cosh(IntervalData({-2,Less,LessEqual,2}))", //
        "IntervalData({1,LessEqual,LessEqual,Cosh(2)})");
    check("Sech(IntervalData({-3,LessEqual,Less,1}))", //
        "IntervalData({Sech(3),LessEqual,LessEqual,1})");
    check("Sech(IntervalData({-3,LessEqual,Less,0}))", //
        "IntervalData({Sech(3),LessEqual,Less,1})");
    check("Sech(IntervalData({0,LessEqual,Less,2}))", //
        "IntervalData({Sech(2),Less,LessEqual,1})");
    check("Sech(IntervalData({-Infinity,Less,Less,Infinity}))", //
        "IntervalData({0,Less,LessEqual,1})");
    check("Assuming(Element(a|b,Reals),Cosh(IntervalData({a,LessEqual,LessEqual,b})))", //
        "Cosh(IntervalData({a,LessEqual,LessEqual,b}))");
    check("Assuming(Element(a|b,Reals),Sech(IntervalData({a,LessEqual,LessEqual,b})))", //
        "Sech(IntervalData({a,LessEqual,LessEqual,b}))");
    check("Assuming(Element(a|b,Reals),Cosh(Interval({a,b})))", //
        "Cosh(Interval({a,b}))");
  }

  @Test
  public void testSinCosFullPeriod() {
    check("Cos(IntervalData({0,LessEqual,LessEqual,2*Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Cos(IntervalData({0,Less,Less,2*Pi}))", //
        "IntervalData({-1,LessEqual,Less,1})");
    check("Cos(IntervalData({0,Less,LessEqual,2*Pi}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Sin(IntervalData({Pi/2,Less,Less,5/2*Pi}))", //
        "IntervalData({-1,LessEqual,Less,1})");
    check("Cos(IntervalData({0,Less,Less,4}))", //
        "IntervalData({-1,LessEqual,Less,1})");
    check("Cos(IntervalData({0,LessEqual,Less,4}))", //
        "IntervalData({-1,LessEqual,LessEqual,1})");
    check("Cos(IntervalData({Pi,Less,Less,3*Pi}))", //
        "IntervalData({-1,Less,LessEqual,1})");
    check("Sin(IntervalData({0,Less,LessEqual,Pi}))", //
        "IntervalData({0,LessEqual,LessEqual,1})");
    check("Sin(IntervalData({0,Less,Less,Pi}))", //
        "IntervalData({0,Less,LessEqual,1})");
  }

  @Test
  public void testRoundingAtOpenBounds() {
    check("Floor(IntervalData({2.0,LessEqual,Less,4.0}))", //
        "IntervalData({2,LessEqual,LessEqual,3})");
    check("Ceiling(IntervalData({2.0,Less,LessEqual,4.0}))", //
        "IntervalData({3,LessEqual,LessEqual,4})");
    check("Round(IntervalData({1/2,Less,Less,3/2}))", //
        "IntervalData({1,LessEqual,LessEqual,1})");
    check("Round(IntervalData({5/2,Less,LessEqual,4}))", //
        "IntervalData({3,LessEqual,LessEqual,4})");
    check("Round(IntervalData({1/2,LessEqual,LessEqual,3/2}))", //
        "IntervalData({0,LessEqual,LessEqual,2})");
  }

  /** A closed end closes the gap between two open ones. */
  @Test
  public void testUnionClosedEndFirst() {
    check("IntervalUnion(IntervalData({-Infinity,Less,Less,0}),IntervalData({0,Less,Less,Infinity}),IntervalData({0,LessEqual,Less,Infinity}))", //
        "IntervalData({-Infinity,Less,Less,Infinity})");
  }
}
