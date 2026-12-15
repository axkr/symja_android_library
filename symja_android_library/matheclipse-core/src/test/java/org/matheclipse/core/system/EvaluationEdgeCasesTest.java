package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Flow control in rewriting, assignments to lists and keys, and special function edges. */
public class EvaluationEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testReplaceRepeatedPassesThrow() {
    check("Catch(ReplaceRepeated(4, k_Integer:>Throw(k*3)))", //
        "12");
    check("Catch(ReplaceRepeated(g(2), g(k_):>Throw({k})))", //
        "{2}");
  }

  @Test
  public void testUnsetNotFound() {
    check("hz(5)=.", //
        "$Failed");
    check("hz(1)=1; {hz(1),hz(2)}=.", //
        "{Null,$Failed}");
  }

  @Test
  public void testIncrementLists() {
    check("p=3;q=5; {{p,q}++, {p,q}, --{p,q}, {p,q}}", //
        "{{3,5},{4,6},{3,5},{3,5}}");
  }

  @Test
  public void testProtectStringPattern() {
    check("zzqa=1; zzqb=2; {Protect(\"zzqnone*\"), Protect(\"zzq*\"), Attributes(zzqb), Unprotect(\"zzq*\")}", //
        "{{},{zzqa,zzqb},{Protected},{zzqa,zzqb}}");
    // a plain name is the symbol itself, also a new one
    check("{Protect(\"zzqfresh\"), Attributes(zzqfresh), Unprotect(\"zzqfresh\")}", //
        "{{zzqfresh},{Protected},{zzqfresh}}");
  }

  @Test
  public void testLargeExponentLiteral() {
    check("IntegerLength(3*^20001)", //
        "20002");
  }

  @Test
  public void testHarmonicNumberInfiniteOrder() {
    // the term 1/1^r is 1^(-r), indeterminate for an infinite r
    check("{HarmonicNumber(4, Infinity), HarmonicNumber(2, -Infinity), HarmonicNumber(0, Infinity)}", //
        "{Indeterminate,Indeterminate,0}");
  }

  @Test
  public void testHypergeometricUAtZero() {
    check("{HypergeometricU(1, 1, 0), HypergeometricU(3, 1, 0), HypergeometricU(1, 2, z)}", //
        "{ComplexInfinity,Infinity,1/z}");
    // -Log(z)/Gamma(a) with Gamma(-3/2) > 0 > Gamma(-1/2)
    check("{HypergeometricU(-1/2, 1, 0), HypergeometricU(-3/2, 1, 0), HypergeometricU(1, 1, 0.0)}", //
        "{-Infinity,Infinity,Infinity}");
    // a symbolic a may be a nonpositive integer, U(-n,b,0) is (-1)^n*Pochhammer(b,n)
    check("{HypergeometricU(a, 1, 0), HypergeometricU(-2, 1, 0), HypergeometricU(-3, b, 0)}", //
        "{HypergeometricU(a,1,0),2,-b*(1+b)*(2+b)}");
  }
}
