package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * JUnit tests for Symbolic Tensors (MatrixSymbol, VectorSymbol, ArraySymbol) and related Tensor*
 * functions.
 */
public class TensorSymbolTest extends ExprEvaluatorTestCase {


  @Test
  public void testSymbolicIdentityArray() {
    check("Normal(SymbolicIdentityArray({3,2,1}))", //
        "{{{{{{1},{0}},{{0},{0}},{{0},{0}}}},{{{{0},{1}},{{0},{0}},{{0},{0}}}}},{{{{{0},{\n" //
            + "0}},{{1},{0}},{{0},{0}}}},{{{{0},{0}},{{0},{1}},{{0},{0}}}}},{{{{{0},{0}},{{0},{\n" //
            + "0}},{{1},{0}}}},{{{{0},{0}},{{0},{0}},{{0},{1}}}}}}");
    check("Normal(SymbolicIdentityArray({1,2,3}))", //
        "{{{{{{1,0,0},{0,0,0}}},{{{0,1,0},{0,0,0}}},{{{0,0,1},{0,0,0}}}},{{{{0,0,0},{1,0,\n" //
            + "0}}},{{{0,0,0},{0,1,0}}},{{{0,0,0},{0,0,1}}}}}}");
    check(" Normal(SymbolicIdentityArray({2,2,2}))", //
        "{{{{{{1,0},{0,0}},{{0,0},{0,0}}},{{{0,1},{0,0}},{{0,0},{0,0}}}},{{{{0,0},{1,0}},{{\n" //
            + "0,0},{0,0}}},{{{0,0},{0,1}},{{0,0},{0,0}}}}},{{{{{0,0},{0,0}},{{1,0},{0,0}}},{{{\n" //
            + "0,0},{0,0}},{{0,1},{0,0}}}},{{{{0,0},{0,0}},{{0,0},{1,0}}},{{{0,0},{0,0}},{{0,0},{\n" //
            + "0,1}}}}}}");
    check("Normal(SymbolicIdentityArray({2,2}))", //
        "{{{{1,0},{0,0}},{{0,1},{0,0}}},{{{0,0},{1,0}},{{0,0},{0,1}}}}");
    check(" Normal(SymbolicIdentityArray({3,2}))", //
        "{{{{1,0},{0,0},{0,0}},{{0,1},{0,0},{0,0}}},{{{0,0},{1,0},{0,0}},{{0,0},{0,1},{0,\n" //
            + "0}}},{{{0,0},{0,0},{1,0}},{{0,0},{0,0},{0,1}}}}");
  }


  @Test
  public void testVectorSymbol() {
    check("VectorSymbol(v,3)", //
        "VectorSymbol(v,3)");
    check("VectorSymbol(x,n)", //
        "VectorSymbol(x,n)");

    check("TensorRank(VectorSymbol(v, 3))", //
        "1");
    check("TensorDimensions(VectorSymbol(v, 3))", //
        "{3}");
    check("TensorDimensions(VectorSymbol(v, n))", //
        "{n}");
    check("TensorSymmetry(VectorSymbol(v, n))", //
        "{}");
  }

  @Test
  public void testMatrixSymbol() {
    check("m=MatrixSymbol(\"m\", {2, 2})", //
        "MatrixSymbol(m,{2,2})");
    check("MatrixSymbol(\"n\", {2, 3}, Reals)", //
        "MatrixSymbol(n,{2,3},Reals)");


    check("TensorRank(MatrixSymbol(m, {2, 2}))", //
        "2");
    check("TensorDimensions(MatrixSymbol(a, {b,c}))", //
        "{b,c}");


    check("TensorSymmetry(MatrixSymbol(a, {3,3}))", //
        "{}");

  }

  @Test
  public void testMatrixSymbolD() {
    check("m=MatrixSymbol(\"m\", {2, 2})", //
        "MatrixSymbol(m,{2,2})");
    check("D(SymbolicZerosArray({b,c}), x)", //
        "SymbolicZerosArray({b,c})");
    check("D(SymbolicOnesArray({b,c}), x)", //
        "SymbolicZerosArray({b,c})");
    check("D(m, m)", //
        "SymbolicIdentityArray({2,2})");
    check("3*D(m, m)", //
        "3*SymbolicIdentityArray({2,2})");
    check("D(f(x), m)", //
        "SymbolicZerosArray({2,2})");
  }

  @Test
  public void testArraySymbol() {
    check("ArraySymbol(a, {2, 3, 4})", //
        "ArraySymbol(a,{2,3,4})");
    check("TensorRank(ArraySymbol(a, {n1, n2, n3}))", //
        "3");
    check("TensorDimensions(ArraySymbol(a, {2, 2, 2}))", //
        "{2,2,2}");
  }

  @Test
  public void testTensorContract() {
    // Trace of a MatrixSymbol
    check("TensorContract(MatrixSymbol(m, {3,3}), {1, 2})", //
        "Tr(MatrixSymbol(m,{3,3}))");

    // Invalid Contraction (Vector) - Should return unevaluated
    check("TensorContract(VectorSymbol(v, 3), {1, 2})", "TensorContract(VectorSymbol(v,3),{1,2})");
  }

  @Test
  public void testTensorContractPairs() {
    // Tr(a.a) and Total(a^2, 2): the pairs {1,4},{2,3} and {1,3},{2,4} are different
    check("With({a={{1,2},{3,4}}}, {TensorContract(TensorProduct(a,a), {{1,4},{2,3}}), Tr(a.a)})", //
        "{29,29}");
    check("TensorContract(TensorProduct({{1,2},{3,4}},{{1,2},{3,4}}), {{1,3},{2,4}})", //
        "30");
    // the pair in the middle of three slots is a matrix product
    check("TensorContract(TensorProduct({{1,2},{3,4}},{{5,6},{7,8}}), {{3,2}})", //
        "{{19,22},{43,50}}");
    check("TensorContract({{{a,b,c}},{{d,e,f}},{{g,h,i}}}, {{1,3}})", //
        "{a+e+i}");
    // a slot used twice, and slots of different dimensions
    check("TensorContract({{1,2},{4,5}}, {{1,2},{2,1}})", //
        "TensorContract({{1,2},{4,5}},{{1,2},{2,1}})");
    check("TensorContract({{1,2,3},{4,5,6}}, {{1,2}})", //
        "TensorContract({{1,2,3},{4,5,6}},{{1,2}})");
  }

