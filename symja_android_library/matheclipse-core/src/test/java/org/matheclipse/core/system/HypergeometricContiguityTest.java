package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.HypergeometricContiguity;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The contiguous matrices <code>A_1, A_2, A_3</code> of <code>Hypergeometric2F1</code> in
 * {@link HypergeometricContiguity} and the shift coefficients built from them. The rows of the
 * tables of closed form recurrences <code>f(w+1) == R(w)*f(w)</code> for
 * <code>f(w) = Hypergeometric2F1(p*w+a, q*w+b, r*w, x)</code> in K. Iwasaki, arXiv:1408.5658
 * (Tables 2 and 3) must give the coefficient <code>Q(w) == 0</code> and the tabulated
 * <code>R(w)</code>.
 */
public class HypergeometricContiguityTest extends ExprEvaluatorTestCase {

  private static IAST chop(IExpr expr, IExpr tolerance) {
    return F.binaryAST2(S.Chop, expr, tolerance);
  }

  private IExpr expr(String input) {
    return evaluator.eval(input);
  }

  private IAST shift(String alpha, String beta, String gamma, String z, int p, int q, int r) {
    return HypergeometricContiguity.shiftCoefficients(expr(alpha), expr(beta), expr(gamma),
        expr(z), p, q, r, EvalEngine.get());
  }

  /** <code>R*F(a) + Q*F(a+1) - F(a+p)</code> vanishes at 30 digits. */
  private void checkShift(String alpha, String beta, String gamma, String z, int p, int q,
      int r) {
    IAST rq = shift(alpha, beta, gamma, z, p, q, r);
    String a = "(" + alpha + ")";
    String b = "(" + beta + ")";
    String c = "(" + gamma + ")";
    check("Chop(N((" + rq.arg1() + ")*Hypergeometric2F1(" + a + "," + b + "," + c + "," + z
        + ")+(" + rq.arg2() + ")*Hypergeometric2F1(" + a + "+1," + b + "+1," + c + "+1," + z
        + ")-Hypergeometric2F1(" + a + "+" + p + "," + b + "+" + q + "," + c + "+" + r + "," + z
        + "),30),10^-25)", //
        "0");
  }

  /**
   * <code>Q == 0</code> and <code>R == table</code> for the shift <code>(p,q,r)</code> of
   * <code>Hypergeometric2F1(p*w+a, q*w+b, r*w, x)</code>.
   */
  private void checkClosedForm(int p, int q, int r, String a, String b, String x, String table) {
    IAST rq = shift(p + "*w+" + a, q + "*w+" + b, r + "*w", x, p, q, r);
    check(F.Together(rq.arg2()), //
        "0");
    check(F.Together(F.Subtract(rq.arg1(), expr(table))), //
        "0");
  }

  @Test
  public void testOneStepMatrices() {
    // F(a+e_i) == A_i(a) . F(a) with F(a) = {2F1(a,b;c;z), 2F1(a+1,b+1;c+1;z)}
    IExpr a = F.QQ(1, 3);
    IExpr b = F.QQ(2, 7);
    IExpr c = F.QQ(5, 4);
    IExpr z = F.QQ(2, 5);
    IExpr vector = F.List(F.Hypergeometric2F1(a, b, c, z),
        F.Hypergeometric2F1(F.Plus(a, F.C1), F.Plus(b, F.C1), F.Plus(c, F.C1), z));
    IExpr up1 = F.List(F.Hypergeometric2F1(F.Plus(a, F.C1), b, c, z),
        F.Hypergeometric2F1(F.Plus(a, F.C2), F.Plus(b, F.C1), F.Plus(c, F.C1), z));
    IExpr up2 = F.List(F.Hypergeometric2F1(a, F.Plus(b, F.C1), c, z),
        F.Hypergeometric2F1(F.Plus(a, F.C1), F.Plus(b, F.C2), F.Plus(c, F.C1), z));
    IExpr up3 = F.List(F.Hypergeometric2F1(a, b, F.Plus(c, F.C1), z),
        F.Hypergeometric2F1(F.Plus(a, F.C1), F.Plus(b, F.C1), F.Plus(c, F.C2), z));
    check(chop(F.N(F.Subtract(F.Dot(HypergeometricContiguity.matrixA1(a, b, c, z), vector), up1),
        F.ZZ(30)), F.num(1.0e-25)), //
        "{0,0}");
    check(chop(F.N(F.Subtract(F.Dot(HypergeometricContiguity.matrixA2(a, b, c, z), vector), up2),
        F.ZZ(30)), F.num(1.0e-25)), //
        "{0,0}");
    check(chop(F.N(F.Subtract(F.Dot(HypergeometricContiguity.matrixA3(a, b, c, z), vector), up3),
        F.ZZ(30)), F.num(1.0e-25)), //
        "{0,0}");
  }

