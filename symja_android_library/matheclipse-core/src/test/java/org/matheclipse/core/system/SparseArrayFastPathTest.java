package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.SparseExactElimination;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.expression.data.SparseArrayExpr.SparseExprVector;
import org.matheclipse.core.interfaces.IExpr;

/** Functions which work on the stored entries of a sparse array, compared with nested lists. */
public class SparseArrayFastPathTest extends ExprEvaluatorTestCase {

  /** The function gives the same elements for the sparse arrays and for their nested lists. */
  private void same(String body, String... arrays) {
    for (String array : arrays) {
      check("f=Function(m," + body + ");Normal(f(" + array + "))===Normal(f(Normal(" + array
          + ")))", //
          "True");
    }
  }

  private static final String[] MATRICES = {//
      "SparseArray({{1,1}->3,{1,3}->-2,{3,2}->5,{4,4}->7},{4,4})", //
      "SparseArray({{1,2}->a,{2,1}->b,{3,3}->1/2},{3,3})", //
      "SparseArray({{1,1}->4,{2,3}->6},{3,3},2)", //
      "SparseArray({{1,1}->I,{2,2}->2},{2,2},x)", //
      "SparseArray({},{3,3})"};

  @Test
  public void testStructure() {
    same("UpperTriangularize(m)", MATRICES);
    same("UpperTriangularize(m,1)", MATRICES);
    same("LowerTriangularize(m,-1)", MATRICES);
    same("Reverse(m)", MATRICES);
    same("Reverse(m,{1,2})", MATRICES);
    same("RotateLeft(m,{1,-1})", MATRICES);
    same("RotateRight(m,5)", MATRICES);
    same("Join(m,m)", MATRICES);
    same("Join(m,m,2)", MATRICES);
    same("Transpose(m)", MATRICES);
    same("ArrayFlatten({{m,0},{1,m}})", MATRICES);
    same("BlockDiagonalMatrix({m,{{8,9},{10,11}}})", MATRICES);
    same("Diagonal(m,1)", MATRICES);
    same("Diagonal(m,-1)", MATRICES);
    same("DiagonalMatrix(m[[1]],-1)", MATRICES);
  }