  @Test
  public void testTensorSparseArray() {
    check("TensorContract(SparseArray({{5,1},{2,3}}), {{1,2}})", //
        "8");
    check("TensorContract(SparseArray({{0,1},{2,0}}), {{1,2}})", //
        "0");
    check("TensorContract(SparseArray({{{1,2},{3,4}},{{5,0},{7,x}}}), {{1,3}}) // {Head(#),Normal(#)}&", //
        "{SparseArray,{1,3+x}}");
    // a default value other than 0 counts on the diagonal
    check("TensorContract(SparseArray({{1,2}->5},{2,2},7), {{1,2}})", //
        "14");
    check("TensorProduct(SparseArray({7,0,6}),{2,1}) // {Head(#),Normal(#)}&", //
        "{SparseArray,{{14,7},{0,0},{12,6}}}");
    check("TensorProduct({1,2},{3},SparseArray({0,1})) // Normal", //
        "{{{0,3}},{{0,6}}}");
  }

  @Test
  public void testTensorProductSparseDefaultValue() {
    check("Normal(TensorProduct(SparseArray({1->5},{2},7),{2,3}))", //
        "{{10,15},{14,21}}");
    check("Normal(TensorProduct(SparseArray({1->5},{2},7),SparseArray({1->1},{2},3)))", //
        "{{5,15},{7,21}}");
    // a list keeps its structure, its elements are sparse arrays
    check("TensorProduct({1,2},SparseArray({0,1},2,4)) // InputForm", //
        "{SparseArray(Automatic,{2},4,{1,{{0,2},{{1},{2}}},{0,1}}),"
            + "SparseArray(Automatic,{2},8,{1,{{0,2},{{1},{2}}},{0,2}})}");
    check("TensorProduct({SparseArray({1,0}),SparseArray({1,2})},SparseArray({3,4})) // Normal", //
        "{{{3,4},{0,0}},{{3,4},{6,8}}}");
  }

  @Test
  public void testTensorProductSparseRagged() {
    check("Normal(TensorProduct(SparseArray({1,0,2}),{{1},{2,3}}))", //
        "{{{1},{2,3}},{{0},{0,0}},{{2},{4,6}}}");
    check("TensorProduct(SparseArray({1,0,2}),{})", //
        "{{},{},{}}");
    check("TensorProduct({{1},{2,3}},SparseArray({5,0})) // Normal", //
        "{{{5,0}},{{10,0},{15,0}}}");
  }

  @Test
  public void testTensorProduct() {
    check("TensorProduct(I)", //
        "I");
    // Scalar extraction
    // TensorProduct[v, 5*m] -> 5 * TensorProduct[v, m]
    // Note: Exact string match depends on Times ordering, usually scalars first.
    check("TensorProduct(VectorSymbol(v, 3), 5 * MatrixSymbol(m, {3,3})) // FullForm",
        "Times(5, TensorProduct(VectorSymbol(v, 3), MatrixSymbol(m, List(3, 3))))");

    // Identity (Single argument)
    check("TensorProduct(VectorSymbol(v, 3))", //
        "VectorSymbol(v,3)");

    // Flattening
    check(
        "TensorProduct(VectorSymbol(a, n), TensorProduct(VectorSymbol(b, n), VectorSymbol(c, n)))// FullForm", //
        "TensorProduct(VectorSymbol(a, n), VectorSymbol(b, n), VectorSymbol(c, n))");
  }

  @Test
  public void testTensorTransposeOfArrays() {
    check("TensorTranspose(LeviCivitaTensor(3),{2,1,3})==-LeviCivitaTensor(3)", //
        "True");
    check("Normal(TensorTranspose(SparseArray({{1,2}->3,{2,1}->4}),{2,1}))", //
        "{{0,4},{3,0}}");
  }

  @Test
  public void testTensorTranspose() {
    check("TensorTranspose(MatrixSymbol(m, {3,3}, Reals, Symmetric({1,2})), {1,2})",
        "MatrixSymbol(m,{3,3},Reals,Symmetric({1,2}))");
    check("TensorTranspose(MatrixSymbol(m, {3,3}, Reals, Symmetric({1,2})), {2, 1})",
        "TensorTranspose(MatrixSymbol(m,{3,3},Reals,Symmetric({1,2})),{2,1})");
    check("TensorTranspose(MatrixSymbol(m, {2,2}), {1, 2})", //
        "MatrixSymbol(m,{2,2})");

    // Transpose of a general matrix remains a TensorTranspose expression
    check("TensorTranspose(MatrixSymbol(m, {3,3}), {2, 1})",
        "TensorTranspose(MatrixSymbol(m,{3,3}),{2,1})");
  }

  @Test
  public void testArraySymbolObjects() {
    // Complexes is the default element domain and is omitted from the printed form
    check("MatrixSymbol(a, {2,2})", //
        "MatrixSymbol(a,{2,2})");
    check("MatrixSymbol(a, {2,2}, Complexes)", //
        "MatrixSymbol(a,{2,2})");
    check("MatrixSymbol(a, {2,2}, Reals)", //
        "MatrixSymbol(a,{2,2},Reals)");
    check("VectorSymbol(v, n, Reals)", //
        "VectorSymbol(v,n,Reals)");
    check("ArraySymbol(a, {2,3}, Reals, Symmetric({1,2}))", //
        "ArraySymbol(a,{2,3},Reals,Symmetric({1,2}))",
        "ArraySymbol: Symmetry specification Symmetric({1,2}) is incompatible with expression "
            + "{2,3}.");

    check("MatrixSymbol(a,{2,2}) === MatrixSymbol(a,{2,2},Complexes)", //
        "True");
    check("MatrixSymbol(a,{2,2}) === MatrixSymbol(a,{2,2},Reals)", //
        "False");
    check("FullForm(MatrixSymbol(a,{2,2}))", //
        "MatrixSymbol(a, List(2, 2))");
    check("InputForm(MatrixSymbol(a,{2,2},Reals))", //
        "MatrixSymbol(a,{2,2},Reals)");
    check("TeXForm(MatrixSymbol(a,{2,2}))", //
        "\\mathbf{a}");
    check("TeXForm(VectorSymbol(\"v\", n))", //
        "\\mathbf{v}");

    // DataExpr#compareTo() cannot order two objects which carry no data object, so the canonical
    // order of an S.Orderless expression needs AbstractArraySymbolExpr#compareTo()
    check("Sort({MatrixSymbol(b,{2,2}), MatrixSymbol(a,{2,2})})", //
        "{MatrixSymbol(a,{2,2}),MatrixSymbol(b,{2,2})}");
  }

