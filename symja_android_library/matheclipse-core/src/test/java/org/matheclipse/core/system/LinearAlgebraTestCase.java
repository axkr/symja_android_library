package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.apfloat.Apint;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/** Tests built-in functions */
public class LinearAlgebraTestCase extends ExprEvaluatorTestCase {


  @Test
  public void testAdjugate() {
    check("Adjugate({{E^5, 1, 3 - 2*I}, {1 + I, Pi/2, 5}, {0, 1, -4}})", //
        "{{-5-2*Pi,7-I*2,5+(-3/2+I)*Pi},\n"//
            + " {4+I*4,-4*E^5,5+I-5*E^5},\n"//
            + " {1+I,-E^5,-1-I+1/2*E^5*Pi}}");
    // https://en.wikipedia.org/wiki/Adjugate_matrix
    check("Adjugate({{-3,2,-5},\n" //
        + " {-1,0,-2}," //
        + " {3,-4,1}})", //
        "{{-8,18,-4},\n" //
            + " {-5,12,-1},\n" //
            + " {4,-6,2}}");
    check("Adjugate({{-3.0,2,-5.1},\n" //
        + " {-1,0,-2}," //
        + " {3,-4,1}})", //
        "{{-8.0,18.4,-4.0},\n"//
            + " {-5.0,12.3,-0.9},\n"//
            + " {4.0,-6.0,2.0}}");
    check("Adjugate({{5, 4}, {4, 11}})", //
        "{{11,-4},\n" //
            + " {-4,5}}");
    check("Adjugate({{5, 4}, {4, 11.0}})", //
        "{{11.0,-4.0},\n"//
            + " {-4.0,5.0}}");
  }