  @Test
  public void testArithmetic() {
    same("m.m", MATRICES);
    same("Normal(m).m", MATRICES);
    same("m.Normal(m)", MATRICES);
    same("m[[1]].m", MATRICES);
    same("m.m[[1]]", MATRICES);
    same("Expand(MatrixPower(m,3))", MATRICES);
    same("MatrixPower(m,0)", MATRICES);
    same("Total(m)", MATRICES);
    same("Total(m,{2})", MATRICES);
    same("Total(m,2)", MATRICES);
    same("Tr(m)", MATRICES);
    same("KroneckerProduct(m,{{1,2},{0,3}})", MATRICES);
    same("Clip(m,{0,3})", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Norm(m,1)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Norm(m,Infinity)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Norm(m,\"Frobenius\")", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Variance(m)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Mean(m)", MATRICES);
  }

  @Test
  public void testPredicates() {
    for (String q : new String[] {"SymmetricMatrixQ", "HermitianMatrixQ", "DiagonalMatrixQ",
        "UpperTriangularMatrixQ", "LowerTriangularMatrixQ", "AntisymmetricMatrixQ",
        "AntihermitianMatrixQ"}) {
      same(q + "(m)", MATRICES);
      same(q + "(UpperTriangularize(m))", MATRICES);
      same(q + "(DiagonalMatrix(m[[1]]))", MATRICES);
    }
    same("MatrixQ(m,NumberQ)", MATRICES);
    // every element is stored: the default value 7 isn't an element
    check("MatrixQ(SparseArray({{1,1}->2,{1,2}->4,{2,1}->6,{2,2}->8},{2,2},7),EvenQ)", //
        "True");
    check("a=SparseArray({{1,1}->1},{3,3});" //
        + "{a==SparseArray({{1,1}->1.0},{3,3}),a==2*a,a!=2*a,a==SparseArray({{1,1}->1},{3,4})}", //
        "{True,False,True,False}");
    // the diagonal is tested, also if it isn't stored
    check("AntisymmetricMatrixQ(SparseArray({{1,1}->4,{1,2}->3,{2,1}->-3},{2,2}))", //
        "False");
    check("AntisymmetricMatrixQ(SparseArray({{1,2}->3,{2,1}->-3},{3,3}))", //
        "True");
    check("AntisymmetricMatrixQ(SparseArray({{1,2}->3,{2,1}->-3},{2,2},5))", //
        "False");
    // an undecided comparison keeps the sparse arrays
    check("SparseArray({2->u},{4})==SparseArray({2->v},{4})", //
        "SparseArray(Number of elements: 1 Dimensions: {4} Default value: 0)" //
            + "==SparseArray(Number of elements: 1 Dimensions: {4} Default value: 0)");
    check("SparseArray({2->u},{4})!={0,v,0,0}", //
        "SparseArray(Number of elements: 1 Dimensions: {4} Default value: 0)!={0,v,0,0}");
    check("{SparseArray({u,1})==SparseArray({v,2}),SparseArray({u,1})!={v,2}}", //
        "{False,True}");
  }

  @Test
  public void testKindOfResult() {
    // a product is sparse only if both factors are sparse
    check("m=SparseArray({{1,1}->3,{1,3}->-2,{3,2}->5},{3,3});v=m[[1]];" //
        + "Head/@{m.m,m.v,v.m,m.Normal(m),Normal(m).m,m.Normal(v),Normal(v).m}", //
        "{SparseArray,SparseArray,SparseArray,List,List,List,List}");
    check("Head/@{Diagonal(m),Transpose(m),UpperTriangularize(m),MatrixPower(m,3)}", //
        "{SparseArray,SparseArray,SparseArray,SparseArray}");
    check("Head/@{Total(m),Mean(m),Tr(m,List),Inverse(m+3)}", //
        "{List,List,List,List}");
    check("Normal(Diagonal(SparseArray({{1,2,3},{4,5,6}}),#))&/@" //
        + "{-2147483647,-2,-1,0,1,2,3,2147483647}", //
        "{{},{},{4},{1,5},{2,6},{3},{},{}}");
    check("Normal(Diagonal(SparseArray({{{1,2},{3,4}},{{5,6},{7,8}}})))", //
        "{{1,2},{7,8}}");
  }

  @Test
  public void testSparseArrayIsAtomic() {
    check("s=SparseArray({3,0,8});" //
        + "{Count(s,_Integer),Cases(s,_Integer),Position(s,0),MemberQ(s,3),FreeQ(s,3)}", //
        "{0,{},{},False,True}");
    check("{DeleteCases(s,0)===s,DeleteCases(s,8,Infinity)===s,Select(s,#>4&)}", //
        "{True,True,{8}}");
    check("Normal(SparseArray({0,w,0})/.w->4)", //
        "{0,w,0}");
  }

  @Test
  public void testExactMatricesStayExact() {
    String[] exact = {"SparseArray({{1,1}->2,{1,2}->1,{2,1}->1,{2,2}->2,{3,3}->5},{3,3})"};
    same("Eigenvalues(m)", exact);
    same("Eigenvectors(m)", exact);
    same("Eigensystem(m)", exact);
    same("Orthogonalize(m)", exact);
    same("CholeskyDecomposition(m)", exact);
    same("MatrixMinimalPolynomial(m,z)", exact);
    same("JordanDecomposition(m)", exact);
  }

  @Test
  public void testLargeArrays() {
    // the dense forms of these arrays have up to 10^10 elements
    check("b=SparseArray({{1,1}->2,{5,70000}->3,{70000,5}->4},{100000,100000});", //
        "");
    check("{b==b,DiagonalMatrixQ(b),SymmetricMatrixQ(b),Tr(b),Total(b,2),Norm(b,1)}", //
        "{True,False,False,2,9,4}");
    check("ArrayRules(MatrixPower(b,3))", //
        "{{1,1}->8,{5,70000}->36,{70000,5}->48,{_,_}->0}");
    check("ArrayRules(Transpose(UpperTriangularize(b)))", //
        "{{1,1}->2,{70000,5}->3,{_,_}->0}");
    check("ArrayRules(Reverse(b))", //
        "{{30001,5}->4,{99996,70000}->3,{100000,1}->2,{_,_}->0}");
    check("Dimensions(BlockDiagonalMatrix({b,b}))", //
        "{200000,200000}");
    check("ArrayRules(SparseArray({1->1,1000000000->2})+1)", //
        "{{1}->2,{1000000000}->3,{_}->1}");
  }

  @Test
  public void testExactElimination() {
    check("t=SparseArray({Band({1,1})->2,Band({1,2})->-1,Band({2,1})->-1},{300,300});" //
        + "{Det(t),Normal(t.LinearSolve(t,Range(300)))===Range(300)}", //
        "{301,True}");
    // the rows of a cyclic permutation matrix, whose sign is negative for an even length
    check("Det(SparseArray(Table({i,Mod(i,10)+1}->i/2,{i,10}),{10,10}))", //
        "-14175/4");
    // singular matrices
    check("Det(SparseArray({{1,1}->1},{9,9}))", //
        "0");
    check("d=SparseArray({Band({1,1})->2+I,{2,9}->1/3,{9,2}->7},{9,9});" //
        + "{Det(d)==Det(Normal(d)),LinearSolve(d,Range(9))===LinearSolve(Normal(d),Range(9))}", //
        "{True,True}");
    IExpr[] vector = new IExpr[9];
    java.util.Arrays.fill(vector, F.C1);
    SparseArrayExpr singular = (SparseArrayExpr) eval("SparseArray({{1,1}->1},{9,9})");
    assertNull(SparseExactElimination.solve(singular, vector, EvalEngine.get()));
  }

  @Test
  public void testMachineDeterminant() {
    // the product of the scaled pivots leaves the range of machine numbers in between
    check("Det(N(SparseArray({Band({1,1})->2,Band({1,2})->-1,Band({2,1})->-1},{1200,1200})))" //
        + "//Round", //
        "1201");
    check("Det({{0.0,2.0},{3.0,0.0}})", //
        "-6.0");
  }

  @Test
  public void testElementwiseCalls() {
    check("Normal(Integrate(SparseArray({1.5,0,x}),x))", //
        "{1.5*x,0,x^2/2}");
    check("Normal(Expand(SparseArray({2,0})*(a+b)))", //
        "{2*a+2*b,0}");
    // the norm of a matrix doesn't change the dimensions of its argument
    check("s=SparseArray({{1,2,3},{4,5,6}});Norm(s);Dimensions(s)", //
        "{2,3}");
    check("ArrayRules(SparseArray({1->5,2->5,3->5,4->1,_->5}))", //
        "{{4}->1,{_}->5}");
  }

  @Test
  public void testJavaMethods() {
    SparseArrayExpr m = (SparseArrayExpr) eval("SparseArray({{1,2}->3},{2,2})");
    SparseArrayExpr other = (SparseArrayExpr) eval("SparseArray({{1,2}->3},{2,2},1)");
    assertNull(SparseArrayExpr.join(List.of(m, other), 1));
    assertEquals("{{0,3,0,3},{0,0,0,0}}",
        SparseArrayExpr.join(List.of(m, m), 2).normal(false).toString());
    m.getDimension()[0] = 17;
    m.isMatrix()[0] = 17;
    assertEquals(2, m.getDimension()[0]);

    SparseExprVector v = new SparseExprVector(2, F.C0);
    v.setEntry(1, F.C5);
    SparseExprVector appended = (SparseExprVector) v.append(F.C3);
    assertEquals(3, appended.getDimension());
    assertEquals(F.C3, appended.getEntry(2));
    assertEquals(2, v.getDimension());
    assertEquals(F.C5, v.copy().getEntry(1));
  }

  private static IExpr eval(String input) {
    EvalEngine engine = EvalEngine.get();
    return engine.evaluate(engine.parse(input));
  }
}