  @Test
  public void testArraySymbolMessages() {
    check("MatrixSymbol(a, {2,2,3})", //
        "MatrixSymbol(a,{2,2,3})", //
        "MatrixSymbol: The list {2,2,3} of dimensions for a matrix must have length 2.");
    check("MatrixSymbol(a, {0,2})", //
        "MatrixSymbol(a,{0,2})", //
        "MatrixSymbol: Invalid dimension specification 0.");
    check("VectorSymbol(v, 0)", //
        "VectorSymbol(v,0)", //
        "VectorSymbol: Invalid dimension specification 0.");
    check("VectorSymbol(v, -3)", //
        "VectorSymbol(v,-3)", //
        "VectorSymbol: Invalid dimension specification -3.");
    // a symmetry can only permute slots of equal dimension, so the matrix has to be square
    check("MatrixSymbol(a, {2,3}, Reals, Symmetric({1,2}))", //
        "MatrixSymbol(a,{2,3},Reals,Symmetric({1,2}))", //
        "MatrixSymbol: Symmetry specification Symmetric({1,2}) is incompatible with expression "
            + "{2,3}.");
    // a 3rd argument which matches neither a domain nor a symmetry is reported as an invalid
    // symmetry, since WMA tries domain first and falls back to symmetry - confirmed by
    // MatrixSymbol("a5",{2,2},Foo) reporting an invalid SYMMETRY, not an invalid domain
    check("MatrixSymbol(a, {2,2}, foo)", //
        "MatrixSymbol(a,{2,2},foo)", //
        "MatrixSymbol: Invalid symmetry specification foo.");
    // Booleans is recognised as neither a domain nor a symmetry shape, so it is also reported
    // through the symmetry message, same as any other unrecognised bare symbol
    check("MatrixSymbol(a, {2,2}, Booleans)", //
        "MatrixSymbol(a,{2,2},Booleans)", //
        "MatrixSymbol: Invalid symmetry specification Booleans.");
    check("ArraySymbol(a, {})", //
        "ArraySymbol(a,{})", //
        "ArraySymbol: The list {} of dimensions for an array must have length 1.");
  }

  @Test
  public void testNonThreadableAttribute() {
    // confirmed against real Mathematica (2026-09-12): NHoldAll is there too, since the
    // dimension/domain/symmetry arguments are never evaluated numerically
    check("Attributes(MatrixSymbol)", //
        "{NHoldAll,NonThreadable,Protected}");
    check("Attributes(VectorSymbol)", //
        "{NHoldAll,NonThreadable,Protected}");
    check("Attributes(ArraySymbol)", //
        "{NHoldAll,NonThreadable,Protected}");
  }

  @Test
  public void testSymbolicDot() {
    check("a=MatrixSymbol(a,{m,n}); b=MatrixSymbol(b,{n,p}); v=VectorSymbol(v,n);", //
        "");
    // SymbolicIdentityArray({n}) is the n x n identity matrix
    check("SymbolicIdentityArray({m}).a", //
        "MatrixSymbol(a,{m,n})");
    check("a.SymbolicIdentityArray({n})", //
        "MatrixSymbol(a,{m,n})");
    check("SymbolicZerosArray({m,n,p}).MatrixSymbol(c,{p,r})", //
        "SymbolicZerosArray({m,n,r})");
    check("a.b", //
        "MatrixSymbol(a,{m,n}).MatrixSymbol(b,{n,p})");
    check("TensorDimensions(a.b)", //
        "{m,p}");
    check("TensorDimensions(a.v)", //
        "{m}");
    check("TensorRank(a.v)", //
        "1");
    // a symbolic Dot of incompatible shape stays unevaluated with no message - confirmed
    // against real Mathematica (2026-09-12)
    check("MatrixSymbol(c,{2,3}).MatrixSymbol(d,{2,3})", //
        "MatrixSymbol(c,{2,3}).MatrixSymbol(d,{2,3})");
  }

  @Test
  public void testSymbolicDimensions() {
    check("a=MatrixSymbol(a,{m,n}); s=MatrixSymbol(s,{n,n}); v=VectorSymbol(v,n);", //
        "");
    check("TensorDimensions(a+a)", //
        "{m,n}");
    check("TensorDimensions(2*a)", //
        "{m,n}");
    check("TensorDimensions(Sin(a))", //
        "{m,n}");
    check("TensorDimensions(Transpose(a))", //
        "{n,m}");
    check("TensorDimensions(Inverse(s))", //
        "{n,n}");
    check("TensorDimensions(TensorProduct(a,v))", //
        "{m,n,n}");
    check("TensorDimensions(Tr(s))", //
        "{}");
    // the identity array of {n1,...,nk} is the n1 x ... x nk x n1 x ... x nk array, which is the
    // shape Normal() builds as well
    check("TensorDimensions(SymbolicIdentityArray({2,2}))", //
        "{2,2,2,2}");
    check("TensorRank(SymbolicIdentityArray({2,2}))", //
        "4");
    check("Dimensions(Normal(SymbolicIdentityArray({2,3})))", //
        "{2,3,2,3}");
    check("TensorDimensions(x)", //
        "TensorDimensions(x)");
  }

  @Test
  public void testSymbolicTranspose() {
    check("a=MatrixSymbol(a,{m,n});", //
        "");
    // Transpose[Transpose[a]] does not cancel for a general object outside ArraySimplify
    check("Transpose(Transpose(a))", //
        "(MatrixSymbol(a,{m,n}))");
    check("Transpose(SymbolicZerosArray({m,n}))", //
        "SymbolicZerosArray({n,m})");
    check("Transpose(SymbolicOnesArray({m,n}))", //
        "SymbolicOnesArray({n,m})");
    check("Transpose(SymbolicIdentityArray({n}))", //
        "SymbolicIdentityArray({n})");
    check("Transpose(MatrixSymbol(q,{n,n},Reals,Symmetric({1,2})))", //
        "MatrixSymbol(q,{n,n},Reals,Symmetric({1,2}))");
    check("Transpose(MatrixSymbol(t,{n,n},Reals,Antisymmetric({1,2})))", //
        "-MatrixSymbol(t,{n,n},Reals,Antisymmetric({1,2}))");
    // conjugating a real array does nothing, so its conjugate transpose is its transpose
    check("ConjugateTranspose(MatrixSymbol(r,{m,n},Reals))", //
        "MatrixSymbol(r,{m,n},Reals)");
    check("Conjugate(MatrixSymbol(r,{m,n},Reals))", //
        "MatrixSymbol(r,{m,n},Reals)");
    check("Conjugate(a)", //
        "Conjugate(MatrixSymbol(a,{m,n}))");
    check("Conjugate(SymbolicOnesArray({m,n}))", //
        "SymbolicOnesArray({m,n})");
  }

