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
      check("fun=Function(m," + body + ");Normal(fun(" + array + "))===Normal(fun(Normal(" + array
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

  private static final String[] TENSORS = {//
      "SparseArray({{1,1,2}->3,{1,2,1}->-2,{2,3,2}->a},{2,3,2})", //
      "SparseArray({{1,1,1}->1,{2,2,2}->5},{2,2,2},4)"};

  @Test
  public void testListFunctions() {
    same("Drop(m,1)", MATRICES);
    same("Drop(m,{-1,1,-2},{2})", MATRICES);
    same("Drop(m,None,-1)", MATRICES);
    same("Append(m,m[[1]])", MATRICES);
    same("Prepend(m,Normal(m[[2]]))", MATRICES);
    same("Append(m[[1]],8)", MATRICES);
    same("ArrayPad(m,{1,2})", MATRICES);
    same("ArrayPad(m,{{0,1},{-1,2}},q)", MATRICES);
    same("ArrayPad(m,-1)", MATRICES);
    same("PadLeft(m,{5,2},q)", MATRICES);
    same("PadRight(m,{-5,6})", MATRICES);
    same("PadLeft(m[[1]],6)", MATRICES);
    same("ReplacePart(m,{{1,1}->0,{-1,2}->9,{1,1}->8})", MATRICES);
    same("ReplacePart(m,2->m[[1]])", MATRICES);
    same("ReplacePart(m,q,{{1,1},{2,2}})", MATRICES);
    same("ReplacePart(m[[1]],q,1)", MATRICES);
    same("MapAt(f,m,{{1,2},{1,2},{-1,-1}})", MATRICES);
    same("MapAt(f,m,{All,1})", MATRICES);
    same("Extract(m,{{1,2},{-1},{2,2}})", MATRICES);
    same("Extract(m,{1,2},f)", MATRICES);
    same("Partition(m,2,1)", MATRICES);
    same("Partition(m,{1,2},{2,1})", MATRICES);
    same("Differences(m)", MATRICES);
    same("Differences(m,{1,1})", MATRICES);
    same("Differences(m,1,-1)", MATRICES);
    same("DeleteDuplicates(m)", MATRICES);
    same("Flatten(m,{{2},{1}})", MATRICES);
    same("Flatten(m,{{3,1}})", TENSORS);
    same("Flatten(m,1)", TENSORS);
    same("Round(m,2)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Sign(m)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("RealSign(m)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("Mean(m[[1]])", MATRICES);
  }

  @Test
  public void testPartsAtLevelOne() {
    same("Delete(m,-1)", MATRICES);
    same("Delete(m,{{1},{2},{1}})", MATRICES[0], MATRICES[1], MATRICES[2]);
    same("Delete(m,{1,2})", MATRICES);
    same("Insert(m,m[[2]],-1)", MATRICES);
    same("Insert(m,m[[1]],{{1},{3},{-2}})", MATRICES[0], MATRICES[1], MATRICES[2]);
    same("Insert(m[[1]],7,{{2},{2}})", MATRICES);
    same("Insert(m[[1]],{7,8},2)", MATRICES);
    same("Permute(m,Cycles({{1,2}}))", MATRICES);
    same("Permute(m,{2,3,1})", MATRICES[1], MATRICES[2], MATRICES[4]);
    same("Map(Normal,Permute(m,CyclicGroup(3)))", MATRICES[1], MATRICES[2], MATRICES[4]);
    same("Riffle(m[[1]],{y,z})", MATRICES);
    same("Discard(m[[1]],EvenQ)", MATRICES);
    same("Subsets(m[[1]],{2})", MATRICES);
    same("DuplicateFreeQ(m)", MATRICES);
    same("DuplicateFreeQ(m[[1]])", MATRICES);
    same("Commonest(m[[1]])", MATRICES);
  }

  @Test
  public void testRankedElements() {
    final String[] vectors = {//
        "SparseArray({2->-3,5->4,6->1/2},{8})", //
        "SparseArray({1->7,3->-2},{4},3)", //
        "SparseArray({1->0.0,3->1.5},{5})"};
    for (int n : new int[] {1, 2, 4, 9, -1, -3}) {
      same("RankedMax(m," + n + ")", vectors);
      same("RankedMin(m," + n + ")", vectors);
    }
    for (int n : new int[] {0, 1, 3, 4}) {
      same("TakeLargest(m," + n + ")", vectors);
      same("TakeSmallest(m," + n + ")", vectors);
    }
    same("TakeSmallest(m,UpTo(20))", vectors);
    same("Covariance(m,Reverse(m))", vectors);
    same("RootMeanSquare(m)", vectors);
    same("RootMeanSquare(m)", MATRICES[0], MATRICES[2], MATRICES[4]);
  }

  @Test
  public void testBlocks() {
    same("BlockMap(f,m[[1]],2)", MATRICES);
    same("BlockMap(Total,m[[1]],2,1)", MATRICES);
    same("BlockMap(Reverse,m[[1]],2)", MATRICES);
    same("BlockMap(Total,m,2)", MATRICES);
    same("ArrayFilter(f,m,1)", MATRICES);
    same("ArrayFilter(Total(#,2)&,m,{0,2})", MATRICES);
    same("ArrayFilter(Max,m,1)", TENSORS[1]);
    same("ArrayFilter(Reverse,m[[1]],1)", MATRICES);
  }

  @Test
  public void testPredicatesOfElements() {
    for (String q : new String[] {"EvenQ", "OddQ", "PossibleZeroQ", "PrimeQ"}) {
      same(q + "(m)", MATRICES);
    }
    check("ArrayRules(EvenQ(SparseArray({2->3},{4})))", //
        "{{2}->False,{_}->True}");
  }

  @Test
  public void testIntegerMatrices() {
    final String[] integers = {"SparseArray({{1,1}->4,{2,3}->6,{3,2}->-2},{3,3})"};
    same("HermiteDecomposition(m)", integers);
    same("SmithDecomposition(m)", integers);
    same("LatticeReduce(m)", integers);
    same("ToeplitzMatrix(m[[1]])", integers);
    same("ToeplitzMatrix(m[[1]],{4,5})", integers);
  }

  /** The order of the levels is the order of the elements which the function gets. */
  @Test
  public void testArrayReduceLevels() {
    check("ArrayReduce(f,{{1,2,3},{4,5,6}},{2,1})", //
        "f({1,4,2,5,3,6})");
    check("ArrayReduce(f,{{1,2,3},{4,5,6}},{1,2})", //
        "f({1,2,3,4,5,6})");
    check("ArrayReduce(Total,{5,6,7},1)", //
        "18");
    check("ArrayReduce(f,{{{a,b},{c,d}},{{u,v},{x,y}}},{3,1})", //
        "{f({a,u,b,v}),f({c,x,d,y})}");
    check("ArrayReduce(f,{{1,2},{3,4}},{})", //
        "{{f(1),f(2)},{f(3),f(4)}}");
    check("ArrayReduce(f,{{1,2},{3,4}},{1,1})", //
        "{f({1,3}),f({2,4})}");
    same("ArrayReduce(f,m,{})", MATRICES);
    same("ArrayReduce(f,m,{3,1})", TENSORS);
    same("ArrayReduce(f,m,{1,3})", TENSORS);
    same("ArrayReduce(Total,m,{2,3,1})", TENSORS);
    same("ArrayReduce(Total,m[[1]],1)", MATRICES);
  }

  private static String sparse(int elements, String dimensions) {
    return "SparseArray(Number of elements: " + elements + " Dimensions: {" + dimensions
        + "} Default value: 0)";
  }

  @Test
  public void testMapAtSparseArray() {
    // a position of a row selects a sparse array, a position of an element gives nested lists
    check("MapAt(f,SparseArray({{0,3},{5,0}}),-1)", //
        "{" + sparse(1, "2") + ",f(" + sparse(1, "2") + ")}");
    check("MapAt(f,SparseArray({{0,3},{0,0},{5,0}}),{3,2})", //
        "{{0,3},{0,0},{5,f(0)}}");
    check("MapAt(f,SparseArray({0,3,4}),{{-1},{1}})", //
        "{f(0),3,f(4)}");
    check("MapAt(f,SparseArray({{0,3},{5,0}}),{All,2})", //
        "{{0,f(3)},{5,f(0)}}");
  }

  /** The functions get sparse arrays, and the rows of a sparse matrix are sparse arrays. */
  @Test
  public void testPartsStaySparse() {
    check("ArrayReduce(f,SparseArray({{4,0},{0,1}}),1)", //
        "{f(" + sparse(1, "2") + "),f(" + sparse(1, "2") + ")}");
    check("ArrayReduce(f,SparseArray({4,0,1}),1)", //
        "f(" + sparse(2, "3") + ")");
    check("BlockMap(Reverse,SparseArray({4,0,0,0}),2)", //
        "{" + sparse(1, "2") + "," + sparse(0, "2") + "}");
    check("Discard(SparseArray({{4,0},{0,0}}),Total(#)==0&)", //
        "{" + sparse(1, "2") + "}");
    check("Subsets(SparseArray({{4,0},{0,0}}),{1})", //
        "{{" + sparse(1, "2") + "},{" + sparse(0, "2") + "}}");
    check("{SparseArray({{4,0},{0,1}})[[{}]],SparseArray({4,0})[[{}]]}", //
        "{{},{}}");
    check("Head(RankedMax(SparseArray({{4,0},{0,1}}),1))", //
        "RankedMax");
  }

  /** The other rows are kept if all the elements of a row are removed. */
  @Test
  public void testRemoveRow() {
    same("ReplacePart(m,1->{0,0,0,0})", MATRICES[0]);
    same("ReplacePart(m,{{1,1}->0,{1,3}->0})", MATRICES[0]);
    same("ReplacePart(m,3->{0,0,0,0})", MATRICES[0]);
    same("ReplacePart(m,{{1,1,2}->0,{1,2,1}->0})", TENSORS[0]);
    same("ReplacePart(m,1->{{0,0},{0,0},{0,0}})", TENSORS[0]);
    check("m=SparseArray({{3,4},{0,5}});m[[1,1]]=0;m[[1,2]]=0;m[[1]]={7,0};Normal(m)", //
        "{{7,0},{0,5}}");
  }

  @Test
  public void testNormalOfElements() {
    check("Normal(SparseArray({1->f(SparseArray({4,0}))},{2}))", //
        "{f({4,0}),0}");
    check("Normal(BlockMap(f,SparseArray({4,0,0,0}),2))", //
        "{f({4,0}),f({0,0})}");
  }

  @Test
  public void testBlocksOfMatrices() {
    check("BlockMap(f,{{1,2,3,4},{5,6,7,8}},{2,2})", //
        "{{f({{1,2},{5,6}}),f({{3,4},{7,8}})}}");
    check("BlockMap(f,{{1,2},{3,4}},1)", //
        "{f({{1,2}}),f({{3,4}})}");
    check("BlockMap(Total(#,2)&,SparseArray({{1,2,0,0},{5,6,0,8}}),{2,2})//Normal", //
        "{{14,8}}");
    same("BlockMap(f,m,{2,1})", MATRICES);
    same("BlockMap(Total,m,{1,2},{1,1})", MATRICES);
  }

  @Test
  public void testMoreListFunctions() {
    same("MovingMap(Total,m[[1]],1)", MATRICES);
    same("Ratios(m[[1]]+5)", MATRICES[0], MATRICES[1], MATRICES[2]);
    same("SubsetMap(Reverse,m[[1]],{1,-1})", MATRICES);
    same("SubsetMap(Reverse,m,{1,2})", MATRICES);
    same("SubsetMap(RotateLeft,m,{{1,2},{2,1},{2,2}})", MATRICES);
    same("SubsetMap({x,{y,z}}&,m[[1]],{1,2})", MATRICES);
    same("SubsetMap(Reverse,m[[1]],All)", MATRICES);
    same("TakeLargestBy(m[[1]],Abs,2)", MATRICES[0], MATRICES[2], MATRICES[4]);
    same("TakeSmallestBy(m[[1]],Minus,1)", MATRICES[0], MATRICES[2], MATRICES[4]);
    check("Head(SubsetMap(Reverse,SparseArray({4,2,1}),{1,2}))", //
        "SparseArray");
    check("v=SparseArray({4,2,1});Head/@{SplitBy(v,EvenQ),GroupBy(v,EvenQ),CountsBy(v,EvenQ),"
        + "FoldPairList(f,0,v),FindPermutation(v)}", //
        "{SplitBy,GroupBy,CountsBy,FoldPairList,FindPermutation}");
  }

  @Test
  public void testTensorFunctions() {
    same("ArrayReshape(m,{2,2,2},q)", MATRICES);
    same("ArrayReshape(m,{3,5})", TENSORS);
    same("ArrayReduce(f,m,1)", MATRICES);
    same("ArrayReduce(f,m,{1,3})", TENSORS);
    same("ArrayReduce(Reverse,m,2)", MATRICES);
    same("ListConvolve({{x,y}},m)", MATRICES);
    same("ListCorrelate({x,y},m[[1]])", MATRICES);
    same("KroneckerProduct(m,m[[1]])", MATRICES);
    same("KroneckerProduct(m[[1]],m)", MATRICES);
    same("KroneckerProduct(m[[1]],{1,z})", MATRICES);
    same("m.Transpose(m,{3,2,1})", TENSORS);
    same("Transpose(m,{3,2,1}).{x,y}", TENSORS);
    same("TensorSymmetry(m)", MATRICES);
    same("TensorSymmetry(m+Transpose(m))", MATRICES);
    same("TensorSymmetry(m-Transpose(m))", MATRICES);
  }

  /** The dense form of these arrays has 400 million elements or more. */
  @Test
  public void testLargeArraysOfListFunctions() {
    final String b = "b=SparseArray({{1,2}->3,{70,4}->5,{20000,20000}->7},{20000,20000});";
    check(b + "ArrayRules(Drop(b,{2,69},3))", //
        "{{2,1}->5,{19932,19997}->7,{_,_}->0}");
    check(b + "ArrayRules(Prepend(ReplacePart(b,{{1,2}->0,{5,5}->x}),b[[70]]))", //
        "{{1,4}->5,{6,5}->x,{71,4}->5,{20001,20000}->7,{_,_}->0}");
    check(b + "{Dimensions(Partition(b,{100,100})),Partition(b,{100,100})[[200,200,100,100]]}", //
        "{{200,200,100,100},7}");
    check(b + "ArrayRules(ArrayReshape(b,{10000,40000}))", //
        "{{1,2}->3,{35,20004}->5,{10000,40000}->7,{_,_}->0}");
    check(b + "Total(ArrayReduce(Total,b,1))", //
        "15");
    check(b + "{TensorSymmetry(b),TensorSymmetry(b-Transpose(b)),Extract(b,{70,4})}", //
        "{{},Antisymmetric({1,2}),5}");
    check(b + "ArrayRules(Insert(Delete(b,{{2},{3}}),b[[1]],{{5},{-1}}))", //
        "{{1,2}->3,{5,2}->3,{69,4}->5,{19999,20000}->7,{20000,2}->3,{_,_}->0}");
    check(b + "ArrayRules(Permute(b,Cycles({{1,20000}})))", //
        "{{1,20000}->7,{70,4}->5,{20000,2}->3,{_,_}->0}");
    check(b + "Total(ArrayFilter(Total(#,2)&,b,1),2)", //
        "135");
    check(b + "{ArrayReduce(Total,b,{1,2}),Total(RootMeanSquare(b)^2),DuplicateFreeQ(b)}", //
        "{15,83/20000,False}");
    check("v=SparseArray({7->2},{100000});ArrayRules(KroneckerProduct(v,v))", //
        "{{7,7}->4,{_,_}->0}");
    check("t=SparseArray({{1,2,3}->4,{3,2,5}->6},{200,200,200});ArrayRules(ArrayDot(t,t,1))", //
        "{{1,2,2,5}->24,{_,_,_,_}->0}");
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
    // arrays with different default values have no common sparse array
    check("Head(Join(SparseArray({1->3},{2}),SparseArray({1->3},{2},7),1))", //
        "Join");
    check("m=SparseArray({{1,1}->3,{3,2}->5},{3,3});"
        + "Union(Head/@{Drop(m,1),ArrayPad(m,1),ArrayReshape(m,{9}),Flatten(m,1),Extract(m,{1}),"
        + "Round(m),Sign(m),Partition(m,{2,2},1),ReplacePart(m,8,{1,1}),EvenQ(m)})", //
        "{SparseArray}");
    check("v=m[[1]];Union(Head/@{Delete(v,1),Insert(v,9,2),Permute(v,{2,1,3}),"
        + "BlockMap(Total,v,2),ArrayFilter(Total,v,1)})", //
        "{SparseArray}");
    check("Union(Head/@{Riffle(v,z),Discard(v,EvenQ),Subsets(v,{2}),Commonest(v),"
        + "TakeLargest(v,1),ToeplitzMatrix(v),MapAt(f,m,{1,2}),MapAt(f,m,{All,1})})", //
        "{List}");
    // the product with an array of rank 3 is sparse, also with a list
    check("t=SparseArray({{1,1,2}->3,{2,1,1}->5},{2,2,2});"
        + "Head/@{t.t,t.{1,2},t.SparseArray({1,2}),ArrayDot(t,t,1)}", //
        "{SparseArray,SparseArray,SparseArray,SparseArray}");
    // these functions look for the parts of an expression, and a sparse array is an atom
    check("Head/@{Sort(v),Ordering(v),Union(v),Split(v),Gather(v),Catenate({v,v}),Fold(f,0,v),"
        + "Counts(v),PositionIndex(v)}", //
        "{Sort,Ordering,Union,Split,Gather,Catenate,Fold,Counts,PositionIndex}");
    check("Differences(SparseArray({{1,2}->3},{3,2}))", //
        "{{0,-3},{0,0}}");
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
    check("QRDecomposition(SparseArray({{3,0},{4,5}}))==QRDecomposition({{3,0},{4,5}})", //
        "True");
    check("{Conjugate(Abs(c)),Conjugate(Re(c)),HermitianMatrixQ({{Abs(c)}})}", //
        "{Abs(c),Re(c),True}");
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
