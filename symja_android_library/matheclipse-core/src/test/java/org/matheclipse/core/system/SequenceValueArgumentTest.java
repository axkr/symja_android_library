package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * An argument which evaluates to <code>Sequence(...)</code> is spliced into the call, also for the
 * built-ins which evaluate their arguments themselves.
 */
public class SequenceValueArgumentTest extends ExprEvaluatorTestCase {

  @Test
  public void testValueOfAVariable() {
    check("qa = Sequence(7, 8); {Head(qa), FullForm(qa + 1)}", //
        "{8[Integer],16}");
    check("qb = Sequence({5, 6, 7}); Length(qb)", //
        "3");
    check("qc = Sequence(); {qd(qc), Length(qc)}", //
        "{qd(),Length()}");
    check("qe = Sequence({a, b, c}, d); {Append(qe), Prepend(qe), Riffle(qe)}", //
        "{{a,b,c,d},{d,a,b,c},{a,d,b,d,c}}");
  }

  @Test
  public void testValueOfAFunction() {
    check("qf(n_) := Sequence(n, n); Head(qf(4))", //
        "4[Integer]");
    check("qg() := Sequence({1, 2}, 9); {Append(qg()), Riffle(qg())}", //
        "{{1,2,9},{1,9,2}}");
    check("Riffle(Sequence({u, v}, w))", //
        "{u,w,v}");
  }

  @Test
  public void testComparisons() {
    check("{Less(Sequence @@ {3, 2}), Greater(Sequence @@ {3, 2}), "
        + "LessEqual(Sequence @@ {3, 2})}", //
        "{False,True,False}");
    check("{SameQ(Sequence @@ {3, 2}), UnsameQ(Sequence @@ {3, 3})}", //
        "{False,False}");
    check("qh = Sequence(2, 1); {Less(qh), SameQ(qh), UnsameQ(qh)}", //
        "{False,False,True}");
  }

  @Test
  public void testPredicatesAndStrings() {
    check("qi = Sequence({{1, 2}, {3, 4}}); {MatrixQ(qi), SquareMatrixQ(qi), ArrayQ(qi)}", //
        "{True,True,True}");
    check("qj = Sequence(\"mnm\", \"m\" -> \"k\"); StringReplace(qj)", //
        "knk");
    check("qk = Sequence({1, 2}, 2); {FreeQ(qk), MatchQ(qk)}", //
        "{False,False}");
    check("{FreeQ(qy)[{qz}], MatchQ(_Integer)[3]}", //
        "{True,True}");
  }

  @Test
  public void testEquationSides() {
    check("qr = Sequence(qx == qy, 3); {AddSides(qr), SubtractSides(qr)}", //
        "{3+qx==3+qy,-3+qx==-3+qy}");
    check("qs = Sequence(qf1, qx == qy); ApplySides(qs)", //
        "qf1(qx)==qf1(qy)");
    // a written equation is not evaluated, one held by a variable has its value already
    check("qt = qx == qy; {AddSides(qt, 3), AddSides(qz == qz, 3)}", //
        "{3+qx==3+qy,True}");
  }

  @Test
  public void testWrapper() {
    check("qu = Sequence({1, 2}, \"two\"); Labeled(qu)", //
        "Labeled({1,2},two)");
  }

  @Test
  public void testSetAttributesKeepsTheSymbolsAsWritten() {
    check("qv = Sequence(qw, Listable); SetAttributes(qv); Attributes(qw)", //
        "{}");
  }

  @Test
  public void testNumericValue() {
    check("ql = Sequence(Pi, 25); {Precision(N(ql)), N(ql) == N(Pi, 25)}", //
        "{25,True}");
    check("{N(Length({Pi, E})), N(Append({1}, Pi))}", //
        "{2.0,{1.0,3.14159}}");
  }

  @Test
  public void testNumericArgumentIsEvaluatedOnce() {
    check("qx1 = Sequence @@ {E, 22}; qx2 = 0; qx3() := (qx2++; qx1); "
        + "{Precision(N(qx3())), qx2}", //
        "{22,1}");
    check("qx4 = 0; {Precision(N((qx4++; Sequence @@ {Sqrt(2), 24}))), qx4}", //
        "{24,1}");
  }

  @Test
  public void testArgumentsAreEvaluatedOnce() {
    check("qm = 0; {Head(qm++; qm), qm}", //
        "{Integer,1}");
    check("qn = {}; {Length(AppendTo(qn, 1)), qn}", //
        "{1,{1}}");
    check("qo /: Length(qo(n_)) := n; qp := qo(6); Length(qp)", //
        "6");
    check("Length(Unevaluated(1 + 2 + 3))", //
        "3");
  }
}