  @Test
  public void testSymbolicMatrixFunctions() {
    check("s=MatrixSymbol(s,{n,n});", //
        "");
    // Inverse[Inverse[a]] does not cancel for a general object outside ArraySimplify
    check("Inverse(Inverse(s))", //
        "Inverse(Inverse(MatrixSymbol(s,{n,n})))");
    check("Inverse(SymbolicIdentityArray({n}))", //
        "SymbolicIdentityArray({n})");
    check("Det(SymbolicIdentityArray({n}))", //
        "1");
    check("Tr(SymbolicIdentityArray({n}))", //
        "n");
    check("Tr(SymbolicOnesArray({n,n}))", //
        "n");
    check("Tr(SymbolicZerosArray({n,n}))", //
        "0");
    check("MatrixPower(s, 0)", //
        "SymbolicIdentityArray({n})");
    check("MatrixPower(s, 1)", //
        "MatrixSymbol(s,{n,n})");
    check("MatrixPower(s, 3)", //
        "MatrixPower(MatrixSymbol(s,{n,n}),3)");
    // only a square matrix can be inverted, and a symbolic matrix knows its own shape
    check("Inverse(MatrixSymbol(c,{2,3}))", //
        "Inverse(MatrixSymbol(c,{2,3}))", //
        "Inverse: Argument MatrixSymbol(c,{2,3}) at position 1 is not a non-empty square matrix.");
    check("Det(MatrixSymbol(c,{2,3}))", //
        "Det(MatrixSymbol(c,{2,3}))", //
        "Det: Argument MatrixSymbol(c,{2,3}) at position 1 is not a non-empty square matrix.");
  }

  @Test
  public void testSymbolicArrayFunctionsWithoutArguments() {
    // Transpose(), Inverse(), ... stay unevaluated with an argument count message. Their
    // NonThreadable attribute still makes them array valued, so the symbolic array paths ask for
    // their dimensions - which have to be unknown instead of an IndexOutOfBoundsException
    check("Det(Transpose())", //
        "Det(Transpose())", //
        "Transpose: Transpose called with 0 arguments; 1 or 2 arguments are expected.");
    check("Det(ConjugateTranspose())", //
        "Det(ConjugateTranspose())");
    check("Det(Inverse())", //
        "Det(Inverse())", //
        "Inverse: Inverse called with 0 arguments; 1 argument is expected.");
    check("Tr(Transpose())", //
        "Tr(Transpose())");
    check("Inverse(Transpose())", //
        "Inverse(Transpose())");
    check("2*Transpose()", //
        "2*Transpose()");
    check("TensorRank(Transpose())", //
        "TensorRank(Transpose())");
    check("TensorDimensions(Inverse())", //
        "TensorDimensions(Inverse())");
    // the same for a call without arguments nested inside a valid Transpose, which is array valued
    // as well (\uF3C7 is the \[Transpose] glyph of the unevaluated Transpose)
    check("Det(Transpose(Dot()))", //
        "Det(Dot()\uF3C7)");
    check("Det(Transpose(Tr()))", //
        "Det(Tr()\uF3C7)");
  }

  @Test
  public void testSymbolicTensorProductArrayDot() {
    check("a=MatrixSymbol(a,{m,n});", //
        "");
    check("TensorProduct(SymbolicZerosArray({m,n}), a)", //
        "SymbolicZerosArray({m,n,m,n})");
    check("TensorProduct(MatrixSymbol(k,{k1,l}), SymbolicZerosArray({m,n,p}))", //
        "SymbolicZerosArray({k1,l,m,n,p})");
    check("TensorProduct(SymbolicOnesArray({m,n}), SymbolicOnesArray({p,q,r}))", //
        "SymbolicOnesArray({m,n,p,q,r})");
    check("ArrayDot(ArraySymbol(t,{m,p,q,r}), SymbolicIdentityArray({p,q,r}), 3)", //
        "ArraySymbol(t,{m,p,q,r})");
    check("ArrayDot(SymbolicIdentityArray({m,n}), ArraySymbol(t,{m,n,p}), 2)", //
        "ArraySymbol(t,{m,n,p})");
    check("ArrayDot(ArraySymbol(t,{k1,l,m,n}), SymbolicZerosArray({m,n,p}), 2)", //
        "SymbolicZerosArray({k1,l,p})");
    check("ArrayDot(a, MatrixSymbol(b,{n,p}), 1)", //
        "MatrixSymbol(a,{m,n}).MatrixSymbol(b,{n,p})");
  }

  @Test
  public void testSymbolicArrayNormal() {
    check("Normal(SymbolicZerosArray({2,2,2}))", //
        "{{{0,0},{0,0}},{{0,0},{0,0}}}");
    check("Normal(SymbolicOnesArray({2,3}))", //
        "{{1,1,1},{1,1,1}}");
    check("Normal(SymbolicDeltaProductArray({2,2,2,2},{{1,4},{2,3}}))", //
        "{{{{1,0},{0,0}},{{0,0},{1,0}}},{{{0,1},{0,0}},{{0,0},{0,1}}}}");
    check("IdentityMatrix(3) == Normal(SymbolicIdentityArray({3}))", //
        "True");
    // symbolic dimensions cannot be written out
    check("Normal(SymbolicZerosArray({m,n}))", //
        "SymbolicZerosArray({m,n})");
    check("Normal(SparseArray(SymbolicIdentityArray({3})))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");
    check("Normal(SparseArray(SymbolicOnesArray({2,2})))", //
        "{{1,1},{1,1}}");
  }

  @Test
  public void testSymbolicArrayArithmetic() {
    check("a=MatrixSymbol(a,{m,n}); b=MatrixSymbol(b,{m,n});", //
        "");
    // a - a is the zero array of the same shape, not the scalar 0
    check("a - a", //
        "SymbolicZerosArray({m,n})");
    check("0*a", //
        "SymbolicZerosArray({m,n})");
    check("a - a + 1", //
        "SymbolicOnesArray({m,n})");
    check("SymbolicZerosArray({m,n}) + 1", //
        "SymbolicOnesArray({m,n})");
    check("SymbolicOnesArray({m,n}) - 1", //
        "SymbolicZerosArray({m,n})");
    check("SymbolicZerosArray({m,n}) + a", //
        "MatrixSymbol(a,{m,n})");
    check("SymbolicZerosArray({m,n}) * a", //
        "SymbolicZerosArray({m,n})");
    check("SymbolicOnesArray({m,n}) * a", //
        "MatrixSymbol(a,{m,n})");
    check("SymbolicOnesArray({m,n})^7", //
        "SymbolicOnesArray({m,n})");
    check("SymbolicIdentityArray({m,n})^7", //
        "SymbolicIdentityArray({m,n})");
    check("2*a + 3*a", //
        "5*MatrixSymbol(a,{m,n})");
    check("a + b", //
        "MatrixSymbol(a,{m,n})+MatrixSymbol(b,{m,n})");
    // a summand of unknown rank may be an array of its own, so it is not folded into the array
    check("SymbolicOnesArray({m,n}) + x", //
        "x+SymbolicOnesArray({m,n})");
  }

