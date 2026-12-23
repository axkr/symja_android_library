package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Symmetrized arrays, wedge products and structural functions of sparse arrays. */
public class SymmetrizedTensorTest extends ExprEvaluatorTestCase {
  @Test
  public void testSymmetrizedArray() {
    check("Normal(Symmetrize({{1,2+I},{0,3}}, Hermitian({1,2})))", //
        "{{1,1+I*1/2},{1-I*1/2,3}}");
    check("Normal(Symmetrize({{1,2},{0,3}}, Antihermitian({1,2})))", //
        "{{0,1},{-1,0}}");
    check("Normal(SymmetrizedArray({{1,2}->5+I}, {2,2}, Antihermitian({1,2})))", //
        "{{0,5+I},{-5+I,0}}");
    check("Normal(SymmetrizedArray({{1,2}->5}, {2,2}))", //
        "{{0,5},{0,0}}");
    check("SymmetrizedArray({{1,1}->5}, {2,2}, Antisymmetric({1,2}))", //
        "{{0,0},{0,0}}");
    check("Normal(Symmetrize({{1,2},{6,3}}, Symmetric(All)))", //
        "{{1,4},{4,3}}");
    check("Normal(SymmetrizedArray({{1,2}->5}, {3,3}, Symmetric({1,2})))", //
        "{{0,5,0},{5,0,0},{0,0,0}}");
    check("Normal(SymmetrizedArray({{1,3}->5}, {3,3}, Antisymmetric({1,2})))", //
        "{{0,0,5},{0,0,0},{-5,0,0}}");
    check("Normal(Symmetrize({{1,2},{6,3}}))", //
        "{{1,4},{4,3}}");
    check("Normal(Symmetrize({{1,2},{6,3}}, Antisymmetric({1,2})))", //
        "{{0,-2},{2,0}}");
  }

  @Test
  public void testTensorWedge() {
    check("Normal(TensorWedge({1,2,3},{4,5,7}))", //
        "{{0,-3,-5},{3,0,-1},{5,1,0}}");
    check("Normal(TensorWedge({1,0,2},{0,3,1},{1,1,1}))", //
        "{{{0,0,0},{0,0,-4},{0,4,0}},{{0,0,4},{0,0,0},{-4,0,0}},{{0,-4,0},{4,0,0},{0,0,0}}}");
  }

  @Test
  public void testSparseListFunctions() {
    check("Extract(SparseArray({1->x,3->y}), {{1},{3}})", //
        "{x,y}");
    check("StringJoin(SparseArray({1->\"a\",2->\"b\"}))", //
        "ab");
    check("Tuples(SparseArray({1->1,2->2}), 2)", //
        "{{1,1},{1,2},{2,1},{2,2}}");
    check("AssociationThread(SparseArray({1->1,2->2}), {a,b})", //
        "<|1->a,2->b|>");
    check("Normal(Limit(SparseArray({1->Sin(x)/x,2->x}), x->0))", //
        "{1,0}");
    check("Normal(D(SparseArray({{1,2}->x^3}), {x,2}))", //
        "{{0,6*x}}");
    check("Tally(SparseArray({1->3,4->3,5->1}))", //
        "{{3,2},{0,2},{1,1}}");
    check("DeleteDuplicates(SparseArray({1->3,4->3,5->1}))", //
        "{3,0,1}");
    check("FromDigits(SparseArray({1->3,4->2}))", //
        "3002");
    check("Rescale(SparseArray({1->2,3->4}))", //
        "{1/2,0,1}");
    check("BinCounts(SparseArray({2->1,3->5}), {0,6,2})", //
        "{2,0,1}");
    check("TakeWhile(SparseArray({1->3,2->4,4->1}), #>0&)", //
        "{3,4}");
    check("ContainsAny(SparseArray({1->3,2->4}), {4})", //
        "True");
    check("Normal(D(SparseArray({1->x^2,3->x}), x))", //
        "{2*x,0,1}");
    check("Normal(Integrate(SparseArray({1->x^2,3->x}), x))", //
        "{x^3/3,0,x^2/2}");
  }

  @Test
  public void testDiagonalMatrix() {
    check("Normal(DiagonalMatrix({5,6},0,{2,4}))", //
        "{{5,0,0,0},\n {0,6,0,0}}");
  }

  @Test
  public void testForcedZero() {
    check("Normal(SymmetrizedArray({{2,2}->7,{1,2}->3}, {2,2}, Antisymmetric({1,2})))", //
        "{{0,3},{-3,0}}");
  }
}