  @Test
  public void testMatrixA1() {
    check(HypergeometricContiguity.matrixA1(expr("al"), expr("be"), expr("ga"), expr("z")), //
        "{{1,(be*z)/ga},{-ga/((1+al)*(-1+z)),(-1-al+ga-be*z)/((1+al)*(-1+z))}}");
  }

  @Test
  public void testCompatibility() {
    // A_i(a+e_j).A_j(a) == A_j(a+e_i).A_i(a): every lattice path gives the same product
    IExpr al = expr("al");
    IExpr be = expr("be");
    IExpr ga = expr("ga");
    IExpr z = expr("z");
    IExpr al1 = F.Plus(al, F.C1);
    IExpr be1 = F.Plus(be, F.C1);
    IExpr ga1 = F.Plus(ga, F.C1);
    check(F.Together(F.Subtract(
        F.Dot(HypergeometricContiguity.matrixA1(al, be1, ga, z),
            HypergeometricContiguity.matrixA2(al, be, ga, z)),
        F.Dot(HypergeometricContiguity.matrixA2(al1, be, ga, z),
            HypergeometricContiguity.matrixA1(al, be, ga, z)))), //
        "{{0,0},{0,0}}");
    check(F.Together(F.Subtract(
        F.Dot(HypergeometricContiguity.matrixA1(al, be, ga1, z),
            HypergeometricContiguity.matrixA3(al, be, ga, z)),
        F.Dot(HypergeometricContiguity.matrixA3(al1, be, ga, z),
            HypergeometricContiguity.matrixA1(al, be, ga, z)))), //
        "{{0,0},{0,0}}");
    check(F.Together(F.Subtract(
        F.Dot(HypergeometricContiguity.matrixA2(al, be, ga1, z),
            HypergeometricContiguity.matrixA3(al, be, ga, z)),
        F.Dot(HypergeometricContiguity.matrixA3(al, be1, ga, z),
            HypergeometricContiguity.matrixA2(al, be, ga, z)))), //
        "{{0,0},{0,0}}");
  }

  @Test
  public void testDeterminant() {
    // det A(a;(p,q;r)) ==
    // z^(-r)*(z-1)^(r-p-q)*(c)_r*(c+1)_r/((a+1)_p*(b+1)_q*(c-a)_(r-p)*(c-b)_(r-q))
    IAST matrix = HypergeometricContiguity.contiguityMatrix(F.QQ(1, 3), F.QQ(2, 7), F.QQ(5, 4),
        expr("z"), 1, 2, 3, EvalEngine.get());
    check(F.Together(F.Subtract(F.Det(matrix), expr(
        "z^(-3)*Pochhammer(5/4,3)*Pochhammer(9/4,3)/(Pochhammer(4/3,1)*Pochhammer(9/7,2)"
            + "*Pochhammer(5/4-1/3,2)*Pochhammer(5/4-2/7,1))"))), //
        "0");
    // symbolic parameters, one step of each kind
    matrix = HypergeometricContiguity.contiguityMatrix(expr("al"), expr("be"), expr("ga"),
        expr("z"), 1, 1, 1, EvalEngine.get());
    check(F.Together(F.Subtract(F.Det(matrix),
        expr("z^(-1)*(z-1)^(-1)*ga*(ga+1)/((al+1)*(be+1))"))), //
        "0");
  }

  @Test
  public void testShiftsNumerically() {
    checkShift("1/3", "2/7", "5/4", "2/5", 2, 1, 3);
    checkShift("1/3", "2/7", "5/4", "2/5", -2, 1, -3);
    checkShift("1/3", "2/7", "5/4", "2/5", 0, 0, -2);
    checkShift("1/3+I", "-3/7", "9/4", "-3/5", 3, -2, 1);
  }

  @Test
  public void testUndefined() {
    // z == 1, z == 0, gamma == alpha on the path and too many steps
    assertFalse(shift("1/3", "2/7", "5/4", "1", 1, 1, 1).isPresent());
    assertFalse(shift("1/3", "2/7", "5/4", "0", 1, 1, 1).isPresent());
    assertFalse(shift("a", "b", "a", "z", 0, 0, 1).isPresent());
    assertFalse(shift("a", "b", "c", "z", 30, 30, 30).isPresent());
  }