  @Test
  public void testNonThreadable() {
    check("a=MatrixSymbol(a,{m,n}); b=MatrixSymbol(b,{m,n});", //
        "");
    // a symbolic array is not combined with the elements of an explicit list
    check("a + b + {1,2}", //
        "{1,2}+MatrixSymbol(a,{m,n})+MatrixSymbol(b,{m,n})");
    check("a + {1,2}", //
        "{1,2}+MatrixSymbol(a,{m,n})");
    check("Sin(a) + {1,2}", //
        "{1,2}+Sin(MatrixSymbol(a,{m,n}))");
    // confirmed against real Mathematica (2026-09-12): Dot does NOT carry NonThreadable
    check("Attributes(Dot)", //
        "{Flat,OneIdentity,Protected}");
    check("Attributes(Transpose)", //
        "{NonThreadable,Protected}");
    // the attribute can be set on any symbol
    check("SetAttributes(nonScalar, NonThreadable); nonScalar(1) + {1,2}", //
        "{1,2}+nonscalar(1)");
    check("ClearAttributes(nonScalar, NonThreadable); nonScalar(1) + {1,2}", //
        "{1+nonscalar(1),2+nonscalar(1)}");
    // ordinary list arithmetic is unaffected
    check("{1,2}+{3,4}", //
        "{4,6}");
    check("Sin({1,2})", //
        "{Sin(1),Sin(2)}");
  }

  @Test
  public void testNonThreadablePartialThreading() {
    // a non-threadable argument of Plus or Times is kept apart, and
    // the remaining arguments are still threaded over the list
    check("SetAttributes(ntf, NonThreadable);Sin(ntf(1, 2)) + Sin(g(1, 2)) + {1, 2, 3}", //
        "{1+Sin(g(1,2)),2+Sin(g(1,2)),3+Sin(g(1,2))}+Sin(ntf(1,2))");
    check("ntf(1)*{1,2,3}*y", //
        "{y,2*y,3*y}*ntf(1)");
    check("ntf(1)+{1,2}+{3,4}", //
        "{4,6}+ntf(1)");
    check("MatrixSymbol(a,{2,2})+x+{1,2}", //
        "{1+x,2+x}+MatrixSymbol(a,{2,2})");
    // lists which cannot be combined with each other stay as they are
    check("ntf(1)+{1,2}+{1,2,3}", //
        "{1,2}+{1,2,3}+ntf(1)", //
        "Thread: Objects of unequal length in {1,2}+{1,2,3} cannot be combined.");
    // the arguments are only regrouped and reordered for a Flat and Orderless head; any other
    // Listable head keeps its argument sequence untouched
    check("SetAttributes(hl, Listable); hl(ntf(1),{1,2},{3,4})", //
        "hl(ntf(1),{1,2},{3,4})");
    check("SetAttributes(hlf, {Listable, Flat}); hlf(ntf(1),x,{1,2})", //
        "hlf(ntf(1),x,{1,2})");
  }

  @Test
  public void testDotThreading() {
    // confirmed against the NonThreadable reference page itself (2026-09-12): Dot and ArrayDot
    // carry neither NonThreadable nor Listable, so a Dot of two ORDINARY symbols threads over a
    // list like any other expression -
    check("plainx.plainy + {1,2}", //
        "{1+plainx.plainy,2+plainx.plainy}");
    // - but a Dot of array-valued arguments is still non-threadable, because its arguments are,
    // even though Dot itself is not
    check("u=VectorSymbol(u,n); v=VectorSymbol(v,n); aa=MatrixSymbol(aa,{n,n});", //
        "");
    check("u.v + {1,2}", //
        "VectorSymbol(u,n).VectorSymbol(v,n)+{1,2}");
    check("aa.v + {1,2}", //
        "MatrixSymbol(aa,{n,n}).VectorSymbol(v,n)+{1,2}");
    check("ArrayDot(u,v,1) + {1,2}", //
        "VectorSymbol(u,n).VectorSymbol(v,n)+{1,2}");
  }

  @Test
  public void testArrayDerivative() {
    check(
        "a=MatrixSymbol(a,{m,n}); s=MatrixSymbol(s,{n,n}); u=VectorSymbol(u,n); "
            + "v=VectorSymbol(v,n);", //
        "");
    check("D(v, v)", //
        "SymbolicIdentityArray({n})");
    check("D(v.v, v)", //
        "2*VectorSymbol(v,n)");
    check("D(u.v, v)", //
        "VectorSymbol(u,n)");
    check("D(a.v, v)", //
        "MatrixSymbol(a,{m,n})");
    // component (j,c) of D(v.s, v) is s[c,j]: the result has the dimensions of v.s followed by
    // those of v, which is the transpose of s
    check("D(v.s, v)", //
        "MatrixSymbol(s,{n,n})");
    check("D(v.s.v, v)", //
        "MatrixSymbol(s,{n,n}).VectorSymbol(v,n)+VectorSymbol(v,n).MatrixSymbol(s,{n,n})");
    check("D(3*v.v + 1, v)", //
        "6*VectorSymbol(v,n)");
    check("D(Total(v), v)", //
        "SymbolicOnesArray({n})");
    check("D(Mean(v), v)", //
        "SymbolicOnesArray({n})/n");
    check("D(Tr(s), s)", //
        "SymbolicIdentityArray({n})");
    check("D(Det(s), s)", //
        "Det(MatrixSymbol(s,{n,n}))*Inverse(MatrixSymbol(s,{n,n}))");
    //  is the postfix Transpose operator
    check("D(Transpose(a), a)", //
        "SymbolicIdentityArray({m,n})");
    check("D(Norm(VectorSymbol(w,n,Reals)), VectorSymbol(w,n,Reals))", //
        "VectorSymbol(w,n,Reals)/Norm(VectorSymbol(w,n,Reals))");
    // the derivative of a constant has the shape of the function followed by that of the variable
    check("D(a.MatrixSymbol(b,{n,p}), x)", //
        "SymbolicZerosArray({m,p})");
    check("D(SymbolicOnesArray({b,c}), MatrixSymbol(mm,{2,2}))", //
        "SymbolicZerosArray({b,c,2,2})");
    // an unsupported derivative stays unevaluated instead of answering a wrong scalar
    check("D(Sin(v), v)", //
        "D(Sin(VectorSymbol(v,n)),VectorSymbol(v,n))");
    // an expression which mentions no symbolic array is read as a scalar
    check("D(f(x), MatrixSymbol(mm,{2,2}))", //
        "SymbolicZerosArray({2,2})");
  }

  @Test
  public void testArrayValuedDerivativeInScalar() {
    // the product rule of a Dot has to keep the order of its factors
    check("D(f(x).g(x), x)", //
        "f(x).g'(x)+f'(x).g(x)");
    check("D(Inverse(f(x)), x)", //
        "-Inverse(f(x)).f'(x).Inverse(f(x))");
    check("D(Tr(f(x)), x)", //
        "Tr(f'(x))");
    check("D(Det(f(x)), x)", //
        "ArrayDot(Adjugate(f(x)),f'(x),2)");
  }