  @Test
  public void testAdjugateOfSingularMatrix() {
    // the transposed matrix of the cofactors, also for a singular matrix
    check("Adjugate({{3, 9}, {1, 3}})", //
        "{{3,-9},\n" //
            + " {-1,3}}");
    check("Adjugate({{2, 4, 6}, {1, 2, 3}, {0, 5, 1}})", //
        "{{-13,26,0},\n" //
            + " {-1,2,0},\n" //
            + " {5,-10,0}}");
    check("Adjugate({{0, 0}, {0, 0}})", //
        "{{0,0},\n" //
            + " {0,0}}");
    // a singular machine matrix from its singular value decomposition
    check("Chop(Adjugate({{3.0, 9.0}, {1.0, 3.0}}) - {{3, -9}, {-1, 3}})", //
        "{{0,0},{0,0}}");
    check("Chop(Adjugate({{2.0, 4, 6}, {1, 2, 3}, {0, 5, 1}}) - {{-13,26,0},{-1,2,0},{5,-10,0}})", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
  }

  @Test
  public void testModulusOption() {
    // Inverse
    check("Inverse({{1,2},{3,4}}, Modulus->5)", //
        "{{3,1},\n" //
            + " {4,2}}");
    // Mod() doesn't preserve the matrix output format, so this prints on one line
    check("Mod(Inverse({{1,2},{3,4}}, Modulus->5).{{1,2},{3,4}}, 5)", //
        "{{1,0},{0,1}}");
    // Inverse: {{1,2},{2,4}} is not invertible modulo 5.
    check("Inverse({{1,2},{2,4}}, Modulus->5)", //
        "Inverse(\n" //
            + "{{1,2},\n" //
            + " {2,4}},Modulus->5)");

    // Det works for a composite modulus too, because the determinant is computed exactly first
    check("Det({{1,2},{3,4}}, Modulus->5)", //
        "3");
    check("Det({{1,2},{3,4}}, Modulus->6)", //
        "4");
    check("Det({{1,2,3},{4,5,6},{7,8,10}}, Modulus->7)", //
        "4");

    // MatrixRank
    check("MatrixRank({{1,2},{2,4}}, Modulus->5)", //
        "1");
    check("MatrixRank({{1,2},{3,4}}, Modulus->5)", //
        "2");
    check("MatrixRank({{1,2},{3,4}}, Modulus->2)", //
        "1");

    // NullSpace
    check("NullSpace({{1,2},{2,4}}, Modulus->5)", //
        "{{3,1}}");
    check("Mod({{1,2},{2,4}}.First(NullSpace({{1,2},{2,4}}, Modulus->5)), 5)", //
        "{0,0}");
    check("NullSpace({{1,2},{3,4}}, Modulus->5)", //
        "{}");
    check("NullSpace({{1,2,3},{4,5,6},{7,8,9}}, Modulus->5)", //
        "{{1,3,1}}");

    // LinearSolve
    check("LinearSolve({{1,2},{3,4}},{1,2}, Modulus->7)", //
        "{0,4}");
    check("Mod({{1,2},{3,4}}.LinearSolve({{1,2},{3,4}},{1,2}, Modulus->7), 7)", //
        "{1,2}");
    // free variables are set to 0
    check("LinearSolve({{1,2},{2,4}},{1,2}, Modulus->5)", //
        "{1,0}");
    // LinearSolve: Linear equation encountered that has no solution.
    check("LinearSolve({{1,2},{2,4}},{1,3}, Modulus->5)", //
        "LinearSolve(\n" //
            + "{{1,2},\n" //
            + " {2,4}},{1,3},Modulus->5)");
    // the message is LinearSolve::nosol, so a package can switch it off by that name
    check(
        "Off(LinearSolve::nosol); u=LinearSolve({{1,2},{2,4}},{1,3}, Modulus->5); "
            + "On(LinearSolve::nosol); Head(u)", //
        "LinearSolve");
    check("Check(LinearSolve({{1,2},{2,4}},{1,3}, Modulus->5), failed, LinearSolve::nosol)", //
        "failed");

    // a matrix right hand side: one solution for each column
    check("LinearSolve({{5,2},{3,7}},{{1,0},{0,1}}, Modulus->17)", //
        "{{2,14},{4,16}}");
    check("Mod({{5,2},{3,7}}.LinearSolve({{5,2},{3,7}},{{4,9},{6,2}}, Modulus->17), 17)", //
        "{{4,9},{6,2}}");
    check("LinearSolve({{1,3,0},{0,1,2}},{{2,5},{1,4}}, Modulus->11)", //
        "{{10,4},{1,4},{0,0}}");
    // LinearSolve: Linear equation encountered that has no solution.
    check("LinearSolve({{1,2},{2,4}},{{1,1},{2,3}}, Modulus->5)", //
        "LinearSolve(\n" //
            + "{{1,2},\n" //
            + " {2,4}},{{1,1},{2,3}},Modulus->5)");

    // a LinearSolveFunction modulo 13
    check("f=LinearSolve({{4,1},{2,3}}, Modulus->13); {Head(f), f({1,0}), "
        + "Mod({{4,1},{2,3}}.f({{1,2},{3,4}}), 13)}", //
        "{LinearSolveFunction,{12,5},{{1,2},{3,4}}}");
    // LinearSolve: Coefficient matrix and target vector or matrix do not have the same dimensions.
    check("f=LinearSolve({{4,1},{2,3}}, Modulus->13); "
        + "Check(f({1,2,3}), failed, LinearSolve::lslc)", //
        "failed");
    // LinearSolve: Matrix {{2,4},{1,2}} is singular.
    check("LinearSolve({{2,4},{1,2}}, Modulus->7)", //
        "LinearSolve(\n" //
            + "{{2,4},\n" //
            + " {1,2}},Modulus->7)");

    // a composite modulus is only supported as long as every pivot is invertible; a Howell form
    // would be needed otherwise
    // LinearSolve: {{2,4},{1,3}} is not invertible modulo 6.
    check("LinearSolve({{2,4},{1,3}},{2,1}, Modulus->6)", //
        "LinearSolve(\n" //
            + "{{2,4},\n" //
            + " {1,3}},{2,1},Modulus->6)");

    // RowReduce converts rational entries like the other functions
    check("RowReduce({{1,1/2},{3,1}}, Modulus->5)", //
        "{{1,0},{0,1}}");
    check("RowReduce({{1,0,4},{2,0,3},{2,1,2}}, Modulus->5)", //
        "{{1,0,4},{0,1,4},{0,0,0}}");
    // the denominator 5 isn't invertible modulo 5
    check("RowReduce({{1,1/5},{3,1}}, Modulus->5)", //
        "RowReduce(\n" //
            + "{{1,1/5},\n" //
            + " {3,1}},Modulus->5)");
    check("RowReduce({{1,x},{3,1}}, Modulus->5)", //
        "RowReduce(\n" //
            + "{{1,x},\n" //
            + " {3,1}},Modulus->5)");
    // RowReduce: {{1,2},{3,4}} is not invertible modulo 6.
    check("RowReduce({{1,2},{3,4}}, Modulus->6)", //
        "RowReduce(\n" //
            + "{{1,2},\n" //
            + " {3,4}},Modulus->6)");

    // without the option nothing changes
    check("Inverse({{1,2},{3,4}})", //
        "{{-2,1},\n" //
            + " {3/2,-1/2}}");
    check("Det({{1,2},{3,4}})", //
        "-2");
    check("NullSpace({{1,2},{2,4}})", //
        "{{-2,1}}");
  }

  @Test
  public void testLatticeReduce() {
    check("LatticeReduce({{1,2},{3,4}})", //
        "{{1,0},\n" //
            + " {0,2}}");
    check("LatticeReduce({{1,1,1},{-1,0,2},{3,5,6}})", //
        "{{0,1,0},\n" //
            + " {1,0,1},\n" //
            + " {-1,0,2}}");

    // the reduced basis spans the same lattice, so the determinant is preserved up to the sign
    check("Det(LatticeReduce({{201,37},{1648,297}}))", //
        "-1279");
    check("Det({{201,37},{1648,297}})", //
        "-1279");

    // linearly dependent rows produce a basis of the lattice they span
    check("LatticeReduce({{1,2},{2,4}})", //
        "{{1,2}}");
    check("LatticeReduce({{1,2},{2,4},{3,5}})", //
        "{{1,0},\n" //
            + " {0,1}}");
    // zero rows are dropped
    check("LatticeReduce({{0,0},{1,0}})", //
        "{{1,0}}");
    check("LatticeReduce({{0,0},{0,0}})", //
        "{}");
    check("LatticeReduce({})", //
        "{}");

    // rational entries are scaled to integers and back
    check("LatticeReduce({{1/2,1},{1,3/2}})", //
        "{{0,-1/2},\n" //
            + " {1/2,0}}");

    // LatticeReduce: Argument {{1,2},{3}} at position 1 is not a non-empty rectangular matrix.
    check("LatticeReduce({{1,2},{3}})", //
        "LatticeReduce({{1,2},{3}})");
    // inexact entries stay unevaluated
    check("LatticeReduce({{1.5,2},{3,4}})", //
        "LatticeReduce(\n" //
            + "{{1.5,2},\n" //
            + " {3,4}})");
  }

  @Test
  public void testAlgebraicIntegerQ() {
    // Basic integers
    check("AlgebraicIntegerQ(0)", //
        "True");
    check("AlgebraicIntegerQ(5)", //
        "True");
    check("AlgebraicIntegerQ(-7)", //
        "True");
    check("AlgebraicIntegerQ(42)", //
        "True");
    check("AlgebraicIntegerQ(-10^10)", //
        "True");

    // Rationals
    check("AlgebraicIntegerQ(1/2)", //
        "False");
    check("AlgebraicIntegerQ(2/3)", //
        "False");
    check("AlgebraicIntegerQ(-5/3)", //
        "False");

    // Complex numbers (Gaussian integers)
    check("AlgebraicIntegerQ(I)", //
        "True");
    check("AlgebraicIntegerQ(2 + 3*I)", //
        "True");
    check("AlgebraicIntegerQ(1/2 + I)", //
        "False");
    check("AlgebraicIntegerQ(1 + I/3)", //
        "False");

    // Inexact numbers
    check("AlgebraicIntegerQ(2.0)", //
        "False");
    check("AlgebraicIntegerQ(1.5)", //
        "False");
    check("AlgebraicIntegerQ(3.5)", //
        "False");
    check("AlgebraicIntegerQ(1.5 + I)", //
        "False");

    // Radicals (Algebraic integers)
    // Minimal polynomial: x^2 - 2
    check("AlgebraicIntegerQ(Sqrt(2))", //
        "True");
    check("AlgebraicIntegerQ(Sqrt(2) + Sqrt(3))", //
        "True");
    check("AlgebraicIntegerQ(2^(1/3))", //
        "True");
    check("AlgebraicIntegerQ(Sqrt(-3))", //
        "True");

    // Golden ratio: (1 + Sqrt(5))/2 -> Minimal polynomial: x^2 - x - 1
    check("FunctionExpand(GoldenRatio)", //
        "1/2*(1+Sqrt(5))");
    check("AlgebraicIntegerQ(GoldenRatio)", //
        "True");
    check("AlgebraicIntegerQ((1 + Sqrt(5))/2)", //
        "True");

    // 3rd root of unity: (-1 + I*Sqrt(3))/2 -> Minimal polynomial: x^2 + x + 1
    check("AlgebraicIntegerQ((-1 + I*Sqrt(3))/2)", //
        "True");

    // Radicals (Algebraic numbers, but NOT algebraic integers)
    // Minimal polynomial for Sqrt(2)/2 is 2*x^2 - 1
    check("AlgebraicIntegerQ(Sqrt(2)/2)", //
        "False");
    check("AlgebraicIntegerQ(Sqrt(2)/3)", //
        "False");
    check("AlgebraicIntegerQ((1 + Sqrt(2))/3)", //
        "False");

    // Transcendental / Symbolic / Unevaluated
    check("AlgebraicIntegerQ(x)", //
        "False");
    check("AlgebraicIntegerQ(Pi)", //
        "False");
    check("AlgebraicIntegerQ(E)", //
        "False");
    check("AlgebraicIntegerQ(E+Pi)", //
        "AlgebraicIntegerQ(E+Pi)");

    // Invalid argument counts
    check("AlgebraicIntegerQ()", //
        "AlgebraicIntegerQ()");
    check("AlgebraicIntegerQ(1, 2)", //
        "AlgebraicIntegerQ(1,2)");
  }

  @Test
  public void testAnglePath() {
    // avoid index out of bounds exception
    check("AnglePath(RandomReal({-1, 1}, {100}));", //
        "");
    check("AnglePath({90*Degree, 90*Degree, 90*Degree})", //
        "{{0,0},{0,1},{-1,1},{-1,0}}");
    check("AnglePath({90*Degree, Pi/3, -Pi/4})", //
        "{{0,0},{0,1},{-Sqrt(3)/2,3/2},{-Sqrt(3)/2+(1-Sqrt(3))/(2*Sqrt(2)),3/2+(1+Sqrt(3))/(\n"
            + "2*Sqrt(2))}}");
    check("AnglePath({{0.7, 90*Degree}, {2.3, Pi/3}, {3.5, -Pi/4}})", //
        "{{0,0},{0.0,0.7},{-1.99186,1.85},{-2.89773,5.23074}}");

    check("AnglePath({t1,t2,t3})", //
        "{{0,0},{Cos(t1),Sin(t1)},{Cos(t1)+Cos(t1+t2),Sin(t1)+Sin(t1+t2)},{Cos(t1)+Cos(t1+t2)+Cos(t1+t2+t3),Sin(t1)+Sin(t1+t2)+Sin(t1+t2+t3)}}");

    check("AnglePath({{r1,t1},{r2,t2},{r3,t3}})", //
        "{{0,0},{r1*Cos(t1),r1*Sin(t1)},{r1*Cos(t1)+r2*Cos(t1+t2),r1*Sin(t1)+r2*Sin(t1+t2)},{r1*Cos(t1)+r2*Cos(t1+t2)+r3*Cos(t1+t2+t3),r1*Sin(t1)+r2*Sin(t1+t2)+r3*Sin(t1+t2+t3)}}");

    check("AnglePath({{x, y},t0}, {{r1,t1},{r2,t2},{r3,t3}})", //
        "{{x,y},{x+r1*Cos(t0+t1),y+r1*Sin(t0+t1)},{x+r1*Cos(t0+t1)+r2*Cos(t0+t1+t2),y+r1*Sin(t0+t1)+r2*Sin(t0+t1+t2)},{x+r1*Cos(t0+t1)+r2*Cos(t0+t1+t2)+r3*Cos(t0+t1+t2+t3),y+r1*Sin(t0+t1)+r2*Sin(t0+t1+t2)+r3*Sin(t0+t1+t2+t3)}}");
    check("AnglePath({{x, y},t0}, { })", //
        "{{x,y}}");

  }

  /**
   * A path of 100 or more numeric steps is computed in machine numbers, also from exact steps; a
   * shorter one stays exact. Each point is accumulated from the one before: a long symbolic path
   * takes linear time.
   */
  @Test
  public void testAnglePathLongExact() {
    check("Last(AnglePath(Flatten(Table({{1, 0}, {0, Pi/2}, {2, 0}, {0, -Pi/2}}, {400}), 1)))", //
        "{400.0,800.0}");
    check("Last(AnglePath(Pi/3*Table((-1)^n, {n, 0, 600})))", //
        "{450.5,260.6736}");
    check("Last(AnglePath(Pi/3*Table((-1)^n, {n, 0, 98})))", //
        "{74,25*Sqrt(3)}");
    check("Last(AnglePath(Pi/3*Table((-1)^n, {n, 0, 99})))", //
        "{75.0,43.30127}");
    check("AnglePath(Table(c, {300}))[[3]]", //
        "{Cos(c)+Cos(2*c),Sin(c)+Sin(2*c)}");
    check("AnglePath({{1, 0}, {0, Pi/2}, {2, 0}, {1, Pi/3}})", //
        "{{0,0},{1,0},{1,0},{1,2},{1-Sqrt(3)/2,5/2}}");
  }

  /** The start point alone, <code>{x, y}</code>, has the start angle 0. */
  @Test
  public void testAnglePathStartPoint() {
    check("AnglePath({3, -1}, {0, Pi/2, Pi/2})", //
        "{{3,-1},{4,-1},{4,0},{3,0}}");
    check("AnglePath({p, q}, {{2, Pi/3}})", //
        "{{p,q},{1+p,Sqrt(3)+q}}");
    check("AnglePath({3, -1}, Pi/2*Table((-1)^k, {k, 1, 100}))[[1;;2]]", //
        "{{3.0,-1.0},{3.0,-2.0}}");
    // arbitrary-precision steps give machine numbers too
    check("Precision(Last(AnglePath(N(Table(Pi/7, {105}), 30))))", //
        "16");
  }

  @Test
  public void testAngleVector() {
    check("AngleVector(x)", //
        "{Cos(x),Sin(x)}");
    check("AngleVector(Pi/6)", //
        "{Sqrt(3)/2,1/2}");
    check("AngleVector(90*Degree)", //
        "{0,1}");
    check("AngleVector({1, 10}, a)", //
        "{1+Cos(a),10+Sin(a)}");
    check("AngleVector({x,y}, {r,t})", //
        "{x+r*Cos(t),y+r*Sin(t)}");
  }

  @Test
  public void testAntihermitianMatrixQ() {
    // the diagonal of an antihermitian matrix is imaginary
    check("AntihermitianMatrixQ({{42, 7 + 11*I}, {-7 + 11*I, 21}})", //
        "False");
    check("AntihermitianMatrixQ({{42*I, 7 + 11*I}, {-7 + 11*I, 0}})", //
        "True");
    check("AntihermitianMatrixQ({{1.0*I, 2.5}, {-2.5, 0.0}})", //
        "True");
    check("AntihermitianMatrixQ({{I, 3 + 4*I}, {-3 + 4*I, 0}})", //
        "True");
    check("AntihermitianMatrixQ({{I, 3 + 4*I}, {3 + 4*I, 0}})", //
        "False");
    check(
        "AntihermitianMatrixQ(({{I, a, b},  {-Conjugate(a), 0, c}, {-Conjugate(b),-Conjugate(c),-I} }))", //
        "True");
  }

  @Test
  public void testAntisymmetricMatrixQ() {
    check("AntisymmetricMatrixQ({{42, 7 + 11*I}, {-7 + 11*I, 21}})", //
        "False");
    check("AntisymmetricMatrixQ({{0, -2, 3}, {2, 0, -4}, {-3, 4, 0}})", //
        "True");
    // the diagonal of an antisymmetric matrix is 0
    check("AntisymmetricMatrixQ({{0, -2}, {2, 6}})", //
        "False");
    check("AntisymmetricMatrixQ(N({{0, -2}, {2, 0}}))", //
        "True");
  }

  @Test
  public void testBoxMatrix() {
    check("BoxMatrix({1, 1}, {5, All})", //
        "{{0,0,0},{1,1,1},{1,1,1},{1,1,1},{0,0,0}}");
    check("BoxMatrix(0)", //
        "{{1}}");
    check("BoxMatrix(1,5)//MatrixForm", //
        "{{0,0,0,0,0},\n" //
            + " {0,1,1,1,0},\n" //
            + " {0,1,1,1,0},\n" //
            + " {0,1,1,1,0},\n" //
            + " {0,0,0,0,0}}");
  }

  @Test
  public void testCharacteristicPolynomial() {
    check("CharacteristicPolynomial({{0,-t,t},{0,1,t},{0,-t,1}}, x)", //
        "-x-t^2*x+2*x^2-x^3");
    // https://codegolf.stackexchange.com/questions/150613/characteristic-polynomial
    // [0] -> [1 0]
    // Det(m - t*IdentityMatrix(3)), exact and numeric
    check("CharacteristicPolynomial({{2, 1, 0}, {1, 3, 1}, {0, 1, 4}}, t)", //
        "18-24*t+9*t^2-t^3");
    check("CharacteristicPolynomial(N({{2, 1, 0}, {1, 3, 1}, {0, 1, 4}}), t)", //
        "18.0-24.0*t+9.0*t^2-t^3");
    check("CharacteristicPolynomial({{0}}, x)", //
        "-x");

    // [1] -> [1 -1]
    check("CharacteristicPolynomial({{1}}, x)", //
        "1-x");

    // [1 1; 0 1] -> [1 -2 1]
    check("CharacteristicPolynomial({{1,1},{0,1}}, x)", //
        "1-2*x+x^2");

    // [80 80; 57 71] -> [1 -151 1120]
    check("CharacteristicPolynomial({{80,80},{57,71}}, x)", //
        "1120-151*x+x^2");

    // [1 2 0; 2 -3 5; 0 1 1] -> [1 1 -14 12]
    check("CharacteristicPolynomial({{1, 2, 0},{2, -3, 5},{0, 1, 1}}, x)", //
        "-12+14*x-x^2-x^3");

    // [4 2 1 3; 4 -3 9 0; -1 1 0 3; 20 -4 5 20] -> [1 -21 -83 559 -1987]
    check("CharacteristicPolynomial({{4, 2, 1, 3},{4, -3, 9, 0},{-1, 1, 0, 3},{20, -4, 5, 20}}, x)", //
        "-1987+559*x-83*x^2-21*x^3+x^4");

    // [0 5 0 12 -3 -6; 6 3 7 16 4 2; 4 0 5 1 13 -2; 12 10 12 -2 1 -6; 16 13 12 -4 7 10; 6 17 0 3 3
    // -1] -> [1 -12 -484 3249 -7065 -836601 -44200]
    check(
        "CharacteristicPolynomial({{0, 5, 0, 12, -3, -6},{6, 3, 7, 16, 4, 2},{4, 0, 5, 1, 13, -2},"//
            + "{12, 10, 12, -2, 1, -6},{16, 13, 12, -4, 7, 10},{6, 17, 0, 3, 3, -1}}, x)", //
        "-44200-836601*x-7065*x^2+3249*x^3-484*x^4-12*x^5+x^6");

    // [1 0 0 1 0 0 0; 1 1 0 0 1 0 1; 1 1 0 1 1 0 0; 1 1 0 1 1 0 0; 1 1 0 1 1 1 1; 1 1 1 0 1 1 1; 0
    // 1 0 0 0 0 1] -> [1 -6 10 -6 3 -2 0 0]
    check(
        "CharacteristicPolynomial({{1, 0, 0, 1, 0, 0, 0},{1, 1, 0, 0, 1, 0, 1},{1, 1, 0, 1, 1, 0, 0},"//
            + "{1, 1, 0, 1, 1, 0, 0},{1, 1, 0, 1, 1, 1, 1},{1, 1, 1, 0, 1, 1, 1},{0, 1, 0, 0, 0, 0, 1}" //
            + "}, x)", //
        "2*x^2-3*x^3+6*x^4-10*x^5+6*x^6-x^7");

    check("CharacteristicPolynomial({{a, b}, {c, d}}, x)", //
        "-b*c+a*d-a*x-d*x+x^2");
    check("CharacteristicPolynomial({{1, 1, 1}, {1, 1/2, 1/3}, {1, 2, 3}},x)", //
        "-1/3-7/3*x+9/2*x^2-x^3");
    check("CharacteristicPolynomial(N({{1, 1, 1}, {1, 1/2, 1/3}, {1, 2, 3}}),x)", //
        "-0.333333-2.33333*x+4.5*x^2-x^3");
    check("CharacteristicPolynomial({{1, 2*I}, {3 + 4*I, 5}}, z)", //
        "13-I*6-6*z+z^2");
  }

  @Test
  public void testCholeskyDecomposition() {
    // exact matrices of size 1 and from 4 on are decomposed exactly
    check("CholeskyDecomposition({{1}})", //
        "{{1}}");
    check("CholeskyDecomposition({{2}})", //
        "{{Sqrt(2)}}");
    check("CholeskyDecomposition({{9,3,0,3},{3,5,2,1},{0,2,6,0},{3,1,0,7}})", //
        "{{3,1,0,1},\n" //
            + " {0,2,1,0},\n" //
            + " {0,0,Sqrt(5),0},\n" //
            + " {0,0,0,Sqrt(6)}}");
    check("CholeskyDecomposition({{1,2,0,0},{2,1,0,0},{0,0,1,0},{0,0,0,1}})", //
        "CholeskyDecomposition({{1,2,0,0},{2,1,0,0},{0,0,1,0},{0,0,0,1}})");
    check("matG=CholeskyDecomposition({{11.0,3.0},{3.0, 5.0}})", //
        "{{3.31662,0.904534},\n" + //
            " {0,2.04495}}");
    check("Transpose(matG).matG", //
        "{{11.0,3.0},\n" + //
            " {3.0,5.0}}");
    check("CholeskyDecomposition({{0.5, 0.3, 0.4}, {0.3, 1.1, -0.2}, {0.4, -0.2, 0.7}})", //
        "{{0.707107,0.424264,0.565685},\n" //
            + " {0,0.959166,-0.458732},\n" //
            + " {0,0,0.411783}}");
    check("CholeskyDecomposition({{2, I}, {-I, 3}})", //
        "{{Sqrt(2),I/Sqrt(2)},\n" //
            + " {0,Sqrt(5/2)}}");

    // message: CholeskyDecomposition: The matrix {{2,1}, {3,a}} is not hermitian or real and
    // symmetric.
    check("CholeskyDecomposition({{2,1},{3,a}})", //
        "CholeskyDecomposition({{2,1},{3,a}})");
    check("CholeskyDecomposition({{2,1},{1,3}})", //
        "{{Sqrt(2),1/Sqrt(2)},\n" //
            + " {0,Sqrt(5/2)}}");
  }

  @Test
  public void testCofactor() {
    check(
        "Cofactor({{6, 0, 4, 9, 5}, {1, 9, 3, 1, 2}, {5, 4, 5, 3, 8}, {3, 9, 8, 2, 5}, {4, 1, 6, 6, 4}},{1,3})", //
        "-30");
    check("Cofactor({{1, 2, 3, 4}, {5, 6, 7, 8}, {8, 7, 6, 4}, {5, 3, 2, 1}}, {3, 2})", //
        "4");
  }

  @Test
  public void testCollinearPoints() {
    // https://youtu.be/UDt9M8_zxlw
    check("CollinearPoints({{1,2,3}, {3,8,1}, {7,20,-3} })", //
        "True");

    check("CollinearPoints({{0, 0, 1}, {1, 0, 1}, {0, 1, 1}, {a, b, c}})", //
        "False");
    check("CollinearPoints({{1, 2, 1}, {3, 4, 1}, {5, 6, 1}, {7, 8, 1}})", //
        "True");

    check("CollinearPoints({{x1,y1}, {x2,y2}, {px,py}})", //
        "x2*y1+px*(-y1+y2)==py*(-x1+x2)+x1*y2");
    check("CollinearPoints({{0,0}, {1,2}, {2,4}})", //
        "True");
    check("CollinearPoints({{0,1}, {1,2}, {x,y}})", //
        "1+x==y");

    check("CollinearPoints({{0, 0}, {1, 1}, {2, 2}})", "True");
    check("CollinearPoints({{0, 0}, {1, 1}, {2, 3}})", "False");
    check("CollinearPoints({{0, 0}, {1, 1}, {2, 2}, {3, 3}})", "True");
    check("CollinearPoints({{0, 0}, {1, 1}, {2, 2}, {3, 4}})", "False");
    check("CollinearPoints({{0, 0, 0}, {1, 2, 3}, {2, 4, 6}, {-1, -2, -3}})", "True");
    check("CollinearPoints({{1, 2, 3}, {2, 4, 6}, {3, 6, 10}})", "False");
    check("CollinearPoints({{0, 0}, {1/2, 1}, {1, 2}})", "True");
    check("CollinearPoints({{0., 0.}, {1., 1.}, {2., 2.0000000001}})", "False");
    check("CollinearPoints({{5, 5}})", "True");
    check("CollinearPoints({{0, 0}, {1, 1}})", "True");
    check("CollinearPoints({{1, 1}, {1, 1}, {1, 1}})", "True");

    // a repeated point must not hide a bend in the point list
    check("CollinearPoints({{0, 0}, {1, 0}, {1, 0}, {0, 1}})", "False");
    check("CollinearPoints({{0, 0, 0}, {0, 0, 0}, {1, 2, 3}, {5, 0, 0}})", "False");
    // identical points don't define a line
    check("CollinearPoints({{1, 1, 1}, {1, 1, 1}, {2, 5, 7}})", "True");
  }

  @Test
  public void testConjugateTranspose() {
    check("ConjugateTranspose({a*I,b*I,2*I,3*I} )", //
        "{-I*Conjugate(a),-I*Conjugate(b),-I*2,-I*3}");

    check("ConjugateTranspose({{{0,0},{0,0}},{0,0}})", //
        "{{{0,0},0},{{0,0},0}}");

    check("ConjugateTranspose(SparseArray({{1,2+I,3},{4,5-I,6},{7,8,9}}))", //
        "SparseArray(Number of elements: 9 Dimensions: {3,3} Default value: 0)");
    check("ConjugateTranspose(SparseArray({{1,2+I,3},{4,5-I,6},{7,8,9}})) // Normal", //
        "{{1,4,7},{2-I,5+I,8},{3,6,9}}");
    check("ConjugateTranspose({{1,2+I,3},{4,5-I,6},{7,8,9}})", //
        "{{1,4,7},{2-I,5+I,8},{3,6,9}}");
    check("ConjugateTranspose(N({{1,2+I,3},{4,5-I,6},{7,8,9}}))", //
        "{{1.0,4.0,7.0},{2.0+I*(-1.0),5.0+I*1.0,8.0},{3.0,6.0,9.0}}");

    check("ConjugateTranspose({{1, 2*I, 3}, {3 + 4*I, 5, I}})", //
        "{{1,3-I*4},{-I*2,5},{3,-I}}");
  }

  @Test
  public void testCoordinateBoundingBox() {
    check("CoordinateBoundingBox({{1, 2}, {3, 4}, {0, 5}}, {1, 2})", //
        "{{-1,0},{4,7}}");
    check("CoordinateBoundingBox({{1, 2}, {3, 4}, {0, 5}}, {{1, 2}, {3, 4}})", //
        "{{-1,-1},{5,9}}");
    check("CoordinateBoundingBox[{{1, 2, 3}, {4, 5, 6}, {0, 1, 9}}]", //
        "{{0,1,3},{4,5,9}}");

    check("CoordinateBoundingBox({{0, 1}, {2, 3}, {3,4}, {2, 3}, {1,1}})", //
        "{{0,1},{3,4}}");
    check("CoordinateBoundingBox({{0, 1}, {1, 2}, {2, 1}, {3, 2}, {4, 0}}, Scaled(1/4))", //
        "{{-1,-1/2},{5,5/2}}");
    check("CoordinateBoundingBox({{a,b,u}, {c,d,v}, {e,f,w}},Scaled(1/4))", //
        "{{Min(a,c,e)+1/4*(-Max(a,c,e)+Min(a,c,e)),Min(b,d,f)+1/4*(-Max(b,d,f)+Min(b,d,f)),Min(u,v,w)+\n"//
            + "1/4*(-Max(u,v,w)+Min(u,v,w))},{Max(a,c,e)+1/4*(Max(a,c,e)-Min(a,c,e)),Max(b,d,f)+\n"//
            + "1/4*(Max(b,d,f)-Min(b,d,f)),Max(u,v,w)+1/4*(Max(u,v,w)-Min(u,v,w))}}");
    check("CoordinateBoundingBox({{a,b,u}, {c,d,v}, {e,f,w}})", //
        "{{Min(a,c,e),Min(b,d,f),Min(u,v,w)},{Max(a,c,e),Max(b,d,f),Max(u,v,w)}}");
    check("CoordinateBoundingBox({{a,b}, {c,d}, {e,f}})", //
        "{{Min(a,c,e),Min(b,d,f)},{Max(a,c,e),Max(b,d,f)}}");
    check("CoordinateBoundingBox({{0, 1}, {1, 2}, {2, 1}, {3, 2}, {4, 0}})", //
        "{{0,0},{4,2}}");
  }

  /**
   * The points may be nested - the faces of <code>Cases(g, Polygon(x_) :> x, Infinity)</code> are
   * lists of point lists - and the box is taken around their corners, not around the faces. The
   * first face used to be read as a three dimensional point.
   */
  @Test
  public void testCoordinateBoundingBoxNestedPoints() {
    check("CoordinateBoundingBox({{{0,0},{1,0},{1,1}},{{2,2},{3,2},{3,3}}})", //
        "{{0,0},{3,3}}");
    check("CoordinateBounds({{{0,0},{1,0},{1,1}},{{2,2},{3,2},{3,3}}})", //
        "{{0,3},{0,3}}");
    check("CoordinateBoundingBox({{{0,0},{1,0},{1,1}},{{2,2},{3,2},{3,3}}}, 1)", //
        "{{-1,-1},{4,4}}");
    // points of different dimensions have no box
    check("CoordinateBoundingBox({{{0,0},{1,0}},{{2,2,2}}})", //
        "CoordinateBoundingBox({{{0,0},{1,0}},{{2,2,2}}})");
  }

  @Test
  public void testCoordinateBounds() {
    check("CoordinateBounds({{1.0,-1.0},{0.0,2.6457513110645907},{-1.0,-1.0}})", //
        "{{-1.0,1.0},{-1.0,2.64575}}");

    check("CoordinateBounds({{0, 1}, {1, 2}, {2, 1}, {3, 2}, {4, 0}})", //
        "{{0,4},{0,2}}");
    check("CoordinateBounds({{0, 1}, {1, 2}, {2, 1}, {3, 2}, {4, 0}},2)", //
        "{{-2,6},{-2,4}}");
  }

  @Test
  public void testCoplanarPoints() {
    check("CoplanarPoints( {{3,2,-5}, {-1,4,-3}, {-3,8,-5}, {-3,2,1}} )", //
        "True");
    check("CoplanarPoints( {{0,-1,-1}, {4,5,1}, {3,9,4}, {-4,4,3}} )", //
        "False");
    // all points are tested against the plane through the first three points
    check("CoplanarPoints({{1, a, 1}, {a, 2, 1}, {1, 2, 1}, {2, 3, 4}, {a, b, c}})", //
        "(-2+a)*(-1+a)==0&&(2-a)*(-1+a)*(-1+c)==0");
    check("CoplanarPoints({ {a, 2, 1}, {1, 2, 1}, {2, 3, 4}, {a, b, c} })", //
        "(-1+a)*(-5+3*b-c)==0");
    check("CoplanarPoints({ {a, 2, 1}, {1, 2, 1}, {a, b, c}, {2, 3, 4}})", //
        "(-1+a)*(5-3*b+c)==0");
    check("CoplanarPoints( {{0, 0, 0}, {1, 1, -2}, {-1, 2, -1}, {3, -4, 1}} )", //
        "True");
    check("CoplanarPoints( {{0, 0, 0}, {1, 1, -2}, {-1, 2, -1}, {x,y,z}} )", //
        "x+y+z==0");
    check("CoplanarPoints( {{1,2}, {3,4}, {a,b}, {c,d}})", //
        "True");
    check("CoplanarPoints( {{1,2}, {3,4}, {a,b,r}, {c,d}})", //
        "CoplanarPoints({{1,2},{3,4},{a,b,r},{c,d}})");

    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 0}})", "True");
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, 0, 1}})", "False");
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 1}})", "False");
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {2, 3, 0}, {-1, 5, 0}})", "True");
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {2, 3, 0}, {-1, 5, 1}})", "False");
    check("CoplanarPoints({{0, 0, 0}, {1/2, 0, 0}, {0, 1/3, 0}, {1, 1, 0}})", "True");
    check("CoplanarPoints({{0., 0., 0.}, {1., 0., 0.}, {0., 1., 0.}, {1., 1., 0.0000000001}})",
        "False");
    check("CoplanarPoints({{0, 0, 0}, {1, 2, 3}, {4, 5, 6}})", "True");
    check("CoplanarPoints({{1, 2}, {3, 4}, {5, 6}, {7, 8}})", "True");

    // a repeated point must not hide a point outside of the plane
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, 0, 1}})", "False");
    // points on one line don't define a plane
    check("CoplanarPoints({{0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {1, 2, 3}})", "True");
    check("CoplanarPoints({{0, 0, 0}, {1, 0, 0}, {2, 0, 0}, {3, 0, 0}})", "True");
    // an empty list of points stays unevaluated
    check("CoplanarPoints({})", "CoplanarPoints({})");
  }

  @Test
  public void testCross() {
    check("Cross({x, y, z})", //
        "Cross({x,y,z})");

    // check("Cross({a1, b1, c1, d1}, {a2, b2, c2, d2}, {a3, b3, c3, d3})",
    // "{b3 c2 d1-b2 c3 d1-b3 c1 d2+b1 c3 d2+b2 c1 d3-b1 c2 d3,"
    // + "-a3 c2 d1+a2 c3 d1+a3 c1 d2-a1 c3 d2-a2 c1 d3+a1 c2 d3,"
    // + "a3 b2 d1-a2 b3 d1-a3 b1 d2+a1 b3 d2+a2 b1 d3-a1 b2 d3,"
    // + "-a3 b2 c1+a2 b3 c1+a3 b1 c2-a1 b3 c2-a2 b1 c3+a1 b2 c3}");
    // print message: Cross: The arguments are expected to be vectors of equal length, and the
    // number of arguments is expected to be 1 less than their length.
    check("Cross({a,b}, {c,d})", //
        "{a,b}⨯{c,d}");
    check("Cross({1,2}, {3,4})", //
        "{1,2}⨯{3,4}");
    check("Cross({1,2,3}, {4,5,6}, {7,8,9})", //
        "{1,2,3}⨯{4,5,6}⨯{7,8,9}");
    check("Cross({1,2,3,4}, {5,6,7,8})", //
        "{1,2,3,4}⨯{5,6,7,8}");
    // a symbolic argument can't be validated
    check("Cross(a, b)", //
        "a⨯b");
    // n-1 vectors of length n; these three are linearly dependent
    check("Cross({1,2,3,4}, {5,6,7,8}, {9,10,11,12})", //
        "{0,0,0,0}");
    check("Cross({1,0,0,0}, {0,1,0,0}, {0,0,1,0})", //
        "{0,0,0,1}");
    check("v=Cross({1,2,0,1}, {0,1,3,-1}, {2,0,1,1})", //
        "{-9,-2,5,13}");
    check("{v.{1,2,0,1}, v.{0,1,3,-1}, v.{2,0,1,1}}", //
        "{0,0,0}");
    check("Cross({1,0,0,0,0}, {0,1,0,0,0}, {0,0,1,0,0}, {0,0,0,1,0})", //
        "{0,0,0,0,1}");
    check("Cross({a, b, c}, {x, y, z})", //
        "{-c*y+b*z,c*x-a*z,-b*x+a*y}");
    check("Cross({x, y})", //
        "{-y,x}");
    check("Cross({x1, y1, z1}, {x2, y2, z2})", //
        "{-y2*z1+y1*z2,x2*z1-x1*z2,-x2*y1+x1*y2}");
    check("Cross({1, 2}, {3, 4, 5})", //
        "{1,2}⨯{3,4,5}");

    check("Cross({1,2,3},{1,1/2,1/3})", //
        "{-5/6,8/3,-3/2}");
    check("Cross(N({1,2,3}),N({1,1/2,1/3}))", //
        "{-0.833333,2.66667,-1.5}");
  }

  @Test
  public void testCrossMatrix() {
    // Signature 1: CrossMatrix(r) - scalar radius
    check("CrossMatrix(0)", //
        "{{1}}");

    // For r=1, DiamondMatrix and CrossMatrix yield the same structure
    check("CrossMatrix(1)", //
        "{{0,1,0},{1,1,1},{0,1,0}}");

    // The distinction from Diamond/Disk shapes becomes clear at radius >= 2
    check("CrossMatrix(2)", //
        "{{0,0,1,0,0},{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0},{0,0,1,0,0}}");

    // Signature 2: CrossMatrix(r, w) - scalar radius and scalar width
    check("CrossMatrix(1, 5)", //
        "{{0,0,0,0,0},{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0},{0,0,0,0,0}}");

    check("CrossMatrix(All, 3)", //
        "{{0,1,0},{1,1,1},{0,1,0}}");

    // Fractional approximation checks. Unlike Diamond/Disk where 1.5 filled the 3x3 array
    // due to intersecting geometry areas, the Cross strictly prohibits corner deviation.
    check("CrossMatrix(1.5, 3)", //
        "{{0,1,0},{1,1,1},{0,1,0}}");

    // Signature 3: CrossMatrix({r1, r2, ...}, ...) - lists for radii and widths
    // 1D Array
    check("CrossMatrix({1})", //
        "{1,1,1}");

    check("CrossMatrix({1}, {5})", //
        "{0,1,1,1,0}");

    // 2D Array with mixed radius sizes
    check("CrossMatrix({1, 0})", //
        "{{1},{1},{1}}");

    check("CrossMatrix({1, 2})", //
        "{{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0}}");

    // 2D Array with explicit All constraints
    check("CrossMatrix({1, All}, {3, 5})", //
        "{{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0}}");

    // 3D Array
    check("CrossMatrix({1, 1, 1})", //
        "{{{0,0,0},{0,1,0},{0,0,0}},{{0,1,0},{1,1,1},{0,1,0}},{{0,0,0},{0,1,0},{0,0,0}}}");

    // Edge cases and error handling validation
    check("CrossMatrix(-1)", // Negative radius
        "{{1}}");

    check("CrossMatrix(1, -5)", // Negative width
        "CrossMatrix(1,-5)");

    check("CrossMatrix(All)", // Missing width for All
        "CrossMatrix(All)");

    check("CrossMatrix({1, 2}, {3})", // Dimension mismatch
        "CrossMatrix({1,2},{3})");
  }

  @Test
  public void testDesignMatrix() {
    check("DesignMatrix({{1,1},{2,2*Sqrt(2)},{3,3*Sqrt(3)},{4,8},{5,5*Sqrt(5)}}, {x, x^2}, x)", //
        "{{1,1,1},{1,2,4},{1,3,9},{1,4,16},{1,5,25}}");

    check("data = Table({i, i^(3/2) }, {i, 5})", //
        "{{1,1},{2,2*Sqrt(2)},{3,3*Sqrt(3)},{4,8},{5,5*Sqrt(5)}}");
    check("DesignMatrix(data, x, x)", //
        "{{1,1},{1,2},{1,3},{1,4},{1,5}}");

    check("DesignMatrix({{2, 1}, {3, 4}, {5, 3}, {7, 6}}, x, x)", //
        "{{1,2},{1,3},{1,5},{1,7}}"); //
    check("DesignMatrix({{2, 1}, {3, 4}, {5, 3}, {7, 6}}, f(x), x)", //
        "{{1,f(2)},{1,f(3)},{1,f(5)},{1,f(7)}}");
    check("DesignMatrix({{2, 1}, {3, 4}, {5, 3}, {7, 6}},{1, f(x)}, x)", //
        "{{1,f(2)},{1,f(3)},{1,f(5)},{1,f(7)}}");
  }

  @Test
  public void testDet() {
    check("N(Det({{Pi,2.0},{3,4}}))", //
        "6.56637");
    check("N(Det({{Pi,2.0},{3,4}}),50)", //
        "6.5663706143591725");

    check("Det({{1,2},{3,4}})", //
        "-2");
    check("Det({{1,2.0},{3,4}})", //
        "-2.0");
    check("Det({{a,b},{c,d}})", //
        "-b*c+a*d");

    check("Det({{{1,0,0},{0,1,0}, {0,0,1}},{a,b,c},{d,e,f}})", //
        "Det({{{1,0,0},{0,1,0},{0,0,1}},{a,b,c},{d,e,f}})");
    check("Det(-2)", //
        "Det(-2)");
    check("Det({{}})", //
        "Det({{}})");

    // github #121 - print error
    check("Det({{1, 1, 1}, {2, 2, 2}})", //
        "Det({{1,1,1},{2,2,2}})");

    check("Det({{42}})", //
        "42");
    check("Det({{x}})", //
        "x");
    check("Det({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})", //
        "-2");
    check("Det(SparseArray({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}}))", //
        "-2");
    check("Det({{a11, a12},{a21,a22}})", //
        "-a12*a21+a11*a22");
    check("Det({{a,b,c},{d,e,f},{g,h,i}})", //
        "-c*e*g+b*f*g+c*d*h-a*f*h-b*d*i+a*e*i");
  }

  @Test
  public void testDiagonal() {

    check("Diagonal(SparseArray({{1,2,3},{4,5,6},{7,8,9}}))", //
        "SparseArray(Number of elements: 3 Dimensions: {3} Default value: 0)");
    check("Normal(Diagonal(SparseArray({{1,2,3},{4,5,6},{7,8,9}})))", //
        "{1,5,9}");
    check("Normal(Diagonal(SparseArray({{1,2,3},{4,5,6},{7,8,9}}), 1))", //
        "{2,6}");
    check("Normal(Diagonal(SparseArray({{1,2,3},{4,5,6},{7,8,9}}), -1))", //
        "{4,8}");

    check("Diagonal({{{0}, 1}, {2, 3}, {4, 5}})", //
        "{{0},3}");
    check("Diagonal({1, 2, 3, 4})", //
        "{}");
    check("Diagonal({{1,0}, {0,1},0})", //
        "{1,1}");
    check("Diagonal({{1,2,3},{4,5,6},{7,8,9}})", //
        "{1,5,9}");
    check("Diagonal({{1,2,3},{4,5,6},{7,8,9}}, 1)", //
        "{2,6}");
    check("Diagonal({{1,2,3},{4,5,6},{7,8,9}}, -1)", //
        "{4,8}");
  }

  @Test
  public void testDiagonalMatrix() {
    check("DiagonalMatrix(SparseArray({1, 2, 3}))", //
        "SparseArray(Number of elements: 3 Dimensions: {3,3} Default value: 0)");
    check("DiagonalMatrix({1, 2, 3})", //
        "{{1,0,0},\n" + //
            " {0,2,0},\n" + //
            " {0,0,3}}");
    // the k-th diagonal enlarges the matrix by Abs(k) rows and columns
    check("DiagonalMatrix({a,b},1)", //
        "{{0,a,0},\n" + //
            " {0,0,b},\n" + //
            " {0,0,0}}");
    check("DiagonalMatrix({a,b},-1)", //
        "{{0,0,0},\n" + //
            " {a,0,0},\n" + //
            " {0,b,0}}");
    check("DiagonalMatrix({1,2,3},0)", //
        "{{1,0,0},\n" + //
            " {0,2,0},\n" + //
            " {0,0,3}}");
    // the third argument pads with zeroes to a n x n matrix
    check("DiagonalMatrix({1,2,3},0,4)", //
        "{{1,0,0,0},\n" + //
            " {0,2,0,0},\n" + //
            " {0,0,3,0},\n" + //
            " {0,0,0,0}}");
    // a diagonal with an inexact number is padded with inexact zeroes
    check("DiagonalMatrix({1.,2.})", //
        "{{1.0,0.0},\n" + //
            " {0.0,2.0}}");
    check("DiagonalMatrix({a,2.})", //
        "{{a,0.0},\n" + //
            " {0.0,2.0}}");
  }


  @Test
  public void testDiagonalMatrixQ() {
    check("DiagonalMatrixQ({{a, 0, 0}, {b, 0, 0}, {0, 0, c}})", //
        "False");
    check("DiagonalMatrixQ({{0, a, 0, 0}, {0, 0, b, 0}, {0, 0, 0, c}}, 1)", //
        "True");
    check("DiagonalMatrixQ({{0, a, 0, 0}, {0, 0, b, 0}, {0, 0, c, 0}}, -1)", //
        "False");
    check("DiagonalMatrixQ({{0, 0, 0, 0}, {a, 0, 0, 0}, {0, b, 0, 0}}, -1)", //
        "True");
    check("DiagonalMatrixQ(DiagonalMatrix(SparseArray({1, 2, 3})))", //
        "True");
    check("DiagonalMatrixQ(DiagonalMatrix({1, 2, 3}))", //
        "True");
  }

  @Test
  public void testDiamondMatrix() {
    // Signature 1: DiamondMatrix(r) - scalar radius
    check("DiamondMatrix(0)", //
        "{{1}}");

    check("DiamondMatrix(1)", //
        "{{0,1,0},{1,1,1},{0,1,0}}");

    check("DiamondMatrix(2)", //
        "{{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}}");

    // Signature 2: DiamondMatrix(r, w) - scalar radius and scalar width
    check("DiamondMatrix(1, 5)", //
        "{{0,0,0,0,0},{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0},{0,0,0,0,0}}");

    check("DiamondMatrix(All, 3)", //
        "{{0,1,0},{1,1,1},{0,1,0}}");

    check("DiamondMatrix(1.5, 3)", //
        "{{1,1,1},{1,1,1},{1,1,1}}");

    // Signature 3: DiamondMatrix({r1, r2, ...}, ...) - lists for radii and widths
    // 1D Array
    check("DiamondMatrix({1})", //
        "{1,1,1}");

    check("DiamondMatrix({1}, {5})", //
        "{0,1,1,1,0}");

    // 2D Array with mixed radius sizes
    check("DiamondMatrix({1, 0})", //
        "{{1},{1},{1}}");

    check("DiamondMatrix({1, 2})", //
        "{{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0}}");

    // 2D Array with explicit All constraints
    check("DiamondMatrix({1, All}, {3, 5})", //
        "{{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0}}");

    // 3D Array
    check("DiamondMatrix({1, 1, 1})", //
        "{{{0,0,0},{0,1,0},{0,0,0}},{{0,1,0},{1,1,1},{0,1,0}},{{0,0,0},{0,1,0},{0,0,0}}}");

    // Edge cases and error handling
    check("DiamondMatrix(-1)", // Negative radius
        "{{1}}");

    check("DiamondMatrix(1, -5)", // Negative width
        "DiamondMatrix(1,-5)");

    check("DiamondMatrix(All)", // Missing width for All
        "DiamondMatrix(All)");

    check("DiamondMatrix({1, 2}, {3})", // Dimension mismatch
        "DiamondMatrix({1,2},{3})");
  }

  @Test
  public void testDiskMatrix() {
    // Signature 1: DiskMatrix(r) - scalar radius
    check("DiskMatrix(0)", //
        "{{1}}");

    check("DiskMatrix(1)", //
        "{{1,1,1},{1,1,1},{1,1,1}}");

    check("DiskMatrix(2)", //
        "{{0,1,1,1,0},{1,1,1,1,1},{1,1,1,1,1},{1,1,1,1,1},{0,1,1,1,0}}");

    check("DiskMatrix(3)", //
        "{{0,0,1,1,1,0,0},{0,1,1,1,1,1,0},{1,1,1,1,1,1,1},{1,1,1,1,1,1,1},{1,1,1,1,1,1,1},{\n"
            + "0,1,1,1,1,1,0},{0,0,1,1,1,0,0}}");

    // Signature 2: DiskMatrix(r, w) - scalar radius and scalar width
    check("DiskMatrix(1, 5)", //
        "{{0,0,0,0,0},{0,1,1,1,0},{0,1,1,1,0},{0,1,1,1,0},{0,0,0,0,0}}");

    check("DiskMatrix(All, 3)", //
        "{{1,1,1},{1,1,1},{1,1,1}}");

    // The L2 Euclidean norm naturally accounts for fraction-filled regions
    // unlike L1 bounds:
    check("DiskMatrix(1.5, 3)", //
        "{{1,1,1},{1,1,1},{1,1,1}}");

    // the width of a non-integer radius is 2*Round(r)+1, where Round() rounds half to even
    check("DiskMatrix(1.5)", //
        "{{0,0,1,0,0},{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0},{0,0,1,0,0}}");
    check("DiskMatrix(2.5)", //
        "{{1,1,1,1,1},{1,1,1,1,1},{1,1,1,1,1},{1,1,1,1,1},{1,1,1,1,1}}");
    check("DiskMatrix(2.6)", //
        "{{0,0,0,1,0,0,0},{0,1,1,1,1,1,0},{0,1,1,1,1,1,0},{1,1,1,1,1,1,1},{0,1,1,1,1,1,0},{\n"
            + "0,1,1,1,1,1,0},{0,0,0,1,0,0,0}}");

    // Signature 3: DiskMatrix({r1, r2, ...}, ...) - lists for radii and widths
    // 1D Array
    check("DiskMatrix({1})", //
        "{1,1,1}");

    check("DiskMatrix({1}, {5})", //
        "{0,1,1,1,0}");

    // 2D Array with mixed radius sizes (zero width defaults essentially acts as an exact intercept
    // projection constraint)
    check("DiskMatrix({1, 0})", //
        "{{1},{1},{1}}");

    // Ellipsoid constraints with x radius 1, y radius 2
    check("DiskMatrix({1, 2})", //
        "{{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0}}");

    // 2D Array with explicit All constraints (inherits from matrix constraints resolving to {1, 2})
    check("DiskMatrix({1, All}, {3, 5})", //
        "{{0,1,1,1,0},{1,1,1,1,1},{0,1,1,1,0}}");

    // 3D Array volume creation
    check("DiskMatrix({1, 1, 1})", //
        "{{{0,1,0},{1,1,1},{0,1,0}},{{1,1,1},{1,1,1},{1,1,1}},{{0,1,0},{1,1,1},{0,1,0}}}");

    // Edge cases and error handling validation
    check("DiskMatrix(-1)", // Negative radius
        "{{1}}");

    check("DiskMatrix(1, -5)", // Negative width
        "DiskMatrix(1,-5)");

    check("DiskMatrix(All)", // Missing width for All
        "DiskMatrix(All)");

    check("DiskMatrix({1, 2}, {3})", // Dimension mismatch
        "DiskMatrix({1,2},{3})");
  }

  @Test
  public void testDimensions() {
    // ASTAssociation reports isAST() == false, so an association used to fall through to the
    // empty list instead of being measured like any other collection.
    check("Dimensions(<|\"a\" -> {1, 2}|>)", //
        "{1}");
    check("Dimensions(<|1 -> <|2 -> 3|>|>)", //
        "{1,1}");
    check("Dimensions({{{1,0},{0,1}},{0,0}})", //
        "{2,2}");
    // the dimensions all elements share, without a message
    check("Dimensions({{a, b}, {{c, d}, {e, f}}})", //
        "{2,2}");
    assertNull(evaluator.getEvalEngine().getMessageShortcut());
    check("Dimensions({{a, b}, {c}})", //
        "{2}");
    assertNull(evaluator.getEvalEngine().getMessageShortcut());
    check("Options(Dimensions)", //
        "{AllowedHeads->Automatic}");
    check("s = SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {1, 3} -> 4});", //
        "");
    check("Dimensions(s)", //
        "{3,3}");
    check("AtomQ(s)", //
        "True");
    check("Dimensions(s,1)", //
        "{3}");
    check("Dimensions(s,2)", //
        "{3,3}");
    check("Dimensions(s,3)", //
        "{3,3}");
    check("Dimensions({a, b})", //
        "{2}");
    check("Dimensions({{a, b, c}, {d, e, f}})", //
        "{2,3}");
    check("Dimensions({{a, b, c}, {d, e}, {f}})", //
        "{3}");
    check("Dimensions({{{{a, b}}}})", //
        "{1,1,1,2}");
    check("Dimensions({{{{a, b}}}}, 2)", //
        "{1,1}");
    check("Dimensions(f(f(x, y), f(a, b), f(s, t)))", //
        "{3,2}");
    check("Dimensions(f(g(x, y), g(a, b), g(s, t)))", //
        "{3}");
    check("Dimensions(Array(a, {2, 1, 4, 3}))", //
        "{2,1,4,3}");
  }

  @Test
  public void testDot() {
    check("{{a,2}}.{{a},{3}}", //
        "{{6+a^2}}");
    check("{{3,4}}.{{a},{3}}", "{{12+3*a}}");
    check("{{a,2},{3,4}}.{{a,2},{3,4}}", "{{6+a^2,8+2*a},\n" //
        + " {12+3*a,22}}");

    check("{{1, 2, 3}, {3, 4, 11}, {13, 7, 8}}.{-11/4,33/4,-5/4}", //
        "{10,11,12}");
    check("{-11/4,33/4,-5/4}.{{1, 2, 3}, {3, 4, 11}, {13, 7, 8}}", //
        "{23/4,75/4,145/2}");

    check("{{1,2},{3,4}}.{{1,2},{3,4}}", //
        "{{7,10},\n" //
            + " {15,22}}");
    check("$x.$y", "$x.$y");
    check("{{1,2},{3,4}}.{{1,2},{3,-4}}.{{1,2},{3,4}}", //
        "{{-11,-10},\n" //
            + " {-15,-10}}");

    // github #121 - print error

    // message Dot: Nonrectangular tensor encountered
    check("Dot({{0,2},{-8,2}},{{{0},0},{0,3}})", //
        "{{0,2},\n" //
            + " {-8,2}}.{{{0},0},{0,3}}");

    // message Dot: Tensors {{}} and {{}} have incompatible shapes.
    check("{{}}.{{}}", //
        "{{}}.\n" + "{{}}");


    check("#1.#123 // FullForm", //
        "Dot(Slot(1), Slot(123))");

    // only 1 arg
    check("Dot({a,b,c})", //
        "{a,b,c}");
    check("Dot({{1, 2}, {3, 4}, {5, 6}})", //
        "{{1,2},{3,4},{5,6}}");

    check("a=RandomInteger(9, {2, 3, 4});\n" //
        + "b=RandomInteger(9, {4, 5, 2});\n" + "c=RandomInteger(9, {2});", //
        "");
    check("Dimensions(a.b)", //
        "{2,3,5,2}");
    check("Dimensions(c.a.b.c)", //
        "{3,5}");
    check("{}.{{}}", //
        "{}.\n" + "{{}}");
    check("{}.{ }", //
        "0");
    check("{}.{4,5.0,6}", //
        "{}.{4,5.0,6}");
    check("0.17583681.41125407852.0 // HoldForm // FullForm", //
        "HoldForm(Times(0.17583681`, 0.41125407852`, 0.0`))");

    check("{{1, 2}, {3.0, 4}, {5, 6}}.{1,1}", //
        "{3.0,7.0,11.0}");
    check("{{1, 2}, {3.0, 4}, {5, 6}}.{{1},{1}}", //
        "{{3.0},\n" + " {7.0},\n" + " {11.0}}");
    check("{1,1,1}.{{1, 2}, {3.0, 4}, {5, 6}}", //
        "{9.0,12.0}");
    check("{{1,1,1}}.{{1, 2}, {3.0, 4}, {5, 6}}", //
        "{{9.0,12.0}}");
    check("{1,2,3.0}.{4,5.0,6}", //
        "32.0");

    check("{{1, 2}, {3, 4}, {5, 6}}.{1,1}", //
        "{3,7,11}");
    check("{{1, 2}, {3, 4}, {5, 6}}.{{1},{1}}", //
        "{{3},\n" + " {7},\n" + " {11}}");
    check("{1,1,1}.{{1, 2}, {3, 4}, {5, 6}}", //
        "{9,12}");
    check("{{1,1,1}}.{{1, 2}, {3, 4}, {5, 6}}", //
        "{{9,12}}");
    check("{1,2,3}.{4,5,6}", //
        "32");

    check("a = {{{8, 0}, {4, 2}}, {{0, 7}, {5, 6}}}", //
        "{{{8,0},{4,2}},{{0,7},{5,6}}}");
    check("x = {1, 2};\n" //
        + "y = {1/2, 1/3};\n" + "z = {-1, 1};", //
        "");
    check("a.x.y.z", //
        "6");
    check("a.z.y.x", //
        "3");

    check("a = {{1, 2},{3, 4},{5, 6}}", //
        "{{1,2},{3,4},{5,6}}");
    check("a.{1, 1}", //
        "{3,7,11}");
    check("a.{{1}, {1}}", //
        "{{3},\n" + " {7},\n" + " {11}}");
    check("{1,1,1}.a", //
        "{9,12}");
    check("{{1,1,1}}.a", //
        "{{9,12}}");

    check("a = {1+I, 2-I, -1-2*I}", //
        "{1+I,2-I,-1-I*2}");
    check("a.a", //
        "I*2");
    check("Conjugate(a).a", //
        "12");
    check("Norm(a)^2", //
        "12");
  }

  /** The entries of a product are the sums of products, for matrices the same as for vectors. */
  @Test
  public void testDotSumsOfProducts() {
    check("{{x+1,2}}.{{x-1},{x}}", //
        "{{2*x+(-1+x)*(1+x)}}");
    check("{x+1,2}.{x-1,x}", //
        "2*x+(-1+x)*(1+x)");
    check("{{x+1,2},{a/b,c/d}}.{x-1,x/y}", //
        "{(-1+x)*(1+x)+(2*x)/y,(a*(-1+x))/b+(c*x)/(d*y)}");
    check("{x-1,x/y}.{{x+1,a/b},{2,c/d}}", //
        "{(-1+x)*(1+x)+(2*x)/y,(a*(-1+x))/b+(c*x)/(d*y)}");
    check("{{a/b,c/d}}.{{x/y},{z/w}}", //
        "{{(a*x)/(b*y)+(c*z)/(d*w)}}");
    check("With({p={{x+1,2},{a/b,c/d}}, q={{x-1,y},{x,1/y}}}, p.q===Inner(Times,p,q,Plus))", //
        "True");
    // a zero which is hidden in roots needs Simplify
    check("{{1+Sqrt(2),1}}.{{1-Sqrt(2)},{1}}", //
        "{{1+(1-Sqrt(2))*(1+Sqrt(2))}}");
    check("{{1+Sqrt(2),1}}.{{1-Sqrt(2)},{1}} // Simplify", //
        "{{0}}");
    // a power multiplies its entries out
    check("MatrixPower({{x+1,1},{x,2}},2)", //
        "{{1+3*x+x^2,3+x},\n" //
            + " {3*x+x^2,4+x}}");
  }

  @Test
  public void testDotIssue932() {
    // issue #932 StackOverflowError
    check("{{0,1,-1+2^m},{1-2^m,2,-1+2^m},{2^m,-2,-2^m}}.{{1,0,1},{0,1,1},{1,-1,-1}}", //
        "{{-1+2^m,2-2^m,2-2^m},\n" //
            + " {0,3-2^m,4-2^(1+m)},\n" //
            + " {0,-2+2^m,-2+2^(1+m)}}");
  }

  /**
   * The numeric eigenvalues of a symbolic matrix come first, by decreasing absolute value, then
   * the symbolic ones in canonical order, also for a triangular matrix.
   */
  @Test
  public void testEigenvaluesNumericFirst() {
    check("Eigenvalues({{y, 0, 0}, {0, -5, 0}, {0, 0, 3}})", //
        "{-5,3,y}");
    check("Eigenvalues({{z, 2, 0}, {0, 4, 0}, {0, 0, 1/3}})", //
        "{4,1/3,z}");
    check("Eigenvalues({{y^3, 0, 0}, {0, y, 0}, {0, 0, -2}})", //
        "{-2,y,y^3}");
    check("Eigenvalues({{Sqrt(3), 0, 0}, {0, y, 0}, {0, 0, 2}})", //
        "{2,Sqrt(3),y}");
    check("Eigenvalues({{y, 0, 0}, {0, 2, 0}, {0, 0, -2}})", //
        "{-2,2,y}");
    check("Eigenvalues({{y, 1, 0}, {1, y, 0}, {0, 0, 7}})", //
        "{7,-1+y,1+y}");
    check("Eigenvalues({{y, 0, 0}, {0, -5, 0}, {0, 0, 3}}, 2)", //
        "{-5,3}");
    check("Eigenvalues({{y, 0, 0}, {0, -5, 0}, {0, 0, 3}}, -1)", //
        "{y}");
    check("Eigensystem({{y, 0}, {0, -5}})", //
        "{{-5,y},{{0,1},{1,0}}}");
  }

  @Test
  public void testEigensystem() {
    check("Eigensystem({{E,0,0},{0,4*E,-4*E},{0,4*E,4*E}})", //
        "{{(4+I*4)*E,(4-I*4)*E,E},{{0,I,1},{0,-I,1},{1,0,0}}}");

    check("Eigensystem({{0,t,t}, {t,0,-t}, {t,-t,0}})", //
        "{{-2*t,t,t},{{-1,1,1},{1,0,1},{1,1,0}}}");


    // the numeric eigenvalues come first
    check("Eigensystem({{0,t,t},{-t,0,-t},{t,-t,0}})", //
        "{{0,-t,t},{{-1,-1,1},{-1,0,1},{0,-1,1}}}");
    check("Eigensystem({{0}},{-1,-2,3})", //
        "Eigensystem({{0}},{-1,-2,3})");


    // example from https://github.com/Hipparchus-Math/hipparchus/issues/365
    check("Eigensystem({{1,1,0.0}, {1,1,1}, {0.0,1,1}})", //
        "{{2.41421,1.0,-0.414214},{{0.5,0.707107,0.5},{0.707107,-4.54581*10^-29,-0.707107},{-0.5,0.707107,-0.5}}}");
    check("Eigensystem({{1,1,1.0*^-16 }, {1,1,1}, {1.0*^-17,1,1}})", //
        "{{2.41421,1.0,-0.414214},{{0.5,0.707107,0.5},{0.707107,3.57168*10^-17,-0.707107},{-0.5,0.707107,-0.5}}}");

    //
    check("Eigensystem(Table(If(Abs(i - j) < 3, 1.0, 0), {i, 5}, {j, 5}), 3)", //
        "{{3.93543,1.61803,-0.618034},"//
            + "{{0.350542,0.469959,0.559033,0.469959,0.350542}," //
            + "{-0.601501,-0.371748,8.98084*10^-17,0.371748,0.601501},"//
            + "{0.371748,-0.601501,-4.53187*10^-16,0.601501,-0.371748}}}");

    check("Eigensystem({{1,0,0,0,0},{3,1,0,0,0},{6,3,2,0,0},{10,6,3,2,0},{15,10,6,3,2}})", //
        "{{2,2,2,1,1},{{0,0,0,0,1},{0,0,0,0,0},{0,0,0,0,0},{0,-1,3,-3,1},{0,0,0,0,0}}}");

    // example from https://en.wikipedia.org/wiki/Eigenvalues_and_eigenvectors
    check(//
        "Chop(Eigensystem({{2.0,0.0,0.0,0.0},{1.0,2.0,0.0,0.0},{0.0,1.0,3.0,0.0},{0.0,0.0,1.0,3.0}}), 10^-7)", //
        "{{3.0,3.0,2.0,2.0},{{0,0,0,1.0},{0,0,0,0},{0,0.57735,-0.57735,0.57735},{0,0,0,0}}}");

    check("Eigensystem({{1,0,0},{0,1,0},{0,0,1}})", //
        "{{1,1,1},{{0,0,1},{0,1,0},{1,0,0}}}");
    check("Eigensystem({{1,0,0},{-2,1,0},{0,0,1}})", //
        "{{1,1,1},{{0,0,1},{0,1,0},{0,0,0}}}");

    check("Eigensystem({{1.1, 2.2, 3.25}, {0.76, 4.6, 5}, {0.1, 0.1, 6.1}})", //
        "{{6.60674,4.52536,0.667901},{{0.48687,0.833694,0.260598},{0.479424,0.873368,-0.085911},{0.985096,-0.171352,-0.0149803}}}");
    check("Eigensystem(N(Table(1/(i + j + 1), {i, 3}, {j, 3})))", //
        "{{0.657051,0.0189263,0.000212737},{{0.703153,0.549268,0.451532},{-0.668535,0.29444,0.68291},{-0.242151,0.782055,-0.574241}}}");
  }

  @Test
  public void testEigenvalues() {
    // a symmetric machine matrix on which the Schur form doesn't converge: the symmetric
    // decomposition takes over
    check(
        "m=N(Normal(SparseArray(Flatten(Map({#->1,Reverse(#)->1}&,{{1,11},{1,12},{3,13},{4,11},{4,15},{7,9},{9,15},{10,14}})),{15,15})));"
            + "Eigenvalues(m)", //
        "{-1.84776,1.84776,-1.41421,1.41421,-1.0,1.0,1.0,-1.0,0.765367,-0.765367,0.0,0.0,0.0,0.0,0.0}");
    check("Eigenvalues(m, 3)", //
        "{-1.84776,1.84776,-1.41421}");
    check("{vals,vecs}=Eigensystem(m);Chop(Max(Table(Norm(m.vecs[[k]]-vals[[k]]*vecs[[k]]),{k,15})))", //
        "0");
    check("Chop(Eigenvectors(m).Transpose(Eigenvectors(m))-IdentityMatrix(15))==ConstantArray(0,{15,15})", //
        "True");
    check("Eigenvalues({{-2,-2,4}, {-1,-3,7}, {2,4,6}})", //
        "{1+Sqrt(61),1-Sqrt(61),-1}");

    check("Eigenvalues({{1,0,0,0,0},{3,1,0,0,0},{6,3,2,0,0},{10,6,3,2,0},{15,10,6,3,2}})", //
        "{2,2,2,1,1}");
    // Abs(x)*Abs(y) -> Abs(x*y) contracts the mixed squares, e.g. 2*Abs(a(1,1))^2*Abs(a(1,2))^2
    // becomes 2*Abs(a(1,1)*a(1,2))^2 — the same value with fewer leaves
    check("mat = Array(a, {2,2}); Eigenvalues(mat.ConjugateTranspose(mat))[[1]] // FullSimplify", //
        "1/2*(Abs(a(1,1))^2+Abs(a(1,2))^2+Abs(a(2,1))^2+Abs(a(2,2))^2-Sqrt(Abs(a(1,1))^4+Abs(a(\n" //
            + "1,2))^4+2*Abs(a(1,1)*a(1,2))^2+Abs(a(2,1))^4+2*Abs(a(1,1)*a(2,1))^2-2*Abs(a(1,2)*a(\n" //
            + "2,1))^2+Abs(a(2,2))^4-2*Abs(a(1,1)*a(2,2))^2+2*Abs(a(1,2)*a(2,2))^2+2*Abs(a(2,1)*a(\n" //
            + "2,2))^2+4*a(1,1)*a(2,2)*Conjugate(a(1,2))*Conjugate(a(2,1))+4*a(1,2)*a(2,1)*Conjugate(a(\n" //
            + "1,1))*Conjugate(a(2,2))))");

    check("Eigenvalues({{1, 0, 0}, {-2, 1, 0}, {0, 1, 1}})", //
        "{1,1,1}");
    // a selected number of eigenvalues is determined symbolically too
    check("Eigenvalues({{1,2},{3,4}},1)", //
        "{1/2*(5+Sqrt(33))}");
    // ...which is the value (5+Sqrt(33))/2, only kept in expanded form
    check("Simplify(Eigenvalues({{1,2},{3,4}},1) == {(5+Sqrt(33))/2})", //
        "True");
    check("Together(Eigenvalues({{1,2},{3,4}},1))", //
        "{1/2*(5+Sqrt(33))}");
    check("Eigenvalues({{1,2},{3,4}},-1)", //
        "{1/2*(5-Sqrt(33))}");
    check("Eigenvalues({{2,0,0},{0,3,0},{0,0,1}},2)", //
        "{3,2}");
    check("Eigenvalues({{2,0,0},{0,3,0},{0,0,1}},-1)", //
        "{1}");
    check("Eigenvalues(DiagonalMatrix({x, y, z}),2)", //
        "{x,y}");
    check("Eigenvalues({{a,b},{c,d}},1)", //
        "{1/2*(a+d-Sqrt(a^2+4*b*c-2*a*d+d^2))}");
    check("Eigenvalues({{7}},-1)", //
        "{7}");
    check("Eigenvalues({{-1}},1)", //
        "{-1}");
    // print message: Eigenvalues: Cannot take eigenvalues 1 through 2 out of the total of 1
    // eigenvalues.
    check("Eigenvalues({{7}},-19)", //
        "Eigenvalues({{7}},-19)");
    check("Eigenvalues({{-1}},2)", //
        "Eigenvalues({{-1}},2)");
    check("Eigenvalues({{1,2},{3,4}},5)", //
        "Eigenvalues(\n" + //
            "{{1,2},\n" + //
            " {3,4}},5)");
    check(
        "Eigenvalues({{0,1,1,0,1,0,0,0},{1,0,0,1,0,1,0,0},{1,0,0,1,0,0,1,0},{0,1,1,0,0,0,0,1},{1,0,0,0,0,1,1,0},{0,1,0,0,1,0,0,1},{0,0,1,0,1,0,0,1},{0,0,0,1,0,1,1,0}})", //
        "{-3,3,-1,-1,-1,1,1,1}");

    // print message: Eigenvalues: Sequence specification (+n,-n,{+n},{-n},{m,n}) or {m,n,s}
    // expected at position 2 in Eigenvalues({{1,0},{0,1}},{1,1,1,1}).
    check("Eigenvalues( {{1,0},{0,1}},{1,1,1,1})", //
        "Eigenvalues({{1,0},{0,1}},{1,1,1,1})");
    check("Eigenvalues(SparseArray({{1.0, 2, 3}, {4, 5, 6}, {7, 8, 9}}))", //
        "{16.11684,-1.11684,-9.2965*10^-16}");

    check("Eigenvalues({{-3.0,-1.5,-3.0},{0,-1,0},{1,0,0}})", //
        "{-1.5+I*0.866025,-1.5+I*(-0.866025),-1.0}");
    check("Eigenvalues({{1.0, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{16.11684,-1.11684,-9.2965*10^-16}");

    // example from https://en.wikipedia.org/wiki/Eigenvalues_and_eigenvectors
    check("Eigenvalues({{2,0,0,0},{1,2,0,0},{0,1,3,0},{0,0,1,3}})", //
        "{3,3,2,2}");


    check("Eigenvalues({{1,1,1},{2,2,2},{3,3,3}})", //
        "{6,0,0}");

    check("Eigenvalues({{0,1,-1},{1,1,0},{-1,0,1}})", //
        "{2,-1,1}");
    check("Eigenvalues({{1, 0, 0}, {0, 1, 0}, {0, 0, 1}})", //
        "{1,1,1}");
    check("Eigenvalues({{1/3, 1/2, 3/5}, {1/2, 4/5, 1}, {3/5, 1, 9/7}})", //
        "{Root(-1+1195*#1-25400*#1^2+10500*#1^3&,3,0),Root(-1+1195*#1-25400*#1^2+10500*#1^\n"
            + "3&,2,0),Root(-1+1195*#1-25400*#1^2+10500*#1^3&,1,0)}");

    check("m = {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}", //
        "{{1,2,3},{4,5,6},{7,8,9}}");
    check("Roots(CharacteristicPolynomial(m,x)==0, x)", //
        "x==0||x==3/2*(5-Sqrt(33))||x==3/2*(5+Sqrt(33))");
    check("EigenValues(m)", //
        "{3/2*(5+Sqrt(33)),3/2*(5-Sqrt(33)),0}");

    // 4x4
    check("Eigenvalues(SparseArray({{1, 3} -> 2, {2, 2} -> 3, {3, 1} -> 1, {4, 2} -> 5}, {4, 4})) ", //
        "{3,-Sqrt(2),Sqrt(2),0}");

    // 3x3
    check("Eigenvalues({{1,2,3},{3,2,1},{2,1,3}})", //
        "{6,-Sqrt(2),Sqrt(2)}");
    check("Eigenvalues({{1.1, 2.2, 3.25}, {0.76, 4.6, 5}, {0.1, 0.1, 6.1}}) // N", //
        "{6.60674,4.52536,0.667901}");

    // Eigenvalues
    check("Eigenvalues({{-8, 12, 4}, {12, -20, 0}, {4, 0, -2}}) // N // Chop", //
        "{-27.59215,-4.6517,2.24386}");

    check("Eigenvalues(A)", //
        "Eigenvalues(A)");

    check("Eigenvalues({{a}})", //
        "{a}");
    // the eigenvalues of a triangular matrix are its diagonal elements
    check("Eigenvalues(DiagonalMatrix({x, y, z}))", //
        "{x,y,z}");
    // symbolic eigenvalues in canonical order
    check("Eigenvalues(DiagonalMatrix({x, y, z, w}))", //
        "{w,x,y,z}");
    check("Eigenvalues({{x, 1, 0}, {0, y, 1}, {0, 0, z}})", //
        "{x,y,z}");
    check("Eigenvalues({{x, 0, 0}, {1, y, 0}, {2, 3, z}})", //
        "{x,y,z}");
    // a numeric matrix keeps its eigenvalues sorted by decreasing absolute value
    check("Eigenvalues(DiagonalMatrix({1, 2, 3}))", //
        "{3,2,1}");
    check("Eigenvalues({{a, b}, {0, a}})", //
        "{a,a}");
    check("Eigenvalues({{a, b}, {0, d}})", //
        "{a,d}");
    check("Eigenvalues({{a,b}, {c,d}})", //
        "{1/2*(a+d-Sqrt(a^2+4*b*c-2*a*d+d^2)),1/2*(a+d+Sqrt(a^2+4*b*c-2*a*d+d^2))}");
    check("Eigenvalues({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{3/2*(5+Sqrt(33)),3/2*(5-Sqrt(33)),0}");
    check("Eigenvalues({{0.0,1.0,-1.0},{1.0,1.0,0.0},{-1.0,0.0,1.0}})", //
        "{2.0,-1.0,1.0}");
  }

  @Test
  public void testEigenvaluesComplexMatrix() {
    // Routes through LinearAlgebra.Eigenvalues#matrixComplexEval(FieldMatrix<Complex>, IAST)

    check("Eigenvalues("//
        + "{{5.42,3.26+I*0.643,-0.467+I*(-0.193)}," //
        + " {3.26+I*(-0.643),3.82,1.04+I*(-2.35)}," //
        + " {-0.467+I*0.193,1.04+I*2.35,4.88}})", //
        // a Hermitian matrix has real eigenvalues
        "{8.76846,5.16361,0.187924}");

    // Diagonal complex matrix: eigenvalues are exactly the diagonal entries.
    // Norms: |2-I|=Sqrt(5)~2.236 > |1+I|=Sqrt(2)~1.414 -> sorted descending by norm.
    check("Eigenvalues({{1.0 + I, 0.0}, {0.0, 2.0 - I}})", //
        "{2.0+I*(-1.0),1.0+I*1.0}");

    // Upper-triangular complex matrix: eigenvalues are the diagonal entries.
    // Norms: |2+3*I|=Sqrt(13) > |1+I|=Sqrt(2)
    check("Eigenvalues({{1.0 + I, 5.0}, {0.0, 2.0 + 3*I}})", //
        "{2.0+I*3.0,1.0+I*1.0}");

    // Hermitian complex matrix: eigenvalues are real.
    // Characteristic polynomial: lambda^2 - 5*lambda + 4 = 0 -> lambda in {4, 1}.
    // complexValues2List emits real-valued Complex entries as plain doubles.
    check("Eigenvalues({{2.0, 1.0 + I}, {1.0 - I, 3.0}})", //
        "{4.0,1.0}");
  }

  @Test
  public void testEigenvectors() {
    check("Eigenvectors({{-8, -6, 9, 10}, {-6, -4, 0, 6}, {0, 0, -4, 0}, {-10, -6, 9, 12}})", //
        "{{1,1,0,1},{0,3,2,0},{1,0,0,1},{0,0,0,0}}");

    check("Eigenvectors(x)", //
        "Eigenvectors(x)");
    // the single eigenvector of a 1 x 1 matrix is returned as a 1 x 1 matrix
    check("Eigenvectors({{5}})", //
        "{{1}}");
    check("Eigenvectors({{2,0},{0,3}})", //
        "{{0,1},{1,0}}");
    // a defective matrix is padded with zero vectors
    check("Eigenvectors({{1,1},{0,1}})", //
        "{{1,0},{0,0}}");
    // hermitian matrices; the denominators are pulled out of the complex components
    check("Eigenvectors({{2,I},{-I,2}})", //
        "{{I,1},{-I,1}}");
    check("Eigenvectors({{1,1+I},{1-I,2}})", //
        "{{1+I,2},{-1-I,1}}");
    // a selected number of eigenvectors is determined symbolically too
    check("Eigenvectors({{2,0,0},{0,3,0},{0,0,1}},2)", //
        "{{0,1,0},{1,0,0}}");

    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // slow because of first trying symbolic computation
      check("Eigenvectors({{1/3, 1/2, 3/5}, {1/2, 4/5, 1}, {3/5, 1, 9/7}}) // N", //
          "{{0.488797,0.792073,1.0},{-1.3983+I*(-1.49544*10^-11),-0.399603+I*(-3.33265*10^-13),1.0},{1.30633+I*(-4.69012*10^-12),-2.06866+I*(-1.40389*10^-12),1.0}}");
    }

    check("Eigenvectors({{Pi, 1/3}, {I, 5}})", //
        "{{-I*1/6*(-15+3*Pi+Sqrt(225+I*12-90*Pi+9*Pi^2)),1},{-2/(-15+3*Pi+Sqrt(225+I*12-\n" //
            + "90*Pi+9*Pi^2)),1}}");

    check("Eigenvectors(SparseArray({{1.0, 2.0, 3}, {4, 5, 6}, {7, 8, 9}}))", //
        "{{0.231971,0.525322,0.818673},{0.78583,0.0867513,-0.612328},{-0.408248,0.816497,-0.408248}}");


    check("Eigenvectors({{1, 0, 0}, {0, 1, 0}, {0, 0, 1}})", //
        "{{0,0,1},{0,1,0},{1,0,0}}");

    // only 2 eigenvectors => fill up with 0.0 vector
    // see https://github.com/Hipparchus-Math/hipparchus/issues/249
    check("Eigenvectors({{1,0,0},{-2,1,0},{0,0,1}})", //
        "{{0,0,1},{0,1,0},{0,0,0}}");
    check("Eigenvalues({{1,0,0},{-2,1,0},{0,0,1}})", //
        "{1,1,1}");

    check("Eigenvectors({{-8, -6, 9, 10}, {-6, -4, 0, 6}, {0, 0, -4, 0}, {-10, -6, 9, 12}})", //
        "{{1,1,0,1},{0,3,2,0},{1,0,0,1},{0,0,0,0}}");

    // TODO https://github.com/Hipparchus-Math/hipparchus/issues/337
    check("Eigenvectors({{1, 0, 0}, {-2, 1, 0}, {0, 1, 1}})", //
        "{{0,0,1},{0,0,0},{0,0,0}}");
    check("Eigenvectors({{1,0,0,0,0},{3,1,0,0,0},{6,3,2,0,0},{10,6,3,2,0},{15,10,6,3,2}})", //
        "{{0,0,0,0,1},{0,0,0,0,0},{0,0,0,0,0},{0,-1,3,-3,1},{0,0,0,0,0}}");
    check("Eigenvectors({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1/22*(-11+3*Sqrt(33)),1/44*(11+3*Sqrt(33)),1},{1/22*(-11-3*Sqrt(33)),1/44*(11-\n" //
            + "3*Sqrt(33)),1},{1,-2,1}}");

    check("Eigenvalues({{1.1, 2.2, 3.25}, {0.76, 4.6, 5}, {0.1, 0.1, 6.1}}) // MatrixForm", //
        "{6.60674,4.52536,0.667901}");
    check("Eigenvectors({{1.1, 2.2, 3.25}, {0.76, 4.6, 5}, {0.1, 0.1, 6.1}}) // MatrixForm", //
        "{{0.48687,0.833694,0.260598},\n" //
            + " {0.479424,0.873368,-0.085911},\n" //
            + " {0.985096,-0.171352,-0.0149803}}");
    check("Chop(Eigenvectors({{4.2, 7.2, 9.3}, {-2.1, 5.2, 1.3}, {1.5, 4.4, 3.2}})) // MatrixForm", //
        "{{0.873208,-0.110109+I*0.338016,0.32246+I*0.0845519},\n"
            + " {0.873208,-0.110109+I*(-0.338016),0.32246+I*(-0.0845519)},\n"
            + " {0.665539,0.370108,-0.648134}}");
    check("Eigenvectors(A)", //
        "Eigenvectors(A)");
    check("Eigenvectors({{a}})", //
        "{{1}}");
    check("Eigenvectors({{a, b}, {0, a}})", //
        "{{1,0},{0,0}}");
    check("Eigenvectors({{a, b}, {0, d}})", //
        "{{1,0},{-b/(a-d),1}}");
    check("Eigenvectors({{a, b}, {c, d}})", //
        "{{(-2*b)/(a-d+Sqrt(a^2+4*b*c-2*a*d+d^2)),1},{(-2*b)/(a-d-Sqrt(a^2+4*b*c-2*a*d+d^\n" //
            + "2)),1}}");

  }

  @Test
  public void testEigenvectorsIssue718() {
    check("Eigenvectors({{-1,-5},{0,4}})", //
        "{{-1,1},{1,0}}");
    check("{Normalize({-1,1}),Normalize({1,0}) }", //
        "{{-1/Sqrt(2),1/Sqrt(2)},{1,0}}");
    check("Eigenvectors({{-2,-2,4}, {-1,-3,7}, {2, 4, 6.00001}})", //
        "{{0.223932,0.482825,0.846602},{0.580105,0.74736,-0.323932},{0.894427,-0.447214,-7.22845*10^-18}}");

  }

  @Test
  public void testEigenvectorsIssue979() {
    // https://github.com/Hipparchus-Math/hipparchus/issues/337
    // TODO Hipparchus checks submatrices for singularity
    check("Eigenvectors({{1,0,0},\n" //
        + "{-2,1,0},\n"//
        + "{0,1,1}})", //
        "{{0,0,1},{0,0,0},{0,0,0}}");
  }

  @Test
  public void testFromPolarCoordinates() {
    // Evaluation point {r,5} is not a valid set of polar or hyperspherical coordinates.
    check("FromPolarCoordinates({r, 5})", //
        "FromPolarCoordinates({r,5})");
    // Evaluation point {r,Pi,p} is not a valid set of polar or hyperspherical coordinates.
    check("FromPolarCoordinates({r, Pi, p})", //
        "FromPolarCoordinates({r,Pi,p})");

    check("FromPolarCoordinates(SparseArray({r, t}))", //
        "{r*Cos(t),r*Sin(t)}");
    check("FromPolarCoordinates(SparseArray({r, t, p}))", //
        "{r*Cos(t),r*Cos(p)*Sin(t),r*Sin(p)*Sin(t)}");

    check("FromPolarCoordinates({r, t})", //
        "{r*Cos(t),r*Sin(t)}");
    check("FromPolarCoordinates({r, t, p})", //
        "{r*Cos(t),r*Cos(p)*Sin(t),r*Sin(p)*Sin(t)}");
    check("FromPolarCoordinates({{{r, t}, {1,0}}, {{2, Pi}, {1, Pi/2}}})", //
        "{{{r*Cos(t),r*Sin(t)},{1,0}},{{-2,0},{0,1}}}");
  }

  @Test
  public void testFromSphericalCoordinates() {
    check("FromSphericalCoordinates( {r, t, p} )", //
        "{r*Cos(p)*Sin(t),r*Sin(p)*Sin(t),r*Cos(t)}");
    check("FromSphericalCoordinates({{1, Pi/2, 0}, {2, 3/4*Pi, Pi}, {1, Pi/4, Pi/4}})", //
        "{{1,0,0},{-Sqrt(2),0,-Sqrt(2)},{1/2,1/2,1/Sqrt(2)}}");
  }

  @Test
  public void testGroupings() {
    // TODO
    // check("Groupings({{1, 2, 3, 4, 5}, {a, b, c, d, e}}, 3)", //
    // " ");
    check("Groupings({a, b, c, d, e, f}, 3)", //
        "{}");
    check("Groupings({a, b, c, d, e, f}, 2)", //
        "{{{{{{a,b},c},d},e},f},{a,{{{{b,c},d},e},f}},{{a,{{{b,c},d},e}},f},{a,{b,{{{c,d},e},f}}},{{{a,{{b,c},d}},e},f},{a,{{b,{{c,d},e}},f}},{{a,{b,{{c,d},e}}},f},{a,{b,{c,{{d,e},f}}}},{{{{a,{b,c}},d},e},f},{a,{{{b,{c,d}},e},f}},{{a,{{b,{c,d}},e}},f},{a,{b,{{c,{d,e}},f}}},{{{a,{b,{c,d}}},e},f},{a,{{b,{c,{d,e}}},f}},{{a,{b,{c,{d,e}}}},f},{a,{b,{c,{d,{e,f}}}}},{{{{a,b},{c,d}},e},f},{a,{{{b,c},{d,e}},f}},{{a,{{b,c},{d,e}}},f},{a,{b,{{c,d},{e,f}}}},{{{{a,b},c},{d,e}},f},{a,{{{b,c},d},{e,f}}},{{{a,b},{{c,d},e}},f},{a,{{b,c},{{d,e},f}}},{{{a,{b,c}},{d,e}},f},{a,{{b,{c,d}},{e,f}}},{{{a,b},{c,{d,e}}},f},{a,{{b,c},{d,{e,f}}}},{{{{a,b},c},d},{e,f}},{{a,b},{{{c,d},e},f}},{{a,{{b,c},d}},{e,f}},{{a,b},{c,{{d,e},f}}},{{{a,{b,c}},d},{e,f}},{{a,b},{{c,{d,e}},f}},{{a,{b,{c,d}}},{e,f}},{{a,b},{c,{d,{e,f}}}},{{{a,b},{c,d}},{e,f}},{{a,b},{{c,d},{e,f}}},{{{a,b},c},{{d,e},f}},{{{a,b},c},{d,{e,f}}},{{a,{b,c}},{{d,e},f}},{{a,{b,c}},{d,{e,f}}}}");
    check("Groupings({a, b, c, d, e}, 2)", //
        "{{{{{a,b},c},d},e},{a,{{{b,c},d},e}},{{a,{{b,c},d}},e},{a,{b,{{c,d},e}}},{{{a,{b,c}},d},e},{a,{{b,{c,d}},e}},{{a,{b,{c,d}}},e},{a,{b,{c,{d,e}}}},{{{a,b},{c,d}},e},{a,{{b,c},{d,e}}},{{{a,b},c},{d,e}},{{a,b},{{c,d},e}},{{a,{b,c}},{d,e}},{{a,b},{c,{d,e}}}}");
    check("Groupings({a, b, c, d, e}, 3)", //
        "{{{a,b,c},d,e},{a,{b,c,d},e},{a,b,{c,d,e}}}");
    check("Groupings(5, 3)", //
        "{{{1,2,3},4,5},{1,{2,3,4},5},{1,2,{3,4,5}}}");
    check("Groupings(4, 2)", //
        "{{{{1,2},3},4},{1,{{2,3},4}},{{1,{2,3}},4},{1,{2,{3,4}}},{{1,2},{3,4}}}");
  }

  @Test
  public void testHadamardMatrix() {
    check("HadamardMatrix(1)", //
        "{{1}}");
    check("HadamardMatrix(2)", //
        "{{1/Sqrt(2),1/Sqrt(2)},\n" //
            + " {1/Sqrt(2),-1/Sqrt(2)}}");
    // Method->Automatic is "Sequency", so the rows have 0,1,2,3 sign changes
    check("HadamardMatrix(4)", //
        "{{1/2,1/2,1/2,1/2},\n" //
            + " {1/2,1/2,-1/2,-1/2},\n" //
            + " {1/2,-1/2,-1/2,1/2},\n" //
            + " {1/2,-1/2,1/2,-1/2}}");
    check("HadamardMatrix(4,Method->\"Sequency\")==HadamardMatrix(4)", //
        "True");
    check("HadamardMatrix(4,Method->\"BitComplement\")", //
        "{{1/2,1/2,1/2,1/2},\n" //
            + " {1/2,-1/2,1/2,-1/2},\n" //
            + " {1/2,1/2,-1/2,-1/2},\n" //
            + " {1/2,-1/2,-1/2,1/2}}");
    check("HadamardMatrix(4,Method->\"GrayCode\")", //
        "{{1/2,1/2,1/2,1/2},\n" //
            + " {1/2,1/2,-1/2,-1/2},\n" //
            + " {1/2,-1/2,1/2,-1/2},\n" //
            + " {1/2,-1/2,-1/2,1/2}}");

    // the number of sign changes per row identifies the ordering
    check("Map(Count(Most(#)*Rest(#),_?Negative)&, HadamardMatrix(8))", //
        "{0,1,2,3,4,5,6,7}");
    check("Map(Count(Most(#)*Rest(#),_?Negative)&, HadamardMatrix(8,Method->\"BitComplement\"))", //
        "{0,7,3,4,1,6,2,5}");
    check("Map(Count(Most(#)*Rest(#),_?Negative)&, HadamardMatrix(8,Method->\"GrayCode\"))", //
        "{0,1,3,2,7,6,4,5}");

    // every ordering is symmetric, orthogonal and therefore self-inverse
    check("Transpose(HadamardMatrix(8))==HadamardMatrix(8)", //
        "True");
    check("HadamardMatrix(8).HadamardMatrix(8)==IdentityMatrix(8)", //
        "True");
    check("HadamardMatrix(16,Method->\"GrayCode\")" //
        + ".HadamardMatrix(16,Method->\"GrayCode\")==IdentityMatrix(16)", //
        "True");

    check("HadamardMatrix(4,WorkingPrecision->MachinePrecision)", //
        "{{0.5,0.5,0.5,0.5},\n" //
            + " {0.5,0.5,-0.5,-0.5},\n" //
            + " {0.5,-0.5,-0.5,0.5},\n" //
            + " {0.5,-0.5,0.5,-0.5}}");

    check("Normal(HadamardMatrix(4,TargetStructure->\"Sparse\"))==HadamardMatrix(4)", //
        "True");

    // the order is restricted to a power of 2
    check("HadamardMatrix(3)", //
        "HadamardMatrix(3)");
    check("HadamardMatrix(-2)", //
        "HadamardMatrix(-2)");
    check("HadamardMatrix(n)", //
        "HadamardMatrix(n)");
    // the structured TargetStructure values aren't supported
    check("HadamardMatrix(4,TargetStructure->\"Symmetric\")", //
        "HadamardMatrix(4,TargetStructure->Symmetric)");
  }

  @Test
  public void testHankelMatrix() {

    // no message
    check("HankelMatrix({x, y, z}, {z, a, b, c, d})", //
        "{{x,y,z,a,b},\n"//
            + " {y,z,a,b,c},\n"//
            + " {z,a,b,c,d}}");

    check("HankelMatrix({f, a, b, c, d},{d, y, z})", //
        "{{f,a,b},\n"//
            + " {a,b,c},\n"//
            + " {b,c,d},\n"//
            + " {c,d,y},\n"//
            + " {d,y,z}}");

    // Warning: the column element z and row element f at positions 3 and 1 are not
    // the same. Using column element.
    check("HankelMatrix({x, y, z}, {f, a, b, c, d})", //
        "{{x,y,z,a,b},\n"//
            + " {y,z,a,b,c},\n"//
            + " {z,a,b,c,d}}");
    // Warning: the column element d and row element x at positions 5 and 1 are not
    // the same. Using column element.
    check("HankelMatrix({f, a, b, c, d},{x, y, z})", //
        "{{f,a,b},\n"//
            + " {a,b,c},\n"//
            + " {b,c,d},\n"//
            + " {c,d,y},\n"//
            + " {d,y,z}}");
    check("HankelMatrix({a,b,c,d})", //
        "{{a,b,c,d},\n"//
            + " {b,c,d,0},\n"//
            + " {c,d,0,0},\n"//
            + " {d,0,0,0}}");
    check("HankelMatrix(4)", //
        "{{1,2,3,4},\n" //
            + " {2,3,4,0},\n" //
            + " {3,4,0,0},\n" //
            + " {4,0,0,0}}");
  }

  @Test
  public void testHermiteDecomposition() {
    check("m={{1,2,3},{5,4,3},{8,7,9}}", //
        "{{1,2,3},{5,4,3},{8,7,9}}");
    check("{u,r}=HermiteDecomposition(m)", //
        "{{{1,0,0},{3,1,-1},{-1,-3,2}},{{1,2,3},{0,3,3},{0,0,6}}}");
    check("Abs(Det(u))", //
        "1");
    check("u.m==r", //
        "True");

    check("m2={{1,2,3},{5,4,3}}", //
        "{{1,2,3},{5,4,3}}");
    check("{u,r}=HermiteDecomposition(m2)", //
        "{{{1,0},{5,-1}},{{1,2,3},{0,6,12}}}");

    // test singular matrix
    check("m={{1,2,3},{4,5,6},{7,8,9}}", //
        "{{1,2,3},{4,5,6},{7,8,9}}");
    check("{u,r}=HermiteDecomposition(m)", //
        "{{{1,0,0},{4,-1,0},{1,-2,1}},{{1,2,3},{0,3,6},{0,0,0}}}");
    check("{u,r}=HermiteDecomposition({{2,0,0,0},{0,2,0,0},{0,0,2,0},{0,0,0,2}})", //
        "{{{1,0,0,0},{0,1,0,0},{0,0,1,0},{0,0,0,1}},{{2,0,0,0},{0,2,0,0},{0,0,2,0},{0,0,0,\n"
            + "2}}}");
    check("{u,r}=HermiteDecomposition({{4,12,-3,5},{2,6,1,0},{-1,0,5,2},{8,4,10,1}})", //
        "{{{127,-264,99,15},{69,-143,54,8},{51,-106,40,6},{128,-266,100,15}},{{1,0,0,848},{\n"
            + "0,2,0,461},{0,0,1,341},{0,0,0,855}}}");
    check("{u,r}=HermiteDecomposition({{3,0,1,1},{0,1,0,0},{0,0,19,1},{0,0,0,3}})", //
        "{{{1,0,0,0},{0,1,0,0},{0,0,1,0},{0,0,0,1}},{{3,0,1,1},{0,1,0,0},{0,0,19,1},{0,0,\n"
            + "0,3}}}");
    check(
        "{u,r}=HermiteDecomposition({{ 5, 2, -1, 4, 0}, {3,8,2,0,6}, {1,-4,5,2,1}, {0,3,7,9,2}, {6,1,0,5,8}})", //
        "{{{-298,6,-69,5,257},{-51,1,-12,1,44},{-457,9,-106,8,394},{-270,5,-63,5,233},{-\n"
            + "703,14,-163,12,606}},{{1,0,0,0,2033},{0,1,0,1,348},{0,0,1,2,3116},{0,0,0,4,1841},{\n"
            + "0,0,0,0,4793}}}");
  }

  @Test
  public void testHermitianMatrixQ() {
    // example from https://en.wikipedia.org/wiki/Hermitian_matrix
    check("HermitianMatrixQ({{2, 2 + I, 4}, {2-I, 3, I}, {4, -I, 1}})", //
        "True");

    check("HermitianMatrixQ({{1, 3 + 4*I}, {3 - 4*I, 2}})", //
        "True");
    // the diagonal of a Hermitian matrix is real
    check("HermitianMatrixQ({{7*I, 6}, {6, 2}})", //
        "False");
    check("HermitianMatrixQ({{1.0, 2.0*I}, {-2.0*I, 1.0}})", //
        "True");
    check("m = {{0.5 + 2*I, 3}, {I, 4.5}}; HermitianMatrixQ(m.ConjugateTranspose(m))", //
        "True");
    check("HermitianMatrixQ({{1, 3 + 3*I}, {3 - 4*I, 2}})", //
        "False");
    check("HermitianMatrixQ(Table(Re(i)*Re(j), {i, 10}, {j, 10}))", //
        "True");
  }

  @Test
  public void testHessenbergDecomposition() {
    check("m = ({\n" //
        + "    {1.0, 2.9, 3.8, 4.7},\n" //
        + "    {5.6, 6.5, 7.4, 8.3},\n" //
        + "    {9.2, 10.1, 11.0, 12.9},\n" //
        + "    {13.8, 14.7, 15.6, 16.5}\n" //
        + "   });", //
        "");

    check("{p, h} = HessenbergDecomposition(m)", //
        "{\n" //
            + "{{1.0,0.0,0.0,0.0},\n" //
            + " {0.0,-0.319901,-0.662596,-0.677222},\n" //
            + " {0.0,-0.525551,-0.470638,0.708728},\n" //
            + " {0.0,-0.788327,0.582638,-0.197671}},\n" //
            + "{{1.0,-6.62994,-0.971553,-0.199829},\n" //
            + " {-17.50543,34.5077,9.12041,2.79619},\n" //
            + " {0.0,2.22233,-0.34559,0.0200774},\n" //
            + " {0.0,0.0,0.391391,-0.162112}}}");

    check("UpperTriangularMatrixQ(h, -1)", //
        "True");

    check("{p, h} = HessenbergDecomposition({{2.0,5,8,7},{5,2,2,8},{7,5,6,6},{5,4,4,8}})", //
        "{\n" //
            + "{{1.0,0.0,0.0,0.0},\n" //
            + " {0.0,-0.502519,-0.475751,-0.721897},\n" //
            + " {0.0,-0.703526,-0.260306,0.66128},\n" //
            + " {0.0,-0.502519,0.84018,-0.203895}},\n" //
            + "{{2.0,-11.65844,1.42005,0.253491},\n" //
            + " {-9.94987,14.53535,-5.31022,2.43082},\n" //
            + " {0.0,-1.83299,0.3897,-0.51527},\n" //
            + " {0.0,0.0,-3.8319,1.07495}}}");
  }

  @Test
  public void testHilbertMatrix() {
    check("HilbertMatrix(4)", //
        "{{1,1/2,1/3,1/4},\n" //
            + " {1/2,1/3,1/4,1/5},\n" //
            + " {1/3,1/4,1/5,1/6},\n" //
            + " {1/4,1/5,1/6,1/7}}");
    check("HilbertMatrix({2,3})", //
        "{{1,1/2,1/3},\n" //
            + " {1/2,1/3,1/4}}");
    check("HilbertMatrix({3,2})", //
        "{{1,1/2},\n" //
            + " {1/2,1/3},\n"//
            + " {1/3,1/4}}");

    check("Inverse(HilbertMatrix(3))", //
        "{{9,-36,30},\n" //
            + " {-36,192,-180},\n" //
            + " {30,-180,180}}");
  }

  @Test
  public void testHilbertMatrixApfloat() {
    IAST expr = F.HilbertMatrix(ApfloatNum.valueOf(new Apint("2")));
    ExprEvaluator exprEvaluator = new ExprEvaluator();
    IExpr result = exprEvaluator.eval(expr);
    assertEquals(result.toString(), //
        "{{1,1/2},\n" //
            + " {1/2,1/3}}");
  }

  @Test
  public void testIdentityMatrix() {
    check("IdentityMatrix(0)", //
        "{}");
    check("IdentityMatrix(1)", //
        "{{1}}");
    check("IdentityMatrix(3)", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");

    check("IdentityMatrix(3,SparseArray) // MatrixForm", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");

    check("IdentityMatrix(3,List)", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");

    check("IdentityMatrix(3)", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");
  }

  @Test
  public void testInverse() {
    check(
        "Chop(Inverse({{-0.677003+I*0.612372,-0.677003+I*(-0.612372),0.0}, {0.0,0.0,-1.0}, {I*(-0.408248),I*0.408248,0.0}}))", //
        "{{-0.738549,0,-1.10782+I*1.22475},{-0.738549,0,-1.10782+I*(-1.22475)},{0,-1.0,0}}");

    // message Inverse: Matrix {{0,1},{0,0}} is singular.
    check("Inverse({{0, 1.0}, {0, 0}})", //
        "Inverse(\n" //
            + "{{0,1.0},\n" //
            + " {0,0}})");

    check("Inverse(s*{{1,0,0},{0,1,0},{0,0,1}}-{{-1,1,1},{-4,-4,1},{1,1,1}})", //
        "{{(-5+3*s+s^2)/(-10+s+4*s^2+s^3),s/(-10+s+4*s^2+s^3),(5+s)/(-10+s+4*s^2+s^3)},\n"
            + " {(5-4*s)/(-10+s+4*s^2+s^3),(-2+s^2)/(-10+s+4*s^2+s^3),(-3+s)/(-10+s+4*s^2+s^3)},\n"
            + " {s/(-10+s+4*s^2+s^3),(2+s)/(-10+s+4*s^2+s^3),(8+5*s+s^2)/(-10+s+4*s^2+s^3)}}");
    check("N(Inverse({{1,2.0},{3,4}}),50)", //
        "{{-2.0,1.0},{1.5,-0.5}}");

    check("Inverse({{1,2},{3,4}})", "{{-2,1},\n" + " {3/2,-1/2}}");
    check("Inverse({{1,2.0},{3,4}})", "{{-2.0,1.0},\n" + " {1.5,-0.5}}");

    // the inverse of a sparse array is a list
    check("Head(Inverse(SparseArray({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})))", //
        "List");
    check("Normal(Inverse(SparseArray({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})))", //
        "{{-3,2,0},\n" + " {2,-1,0},\n" + " {1,-2,1}}");

    check("Inverse(-2)", //
        "Inverse(-2)");
    check("Inverse({{}})", //
        "Inverse({{}})");
    check("Inverse({{a,b,c}, {d,e,f}, {x,y,z}})", //
        "{{(-f*y+e*z)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(c*y-b*z)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(-c*e+b*f)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z)},\n"
            + " {(f*x-d*z)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(-c*x+a*z)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(c*d-a*f)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z)},\n"
            + " {(-e*x+d*y)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(b*x-a*y)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z),(-b*d+a*e)/(-c*e*x+b*f*x+c*d*y-a*f*y-b*d*z+a*e*z)}}");
    check("Inverse({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})", //
        "{{-3,2,0},\n" //
            + " {2,-1,0},\n" + " {1,-2,1}}");
    check("Inverse({{1, 0}, {0, 0}})", //
        "Inverse(\n" //
            + "{{1,0},\n" + " {0,0}})");
    check("Inverse({{1, 0, 0}, {0, Sqrt(3)/2, 1/2}, {0,-1 / 2, Sqrt(3)/2}})", //
        "{{1,0,0},\n" //
            + " {0,Sqrt(3)/2,-1/2},\n" + " {0,1/2,Sqrt(3)/2}}");
    check("Inverse({{u, v}, {v, u}})", //
        "{{u/(u^2-v^2),-v/(u^2-v^2)},\n" //
            + " {-v/(u^2-v^2),u/(u^2-v^2)}}");
    check("Inverse({{1.4, 2}, {3, -6.7}})", //
        "{{0.435631,0.130039},\n" //
            + " {0.195059,-0.0910273}}");
    check("Inverse(HilbertMatrix(5))", //
        "{{25,-300,1050,-1400,630},\n" //
            + " {-300,4800,-18900,26880,-12600},\n" + " {1050,-18900,79380,-117600,56700},\n"
            + " {-1400,26880,-117600,179200,-88200},\n" + " {630,-12600,56700,-88200,44100}}");
    check("Inverse({{u, v}, {v, u}}).{{u, v}, {v, u}}  // Simplify", //
        "{{1,0}," //
            + "{0,1}}");
    check("Inverse({{1,2}, {1,2}})", //
        "Inverse(\n" //
            + "{{1,2},\n" + " {1,2}})");
    check("m = {{a, b}, {c, d}};Inverse(m).m ", //
        "{{(-b*c)/(-b*c+a*d)+(a*d)/(-b*c+a*d),0},\n" //
            + " {0,(-b*c)/(-b*c+a*d)+(a*d)/(-b*c+a*d)}}");
    check("Inverse(m).m // Together", //
        "{{1,0},{0,1}}");
  }

  @Test
  public void testLeastSquares() {
    check("LeastSquares({{3.2, 2.2, 1.2}, {2.1, 7.1, 8.5}, {9.5, 6.7, 3.7}}, {7, 8, 9})", //
        "{73.94988,-174.3795,128.3294}");
    // {-1577780898195/827587904419-11087326045520/827587904419*I,
    // 35583840059240/5793115330933+275839049310660/5793115330933*I,
    // -3352155369084/827587904419-28321055437140/827587904419*I}
    check("LeastSquares({{1,1},{1,2},{1,3.0}},{})", //
        "LeastSquares(\n" + //
            "{{1,1},\n" + //
            " {1,2},\n" + //
            " {1,3.0}},{})");
    check("Table(Complex(i,Rational(2 * i + 2 + j, 1 + 9 * i + j)),{i,0,3},{j,0,2})", //
        "{{I*2,I*3/2,I*4/3},{1+I*2/5,1+I*5/11,1+I*1/2},{2+I*6/19,2+I*7/20,2+I*8/21},{3+\n"
            + "I*2/7,3+I*9/29,3+I*1/3}}");
    check(
        "LeastSquares(Table(Complex(i,Rational(2 * i + 2 + j, 1 + 9 * i + j)),{i,0,3},{j,0,2}), {1,1,1,1})", //
        "{-1577780898195/827587904419-I*11087326045520/827587904419,35583840059240/\n"
            + "5793115330933+I*275839049310660/5793115330933,-3352155369084/827587904419-\n"
            + "I*28321055437140/827587904419}");

    check("LeastSquares({{1, 1}, {1, 2}, {1, 3.0}}, {7, 7, 8})", //
        "{6.33333,0.5}");
    check("LeastSquares(SparseArray({{1, 1}, {1, 2}, {1, 3.0}}), SparseArray({7, 7, 8}))", //
        "{6.33333,0.5}");

    check("LeastSquares({{1, 1}, {1, 2}, {1, 3}}, {7, 7, 8})", //
        "{19/3,1/2}");
    check("LeastSquares({{1, 1}, {1, 2}, {1, 3}}, {7, 7, x})", //
        "{35/3-2/3*x,-7/2+x/2}");
  }

  @Test
  public void testLinearSolve() {
    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1,1,1})", //
        "{-1,1,0}");
    // an inconsistent system; a singular machine number system gets the solution of minimal norm
    check("Check(LinearSolve({{3., -6.}, {-1., 2.}}, {2., 5.}), nosolution)", //
        "nosolution");
    check("LinearSolve({{3., -6.}, {-1., 2.}}, {9., -3.})", //
        "{0.6,-1.2}");
    check("LinearSolve({{1., 1., 1.}, {2., 2., 2.}}, {3., 6.})", //
        "{1.0,1.0,1.0}");
    check("LinearSolve({{3, -6}, {-1, 2}}, {9, -3})", //
        "{3,0}");


    check(
        "LinearSolve({ { 1/10, 6/5, 1/9 },{ 1, 59/45, 1/10 },{6/5, 1/10, 1/9 } },{ 1/10, 6/5, 1/9 })", //
        "{99109/101673,10898/11297,-9034/869}");
    check(
        "{ { 1/10, 6/5, 1/9 },{ 1, 59/45, 1/10 },{6/5, 1/10, 1/9 } }.{99109/101673,10898/11297,-9034/869}", //
        "{1/10,6/5,1/9}");

    // github issue #44
    check("LinearSolve({{1,0,-1,0},{0,1,0,-1},{1,-2,-1,0},{-1,0,3,1}}," //
        + "{0.06,0.06,-0.4,-0.06})", //
        "{-0.025,0.23,-0.085,0.17}");

    check("LinearSolve({{a, b, c, d}}, {x})", //
        "{x/a,0,0,0}");
    check("LinearSolve({{a, b,c,d,e}, {f,g,h,i,j}}, {x, y})", //
        "{(g*x-b*y)/(-b*f+a*g),(-f*x+a*y)/(-b*f+a*g),0,0,0}");
    check("LinearSolve({{a,b,c,d,e}, {f,g,h,i,j}, {k,l,m,n,o}}, {x,y,z})", //
        "{(-h*l*x+g*m*x+c*l*y-b*m*y-c*g*z+b*h*z)/(-c*g*k+b*h*k+c*f*l-a*h*l-b*f*m+a*g*m),(h*k*x-f*m*x-c*k*y+a*m*y+c*f*z-a*h*z)/(-c*g*k+b*h*k+c*f*l-a*h*l-b*f*m+a*g*m),(-g*k*x+f*l*x+b*k*y-a*l*y-b*f*z+a*g*z)/(-c*g*k+b*h*k+c*f*l-a*h*l-b*f*m+a*g*m),\n" //
            + "0,0}");
    // underdetermined system:
    check("LinearSolve({{1, 2, 3}, {4, 5, 6}}, {6, 15})", //
        "{0,3,0}");

    // overdetermined system with a solution:
    check("LinearSolve({{1}, {2}}, {3, 6})", //
        "{3}");
    check("LinearSolve({{1, 2}, {3, 4}, {5, 6}}, {1, 2, 3})", //
        "{0,1/2}");
    // overdetermined system without a solution:
    check("LinearSolve({{1}, {2}}, {3, 7})", //
        "LinearSolve(\n" + "{{1},\n" + " {2}},{3,7})");
    check("LinearSolve({{1}, {2}, {3}}, {1, 2, 4})", //
        "LinearSolve(\n" + "{{1},\n" + " {2},\n" + " {3}},{1,2,4})");
    // the number of equations doesn't match the number of rows:
    check("LinearSolve({{1}, {2}}, {3, 6, 9})", //
        "LinearSolve(\n" + "{{1},\n" + " {2}},{3,6,9})");

    // linear equations have no solution
    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, -2, 1})", //
        "LinearSolve(\n" + "{{1,2,3},\n" + " {4,5,6},\n" + " {7,8,9}},{1,-2,1})");

    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, 1, 1})", //
        "{-1,1,0}");
    check("LinearSolve({{1, 2}, {3, 4}}, {1, {2}})", //
        "LinearSolve(\n" + "{{1,2},\n" + " {3,4}},{1,{2}})");

    check("LinearSolve({{1, 1, 1}, {1, 2, 3}, {1, 4, 9}}, {1, 2, 3})", //
        "{-1/2,2,-1/2}");
    check("LinearSolve(N({{1, 1, 1}, {1, 2, 3}, {1, 4, 9}}), N({1, 2, 3}))", //
        "{-0.5,2.0,-0.5}");
    check("LinearSolve({{a, b}, {c, d}}, {x, y})", //
        "{(d*x-b*y)/(-b*c+a*d),(-c*x+a*y)/(-b*c+a*d)}");
    check("LinearSolve({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}}, {1, 2, 3})", //
        "{0,1,2}");
    check("{{1, 1, 0}, {1, 0, 1}, {0, 1, 1}} . {0, 1, 2}", //
        "{1,2,3}");
    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, 1, 1})", //
        "{-1,1,0}");
    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, -2, 3})", //
        "LinearSolve(\n" + "{{1,2,3},\n" + " {4,5,6},\n" + " {7,8,9}},{1,-2,3})");
    check("LinearSolve({1, {2}}, {1, 2})", //
        "LinearSolve({1,{2}},{1,2})");
  }

  @Test
  public void testLinearSolveRadicalCosines() {
    // The LU steps cancel fractions whose coefficients lie in Q(Sqrt(2),Sqrt(3)); over IExpr
    // coefficients two of those GCDs took several seconds each. Now they run in the number field.
    // Roots from a 50 digit solve: 0.63991519622033242272, 0.75145976466452541197,
    // 1.1478791808063615053
    check(
        "N(LinearSolve({{Cos(7/36*Pi),-Cos(Pi/9),1},{1/Sqrt(2),-Cos(7/36*Pi),1},"
            + "{1/2,-Cos(5/18*Pi),1}},{(1+Sqrt(3))/(2*Sqrt(2)),Cos(Pi/18),Cos(Pi/18)}))", //
        "{0.639915,0.75146,1.14788}");
  }

  @Test
  public void testLinearSolveFunction001() {
    check("lsf=LinearSolve({{1, 2}, {3, 4}})", //
        "LinearSolveFunction(Matrix dimensions: {2,2})");
    check("lsf({5, 6})", //
        "{-4,9/2}");
    check("lsf({{5, 6}, {7, 8}})", //
        "{{-3,-4},\n" //
            + " {4,5}}");
    check("lsf({{5,6,7}, {8,9,10}})", //
        "{{-2,-3,-4},\n" //
            + " {7/2,9/2,11/2}}");
    // error: LinearSolveFunction: Coefficient matrix and target vector or matrix do not have the
    // same dimensions.
    check("lsf({{5, 6}, {7, 8},{9,10}})", //
        "LinearSolveFunction(Matrix dimensions: {2,2})[\n" //
            + "{{5,6},\n" + " {7,8},\n" + " {9,10}}]");
  }

  @Test
  public void testLinearSolveFunction002() {
    check("lsf=LinearSolve(HilbertMatrix(6));", //
        "");
    check("lsf({1,1,1,1,1,1})", //
        "{-6,210,-1680,5040,-6300,2772}");
  }

  @Test
  public void testLinearSolveFunction003() {
    check("lsf=LinearSolve(N(HilbertMatrix(6)));", //
        "");
    check("lsf({1,1,1,1,1,1})", //
        "{-6.0,210.0,-1680.0,5040.0,-6300.0,2772.0}");
  }

  @Test
  public void testLinearSolveFunction004() {
    check("lsf=LinearSolve(N(HilbertMatrix(6),30));", //
        "");
    check("lsf({1,1,1,1,1,1})", //
        // the condition number of the Hilbert matrix costs the solution digits
        "{-6,210,-1680,5040,-6300,2772}");
  }

  @Test
  public void testLowerTriangularize() {

    check("LowerTriangularize({{1,0},{{1,0},{0,1}}})", //
        "LowerTriangularize({{1,0},{{1,0},{0,1}}})");

    check("Normal(LowerTriangularize(SparseArray({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}})))", //
        "{{a,0,0,0},{d,e,0,0},{h,i,j,0},{l,m,n,o}}");
    check("LowerTriangularize({{1,0}, {0,1}},{})", //
        "LowerTriangularize({{1,0},{0,1}},{})");
    check("LowerTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}}, -1)", //
        "{{0,0,0,0},\n" + " {d,0,0,0},\n" + " {h,i,0,0},\n" + " {l,m,n,0}}");
    check("LowerTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}})", //
        "{{a,0,0,0},\n" + " {d,e,0,0},\n" + " {h,i,j,0}}");

    check("LowerTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}})", //
        "{{a,0,0,0},\n" + " {d,e,0,0},\n" + " {h,i,j,0},\n" + " {l,m,n,o}}");
  }

  @Test
  public void testLowerTriangularMatrixQ() {
    check("m={{0, 0, 0}, {1, 2, 0}, {2, 3, 0}}", //
        "{{0,0,0},{1,2,0},{2,3,0}}");
    check("LowerTriangularMatrixQ(m,-1)", //
        "False");
    check("LowerTriangularMatrixQ(m)", //
        "True");

    check("s = SparseArray({{1, 1} -> 2, {2, 1} -> 1, {3, 2} -> 5}, {3, 3});", //
        "");
    check("LowerTriangularMatrixQ(s)", //
        "True");
  }

  @Test
  public void testLUDecomposition() {
    // check("LUDecomposition({{1, 2, 3}, {3, 4, 11}, {13, 7, 8}})",
    // "{{{1,2,3},{3,-2,2},{13,19/2,-50}},{1,2,3},0}");
    check("LUDecomposition({{1, 2, 3}, {3, 4, 11}, {13, 7, 8}})", //
        "{\n" + "{{1,0,0},\n" //
            + " {3,1,0},\n" //
            + " {13,19/2,1}},\n" //
            + "{{1,2,3},\n" //
            + " {0,-2,2},\n" //
            + " {0,0,-50}},{1,2,3}}");

    // check(
    // "LUBackSubstitution({{{1,2,3},{3,-2,2},{13,19/2,-50}},{1,2,3},0},{10,11,12})"
    // ,
    // "{-11/4,33/4,-5/4}");



    // check("LUDecomposition({{1,2},{3,4}})", "{{{1,2},{3,-2}},{1,2},0}");
    check("LUDecomposition({{0}},Sqrt(2)/2)", //
        "LUDecomposition(\n" + "{{0}},1/Sqrt(2))");
    check("LUDecomposition({{1,2},{3,4}})", "{\n" //
        + "{{1,0},\n" + " {3,1}},\n" + "{{1,2},\n" + " {0,-2}},{1,2}}");
    check("LUDecomposition({{1,1},{5,-8}})", "{\n" //
        + "{{1,0},\n" + " {5,1}},\n" + "{{1,1},\n" + " {0,-13}},{1,2}}");
  }
  // @Test
  // public void testSystem102() {
  // check("LUBackSubstitution({{{1,2},{3,-2}},{1,2},0},{1,2})", "{0,1/2}");
  // }

  @Test
  public void testMatrices() {
    check("Table(a(i0, j), {i0, 2}, {j, 2})", //
        "{{a(1,1),a(1,2)},{a(2,1),a(2,2)}}");
    check("Array(a, {2, 2})", //
        "{{a(1,1),a(1,2)},{a(2,1),a(2,2)}}");
    check("ConstantArray(0, {3, 2})", //
        "{{0,0},{0,0},{0,0}}");
    check("DiagonalMatrix({a, b, c})", //
        "{{a,0,0},\n" + " {0,b,0},\n" + " {0,0,c}}");
    check("IdentityMatrix(3)", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n"//
            + " {0,0,1}}");
    check("IdentityMatrix({2,3})", //
        "{{1,0,0},\n" //
            + " {0,1,0}}");
  }

  @Test
  public void testMatrixMinimalPolynomial() {
    check("MatrixMinimalPolynomial({{5}}, x)", //
        "-5+x");
    check("MatrixMinimalPolynomial({{2, 0}, {0, 2}}, x)", //
        "-2+x");

    check("MatrixMinimalPolynomial({{2, 1}, {0, 2}}, x)", //
        "4-4*x+x^2");
    check("MatrixMinimalPolynomial({{1, 0}, {0, 2}}, x)", //
        "2-3*x+x^2");
    check("MatrixMinimalPolynomial({{1, 1, 0}, {0, 1, 0}, {0, 0, 1}}, x)", //
        "1-2*x+x^2");

    check("MatrixMinimalPolynomial({{0,0},{0,0}}, {{-1}})", //
        "MatrixMinimalPolynomial({{0,0},{0,0}},{{-1}})");

    // wikipedia
    check("MatrixMinimalPolynomial({{1, -1, -1}, {1, -2, 1}, {0, 1, -3}}, x)", //
        "-1+x+4*x^2+x^3");


    check("MatrixMinimalPolynomial({{3, -1, 0}, {0, 2, 0}, {1, -1, 2}}, x)", //
        "6-5*x+x^2");
    check("CharacteristicPolynomial({{3, -1, 0}, {0, 2, 0}, {1, -1, 2}}, x)", //
        "12-16*x+7*x^2-x^3");
    check("Factor(6-5*x+x^2)", //
        "(-3+x)*(-2+x)");
    check("Factor(12-16*x+7*x^2-x^3)", //
        "(2-x)^2*(3-x)");
  }

  @Test
  public void testMatrixPower() {
    // a power <= 0 of a singular matrix needs the inverse
    check("MatrixPower({{0,-2,-2},{4,-2,-4},{4,0,-2}},0)", //
        "MatrixPower(\n" //
            + "{{0,-2,-2},\n" //
            + " {4,-2,-4},\n" //
            + " {4,0,-2}},0)");
    check("MatrixPower({{1,2},{2,4}},-1)", //
        "MatrixPower(\n" //
            + "{{1,2},\n" //
            + " {2,4}},-1)");
    check("MatrixPower({{a,2},{3,4}},3)", "{{24+12*a+a^3,44+8*a+2*a^2},\n" //
        + " {66+12*a+3*a^2,112+6*a}}");


    // github #121 - print error
    check("MatrixPower({{2},{1}},2)", //
        "MatrixPower({{2},{1}},2)");
    check("MatrixPower({{1, 0}, {0}}, 2)", //
        "MatrixPower({{1,0},{0}},2)");
    // repeated squaring: 31 products
    check("MatrixPower({{1,0}, {0,1}},2147483647)", //
        "{{1,0},\n" //
            + " {0,1}}");

    check("MatrixPower({{1, 2}, {2, 5}}, -3)", //
        "{{169,-70},\n" + //
            " {-70,29}}");
    check("MatrixPower({{1, 2}, {1, 1}}, 10)", //
        "{{3363,4756},\n" + //
            " {2378,3363}}");

    check("MatrixPower({{1,2},{3,4}},3)", //
        "{{37,54},\n" //
            + " {81,118}}");
    check("MatrixPower({{1,2},{3,4}},1)", //
        "{{1,2},\n {3,4}}");
    check("MatrixPower({{1,2},{3,4}},0)", //
        "{{1,0},\n"//
            + " {0,1}}");
  }

  @Test
  public void testMatrixQ() {
    check("MatrixQ({{1, 2, 3}, {3, 4, 11}, {13, 7, 8}})", //
        "True");
    check("MatrixQ({{1, 2, 3}, {3, 4, 11}, {13, 7, 8, 6}})", //
        "False");

    check("MatrixQ( )", //
        "MatrixQ()");
    check("MatrixQ({})", //
        "False");
    check("MatrixQ({{}})", //
        "True");
    check("MatrixQ({{}}, NumberQ)", //
        "True");
    check("MatrixQ({{a, b, f}, {c, d, e}})", //
        "True");
    check("MatrixQ(SparseArray({{1, 3}, {4.0, 3/2}}), NumberQ)", //
        "True");
    check("MatrixQ({{1, 3}, {4.0, 3/2}}, NumberQ)", //
        "True");
    // the test reaches the last row and the first column
    check("MatrixQ({{y}}, NumberQ)", //
        "False");
    check("MatrixQ({{7, 5}, {9, z}}, NumberQ)", //
        "False");
    check("MatrixQ({{6, 10}, {12, 14}}, EvenQ)", //
        "True");
    check("MatrixQ(SparseArray({{w, 5}, {9, 2}}), NumberQ)", //
        "False");
    check("MatrixQ(SparseArray({{5, w}, {9, 2}}), NumberQ)", //
        "False");
  }

  @Test
  public void testMatrixRankOfInexactMatrix() {
    // the singular values which aren't smaller than 100*$MachineEpsilon times the largest one
    check("MatrixRank(DiagonalMatrix({5.0,#*5.0*$MachineEpsilon}))&/@{99.5,100,101}", //
        "{1,2,2}");
    check("Length(SingularValueList(DiagonalMatrix({5.0,#*5.0*$MachineEpsilon})))&/@{99.5,100,101}", //
        "{1,2,2}");
    check("MatrixRank({{2.0,6.0},{1.0,3.0+3.0*^-15}})", //
        "1");
    check("MatrixRank({{1.0+I,2.0},{3.0+3.0*I,6.0+1.0*^-15*I}})", //
        "1");
    check("MatrixRank({{1.0,Sqrt(2)},{Sqrt(2),2}})", //
        "1");
    check("{MatrixRank({{4.0*^250,0},{0,3.0*^250}}),MatrixRank({{0.0,0.0},{0.0,0.0}})}", //
        "{2,0}");
    // the tolerance is relative to the largest singular value
    check("{MatrixRank({{5000.0,0},{0,1.0*^-7}},Tolerance->1*^-10),"
        + "MatrixRank({{0.002,0},{0,1.0*^-7}},Tolerance->1*^-6)}", //
        "{1,2}");
    // an exact matrix has an exact rank
    check("MatrixRank({{7,0},{0,1/10^30}},Tolerance->1/10)", //
        "2");
    // elimination loses all digits of the last rows
    check("MatrixRank(N(HilbertMatrix(38),95))", //
        "38");
    check("{MatrixRank({{1`25,2},{3,6+10^-24}}),MatrixRank({{1`25,2},{3,6+10^-12}}),"
        + "MatrixRank({{1`25,2},{3,6+10^-12}},Tolerance->10^-8)}", //
        "{1,2,1}");
    check("RowReduce(N(HilbertMatrix(38),95))//Dimensions", //
        "{38,38}");
  }

  @Test
  public void testMatrixRankOfFewDigits() {
    check("Table(MatrixRank(SetPrecision({{5,1},{2,3}},p)),{p,1,6})", //
        "{2,2,2,2,2,2}");
    check("Table(MatrixRank(SetPrecision({{5,1},{10,2}},p)),{p,1,6})", //
        "{1,1,1,1,1,1}");
    check("MatrixRank({{4`2,0},{0,4`2}})", //
        "2");
  }

  @Test
  public void testRegularMatrixOfDifferentSizes() {
    check("MatrixPower({{2.0*^10,0.0},{0.0,4.0*^-10}},-1)", //
        "{{5.*10^-11,0.0},\n" //
            + " {0.0,2.5*10^9}}");
    check("RegionMember(Parallelepiped({0.0,0.0},{{3.0*^8,0.0},{0.0,2.0*^-7}}),{2.0,1.0*^-7})", //
        "True");
    check("MatrixPower({{1.0,3.0},{2.0,6.0}},-1)//Head", //
        "MatrixPower");
  }

  @Test
  public void testMatrixRank() {
    // Tolrance test
    check("MatrixRank({{1.5, 4.75, -3.2}, {-1.7, 6.7, -9.3}, {4.9, -8.65, 15.4}})", //
        "2");
    check(
        "MatrixRank({{1.5, 4.75, -3.2}, {-1.7, 6.7, -9.3}, {4.9, -8.65, 15.4}}, Tolerance -> 1*^-14)", //
        "2");


    check("MatrixRank({{}})", //
        "0");
    // github #232
    check("RowReduce({{1,2,3,4,5},{2,4,6,8,11},{3,6,9,12,14},{4,8,12,16,20}})", //
        "{{1,2,3,4,0},\n" //
            + " {0,0,0,0,1},\n" //
            + " {0,0,0,0,0},\n" //
            + " {0,0,0,0,0}}");
    check("MatrixRank({{1,2,3,4,5},{2,4,6,8,11},{3,6,9,12,14},{4,8,12,16,20}})", //
        "2");

    check("MatrixRank({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})", //
        "3");

    check("MatrixRank({{a, b}, {3*a, 3*b}})", //
        "1");

    check("MatrixRank({{1, 0}, {0}})", //
        "MatrixRank({{1,0},{0}})");

    check("MatrixRank({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "2");

    check("MatrixRank({{1, 0}, {3, 2}, {7, 2}, {8, 1}})", //
        "2");

    check("MatrixRank({{a, b}, {c, d}})", //
        "2");

    check("MatrixRank({{a, b}, {2*a, 2*b}})", //
        "1");

    check("MatrixRank({{1., 2., 3.}, {4., 5., 6.}, {7., 8., 9.}})", //
        "2");

    check("MatrixRank({{1, I}, {I, -1}})", //
        "1");

    check("MatrixRank({{1, 2, 3, 4.0 },\n" + //
        "{ 1, 1, 1, 1 },\n" + //
        "{ 2, 3, 4, 5 },\n" + //
        "{ 2, 2, 2, 2 }})", //
        "2");

    check("MatrixRank({{ 1.0, 2.0, 3.0, 4.0 },\n" + //
        "{ 1.0, 1.0, 1.0, 1.0 },\n" + //
        "{ 2.0, 3.0, 4.0, 5.0 },\n" + //
        "{ 2.0, 2.0, 2.0, 2.0 }})", //
        "2");
  }

  @Test
  public void testMinorsOfOrderOne() {
    // the minors of order 1 are the elements, also of a single column
    check("Minors({{7}}, 1)", //
        "{{7}}");
    check("Minors({{4},{-2}}, 1)", //
        "{{4},\n {-2}}");
    check("Minors({{4},{-2}}, 1, f)", //
        "{{f({{4}})},\n {f({{-2}})}}");
  }

  @Test
  public void testMinors() {
    check("Minors({{a, b, c}}, 1)", //
        "{{a,b,c}}");
    check("Minors({{a, b, c}}, 2)", //
        "{}");

    check("Minors({{a, b, c},{d, e, f}},0)", //
        "{{1}}");
    check("Minors({{a, b, c},{d, e, f}},1)", //
        "{{a,b,c},\n" //
            + " {d,e,f}}");
    check("Minors({{a, b, c},{d, e, f}},2)", //
        "{{-b*d+a*e,-c*d+a*f,-c*e+b*f}}");
    check("Minors({{a, b, c},{d, e, f}},3)", //
        "{}");
    check("Minors({{a, b},{c,d},{e, f}},1)", //
        "{{a,b},\n" //
            + " {c,d},\n" //
            + " {e,f}}");
    check("Minors({{a, b},{c,d},{e, f}},2)", //
        "{{-b*c+a*d},\n" //
            + " {-b*e+a*f},\n" //
            + " {-d*e+c*f}}");

    check("(mat = Table(i^2 + i j + j^3, {i, 4}, {j, 4})) // MatrixForm", //
        "{{3,11,31,69},\n" //
            + " {7,16,37,76},\n" //
            + " {13,23,45,85},\n" //
            + " {21,32,55,96}}");
    check("Minors(mat,3) // MatrixForm", //
        "{{-24,-84,-96,-36},\n" //
            + " {-72,-252,-288,-108},\n" //
            + " {-72,-252,-288,-108},\n" //
            + " {-24,-84,-96,-36}}");

    check("Subsets({a, b, c}, {2})", //
        "{{a,b},{a,c},{b,c}}");

    check("Minors({{a}})", //
        "{{1}}");
    check("Minors({ {a},{b},{c} })", //
        "{{1}}");
    check("Minors({ { } })", //
        "{}");
    check("Minors({ { },{} })", //
        "{}");


    // https://en.wikipedia.org/wiki/Minor_(linear_algebra)
    check("Minors({{1,4,7},{3,0,5},{-1,9,11}})", //
        "{{-12,-16,20},\n" //
            + " {13,18,-19},\n" //
            + " {27,38,-45}}");

    check("m0 = Array(Subscript(a, ##) &, {3, 3})", //
        "{{Subscript(a,1,1),Subscript(a,1,2),Subscript(a,1,3)},{Subscript(a,2,1),Subscript(a,\n"
            + "2,2),Subscript(a,2,3)},{Subscript(a,3,1),Subscript(a,3,2),Subscript(a,3,3)}}");
    check("Minors(m0)", //
        "{{-Subscript(a,1,2)*Subscript(a,2,1)+Subscript(a,1,1)*Subscript(a,2,2),-Subscript(a,\n" //
            + "1,3)*Subscript(a,2,1)+Subscript(a,1,1)*Subscript(a,2,3),-Subscript(a,1,3)*Subscript(a,\n" //
            + "2,2)+Subscript(a,1,2)*Subscript(a,2,3)},\n" //
            + " {-Subscript(a,1,2)*Subscript(a,3,1)+Subscript(a,1,1)*Subscript(a,3,2),-Subscript(a,\n" //
            + "1,3)*Subscript(a,3,1)+Subscript(a,1,1)*Subscript(a,3,3),-Subscript(a,1,3)*Subscript(a,\n" //
            + "3,2)+Subscript(a,1,2)*Subscript(a,3,3)},\n" //
            + " {-Subscript(a,2,2)*Subscript(a,3,1)+Subscript(a,2,1)*Subscript(a,3,2),-Subscript(a,\n" //
            + "2,3)*Subscript(a,3,1)+Subscript(a,2,1)*Subscript(a,3,3),-Subscript(a,2,3)*Subscript(a,\n" //
            + "3,2)+Subscript(a,2,2)*Subscript(a,3,3)}}");

    check("m1 = Table(i^2 + i j + j^3, {i, 4}, {j, 4})", //
        "{{3,11,31,69},{7,16,37,76},{13,23,45,85},{21,32,55,96}}");
    check("Minors(m1)", //
        "{{-24,-84,-96,-36},\n" //
            + " {-72,-252,-288,-108},\n" //
            + " {-72,-252,-288,-108},\n" //
            + " {-24,-84,-96,-36}}");

    check("Minors(Partition(Range(9), 3))", //
        "{{-3,-6,-3},\n" //
            + " {-6,-12,-6},\n" //
            + " {-3,-6,-3}}"); //

    check("m2 = Partition(Range(16), 4)", //
        "{{1,2,3,4},{5,6,7,8},{9,10,11,12},{13,14,15,16}}");
    check("Minors(m2)", //
        "{{0,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {0,0,0,0}}");


    check("(mat = Partition(Range(12), 4)) // MatrixForm", //
        "{{1,2,3,4},\n" //
            + " {5,6,7,8},\n" //
            + " {9,10,11,12}}");

    check("Minors(mat, 2) // MatrixForm", //
        "{{-4,-8,-12,-4,-8,-4},\n" //
            + " {-8,-16,-24,-8,-16,-8},\n" //
            + " {-4,-8,-12,-4,-8,-4}}");
    check("Minors(mat, 2, Identity) // MatrixForm", //
        "{{{{1,2},{5,6}},{{1,3},{5,7}},{{1,4},{5,8}},{{2,3},{6,7}},{{2,4},{6,8}},{{3,4},{\n" //
            + "7,8}}},\n" //
            + " {{{1,2},{9,10}},{{1,3},{9,11}},{{1,4},{9,12}},{{2,3},{10,11}},{{2,4},{10,12}},{{\n" //
            + "3,4},{11,12}}},\n" //
            + " {{{5,6},{9,10}},{{5,7},{9,11}},{{5,8},{9,12}},{{6,7},{10,11}},{{6,8},{10,12}},{{\n" //
            + "7,8},{11,12}}}}");


    check("(mat = Partition(Range(20), 5)) // MatrixForm", //
        "{{1,2,3,4,5},\n" //
            + " {6,7,8,9,10},\n" //
            + " {11,12,13,14,15},\n" //
            + " {16,17,18,19,20}}");

    check("Minors(mat, 4) // MatrixForm", //
        "{{0,0,0,0,0}}");
    check("Minors(mat, 3) // MatrixForm", //
        "{{0,0,0,0,0,0,0,0,0,0},\n" //
            + " {0,0,0,0,0,0,0,0,0,0},\n" //
            + " {0,0,0,0,0,0,0,0,0,0},\n" //
            + " {0,0,0,0,0,0,0,0,0,0}}");
    check("Minors(mat, 2) // MatrixForm", //
        "{{-5,-10,-15,-20,-5,-10,-15,-5,-10,-5},\n" //
            + " {-10,-20,-30,-40,-10,-20,-30,-10,-20,-10},\n" //
            + " {-15,-30,-45,-60,-15,-30,-45,-15,-30,-15},\n" //
            + " {-5,-10,-15,-20,-5,-10,-15,-5,-10,-5},\n" //
            + " {-10,-20,-30,-40,-10,-20,-30,-10,-20,-10},\n" //
            + " {-5,-10,-15,-20,-5,-10,-15,-5,-10,-5}}");

    check("Table(Minors(IdentityMatrix({4, 4}), k) // MatrixForm, {k, 0, 4})", //
        "{\n" //
            + "{{1}},\n" //
            + "{{1,0,0,0},\n" //
            + " {0,1,0,0},\n" //
            + " {0,0,1,0},\n" //
            + " {0,0,0,1}},\n" //
            + "{{1,0,0,0,0,0},\n" //
            + " {0,1,0,0,0,0},\n" //
            + " {0,0,1,0,0,0},\n" //
            + " {0,0,0,1,0,0},\n" //
            + " {0,0,0,0,1,0},\n" //
            + " {0,0,0,0,0,1}},\n" //
            + "{{1,0,0,0},\n" //
            + " {0,1,0,0},\n" //
            + " {0,0,1,0},\n" //
            + " {0,0,0,1}},\n" //
            + "{{1}}}");

  }

  @Test
  public void testNegativeDefiniteMatrixQ() {
    check("NegativeDefiniteMatrixQ({{5,-1},{-1, 4} })", //
        "False");
    check("NegativeDefiniteMatrixQ({{-2,0},{0,0}})", //
        "False");
    check("NegativeDefiniteMatrixQ({{-5,1},{1,-4}})", //
        "True");
  }

  @Test
  public void testNegativeSemidefiniteMatrixQ() {
    // an inexact eigenvalue of the wrong sign which is zero within the tolerance counts as zero for
    // a semidefinite matrix; a tiny eigenvalue of the right sign passes a definite test
    check("NegativeSemidefiniteMatrixQ({{-1,0},{0,10.^-20}})", //
        "True");
    check("PositiveSemidefiniteMatrixQ({{1,0},{0,10.^-20}})", //
        "True");
    check("PositiveDefiniteMatrixQ({{1,0},{0,10.^-20}})", //
        "True");
    check("NegativeDefiniteMatrixQ({{-1,0},{0,-10.^-20}})", //
        "True");
    check("PositiveDefiniteMatrixQ({{0,0},{0,1}})", //
        "False");
    check("NegativeSemidefiniteMatrixQ({{5,-1},{-1, 4} })", //
        "False");
    check("NegativeSemidefiniteMatrixQ({{-2,0},{0,0}})", //
        "True");
    check("NegativeSemidefiniteMatrixQ({{-5,1},{1,-4}})", //
        "True");
  }

  @Test
  public void testNormalMatrixQ() {
    check("NormalMatrixQ({{5 + I, -2*I}, {2, 4 + 2*I}})", //
        "True");
    check("NormalMatrixQ({{1, 2, -1}, {-1, 1, 2}, {2, -1, 1}})", //
        "True");
    check("NormalMatrixQ({{a,b,c}, {d,e,f}, {g,h,i}})", //
        "False");
  }

  @Test
  public void testSmallInexactMatrices() {
    // the tests for zero are relative to each column: a matrix times 10^-20 has the rank, the
    // pivots and, with the factors, the determinant and the inverse of the matrix
    check("{MatrixRank({{1.0*^-20,0.0},{0.0,1.0*^-20}}),MatrixRank({{1.0*^-20,0},{0,1.0}})}", //
        "{2,1}");
    check("MatrixRank(1.0*^-20*{{1.0,2.0,3.0},{4.0,5.0,6.0},{7.0,8.0,9.0}})", //
        "2");
    check("{Det({{1.0*^-20,0},{0,1.0}}),Det(1.0*^-20*{{1.0,2.0},{3.0,4.0}})}", //
        "{1.*10^-20,-2.*10^-40}");
    check("Inverse({{1.0*^-20,0},{0,1.0}})", //
        "{{1.*10^20,0.0},\n" + " {0.0,1.0}}");
    check("Inverse(1.0*^-20*{{1.0,2.0},{3.0,4.0}})", //
        "{{-2.*10^20,1.*10^20},\n" + " {1.5*10^20,-5.*10^19}}");
    check("RowReduce({{1.0*^-20,1.0},{0,1.0}})", //
        "{{1.0,0.0},\n" + " {0.0,1.0}}");
    check("RowReduce({{1.0*^-20,2.0*^-20,1.0},{2.0*^-20,4.0*^-20,2.0}})", //
        "{{1.0,2.0,1.*10^20},\n" + " {0.0,0.0,0.0}}");
    // an entry of the reduced matrix is as small as its column
    check("RowReduce({{1.0,1.0*^-20}})", //
        "{{1.0,1.*10^-20}}");
    check("NullSpace({{1.0*^-20,0},{0,1.0}})", //
        "{{1.0,0.0}}");
    check("NullSpace(1.0*^-20*{{1.0,2.0},{2.0,4.0}})", //
        "{{-2.0,1}}");
    check("NullSpace({{1.0,2.0*^-20},{2.0,4.0*^-20}})", //
        "{{-2.*10^-20,1}}");
    check("LinearSolve({{1.0*^-20,2.0*^-20},{2.0*^-20,4.0*^-20}},{1.0,2.0})", //
        "{2.*10^19,4.*10^19}");
    // the output form leaves out a part below the machine epsilon: Im shows it
    check("Im(Det({{1.0*^-20*I,0.0},{0.0,1.0}}))", //
        "1.*10^-20");
    check(
        "Im(Det({{1.0*^-20*I,0.0,0.0,0.0},{0.0,1.0,0.0,0.0},{0.0,0.0,1.0,0.0},{0.0,0.0,0.0,1.0}}))", //
        "1.*10^-20");
    check("MatrixRank({{1.0*^-20*I,0.0},{0.0,1.0*^-20}})", //
        "2");
    // numbers with more digits: powers of ten
    check("MatrixRank({{1,0},{0,1}}*N(10^-40,30))", //
        "2");
    check("Inverse({{1,0},{0,1}}*N(10^-40,30))", //
        "{{1.00000000000000000000000000000*10^40,0},\n"
            + " {0,1.00000000000000000000000000000*10^40}}");
    // what the arithmetic leaves of a zero stays zero
    check(
        "{MatrixRank({{1.0,2.0,3.0},{4.0,5.0,6.0},{7.0,8.0,9.0}}),"
            + "MatrixRank({{0.1,0.7,0.3},{0.2,1.4,0.6},{0.3,2.1,0.9}})}", //
        "{2,1}");
    check("Det({{1.0,2.0,3.0},{4.0,5.0,6.0},{7.0,8.0,9.0}})", //
        "0.0");
    check("NullSpace({{0.1,0.2},{0.1+0.2,0.6}})", //
        "{{-2.0,1}}");
    // a tolerance of the user is applied to the entries as they are
    check("NullSpace({{1.0,2.0},{2.0,4.0001}},Tolerance->0.001)", //
        "{{-2.0,1}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNullSpace() {
    // Mathematica's options and answers
    check("Options(NullSpace)", //
        "{Method->Automatic,Modulus->0,Tolerance->Automatic,ZeroTest->Automatic}");
    check("NullSpace({{1, Sqrt(2) + Sqrt(3)}, {Sqrt(2) - Sqrt(3), -1}})", //
        "{{-Sqrt(2)-Sqrt(3),1}}");
    check("NullSpace({{1, Sqrt(2)}, {Sqrt(2), 2}}, ZeroTest -> PossibleZeroQ)", //
        "{{-Sqrt(2),1}}");
    check("NullSpace({{1, a}, {a, a^2}}, ZeroTest -> (Simplify(#) === 0 &))", //
        "{{-a,1}}");
    check("NullSpace({{1, 2}, {2, 4}}, Modulus -> 5)", //
        "{{3,1}}");
    // a tolerance decides which entries of a numeric matrix are zero
    check("NullSpace({{1.0, 2.0}, {2.0, 4.0000000001}}, Tolerance -> 10^-6)", //
        "{{-2.0,1}}");
    check("NullSpace({{1.0, 2.0}, {2.0, 4.0000000001}})", //
        "{}");
    check("NullSpace({{0,0,0}, {0,3*E,-4*E}, {0,4*E,3*E}})", //
        "{{1,0,0}}");
    // TODO improve Zero tests
    // see https://docs.sympy.org/latest/tutorials/intro-tutorial/matrices.html#zero-testing
    check("NullSpace({{-2*Cosh(q/3),Exp(-q),1},{Exp(q),-2*Cosh(q/3),1},{1,1,-2*Cosh(q/3)}})", //
        "{{(1+3*E^(2/3*q)+6*E^(4/3*q)+7*E^(2*q)+6*E^(8/3*q)+3*E^(10/3*q)+E^(4*q))/(E^(7/3*q)*(\n"//
            + "7+12*Cosh(2/3*q)+6*Cosh(4/3*q)+2*Cosh(2*q))),(3+E^(-2/3*q)+6*E^(2/3*q)+7*E^(4/3*q)+\n"//
            + "6*E^(2*q)+3*E^(8/3*q)+E^(10/3*q))/(E^q*(7+12*Cosh(2/3*q)+6*Cosh(4/3*q)+2*Cosh(2*q))),\n"//
            + "1}}");

    check("NullSpace({{10, 4, -6, -4}, {4, 10, -15, -4}, {0, 0, 0, 0}, {4, 4, -6, 2}} )", //
        "{{0,3,2,0}}");

    // TODO check results:
    check("NullSpace({{1, 2}, {2, 4}})", //
        "{{-2,1}}");
    check("NullSpace({{1.0, 2.0}, {1.0, 2.0}})", //
        "{{-2.0,1}}");

    check("NullSpace( {{1., 2.}, {3., 4.}})", //
        "{}");
    check(
        "NullSpace({{1, 2, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 1}, {0, 0, -1}, {1, 2, 1}})", //
        "{{-2,1,0}}");

    check("LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {0,0,0})", //
        "{0,0,0}");
    check("NullSpace({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1,-2,1}}");

    check("NullSpace({{-1/3, 0, I}})", //
        "{{I*3,0,1},\n" + " {0,1,0}}");
    check("NullSpace({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1,-2,1}}");
    check("A = {{1, 1, 0}, {1, 0, 1}, {0, 1, 1}}", //
        "{{1,1,0},{1,0,1},{0,1,1}}");
    check("NullSpace(A)", //
        "{}");
    check("MatrixRank(A)", //
        "3");
    check("NullSpace({1, {2}})", //
        "NullSpace({1,{2}})");

    check(
        "NullSpace({{1, 2, 0},\n" + "{0, 0, 0},\n" + "{0, 0, 0},\n" + "{0, 0, 0},\n"
            + "{0, 0, 1},\n" //
            + "{0, 0, -1},\n" + "{1, 2, 1}})", //
        "{{-2,1,0}}");
    check("NullSpace({{1,2,3},{4,5,6},{7,8,9}})", //
        "{{1,-2,1}}");
    // the basis vectors are ordered by descending free variable
    check("NullSpace({{1,1,1}})", //
        "{{-1,0,1},\n" + " {-1,1,0}}");
    check("NullSpace({{1,2,3}})", //
        "{{-3,0,1},\n" + " {-2,1,0}}");
    check("NullSpace({{0,0,0}})", //
        "{{0,0,1},\n" + " {0,1,0},\n" + " {1,0,0}}");
    check("NullSpace({{1,1,0,1,5},{1,0,0,2,2},{0,0,1,4,-1},{0,0,0,0,0}})",
        "{{-2,-3,1,0,1},\n" + " {-2,1,-4,1,0}}");
    check("NullSpace({{a,b,c}," + "{c,b,a}})", //
        "{{1,-(a+c)/b,1}}");
    check("NullSpace({{1,2,3}," + "{5,6,7}," + "{9,10,11}})", "{{1,-2,1}}");
    check("NullSpace({{1,2,3,4}," //
        + "{5,6,7,8}," //
        + "{9,10,11,12}})", //
        "{{2,-3,0,1},\n" //
            + " {1,-2,1,0}}");
    check("(-1/2+I*1/2)*(-I)", //
        "1/2+I*1/2");
    check("NullSpace({{1+I,1-I}, {-1+I,1+I}})", //
        "{{I,1}}");
    check("NullSpace({{1,1,1,1,1},{1,0,0,0,0},{0,0,0,0,1},{0,1,1,1,0},{1,0,0,0,1}})", //
        "{{0,-1,0,1,0},\n" + " {0,-1,1,0,0}}");
  }

  @Test
  public void testOrthogonalize() {
    // try {
    // F.await();
    // } catch (InterruptedException e) {
    // // TODO Auto-generated catch block
    // e.printStackTrace();
    // }
    check(
        "Orthogonalize({{1. + I, 2., 3. - 2. I}, {0, 4., 5. I}, {1. + I, 6., 3. + 3. I}}) // MatrixForm", //
        "{{0.229416+I*0.229416,0.458831,0.688247+I*(-0.458831)},\n" //
            + " {0.166299+I*(-0.12717),0.782586+I*(-0.29347),-0.234776+I*0.449987},\n" //
            + " {0.0,0.0,0.0}}");
    check("Orthogonalize({{2.0-3.3*I,3}, {2,7}, {4.0+I,5}}) // MatrixForm", //
        "{{0.409187+I*(-0.675159),0.613781},\n" //
            + " {-0.20086+I*0.579984,0.77189+I*(-0.16571)},\n" //
            + " {0.0,0.0}}");
    // orthonormal with respect to the inner product u.Conjugate(v)
    check("q=Orthogonalize({{2.0-3.3*I,3}, {2,7}, {4.0+I,5}});Chop(q.ConjugateTranspose(q))", //
        "{{1.0,0,0},{0,1.0,0},{0,0,0}}");
    check("q=Orthogonalize({{4.0+1.0*I,1+3*I}});Chop(q.ConjugateTranspose(q))", //
        "{{1.0}}");

    check("Orthogonalize({{1, I}, {2, I}})", //
        "{{1/Sqrt(2),I/Sqrt(2)},{1/Sqrt(2),-I/Sqrt(2)}}");
    check("Orthogonalize({{1, 2}, {3, 1}, {6, 9}, {7, 8}})", //
        "{{1/Sqrt(5),2/Sqrt(5)},{2/Sqrt(5),-1/Sqrt(5)},{0,0},{0,0}}");
    check("Together((2*Sqrt(3)+3*Sqrt(5))/(5*Sqrt(7)))", //
        "(2*Sqrt(3)+3*Sqrt(5))/(5*Sqrt(7))");
    check("Orthogonalize({{1,2,3},{5,2,7},{3,5,1}})", //
        "{{1/Sqrt(14),Sqrt(2/7),3/Sqrt(14)},{5/Sqrt(42),-2*Sqrt(2/21),1/Sqrt(42)},{1/Sqrt(\n"
            + "3),1/Sqrt(3),-1/Sqrt(3)}}");

    check("2/Sqrt(14)", //
        "Sqrt(2/7)");
    check("(1/4)*Sqrt(1/2)", //
        "1/(4*Sqrt(2))");
    check("4*Sqrt(2)", //
        "4*Sqrt(2)");
    check("1/Sqrt(14)", //
        "1/Sqrt(14)");
    check("2/Sqrt(14)", //
        "Sqrt(2/7)");
    check("5/Sqrt(42)", //
        "5/Sqrt(42)");
    check("-2/Sqrt(2/21)", //
        "-Sqrt(42)");
    check("1/Sqrt(3)", //
        "1/Sqrt(3)");
    check("-1/Sqrt(3)", //
        "-1/Sqrt(3)");

    check("Orthogonalize({{3,1.0},{2.0,2}})", //
        "{{0.948683,0.316228},{-0.316228,0.948683}}");
    check("Orthogonalize({{3,1},{2,2}})", //
        "{{3/Sqrt(10),1/Sqrt(10)},{-1/Sqrt(10),3/Sqrt(10)}}");
    check("Orthogonalize({{1,0,1},{1,1,1}})", //
        "{{1/Sqrt(2),0,1/Sqrt(2)},{0,1,0}}");
    check("Orthogonalize({{2,3}, {2,7}, {4.0,5}})", //
        "{{0.5547,0.83205},{-0.83205,0.5547},{0.0,0.0}}");
    check("Orthogonalize({{2,3}, {2,7}, {4,5}})", //
        "{{2/Sqrt(13),3/Sqrt(13)},{-3/Sqrt(13),2/Sqrt(13)},{0,0}}");
    check("Orthogonalize({{1,2,3},{5,2,7},{3,5,1}})", //
        "{{1/Sqrt(14),Sqrt(2/7),3/Sqrt(14)},{5/Sqrt(42),-2*Sqrt(2/21),1/Sqrt(42)},{1/Sqrt(\n"
            + "3),1/Sqrt(3),-1/Sqrt(3)}}");
    check("Orthogonalize({{1,0,0},{0,0,1}})", //
        "{{1,0,0},{0,0,1}}");
  }

  @Test
  public void testOrthogonalMatrixOfRoundedEntries() {
    // the products of the rows differ from 0 and 1 by some units in the last place
    check("With({q=First(QRDecomposition(N({{3,5},{-1,-2}})))},"
        + "{OrthogonalMatrixQ(q),UnitaryMatrixQ(q)})", //
        "{True,True}");
    check("OrthogonalMatrixQ(N(Orthogonalize({{3,5,1},{-1,-2,2},{1,1,1}})))", //
        "True");
    check("UnitaryMatrixQ(Orthogonalize({{1.0-2.9*I,-3.4+3.6*I,-0.1-1.9*I},"
        + "{2.6-3.0*I,-3.6+3.4*I,4.1+2.4*I},{-1.4+0.1*I,3.7-1.1*I,3.2-2.2*I}}))", //
        "True");
    check("{OrthogonalMatrixQ({{1.0,10^-8},{0.0,1.0}}),UnitaryMatrixQ({{1.0,10^-8},{0.0,1.0}})}", //
        "{False,False}");
    // the tolerance is 2.2*10^-14
    check("Table(OrthogonalMatrixQ({{1.0,10.0^-k},{0.0,1.0}}),{k,12,15})", //
        "{False,False,True,True}");
    check("Table(UnitaryMatrixQ({{1.0,10.0^-k},{0.0,1.0}}),{k,12,15})", //
        "{False,False,True,True}");
    // numbers with a higher precision have a smaller one
    check("Map(#[N({{1,10^-20},{0,1}},30)]&,{OrthogonalMatrixQ,UnitaryMatrixQ})", //
        "{False,False}");
    check("{OrthogonalMatrixQ(N(RotationMatrix(1),50)),"
        + "UnitaryMatrixQ(N({{1,I},{I,1}}/Sqrt(2),30))}", //
        "{True,True}");
  }

  @Test
  public void testSemidefiniteMatrixOfRoundedEntries() {
    // two of the eigenvalues are 0, the numerical ones are rounding errors of either sign
    check("m={{-4.5,2.77,2.75,-0.585},{1.4,-0.261,-3.99,0.428}};h=Transpose(m).m;"
        + "{PositiveSemidefiniteMatrixQ(h),NegativeSemidefiniteMatrixQ(-h),IndefiniteMatrixQ(h)}", //
        "{True,True,False}");
    check("{PositiveSemidefiniteMatrixQ({{1.0,0.0},{0.0,-10^-8}}),"
        + "PositiveSemidefiniteMatrixQ({{1,0},{0,-10^-17}})}", //
        "{False,False}");
    // the tolerance is relative to the largest eigenvalue, also for a diagonal matrix
    check("Table(PositiveSemidefiniteMatrixQ({{1000.0,0.0},{0.0,-10.0^-k}}),{k,9,12})", //
        "{False,False,True,True}");
    check("Table(IndefiniteMatrixQ({{1.0,0.0},{0.0,-10.0^-k}}),{k,12,15})", //
        "{True,True,False,False}");
  }

  @Test
  public void testOrthogonalMatrixQ() {
    // https://en.wikipedia.org/wiki/Orthogonal_matrix
    check(
        "OrthogonalMatrixQ(SparseArray({{0, 0, 0, 1}, {0, 0, 1, 0}, {1, 0, 0, 0}, {0, 1, 0, 0}}))", //
        "True");
    check("OrthogonalMatrixQ({{0, 0, 0, 1}, {0, 0, 1, 0}, {1, 0, 0, 0}, {0, 1, 0, 0}})", //
        "True");

    // rectangular
    check("OrthogonalMatrixQ(1/2*{{1, 1, 1, -1}, {-1, 1, 1, 1}})", //
        "True");
    check("OrthogonalMatrixQ(N(1/Sqrt(5)*{{2, -1}, {1, 2}}, 25))", //
        "True");
    check("OrthogonalMatrixQ({{0.8660254037844386, -0.5}, {0.5, 0.8660254037844386}})", //
        "True");
    check("OrthogonalMatrixQ(1/Sqrt(3)*{{2, -I}, {I, 2}})", //
        "True");
    check("OrthogonalMatrixQ({{Cos(a), -Sin(a)}, {Sin(a), Cos(a)}})", //
        "True");
    check("OrthogonalMatrixQ({{1,0,0},{0,Cos(a), -Sin(a)}, {0,Sin(a), Cos(a)}})", //
        "True");
    check("OrthogonalMatrixQ({{a, b}, {c, d}}/Sqrt(a^2 + b^2))", //
        "False");
    check("Block({c = b, d = -a}, OrthogonalMatrixQ({{a, b}, {c, d}}/Sqrt(a^2 + b^2)))", //
        "True");
  }

  @Test
  public void testOuter() {
    check("Outer(g, f(a, b), f(x, y, z))", //
        "f(f(g(a,x),g(a,y),g(a,z)),f(g(b,x),g(b,y),g(b,z)))");

    check("Outer(f, {a, b}, {x, y, z})", //
        "{{f(a,x),f(a,y),f(a,z)},{f(b,x),f(b,y),f(b,z)}}");
    check("Outer(Times, {1, 2, 3, 4}, {a, b, c})", //
        "{{a,b,c},{2*a,2*b,2*c},{3*a,3*b,3*c},{4*a,4*b,4*c}}");
    check("Outer(Times, {{1, 2}, {3, 4}}, {{a, b}, {c, d}})", //
        "{{{{a,b},{c,d}},{{2*a,2*b},{2*c,2*d}}},{{{3*a,3*b},{3*c,3*d}},{{4*a,4*b},{4*c,4*d}}}}");
    check("Outer(f, {a, b}, {x, y, z}, {u, v})", //
        "{{{f(a,x,u),f(a,x,v)},{f(a,y,u),f(a,y,v)},{f(a,z,u),f(a,z,v)}},{{f(b,x,u),f(b,x,v)},{f(b,y,u),f(b,y,v)},{f(b,z,u),f(b,z,v)}}}");
    check("Outer(Times, {{1, 2}, {3, 4}}, {{a, b, c}, {d, e}})", //
        "{{{{a,b,c},{d,e}},{{2*a,2*b,2*c},{2*d,2*e}}},{{{3*a,3*b,3*c},{3*d,3*e}},{{4*a,4*b,\n"
            + "4*c},{4*d,4*e}}}}");
    check("Outer(g, f(a, b), f(x, y, z))", //
        "f(f(g(a,x),g(a,y),g(a,z)),f(g(b,x),g(b,y),g(b,z)))");
    check("Dimensions(Outer(f, {x, x, x}, {x, x, x, x}, {x, x}, {x, x, x, x, x}))", //
        "{3,4,2,5}");
    check("Dimensions(Outer(f, {{x, x}, {x, x}}, {x, x, x}, {{x}}))", //
        "{2,2,3,1,1}");
    check("Outer(f, {a, b}, {1,2,3})", //
        "{{f(a,1),f(a,2),f(a,3)},{f(b,1),f(b,2),f(b,3)}}");
    check("Outer(Times, {{1, 2}}, {{a, b}, {x, y, z}})", //
        "{{{{a,b},{x,y,z}},{{2*a,2*b},{2*x,2*y,2*z}}}}");

    check("trigs = Outer(Composition, {Sin, Cos, Tan}, {ArcSin, ArcCos, ArcTan})", //
        "{{Sin@*ArcSin,Sin@*ArcCos,Sin@*ArcTan},{Cos@*ArcSin,Cos@*ArcCos,Cos@*ArcTan},{Tan@*ArcSin,Tan@*ArcCos,Tan@*ArcTan}}");
    check("Map(#(0) &, trigs, {2})", //
        "{{0,1,0},{1,0,1},{0,ComplexInfinity,0}}");
    check(
        "Outer(StringJoin, {\"\", \"re\", \"un\"}, {\"cover\", \"draw\", \"wind\"}, {\"\", \"ing\", \"s\"})", //
        "{{{cover,covering,covers},{draw,drawing,draws},{wind,winding,winds}},{{recover,recovering,recovers},{redraw,redrawing,redraws},{rewind,rewinding,rewinds}},{{uncover,uncovering,uncovers},{undraw,undrawing,undraws},{unwind,unwinding,unwinds}}}");
  }


  @Test
  public void testOuterSparseArray() {
    // the default values of both arrays count
    check("Outer(Times,SparseArray({1->5},{2},7),{2,3},SparseArray({2->1},{2},x)) // Normal", //
        "{{{10*x,10},{15*x,15}},{{14*x,14},{21*x,21}}}");
    check("Outer(Times,SparseArray({1,0}),{{1},{2,3}})", //
        "{{{1},{2,3}},{{0},{0,0}}}");
    check("Outer(f, {{0, a}, {b, 0}}, {c, d})", //
        "{{{f(0,c),f(0,d)},{f(a,c),f(a,d)}},{{f(b,c),f(b,d)},{f(0,c),f(0,d)}}}");
    check("Outer(f, SparseArray({{1, 2} -> a, {2, 1} -> b}), {c, d})", //
        "{{{f(0,c),f(0,d)},{f(a,c),f(a,d)}},{{f(b,c),f(b,d)},{f(0,c),f(0,d)}}}");

    check("sa=Outer(Times, SparseArray({{1, 2} -> a, {2, 1} -> b}), {c, d})", //
        "SparseArray(Number of elements: 4 Dimensions: {2,2,2} Default value: 0)");
    check("sa // Normal", //
        "{{{0,0},{a*c,a*d}},{{b*c,b*d},{0,0}}}");

    check("(s1=SparseArray(Table(2^i -> i, {i, 3}))) // MatrixForm", //
        "{0,1,0,2,0,0,0,3}");
    check("(s2=SparseArray({1} -> 1, {4})) // MatrixForm", //
        "{1,0,0,0}");

    check("sa=Outer(Times,s1,s2)", //
        "SparseArray(Number of elements: 3 Dimensions: {8,4} Default value: 0)");
    check("sa // MatrixForm", //
        "{{0,0,0,0},\n" //
            + " {1,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {2,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {0,0,0,0},\n" //
            + " {3,0,0,0}}");
  }

  @Test
  public void testPermanent() {
    check("Permanent(HilbertMatrix(5))", //
        "32104903/470400000");
    check("Permanent(SparseArray(HilbertMatrix(5)))", //
        "32104903/470400000");
    check("Permanent(N(HilbertMatrix(5)))", //
        "0.0682502");
    check("Permanent(N(HilbertMatrix(5),40))", //
        "0.0682502189625850340136054421768707482993");
    // 2x2 numeric matrix: 1*4 + 2*3 = 10
    check("Permanent({{1, 2}, {3, 4}})", //
        "10");

    // 3x3 numeric matrix
    check("Permanent({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "450");

    // 2x2 symbolic matrix
    check("Permanent({{a, b}, {c, d}})", //
        "b*c+a*d");

    // 3x3 symbolic matrix
    check("Permanent({{a, b, c}, {d, e, f}, {g, h, i}})", //
        "c*e*g+b*f*g+c*d*h+a*f*h+b*d*i+a*e*i");

    // Permanent of an Identity matrix is always 1
    check("Permanent(IdentityMatrix(4))", //
        "1");
    check("Permanent(IdentityMatrix(10))", //
        "1");

    // Permanent of a matrix of ones (n x n) is n!
    // For 4x4, 4! = 24
    check("Permanent(Table(1, {4}, {4}))", //
        "24");

    // 10 Mod 3 = 1
    check("Permanent({{1, 2}, {3, 4}}, Modulus -> 3)", //
        "1");
    check("Permanent({{a11, a12}, {a21, a22}})", //
        "a12*a21+a11*a22");
    // 450 Mod 7 = 2
    check("Permanent({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, Modulus -> 7)", //
        "2");

    // message: Permanent: {{a,b},{c,d}} is not valid modulo 2.
    check("Permanent({{a, b}, {c, d}}, Modulus -> 2)", //
        "Permanent({{a,b},{c,d}},Modulus->2)");

    // 1x1 matrix
    check("Permanent({{a}})", //
        "a");
    check("Permanent({{42}})", //
        "42");

    // Empty matrix (0x0). The determinant/permanent of an empty matrix is 0.
    check("Permanent({})", //
        "0");

    // Non-square matrix should remain unevaluated (returns F.NIL internally)
    check("Permanent({{1, 2}, {3, 4}, {5, 6}})", //
        "Permanent({{1,2},{3,4},{5,6}})");

    // Invalid argument (not a matrix)
    check("Permanent(123)", "Permanent(123)");

    // 1D list instead of a matrix
    check("Permanent({1, 2, 3})", //
        "Permanent({1,2,3})");
    // Verifies that supplying a Method option doesn't break evaluation
    check("Permanent({{1, 2}, {3, 4}}, Method -> \"Ryser\")", //
        "10");
    check("Permanent({{1, 2}, {3, 4}}, Method -> Automatic)", //
        "10");
    // Permanent: Warning: the value of the option Method -> Unknown is not valid; use Method ->
    // Automatic instead.
    check("Permanent({{1, 2}, {3, 4}}, Method -> \"Unknown\")", //
        "Permanent({{1,2},{3,4}},Method->Unknown)");
    check("Options(Permanent)", //
        "{Method->Automatic,Modulus->0}");
    check("Permanent({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, Modulus -> 0)", //
        "450");
    // a negative modulus gives the representative in (modulus, 0]
    check("Permanent({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, Modulus -> -7)", //
        "-5");
    check("Permanent({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, Modulus -> -9)", //
        "0");
    // Permanent: The value of the option Modulus -> y should be an integer.
    check("Permanent({{1, 2}, {3, 4}}, Modulus -> y)", //
        "Permanent({{1,2},{3,4}},Modulus->y)");
  }

  @Test
  public void testPermanentMethods() {
    // every method gives the same value
    check(
        "m={{3,-1,4,0,2},{1,5,-9,2,6},{5,3,0,5,-8},{9,7,9,-3,2},{3,8,4,-6,2}};"
            + "Map(Permanent(m, Method->#)&, {Automatic,\"Glynn\",\"Ryser\",\"MixedCoefficient\",\"MemoizedExpansion\"})", //
        "{10998,10998,10998,10998,10998}");
    check(
        "m={{3,-1,4,0,2},{1,5,-9,2,6},{5,3,0,5,-8},{9,7,9,-3,2},{3,8,4,-6,2}};"
            + "Map(Permanent(m, Method->#, Modulus->8)&, {Automatic,\"Glynn\",\"Ryser\",\"MixedCoefficient\"})", //
        "{6,6,6,6}");
    check("Permanent({{3,-1,4,0,2},{1,5,-9,2,6},{5,3,0,5,-8},{9,7,9,-3,2},{3,8,4,-6,2}}, "
        + "Modulus->1000000007)", //
        "10998");
    // Modulus accepts integer entries only
    // Permanent: {{1/2,1},{2,1/3}} is not valid modulo 11.
    check("Permanent({{1/2,1},{2,1/3}}, Modulus->11)", //
        "Permanent({{1/2,1},{2,1/3}},Modulus->11)");
    // Permanent: {{1/2,1},{2,1/3}} is not valid modulo 6.
    check("Permanent({{1/2,1},{2,1/3}}, Modulus->6)", //
        "Permanent({{1/2,1},{2,1/3}},Modulus->6)");
    check("Permanent({{1/2,1},{2,1/3}})", //
        "13/6");
    // the permanent of the n x n tridiagonal matrix of ones is Fibonacci(n+1)
    check("Permanent(Table(If(Abs(i-j)<=1,1,0),{i,40},{j,40})) == Fibonacci(41)", //
        "True");
    // with 2 on the diagonal it is the Pell number Fibonacci(n+1, 2)
    check("Permanent(SparseArray({Band({1,1})->2, Band({1,2})->1, Band({2,1})->1}, {35,35}))", //
        "21300003689580");
    // a symbolic matrix gives the expanded polynomial
    check("Permanent({{x,1,0},{y,x,1},{0,y,x}})", //
        "x^3+2*x*y");
    check("Length(Permanent(Array(c, {6,6})))", //
        "720");
    check("Permanent({{1+I,2},{3,I}})", //
        "5+I");
    // machine numbers: rounding, and a value outside the range of double
    check("Permanent({{0.5,0.25,0.125},{1.0,2.0,4.0},{0.1,0.2,0.3}})", //
        "0.925");
    check("Permanent(1.0*{{10^200,1},{1,10^200}})", //
        "1.000000000000000*10^400");
    check("Permanent(1.0*10^-200*{{1,2},{3,4}})", //
        "1.000000000000000*10^-399");
    // a dense matrix outside the range of double: the rows are scaled by powers of two
    check("m6=Table(1+Mod(3*i+j^2,5),{i,6},{j,6}); p6=Permanent(1.0*10^250*m6);"
        + "Abs(p6/(10^1500*Permanent(m6))-1)<10^-12", //
        "True");
  }

  @Test
  public void testPauliMatrix() {
    check("PauliMatrix({0,1,2,3,4})", //
        "{{{1,0},{0,1}},{{0,1},{1,0}},{{0,-I},{I,0}},{{1,0},{0,-1}},{{1,0},{0,1}}}");
  }

  // @Test
  // public void testPositiveDefiniteMatrixQ() {
  // // TODO https://github.com/Hipparchus-Math/hipparchus/issues/442
  // check(
  // "PositiveDefiniteMatrixQ({{5.42,3.26 +
  // 0.643*I,-0.467-0.193*I},{3.26-0.643*I,3.82,1.04-2.35*I},{-0.467+0.193*I,1.04+2.35*I,4.88}})",
  // "True");
  // check("PositiveDefiniteMatrixQ({{-5,1},{1,-4}})", //
  // "False");
  // check("PositiveDefiniteMatrixQ({{2,0},{0,0}})", //
  // "False");
  // check("PositiveDefiniteMatrixQ({{5,-1},{-1, 4} })", //
  // "True");
  // }

  @Test
  public void testPositiveSemidefiniteMatrixQ() {
    check("PositiveSemidefiniteMatrixQ({{-5,1},{1,-4}})", //
        "False");
    check("PositiveSemidefiniteMatrixQ({{2,0},{0,0}})", //
        "True");
    check("PositiveSemidefiniteMatrixQ({{5,-1},{-1, 4} })", //
        "True");

  }

  @Test
  public void testPseudoInverse() {
    check("PseudoInverse(-2)", //
        "PseudoInverse(-2)");
    check("PseudoInverse({{}})", //
        "PseudoInverse({{}})");
    // an exact or symbolic matrix is inverted exactly; only inexact matrices use the numeric SVD
    check("PseudoInverse({{1, 2}, {3, 4}})", //
        "{{-2,1},\n" + " {3/2,-1/2}}");
    check("PseudoInverse({{a, b}, {c, d}})", //
        "{{d/(-b*c+a*d),-b/(-b*c+a*d)},\n" + " {-c/(-b*c+a*d),a/(-b*c+a*d)}}");
    // a rank deficient matrix needs the full rank factorization
    check("PseudoInverse({{1,2}, {1,2}})", //
        "{{1/10,1/10},\n" + " {1/5,1/5}}");
    check("PseudoInverse({{0, 0}, {0, 0}})", //
        "{{0,0},\n" + " {0,0}}");
    check("PseudoInverse({1, {2}})", //
        "PseudoInverse({1,{2}})");
    check("PseudoInverse(PseudoInverse({{1, 2}, {2, 3}, {3, 4}}))", //
        "{{1,2},\n" + //
            " {2,3},\n" + //
            " {3,4}}");
    check("PseudoInverse({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})", //
        "{{-3,2,0},\n" + " {2,-1,0},\n" + " {1,-2,1}}");
    check("PseudoInverse({{1.0, 2.5}, {2.5, 1.0}})", //
        "{{-0.190476,0.47619},\n" + //
            " {0.47619,-0.190476}}");
    check("PseudoInverse({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}, {10, 11, 12}})", //
        "{{-29/60,-11/45,-1/180,7/30},\n" + //
            " {-1/30,-1/90,1/90,1/30},\n" + //
            " {5/12,2/9,1/36,-1/6}}");
    // the four Moore-Penrose conditions for a rank deficient matrix
    check("With({a = {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}, {10, 11, 12}}, "//
        + "p = PseudoInverse({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}, {10, 11, 12}})}, "//
        + "{a . p . a == a, p . a . p == p, ConjugateTranspose(a . p) == a . p, "//
        + "ConjugateTranspose(p . a) == p . a})", //
        "{True,True,True,True}");
    check("PseudoInverse(N({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}, {10, 11, 12}}))", //
        "{{-0.483333,-0.244444,-0.00555556,0.233333},\n" + //
            " {-0.0333333,-0.0111111,0.0111111,0.0333333},\n" + //
            " {0.416667,0.222222,0.0277778,-0.166667}}");
    check("PseudoInverse(N({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}))", //
        "{{-0.638889,-0.166667,0.305556},\n"//
            + " {-0.0555556,-3.53884*10^-16,0.0555556},\n"//
            + " {0.527778,0.166667,-0.194444}}"); //
  }

  @Test
  public void testQRDecomposition() {
    check("QRDecomposition({{1, 2, 3}, {4, 5, 6}})", //
        "{{{1/Sqrt(17),4/Sqrt(17)},{4/Sqrt(17),-1/Sqrt(17)}},{{Sqrt(17),22/Sqrt(17),27/Sqrt(\n" //
            + "17)},{0,3/Sqrt(17),6/Sqrt(17)}}}");
    // check(
    // "N(QRDecomposition({{1, 2}, {3, 4}, {5, 6}}), 50)", //
    // "{\n" //
    // +
    // "{{-0.16903085094570331550192366547318905852615717802269,0.89708522714506048313496492401527158286105584462791,0.40824829046386301636621401245098189866099124677609},\n"
    // + "
    // {-0.50709255283710994650577099641956717557847153406808,0.27602622373694168711845074585085279472647872142397,-0.81649658092772603273242802490196379732198249355222},\n"
    // + "
    // {-0.84515425472851657750961832736594529263078589011347,-0.34503277967117710889806343231356599340809840177998,0.4082482904638630163662140124509818986609912467761}},\n"
    // +
    // "{{-5.9160797830996160425673282915616170484155012307943,-7.4373574416109458820846412808203185751509158329985},\n"
    // + " {0,0.82807867121082506135535223755255838417943616427194},\n"
    // + " {0,0}}}");

    // TODO https: // github.com/Hipparchus-Math/hipparchus/issues/137
    // check(
    // "qrd=QRDecomposition({{0.20196127709244793 + 0.925718764963565*I, 0.05384699229616263
    // + 0.37879682375770196*I, 0.675740491722238 + 0.7581876553357298*I}, \n"
    // + " {0.15034789645557778 + 0.523962371716961*I, 0.12845115500176374 +
    // 0.8281433754893717*I, 0.8470430157403761 + 0.06803052493562567*I}, \n"
    // + " {0.9842768557114026 + 0.29845479189900503*I, 0.3148161888755976 +
    // 0.07972894452542922*I, 0.47007587051022437 + 0.3777710615375067*I}})", //
    // "{\n" //
    // +
    // "{{-0.78596788157487251+I*(-0.41641150790401054),0.10092416871068+I*0.4748177204221769,0.96092701912128708+I*(-0.39046321623522134)},\n"
    // + "
    // {-0.46670803707619551+I*(-0.20986103141169112),-0.90398884023878067+I*0.10786367156055666,-0.14378183427974028+I*0.0030342822735377611},\n"
    // + "
    // {-0.81059871236446845+I*0.52458743675928043,0.64468678990975258+I*0.07691637615555559,-0.702878251984557+I*(-0.53443527106410859)}},\n"
    // +
    // "{{-0.68788360430750516+I*(-0.81336162840457315),-0.067755213346249981+I*(-0.63308226763918029),-1.1756539332085431+I*(-1.1464338161551266)},\n"
    // + "
    // {0.0,-0.18304460039071709+I*(-0.5953651779713297),-0.79086291949341713+I*0.70693989848929339},\n"
    // + " {0.0,0.0,0.69487393799819596+I*(-0.05925237687724915)}}}");
    // check(
    // "ConjugateTranspose(qrd[[1]]).qrd[[2]]", //
    // "");
    check("Together(1-(1+Sqrt(35))/Sqrt(35))", //
        "-1/Sqrt(35)");

    check("QRDecomposition(Indeterminate)", //
        "QRDecomposition(Indeterminate)");
    check("-3/35*Sqrt(35)", //
        "-3/Sqrt(35)");
    // the reduced decomposition: 2x3 and 2x2 matrices
    check("QRDecomposition({{1, 2}, {3, 4}, {5, 6}}) // N", //
        "{{{0.169031,0.507093,0.845154},{0.897085,0.276026,-0.345033}},{{5.91608,7.43736},{0.0,0.828079}}}");

    check("QRDecomposition({{12, -51, 4}, {6, 167, -68}, {-4, 24, -41}})", //
        "{{{6/7,3/7,-2/7},{-69/175,158/175,6/35},{-58/175,6/175,-33/35}},{{14,21,-14},{0,\n" //
        + "175,-70},{0,0,35}}}");


  }

  @Test
  public void testRescale() {
    check("Rescale(x, {a, a})", //
        "Indeterminate");
    check("Rescale(a, {b, a})", //
        "1");
    check("Rescale({-.7, .5, 1.2, 5.6, 1.8})", //
        "{0.0,0.190476,0.301587,1.0,0.396825}");
    check("Rescale({2.5, 3.5, 4.5, 6.5}, {0, 10})", //
        "{0.25,0.35,0.45,0.65}");
    check("Rescale({1, 2, 3, 4, 5, 6}, {0, a})", //
        "{1/a,2/a,3/a,4/a,5/a,6/a}");
    check("Rescale(1 + 0.5 I, {0, 1 + I})", //
        "0.75+I*(-0.25)");
    check("Rescale({a,b})", //
        "{a/(Max(a,b)-Min(a,b))-Min(a,b)/(Max(a,b)-Min(a,b)),b/(Max(a,b)-Min(a,b))-Min(a,b)/(Max(a,b)-Min(a,b))}");
    check("Rescale(x,{xmin, xmax})", //
        "x/(xmax-xmin)-xmin/(xmax-xmin)");
    check("Rescale(x,{xmin, xmax},{ymin, ymax})", //
        "(x*(ymax-ymin))/(xmax-xmin)+(-xmin*ymax+xmax*ymin)/(xmax-xmin)");
    check("Rescale(2.5,{-10,10})", //
        "0.625");
    check("Rescale(2.5,{10,10})", //
        "ComplexInfinity");
    // celsius to fahrenheit in steps of 10 degrees from -40 to 100 degree
    check("Table({x, Rescale(x, {-40, 100}, {-40, 212})}, " //
        + "{x, -40, 100, 10})", //
        "{{-40,-40},{-30,-22},{-20,-4},{-10,14},{0,32},{10,50},{20,68},{30,86},{40,104},{\n"
            + "50,122},{60,140},{70,158},{80,176},{90,194},{100,212}}");
    check("Rescale({1, 2, 3, 4, 5}, {-100, 100})", //
        "{101/200,51/100,103/200,13/25,21/40}");
  }

  @Test
  public void testRiccatiSolve() {
    check("RiccatiSolve({ {{-3, 2}, {1, 1}}, " //
        + "{{0}, {1}} }, " //
        + "{ {{1.0,0.0},{0.0,1.0}}, " //
        + "{{1.0}} })", //
        "{{0.322124,0.74066},\n" + //
            " {0.74066,3.2277}}");

    check("RiccatiSolve({ {{3, -2}, {4, -1}}, " //
        + "{{0}, {1}} }, " //
        + "{ {{1.0,0.0},{0.0,1.0}}, " //
        + "{{1.0}} })", //
        "{{19.75982,-7.64298},\n" + //
            " {-7.64298,4.70718}}");

    check("RiccatiSolve({ {{-3, 2}, {1, 1}}, " //
        + "{{0}, {1}} }, " //
        + "{ {{1., -1.}, {-1., 1.}}, " //
        + "{{3}}})", //
        "{{0.589517,1.82157},\n" + //
            " {1.82157,8.81884}}");
    // exact input gives the exact solution
    check("RiccatiSolve({{{0,1},{0,0}}, {{0},{1}}}, {{{1,0},{0,1}}, {{1}}})", //
        "{{Sqrt(3),1},{1,Sqrt(3)}}");
    check("RiccatiSolve({{{-1}}, {{1}}}, {{{2}}, {{3}}})", //
        "{{-3+Sqrt(15)}}");
    check("RiccatiSolve({{{0,1},{-2,-3}}, {{0},{1}}}, {{{4,0},{0,1}}, {{2}}})", //
        "{{-6+4*Sqrt(6),-4+2*Sqrt(6)},{-4+2*Sqrt(6),-2+Sqrt(6)}}");
  }

  @Test
  public void testRotationMatrix() {
    check("RotationMatrix(90*Degree)", //
        "{{0,-1},{1,0}}");
    check("RotationMatrix(t,{0,0,1})", //
        "{{Cos(t),-Sin(t),0},{Sin(t),Cos(t),0},{0,0,1}}");
    check("RotationMatrix(t,{0,1,0})", //
        "{{Cos(t),0,Sin(t)},{0,1,0},{-Sin(t),0,Cos(t)}}");
    check("RotationMatrix(t,{1,0,0})", //
        "{{1,0,0},{0,Cos(t),-Sin(t)},{0,Sin(t),Cos(t)}}");

    // rotate counterclockwise around an axis which isn't parallel to a coordinate axis
    check("RotationMatrix(t,{1,1,1})", //
        "{{1/3*(1+2*Cos(t)),1/3*(1-Cos(t)-Sqrt(3)*Sin(t)),1/3*(1-Cos(t)+Sqrt(3)*Sin(t))},{\n" //
            + "1/3*(1-Cos(t)+Sqrt(3)*Sin(t)),1/3*(1+2*Cos(t)),1/3*(1-Cos(t)-Sqrt(3)*Sin(t))},{1/\n" //
            + "3*(1-Cos(t)-Sqrt(3)*Sin(t)),1/3*(1-Cos(t)+Sqrt(3)*Sin(t)),1/3*(1+2*Cos(t))}}");
    check("RotationMatrix(Pi/2,{1,1,1}) . {1,0,0}", //
        "{1/3,1/3*(1+Sqrt(3)),1/3*(1-Sqrt(3))}");
    // the axis doesn't have to be normalized
    check("RotationMatrix(Pi/2,{0,0,3})", //
        "{{0,-1,0},{1,0,0},{0,0,1}}");
    check("RotationMatrix(t,{0,0,z})", //
        "{{Cos(t),(-z*Sin(t))/Abs(z),0},{(Conjugate(z)*Sin(t))/Abs(z),Cos(t),0},{0,0,1}}");

    // the axis is left fixed, the matrix is orthogonal and has determinant 1
    check("Simplify(RotationMatrix(t,{1,1,1}) . {1,1,1})", //
        "{1,1,1}");
    check("Simplify(Transpose(RotationMatrix(t,{1,2,3})) . RotationMatrix(t,{1,2,3}))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");
    check("Simplify(Det(RotationMatrix(t,{1,2,3})))", //
        "1");

    // the axis vector must have a non zero magnitude
    check("RotationMatrix(t,{0,0,0})", //
        "RotationMatrix(t,{0,0,0})");
    // only 3D rotation axes are supported
    check("RotationMatrix(t,{1,1})", //
        "RotationMatrix(t,{1,1})");

    // RotationMatrix({u,v}) - rotate `u` into the direction of `v`
    check("RotationMatrix({{1,0},{0,1}})", //
        "{{0,-1},{1,0}}");
    check("RotationMatrix({{1,1},{1,0}})", //
        "{{1/Sqrt(2),1/Sqrt(2)},{-1/Sqrt(2),1/Sqrt(2)}}");
    check("RotationMatrix({{1,0,0},{0,0,1}})", //
        "{{0,0,-1},{0,1,0},{1,0,0}}");
    check("RotationMatrix({{1,0},{3,4}})", //
        "{{3/5,-4/5},{4/5,3/5}}");
    // `u` is rotated onto `v` and keeps its length
    check("Simplify(RotationMatrix({{2,3,6},{0,0,1}}) . {2,3,6})", //
        "{0,0,7}");
    // parallel vectors don't span a plane; only the identity and the 2D point reflection are
    // independent of the undetermined plane
    check("RotationMatrix({{1,0},{2,0}})", //
        "{{1,0},{0,1}}");
    check("RotationMatrix({{1,0},{-1,0}})", //
        "{{-1,0},{0,-1}}");
    check("RotationMatrix({{1,0,0},{-1,0,0}})", //
        "RotationMatrix({{1,0,0},{-1,0,0}})");
    // the vectors must be non zero and have the same dimension
    check("RotationMatrix({{0,0},{0,1}})", //
        "RotationMatrix({{0,0},{0,1}})");
    check("RotationMatrix({{1,0},{0,1,0}})", //
        "RotationMatrix({{1,0},{0,1,0}})");

    // RotationMatrix(theta,{u,v}) - rotate from `u` towards `v` in the plane they span
    check("RotationMatrix(t,{{1,0},{0,1}})", //
        "{{Cos(t),-Sin(t)},{Sin(t),Cos(t)}}");
    check("RotationMatrix(t,{{1,0,0},{0,0,1}})", //
        "{{Cos(t),0,-Sin(t)},{0,1,0},{Sin(t),0,Cos(t)}}");
    // the rotation plane can be spanned in any dimension
    check("RotationMatrix(t,{{1,0,0,0},{0,1,0,0}})", //
        "{{Cos(t),-Sin(t),0,0},{Sin(t),Cos(t),0,0},{0,0,1,0},{0,0,0,1}}");
    check(
        "Simplify(Transpose(RotationMatrix(t,{{1,2,3},{0,1,1}}))"
            + " . RotationMatrix(t,{{1,2,3},{0,1,1}}))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");
    // parallel vectors don't determine the orientation of the rotation
    check("RotationMatrix(t,{{1,0,0},{2,0,0}})", //
        "RotationMatrix(t,{{1,0,0},{2,0,0}})");
    // a vector isn't a rotation angle
    check("RotationMatrix({1,2,3})", //
        "RotationMatrix({1,2,3})");
  }

  /**
   * The examples and the "Properties &amp; Relations" of
   * <a href="https://reference.wolfram.com/language/ref/RotationMatrix.html">the reference
   * page</a>.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testRotationMatrixReference() {
    check("RotationMatrix(t) . {1,0}", //
        "{Cos(t),Sin(t)}");
    check("RotationMatrix(30*Degree)", //
        "{{Sqrt(3)/2,-1/2},{1/2,Sqrt(3)/2}}");
    check("RotationMatrix({{1,1},{0,1}})", //
        "{{1/Sqrt(2),-1/Sqrt(2)},{1/Sqrt(2),1/Sqrt(2)}}");
    check("RotationMatrix(t,{{1,0,0,0},{0,1,0,0}})", //
        "{{Cos(t),-Sin(t),0,0},{Sin(t),Cos(t),0,0},{0,0,1,0},{0,0,0,1}}");
    check("Simplify(RotationMatrix(t,{{1,1,1},{1,-2,1}}))", //
        "{{1/2*(1+Cos(t)),Sin(t)/Sqrt(2),1/2*(-1+Cos(t))},{-Sin(t)/Sqrt(2),Cos(t),-Sin(t)/Sqrt(\n" //
            + "2)},{1/2*(-1+Cos(t)),Sin(t)/Sqrt(2),1/2*(1+Cos(t))}}");
    check("RotationMatrix({{1,0,0},{0,0,1}}) . {1,0,0}", //
        "{0,0,1}");
    // rotating {0,0,1} gives the normalized {x,y,z} for real x, y and z
    check("Simplify(ComplexExpand(RotationMatrix({{0,0,1},{x,y,z}})," //
        + " TargetFunctions->{Re,Im}) . {0,0,1})", //
        "{x/Sqrt(x^2+y^2+z^2),y/Sqrt(x^2+y^2+z^2),z/Sqrt(x^2+y^2+z^2)}");

    // RotationMatrix(theta) is the rotation in the plane spanned by the coordinate axes
    check("RotationMatrix(t) === RotationMatrix(t,{{1,0},{0,1}})", //
        "True");
    // RotationMatrix(theta, w) rotates in the plane orthogonal to `w`; the plane spanned by
    // {1,1,1} and {1,-2,1} has the normal {1,0,-1}
    check("Simplify(RotationMatrix(t,{{1,1,1},{1,-2,1}}) - RotationMatrix(t,{1,0,-1}))", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
    check("Simplify(RotationMatrix(t,{0,0,1}) - RotationMatrix(t,{{1,0,0},{0,1,0}}))", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
    // rotation matrices are orthogonal with determinant 1 and preserve the norm
    check("Simplify(Inverse(RotationMatrix(t,{1,2,3})) - Transpose(RotationMatrix(t,{1,2,3})))", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
    check("Simplify(Det(RotationMatrix(t,{{1,1,1},{1,-2,1}})))", //
        "1");
    check("Simplify((RotationMatrix(t,{1,2,3}) . {3,-1,2})" //
        + " . (RotationMatrix(t,{1,2,3}) . {3,-1,2}))", //
        "14");
    // the inverse rotates by the negated angle, or in the plane with the swapped vectors
    check("Simplify(Inverse(RotationMatrix(t,{{1,2,3},{0,1,1}}))" //
        + " - RotationMatrix(-t,{{1,2,3},{0,1,1}}))", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
    check("Simplify(Inverse(RotationMatrix(t,{{1,2,3},{0,1,1}}))" //
        + " - RotationMatrix(t,{{0,1,1},{1,2,3}}))", //
        "{{0,0,0},{0,0,0},{0,0,0}}");

    // for complex vectors the matrix is unitary with determinant 1
    check("Simplify(ConjugateTranspose(RotationMatrix({{1,I,0},{0,1,I}}))" //
        + " . RotationMatrix({{1,I,0},{0,1,I}}))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");
    check("Simplify(Det(RotationMatrix({{1,I,0},{0,1,I}})))", //
        "1");
    check("Simplify(RotationMatrix({{1,I,0},{0,1,I}}) . {1,I,0})", //
        "{0,1,I}");
    check("Simplify(ConjugateTranspose(RotationMatrix(Pi/4,{{1,I,0},{0,1,I}}))" //
        + " . RotationMatrix(Pi/4,{{1,I,0},{0,1,I}}))", //
        "{{1,0,0},{0,1,0},{0,0,1}}");
  }

  @Test
  public void testRangeSpace() {
    check("RangeSpace({{1.0, 2.0}, {2.0, 4.0}})", //
        "{{-2.23607,-4.47214}}");

    check("RangeSpace({{1, 2}, {2, 4}})", //
        "{{1,2}}");

    check("RangeSpace({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1,0,-1},{0,1,2}}");

    check("RangeSpace({{a, b}, {3*a, 3*b}})", //
        "{{1,3}}");


    check(
        "RangeSpace({{1, 0, -3, 0, 2, -8}, {0, 1, 5, 0, -1, 4}, {0, 0, 0, 1, 7, -9}, {0, 0, 0, 0, 0, 0}})", //
        "{{1,0,0,0},{0,1,0,0},{0,0,1,0}}");

    check("RangeSpace({{0, 0}, {0, 0}})", //
        "{}");
  }

  @Test
  public void testRowReduceSymbolicZeroEntries() {
    // an entry which is zero but not written as 0 is no pivot and becomes 0
    check("RowReduce({{b/(2 - b) + b/(b - 2), 3}, {2, 5}})", //
        "{{1,0},\n" //
            + " {0,1}}");
    check("RowReduce({{1, b}, {0, b/(2 - b) + b/(b - 2)}})", //
        "{{1,b},\n" //
            + " {0,0}}");
    check("RowReduce({{1, b, 1}, {2, 2*b, c/(1 + c) - 1 + 1/(1 + c)}})", //
        "{{1,b,0},\n" //
            + " {0,0,1}}");
  }

  @Test
  public void testRowReduce001() {
    check("RowReduce({{1.0, 2.0}, {2.0, 4.0}})", //
        "{{1.0,2.0},\n" //
            + " {0.0,0.0}}");
    check("RowReduce({{3, 1, a}, {2, 1, b}})", //
        "{{1,0,a-b},\n" //
            + " {0,1,-2*a+3*b}}");
    // all symbols are independent
    check("RowReduce({{a,b,c}, {d,e,f}, {g,h,i}})", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");
    check(
        "Chop(RowReduce({{2.42271+I*0.263878,0.262382+I*0.768933,1.88662+I*0.399539,0.584029+I*0.964538,1.36406+I*0.397622},{2.18854+I*0.673787,1.47242+I*0.551232,1.07551+I*0.240751,0.388886+I*0.182472,1.70984+I*0.246885},{0.489863+I*0.120707,0.558776+I*0.338392,1.88625+I*0.280295,2.88505+I*0.585128,0.719412+I*0.377008},{2.32082+I*0.748658,2.08194+I*0.28817,0.980348+I*0.505999,2.64488+I*0.683616,1.8217+I*0.500782},{0.50972+I*0.332911,1.6384+I*0.0750161,1.45877+I*0.92881,1.45195+I*0.67232,2.65137+I*0.357784}}))", //
        "{{1.0,0,0,0,0},{0,1.0,0,0,0},{0,0,1.0,0,0},{0,0,0,1.0,0},{0,0,0,0,1.0}}");
    check("RowReduce(SparseArray({{1, 2} -> 1, {3, 1} -> 5, {2, 3} -> 2}, {3, 3}))", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");
    checkNumeric("RowReduce({{1.5, 4.75, -3.2}, {-1.7, 6.7, -9.3}, {4.9, -8.65, 15.4}})", //
        "{{1.0,0.0,1.2543448275862077},\n" //
            + " {0.0,1.0,-1.0697931034482762},\n" //
            + " {0.0,0.0,0.0}}");
    check("RowReduce({{10, 4, -6, -4}, {4, 10, -15, -4}, {0, 0, 0, 0}, {4, 4, -6, 2}})", //
        "{{1,0,0,0},\n" //
            + " {0,1,-3/2,0},\n" //
            + " {0,0,0,1},\n" //
            + " {0,0,0,0}}");
    check("RowReduce(\n" //
        + "{{1,-1,1}, {1,5,7}, {1,-7,-5}})", //
        "{{1,0,2},\n"//
            + " {0,1,1},\n"//
            + " {0,0,0}}");//
    check("RowReduce(\n" //
        + "{{1,2,3,4},{4,5,6,7},{6,7,8,9}})", //
        "{{1,0,-1,-2},\n" //
            + " {0,1,2,3},\n" //
            + " {0,0,0,0}}");

    check("RowReduce(\n" //
        + "{{1, a, 2}, {0, 1, 1}, {-1, 1, 1}},\n"
        + "ZeroTest -> (Quiet(Length@Solve(# == 0, Reals) > 0) &))",
        "{{1,0,2-a},\n" //
            + " {0,1,1},\n" + " {0,0,2-a}}");
    // without ZeroTest option
    check("RowReduce(\n" //
        + "{{1, a, 2}, {0, 1, 1}, {-1, 1, 1}})",
        "{{1,0,0},\n" //
            + " {0,1,0},\n" + " {0,0,1}}");
  }

  @Test
  public void testRowReduce002() {
    check("RowReduce({\n" //
        + "    {a,b,0,0,0,0,0,0,1},\n" + "    {0,0,0,0,a1,b1,0,0,1},\n"
        + "    {0,0,c,d,0,0,0,0,1},\n" + "    {0,0,0,0,0,0,c1,d1,1},\n"
        + "    {0,b1,0,-d1,a,0,-c,0,0},\n" + "    {-b1,0,d1,0,b,0,-d,0,0},\n"
        + "    {0,-a1,0,c1,0,a,0,-c,0},\n" + "    {a1,0,-c1,0,0,b,0,-d,0}\n" + "    },\n"
        + "    ZeroTest->PossibleZeroQ)",
        "{{1,0,0,0,0,b/a1,0,0,0},\n" //
            + " {0,1,0,0,0,-a/a1,0,0,0},\n" //
            + " {0,0,1,0,0,0,0,d/c1,0},\n" //
            + " {0,0,0,1,0,0,0,-c/c1,0},\n" //
            + " {0,0,0,0,1,b1/a1,0,0,0},\n" //
            + " {0,0,0,0,0,0,1,d1/c1,0},\n" //
            + " {0,0,0,0,0,0,0,0,1},\n" //
            + " {0,0,0,0,0,0,0,0,0}}");
  }

  @Test
  public void testRowReduce003() {
    check("RowReduce({{1, 2, 3, a}, {4, 5, 6, a^2}, {7, 8, 9, a^3}} )", //
        "{{1,0,-1,0},\n" //
            + " {0,1,2,0},\n" //
            + " {0,0,0,1}}");

    check("RowReduce(SparseArray({{1,2,2,8},{-1,1,4,4},{-1,-1,1,9}}))", //
        "{{1,0,0,26},\n" //
            + " {0,1,0,-22},\n" //
            + " {0,0,1,13}}");

    //
    check("RowReduce({{1, 2, 3, 1}, {5, 6, 7, 1}, {7, 8, 9, 1}})", //
        "{{1,0,-1,-1},\n" //
            + " {0,1,2,1},\n" //
            + " {0,0,0,0}}");
    check("RowReduce({{1, 2, 3, 1}, {5, 6, 7, -2}, {7, 8, 9, 1}})", //
        "{{1,0,-1,0},\n" //
            + " {0,1,2,0},\n" //
            + " {0,0,0,1}}");
    check(
        "RowReduce({{1, 2, 3, 4, 1, 0, 0, 0}, {5, 6, 7, 8, 0, 1, 0, 0}, {9, 10, 11, 12, 0, 0, 1, 0}, {13, 14, 15, 16, 0, 0, 0, 1}})", //
        "{{1,0,-1,-2,0,0,-7/2,5/2},\n" //
            + " {0,1,2,3,0,0,13/4,-9/4},\n" + " {0,0,0,0,1,0,-3,2},\n" + " {0,0,0,0,0,1,-2,1}}");
    check("RowReduce(N({{1, 2, 3, 1}, {5, 6, 7, -2}, {7, 8, 9, 1}}))", //
        "{{1.0,0.0,-1.0,0.0},\n" //
            + " {0.0,1.0,2.0,0.0},\n" //
            + " {0.0,0.0,0.0,1.0}}");
    check("RowReduce({{1,5,7},{-2,-7,-5}})", //
        "{{1,0,-8},\n" //
            + " {0,1,3}}");
    check("RowReduce({{1,2,2,8},{-1,1,4,4},{-1,-1,1,9}})", //
        "{{1,0,0,26},\n" //
            + " {0,1,0,-22},\n" //
            + " {0,0,1,13}}");
    check("RowReduce({{1,2,3,4},{4,3,2,1}})", //
        "{{1,0,-1,-2},\n" //
            + " {0,1,2,3}}");
    check("RowReduce({{1,2,2,4,1},{0,1,1,2,1},{0,0,0,2,1},{0,0,0,1,1}})", //
        "{{1,0,0,0,0},\n" //
            + " {0,1,1,0,0},\n" //
            + " {0,0,0,1,0},\n" //
            + " {0,0,0,0,1}}");

    check("RowReduce({{2, 4, 8}, {3, 6, 9}})", //
        "{{1,2,0},\n" //
            + " {0,0,1}}");
    check("RowReduce({{1, -2, 1, 0}, {0, 2, -8, 8}, {5, 0, -5, 10}})", //
        "{{1,0,0,1},\n" //
            + " {0,1,0,0},\n" //
            + " {0,0,1,-1}}");
    check("RowReduce({{1, 2, 7}, {-2, 5, 4}, {-5, 6, 3}})", //
        "{{1,0,0},\n" //
            + " {0,1,0},\n" //
            + " {0,0,1}}");

    check("RowReduce({{1, 0, a}, {1, 1, b}})", //
        "{{1,0,a},\n" //
            + " {0,1,-a+b}}");

    check(
        "RowReduce({{1, 2, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 1}, {0, 0, -1}, {1, 2, 1}})", //
        "{{1,2,0},\n" //
            + " {0,0,1},\n" + //
            " {0,0,0},\n" //
            + " {0,0,0},\n" //
            + " {0,0,0},\n" //
            + " {0,0,0},\n" //
            + " {0,0,0}}");


    check("RowReduce({{1, 2, 3, 1}, {4, 5, 6, -1}, {7, 8, 9, 2}})", //
        "{{1,0,-1,0},\n" //
            + " {0,1,2,0},\n" //
            + " {0,0,0,1}}");

    check("RowReduce({{1,0,-1,0},{0,1,0,-1},{1,-2,-1,0},{-1,0,3,1}})", //
        "{{1,0,0,0},\n" //
            + " {0,1,0,0},\n"//
            + " {0,0,1,0},\n"//
            + " {0,0,0,1}}");

    check("RowReduce({{1, 0, a}, {1, 1, b}})", //
        "{{1,0,a},\n" //
            + " {0,1,-a+b}}");

    check("RowReduce({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1,0,-1},\n" //
            + " {0,1,2},\n" //
            + " {0,0,0}}");

    check("RowReduce({{1, 0}, {0}})", //
        "RowReduce({{1,0},{0}})");

    check("RowReduce({{1, 2, 3, 1}, {4, 5, 6, 1}, {7, 8, 9, 1}})", //
        "{{1,0,-1,-1},\n" //
            + " {0,1,2,1},\n" //
            + " {0,0,0,0}}");

    check("RowReduce({{1, 2, 3, 1}, {4, 5, 6, -1}, {7, 8, 9, 2}})", //
        "{{1,0,-1,0},\n" //
            + " {0,1,2,0},\n" //
            + " {0,0,0,1}}");

    check("RowReduce({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "{{1,0,-1},\n" //
            + " {0,1,2},\n" //
            + " {0,0,0}}");

    check("RowReduce({{3, 1, a}, {2, 1, b}})", //
        "{{1,0,a-b},\n" //
            + " {0,1,-2*a+3*b}}");

    check("RowReduce({{1., 2., 3.}, {4., 5., 6.}, {7., 8., 9.}})", //
        "{{1.0,0.0,-1.0},\n" //
            + " {0.0,1.0,2.0},\n" //
            + " {0.0,0.0,0.0}}");

    check("RowReduce({{1, I}, {I, -1}})", //
        "{{1,I},\n" //
            + " {0,0}}");

    check("RowReduce({{1,2,3,1,0,0}, {4,5,6,0,1,0}, {7,8,9,0,0,1}})", //
        "{{1,0,-1,0,-8/3,5/3},\n" //
            + " {0,1,2,0,7/3,-4/3},\n" //
            + " {0,0,0,1,-2,1}}");
  }

  @Test
  public void testExactRationalMatrices() {
    // rational matrices are reduced fraction-free over the integers
    check(
        "RowReduce({{2,-3,-3,2,4,0,1,-3},{-3,-3,3,3,-3,-4,-4,3},{-2,-1,2,1,-2,4,0,4},{1,4,3,4,-1,4,3,0},{-1,0,1,2,-4,2,-4,4}})", //
        "{{1,0,0,0,0,-39,-299/24,-329/24},\n" //
            + " {0,1,0,0,0,19,51/8,49/8},\n" //
            + " {0,0,1,0,0,-73/3,-55/8,-199/24},\n" //
            + " {0,0,0,1,0,37/3,89/24,33/8},\n" //
            + " {0,0,0,0,1,28/3,17/4,29/12}}");
    check(
        "m58={{2,-3,-3,2,4,0,1,-3},{-3,-3,3,3,-3,-4,-4,3},{-2,-1,2,1,-2,4,0,4},{1,4,3,4,-1,4,3,0},{-1,0,1,2,-4,2,-4,4}};NullSpace(m58)", //
        "{{329,-147,199,-99,-58,0,0,24},\n" //
            + " {299,-153,165,-89,-102,0,24,0},\n" //
            + " {117,-57,73,-37,-28,3,0,0}}");
    check("m58.Transpose(NullSpace(m58))==ConstantArray(0,{5,3})", //
        "True");
    check(
        "m6={{-2,-3/4,4,3,4/3,-4},{1/4,-2/3,-1,0,1,2/3},{-3/4,-5/3,-4,5/3,1/3,-2},{-4/3,2/3,3,4/3,1/4,3},{-2/3,-5/3,1/2,-5,1,-1/4},{5,5,-3,-3/4,5/4,4/3}};Det(m6)", //
        "468430955/248832");
    check("Det(m6)*Det(Inverse(m6))", //
        "1");
    check("Inverse(m6).m6==IdentityMatrix(6)", //
        "True");
    check("b={1,-2,0,3/5,7,-1};m6.LinearSolve(m6,b)==b", //
        "True");
    check("RowReduce(m6)==IdentityMatrix(6)", //
        "True");
    check("mr=Join(m6[[1;;4]],{m6[[1]]-3*m6[[2]],m6[[3]]/2});MatrixRank(mr)", //
        "4");
    check("RowReduce(mr)==RowReduce(mr,Method->\"DivisionFreeRowReduction\")", //
        "True");
    check("Det(mr)", //
        "0");
    check("Head(Quiet(Inverse(mr)))", //
        "Inverse");
    // the division-free elimination has to rescale the free columns of the rows above the pivot
    check("RowReduce({{2,1,4},{1,3,5}}, Method->\"DivisionFreeRowReduction\")", //
        "{{1,0,7/5},{0,1,6/5}}");
    check("RowReduce({{1,a,2,c},{2,2*a,5,c}}, Method->\"DivisionFreeRowReduction\")", //
        "{{1,a,0,3*c},{0,0,1,-c}}");
  }

  @Test
  public void testExactGaussianMatrices() {
    // Gaussian rational matrices are reduced fraction-free over the Gaussian integers
    check("g={{2+I,1/2,-I,3},{1,1+I,2,-1/3},{I,0,1-I,2},{3,-2*I,1/2+I,1}};Det(g)", //
        "-131/6-I*127/4");
    check("Inverse(g).g==IdentityMatrix(4)", //
        "True");
    check("Adjugate(g)==Det(g)*Inverse(g)", //
        "True");
    check("v={1,I,-1/2,2-I};g.LinearSolve(g,v)==v", //
        "True");
    check("RowReduce({{1+I,2,I},{2,2-2*I,1+I}})", //
        "{{1,1-I,1/2+I*1/2},\n" //
            + " {0,0,0}}");
    check("NullSpace({{1+I,2,I},{2,2-2*I,1+I}})", //
        "{{-1-I,0,2},\n" //
            + " {-1+I,1,0}}");
  }

  @Test
  public void testRowReduceOptions() {
    // Standard examples
    check("RowReduce({{1, 1, 0, 1, 5}, {1, 0, 0, 2, 2}, {0, 0, 1, 4, -1}, {0, 0, 0, 0, 0}})", //
        "{{1,0,0,2,2},\n" //
            + " {0,1,0,-1,3},\n" //
            + " {0,0,1,4,-1},\n" //
            + " {0,0,0,0,0}}");

    // Symbolic examples
    check("RowReduce({{1, 0, a}, {1, 1, b}})", //
        "{{1,0,a},\n" //
            + " {0,1,-a+b}}");

    check("RowReduce({{1, a, b}, {0, 1, c}})", //
        "{{1,0,b-a*c},\n" //
            + " {0,1,c}}");

    // Zero-Matrix
    check("RowReduce({{0, 0}, {0, 0}})", //
        "{{0,0},\n" //
            + " {0,0}}");

    // Modulus option tests
    check("RowReduce({{1, 2}, {3, 4}}, Modulus -> 5)", //
        "{{1,0},{0,1}}");

    // Under Modulo 3, {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}} becomes {{1, 2, 0}, {1, 2, 0}, {1, 2, 0}}
    check("RowReduce({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, Modulus -> 3)", //
        "{{1,2,0},{0,0,0},{0,0,0}}");

    check("RowReduce({{0, 0}, {0, 0}}, Modulus -> 2)", //
        "{{0,0},{0,0}}");

    // Method -> "DivisionFreeRowReduction"
    check("RowReduce({{1, 0, a}, {1, 1, b}}, Method -> \"DivisionFreeRowReduction\")", //
        "{{1,0,a},{0,1,-a+b}}");

    check("RowReduce({{1, a, b}, {0, 1, c}}, Method -> \"DivisionFreeRowReduction\")", //
        "{{1,0,b-a*c},{0,1,c}}");

    // Tolerance Option
    check("RowReduce({{1.0, 1.0}, {1.0, 1.0 + 10^-7}}, Tolerance -> 10^-5)", //
        "{{1.0,1.0},\n" //
            + " {0.0,0.0}}");

    // ZeroTest Option works for numeric input
    check("RowReduce({{1.0, 2.0}, {1.0, 2.0 + 10^-10}}, ZeroTest -> (Abs(#) < 10^-5 &))", //
        "{{1.0,2.0},\n" //
            + " {0.0,0.0}}");
    check("RowReduce({{1, 2}, {1, 2 + 10^-10}}, ZeroTest -> (Abs(#) < 10^-5 &))", //
        "{{1,0},\n" //
            + " {0,1}}");
  }

  @Test
  public void testSchurDecomposition() {
    // a complex matrix: a unitary p and an upper triangular t with the eigenvalues on its diagonal
    check("m={{1.5+I, 2, -0.5*I}, {0.25, 3-2*I, 1}, {I, 0.75, -1+0.5*I}};" //
        + "{p,t}=SchurDecomposition(m);" //
        + "{Chop(p.t.ConjugateTranspose(p)-m), Chop(p.ConjugateTranspose(p)-IdentityMatrix(3))," //
        + " Chop({t[[2,1]], t[[3,1]], t[[3,2]]})," //
        + " Chop(Sort(Diagonal(t)) - Sort(Eigenvalues(m)))}", //
        "{{{0,0,0},{0,0,0},{0,0,0}},{{0,0,0},{0,0,0},{0,0,0}},{0,0,0},{0,0,0}}");
    check("m={{0.5, 2*I}, {-3*I, 1.25}};" //
        + "{p,t}=SchurDecomposition(m);" //
        + "{Chop(p.t.ConjugateTranspose(p)-m), t[[2,1]], Chop(Diagonal(t))}", //
        "{{{0,0},{0,0}},0.0,{-1.60303,3.35303}}");
    // the entries below the diagonal are exactly zero
    check("Last(SchurDecomposition({{1.5+I, 2, -0.5*I}, {0.25, 3-2*I, 1}, {I, 0.75, -1+0.5*I}}))" //
        + "[[{2,3,3},{1,1,2}]] // Diagonal", //
        "{0.0,0.0,0.0}");
    // SchurDecomposition: SchurDecomposition has received a matrix with infinite precision.
    check("SchurDecomposition({{1+I, 2}, {3, 4}})", //
        "SchurDecomposition(\n" //
            + "{{1+I,2},\n" //
            + " {3,4}})");
    check("SchurDecomposition({{1.0+I, x}, {3, 4}})", //
        "SchurDecomposition(\n" //
            + "{{1.0+I*1.0,x},\n" //
            + " {3,4}})");

    check("m={{2.7, 4.8, 8.1}, {-.6, 0, 0}, {.1, 0, .3}};", //
        "");
    check("{q,t}=SchurDecomposition(m)", //
        "{\n" //
            + "{{-0.892714,0.449224,0.0354887},\n" //
            + " {0.439993,0.85194,0.283909},\n" //
            + " {-0.0973047,-0.269065,0.958194}},\n" //
            + "{{1.21716,-2.90287,-8.26847},\n" //
            + " {0.00010145,1.18284,4.04539},\n" //
            + " {0.0,-8.89583*10^-24,0.6}}}");
    check("m - q.t.ConjugateTranspose(q) // Chop", //
        "{{0,0,0},{0,0,0},{0,0,0}}");

    check(
        "m = {{1.81066, 0.31066, 1.5}, {-0.53033, 2.03033, 0.43934}, {-0.96967, -0.53033, 2.56066}};", //
        "");
    check("{q,t}=SchurDecomposition(m)", //
        "{\n" //
            + "{{0.408028,-0.897605,0.166789},\n" //
            + " {-0.323352,-0.312928,-0.89304},\n" //
            + " {-0.85379,-0.310453,0.417926}},\n" //
            + "{{2.19946,-1.00329,-0.35864},\n" //
            + " {1.71543,1.9817,-0.476196},\n" //
            + " {0.0,-3.59747*10^-17,2.22049}}}");
    check("m - q.t.ConjugateTranspose(q) // Chop", //
        "{{0,0,0},{0,0,0},{0,0,0}}");
  }

  @Test
  public void testSchurDecompositionArbitraryPrecision() {
    // a real 30-digit matrix with one complex pair: an orthogonal p and a real Schur form t
    check("m=N({{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}}, 30);" //
        + "{p,t}=SchurDecomposition(m);" //
        + "{Precision(p), Precision(t), Max(Abs(Flatten(p.t.Transpose(p)-m))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(p).p-IdentityMatrix(4)))) < 10^-25," //
        + " {t[[3,1]], t[[4,1]], t[[4,2]], t[[4,3]]}}", //
        "{30,30,True,True,{0,0,0,0}}");
    // the 2x2 block has the complex pair as eigenvalues: the characteristic polynomials agree
    check("m=N({{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}}, 30);" //
        + "t=Last(SchurDecomposition(m));" //
        + "b=t[[2;;3,2;;3]];" //
        + "{(Tr(b)/2)^2 < Det(b), Max(Abs(CoefficientList(Expand((x-t[[1,1]])*(x-t[[4,4]])" //
        + "*CharacteristicPolynomial(b,x)) - CharacteristicPolynomial(" //
        + "{{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}},x), x))) < 10^-24}", //
        "{True,True}");
    // a complex 30-digit matrix: a unitary p and an upper triangular t
    check("z=N({{1+I,2,0},{-1,3-2*I,1},{2*I,1,1}}, 30);" //
        + "{p,t}=SchurDecomposition(z);" //
        + "{Precision(p), Max(Abs(Flatten(p.t.ConjugateTranspose(p)-z))) < 10^-25," //
        + " Max(Abs(Flatten(ConjugateTranspose(p).p-IdentityMatrix(3)))) < 10^-25," //
        + " {t[[2,1]], t[[3,1]], t[[3,2]]}}", //
        "{30,True,True,{0,0,0}}");
    check("{p,h}=HessenbergDecomposition(N({{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}}, 30));" //
        + "{Precision(h), Max(Abs(Flatten(p.h.Transpose(p)" //
        + "-N({{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}}, 30)))) < 10^-25," //
        + " {h[[3,1]], h[[4,1]], h[[4,2]]}}", //
        "{30,True,{0,0,0}}");
    // a complex 30-digit matrix keeps its precision in the Hessenberg decomposition
    check("z=N({{1+I,2,3},{4,5-I,6},{7,8,9+2*I}}, 30);" //
        + "{p,h}=HessenbergDecomposition(z);" //
        + "{Precision(h), Max(Abs(Flatten(p.h.ConjugateTranspose(p)-z))) < 10^-25, h[[3,1]]}", //
        "{29,True,0}");
    // a cyclic matrix needs the exceptional shifts of the complex iteration, in arbitrary and in
    // machine precision
    check("c=I*{{0,0,0,1},{1,0,0,0},{0,1,0,0},{0,0,1,0}};" //
        + "{p,t}=SchurDecomposition(N(c, 30));" //
        + "{Max(Abs(Flatten(p.t.ConjugateTranspose(p)-c))) < 10^-25, Sort(Chop(Diagonal(t)))}", //
        "{True,{-1,I*(-1),I*1,1}}");
    check("c=I*{{0,0,0,1},{1,0,0,0},{0,1,0,0},{0,0,1,0}};" //
        + "{p,t}=SchurDecomposition(N(c));" //
        + "{Max(Abs(Flatten(p.t.ConjugateTranspose(p)-c))) < 10^-12, Sort(Chop(Diagonal(t)))}", //
        "{True,{-1.0,I*(-1.0),I*1.0,1.0}}");
    // a matrix of zeros is its own Schur form
    check("SchurDecomposition({{0.0,0.0},{0.0,0.0}})", //
        "{\n{{1.0,0.0},\n {0.0,1.0}},\n{{0.0,0.0},\n {0.0,0.0}}}");
  }

  @Test
  public void testSingularValueDecompositionTimeConstrained() {
    // the arbitrary-precision iteration stops at the time limit
    check("SeedRandom(1); big=N(RandomInteger(9,{60,60}), 200);" //
        + "TimeConstrained(SingularValueDecomposition(big); \"finished\", 0.3)", //
        "$Aborted");
  }

  @Test
  public void testSingularValueDecompositionArbitraryPrecision() {
    check("m=N({{4,1,-2,3},{2,7,1,-1},{-3,1,5,2},{1,-2,3,6}}, 30);" //
        + "{u,s,v}=SingularValueDecomposition(m);" //
        + "{Precision(u), Precision(s), Max(Abs(Flatten(u.s.Transpose(v)-m))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(u).u-IdentityMatrix(4)))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(v).v-IdentityMatrix(4)))) < 10^-25," //
        + " Max(Abs(Diagonal(s)-SingularValueList(m))) < 10^-25}", //
        "{30,30,True,True,True,True}");
    // wide and tall matrices: u and v are square, s has the shape of the matrix
    check("a=N({{1,2,3,4,5},{2,0,-1,3,1},{7,1,1,0,2}}, 30);" //
        + "{u,s,v}=SingularValueDecomposition(a);" //
        + "{Dimensions(u), Dimensions(s), Dimensions(v), Max(Abs(Flatten(u.s.Transpose(v)-a))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(v).v-IdentityMatrix(5)))) < 10^-25}", //
        "{{3,3},{3,5},{5,5},True,True}");
    check("b=Transpose(N({{1,2,3,4,5},{2,0,-1,3,1},{7,1,1,0,2}}, 30));" //
        + "{u,s,v}=SingularValueDecomposition(b);" //
        + "{Dimensions(u), Dimensions(s), Dimensions(v), Max(Abs(Flatten(u.s.Transpose(v)-b))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(u).u-IdentityMatrix(5)))) < 10^-25}", //
        "{{5,5},{5,3},{3,3},True,True}");
    // a rank-deficient matrix: the last singular value is zero and u is completed
    check("r=N({{1,2,3},{2,4,6},{1,0,1}}, 30);" //
        + "{u,s,v}=SingularValueDecomposition(r);" //
        + "{Diagonal(s), Max(Abs(Flatten(u.s.Transpose(v)-r))) < 10^-25," //
        + " Max(Abs(Flatten(Transpose(u).u-IdentityMatrix(3)))) < 10^-25}", //
        "{{8.43544851578704684182845136348,0.918263762492078605985496810199,0},True,True}");
    // a complex 30-digit matrix: unitary u and v, positive singular values in decreasing order
    check("z=N({{1+I,2,-I},{3,4-2*I,1},{2*I,1,1+3*I},{0,-1,2}}, 30);" //
        + "{u,s,v}=SingularValueDecomposition(z);" //
        + "{Precision(u), Dimensions(u), Dimensions(s), Dimensions(v)," //
        + " Max(Abs(Flatten(u.s.ConjugateTranspose(v)-z))) < 10^-25," //
        + " Max(Abs(Flatten(ConjugateTranspose(u).u-IdentityMatrix(4)))) < 10^-25," //
        + " Max(Abs(Flatten(ConjugateTranspose(v).v-IdentityMatrix(3)))) < 10^-25," //
        + " OrderedQ(Reverse(Diagonal(s))) && Last(Diagonal(s)) > 0}", //
        "{30,{4,4},{4,3},{3,3},True,True,True,True}");
    check("w=ConjugateTranspose(N({{1+I,2,-I},{3,4-2*I,1},{2*I,1,1+3*I},{0,-1,2}}, 30));" //
        + "{u,s,v}=SingularValueDecomposition(w);" //
        + "{Dimensions(u), Dimensions(s), Dimensions(v)," //
        + " Max(Abs(Flatten(u.s.ConjugateTranspose(v)-w))) < 10^-25," //
        + " Max(Abs(Flatten(ConjugateTranspose(v).v-IdentityMatrix(4)))) < 10^-25}", //
        "{{3,3},{3,4},{4,4},True,True}");
    // rank 1: the third row is I times the first and the second twice the first
    check("c=N({{1+I,2-I},{2+2*I,4-2*I},{-1+I,1+2*I}}, 30);" //
        + "{u,s,v}=SingularValueDecomposition(c);" //
        + "{Diagonal(s)[[2]], Max(Abs(Flatten(u.s.ConjugateTranspose(v)-c))) < 10^-25," //
        + " Max(Abs(Flatten(ConjugateTranspose(u).u-IdentityMatrix(3)))) < 10^-25}", //
        "{0,True,True}");
  }

  @Test
  public void testSingularValueDecomposition() {

    check("{u,s,v}=SingularValueDecomposition({{1/2+1/2*I, 11/10},{-I,32/10-45/10*I}}) // N", //
        "{{{0.195719+I*0.021187,-0.0139522+I*(-0.980332)},{0.564738+I*(-0.801446),0.173534+I*0.0929571}},{{5.72198,0.0},{0.0,0.677424}},{{0.159018+I*0.0834452,-0.871093+I*(-0.457108)},{0.983743,0.179582}}}");
    check("u.s.ConjugateTranspose(v) // N // Chop", //
        "{{0.5+I*0.5,1.1},{I*(-1.0),3.2+I*(-4.5)}}");
    check("{u,s,v}=SingularValueDecomposition({{ 24/25, 43/25 },{57/25, 24/25 }})", //
        "{{{3/5,4/5},{4/5,-3/5}},{{3,0},{0,1}},{{4/5,-3/5},{3/5,4/5}}}");
    check("u.s.ConjugateTranspose(v)", //
        "{{24/25,43/25},\n" //
            + " {57/25,24/25}}");

    check("{u,s,v}=SingularValueDecomposition({{3/2, 2}, {5/2, 3}})", //
        "{{{(47+3*Sqrt(205))/(2*Sqrt(3485+243*Sqrt(205))),(47-3*Sqrt(205))/(2*Sqrt(3485-\n"
            + "243*Sqrt(205)))},{(69+5*Sqrt(205))/(2*Sqrt(3485+243*Sqrt(205))),(69-5*Sqrt(205))/(\n"
            + "2*Sqrt(3485-243*Sqrt(205)))}},{{Sqrt(43+3*Sqrt(205))/2,0},{0,Sqrt(43-3*Sqrt(205))/\n"
            + "2}},{{(-3+Sqrt(205))/(14*Sqrt(1+(3-Sqrt(205))^2/196)),(-3-Sqrt(205))/(14*Sqrt(1+(\n"
            + "3+Sqrt(205))^2/196))},{1/Sqrt(1+(3-Sqrt(205))^2/196),1/Sqrt(1+(3+Sqrt(205))^2/\n"
            + "196)}}}");
    check("u.s.ConjugateTranspose(v)//N", //
        "{{1.5,2.0},{2.5,3.0}}");

    check("{u,s,v}=SingularValueDecomposition({{1,2},{1,2}})", //
        "{{{1/Sqrt(2),-1/Sqrt(2)},{1/Sqrt(2),1/Sqrt(2)}},{{Sqrt(10),0},{0,0}},{{1/Sqrt(5),-\n" //
            + "2/Sqrt(5)},{2/Sqrt(5),1/Sqrt(5)}}}");
    check("u.s.ConjugateTranspose(v)", //
        "{{1,2},\n" //
            + " {1,2}}");
    check("Transpose(Orthogonalize({{1/13*(-6+Sqrt(205)),1},{1/13*(-6-Sqrt(205)),1}}))//N", //
        "{{0.538954,-0.842335},{0.842335,0.538954}}");

    check("{u,s,v}=SingularValueDecomposition({{1.5, 2.0}, {2.5, 3.0}})", //
        "{{{0.538954,0.842335},\n" //
            + " {0.842335,-0.538954}},{{4.63555,0.0},\n" //
            + " {0.0,0.107862}},{{0.628678,-0.777666},\n" //
            + " {0.777666,0.628678}}}");
    check("u.s.ConjugateTranspose(v)", //
        "{{1.5,2.0},\n" //
            + " {2.5,3.0}}");


    // See http://issues.apache.org/jira/browse/MATH-320:
    // check("{u,s,v}=SingularValueDecomposition({{1,2},{1,2}})", //
    // "{{{-0.707107,-0.707107},\n" //
    // + " {-0.707107,0.707107}},{{3.16228,0.0},\n" //
    // + " {0.0,0.0}},{{-0.447214,-0.894427},\n" //
    // + " {-0.894427,0.447214}}}");
    // check("u.s.ConjugateTranspose(v)", //
    // "{{1.0,2.0},\n"//
    // + " {1.0,2.0}}");

    check("SingularValueDecomposition({{ 24.0/25.0, 43.0/25.0 },{57.0/25.0, 24.0/25.0 }})", //
        "{{{0.6,0.8},\n"//
            + " {0.8,-0.6}},{{3.0,0.0},\n" //
            + " {0.0,1.0}},{{0.8,-0.6},\n" //
            + " {0.6,0.8}}}");


    check("SingularValueDecomposition({1, {2}})", //
        "SingularValueDecomposition({1,{2}})");
  }

  @Test
  public void testSingularValueListComplexMachine() {
    // the real embedding of a complex machine matrix
    check("SingularValueList({{1.*^-20*I,0},{0,2.*^-20}})", //
        "{2.*10^-20,1.*10^-20}");
    check("Norm({{1.*^-20*I,0},{0,2.*^-20}})", //
        "2.*10^-20");
    check("SingularValueList({{1.+I,2},{3,4.-I}})", //
        "{5.62889,0.561794}");
    check("SingularValueList(N({{1+I,2},{3,4-I}}),Tolerance->0)", //
        "{5.62889,0.561794}");
    check("Norm({{1.+I,2},{3,4.-I}})", //
        "5.62889");
  }

  @Test
  public void testSingularValueListOfLargeDiagonalMatrix() {
    // orthogonal columns with one non-zero entry have exact singular values for every size
    check("SingularValueList(IdentityMatrix(13))", //
        "{1,1,1,1,1,1,1,1,1,1,1,1,1}");
    check("{Norm(IdentityMatrix(40)),Norm(DiagonalMatrix(Range(-20,3)))}", //
        "{1,20}");
    check("SingularValueList(DiagonalMatrix(Range(14)/3),2)", //
        "{14/3,13/3}");
    check("Norm(Join(IdentityMatrix(13),2*Reverse(IdentityMatrix(13))))", //
        "Sqrt(5)");
    check("SingularValueList(Transpose(Join(IdentityMatrix(13),2*IdentityMatrix(13))),1)", //
        "{Sqrt(5)}");
    check("SingularValueList(DiagonalMatrix({0,1/2,0,-3}))", //
        "{3,1/2}");
    check("Norm(N(IdentityMatrix(13)))", //
        "1.0");
  }

  @Test
  public void testSingularValueList() {
    // check("m1 = {{1.0, 2.0, 3.0}, {4.0, 5.0, 6.0}, {7.0, 8.0, 9.0}, {10.0, 11.0, 12.0}};", //
    // "");
    // check("Transpose(m1)", //
    // "{{1.0,4.0,7.0,10.0},\n" //
    // + " {2.0,5.0,8.0,11.0},\n" + " {3.0,6.0,9.0,12.0}}");
    // check("ConjugateTranspose(m1)", //
    // "{{1.0,4.0,7.0,10.0},\n" //
    // + " {2.0,5.0,8.0,11.0},\n" + " {3.0,6.0,9.0,12.0}}");
    // check("SingularValueList(m1)", //
    // "{25.46241,1.29066}");
    // check("Norm(m1)", //
    // "25.46241");
    check("m2 = {{0.490394,0.0888901,0.536156,0.955578,0.695596},\n" //
        + " {0.0738935,0.098087,0.870086,0.71151,0.415052},\n"
        + " {0.205551,0.671352,0.4668,0.27744,0.369186},\n"
        + " {0.119547,0.575965,0.301828,0.320825,0.914003},\n"
        + " {0.949468,0.349907,0.666519,0.907584,0.273987}};", //
        "");
    check("SingularValueList(m2)", //
        "{2.56924,0.898176,0.629938,0.491696,0.0610678}");
    // check("SingularValueList(m2,2)", //
    // "{2.56924,0.898176}");
  }

  @Test
  public void testSquareMatrixQ() {
    check("SquareMatrixQ({{1, 3 + 4*I}, {3 - 4*I, 2}})", //
        "True");
    check("SquareMatrixQ({{}})", //
        "False");
    check("SquareMatrixQ({{a,b,c}, {d,e,f}})", //
        "False");
  }

  @Test
  public void testSymmetricMatrixQ() {
    // example from https://en.wikipedia.org/wiki/Symmetric_matrix
    check("SymmetricMatrixQ(SparseArray({{1,7,3}, {7,4,-5}, {3,-5,6}}))", //
        "True");
    check("SymmetricMatrixQ({{1,7,3}, {7,4,-5}, {3,-5,6}})", //
        "True");

    check("SymmetricMatrixQ({{1, 3 + 4*I}, {3 - 4*I, 2}})", //
        "False");
    check("SymmetricMatrixQ({{1, 3 + 3*I}, {3 + 3*I, 2}})", //
        "True");
    check("SymmetricMatrixQ(Table(Re(i)*Re(j), {i, 10}, {j, 10}))", //
        "True");
    check("Block({b = c}, SymmetricMatrixQ({{a, b}, {c, d}}))", //
        "True");
  }

  @Test
  public void testTensorDimensions() {
    check(
        "$Assumptions = { Element(A, Matrices({l,m})), Element(B, Matrices({m,n})), Element(C, Matrices({h,h}))};", //
        "");

    // TensorDimensions: Dot contraction of B and C is invalid because dimensions n and h are
    // incompatibe.
    check("TensorDimensions(A.B.C)", //
        "TensorDimensions(A.B.C)");
    check("TensorDimensions(A.B)", //
        "{l,n}");
  }

  @Test
  public void testTensorSymmetry() {
    check("m = {{1, Log(x^2)}, {2*Log(x), 2}};", //
        "");
    check("TensorSymmetry(m)", //
        "{}");
    check("TensorSymmetry(m, SameTest->(Simplify(#1-#2, x>0)==0 &))", //
        "Symmetric({1,2})");
  }

  @Test
  public void testToeplitzMatrix() {
    check("ToeplitzMatrix({1, 2, 3, 4, 5, 6}, {1, a, b, c})", //
        "{{1,a,b,c},\n" + //
            " {2,1,a,b},\n" + //
            " {3,2,1,a},\n" + //
            " {4,3,2,1},\n" + //
            " {5,4,3,2},\n" + //
            " {6,5,4,3}}");

    check("ToeplitzMatrix({1, a, b, c}, {1, 2, 3, 4, 5, 6})", //
        "{{1,2,3,4,5,6},\n" + //
            " {a,1,2,3,4,5},\n" + //
            " {b,a,1,2,3,4},\n" + //
            " {c,b,a,1,2,3}}");

    check("ToeplitzMatrix(-3)", //
        "ToeplitzMatrix(-3)");
    check("ToeplitzMatrix(3)", //
        "{{1,2,3},\n" //
            + " {2,1,2},\n" + " {3,2,1}}");
    check("ToeplitzMatrix({a,b,c,d})", //
        "{{a,b,c,d},\n" //
            + " {b,a,b,c},\n" + " {c,b,a,b},\n" + " {d,c,b,a}}");
    check("ToeplitzMatrix(4)", //
        "{{1,2,3,4},\n" //
            + " {2,1,2,3},\n" + " {3,2,1,2},\n" + " {4,3,2,1}}");
  }

  @Test
  public void testToPolarCoordinates() {
    check("-Pi/2 < 0", //
        "True");
    check("Arg(1)", //
        "0");
    check("-Pi/2 < Arg(1) ", //
        "True");
    check(" Arg(1) <= Pi/2", //
        "True");

    check("ToPolarCoordinates(SparseArray({1, 1}))", //
        "{Sqrt(2),Pi/4}");
    check("ToPolarCoordinates(SparseArray({x, y, z}))", //
        "{Sqrt(x^2+y^2+z^2),ArcCos(x/Sqrt(x^2+y^2+z^2)),ArcTan(y,z)}");

    check("ToPolarCoordinates({x, y})", //
        "{Sqrt(x^2+y^2),ArcTan(x,y)}");
    check("ToPolarCoordinates({1, 1})", //
        "{Sqrt(2),Pi/4}");
    check("ToPolarCoordinates({x, y, z})", //
        "{Sqrt(x^2+y^2+z^2),ArcCos(x/Sqrt(x^2+y^2+z^2)),ArcTan(y,z)}");
    check("ToPolarCoordinates({{{x, y}, {1, 0}}, {{-2, 0}, {0, 1}}})", //
        "{{{Sqrt(x^2+y^2),ArcTan(x,y)},{1,0}},{{2,Pi},{1,Pi/2}}}");
    check("ToPolarCoordinates({{{1, -1}}})", //
        "{{{Sqrt(2),-Pi/4}}}");
    check("ToPolarCoordinates({{} , {}})", //
        "{{},{}}");
  }

  @Test
  public void testToSphericalCoordinates() {
    check("ToSphericalCoordinates({x, y, z})", //
        "{Sqrt(x^2+y^2+z^2),ArcTan(z,Sqrt(x^2+y^2)),ArcTan(x,y)}");
    check("ToSphericalCoordinates({{{1, 1, 1}}, {{-2, 0, 0}, {0, 1, -1}}})", //
        "{{{Sqrt(3),ArcTan(Sqrt(2)),Pi/4}},{{2,Pi/2,Pi},{Sqrt(2),3/4*Pi,Pi/2}}}");
  }

  @Test
  public void testTr() {
    // TODO calculate for levels
    // check(
    // "Tr(Array(a, {4, 3, 2}), f, 2)", //
    // "");

    check("Tr({{1,2},{3,4}})", //
        "5");
    check("Tr({{1,2},{3,4},{5,6}})", //
        "5");
    check("Tr({{1,2,5},{3,4,6}})", //
        "5");
    check("Tr({{a,b,c},{d,e,f}})", //
        "a+e");

    check("Tr({{{1,0},{0,1}},{0,0}})", //
        "{1,0}");
    check("Tr(Array(a,{4,3,2}))", //
        "a(1,1,1)+a(2,2,2)");
    check("Tr(Array(a,{4,7,3}),f)", //
        "f(a(1,1,1),a(2,2,2),a(3,3,3))");
    check("Tr(Array(a,{4,7,0}),f)", //
        "f()");
    check("Tr(SparseArray({1,2,3}))", //
        "6");
    check("Tr({1,2,3})", //
        "6");
    check("Tr({{}})", //
        "0");
    check("Tr({{1, 2}, {4, 5}, {7, 8}})", //
        "6");
    check("Tr({{1, 2, 3}, {4, 5, 6} })", //
        "6");
    check("Tr({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})", //
        "15");
    check("Tr({{a, b, c}, {d, e, f}, {g, h, i}})", //
        "a+e+i");
    check("Tr({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, f)", //
        "f(1,5,9)");
    check("Tr(SparseArray({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}), f)", //
        "f(1,5,9)");
  }

  @Test
  public void testTranspose() {
    // Mathematica: Transpose::nmtx, unevaluated - the first two levels aren't rectangular
    // (\uF3C7 is the \[Transpose] glyph of the unevaluated Transpose)
    check("InputForm(Transpose({{a,b,c},{d,e}}))", //
        "{{a,b,c},{d,e}}\uF3C7");
    check("InputForm(Transpose({{1,2},3}))", //
        "{{1,2},3}\uF3C7");
    // only the first two levels have to be rectangular
    check("Transpose({{{a,b,c},{d,e,f}},{t1,t2}})", //
        "{{{a,b,c},t1},{{d,e,f},t2}}");
    check("Dimensions(Transpose(Array(a, {2,3,4}), {3,1,2}))", //
        "{3,4,2}");
    // A permutation shorter than the tensor left the trailing entries of the internal positions
    // array at 0, and index 0 is the head: this returned {List,List} instead of declining.
    check("Transpose({{1,2},{3,4}}, {1})", //
        "Transpose({{1,2},{3,4}},{1})");
    check("Transpose({0,1,2,3})", //
        "{0,1,2,3}");
    check("Transpose({{0,0}, {0,0}},-0.8+I*1.2)", //
        "Transpose({{0,0},{0,0}},-0.8+I*1.2)");

    check(
        "tens={{{4,5},{1,2},{1,7},{9,6},{1,9}},{{1,0},{5,6},{2,0},{8,5},{0,8}},{{0,6},{9,2},{1,7},{8,5},{9,6}}}", //
        "{{{4,5},{1,2},{1,7},{9,6},{1,9}},{{1,0},{5,6},{2,0},{8,5},{0,8}},{{0,6},{9,2},{1,\n" //
            + "7},{8,5},{9,6}}}");
    // TODO
    check("Transpose(SparseArray(tens), {3,1,2}) // Normal", //
        "{{{4,1,0},{5,0,6}},{{1,5,9},{2,6,2}},{{1,2,1},{7,0,7}},{{9,8,8},{6,5,5}},{{1,0,9},{\n" //
            + "9,8,6}}}");

    check("Transpose(tens, {3,1,2})", //
        "{{{4,1,0},{5,0,6}},{{1,5,9},{2,6,2}},{{1,2,1},{7,0,7}},{{9,8,8},{6,5,5}},{{1,0,9},{\n" //
            + "9,8,6}}}");

    check("Transpose({{1,2},{3,4}})", //
        "{{1,3},{2,4}}");
    check("Transpose({{1,2},{3,4},{5,6}})", //
        "{{1,3,5},{2,4,6}}");

    check("Transpose({{-1}},{2})", //
        "Transpose({{-1}},{2})");
    check("Transpose({{0,1,2},{0.7121489163040792,-0.4571283540266432 }})", //
        "{{0,1,2},{0.712149,-0.457128}}\uF3C7");


    check("Transpose({{},{},{}})", //
        "{}");
    check("Transpose(SparseArray({{1, 2, 3}, {4, 5, 6}})) // Normal", //
        "{{1,4},{2,5},{3,6}}");
    check("Transpose(SparseArray({{1, 2, 3}, {4, 5, 6}}))", //
        "SparseArray(Number of elements: 6 Dimensions: {3,2} Default value: 0)");
    check("Transpose({{1, 2, 3}, {4, 5, 6}}, {2,1})", //
        "{{1,4},{2,5},{3,6}}");
    check("Transpose({{1, 2, 3}, {4, 5, 6}}, {1,2})", //
        "{{1,2,3},{4,5,6}}");

    check("m = Array(a, {2, 3, 2})", //
        "{{{a(1,1,1),a(1,1,2)},{a(1,2,1),a(1,2,2)},{a(1,3,1),a(1,3,2)}},{{a(2,1,1),a(2,1,\n"
            + "2)},{a(2,2,1),a(2,2,2)},{a(2,3,1),a(2,3,2)}}}");
    check("Transpose(m, {1,3,2})",
        "{{{a(1,1,1),a(1,2,1),a(1,3,1)},{a(1,1,2),a(1,2,2),a(1,3,2)}},{{a(2,1,1),a(2,2,1),a(\n"
            + "2,3,1)},{a(2,1,2),a(2,2,2),a(2,3,2)}}}");
    check("Transpose(m, {3,2,1})", //
        "{{{a(1,1,1),a(2,1,1)},{a(1,2,1),a(2,2,1)},{a(1,3,1),a(2,3,1)}},{{a(1,1,2),a(2,1,\n"
            + "2)},{a(1,2,2),a(2,2,2)},{a(1,3,2),a(2,3,2)}}}");
    check("Transpose(m, {2,1,3})", //
        "{{{a(1,1,1),a(1,1,2)},{a(2,1,1),a(2,1,2)}},{{a(1,2,1),a(1,2,2)},{a(2,2,1),a(2,2,\n"
            + "2)}},{{a(1,3,1),a(1,3,2)},{a(2,3,1),a(2,3,2)}}}");

    check("s = SparseArray(m)", //
        "SparseArray(Number of elements: 12 Dimensions: {2,3,2} Default value: 0)");

    check("t=Transpose(s, {1,3,2})", //
        "SparseArray(Number of elements: 12 Dimensions: {2,2,3} Default value: 0)");
    check("t // MatrixForm", //
        "{{{a(1,1,1),a(1,2,1),a(1,3,1)},{a(1,1,2),a(1,2,2),a(1,3,2)}},\n" //
            + " {{a(2,1,1),a(2,2,1),a(2,3,1)},{a(2,1,2),a(2,2,2),a(2,3,2)}}}");

    check("t=Transpose(s, {3,2,1})", //
        "SparseArray(Number of elements: 12 Dimensions: {2,3,2} Default value: 0)");
    check("t // MatrixForm", //
        "{{{a(1,1,1),a(2,1,1)},{a(1,2,1),a(2,2,1)},{a(1,3,1),a(2,3,1)}},\n" //
            + " {{a(1,1,2),a(2,1,2)},{a(1,2,2),a(2,2,2)},{a(1,3,2),a(2,3,2)}}}");

    check("t=Transpose(s, {2,1,3})", //
        "SparseArray(Number of elements: 12 Dimensions: {3,2,2} Default value: 0)");
    check("t // MatrixForm", //
        "{{{a(1,1,1),a(1,1,2)},{a(2,1,1),a(2,1,2)}},\n" //
            + " {{a(1,2,1),a(1,2,2)},{a(2,2,1),a(2,2,2)}},\n" //
            + " {{a(1,3,1),a(1,3,2)},{a(2,3,1),a(2,3,2)}}}");



    check("Transpose({{1, 2, 3}, {4, 5, 6}})", //
        "{{1,4},{2,5},{3,6}}");
  }

  @Test
  public void testUnitaryMatrixQ() {

    check("m0 =  {{0, I}, {I, 0}};", //
        "");
    check("UnitaryMatrixQ(m0)", //
        "True");

    check("m1 = 1/Sqrt(5)*{{1, 2}, {-2, 1}};", //
        "");
    check("UnitaryMatrixQ(m1)", //
        "True");

    check("m2 = ({\n" //
        + " {1, 0, 0},\n" //
        + " {0, Cosh(Im(a))/Sqrt(Cosh(2*Im(a))), \n" //
        + " I*Sinh(Im(a))/Sqrt(Cosh(2*Im(a)))},\n" //
        + " {0 , I*Sinh(Im(a))/Sqrt(Cosh(2*Im(a))), \n" //
        + " Cosh(Im(a))/Sqrt(Cosh(2*Im(a)))}\n" //
        + " });", //
        "");

    check("UnitaryMatrixQ(m2)", //
        "True");
  }

  @Test
  public void testUnitVector() {
    // message: UnitVector: Positive machine-sized integer expected at position 2 in
    // UnitVector(4,0).
    check("UnitVector(4,0)", //
        "UnitVector(4,0)");
    check("UnitVector(-3)", //
        "UnitVector(-3)");
    check("UnitVector(4,-2)", //
        "UnitVector(4,-2)");
    check("UnitVector(2)", //
        "{0,1}");
    check("UnitVector(4,3)", //
        "{0,0,1,0}");
    check("UnitVector(4,4)", //
        "{0,0,0,1}");
    check("UnitVector(4,5)", //
        "UnitVector(4,5)");
  }

  @Test
  public void testUpperTriangularize() {
    // an offset beyond the size keeps all or nothing
    check(
        "{UpperTriangularize({{5, 6}, {7, 8}}, -2^70), UpperTriangularize({{5, 6}, {7, 8}}, 2^70), "
            + "LowerTriangularize({{5, 6}, {7, 8}}, 2^70)}", //
        "{\n{{5,6},\n {7,8}},\n{{0,0},\n {0,0}},\n{{5,6},\n {7,8}}}");
    // every column, also the ones where j - k leaves the int range
    check("t3 = {{1, 2, 3, 4}, {5, 6, 7, 8}, {9, 1, 2, 3}}; "
        + "{UpperTriangularize(t3, -2^70) == t3, Total(LowerTriangularize(t3, -2^70), 2), "
        + "UpperTriangularize(t3, -2147483647) == t3, Total(UpperTriangularize(t3, 2147483647), 2)}", //
        "{True,0,True,0}");
    check("Normal(UpperTriangularize(SparseArray({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}})))", //
        "{{a,b,c,d},{0,e,f,g},{0,0,j,k},{0,0,0,o}}");
    check("UpperTriangularize({{1,0}, {0,1}},{})", //
        "UpperTriangularize({{1,0},{0,1}},{})");
    check("UpperTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}}, 1)", //
        "{{0,b,c,d},\n" + " {0,0,f,g},\n" + " {0,0,0,k},\n" + " {0,0,0,0}}");
    check("UpperTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}})", //
        "{{a,b,c,d},\n" + " {0,e,f,g},\n" + " {0,0,j,k}}");
    check("UpperTriangularize({{a,b,c,d}, {d,e,f,g}, {h,i,j,k}, {l,m,n,o}})", //
        "{{a,b,c,d},\n" + " {0,e,f,g},\n" + " {0,0,j,k},\n" + " {0,0,0,o}}");
  }

  @Test
  public void testUpperTriangularMatrixQ() {
    check("m={{a,b,c},{0,e,f},{0,0,g}}", //
        "{{a,b,c},{0,e,f},{0,0,g}}");

    check("UpperTriangularMatrixQ(m,-5)", //
        "True");
    check("UpperTriangularMatrixQ(m,-2)", //
        "True");
    check("UpperTriangularMatrixQ(m,-1)", //
        "True");
    check("UpperTriangularMatrixQ(m)", //
        "True");
    check("UpperTriangularMatrixQ(m,1)", //
        "False");
    check("UpperTriangularMatrixQ(m,5)", //
        "False");

    check("m={{0, 0, 0}, {1, 2, 0}, {2, 3, 0}}", //
        "{{0,0,0},{1,2,0},{2,3,0}}");
    check("UpperTriangularMatrixQ(m,-1)", //
        "False");
    check("UpperTriangularMatrixQ(m)", //
        "False");

    check("s = SparseArray({{1, 1} -> 2, {2, 1} -> 1, {3, 2} -> 5}, {3, 3});", //
        "");
    check("UpperTriangularMatrixQ(s)", //
        "False");
  }

  @Test
  public void testVandermondeMatrix() {
    check("VandermondeMatrix({a,b,c})", //
        "{{1,a,a^2},\n" //
            + " {1,b,b^2},\n" //
            + " {1,c,c^2}}");
    check("VandermondeMatrix({a,b,c,d})", //
        "{{1,a,a^2,a^3},\n" //
            + " {1,b,b^2,b^3},\n" //
            + " {1,c,c^2,c^3},\n" //
            + " {1,d,d^2,d^3}}");
  }

  @Test
  public void testVectorAngle() {
    check("VectorAngle({x,-3,-1/2},{x,-3,-1/2})", //
        "ArcCos((37/4+x*Conjugate(x))/(37/4+Abs(x)^2))");
    check("(1/2)*Sqrt(2)", //
        "1/Sqrt(2)");
    check("ArcCos(1/Sqrt(2))", //
        "Pi/4");
    check("VectorAngle({1,0},{0,1})", //
        "Pi/2");
    check("VectorAngle({1, 2}, {3, 1})", //
        "Pi/4");
    check("VectorAngle({1, 1, 0}, {1, 0, 1})", //
        "Pi/3");
    check("VectorAngle({0, 1}, {0, 1})", //
        "0");

    check("VectorAngle({1,0,0},{1,1,1})", //
        "ArcCos(1/Sqrt(3))");
    check("VectorAngle({1,0},{1,1})", //
        "Pi/4");

    check("Norm({1,0})", //
        "1");
    check("Norm({1,1})", //
        "Sqrt(2)");
    check("{1,0}.{1,1}", //
        "1");
  }

  @Test
  public void testVectorGreater() {
    check("VectorGreaterEqual({SparseArray({1,2,3}),{0,1}})", //
        "False");

    check("VectorGreater({{ },{ }})", //
        "True");
    check("VectorGreater({{ },{ }})", //
        "True");
    check("VectorGreater({{11,12,13},{1/2,-4,-2/3}})", //
        "True");
    check("VectorGreater({{11,12,13},{1/2,12,-2/3}})", //
        "False");
    check("VectorGreater({{11,12,13},{1/2,b,-2/3}})", //
        "VectorGreater({{11,12,13},{1/2,b,-2/3}})");
  }

  @Test
  public void testVectorQ() {
    check("VectorQ({-11/4,33/4,-5/4})", //
        "True");
    check("VectorQ({-11/4,33/4,{-5/4,b}})", //
        "False");

    check("isVecQ(v_) := Length(v) == 3 && VectorQ(v);", //
        "");
    check("isVecQ({a,b,c})", //
        "True");
    check("isVecQ(Det({{{1,0,0},{0,1,0}, {0,0,1}},{a,b,c},{d,e,f}}))", //
        "False");
    check("fromCartesian(pt_?isVecQ, coordsys:_f) := {pt,coordsys};", //
        "");
    check("fromCartesian( {d,e,f} ,g(x))", //
        "fromcartesian({d,e,f},g(x))");
    check("fromCartesian( {d,e,f} ,f(x))", //
        "{{d,e,f},f(x)}");
    check("VectorQ(SparseArray({1, 1/2, 3, I}), NumberQ)", //
        "True");
    check("VectorQ({1, 1/2, 3, I}, NumberQ)", //
        "True");
    check("VectorQ({a, b, c})", //
        "True");
  }

  /** The spectral norm of a single row or column is the norm of its entries. */
  @Test
  public void testNormRowOrColumnMatrix() {
    check("Norm({{p, q, r}})", //
        "Sqrt(p*Conjugate(p)+q*Conjugate(q)+r*Conjugate(r))");
    check("Norm({{p}, {q}})", //
        "Sqrt(p*Conjugate(p)+q*Conjugate(q))");
    check("Norm({{1+I, 1}})", //
        "Sqrt(3)");
    check("Norm({{p, q, r}}) /. {p->2, q->3, r->6}", //
        "7");
    check("Norm({{5, 12}})", //
        "13");
    check("Norm({{0.6}, {0.8}})", //
        "1.0");
  }

  /** The largest singular value of a symbolic 2x2 matrix in closed form. */
  @Test
  public void testNormComplexMatrix() {
    check("{Norm({{1+I,2},{3,4}},\"Frobenius\"), Norm({{3+4*I,1},{2,5*I}},1), Norm({{3+4*I,1},{2,5*I}},Infinity)}", //
        "{Sqrt(31),7,7}");
    check("{Norm({{1.0+I,2},{3,4}},\"Frobenius\"), Norm({{3.0+4*I,1},{2,5*I}},1), Norm({{1.0+I,2},{3,4}},Infinity)}", //
        "{5.56776,7.0,7.0}");
    check("Norm({{a,b},{c,d}},\"Frobenius\")", //
        "Sqrt(Abs(a)^2+Abs(b)^2+Abs(c)^2+Abs(d)^2)");
    // symbolic entries keep their exact numbers
    check("Norm({{1.0,a^2},{Pi*b,c}},1)", //
        "Max(1.0+Pi*Abs(b),Abs(a)^2+Abs(c))");
    check("{Norm({{1.0+I,0},{0,2}},1), Norm({{1.0*I,Sqrt(2)},{0,Pi}},Infinity)}", //
        "{2.0,3.14159}");
  }

  /** The squares of the machine numbers are outside the range of machine numbers. */
  @Test
  public void testNormMachineAndExactEntries() {
    check("{Norm({{3.0*^200*I,4*10^200},{0,0}},\"Frobenius\"), Norm({{1.0*^-200*I,0},{0,0}},\"Frobenius\")}", //
        "{5.*10^200,1.*10^-200}");
    check("{Norm({{3.0*^200,0},{0,4*10^200}},\"Frobenius\"), Norm({{3.0*^-200,0},{0,4*10^(-200)}},\"Frobenius\")}", //
        "{5.*10^200,5.*10^-200}");
    check("{Norm({3.0*^200,4*10^200}), Norm({1.0,2,Sqrt(11)}), Norm({1.0,x})}", //
        "{5.*10^200,4.0,Sqrt(1.0+Abs(x)^2)}");
    check("Norm(SparseArray({{1,1}->3.0*^200*I,{2,2}->4*10^200}),\"Frobenius\")", //
        "5.*10^200");
  }

  @Test
  public void testNormSymbolic2x2() {
    check("Head(Norm({{a, b}, {c, d}}))", //
        "Max");
    check("N(Norm({{a, b}, {c, d}}) /. {a->2, b->-1, c->1, d->3})", //
        "3.19258");
    check("Norm(N({{2, -1}, {1, 3}}))", //
        "3.19258");
    // entries too large for a useful closed form stay unevaluated
    check("Head(Check(Norm({{(p + q + r)^25, s}, {t, u}}), failed))", //
        "Norm");
    // larger symbolic matrices stay unevaluated without a message
    check("Head(Check(Norm({{a, b}, {c, d}, {e, f}}), failed))", //
        "Norm");
  }

  @Test
  public void testNumericDefectiveEigenvectors() {
    // a Jordan block of 3 and the simple eigenvalue -2: the second vector of 3 depends on the first
    check("Eigensystem(N({{3,1,0},{0,3,0},{0,0,-2}}))", //
        "{{3.0,3.0,-2.0},{{1.0,0.0,0.0},{0.0,0.0,0.0},{0.0,0.0,1.0}}}");
    check("Eigenvectors(N({{3,1,0},{0,3,0},{0,0,-2}}))", //
        "{{1.0,0.0,0.0},{0.0,0.0,0.0},{0.0,0.0,1.0}}");
    check("Eigenvalues(N({{3,1,0},{0,3,0},{0,0,-5}}))", //
        "{-5.0,3.0,3.0}");
    // distinct eigenvalues 1+-2*10^-4 with nearly parallel vectors keep both
    check("Eigenvectors({{1.0, 2.0}, {2.0*10^-8, 1.0}})", //
        "{{1.0,0.0001},{1.0,-0.0001}}");
  }

  @Test
  public void testNumericEigenvectorsCloseSimpleEigenvalues() {
    // distinct eigenvalues 2 and 2.000001 with nearly parallel eigenvectors
    check("Eigenvectors({{2.0, 4.0}, {0.0, 2.000001}})", //
        "{{1.0,2.5*10^-7},{1.0,0.0}}");
    // the number of vectors of a defective matrix
    check("Eigenvectors({{4.0, 1.0, 0.0}, {0.0, 4.0, 0.0}, {0.0, 0.0, -3.0}}, 2)", //
        "{{1.0,0.0,0.0},{0.0,0.0,0.0}}");
  }

  @Test
  public void testEigenvectorsCloseMachineEigenvalues() {
    // computed eigenvalues which differ keep a vector each
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}})", //
        "{{1.0,1.*10^-8},{1.0,0.0}}");
    check("Eigensystem({{3.0, 2.0}, {0.0, 3.00000002}})", //
        "{{3.0,3.0},{{1.0,1.*10^-8},{1.0,0.0}}}");
    check("Table(Eigenvectors({{5.0, 1.0}, {0.0, 5.0+10.0^(-k)}})[[2]], {k, {3, 9, 13, 16}})", //
        "{{1.0,0.0},{1.0,0.0},{1.0,0.0},{0.0,0.0}}");
    // the complex decomposition misses both vectors here
    check("Eigensystem({{2.0, 1.0}, {10.0^(-14), 2.0}})", //
        "{{2.0,2.0},{{1.0,1.*10^-7},{1.0,-1.*10^-7}}}");
  }

  @Test
  public void testEigenvectorsTriangularRepeatedDiagonal() {
    // the eigenvalues of a triangular matrix are its diagonal, not split by rounding
    check("Eigensystem({{3.0,0.0,0.0,0.0},{2.0,3.0,0.0,0.0},{0.0,1.0,5.0,0.0},{0.0,0.0,2.0,5.0}})", //
        "{{5.0,5.0,3.0,3.0},{{0.0,0.0,0.0,1.0},{0.0,0.0,0.0,0.0},{0.0,0.816497,-0.408248,0.408248},{0.0,0.0,0.0,0.0}}}");
    check("Eigenvalues({{3.0,0.0,0.0,0.0},{2.0,3.0,0.0,0.0},{0.0,1.0,5.0,0.0},{0.0,0.0,2.0,5.0}})", //
        "{5.0,5.0,3.0,3.0}");
    check("Eigensystem({{4.0,0.0,0.0},{1.0,4.0,0.0},{2.0,3.0,-2.0}})", //
        "{{4.0,4.0,-2.0},{{0.0,0.894427,0.447214},{0.0,0.0,0.0},{0.0,0.0,1.0}}}");
    check("Eigensystem({{3.0,0.0,2.0},{0.0,3.0,1.0},{0.0,0.0,3.0}})", //
        "{{3.0,3.0,3.0},{{1.0,0.0,0.0},{0.0,1.0,0.0},{0.0,0.0,0.0}}}");
    check("Eigenvectors({{3.0,0.0,0.0},{0.0,3.0,0.0},{0.0,0.0,3.0}})", //
        "{{1.0,0.0,0.0},{0.0,1.0,0.0},{0.0,0.0,1.0}}");
  }

  @Test
  public void testEigenvectorsOfRepeatedEigenvalue() {
    // triangular matrices with an eigenspace of two dimensions
    check("Eigensystem({{-2.0,1.0,3.0},{0.0,-2.0,0.0},{0.0,0.0,-2.0}})", //
        "{{-2.0,-2.0,-2.0},{{1.0,0.0,0.0},{0.0,0.948683,-0.316228},{0.0,0.0,0.0}}}");
    check("Eigensystem({{I,2.0,3.0},{0.0,I,0.0},{0.0,0.0,I}})", //
        "{{I*1.0,I*1.0,I*1.0},{{1.0,0.0,0.0},{0.0,0.83205,-0.5547},{0.0,0.0,0.0}}}");
    check("Eigenvectors({{1.0,0.0,0.0},{2.0,1.0,2.0},{0.0,0.0,1.0}})", //
        "{{0.0,1.0,0.0},{0.707107,0.0,-0.707107},{0.0,0.0,0.0}}");
    // the iterations don't converge
    check("Eigensystem({{-4.0,-1.0,1.0},{0.0,-6.0,1.0},{0.0,-4.0,-2.0}})", //
        "{{-4.0,-4.0,-4.0},{{1.0,0.0,0.0},{0.0,0.0,0.0},{0.0,0.0,0.0}}}");
    check("Eigenvalues({{3.0-I,3.0,0.0},{0.0,3.0-I,0.0},{0.0,-2.0,3.0-I}})", //
        "{3.0+I*(-1.0),3.0+I*(-1.0),3.0+I*(-1.0)}");
    check("Eigenvectors({{3.0-I,3.0,0.0},{0.0,3.0-I,0.0},{0.0,-2.0,3.0-I}})", //
        "{{1.0,0.0,0.0},{0.0,0.0,1.0},{0.0,0.0,0.0}}");
    // the computed eigenvalues differ in the last bit, the vectors don't
    check("Eigenvectors({{2.0,-9.0},{1.0,-4.0}})", //
        "{{0.948683,0.316228},{0.0,0.0}}");
    check("Eigenvectors({{4.0+I,1.0},{-1.0,2.0+I}})", //
        "{{0.707107,-0.707107},{0.0,0.0}}");
  }

  @Test
  public void testEigensystemWithConsistentParts() {
    // Eigenvalues, Eigenvectors and Eigensystem agree, and m.v == lambda*v
    check("m={{3.0,1.0,0.0},{-1.0,5.0,0.0},{0.0,0.0,4.0}};" //
        + "{l,v}=Eigensystem(m);" //
        + "{l==Eigenvalues(m),v==Eigenvectors(m),Max(Abs(m.Transpose(v)-Transpose(l*v)))<10^-13,MatrixRank(v)}", //
        "{True,True,True,2}");
    // a sparse matrix: the zero is repeated, but not in the block of the other eigenvalues
    check("m=N(Normal(SparseArray({{1,2}->1,{2,3}->1,{3,1}->1,{4,1}->1,{4,5}->1,{6,4}->1,{7,6}->2,{8,3}->1},{8,8})));" //
        + "{l,v}=Eigensystem(m);" //
        + "{Count(l,x_/;Abs(x)<10^-12),Max(Abs(m.Transpose(v)-Transpose(l*v)))<10^-13,MatrixRank(v),8-MatrixRank(m)}", //
        "{5,True,5,2}");
  }

  @Test
  public void testEigenvectorsTooManyItems() {
    // Cannot take eigenvectors 1 through 3 out of the total of 2 eigenvectors.
    for (String matrix : new String[] {"{{2,1},{5,3}}", "{{2.0,1.0},{5.0,3.0}}",
        "N({{2,1},{5,3}},20)"}) {
      for (String count : new String[] {"3", "-3", "{3}"}) {
        check("Head/@{Eigenvectors(" + matrix + "," + count + "),Eigensystem(" + matrix + "," + count + ")}", //
            "{Eigenvectors,Eigensystem}");
      }
      check("Length/@{Eigenvectors(" + matrix + ",2),Eigenvectors(" + matrix + ",UpTo(3)),Eigenvectors(" + matrix + ",-1)}", //
          "{2,2,1}");
    }
    check("Head(Eigenvectors({{3.0,2.0},{0.0,3.0}},-3,ZeroTest->(Abs(#)<1/10&)))", //
        "Eigenvectors");
    // two matrices
    check("Head(Eigenvectors({{{2,1},{5,3}},{{1,0},{0,2}}},3))", //
        "Eigenvectors");
  }

  @Test
  public void testEigenvectorsZeroTestOption() {
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{1.0,0.0},{0.0,0.0}}");
    check("Eigensystem({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{3.0,3.0},{{1.0,0.0},{0.0,0.0}}}");
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, 1, ZeroTest->(Abs(#)<10^-6&))", //
        "{{1.0,0.0}}");
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, -1, ZeroTest->(Abs(#)<10^-6&))", //
        "{{0.0,0.0}}");
    // a test which separates the eigenvalues keeps the vectors
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->(Abs(#)<10^-12&))", //
        "{{1.0,1.*10^-8},{1.0,0.0}}");
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->Automatic)", //
        "{{1.0,1.*10^-8},{1.0,0.0}}");
    // a diagonalizable matrix keeps a basis
    check("MatrixRank(Eigenvectors({{2.0,0,0},{0,2.0+10.0^(-9),0},{0,0,5.0}}, ZeroTest->(Abs(#)<10^-6&)))", //
        "3");
    // Eigenvalues has no option ZeroTest
    check("Eigenvalues({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->(Abs(#)<10^-6&))", //
        "Eigenvalues({{3.0,2.0},{0.0,3.0}},ZeroTest->(Abs(#1)<1/10^6&))");
    check("Options(Eigenvectors)", //
        "{Method->Automatic,ZeroTest->Automatic}");
    check("Options(Eigenvalues)", //
        "{Method->Automatic}");
    // the options in either order
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, Method->Automatic, ZeroTest->(Abs(#)<10^-6&))", //
        "{{1.0,0.0},{0.0,0.0}}");
    check("Eigenvectors({{3.0, 2.0}, {0.0, 3.00000002}}, ZeroTest->(Abs(#)<10^-6&), Method->Automatic)", //
        "{{1.0,0.0},{0.0,0.0}}");
    check("Eigenvectors({{4.0, 1.0, 0.0}, {0.0, 4.0+10.0^(-9), 0.0}, {0.0, 0.0, 4.0+3*10.0^(-9)}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{0.0,0.0,1.0},{1.0,0.0,0.0},{0.0,0.0,0.0}}");
    check("Eigenvectors({{3, 2}, {0, 3}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{1,0},{0,0}}");
    check("Module({p={{2.0,1,0,1},{0,1,2,1},{1,0,1,2},{1,1,0,3}}, j}, "
        + "j=3.0*IdentityMatrix(4)+DiagonalMatrix({1,1,1},1); "
        + "Map(Norm(#)>0.5&, Eigenvectors(p.j.Inverse(p), ZeroTest->(Abs(#)<10^-2&))))", //
        "{True,False,False,False}");
  }

  @Test
  public void testEigenvaluesOrderAndTriangularMatrices() {
    // equal norms: the smaller real part first
    check("Eigensystem({{2.0,0.0,0.0},{0.0,-2.0,0.0},{0.0,0.0,2.0}})", //
        "{{-2.0,2.0,2.0},{{0.0,1.0,0.0},{1.0,0.0,0.0},{0.0,0.0,1.0}}}");
    check("Eigenvalues({{-2.0,0.0,0.0},{0.0,2.0,0.0},{0.0,0.0,-2.0}})", //
        "{-2.0,-2.0,2.0}");
    // the diagonal of a triangular matrix
    check("Eigenvalues({{4.0,1.0},{0.0,4.0+10.0^(-14)}})", //
        "{4.0,4.0}");
    check("Eigenvectors({{4.0,3.0},{0.0,4.000001}})", //
        "{{1.0,3.33333*10^-7},{1.0,0.0}}");
    // a complex triangular matrix
    check("Eigenvectors({{2.0+I,1.0},{0.0,2.0+I}})", //
        "{{1.0,0.0},{0.0,0.0}}");
    check("Eigensystem({{2.0+I,1.0},{0.0,2.0+I+10.0^(-8)}})", //
        "{{2.0+I*1.0,2.0+I*1.0},{{1.0,1.*10^-8},{1.0,0.0}}}");
    check("Eigenvalues({{2.0+I,1.0},{0.0,2.0+I+10.0^(-8)}})", //
        "{2.0+I*1.0,2.0+I*1.0}");
  }

  @Test
  public void testNullSpaceOfInexactMatrixOfRankTwo() {
    // the tolerance is relative to the size of the matrix
    check("NullSpace(10.0^-6*{{1.0,2.0,3.0},{4.0,5.0,6.0},{7.0,8.0,9.0}})", //
        "{{1.0,-2.0,1}}");
    check("Map(Length(NullSpace(#*{{-2.59,-3.37},{3.21,-4.01},{-1.49,-0.24},{-3.22,4.02}}."
        + "{{4.87,-3.40,0.24},{-4.73,-3.18,1.65}}))&,{10.0^-20,10.0^-6,1,10.0^6})", //
        "{1,1,1,1}");
    // a difference above the rounding errors is a pivot
    check("NullSpace({{1.0, 2.0}, {2.0, 4.0000000001}})", //
        "{}");
    check("With({m={{3.6,2.7},{0.7,-3.0},{-3.4,-0.1}}.{{4.5,2.5,2.0},{-1.6,-1.3,-3.1}}},"
        + "Norm(Flatten(m.Transpose(NullSpace(m))))<10^-12)", //
        "True");
  }

  @Test
  public void testLeastSquaresOfSeveralColumns() {
    check("LeastSquares({{1,2},{3,4},{5,6}},{{1,0},{0,1},{0,0}})", //
        "{{-4/3,-1/3},{13/12,1/3}}");
    check("Norm(Flatten(LeastSquares(N({{1,2},{3,4},{5,6}}),{{1,0},{0,1},{0,0}})"
        + "-{{-4/3,-1/3},{13/12,1/3}}))<10^-12", //
        "True");
    // complex numbers: the residual is orthogonal to the columns
    check("With({a=N({{1+I,2},{3,4-I},{5,6}}),b={1.0,2.0,3.0}},"
        + "Norm(ConjugateTranspose(a).(a.LeastSquares(a,b)-b))<10^-12)", //
        "True");
    check("LeastSquares({{1,2},{3,4},{5,6}},{{1,0},{0,1}})", //
        "LeastSquares(\n{{1,2},\n {3,4},\n {5,6}},\n{{1,0},\n {0,1}})");
    check("LeastSquares({{1,2},{3,4},{5,6}},{1,0})", //
        "LeastSquares(\n{{1,2},\n {3,4},\n {5,6}},{1,0})");
  }

  @Test
  public void testLeastSquaresOfSingularMatrix() {
    // each column is the solution for the single right hand side
    check("LeastSquares({{1,2,3},{4,5,6}},{{1,0},{0,1}})", //
        "{{-5/3,2/3},{4/3,-1/3},{0,0}}");
    check("With({m={{1,2},{2,4},{3,6}},b={{1,0},{0,1},{2,5}}},"
        + "LeastSquares(m,b)==Transpose({LeastSquares(m,b[[All,1]]),LeastSquares(m,b[[All,2]])}))", //
        "True");
  }

  @Test
  public void testNullSpaceOfLargeAndMixedNumbers() {
    check("NullSpace(10^40*N({{1,2},{2,5}},30))", //
        "{}");
    check("NullSpace(10^40*N({{1,2,3},{4,5,6},{7,8,9}},30))", //
        "{{1,-2,1}}");
    check("NullSpace({{1.0*10^-12,Pi*10^-12}})", //
        "{{-3.14159,1}}");
  }

  @Test
  public void testNullSpaceOfIllConditionedMatrix() {
    // a very small pivot
    check("Table(With({m=Table(1.0/(i+j-1),{i,n},{j,n})},With({v=NullSpace(m)},"
        + "ListQ(v)&&(v=={}||Norm(Flatten(m.Transpose(v)))<10^-10))),"
        + "{n,{9,14,18}})", //
        "{True,True,True}");
  }

  @Test
  public void testNullSpaceZeroTestMachineMatrix() {
    // a number which no pivot can be is zero
    check("NullSpace({{-4.0*10^-8, 2.0}, {0.0, 0.0}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{1.0,0.0}}");
    check("NullSpace({{2.0, -4.0*10^-8}, {0.0, 0.0}}, ZeroTest->(Abs(#)<10^-6&))", //
        "{{2.*10^-8,1.0}}");
    check("NullSpace({{3.0, 3.0000003}, {3.0, 3.0}}, ZeroTest->(Abs(#)<10^-3&))", //
        "{{-1.0,1.0}}");
    // without the option the free variable stays exact
    check("NullSpace({{-4.0*10^-8, 2.0}, {0.0, 0.0}})", //
        "{{5.*10^7,1}}");
  }

  /** One machine number makes every component of a solution a machine number. */
  @Test
  public void testLinearSolveMixedNumbers() {
    check("LinearSolve({{1.0, 2}, {3, 4}}, {1, 2})", //
        "{0.0,0.5}");
    check("LinearSolve({{1.0, 2}, {3, 4}})[{1, 2}]", //
        "{0.0,0.5}");
    check("LinearSolve({{1, 2}, {3, 4}})[{1.0, 2}]", //
        "{0.0,0.5}");
    check("LinearSolve({{1, 0}, {0, 2}}, {3, 5.0})", //
        "{3.0,2.5}");
    check("LinearSolve({{1, 0}, {0, 2}}, {3.0, x})", //
        "{3.0,0.5*x}");
    // exact and symbolic systems stay as they are
    check("LinearSolve({{1, 2}, {3, 4}}, {1, 2})", //
        "{0,1/2}");
    check("LinearSolve({{1, 0}, {0, 2}}, {3, x})", //
        "{3,x/2}");
  }

  @Test
  public void testHessenbergDecompositionComplex() {
    check("m = {{1.0+I, 2, 3, I}, {4, 5-I, 6, 1}, {7, 8, 9*I, 2}, {2, I, 3, 4}};"
        + "{p, h} = HessenbergDecomposition(m);"
        + "{Max(Abs(p.h.ConjugateTranspose(p) - m)) < 10^-12, "
        + "Max(Abs(p.ConjugateTranspose(p) - IdentityMatrix(4))) < 10^-12, "
        + "Max(Abs({h[[3, 1]], h[[4, 1]], h[[4, 2]]})) < 10^-12}", //
        "{True,True,True}");
    // the subdiagonal is real
    check("{p, h} = HessenbergDecomposition({{2.0, I, 1}, {3, 1+I, 4}, {4*I, 0, 1-I}});"
        + "{h[[2, 1]], Im(h[[3, 2]]) == 0, Max(Abs(p.h.ConjugateTranspose(p) - "
        + "{{2, I, 1}, {3, 1+I, 4}, {4*I, 0, 1-I}})) < 10^-12}", //
        "{-5.0,True,True}");
    check("HessenbergDecomposition({{a, I}, {2, 3}})", //
        "HessenbergDecomposition(\n{{a,I},\n {2,3}})");
  }

  /** Equal levels select the diagonal of these levels. */
  @Test
  public void testTransposeRepeatedLevels() {
    check("Transpose({{1,2,5},{3,4,6}},{1,1})", //
        "Transpose({{1,2,5},{3,4,6}},{1,1})");
    check("Check(Transpose({{1,2,5},{3,4,6}},{1,1}),failed,Transpose::diagnl)", //
        "failed");
    check("Check(Transpose({{1,2},{3,4}},{2,2}),failed,Transpose::newdims)", //
        "failed");
    check("{Head(#),Normal(#)}&@Transpose(SparseArray({{1,2,5},{3,0,6},{7,8,9}}),{1,1})", //
        "{SparseArray,{1,0,9}}");
    check("Normal(ConjugateTranspose(SparseArray({{1+I,2},{3,4-I}}),{1,1}))", //
        "{1-I,4+I}");
    check("Transpose(Array(a,{2,2,2,2}),{1,2,2,1})"
        + "==Normal(Transpose(SparseArray(Array(a,{2,2,2,2})),{1,2,2,1}))", //
        "True");
    check("Transpose(Array(a,{2,2,2}),{1,1,1})", //
        "{a(1,1,1),a(2,2,2)}");
    check("Transpose(Array(a,{2,3,2}),{1,2,1})", //
        "{{a(1,1,1),a(1,2,1),a(1,3,1)},{a(2,1,2),a(2,2,2),a(2,3,2)}}");
    check("ConjugateTranspose({{1+I,2},{3,4-I}},{1,1})", //
        "{1-I,4+I}");
    check("Transpose({{1,2},{3,4}},{2,2})", //
        "Transpose({{1,2},{3,4}},{2,2})");
  }

  @Test
  public void testInverseWithSmallPivot() {
    check("With({p={{0.0027,-0.99999},{0.99999,0.0027}}},Max(Abs(Inverse(p).p-IdentityMatrix(2)))<10^-15)", //
        "True");
    check("With({p={{0.0027,-0.99999},{0.99999,0.0027}}},Max(Abs(p.LinearSolve(p,IdentityMatrix(2))-IdentityMatrix(2)))<10^-15)", //
        "True");
    check("With({p={{0.0,1.0+I},{1.0*I,2.0}}},Max(Abs(Inverse(p).p-IdentityMatrix(2)))<10^-15)", //
        "True");
    check("With({p={{0,1,2,1/2},{3,1/1000,1,1/4},{1,1,I,2},{1/2,4,1,1}}},Abs(Det(N(p))-Det(p))<10^-13)", //
        "True");
  }

  @Test
  public void testPseudoInverseComplexMachine() {
    check("PseudoInverse({{1.0,2.0*I}})", //
        "{{0.2},\n" //
            + " {I*(-0.4)}}");
    check("With({p={{1,I},{I,-1}}},Max(Abs(PseudoInverse(N(p))-PseudoInverse(p)))<10^-15)", //
        "True");
  }

  @Test
  public void testMatrixFunctionsOfDiagonal() {
    check("MatrixExp({{I*Pi,0,0,0},{0,-5/2,0,0},{0,0,1,0},{0,0,0,b}})", //
        "{{-1,0,0,0},{0,1/E^(5/2),0,0},{0,0,E,0},{0,0,0,E^b}}");
    check("MatrixLog({{2,0,0},{0,3,0},{0,0,b}})", //
        "{{Log(2),0,0},{0,Log(3),0},{0,0,Log(b)}}");
  }

  @Test
  public void testRowReduceMachinePivots() {
    check("With({p={{-1/3-2*I,0,0,-3/5-2/7*I},{-1-I,0,-2/7*I,-1/6+3*I},{1-2*I,0,-3-I,-1/2-2*I},{1-I,-2+3*I,0,-2-I}}},{RowReduce(p)===IdentityMatrix(4),Max(Abs(RowReduce(N(p))-IdentityMatrix(4)))<10^-15})", //
        "{True,True}");
    check("RowReduce({{1.0,2.0,3.0},{2.0,4.0,7.0},{3.0,6.0,10.0}})", //
        "{{1.0,2.0,0.0},\n" //
            + " {0.0,0.0,1.0},\n" //
            + " {0.0,0.0,0.0}}");
    check("RowReduce({{0.0,0.0,1.0*I},{0.0,2.0,1.0}})", //
        "{{0.0,1.0,0.0},\n" //
            + " {0.0,0.0,1.0}}");
  }

  @Test
  public void testMatrixFunctionsOfMixedDiagonal() {
    check("MatrixExp({{1.5,0,0},{0,1/3,0},{0,0,b}})", //
        "{{4.48169,0.0,0.0},{0.0,1.39561,0.0},{0.0,0.0,E^b}}");
    check("MatrixLog({{1.5,0},{0,b}})", //
        "{{0.405465,0.0},{0.0,Log(b)}}");
  }

  @Test
  public void testVectorAngleOfMachineVectors() {
    check("{VectorAngle({1.1,2.3,3.5},{1.1,2.3,3.5}),VectorAngle({1.1,2.3,3.5},-{1.1,2.3,3.5})}", //
        "{0.0,3.14159}");
    check("{VectorAngle({1.0*10^160,2.0*10^160},{1.0,2.0}),VectorAngle({1.0*10^(-170),0},{1.0,1.0})}", //
        "{0.0,0.785398}");
    check("VectorAngle({1.0,1.0*10^(-9)},{1.0,0})", //
        "1.*10^-9");
    check("VectorAngle({0.0,0.0},{1.0,1.0})", //
        "Indeterminate");
  }

  /** The rank at a point is a lower bound, which decides a symbolic matrix of full rank. */
  @Test
  public void testMatrixRankSymbolic() {
    check("MatrixRank({{p,q,1,x},{q,p,x,1},{1,x,p,q},{x,1,q,p+y}})", //
        "4");
    check("MatrixRank({{p,q,1},{2*p,2*q,2},{x,1,q}})", //
        "2");
    check("MatrixRank(Table(1/(x^i+y^j+i*p-j*q),{i,7},{j,8}))", //
        "7");
  }

  /** A repeated eigenvalue of a machine matrix has independent eigenvectors, if the matrix is diagonalizable. */
  @Test
  public void testEigenvectorsRepeatedMachineEigenvalue() {
    check("Min(SingularValueList(Eigenvectors(N({{25,0,-5,-5},{0,0,0,0},{-5,0,1,1},{-5,0,1,1}}/27))))>0.5", //
        "True");
    check("MatrixRank(Eigenvectors(N({{1/3,-1/3,1/3,0},{-1/3,1/3,-1/3,0},{1/3,-1/3,1/3,0},{0,0,0,0}})))", //
        "4");
    check("Chop(MatrixFunction(Cos,N({{1,1,0},{1,1,0},{0,0,2}}))-MatrixFunction(Cos,{{1,1,0},{1,1,0},{0,0,2}}))==ConstantArray(0,{3,3})", //
        "True");
  }

  /** <code>Norm(m,2)</code> is the largest singular value as <code>Norm(m)</code> is. */
  @Test
  public void testNormTwoComplexMatrix() {
    check("Norm({{1.0+I,2},{3*I,4}},2)", //
        "5.50825");
    check("Norm({{1.0+I,2},{3*I,4}},2)==Norm({{1.0+I,2},{3*I,4}})", //
        "True");
  }

  /** Eigenvalues which are close only compared with the norm of the matrix keep their own eigenvectors. */
  @Test
  public void testEigenvectorsLargeNorm() {
    check("With({m={{2.0*10^12,1,0},{0.25,3,1},{0.5,0,3.001}}},Max(Abs(Table(m.v-(v.m.v)*v,{v,Rest(Eigenvectors(m))})))<10^-3)", //
        "True");
  }

  /** At most the given number of eigenvalues and eigenvectors. */
  @Test
  public void testEigenvaluesUpTo() {
    check("Eigenvalues({{4,0,0},{0,-7,0},{0,0,2}},UpTo(2))", //
        "{-7,4}");
    check("Eigenvalues({{4,0,0},{0,-7,0},{0,0,2}},UpTo(9))", //
        "{-7,4,2}");
    check("Eigenvectors({{4,0,0},{0,-7,0},{0,0,2}},UpTo(1))", //
        "{{0,1,0}}");
    check("Eigensystem({{4,0,0},{0,-7,0},{0,0,2}},UpTo(2))", //
        "{{-7,4},{{0,1,0},{1,0,0}}}");
  }

  /**
   * Hermitian matrices of every size with machine numbers, and more digits than a machine number
   * has.
   */
  @Test
  public void testCholeskyComplexAndArbitraryPrecision() {
    check("CholeskyDecomposition({{4.0,2.0*I},{-2.0*I,5.0}})", //
        "{{2.0,I*1.0},\n {0,2.0}}");
    check("CholeskyDecomposition({{9.0+0.0*I}})", //
        "{{3.0}}");
    check("With({m={{4.0,1.0*I,0,1},{-1.0*I,5,2.0-I,0},{0,2.0+I,7,1},{1,0,1,6}}},With({u=CholeskyDecomposition(m)},Max(Abs(ConjugateTranspose(u).u-m))<10^-12))", //
        "True");
    check("With({m=N({{4,1,0,1},{1,5,2,0},{0,2,7,1},{1,0,1,6}},30)},With({u=CholeskyDecomposition(m)},{Precision(u)>=28,Max(Abs(Transpose(u).u-m))<10^-27}))", //
        "{True,True}");
    check("CholeskyDecomposition({{1.0,2.0*I},{2.0*I,1.0}})", //
        "CholeskyDecomposition({{1.0,I*2.0},{I*2.0,1.0}})");
  }

  @Test
  public void testMatrixRankCutOfDigits() {
    // singular values down to 10^(-precision) of the largest one count
    check("Table(MatrixRank({{SetPrecision(3,20),0},{0,3*10^(-k)}}),{k,17,23})", //
        "{2,2,2,2,1,1,1}");
    check("Table(Length(SingularValueList({{SetPrecision(3,20),0},{0,3*10^(-k)}})),{k,17,23})", //
        "{2,2,2,2,1,1,1}");
    check("Table(MatrixRank(N({{1,2,3},{4,5,6},{7,8,9}}/11,p)),{p,18,42,6})", //
        "{2,2,2,2,2}");
  }

  @Test
  public void testMatrixRankInvalidInput() {
    check("MatrixRank({{2.0,Indeterminate},{1.0,5.0}})", //
        "MatrixRank(\n" //
            + "{{2.0,Indeterminate},\n" //
            + " {1.0,5.0}})");
    check("MatrixRank({{2.0,1.0},{1.0,5.0}},Tolerance->-2)", //
        "MatrixRank(\n" //
            + "{{2.0,1.0},\n" //
            + " {1.0,5.0}},Tolerance->-2)");
    check("MatrixRank({{2.0,1.0},{1.0,5.0}},Tolerance->w)", //
        "MatrixRank(\n" //
            + "{{2.0,1.0},\n" //
            + " {1.0,5.0}},Tolerance->w)");
  }

  @Test
  public void testNullSpaceAgreesWithRank() {
    check("Module({m=N(HilbertMatrix(13)),v},v=NullSpace(m);{Length(v)+MatrixRank(m),Max(Abs(m.Transpose(v)))<10^-12})", //
        "{13,True}");
    check("NullSpace({{3.0,1.0},{1.0,2.0}},Tolerance->0.5)", //
        "{{-0.525731,0.850651}}");
    check("NullSpace({{3.0,1.0},{1.0,2.0}})", //
        "{}");
  }

  @Test
  public void testMatrixMinimalPolynomialOfDifferentSizes() {
    // the entries of the powers are up to 10^18 times larger than those of the identity matrix
    check("Exponent(MatrixMinimalPolynomial(N(DiagonalMatrix({90,210,330,440,520,650,780})),x),x)", //
        "7");
    check("MatrixMinimalPolynomial(10.0^7*{{2.0,1.0},{1.0,3.0}},x)", //
        "5.*10^14-5.*10^7*x+x^2");
  }

  @Test
  public void testNullSpaceOfPreciseMatrix() {
    check("With({m=N({{1,0},{0,10^-30}},20)},{MatrixRank(m),Length(NullSpace(m))})", //
        "{1,1}");
    check(
        "Module({m=N(HilbertMatrix(18),20),v},v=NullSpace(m);{Length(v)+MatrixRank(m),Max(Abs(m.Transpose(v)))<10^-15})", //
        "{18,True}");
  }

  @Test
  public void testNullSpaceOfComplexMatrix() {
    check("With({m={{2.0+I,0},{0,3.0*^-17}}},{MatrixRank(m),NullSpace(m)})", //
        "{1,{{0.0,1.0}}}");
    check(
        "Module({m=N(HilbertMatrix(13))*(1-2*I),v},v=NullSpace(m);{Length(v)+MatrixRank(m),Max(Abs(m.Transpose(v)))<10^-12})", //
        "{13,True}");
  }

  @Test
  public void testNullSpaceOfWideMatrix() {
    check(
        "Module({m=Table(1.0/(i+j-1),{i,12},{j,15}),v},v=NullSpace(m);{Length(v)+MatrixRank(m),Max(Abs(m.Transpose(v)))<10^-12})", //
        "{15,True}");
    check(
        "Module({m=Table(1.0/(i+j-1+I*i*j/5),{i,8},{j,13}),v},v=NullSpace(m);{Length(v)+MatrixRank(m),Max(Abs(m.Transpose(v)))<10^-12})", //
        "{13,True}");
  }
}