  @Test
  public void testTable2RationalArguments() {
    checkClosedForm(1, 1, 4, "0", "1/4", "8/9", //
        "4/3*(w+2/4)*(w+3/4)/((w+2/3)*(w+7/12))");
    checkClosedForm(1, 1, 4, "1/2", "1/4", "8/9", //
        "4/3*w*(w+3/4)/((w+7/12)*(w+1/6))");
    checkClosedForm(1, 1, 4, "0", "1/2", "8/9", //
        "4/3*(w+1/4)*(w+3/4)/((w+1/3)*(w+2/3))");
    checkClosedForm(1, 1, 6, "0", "1/2", "4/5", //
        "3^6/5^4*(w+1/6)*(w+2/6)*(w+4/6)*(w+5/6)/((w+1/5)*(w+4/5)*(w+3/10)*(w+7/10))");
    checkClosedForm(1, 1, 6, "2/3", "1/6", "4/5", //
        "3^6/5^4*w*(w+2/6)*(w+3/6)*(w+5/6)/((w+17/30)*(w+23/30)*(w+1/15)*(w+4/15))");
  }

  @Test
  public void testTable3Duplication() {
    // r = 3, p = q = 1/2, x = 4/5: f(2w) = 2F1(w+a, w+b; 6w; 4/5) satisfies
    // f(2w+2) == R(2w)*R(2w+1)*f(2w) with the tabulated R
    checkClosedForm(1, 1, 6, "0", "1/2", "4/5", //
        "(27/25*(v+1/3)*(v+2/3)/((v+2/5)*(v+3/5)) /. v->2*w)"
            + "*(27/25*(v+1/3)*(v+2/3)/((v+2/5)*(v+3/5)) /. v->2*w+1)");
    checkClosedForm(1, 1, 6, "2/3", "1/6", "4/5", //
        "(27/25*v*(v+2/3)/((v+2/15)*(v+8/15)) /. v->2*w)"
            + "*(27/25*v*(v+2/3)/((v+2/15)*(v+8/15)) /. v->2*w+1)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testTable2AlgebraicArguments() {
    String[][] rows = {
        {"2", "2", "6", "0", "1/3", "3/4*(3-Sqrt(3))",
            "3*Sqrt(3)/2*(w+2/6)*(w+5/6)/((w+3/4)*(w+5/12))"},
        {"3", "1", "6", "0", "1/6", "4*(Sqrt(5)-2)",
            "27/125*(5+2*Sqrt(5))*(w+3/6)*(w+5/6)/((w+17/30)*(w+23/30))"},
        {"3", "1", "6", "0", "1/2", "4*(Sqrt(5)-2)",
            "27/125*(5+2*Sqrt(5))*(w+1/6)*(w+5/6)/((w+3/10)*(w+7/10))"},
        {"4", "2", "8", "0", "1/4", "4*(3*Sqrt(2)-4)",
            "4/27*(17+12*Sqrt(2))*(w+3/8)*(w+7/8)/((w+11/24)*(w+19/24))"}};
    for (String[] row : rows) {
      int p = Integer.parseInt(row[0]);
      int q = Integer.parseInt(row[1]);
      int r = Integer.parseInt(row[2]);
      // the coefficients have radicals: compare them for exact values of w
      for (String w : new String[] {"7/10", "13/4"}) {
        String pw = "(" + p + "*" + w + "+" + row[3] + ")";
        String qw = "(" + q + "*" + w + "+" + row[4] + ")";
        IAST rq = shift(pw, qw, r + "*" + w, row[5], p, q, r);
        check(F.Together(rq.arg2()), //
            "0");
        check(F.Together(F.Subtract(rq.arg1(), expr("(" + row[6] + ") /. w->" + w))), //
            "0");
      }
    }
  }

  @Test
  public void testNotFromContiguousRelations() {
    // Hypergeometric2F1(3w-5/6, 3w-1/3, 3w, 1/9): the shift w -> w+1 keeps a nonzero Q(w)
    IAST rq = shift("3*w-5/6", "3*w-1/3", "3*w", "1/9", 3, 3, 3);
    check(F.Factor(rq.arg2()), //
        "2187/64*((1+3*w)*(2+3*w)*(25+2088*w+6156*w^2))/((2+9*w)*(5+9*w)*(1+18*w)*(7+18*w))");
  }
}