  @Test
  public void testElementArrayDomains() {
    // the component domain defaults to Complexes
    check("Matrices({2,3})", //
        "Matrices({2,3},Complexes,{})");
    check("Vectors(3)", //
        "Vectors(3,Complexes)");
    check("Matrices({2,3,4})", //
        "Matrices({2,3,4})", //
        "Matrices: The list {2,3,4} of dimensions for a matrix must have length 2.");

    check("Element(MatrixSymbol(a,{2,3}), Matrices({2,3}))", //
        "True");
    check("Element(MatrixSymbol(a,{2,3}), Matrices({3,3}))", //
        "False");
    check("Element(MatrixSymbol(a,{2,3},Reals), Matrices({2,3},Reals))", //
        "True");
    // a complex valued matrix is not known to be real
    check("Element(MatrixSymbol(a,{2,3}), Matrices({2,3},Reals))", //
        "MatrixSymbol(a,{2,3})∈Matrices({2,3},Reals,{})");
    check("Element(VectorSymbol(v,3), Vectors(3))", //
        "True");
    check("Element(SymbolicIdentityArray({3}), Matrices({3,3},Integers))", //
        "True");
    check("Element({1,Pi,I}, Vectors(3,Complexes))", //
        "True");
    check("Element({1,Pi,I}, Vectors(3,Reals))", //
        "False");
    check("Element({1,Pi}, Vectors(3))", //
        "False");
    check("Element(Indexed(MatrixSymbol(a,{2,2},Reals),{1,2}), Reals)", //
        "True");
    check("Element(Indexed(MatrixSymbol(a,{2,2}),{1,2}), Reals)", //
        "Indexed(MatrixSymbol(a,{2,2}),{1,2})∈Reals");
  }

  @Test
  public void testIndexedSymbolicArray() {
    check("Indexed(SymbolicIdentityArray({n}),{i,j})", //
        "KroneckerDelta(i,j)");
    check("Indexed(SymbolicZerosArray({n,n}),{i,j})", //
        "0");
    check("Indexed(SymbolicOnesArray({n,n}),{i,j})", //
        "1");
    check("Indexed(SymbolicDeltaProductArray({2,2,2,2},{{1,4},{2,3}}),{i,j,k,l})", //
        "KroneckerDelta(i,l)*KroneckerDelta(j,k)");
    // a component of a symbolic array object is the component representation itself
    check("Indexed(MatrixSymbol(a,{2,2}),{1,2})", //
        "Indexed(MatrixSymbol(a,{2,2}),{1,2})");
  }

  @Test
  public void testTensorSymmetryAssumption() {
    // the symmetry is part of the domain and must survive being stored as an assumption
    check("$Assumptions = Element(m, Matrices({4,4}, Reals, Symmetric({1,2})));", //
        "");
    check("TensorSymmetry(m)", //
        "Symmetric({1,2})");
    check("TensorRank(m)", //
        "2");
    check("$Assumptions = Element(q, Matrices({4,4}, Reals));", //
        "");
    check("TensorSymmetry(q)", //
        "{}");
    check("$Assumptions=True;", //
        "");
  }

  @Test
  public void testArraySimplify() {
    check("s=MatrixSymbol(s,{n,n}); t=MatrixSymbol(t,{n,n}); w=VectorSymbol(w,n);", //
        "");
    check("ArraySimplify(Transpose(Transpose(s)))", //
        "MatrixSymbol(s,{n,n})");
    check("ArraySimplify(Inverse(Inverse(s)))", //
        "MatrixSymbol(s,{n,n})");
    check("ArraySimplify(Det(2*s)/Det(s))", //
        "2^n");
    check("ArraySimplify(Det(Transpose(s)))", //
        "Det(MatrixSymbol(s,{n,n}))");
    check("ArraySimplify(Det(Inverse(s)))", //
        "1/Det(MatrixSymbol(s,{n,n}))");
    check("ArraySimplify(Det(s.t))", //
        "Det(MatrixSymbol(s,{n,n}))*Det(MatrixSymbol(t,{n,n}))");
    check("ArraySimplify(Tr(Transpose(s)))", //
        "Tr(MatrixSymbol(s,{n,n}))");
    check("ArraySimplify(Tr(s+t))", //
        "Tr(MatrixSymbol(s,{n,n}))+Tr(MatrixSymbol(t,{n,n}))");
    check("ArraySimplify(Tr(3*s))", //
        "3*Tr(MatrixSymbol(s,{n,n}))");
    check("ArraySimplify(s.Inverse(s))", //
        "SymbolicIdentityArray({n})");
    check("ArraySimplify(s.SymbolicIdentityArray({n}).t)", //
        "MatrixSymbol(s,{n,n}).MatrixSymbol(t,{n,n})");
    // a vector valued product is written in the column form
    check("ArraySimplify(w.Transpose(s))", //
        "MatrixSymbol(s,{n,n}).VectorSymbol(w,n)");
    check("ArraySimplify(s.(2*t))", //
        "2*MatrixSymbol(s,{n,n}).MatrixSymbol(t,{n,n})");
  }

  @Test
  public void testArrayExpand() {
    check(
        "s=MatrixSymbol(s,{n,n}); t=MatrixSymbol(t,{n,n}); u=MatrixSymbol(u,{n,n}); "
            + "w=VectorSymbol(w,n);", //
        "");
    check("ArrayExpand(s.(t+u))", //
        "MatrixSymbol(s,{n,n}).MatrixSymbol(t,{n,n})+MatrixSymbol(s,{n,n}).MatrixSymbol(u,{n,n})");
    check("ArrayExpand((s+t).w)", //
        "MatrixSymbol(s,{n,n}).VectorSymbol(w,n)+MatrixSymbol(t,{n,n}).VectorSymbol(w,n)");
    check("ArrayExpand(Inverse(s.t))", //
        "Inverse(MatrixSymbol(t,{n,n})).Inverse(MatrixSymbol(s,{n,n}))");
  }

