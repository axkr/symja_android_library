package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map.Entry;
import org.hipparchus.linear.FieldMatrix;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr.SparseExprMatrix;
import org.matheclipse.core.expression.data.SparseArrayExpr.SparseExprVector;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.parser.trie.Trie;
import org.matheclipse.parser.trie.TrieBuilder;
import org.matheclipse.parser.trie.TrieMatch;
import org.matheclipse.parser.trie.TrieSequencerIntArray;
import org.junit.jupiter.api.Tag;

/** Tests for SparseArray functions */
public class SparseArrayTest extends ExprEvaluatorTestCase {

  @Test
  public void testArrayRules() {
    check("a = {{{0,0},{1,1}},{{0,1},{0,1}}}", //
        "{{{0,0},{1,1}},{{0,1},{0,1}}}");
    check("ArrayRules(a)", //
        "{{1,2,1}->1,{1,2,2}->1,{2,1,2}->1,{2,2,2}->1,{_,_,_}->0}");

    check("s1=SparseArray({{1, 1} -> 1, {2, 2} -> 2, {4, 3} -> 3, {1, 4} -> 4, {3, 5} -> 2} )", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("ar=ArrayRules(s1, 2)", //
        "{{1,1}->1,{1,2}->0,{1,3}->0,{1,4}->4,{1,5}->0,{2,1}->0,{2,3}->0,{2,4}->0,{2,5}->\n"
            + "0,{3,1}->0,{3,2}->0,{3,3}->0,{3,4}->0,{4,1}->0,{4,2}->0,{4,3}->3,{4,4}->0,{4,5}->\n"
            + "0,{_,_}->2}");
    check("ar=ArrayRules(s1)", //
        "{{1,1}->1,{1,4}->4,{2,2}->2,{3,5}->2,{4,3}->3,{_,_}->0}");
    check("ar=ArrayRules(s1,0)", //
        "{{1,1}->1,{1,4}->4,{2,2}->2,{3,5}->2,{4,3}->3,{_,_}->0}");
    check("s2=SparseArray(ar)", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("s1===s2", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAssociateTo() {
    check("data=<||>;\n" + "Do(\n" + //
        "   c = RandomInteger({1, 10});\n" + //
        "   PossibleColumns = RandomSample(Range(i + 1, 100), Min(100 - i - 1, 30));\n" + //
        "   Do(\n" + //
        "      AssociateTo(data, {PossibleColumns[[j]],i} -> c/RandomInteger({1, 10}));\n" + //
        "      AssociateTo(data, {i,PossibleColumns[[j]]} -> c/RandomInteger({1, 10}));\n" + //
        "      ,\n" + //
        "   {j, 1, Length(PossibleColumns)}\n" + //
        "   ),\n" + //
        "{i, 1, 99}\n" + //
        ");SparseArray(Normal(data));", //
        // SparseArray(Number of elements: 5010 Dimensions: {100,100} Default value: 0)
        "");
  }

  @Test
  public void testCoefficientArrays() {
    // message: CoefficientArrays: Sin(x)^3 is not a polynomial.
    check("CoefficientArrays(Sin(x)^3, {x,y}) // Normal", //
        "CoefficientArrays(Sin(x)^3,{x,y})");
    check("CoefficientArrays(Sin(z)^3, {x,y}) // Normal", //
        "{Sin(z)^3}");
    check("CoefficientArrays((x+y+Sin(z))^3, {x,y}) // Normal", //
        "{Sin(z)^3,{3*Sin(z)^2,3*Sin(z)^2},{{3*Sin(z),6*Sin(z)},{0,3*Sin(z)}},{{{1,3},{0,\n" //
            + "3}},{{0,0},{0,1}}}}");
    check("CoefficientArrays(1+x^3, x) // Normal", //
        "{1,{0},{{0}},{{{1}}}}");
    check("CoefficientArrays(1+x*y+x^3,{x,y}) // Normal", //
        "{1,{0,0},{{0,1},{0,0}},{{{1,0},{0,0}},{{0,0},{0,0}}}}");
    check("CoefficientArrays({1+x^2,x*y},{x,y}) // Normal", //
        "{{1,0},{{0,0},{0,0}},{{{1,0},{0,0}},{{0,1},{0,0}}}}");
    check("CoefficientArrays({a + x - y - z == 0, b + x + 2 y + z == 0}, {x, y, z})//Normal", //
        "{{a,b},{{1,-1,-1},{1,2,1}}}"); //
    check("CoefficientArrays(2*x + 3*y^2 + 4*z + 5, {x, y, z}) // Normal", //
        "{5,{2,0,4},{{0,0,0},{0,3,0},{0,0,0}}}"); //
    check("CoefficientArrays(2*x + 3*y + 4*z + 5, {x, y, z}) // Normal", //
        "{5,{2,3,4}}");
  }

  @Test
  public void testDiagonalMatrix() {
    check("DiagonalMatrix(SparseArray(Range(3))) // MatrixForm", //
        "{{1,0,0},\n" //
            + " {0,2,0},\n" //
            + " {0,0,3}}");
    // the k-th diagonal enlarges the matrix by Abs(k) rows and columns
    check("DiagonalMatrix(SparseArray(Range(4)),1)// MatrixForm", //
        "{{0,1,0,0,0},\n" //
            + " {0,0,2,0,0},\n" //
            + " {0,0,0,3,0},\n" //
            + " {0,0,0,0,4},\n" //
            + " {0,0,0,0,0}}");
    check("DiagonalMatrix(SparseArray(Range(4)),-2)// MatrixForm", //
        "{{0,0,0,0,0,0},\n" //
            + " {0,0,0,0,0,0},\n" //
            + " {1,0,0,0,0,0},\n" //
            + " {0,2,0,0,0,0},\n" //
            + " {0,0,3,0,0,0},\n" //
            + " {0,0,0,4,0,0}}"); //
    check("DiagonalMatrix(SparseArray(Range(3))) // MatrixForm", //
        "{{1,0,0},\n" //
            + " {0,2,0},\n" //
            + " {0,0,3}}");
  }

  @Test
  public void testDot() {
    check("s=SparseArray({{a, b}, {c, d}}).SparseArray({{u, v}, {w, x}}) ", //
        "SparseArray(Number of elements: 4 Dimensions: {2,2} Default value: 0)");
    check("s // Normal", //
        "{{a*u+b*w,a*v+b*x},{c*u+d*w,c*v+d*x}}");

    check("{1,2,3.0}.SparseArray({4,5.0,6}) ", //
        "32.0");
    check("SparseArray({1,2,3.0}).{4,5.0,6} ", //
        "32.0");
    check("{{1, 2}, {3, 4}, {5, 6}}.SparseArray({{1},{1}}) ", //
        "{{3},\n" + " {7},\n" + " {11}}");
    // the product with a list is a list
    check("s=SparseArray({{1, 2}, {3, 4}, {5, 6}}).{{1},{1}}", //
        "{{3},\n" + " {7},\n" + " {11}}");
    check("s // Normal", //
        "{{3},\n" + " {7},\n" + " {11}}");
    check("s=SparseArray({{1, 2}, {3.0, 4}, {5, 6}}).SparseArray({1,1})", //
        "SparseArray(Number of elements: 3 Dimensions: {3} Default value: 0)");
    check("s // Normal", //
        "{3,7.0,11}");
    check("SparseArray({1,1,1}).SparseArray({{1, 2}, {3.0, 4}, {5, 6}}) // Normal", //
        "{9.0,12}");
    check("s=SparseArray({{1, 2}, {3, 4}, {5, 6}}).SparseArray({{1},{1}}) ", //
        "SparseArray(Number of elements: 3 Dimensions: {3,1} Default value: 0)");
    check("s // Normal", //
        "{{3},{7},{11}}");
  }

  @Test
  public void testFlatten() {
    check(
        "u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 4, 7}, {{1, 3}, {2, 1}, {2, 2}, {2, 3}, {1, 2}, {2, 2}, {2, 3}}}, {3, 1, 1, 5, 1, 1, 2}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    check("f=Flatten(u)", //
        "SparseArray(Number of elements: 7 Dimensions: {12} Default value: 0)");
    check("MatrixForm(u)", //
        "{{{0,0,3},{1,1,5}},\n" + //
            " {{0,1,0},{0,1,2}}}");
    check("ArrayRules(u)", //
        "{{1,1,3}->3,{1,2,1}->1,{1,2,2}->1,{1,2,3}->5,{2,1,2}->1,{2,2,2}->1,{2,2,3}->2,{_,_,_}->\n"
            + "0}");
    check("MatrixForm(f)", //
        "{0,0,3,1,1,5,0,1,0,0,1,2}");
  }

  @Test
  public void testFullForm() {
    check("t=SparseArray({{1}->1,{2}->2,{4}->3,{1}->4,{3}->2},Automatic,0)", //
        "SparseArray(Number of elements: 4 Dimensions: {4} Default value: 0)");
    check("FullForm(t)", //
        "SparseArray(Automatic, List(4), 0, List(1, List(List(0, 4), List(List(1), List(2), List(3), List(4))), List(1, 2, 2, 3)))");
    check("MatrixForm(t)", //
        "{1,2,2,3}");

    check(
        "u=SparseArray(Automatic, List(4), 0, List(1, List(List(0, 4), List(List(1), List(2), List(4), List(3))), List(1, 2, 3, 2)))", //
        "SparseArray(Number of elements: 4 Dimensions: {4} Default value: 0)");
    // Symja FullForm returns non-zero vector elements in order:
    check("FullForm(u)", //
        "SparseArray(Automatic, List(4), 0, List(1, List(List(0, 4), List(List(1), List(2), List(3), List(4))), List(1, 2, 2, 3)))");

    check(
        "u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 4, 7}, {{1, 3}, {2, 1}, {2, 2}, {2, 3}, {1, 2}, {2, 2}, {2, 3}}}, {3, 1, 1, 5, 1, 1, 2}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    // {{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}}
    check("FullForm(u)", //
        "SparseArray(Automatic, List(2, 2, 3), 0, List(1, List(List(0, 4, 7), List(List(1, 3), List(2, 1), List(2, 2), List(2, 3), List(1, 2), List(2, 2), List(2, 3))), List(3, 1, 1, 5, 1, 1, 2)))");
  }

  @Test
  public void testIdentityMatrix() {
    check("IdentityMatrix(4,SparseArray)", //
        "SparseArray(Number of elements: 4 Dimensions: {4,4} Default value: 0)");
    check("IdentityMatrix(3,SparseArray) // MatrixForm", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");
  }

  @Test
  public void testNormal() {
    check("s=SparseArray({11 -> a, 17 -> b})", //
        "SparseArray(Number of elements: 2 Dimensions: {17} Default value: 0)");
    check("Normal(s)", //
        "{0,0,0,0,0,0,0,0,0,0,a,0,0,0,0,0,b}");
  }

  @Test
  public void testNormMatrix() {
    check("s = SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4}, Automatic, 0)", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)");
    check("s = SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4})", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)");
    check("t=Norm(s)", //
        "Sqrt(13+4*Sqrt(10))");
    check("Sqrt(13+4*Sqrt(10)) // N", //
        "5.0645");
    check("f=Norm(s,\"Frobenius\")", //
        "Sqrt(30)");
    check("Sqrt(30) // N", //
        "5.47723");
    check("Norm[Flatten[s]] // N", //
        "5.47723");
    check("Normal(s)", //
        "{{1,0,4},{0,2,0},{0,0,3}}");
  }

  @Test
  public void testNormVector() {
    check("v = {1, 0, 1, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1}", //
        "{1,0,1,0,0,1,0,0,0,1,0,0,0,0,1}");
    check("s = SparseArray(v)", //
        "SparseArray(Number of elements: 5 Dimensions: {15} Default value: 0)");
    check("t=Norm(s)", //
        "Sqrt(5)");
  }

  @Test
  public void testPart() {
    check("s=SparseArray({{1,1}->1,{2,2}->2,{4,3}->3,{1,4}->4,{3,5}->2},Automatic,0)", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("t=s[[1 ;; 3, 1 ;; 3]]", //
        "SparseArray(Number of elements: 2 Dimensions: {3,3} Default value: 0)");
    check("t // MatrixForm", //
        "{{1,0,0},\n" + //
            " {0,2,0},\n" + //
            " {0,0,0}}");

    check("t=Part[s,1,All]", //
        "SparseArray(Number of elements: 2 Dimensions: {5} Default value: 0)");
    check("t // MatrixForm", //
        "{1,0,0,4,0}");
  }

  /**
   * The leading positions of a part specification are used as a prefix of the internal trie, so
   * rows with one entry, without entries and with several entries have to be extracted correctly.
   */
  @Test
  public void testPartRowExtraction() {
    check("s=SparseArray({{1,2}->5, {1,5}->10, {2,1}->20, {2,7}->7, {3,2}->30, {5,5}->50}, {5,7})", //
        "SparseArray(Number of elements: 6 Dimensions: {5,7} Default value: 0)");
    // a row with two entries
    check("s[[1]] // Normal", //
        "{0,5,0,0,10,0,0}");
    // a row which is stored in a single trie node
    check("s[[3]] // Normal", //
        "{0,30,0,0,0,0,0}");
    // a row without any entry
    check("s[[4]] // Normal", //
        "{0,0,0,0,0,0,0}");
    check("s[[5]] // Normal", //
        "{0,0,0,0,50,0,0}");
    // single elements
    check("s[[3,2]]", //
        "30");
    check("s[[3,1]]", //
        "0");
    check("s[[4,4]]", //
        "0");
    // columns and the complete array
    check("s[[All,2]] // Normal", //
        "{5,0,30,0,0}");
    check("s[[All,5]] // Normal", //
        "{10,0,0,0,50}");
    check("s[[All,All]] // Normal", //
        "{{0,5,0,0,10,0,0},{20,0,0,0,0,0,7},{0,30,0,0,0,0,0},{0,0,0,0,0,0,0},{0,0,0,0,50,\n"
            + "0,0}}");
    check("s[[3,All]] // Normal", //
        "{0,30,0,0,0,0,0}");

    // three dimensions
    check("t=SparseArray({{1,1,1}->1, {1,2,3}->2, {2,1,1}->3, {3,2,2}->9}, {3,3,3})", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3,3} Default value: 0)");
    check("t[[1]] // Normal", //
        "{{1,0,0},{0,0,2},{0,0,0}}");
    check("t[[3]] // Normal", //
        "{{0,0,0},{0,9,0},{0,0,0}}");
    check("t[[1,2]] // Normal", //
        "{0,0,2}");
    check("t[[1,2,3]]", //
        "2");
    check("t[[All,2,2]] // Normal", //
        "{0,0,9}");
    check("t[[2,All,All]] // Normal", //
        "{{3,0,0},{0,0,0},{0,0,0}}");
    // a concrete position which isn't stored anywhere must not select another entry
    check("t[[3,1]] // Normal", //
        "{0,0,0}");
    check("t[[1,3]] // Normal", //
        "{0,0,0}");
  }

  /**
   * <code>Total</code> with a head other than <code>Plus</code> builds the dense array from the
   * ordered entries and the default value.
   */
  @Test
  public void testTotalWithHead() {
    check("s=SparseArray({{1,2}->5, {2,1}->20, {2,3}->7}, {2,3})", //
        "SparseArray(Number of elements: 3 Dimensions: {2,3} Default value: 0)");
    check("Total(s)", //
        "{20,5,7}");
    check("Total(s,2)", //
        "32");
    check("Total(Normal(s),2)", //
        "32");

    // a non zero default value has to fill the gaps
    check("d=SparseArray({{1,2}->5, {2,3}->7}, {2,3}, 1)", //
        "SparseArray(Number of elements: 2 Dimensions: {2,3} Default value: 1)");
    check("Normal(d)", //
        "{{1,5,1},{1,1,7}}");
    check("Total(d)", //
        "{2,6,8}");
    check("Total(d,2)", //
        "16");
    check("Total(d,2) == Total(Normal(d),2)", //
        "True");

    // the last entry isn't the last element of the array
    check("e=SparseArray({{1,1}->2}, {2,2})", //
        "SparseArray(Number of elements: 1 Dimensions: {2,2} Default value: 0)");
    check("Total(e,2)", //
        "2");
    check("Total(SparseArray({{2,2}->2}, {2,2}), 2)", //
        "2");
  }

  /**
   * {@link ISparseArray#total(IExpr)} with a head other than {@link S#Plus} appends all elements in
   * row major order. No built-in function calls it with such a head at the moment, so it is tested
   * through the API.
   */
  @Test
  public void testTotalNonPlusHeadAPI() {
    // {{0,5,0},{20,0,7}}
    ISparseArray s = (ISparseArray) EvalEngine.get()
        .evaluate("SparseArray({{1,2}->5, {2,1}->20, {2,3}->7}, {2,3})");
    assertEquals("{0,5,0,20,0,7}", s.total(S.List).toString());

    // gaps, leading and trailing elements are filled with a non zero default value
    ISparseArray d =
        (ISparseArray) EvalEngine.get().evaluate("SparseArray({{1,2}->5, {2,3}->7}, {2,3}, 1)");
    assertEquals("{1,5,1,1,1,7}", d.total(S.List).toString());

    ISparseArray first =
        (ISparseArray) EvalEngine.get().evaluate("SparseArray({{1,1}->2}, {2,2}, 1)");
    assertEquals("{2,1,1,1}", first.total(S.List).toString());

    ISparseArray last =
        (ISparseArray) EvalEngine.get().evaluate("SparseArray({{2,2}->2}, {2,2}, 1)");
    assertEquals("{1,1,1,2}", last.total(S.List).toString());

    // an array without any entry - the rule is dropped, because it is the default value - is
    // completely filled with the default value
    ISparseArray empty =
        (ISparseArray) EvalEngine.get().evaluate("SparseArray({{1,1}->1}, {2,2}, 1)");
    assertEquals("{1,1,1,1}", empty.total(S.List).toString());

    // three dimensions
    ISparseArray t =
        (ISparseArray) EvalEngine.get().evaluate("SparseArray({{1,2,2}->5, {2,1,1}->6}, {2,2,2})");
    assertEquals("{0,0,0,5,6,0,0,0}", t.total(S.List).toString());
  }

  @Test
  public void testPlus() {
    check("SparseArray({11,1,19,2})+SparseArray({5,7,1,23}) // MatrixForm", //
        "{16,8,20,25}");
  }

  @Test
  public void testTimes() {
    check("s=SparseArray({{1,1}->1,{2,2}->2,{4,3}->3,{1,4}->4,{3,5}->2},Automatic,0)", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("r=2*s", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("r // MatrixForm", //
        "{{2,0,0,8,0},\n" + //
            " {0,4,0,0,0},\n" + //
            " {0,0,0,0,4},\n" + //
            " {0,0,6,0,0}}");
  }

  @Test
  public void testTranspose() {
    check("s = SparseArray({{1, 1} -> 1, {2, 3} -> 4, {3, 1} -> -1})", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("t=Transpose(s)", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("t // Normal", //
        "{{1,0,-1},{0,0,0},{0,4,0}}");
    check("ArrayRules(t)", //
        "{{1,1}->1,{1,3}->-1,{3,2}->4,{_,_}->0}");
  }

  @Test
  public void testTotal() {
    check("s=SparseArray({{1,1}->1,{2,2}->2,{4,3}->3,{1,4}->4,{3,5}->2},Automatic,0)", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("s // MatrixForm", //
        "{{1,0,0,4,0},\n" + //
            " {0,2,0,0,0},\n" + //
            " {0,0,0,0,2},\n" + //
            " {0,0,3,0,0}}");
    check("Total(s,2)", //
        "12");
    check("Total(s,17)", //
        "12");

    check("t=SparseArray({{1}->1,{2}->2,{4}->3,{1}->4,{3}->2},Automatic,0)", //
        "SparseArray(Number of elements: 4 Dimensions: {4} Default value: 0)");
    check("Total(t,1)", //
        "8");
    check("Total(t,3)", //
        "8");

    check("s = SparseArray({{i_, i_} -> -2, {i_, j_} /; Abs(i - j) == 1 -> 1}, {10, 10})", //
        "SparseArray(Number of elements: 28 Dimensions: {10,10} Default value: 0)");
    check("Total(s)", //
        "{-1,0,0,0,0,0,0,0,0,-1}");
  }

  @Test
  public void testVector01() {
    check("s=SparseArray(Automatic, {4}, 0, {1, {{0, 2}, {{1}, {3}}}, {1, 1}})", //
        "SparseArray(Number of elements: 2 Dimensions: {4} Default value: 0)");
    check("s // Normal", //
        "{1,0,1,0}");
  }

  @Test
  public void testSparseArray001() {
    check(
        "s=SparseArray[Automatic, {5}, 0, {1, {{0, 5}, {{1}, {2}, {3}, {4}, {5}}},  {1, 2, 3, 4, 5}}]", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("ArrayRules(s)", //
        "{{1}->1,{2}->2,{3}->3,{4}->4,{5}->5,{_}->0}");
    check("s = SparseArray({i_} -> i, {5})", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("ArrayRules(s)", //
        "{{1}->1,{2}->2,{3}->3,{4}->4,{5}->5,{_}->0}");

    check(
        "s = SparseArray(Automatic, {5}, 0, {1, {{0, 5}, {{1}, {2}, {3}, {4}, {5}}},  {1, 2, 3, 4, 5}})", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");

    check("u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 0, 2}, {{2, 2}, {2, 3}}}, {1, 2}})", //
        "SparseArray(Number of elements: 2 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(u)", //
        "{{2,2,2}->1,{2,2,3}->2,{_,_,_}->0}");

    check(
        "u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 4, 7}, {{1, 3}, {2, 1}, {2, 2}, {2, 3}, {1, 2}, {2, 2}, {2, 3}}}, {3, 1, 1, 5, 1, 1, 2}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(u)", //
        "{{1,1,3}->3,{1,2,1}->1,{1,2,2}->1,{1,2,3}->5,{2,1,2}->1,{2,2,2}->1,{2,2,3}->2,{_,_,_}->\n"
            + //
            "0}");
    check("MatrixForm(u)", //
        "{{{0,0,3},{1,1,5}},\n" + //
            " {{0,1,0},{0,1,2}}}");

    check("s = SparseArray({{i_, i_} -> -2, {i_, j_} /; Abs(i - j) == 1 -> 1}, {100, 100})", //
        "SparseArray(Number of elements: 298 Dimensions: {100,100} Default value: 0)");
    check("s = SparseArray({{i_, i_} -> -2, {i_, j_} /; Abs(i - j) == 1 -> 1}, {5, 5})", //
        "SparseArray(Number of elements: 13 Dimensions: {5,5} Default value: 0)");
    check("MatrixForm(s)", //
        "{{-2,1,0,0,0},\n" + " {1,-2,1,0,0},\n" + " {0,1,-2,1,0},\n" + " {0,0,1,-2,1},\n"
            + " {0,0,0,1,-2}}");

    check("SparseArray(Table({2^i, 3^i + i} -> 1, {i, 10}))", //
        "SparseArray(Number of elements: 10 Dimensions: {1024,59059} Default value: 0)");
    check("r=SparseArray({{1, 1} -> 1, {2, 2} -> 2, {4, 3} -> 3, {1, 4} -> 4, {3, 5} -> 2})", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("r[[1,All]]", //
        "SparseArray(Number of elements: 2 Dimensions: {5} Default value: 0)");
    check("r[[{1},All]]", //
        "SparseArray(Number of elements: 2 Dimensions: {1,5} Default value: 0)");
    check("Transpose(r[[{1},All]])", //
        "SparseArray(Number of elements: 2 Dimensions: {5,1} Default value: 0)");
    check("SparseArray({{1,1,1,1,1}}).Transpose(r[[{1},All]]) ", //
        "SparseArray(Number of elements: 1 Dimensions: {1,1} Default value: 0)");
    check("r=SparseArray({{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(r)", //
        "{{1,1,3}->3,{1,2,1}->1,{1,2,2}->1,{1,2,3}->5,{2,1,2}->1,{2,2,2}->1,{2,2,3}->2,{_,_,_}->\n"
            + "0}");
    check("r[[2,All]] // Normal", //
        "{{0,1,0},{0,1,2}}");
    // index 3 does not exist
    check("r[[All,3]] // Normal", //
        "{{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}}[[All,3]]");
    check("r[[All,1]] // Normal", //
        "{{0,0,3},{0,1,0}}");
    check("r[[All,All]] // Normal", //
        "{{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}}");
    check("r[[1,All,3]] // Normal", //
        "{3,5}");
    check("s=SparseArray({{1, 1} -> 1, {2, 2} -> 2, {4, 3} -> 3, {1, 4} -> 4, {3, 5} -> 2} )", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("s[[1,1]]  ", //
        "1");
    check("s[[1,1,2]]  ", //
        "(SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0))[[1,1,2]]");
    check("s[[All,1]] // Normal", //
        "{1,0,0,0}");
    check("s[[All,2]] // Normal", //
        "{0,2,0,0}");
    check("s[[2,All ]] // Normal", //
        "{0,2,0,0,0}");
    check("Normal(s)", //
        "{{1,0,0,4,0},{0,2,0,0,0},{0,0,0,0,2},{0,0,3,0,0}}");
    check("Normal(SparseArray({{1, 1} -> 1, {1, 1} -> 2}))", //
        "{{1}}");
    check("Normal(SparseArray({1 -> 2, 10 -> 7, 3 -> 2}))", //
        "{2,0,2,0,0,0,0,0,0,7}");
    check("s=SparseArray({3, 3} -> 1, 5)", //
        "SparseArray(Number of elements: 1 Dimensions: {5,5} Default value: 0)");
    check("Normal(s)", //
        "{{0,0,0,0,0},{0,0,0,0,0},{0,0,1,0,0},{0,0,0,0,0},{0,0,0,0,0}}");
    check("Normal(SparseArray(10 -> 1, 19))", //
        "{0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0}");
    check("s = SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4})", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)");
    check("Normal(s)", //
        "{{1,0,4},{0,2,0},{0,0,3}}");
  }

  @Test
  public void testSparseArray002() {
    check(
        "s=SparseArray(Automatic, {5}, 0, {1, {{0, 5}, {{1}, {2}, {3}, {4}, {5}}},  {1, 2, 3, 4, 5}})", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("s // Normal", //
        "{1,2,3,4,5}");
    check("t=SparseArray(s, {10}, 2)", //
        "SparseArray(Number of elements: 4 Dimensions: {10} Default value: 2)");
    check("t // Normal", //
        "{1,2,3,4,5,2,2,2,2,2}");
    check("SparseArray(s, Automatic, 2)", //
        "SparseArray(Number of elements: 4 Dimensions: {5} Default value: 2)");
    check("SparseArray(s)", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("SparseArray(s, Automatic, 0)", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("ArrayRules(s)", //
        "{{1}->1,{2}->2,{3}->3,{4}->4,{5}->5,{_}->0}");
    check("s = SparseArray({i_} -> i, {5})", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");
    check("ArrayRules(s)", //
        "{{1}->1,{2}->2,{3}->3,{4}->4,{5}->5,{_}->0}");

    check(
        "s = SparseArray(Automatic, {5}, 0, {1, {{0, 5}, {{1}, {2}, {3}, {4}, {5}}},  {1, 2, 3, 4, 5}})", //
        "SparseArray(Number of elements: 5 Dimensions: {5} Default value: 0)");

    check("u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 0, 2}, {{2, 2}, {2, 3}}}, {1, 2}})", //
        "SparseArray(Number of elements: 2 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(u)", //
        "{{2,2,2}->1,{2,2,3}->2,{_,_,_}->0}");

    check(
        "u=SparseArray(Automatic, {2, 2, 3}, 0, {1, {{0, 4, 7}, {{1, 3}, {2, 1}, {2, 2}, {2, 3}, {1, 2}, {2, 2}, {2, 3}}}, {3, 1, 1, 5, 1, 1, 2}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(u)", //
        "{{1,1,3}->3,{1,2,1}->1,{1,2,2}->1,{1,2,3}->5,{2,1,2}->1,{2,2,2}->1,{2,2,3}->2,{_,_,_}->\n"
            + //
            "0}");
    check("MatrixForm(u)", //
        "{{{0,0,3},{1,1,5}},\n" + //
            " {{0,1,0},{0,1,2}}}");

    check("s = SparseArray({{i_, i_} -> -2, {i_, j_} /; Abs(i - j) == 1 -> 1}, {100, 100})", //
        "SparseArray(Number of elements: 298 Dimensions: {100,100} Default value: 0)");
    check("s = SparseArray({{i_, i_} -> -2, {i_, j_} /; Abs(i - j) == 1 -> 1}, {5, 5})", //
        "SparseArray(Number of elements: 13 Dimensions: {5,5} Default value: 0)");
    check("MatrixForm(s)", //
        "{{-2,1,0,0,0},\n" + " {1,-2,1,0,0},\n" + " {0,1,-2,1,0},\n" + " {0,0,1,-2,1},\n"
            + " {0,0,0,1,-2}}");

    check("SparseArray(Table({2^i, 3^i + i} -> 1, {i, 10}))", //
        "SparseArray(Number of elements: 10 Dimensions: {1024,59059} Default value: 0)");
    check("r=SparseArray({{1, 1} -> 1, {2, 2} -> 2, {4, 3} -> 3, {1, 4} -> 4, {3, 5} -> 2})", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("r[[1,All]]", //
        "SparseArray(Number of elements: 2 Dimensions: {5} Default value: 0)");
    check("r[[{1},All]]", //
        "SparseArray(Number of elements: 2 Dimensions: {1,5} Default value: 0)");
    check("Transpose(r[[{1},All]])", //
        "SparseArray(Number of elements: 2 Dimensions: {5,1} Default value: 0)");
    check("SparseArray({{1,1,1,1,1}}).Transpose(r[[{1},All]]) ", //
        "SparseArray(Number of elements: 1 Dimensions: {1,1} Default value: 0)");
    check("r=SparseArray({{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}})", //
        "SparseArray(Number of elements: 7 Dimensions: {2,2,3} Default value: 0)");
    check("ArrayRules(r)", //
        "{{1,1,3}->3,{1,2,1}->1,{1,2,2}->1,{1,2,3}->5,{2,1,2}->1,{2,2,2}->1,{2,2,3}->2,{_,_,_}->\n"
            + "0}");
    check("r[[2,All]] // Normal", //
        "{{0,1,0},{0,1,2}}");
    // index 3 does not exist
    check("r[[All,3]] // Normal", //
        "{{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}}[[All,3]]");
    check("r[[All,1]] // Normal", //
        "{{0,0,3},{0,1,0}}");
    check("r[[All,All]] // Normal", //
        "{{{0,0,3},{1,1,5}},{{0,1,0},{0,1,2}}}");
    check("r[[1,All,3]] // Normal", //
        "{3,5}");
    check("s=SparseArray({{1, 1} -> 1, {2, 2} -> 2, {4, 3} -> 3, {1, 4} -> 4, {3, 5} -> 2} )", //
        "SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0)");
    check("s[[1,1]]  ", //
        "1");
    check("s[[1,1,2]]  ", //
        "(SparseArray(Number of elements: 5 Dimensions: {4,5} Default value: 0))[[1,1,2]]");
    check("s[[All,1]] // Normal", //
        "{1,0,0,0}");
    check("s[[All,2]] // Normal", //
        "{0,2,0,0}");
    check("s[[2,All ]] // Normal", //
        "{0,2,0,0,0}");
    check("Normal(s)", //
        "{{1,0,0,4,0},{0,2,0,0,0},{0,0,0,0,2},{0,0,3,0,0}}");
    check("Normal(SparseArray({{1, 1} -> 1, {1, 1} -> 2}))", //
        "{{1}}");
    check("Normal(SparseArray({1 -> 2, 10 -> 7, 3 -> 2}))", //
        "{2,0,2,0,0,0,0,0,0,7}");
    check("s=SparseArray({3, 3} -> 1, 5)", //
        "SparseArray(Number of elements: 1 Dimensions: {5,5} Default value: 0)");
    check("Normal(s)", //
        "{{0,0,0,0,0},{0,0,0,0,0},{0,0,1,0,0},{0,0,0,0,0},{0,0,0,0,0}}");
    check("Normal(SparseArray(10 -> 1, 19))", //
        "{0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0}");
    check("s = SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4})", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)");
    check("Normal(s)", //
        "{{1,0,4},{0,2,0},{0,0,3}}");
  }

  @Test
  public void testSparseArrayParts() {
    check("t=SparseArray(Table({2^i, 3^i + i} -> 1, {i, 3}))", //
        "SparseArray(Number of elements: 3 Dimensions: {8,30} Default value: 0)");
    check("Length(t)", //
        "8");
    check("Normal(t)", //
        "{{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,1,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,1}}");
    check("Most(t)", //
        "SparseArray(Number of elements: 2 Dimensions: {7,30} Default value: 0)");
    check("Most(t) // Normal", //
        "{{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,1,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0}}");
    check("Rest(t)", //
        "SparseArray(Number of elements: 3 Dimensions: {7,30} Default value: 0)");
    check("Rest(t) // Normal", //
        "{{0,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0,0,0,0,0,0,\n"
            + "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1}}");

    check("First(t)", //
        "SparseArray(Number of elements: 0 Dimensions: {30} Default value: 0)");
    check("First(t) // Normal", //
        "{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0}");
    check("Last(t)", //
        "SparseArray(Number of elements: 1 Dimensions: {30} Default value: 0)");
    check("Last(t) // Normal", //
        "{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1}");

  }

  @Test
  public void testSparseArrayQ() {
    check("s=SparseArray(SparseArray({1 -> a, 2 -> b}, {2}), {4}) ", //
        "SparseArray(Number of elements: 2 Dimensions: {4} Default value: 0)");
    check("SparseArrayQ(s)", //
        "True");
    check("s // Normal", //
        "{a,b,0,0}");
    check("s = SparseArray({{1, 1} -> 1, {2, 3} -> 4}, {5,5})", //
        "SparseArray(Number of elements: 2 Dimensions: {5,5} Default value: 0)");
    check("SparseArrayQ(s)", //
        "True");
    check("s // Normal", //
        "{{1,0,0,0,0},{0,0,4,0,0},{0,0,0,0,0},{0,0,0,0,0},{0,0,0,0,0}}");
    check("s = SparseArray({{1, 1} -> 1, {2, 3} -> 4, {3, 1} -> -1})", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("SparseArrayQ(s)", //
        "True");
    check("s // Normal", //
        "{{1,0,0},{0,0,4},{-1,0,0}}");
  }

  @Test
  public void testSparseArrayPattern() {
    check("SparseArray({{i_, j_} /; (i > j+1)-> (i+j ) }, {4, 4}) // MatrixForm", //
        "{{0,0,0,0},\n" //
            + " {0,0,0,0},\n" + " {4,0,0,0},\n" + " {5,6,0,0}}");

    check("SparseArray({{6, _} -> 11.5, {_, 6} -> 21.5, {i_, i_} -> i}, {10, 10}) // MatrixForm", //
        "{{1,0,0,0,0,21.5,0,0,0,0},\n" + " {0,2,0,0,0,21.5,0,0,0,0},\n"
            + " {0,0,3,0,0,21.5,0,0,0,0},\n" + " {0,0,0,4,0,21.5,0,0,0,0},\n"
            + " {0,0,0,0,5,21.5,0,0,0,0},\n"
            + " {11.5,11.5,11.5,11.5,11.5,11.5,11.5,11.5,11.5,11.5},\n"
            + " {0,0,0,0,0,21.5,7,0,0,0},\n" + " {0,0,0,0,0,21.5,0,8,0,0},\n"
            + " {0,0,0,0,0,21.5,0,0,9,0},\n" + " {0,0,0,0,0,21.5,0,0,0,10}}");

    check("s=SparseArray({{6, _} -> 11.5, {_, 6} -> 21.5, {i_, i_} -> i}, {50, 50})", //
        "SparseArray(Number of elements: 148 Dimensions: {50,50} Default value: 0)");
    check("Eigenvalues(s, 4)", //
        "{130.066,-92.43031,49.78784,48.74938}");
    check("Eigenvalues(s, -4)", //
        "{4.32993,3.29103,2.25761,1.21517}");
  }

  @Test
  public void testSparseArrayOfSparseArray01() {
    check("s=SparseArray({SparseArray({11,1,19,2}),SparseArray({11,1,19,2})})", //
        "SparseArray(Number of elements: 8 Dimensions: {2,4} Default value: 0)");
    check("s // Normal", //
        "{{11,1,19,2},{11,1,19,2}}");
  }

  /** The elements of a {@link SparseExprVector} as a dense string, including the default value. */
  private static String denseString(SparseExprVector vector) {
    StringBuilder buf = new StringBuilder("{");
    for (int i = 0; i < vector.getDimension(); i++) {
      buf.append(i > 0 ? "," : "").append(vector.getEntry(i));
    }
    return buf.append("}").toString();
  }

  private static String denseString(SparseExprMatrix matrix) {
    StringBuilder buf = new StringBuilder("{");
    for (int i = 0; i < matrix.getRowDimension(); i++) {
      buf.append(i > 0 ? "," : "").append("{");
      for (int j = 0; j < matrix.getColumnDimension(); j++) {
        buf.append(j > 0 ? "," : "").append(matrix.getEntry(i, j));
      }
      buf.append("}");
    }
    return buf.append("}").toString();
  }

  private static SparseExprVector sparseVector(String input) {
    ISparseArray array = (ISparseArray) EvalEngine.get().evaluate(input);
    return (SparseExprVector) array.toFieldVector(false);
  }

  /**
   * A binary operation of two sparse vectors has to combine the two default values, because the
   * positions where both vectors hold their default value aren't stored anywhere.
   */
  @Test
  public void testNonZeroDefaultValueVectorOperations() {
    SparseExprVector v1 = sparseVector("SparseArray({{2}->8}, {3}, 1)"); // {1,8,1}
    SparseExprVector v2 = sparseVector("SparseArray({{3}->9}, {3}, 2)"); // {2,2,9}
    assertEquals("{1,8,1}", denseString(v1));
    assertEquals("{2,2,9}", denseString(v2));

    assertEquals("{3,10,10}", denseString(v1.add(v2)));
    assertEquals("{-1,6,-8}", denseString(v1.subtract(v2)));
    assertEquals("{2,16,9}", denseString(v1.ebeMultiply(v2)));
    assertEquals("{1/2,4,1/9}", denseString(v1.ebeDivide(v2)));
    assertEquals("27", v1.dotProduct(v2).toString());
    assertEquals("{{2,2,9},{16,16,72},{2,2,9}}", denseString(v1.outerProduct(v2)));

    // one default value is zero
    SparseExprVector v3 = sparseVector("SparseArray({{2}->8}, {3}, 0)"); // {0,8,0}
    assertEquals("{2,10,9}", denseString(v3.add(v2)));
    assertEquals("{0,16,0}", denseString(v3.ebeMultiply(v2)));
    assertEquals("{{0,0,0},{16,16,72},{0,0,0}}", denseString(v3.outerProduct(v2)));
  }

  /** The zero default value keeps its sparse fast paths. */
  @Test
  public void testZeroDefaultValueVectorOperations() {
    SparseExprVector v1 = sparseVector("SparseArray({{2}->8}, {3}, 0)"); // {0,8,0}
    SparseExprVector v2 = sparseVector("SparseArray({{3}->9}, {3}, 0)"); // {0,0,9}

    assertEquals("{0,8,9}", denseString(v1.add(v2)));
    assertEquals("{0,8,-9}", denseString(v1.subtract(v2)));
    assertEquals("{0,0,0}", denseString(v1.ebeMultiply(v2)));
    assertEquals("0", v1.dotProduct(v2).toString());

    SparseExprMatrix outer = v1.outerProduct(v2);
    assertEquals("{{0,0,0},{0,0,72},{0,0,0}}", denseString(outer));
    // only the product of the two stored elements is stored
    assertEquals(1, outer.getSparseArray().toData().size());
  }

  @Test
  public void testSparseMatrixVectorMultiplicationAPI() {
    // Create 3x3 sparse matrix
    SparseExprMatrix matrix = new SparseExprMatrix(3, 3, F.C0);
    matrix.setEntry(0, 0, F.num(2));
    matrix.setEntry(1, 1, F.num(3));
    matrix.setEntry(2, 2, F.num(4));
    matrix.setEntry(0, 2, F.num(5)); // M(0, 2) = 5

    // Create 3x1 sparse vector
    SparseExprVector vector = new SparseExprVector(3, F.C0);
    vector.setEntry(0, F.a);
    vector.setEntry(1, F.b);
    vector.setEntry(2, F.c);

    // Native API operation
    SparseExprVector result = matrix.operate(vector);
    assertEquals(result.toString(), //
        "SparseArrayExpr$SparseExprVector{2.0*a+5.0*c,3.0*b,4.0*c}");
    assertEquals(F.Plus(F.Times(F.num(2), F.a), F.Times(F.num(5), F.c)), result.getEntry(0));
    assertEquals(F.Times(F.num(3), F.b), result.getEntry(1));
    assertEquals(F.Times(F.num(4), F.c), result.getEntry(2));
  }

  @Test
  public void testTrie() {
    final Trie<int[], Number> resultTrie =
        new TrieBuilder<int[], Number, ArrayList<Number>>(TrieSequencerIntArray.INSTANCE,
            TrieMatch.EXACT, () -> new ArrayList<Number>(), (Number) null, false)//
                .build();
    resultTrie.putIfAbsent(new int[] {4, 1}, 1);
    resultTrie.putIfAbsent(new int[] {3, 2}, 1);
    resultTrie.putIfAbsent(new int[] {1, 3}, 1);
    for (Entry<int[], Number> entry : resultTrie.entrySet()) {
      System.out.println("Entry-ID" + entry + " Key: " + Arrays.toString(entry.getKey())
          + " Value: " + entry.getValue());
    }
  }

  @Test
  public void testSparseMatrixMatrixMultiplicationAPI() {
    // Matrix A (2x3)
    SparseExprMatrix matrixA = new SparseExprMatrix(2, 3, F.C0);
    matrixA.setEntry(0, 0, F.num(1));
    matrixA.setEntry(0, 2, F.num(2));
    matrixA.setEntry(1, 1, F.num(3));

    // Matrix B (3x2)
    SparseExprMatrix matrixB = new SparseExprMatrix(3, 2, F.C0);
    matrixB.setEntry(0, 1, F.x);
    matrixB.setEntry(1, 0, F.y);
    matrixB.setEntry(2, 1, F.z);

    // Multiply A * B -> Result should be 2x2
    FieldMatrix<IExpr> result = matrixA.multiply(matrixB);
    assertEquals(result.toString(), //
        "SparseArrayExpr$SparseExprMatrix{{0,x+2.0*z},{3.0*y,0}}");
    assertEquals(2, result.getRowDimension());
    assertEquals(2, result.getColumnDimension());

    // Row 0
    assertEquals(F.C0, result.getEntry(0, 0));
    assertEquals(F.Plus(F.x, F.Times(F.num(2), F.z)), result.getEntry(0, 1));

    // Row 1
    assertEquals(F.Times(F.num(3), F.y), result.getEntry(1, 0));
    assertEquals(F.C0, result.getEntry(1, 1));
  }

  @Test
  public void testSparseDotProductEvaluation() {
    // Ensure that Symja's Dot operator correctly evaluates the nested sparse array mechanics
    // natively
    String matrixDef = "SparseArray({{1, 1} -> 2, {2, 2} -> 3, {1, 3} -> 5}, {3, 3})";
    String vectorDef = "SparseArray({1 -> a, 2 -> b, 3 -> c}, {3})";

    // Dot[Matrix, Vector]
    IExpr resultVec = evaluator.eval("Dot(" + matrixDef + ", " + vectorDef + ")");

    assertEquals(resultVec.toString(), //
        "SparseArray(Number of elements: 2 Dimensions: {3} Default value: 0)");
    // Output should be evaluated back out to a SparseArray / List
    IExpr expectedVec = evaluator.eval("{2*a + 5*c, 3*b, 0}");
    assertEquals(expectedVec.normal(false), resultVec.normal(false));

    // Dot[Matrix, Matrix]
    String matrixBDef = "SparseArray({{1, 2} -> x, {2, 1} -> y, {3, 2} -> z}, {3, 2})";
    IExpr resultMat = evaluator.eval("Dot(" + matrixDef + ", " + matrixBDef + ")");

    assertEquals(resultMat.toString(), //
        "SparseArray(Number of elements: 2 Dimensions: {3,2} Default value: 0)");
    IExpr expectedMat = evaluator.eval("{{0, 2*x + 5*z}, {3*y, 0}, {0, 0}}");
    assertEquals(expectedMat.normal(false), resultMat.normal(false));
  }

  @Test
  public void testSparseArrayBand() {
    // Basic scalar band on the main diagonal
    check("s = SparseArray(Band({1, 1}) -> 1, {3, 3})", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("s // Normal", //
        "{{1,0,0},{0,1,0},{0,0,1}}");

    // Repeating sequence band
    check("s = SparseArray(Band({1, 1}) -> {1, 2, 3}, {4, 4})", //
        "SparseArray(Number of elements: 3 Dimensions: {4,4} Default value: 0)");
    check("s // Normal", //
        "{{1,0,0,0},{0,2,0,0},{0,0,3,0},{0,0,0,0}}");

    // Band with a custom step size
    check("s = SparseArray(Band({1, 1}, Automatic, {1, 2}) -> 1, {3, 5})", //
        "SparseArray(Number of elements: 3 Dimensions: {3,5} Default value: 0)");
    check("s // Normal", //
        "{{1,0,0,0,0},{0,0,1,0,0},{0,0,0,0,1}}");

    // Band with an explicit end boundary
    check("s = SparseArray(Band({1, 1}, {2, 2}) -> 5, {4, 4})", //
        "SparseArray(Number of elements: 2 Dimensions: {4,4} Default value: 0)");
    check("s // Normal", //
        "{{5,0,0,0},{0,5,0,0},{0,0,0,0},{0,0,0,0}}");

    // Band starting with a positional offset
    check("s = SparseArray(Band({1, 2}) -> 7, {3, 4})", //
        "SparseArray(Number of elements: 3 Dimensions: {3,4} Default value: 0)");
    check("s // Normal", //
        "{{0,7,0,0},{0,0,7,0},{0,0,0,7}}");

    // 1-Dimensional band
    check("s = SparseArray(Band({2}) -> {x, y}, {5})", //
        "SparseArray(Number of elements: 2 Dimensions: {5} Default value: 0)");
    check("s // Normal", //
        "{0,x,y,0,0}");

    // Combining Band with explicit positional rules
    check("s = SparseArray({Band({1, 1}) -> 1, {1, 3} -> 8}, {3, 3})", //
        "SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)");
    check("s // Normal", //
        "{{1,0,8},{0,1,0},{0,0,1}}");

    // Without explicit dimensions (Automatic extraction)
    check("s = SparseArray(Band({1, 1}, {3, 3}) -> x)", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("s // Normal", //
        "{{x,0,0},{0,x,0},{0,0,x}}");

    check("s=SparseArray({Band({1, 1}) -> x, Band({2, 1}) -> y}, {5,5})", //
        "SparseArray(Number of elements: 9 Dimensions: {5,5} Default value: 0)");
    check("s // Normal", //
        "{{x,0,0,0,0},{y,x,0,0,0},{0,y,x,0,0},{0,0,y,x,0},{0,0,0,y,x}}");
  }

  @Test
  public void testSparseArrayBandWMA() {
    // dimensions inferred from the band's value list
    check("SparseArray(Band({1, 1}) -> {1, 2, 3}) // Normal", //
        "{{1,0,0},{0,2,0},{0,0,3}}");
    // a scalar band without dimensions covers the start position only
    check("SparseArray(Band({1, 1}) -> x) // Normal", //
        "{{x}}");
    // an explicit end repeats a shorter value list
    check("SparseArray(Band({1, 1}, {4, 4}) -> {a, b}, {4, 4}) // Normal", //
        "{{a,0,0,0},{0,b,0,0},{0,0,a,0},{0,0,0,b}}");
    // earlier rules take precedence over a later band
    check("SparseArray({{1, 1} -> 5, Band({1, 1}) -> 1}, {3, 3}) // Normal", //
        "{{5,0,0},{0,1,0},{0,0,1}}");
    // negative end counts from the last position
    check("SparseArray(Band({1, 1}, {-2, -2}) -> x, {4, 4}) // Normal", //
        "{{x,0,0,0},{0,x,0,0},{0,0,x,0},{0,0,0,0}}");
    // a matrix value is one block, placed once
    check("SparseArray(Band({1, 1}) -> {{1, 2}, {3, 4}}, {4, 4}) // Normal", //
        "{{1,2,0,0},{3,4,0,0},{0,0,0,0},{0,0,0,0}}");
    check("SparseArray(Band({1, 1}) -> {{1, 2}, {3, 4}}, {5, 5}) // Normal", //
        "{{1,2,0,0,0},{3,4,0,0,0},{0,0,0,0,0},{0,0,0,0,0},{0,0,0,0,0}}");
    // a list of matrices builds a block diagonal matrix
    check("SparseArray(Band({1, 1}) -> {{{1, 2}, {3, 4}}, {{5, 6}, {7, 8}}}) // Normal", //
        "{{1,2,0,0},{3,4,0,0},{0,0,5,6},{0,0,7,8}}");
    check("SparseArray(Band({1, 1}) -> {{{a}}, {{1, 2}, {3, 4}}}) // Normal", //
        "{{a,0,0},{0,1,2},{0,3,4}}");
    // a block is clipped at the given dimensions
    check("SparseArray(Band({2, 2}) -> {{1, 2}, {3, 4}}, {2, 3}) // Normal", //
        "{{0,0,0},{0,1,2}}");
  }

  /** <code>s("name")</code> gives the properties of a sparse array. */
  @Test
  public void testSparseArrayProperties() {
    call("s = SparseArray({{1, 2} -> 3, {3, 1} -> -4, {2, 2} -> 6}, {3, 3})");
    check("s(\"ExplicitPositions\")", //
        "{{1,2},{2,2},{3,1}}");
    check("s(\"ExplicitValues\")", //
        "{3,6,-4}");
    check("{s(\"ImplicitValue\"), s(\"ExplicitLength\"), s(\"Density\")}", //
        "{0,3,0.333333}");
    check("{s(\"RowPointers\"), s(\"ColumnIndices\"), s(\"AdjacencyLists\")}", //
        "{{0,1,2,3},{{2},{2},{1}},{{2},{2},{1}}}");
    check("s(\"BandWidth\")", //
        "{2,1}");
    check("s(\"Properties\")", //
        "{AdjacencyLists,BandWidth,ColumnIndices,Density,ExplicitLength,ExplicitPositions,ExplicitValues,ImplicitValue,RowPointers}");
    check("{s(\"NonzeroPositions\"), s(\"NonzeroValues\"), s(\"Background\")}", //
        "{{{1,2},{2,2},{3,1}},{3,6,-4},0}");
    check("v = SparseArray({2 -> 5, 4 -> -1}, {5}); {v(\"RowPointers\"), v(\"AdjacencyLists\")}", //
        "{{0,2},{2,4}}");
    // an empty last row and a symbolic background
    check("t = SparseArray({{1, 1} -> a}, {3, 2}, b); {t(\"RowPointers\"), t(\"ImplicitValue\")}", //
        "{{0,1,1,1},b}");
    check("s(\"Foo\")", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)[Foo]");
  }

  /** Built-in functions which answer for a sparse array as for its nested lists. */
  @Test
  public void testSparseArrayArgument() {
    call("s = SparseArray({{1, 2} -> 3, {3, 1} -> -4, {2, 2} -> 6}, {3, 3})");
    call("v = SparseArray({2 -> 5, 4 -> -1}, {5})");
    check("{Max(s), Min(s), MinMax(s), MinMax(v)}", //
        "{6,-4,{-4,6},{-1,5}}");
    // no element is the background
    check("MinMax(SparseArray({1 -> 2, 2 -> 3}, {2}))", //
        "{2,3}");
    check("Max(SparseArray({{1, 1} -> 2}, {2, 2}, x))", //
        "Max(2,x)");
    // Apply takes the rows of a matrix
    check("Apply(Plus, s) // Normal", //
        "{-4,9,0}");
    check("Head(Apply(Plus, s))", //
        "SparseArray");
    check("Apply(f, v)", //
        "f(0,5,0,-1,0)");
    check("Apply(Plus, s, {1})", //
        "{3,6,-4}");
    check("{Head(Reverse(v)), Normal(Reverse(v)), Normal(Reverse(s))}", //
        "{SparseArray,{0,-1,0,5,0},{{-4,0,0},{0,6,0},{0,3,0}}}");
    check("Accumulate(v)", //
        "{0,5,5,4,4}");
    check("{Head(RotateLeft(v)), Normal(RotateLeft(v)), Normal(RotateRight(v, 2))}", //
        "{SparseArray,{5,0,-1,0,0},{-1,0,0,5,0}}");
    check("{Head(PadRight(v, 7)), Normal(PadRight(v, 7)), Normal(PadLeft(v, 6))}", //
        "{SparseArray,{0,5,0,-1,0,0,0},{0,0,5,0,-1,0}}");
    check("{Head(Partition(v, 2)), Normal(Partition(v, 2))}", //
        "{SparseArray,{{0,5},{0,-1}}}");
    check("k = KroneckerProduct(SparseArray({{1, 1} -> 1, {2, 2} -> 1}, {2, 2}), {{1, 2}}); "
        + "{Head(k), Normal(k)}", //
        "{SparseArray,{{1,2,0,0},{0,0,1,2}}}");
    // a sparse factor in any position keeps the product sparse
    check("Head(KroneckerProduct({{1, 2}}, s))", //
        "SparseArray");
  }

  @Test
  public void testSparseArrayListArguments() {
    call("m = SparseArray({{1, 3} -> 7, {2, 1} -> -2}, {2, 3})");
    call("w = SparseArray({3 -> 6}, {4})");
    // the element list of a sparse vector grows or shrinks like a list and stays sparse
    check("{Head(Append(w, 9)), Normal(Append(w, 9)), Normal(Prepend(w, 9))}", //
        "{SparseArray,{0,0,6,0,9},{9,0,0,6,0}}");
    check("Normal(Append(m, {1, 1, 1}))", //
        "{{0,0,7},{-2,0,0},{1,1,1}}");
    check("u = w; AppendTo(u, -1); {Head(u), Normal(u)}", //
        "{SparseArray,{0,0,6,0,-1}}");
    check("u = w; PrependTo(u, -1); {Head(u), Normal(u)}", //
        "{SparseArray,{-1,0,0,6,0}}");
    // the elements of a sparse vector are tested
    check("{AnyTrue(w, # > 5 &), AllTrue(w, # >= 0 &), NoneTrue(w, # < 0 &)}", //
        "{True,True,True}");
    check("AnyTrue(w, # > 6 &)", //
        "False");
    check("Thread(g(w, {p, q, r, t}))", //
        "{g(0,p),g(0,q),g(6,r),g(0,t)}");
    // a dense array of the same dimensions joins the sparse array
    check("{Head(m * {{1, 2, 3}, {4, 5, 6}}), Normal(m * {{1, 2, 3}, {4, 5, 6}})}", //
        "{SparseArray,{{0,0,21},{-8,0,0}}}");
    check("{Head(w + {1, 2, 3, 4}), Normal(w + {1, 2, 3, 4})}", //
        "{SparseArray,{1,2,9,4}}");
    // a list of lower rank is combined with the rows: a dense result
    check("m + {100, 200}", //
        "{{100,100,107},{198,200,200}}");
    check("{100, 200} * m", //
        "{{0,0,700},{-400,0,0}}");
    // Clip keeps the array sparse and clips the background too
    check("{Head(Clip(w - 2, {-1, 3})), Normal(Clip(w - 2, {-1, 3}))}", //
        "{SparseArray,{-1,-1,3,-1}}");
    // an iterator runs over the elements or rows
    check("{Table(i^2, {i, w}), Sum(i, {i, w}), Table(Total(r), {r, m})}", //
        "{{0,0,36,0},6,{7,-2}}");
    // an array without elements
    check("SparseArray({}, {0})", //
        "{}");
    check("SparseArray({}, {3, 0})", //
        "{{},{},{}}");
    check("SparseArray({}, {2, 0, 4})", //
        "{{},{}}");
    // a rule has no place in an empty array
    check("SparseArray({1 -> 7}, {0})", //
        "SparseArray({1->7},{0})");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }
}