  @Test
  public void testComponentExpand() {
    // confirmed against real Mathematica (2026-09-12): every Indexed(...) head is the COMPLETE
    // original array expression, not a bare name, and a declared symmetry is NOT folded into the
    // components at all - an Antisymmetric matrix still gets one plain Indexed entry per index
    // pair, with no sign flip and no zeroed diagonal
    check("ComponentExpand(VectorSymbol(vname,3))", //
        "{Indexed(VectorSymbol(vname,3),{1}),Indexed(VectorSymbol(vname,3),{2}),Indexed(VectorSymbol(vname,3),{\n" //
            + "3})}");
    check("ComponentExpand(MatrixSymbol(g,{2,2}))", //
        "{{Indexed(MatrixSymbol(g,{2,2}),{1,1}),Indexed(MatrixSymbol(g,{2,2}),{1,2})},{Indexed(MatrixSymbol(g,{2,2}),{\n" //
            + "2,1}),Indexed(MatrixSymbol(g,{2,2}),{2,2})}}");
    check("ComponentExpand(Det(MatrixSymbol(g,{2,2})))", //
        "-Indexed(MatrixSymbol(g,{2,2}),{1,2})*Indexed(MatrixSymbol(g,{2,2}),{2,1})+Indexed(MatrixSymbol(g,{2,2}),{\n" //
            + "1,1})*Indexed(MatrixSymbol(g,{2,2}),{2,2})");
    check("ComponentExpand(SymbolicIdentityArray({2,2}))", //
        "{{{{1,0},{0,0}},{{0,1},{0,0}}},{{{0,0},{1,0}},{{0,0},{0,1}}}}");
    check("ComponentExpand(MatrixSymbol(q,{2,2},Reals,Symmetric({1,2})))", //
        "{{Indexed(MatrixSymbol(q,{2,2},Reals,Symmetric({1,2})),{1,1}),Indexed(MatrixSymbol(q,{2,2},Reals,Symmetric({1,2})),{\n" //
            + "1,2})},{Indexed(MatrixSymbol(q,{2,2},Reals,Symmetric({1,2})),{2,1}),Indexed(MatrixSymbol(q,{2,2},Reals,Symmetric({1,2})),{\n" //
            + "2,2})}}");
    check("ComponentExpand(MatrixSymbol(q,{2,2},Reals,Antisymmetric({1,2})))", //
        "{{Indexed(MatrixSymbol(q,{2,2},Reals,Antisymmetric({1,2})),{1,1}),Indexed(MatrixSymbol(q,{2,2},Reals,Antisymmetric({1,2})),{\n" //
            + "1,2})},{Indexed(MatrixSymbol(q,{2,2},Reals,Antisymmetric({1,2})),{2,1}),Indexed(MatrixSymbol(q,{2,2},Reals,Antisymmetric({1,2})),{\n" //
            + "2,2})}}");
    // symbolic dimensions cannot be written out in components
    check("ComponentExpand(MatrixSymbol(g,{m,n}))", //
        "MatrixSymbol(g,{m,n})");
  }

  @Test
  public void testOneArgumentAndScalarDimensionForms() {
    // from the MatrixSymbol, VectorSymbol and ArraySymbol reference pages: the one-argument forms
    // have unknown dimensions, MatrixSymbol(a, m) is square and ArraySymbol(a, m) is a vector
    check("MatrixSymbol(a)", //
        "MatrixSymbol(a)");
    check("TensorRank(MatrixSymbol(a))", //
        "2");
    check("TensorRank(VectorSymbol(a))", //
        "1");
    check("ArraySymbol(a)+b+{1,2}", //
        "ArraySymbol(a)+{1+b,2+b}");
    check("MatrixSymbol(a,m)", //
        "MatrixSymbol(a,{m,m})");
    check("TensorDimensions(MatrixSymbol(a,m))", //
        "{m,m}");
    check("TensorDimensions(ArraySymbol(a,m))", //
        "{m}");
    check("MatrixSymbol(a,0)", //
        "MatrixSymbol(a,0)");
    check("SetAttributes(ntx, NonThreadable); ntx+y+{{1,2},{3,4}}", //
        "ntx+{{1+y,2+y},{3+y,4+y}}");
  }

  @Test
  public void testArrayDerivativeReferencePages() {
    check("D(Tr(MatrixSymbol(a,{m,n})),MatrixSymbol(a,{m,n}))", //
        "SymbolicDeltaProductArray({m,n},{{1,2}})");
    check("D(Tr(ArraySymbol(a,{m,n,p})),ArraySymbol(a,{m,n,p}))", //
        "SymbolicDeltaProductArray({m,n,p},{{1,2,3}})");
    // Total sums over the first level only
    check("D(Total(ArraySymbol(a,{m,n,p})),ArraySymbol(a,{m,n,p}))", //
        "SymbolicDeltaProductArray({n,p,m,n,p},{{1,4},{2,5}})");
    check("D(Mean(MatrixSymbol(a,{m,n})),MatrixSymbol(a,{m,n}))", //
        "SymbolicDeltaProductArray({n,m,n},{{1,3}})/m");
    // Transpose(a, k) cycles the levels, i.e. Transpose(a, RotateLeft(Range(3), 2))
    check("D(Transpose(ArraySymbol(a,{m,n,p}),2),ArraySymbol(a,{m,n,p}))", //
        "Transpose(SymbolicIdentityArray({m,n,p}),{3,1,2,4,5,6})");
    check("D(Transpose(ArraySymbol(a,{m,n,p}),{2,3,1}),ArraySymbol(a,{m,n,p}))", //
        "Transpose(SymbolicIdentityArray({m,n,p}),{2,3,1,4,5,6})");
    // confirmed against real Mathematica (2026-09-13), also for a non-square matrix:
    // -Inverse[a] . Transpose[SymbolicIdentityArray[{m,n}] . Inverse[a], 2]
    check("D(Inverse(MatrixSymbol(a,{m,n})),MatrixSymbol(a,{m,n}))", //
        "-Inverse(MatrixSymbol(a,{m,n})).Transpose(SymbolicIdentityArray({m,n}).Inverse(MatrixSymbol(a,{m,n})),\n" //
            + "2)");
    check("D(Inverse(MatrixSymbol(s,{n,n})),MatrixSymbol(s,{n,n}))", //
        "-Inverse(MatrixSymbol(s,{n,n})).Transpose(SymbolicIdentityArray({n,n}).Inverse(MatrixSymbol(s,{n,n})),\n" //
            + "2)");
    // the same formula checked componentwise on an explicit 2x2 matrix
    check(
        "inv = Inverse({{p,q},{r,t}}); Simplify(-inv.Transpose(Normal(SymbolicIdentityArray({2,2})).inv, 2) - Transpose(Table(D(inv, {{p,q},{r,t}}[[k,l]]), {k,1,2},{l,1,2}), {3,4,1,2}))", //
        "{{{{0,0},{0,0}},{{0,0},{0,0}}},{{{0,0},{0,0}},{{0,0},{0,0}}}}");
    check("D(Norm(MatrixSymbol(a,{m,n},Reals),\"Frobenius\"),MatrixSymbol(a,{m,n},Reals))", //
        "MatrixSymbol(a,{m,n},Reals)/Norm(MatrixSymbol(a,{m,n},Reals),Frobenius)");
    // confirmed against real Mathematica (2026-09-13), including the order of the two terms:
    // a[x] . a'[x] + a'[x] . a[x]
    check("D(MatrixSymbol(a,{m,n})[x].MatrixSymbol(a,{m,n})[x],x)", //
        "MatrixSymbol(a,{m,n})[x].Derivative(1)[MatrixSymbol(a,{m,n})][x]+Derivative(1)[MatrixSymbol(a,{m,n})][x].MatrixSymbol(a,{m,n})[x]");
    // confirmed against real Mathematica (2026-09-13):
    // ArrayDot[Transpose[Adjugate[a[x]]], Derivative[1][a][x], 2]
    check("D(Det(MatrixSymbol(a,{m,n})[x]),x)", //
        "ArrayDot(Adjugate(MatrixSymbol(a,{m,n})[x]),Derivative(1)[MatrixSymbol(a,{m,n})][x],\n" //
            + "2)");
    // Jacobi's formula checked on an explicit 2x2 matrix of functions
    check(
        "m2 = {{p(x), q(x)}, {r(x), t(x)}}; Simplify(ArrayDot(Transpose(Adjugate(m2)), D(m2, x), 2) - D(Det(m2), x))", //
        "0");
    check("D(MatrixSymbol(a,{m,n})[x^2],x)", //
        "2*x*Derivative(1)[MatrixSymbol(a,{m,n})][x^2]");
    check("D(Mean(VectorSymbol(v,n)[x]),x)", //
        "Mean(Derivative(1)[VectorSymbol(v,n)][x])");
  }

  @Test
  public void testTransposeCyclic() {
    // Transpose(a, k) is Transpose(a, RotateLeft(Range(ArrayDepth(a)), k))
    check("Transpose({{{1,2},{3,4}},{{5,6},{7,8}}}, 1)", //
        "{{{1,3},{5,7}},{{2,4},{6,8}}}");
    check("Transpose(Array(f, {2, 3, 4}), 1) === Transpose(Array(f, {2, 3, 4}), {2, 3, 1})", //
        "True");
    check("Dimensions(Transpose(Array(f, {2, 3, 4, 5}), 2))", //
        "{4,5,2,3}");
    check("Transpose(Array(f, {2, 3, 4, 5}), -2) === Transpose(Array(f, {2, 3, 4, 5}), 2)", //
        "True");
    check("Transpose({1, 2, 3}, 1)", //
        "{1,2,3}");
    check("TensorDimensions(Transpose(ArraySymbol(a, {j, k, l, mm}), 3))", //
        "{k,l,mm,j}");
  }

  @Test
  public void testArrayDerivativeStatistics() {
    check("D(Moment(VectorSymbol(v,n),r),VectorSymbol(v,n))", //
        "r/(n*VectorSymbol(v,n)^(1-r))");
    check("D(CentralMoment(VectorSymbol(v,n),r),VectorSymbol(v,n))", //
        "(r*(-Mean((-Mean(VectorSymbol(v,n))+VectorSymbol(v,n))^(-1+r))+(-Mean(VectorSymbol(v,n))+VectorSymbol(v,n))^(-\n" //
            + "1+r)))/n");
    check("D(Variance(VectorSymbol(v,n,Reals)),VectorSymbol(v,n,Reals))", //
        "(2*(-Mean(VectorSymbol(v,n,Reals))+VectorSymbol(v,n,Reals)))/(-1+n)");
    // Variance and StandardDeviation involve Abs for complex components
    check("D(Variance(VectorSymbol(v,n)),VectorSymbol(v,n))", //
        "D(Variance(VectorSymbol(v,n)),VectorSymbol(v,n))");
    check("D(StandardDeviation(VectorSymbol(v,n,Reals)),VectorSymbol(v,n,Reals))", //
        "(-Mean(VectorSymbol(v,n,Reals))+VectorSymbol(v,n,Reals))/((-1+n)*StandardDeviation(VectorSymbol(v,n,Reals)))");
  }

  @Test
  public void testArrayDerivativeDotChainRule() {
    check(
        "D((VectorSymbol(y,n)-MatrixSymbol(x,{n,k}).VectorSymbol(b,k)).(VectorSymbol(y,n)-MatrixSymbol(x,{n,k}).VectorSymbol(b,k)),VectorSymbol(b,k))", //
        "2*(-MatrixSymbol(x,{n,k}).VectorSymbol(b,k)+VectorSymbol(y,n)).(-MatrixSymbol(x,{n,k}))");
    check(
        "D(VectorSymbol(u,n).MatrixSymbol(s,{n,n}).(MatrixSymbol(x,{n,k}).VectorSymbol(b,k)),VectorSymbol(b,k))", //
        "VectorSymbol(u,n).MatrixSymbol(s,{n,n}).MatrixSymbol(x,{n,k})");
    check(
        "D((VectorSymbol(y,n)-MatrixSymbol(x,{n,k}).VectorSymbol(b,k)).MatrixSymbol(s,{n,m}),VectorSymbol(b,k))", //
        "MatrixSymbol(s,{n,m}).(-MatrixSymbol(x,{n,k}))");
    // a vector valued chain starting with the variable has the shape {m, n}
    check("D(VectorSymbol(v,n).MatrixSymbol(s,{n,m}),VectorSymbol(v,n))", //
        "MatrixSymbol(s,{n,m})");
    check("D(MatrixSymbol(s,{m,n}).VectorSymbol(v,n),VectorSymbol(v,n))", //
        "MatrixSymbol(s,{m,n})");
    // the variable inside the flattened chain x.b.s is not supported
    check("D((MatrixSymbol(x,{n,k}).VectorSymbol(b,k)).MatrixSymbol(s,{n,n}),VectorSymbol(b,k))", //
        "D(MatrixSymbol(x,{n,k}).VectorSymbol(b,k).MatrixSymbol(s,{n,n}),VectorSymbol(b,k))");
  }

  @Test
  public void testArraySimplifyFactorsDotChains() {
    check("ArraySimplify(a.b+2*a.c)", //
        "a.(b+2*c)");
    check("ArraySimplify(b.a+2*c.a)", //
        "(b+2*c).a");
    check("ArraySimplify(a.b+2*c.d)", //
        "a.b+2*c.d");
  }

  @Test
  public void testComponentExpandAssumptions() {
    check("ComponentExpand(Det(a), Element(a, Matrices({2, 2})))", //
        "-Indexed(a,{1,2})*Indexed(a,{2,1})+Indexed(a,{1,1})*Indexed(a,{2,2})");
    check("ComponentExpand(v.v, Element(v, Vectors(3)))", //
        "Indexed(v,{1})^2+Indexed(v,{2})^2+Indexed(v,{3})^2");
    check("ComponentExpand(v.v, Assumptions -> Element(v, Vectors(3)))", //
        "Indexed(v,{1})^2+Indexed(v,{2})^2+Indexed(v,{3})^2");
    check("ComponentExpand(v.v)", //
        "v.v");
  }
}
