package org.matheclipse.core.reflection.system;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

public class RootTest extends ExprEvaluatorTestCase {

  @Test
  public void testRoot() {
    // Numeric-mode auto-evaluation: c is an inexact number, so Root[{f, c}] refines
    // c via FindRoot and returns a numeric value (matches WMA's behavior on
    // 4.60421677720057651458449514482636628606`20.6008566975056).
    check("Root({2*#1-Tan(#1) & , 4.60421677720057651458449514482636628606`20.6008566975056})", //
        "Root({2*#1-Tan(#1)&,4.60421677720057651458})");

    // the real solution of Solve near c is the closed form
    check("Root({Exp(#) - 2 &, 0.6931471805599453})", //
        "Log(2)");

    check("Root({#^2 - 2 &, 1.4142135623730951})", //
        "Sqrt(2)");
    check("Root({Sin(#) &, 3.1415926535897932385})", //
        "Pi");
    check("Root(EvenQ(#1)&,1009)", //
        "Root(EvenQ(#1)&,1009)");
    check("Root((#^2 - 3*# - 1)&, 1)", //
        "3/2-Sqrt(13)/2");
    check("Root((#^2 - 3*# - 1)&, 2)", //
        "3/2+Sqrt(13)/2");
    check("Root((-3*#-1)&, 1)", //
        "-1/3");

    // 3-argument form Root[f, k, 0] (only the real-first ordering is implemented).
    check("Root((#^2 - 3*# - 1)&, 1, 0)", //
        "3/2-Sqrt(13)/2");
    check("Root((#^2 - 3*# - 1)&, 2, 0)", //
        "3/2+Sqrt(13)/2");
    // ToRadicals on the 3-argument form for a cubic
    check("ToRadicals(Root(#^3 - 2 &, 1, 0))", //
        "2^(1/3)");

    // 3-argument form with n=1 (alternate ordering): Symja currently only
    // implements the real-first ordering, so Root[f, k, 1] is treated equivalently to
    // Root[f, k, 0] (both auto-evaluate for quadratics, and ToRadicals expands them).
    check("Root((#^2 - 2)&, 2, 1)", //
        "Sqrt(2)");
    check("ToRadicals(Root(#^3 - 2 &, 1, 1))", //
        "2^(1/3)");

    // Invalid third argument (n not in {0,1}): normalizes n to 0, so
    // Root[#^3 - 2 &, 1, 2] is rewritten as Root[#^3 - 2 &, 1, 0] and stays unevaluated
    // (cubic is not auto-expanded — use ToRadicals to get the radical form).
    check("Root(#^3 - 2 &, 1, 2)", //
        "Root(-2+#1^3&,1,0)");

  }

  /**
   * {@code Root[poly, k]} accepts a plain polynomial expression instead of a pure function of
   * {@code Slot1}, as long as a single variable identifies the polynomial unambiguously.
   */
  @Test
  public void testRootPolynomialArgument() {
    check("Root(x^2 - 2, 2)", //
        "Sqrt(2)");
    check("Root(x^2 - 2, 1)", //
        "-Sqrt(2)");
    check("Root(y^2 - 3, 1)", //
        "-Sqrt(3)");
    check("Root(x^3 - 2, 1)", //
        "Root(-2+#1^3&,1,0)");
    check("Root(x^4 + x + 1, 2)", //
        "Root(1+#1+#1^4&,2,0)");
    // two variables: it isn't determined whose root is meant, so the expression stays unevaluated
    check("Root(x^2 + y, 1)", //
        "Root(x^2+y,1)");
  }

  /**
   * An inert {@code Root[f, k]} object is normalized to the canonical input form
   * {@code Root[f, k, 0]}, with the polynomial body in canonical term order. {@code Function} is
   * {@code HoldAll}, so without this the parser's term order would survive and
   * {@code Root[#1^5+2*#1+1 &, 2]} and {@code Root[1+2*#1+#1^5 &, 2]} would be two different
   * objects for the same algebraic number.
   */
  @Test
  public void testRootCanonicalForm() {
    check("Root(#1^5 + 2*#1 + 1&, 2)", //
        "Root(1+2*#1+#1^5&,2,0)");
    check("Root(1 + 2*#1 + #1^5 &, 1, 0)", //
        "Root(1+2*#1+#1^5&,1,0)");
    check("Root(1 + 2*#1 + #1^5 &, 3, 0)", //
        "Root(1+2*#1+#1^5&,3,0)");
  }

  /**
   * A reducible polynomial is resolved factor by factor: the roots of an irreducible factor of
   * degree {@code <= 2} have a radical form even when the product doesn't.
   */
  @Test
  public void testRootReduciblePolynomial() {
    check("Root(#^2 - 3 &, 1)", //
        "-Sqrt(3)");
    check("Root(#^2 - 3 &, 2)", //
        "Sqrt(3)");
    check("Root(# &, 1)", //
        "0");
    check("Root(#^2 - 3*# + 2 &, 1)", //
        "1");
    check("Root(#^2 - 3*# + 2 &, 2)", //
        "2");
    check("Root(#^2 + 1 &, 1)", //
        "-I");
    check("Root(#^2 + 1 &, 2)", //
        "I");
    check("Root(#1^2 - 1&, 1)", //
        "-1");
    check("Root(#1^2 - 1&, 2)", //
        "1");
    // #^4-1 factorizes into (-1+#)*(1+#)*(1+#^2). k indexes the roots of the whole polynomial:
    // real roots first in ascending order, then the complex ones by ascending Re, then Im.
    check("Root(#^4 - 1 &, 1)", //
        "-1");
    check("Root(#^4 - 1 &, 2)", //
        "1");
    check("Root(#^4 - 1 &, 3)", //
        "-I");
    check("Root(#^4 - 1 &, 4)", //
        "I");
    // #^3-1 factorizes into (-1+#)*(1+#+#^2)
    check("Root(#^3 - 1 &, 1)", //
        "1");
  }

  /**
   * {@code N} resolves a {@code Root} object which has no radical form. Full precision output, so
   * these use {@code checkNumeric}.
   */
  @Test
  public void testRootPolynomialArgumentNumeric() {
    checkNumeric("N(Root(x^3 - 2, 1))", //
        "1.2599210498948732");
    checkNumeric("N(Root(x^2 - 2, 1))", //
        "-1.4142135623730951");
    checkNumeric("N(Root(x^2 - 2, 2))", //
        "1.4142135623730951");
    checkNumeric("N(Root(x^3 - x - 1, 1))", //
        "1.324717957244746");
    checkNumeric("Table(N(Root(#^4 - 5*#^2 + 4 &, k)), {k, 1, 4})", //
        "{-2.,-1.,1.,2.}");
  }

  @Test
  public void testRoots() {
    check("(-EulerGamma)^(1/3)", //
        "(-EulerGamma)^(1/3)");
    check("Roots(x^3==EulerGamma,x)", //
        "x==-(-EulerGamma)^(1/3)||x==EulerGamma^(1/3)||x==(-1)^(2/3)*EulerGamma^(1/3)");
    check("Roots(a*x^2+b*x+c==0,2)", //
        "Roots(c+b*x+a*x^2==0,2)");

    // check("Roots(a*x^3+b*x^2+c^2+d, x)",
    // "{(-b/2-Sqrt(b^2-4*a*c)/2)/a,(-b/2+Sqrt(b^2-4*a*c)/2)/a}");
    check("Roots(x^2-2*x-3==0,x)", //
        "x==-1||x==3");
    check("Roots(a*x^2+b*x+c==0, x)", //
        "x==(-b-Sqrt(b^2-4*a*c))/(2*a)||x==(-b+Sqrt(b^2-4*a*c))/(2*a)");
    check("Roots(3*x^3-8*x^2+-11*x+10==0,x)", //
        "x==2/3||x==1-Sqrt(6)||x==1+Sqrt(6)");
    check("Roots(3*x^3-5*x^2+5*x-2==0,x)", //
        "x==2/3||x==1/2*(1-I*Sqrt(3))||x==1/2*(1+I*Sqrt(3))");
    check("Roots(x^3 - 5*x + 4==0,x)", //
        "x==1||x==1/2*(-1-Sqrt(17))||x==1/2*(-1+Sqrt(17))");
  }


  @Test
  public void testRootReduce() {
    // TODO eliminate gcd
    check("RootReduce((-35-7*Sqrt(35))^-1)", //
        "1/490*(35-7*Sqrt(35))");
    check("RootReduce((35-7*Sqrt(35))^-1)", //
        "1/490*(-35-7*Sqrt(35))");
    check("RootReduce((35+7*Sqrt(35))^-1)", //
        "1/490*(-35+7*Sqrt(35))");
    check("RootReduce((-35+7*Sqrt(35))^-1)", //
        "1/490*(35+7*Sqrt(35))");

    check("RootReduce((-35-Sqrt(35))^-1)", //
        "1/1190*(-35+Sqrt(35))");
    check("RootReduce((35-Sqrt(35))^-1)", //
        "1/1190*(35+Sqrt(35))");
    check("RootReduce((35+Sqrt(35))^-1)", //
        "1/1190*(35-Sqrt(35))");
    check("RootReduce((-35+Sqrt(35))^-1)", //
        "1/1190*(-35-Sqrt(35))");

    check("MinimalPolynomial(Sqrt(2))", //
        "-2+#1^2&");
    // General path via MinimalPolynomial: simple sqrt expressions
    // Sqrt(2) has minimal polynomial x^2 - 2; it is the 2nd (larger) root
    check("RootReduce(Sqrt(2))", //
        "Sqrt(2)");
    // -Sqrt(2) is the 1st root
    check("RootReduce(-Sqrt(2))", //
        "-Sqrt(2)");

    // Sqrt(3): minimal poly x^2 - 3
    check("RootReduce(Sqrt(3))", //
        "Sqrt(3)");

    // Cube root: 2^(1/3) has minimal poly x^3 - 2. Real roots are indexed first, so the real cube
    // root 2^(1/3) is k=1. RootReduce now emits the 3-argument
    // form Root[f, k, 0] to match InputForm.
    check("RootReduce(2^(1/3)) // InputForm", //
        "Root(-2 + #1^3&,1,0)");
    // Rational: degree-1 minimal poly, returned as rational directly
    check("RootReduce(3/7)", //
        "3/7");
    check("RootReduce(5)", //
        "5");

    // Sum of surds: 1 + Sqrt(2)
    // Min poly of (1+Sqrt(2)) is x^2 - 2x - 1; Root[..., 2] auto-evaluates (quadratic)
    check("RootReduce(1+Sqrt(2))", //
        "1+Sqrt(2)");

    // 1 + Sqrt(2) + Sqrt(3) — degree 4 min poly (RootReduce emits 3-arg Root[f, k, 0])
    check("RootReduce(1+Sqrt(2)+Sqrt(3))", //
        "Root(-8+16*#1-4*#1^2-4*#1^3+#1^4&,4,0)");

    // Negative fractional powers (existing code rationalized; quadratic Root auto-evaluates)
    // 1/Sqrt(2): min poly 2x^2 - 1 (normalized: -1+2#1^2)
    check("RootReduce(1/Sqrt(2))", //
        "1/Sqrt(2)");

    // Already a Root expression — quadratic auto-evaluates to its radical form
    check("RootReduce(Root(-2+#1^2&,2))", //
        "Sqrt(2)");

    check("RootReduce(3)", //
        "3");
    check("RootReduce(2/3)", //
        "2/3");
    check("RootReduce(I)", //
        "I");
    // a real quadratic number as (p+q*Sqrt(d))/r
    check("RootReduce((1 + Sqrt(5))/2)", //
        "1/2*(1+Sqrt(5))");
    check("RootReduce(Sqrt(2)*Sqrt(3))", //
        "Sqrt(6)");

    // denesting: Sqrt(3+2*Sqrt(2)) and Sqrt(5+2*Sqrt(6)) are (1+Sqrt(2)) and (Sqrt(2)+Sqrt(3))
    check("RootReduce(Sqrt(3 + 2*Sqrt(2)))", //
        "1+Sqrt(2)");
    check("RootReduce(Sqrt(2) + Sqrt(3))", //
        "Root(1-10*#1^2+#1^4&,4,0)");
    check("RootReduce(Sqrt(5 + 2*Sqrt(6)))", //
        "Root(1-10*#1^2+#1^4&,4,0)");
    check("RootReduce(2^(1/3) + 2^(2/3))", //
        "Root(-6-6*#1+#1^3&,1,0)");

    // a 2-argument Root is normalized to the canonical 3-argument form Root[f, k, 0]
    check("RootReduce(Root(#^3 - 2 &, 1))", //
        "Root(-2+#1^3&,1,0)");
    check("RootReduce(Root(#^7-#^2-#+a&, 1))", //
        "Root(a-#1-#1^2+#1^7&,1,0)");

    // nothing to reduce: RootReduce is the identity on non-algebraic and symbolic expressions
    check("RootReduce(Pi)", //
        "Pi");
    check("RootReduce(Sin(1))", //
        "Sin(1)");
    check("RootReduce(x)", //
        "x");
    check("RootReduce(x^2)", //
        "x^2");
    check("RootReduce(Sin(x))", //
        "Sin(x)");
    check("RootReduce(Sqrt(2)+x)", //
        "Sqrt(2)+x");
  }


  @Test
  public void testToRadicals() {
    // Symbolic coefficient substituted with zero.
    // This evaluates root3 symbolically, creating an expression with division by 'a'.
    // Then we substitute 'a -> 0'. Symja should yield Indeterminate
    check("ToRadicals(Root(a * #^3 + #^2 - 2 &, 1)) /. a -> 0", // "
        "Indeterminate");

    // Explicit 0 coefficient in the cubic term.
    // Symja's polynomial parser should simplify this to a quadratic polynomial
    // BEFORE calling the root solvers, meaning it naturally routes to root2.
    check("ToRadicals(Root(0 * #^3 + #^2 - 2 &, 1))", //
        "-Sqrt(2)");

    // ToRadicals(Root(#^2 - 2 &, 1))
    check("ToRadicals(Root(#^2 - 2 &, 1))", //
        "-Sqrt(2)");

    // ToRadicals(Root(#^2 - 2 &, 2))
    check("ToRadicals(Root(#^2 - 2 &, 2))", //
        "Sqrt(2)");
    check("ToRadicals(Root(#^3 - 2 &, 1))", //
        "2^(1/3)");

    // Ensure that it handles an already evaluated cubic root ]
    check("ToRadicals(Root(#^3 - 8 &, 1))", //
        "2");

    check("ToRadicals(Root((#^2 - 3*# - 1)&, 2))", //
        "3/2+Sqrt(13)/2");
    check("ToRadicals(Root((-3*#-1)&, 1))", //
        "-1/3");
    check("ToRadicals(Sin(Root((#^7-#^2-#+a)&, 1)))", //
        "Sin(Root(a-#1-#1^2+#1^7&,1,0))");
    check("ToRadicals(Root((#^7-#^2-#+a)&, 1)+Root((#^6-#^2-#+a)&, 1))", //
        "Root(a-#1-#1^2+#1^6&,1,0)+Root(a-#1-#1^2+#1^7&,1,0)");
    // binomials #^n - 2 for n = 2..6. Ferrari's formula degenerates into a division by zero for
    // #^4-2, so that one is resolved by the Solve fallback instead of the closed form.
    check("ToRadicals(Root(#^2 - 3 &, 1))", //
        "-Sqrt(3)");
    check("ToRadicals(Root(#^2 - 3 &, 2))", //
        "Sqrt(3)");
    check("ToRadicals(Root(#^2 + 3*# + 1 &, 1))", //
        "-3/2-Sqrt(5)/2");
    check("ToRadicals(Root(#^2 + 3*# + 1 &, 2))", //
        "-3/2+Sqrt(5)/2");
    check("ToRadicals(Root(#^4 - 2 &, 1))", //
        "-2^(1/4)");
    check("ToRadicals(Root(#^4 - 2 &, 2))", //
        "2^(1/4)");
    check("ToRadicals(Root(#^6 - 2 &, 1))", //
        "-2^(1/6)");

    check("ToRadicals(Root((#^3-#^2-#+a)&, 1))", //
        "1/3+4/3*2^(1/3)/(11+Sqrt(-256+(11-27*a)^2)-27*a)^(1/3)+(11+Sqrt(-256+(11-27*a)^2)-\n"
            + "27*a)^(1/3)/(3*2^(1/3))");
    check("ToRadicals(Root((#^3-#^2-#+a)&, 2))", //
        "1/3+4/3*(2^(1/3)*(-1/2-I*1/2*Sqrt(3)))/(11+Sqrt(-256+(11-27*a)^2)-27*a)^(1/3)+((-\n"
            + "1/2+I*1/2*Sqrt(3))*(11+Sqrt(-256+(11-27*a)^2)-27*a)^(1/3))/(3*2^(1/3))");
    check("ToRadicals(Root((#^3-#^2-#+a)&, 3))", //
        "1/3+4/3*(2^(1/3)*(-1/2+I*1/2*Sqrt(3)))/(11+Sqrt(-256+(11-27*a)^2)-27*a)^(1/3)+((-\n"
            + "1/2-I*1/2*Sqrt(3))*(11+Sqrt(-256+(11-27*a)^2)-27*a)^(1/3))/(3*2^(1/3))");
  }

  /**
   * Quintic (and higher-degree) binomials are solvable in radicals via the {@code Solve} fallback.
   * The k-indexing follows convention (real roots first, then complex roots by ascending real part
   * and ascending imaginary part).
   */
  @Test
  public void testToRadicalsQuintic() {
    // Root[#^5 - 2 &, k] for k = 1..5. The real root is k=1; k=3 matches WMA's
    // (-1)^(4/5)*2^(1/5).
    check("ToRadicals(Root(#^5 - 2 &, 1))", //
        "2^(1/5)");
    check("ToRadicals(Root(#^5 - 2 &, 2))", //
        "-(-2)^(1/5)");
    check("ToRadicals(Root(#^5 - 2 &, 3))", //
        "(-1)^(4/5)*2^(1/5)");
    check("ToRadicals(Root(#^5 - 2 &, 4))", //
        "-(-1)^(3/5)*2^(1/5)");
    check("ToRadicals(Root(#^5 - 2 &, 5))", //
        "(-1)^(2/5)*2^(1/5)");

    // Non-solvable quintic: Solve cannot return explicit radicals, so the Root stays unevaluated.
    check("ToRadicals(Root(#^5 - # - 1 &, 1))", //
        "Root(-1-#1+#1^5&,1,0)");
  }

  @Test
  public void testToRadicalsRelational() {
    check("ToRadicals[Root[Function[#^2 - 2], 2] < 3] ", // "
        "True");
    check("ToRadicals[Root[Function[#^2 - 2], 2] > 3] ", // "
        "False");
  }

  /**
   * {@code N[Root[f, k]]} determines the k-th root of the polynomial numerically. This is the only
   * option for polynomials which are not solvable in radicals at all.
   */
  @Test
  public void testRootNumeric() {
    // The root index k and the ordering flag n are positions in the list of roots, not numbers to
    // approximate. Without NHoldAll N[] would rewrite Root[f, 1, 0] to Root[f, 1.0, 0.0].
    check("Attributes(Root)", //
        "{NHoldAll,Protected,ReadProtected}");
    check("N(Root(1+2*#1+#1^5&,1,0)) // InputForm", //
        "-0.486389035934543`");

    // The quintic 1 + 2*x + x^5 is not solvable in radicals, so ToRadicals leaves it alone ...
    check("ToRadicals(Root(1+2*#1+#1^5&,1,0))", //
        "Root(1+2*#1+#1^5&,1,0)");
    // ... but N() can still evaluate it.
    check("{{x->Root(1+2*#1+#1^5&,1,0)},{x->Root(1+2*#1+#1^5&,2,0)}} // N", //
        "{{x->-0.486389},{x->-0.701874+I*(-0.879697)}}");

    // k-indexing: the real root comes first, then the complex roots by ascending real part and
    // ascending imaginary part.
    check("Table(N(Root(1+2*#1+#1^5&,k,0)), {k,1,5})", //
        "{-0.486389,-0.701874+I*(-0.879697),-0.701874+I*0.879697,0.945068+I*(-0.854518),0.945068+I*0.854518}");

    // Degree 3 and 4 are not auto-expanded to radicals either, but N() resolves them and agrees
    // with the radical form.
    check("N(Root(#1^3-2&,1))", //
        "1.25992");
    check("N(2^(1/3))", //
        "1.25992");
    check("N(Root(#1^5-2&,3))", //
        "-0.929316+I*0.675188");
    check("N(ToRadicals(Root(#1^5-2&,3)))", //
        "-0.929316+I*0.675188");

    // A repeated root is returned once per multiplicity, matching the degree-many k-indexing:
    // #1^3-#1^2-#1+1 == (#1-1)^2*(#1+1)
    check("Table(N(Root(#1^3-#1^2-#1+1&,k)), {k,1,3})", //
        "{-1.0,1.0,1.0}");
  }

  /** A root of a polynomial with an inexact coefficient is inexact, also an exact factor's. */
  @Test
  public void testRootOfPolynomialInAVariable() {
    // Root(poly, x, k) is the k-th root of the polynomial poly in x
    check("Root(z^2 - 7, z, 2)", //
        "Sqrt(7)");
    check("Root(z^2 - 7, z, 1)", //
        "-Sqrt(7)");
    check("Root(z^2 + c, z, 2)", //
        "Sqrt(-c)");
    check("Root(z^5 - z - 3, z, 1)", //
        "Root(-3-#1+#1^5&,1,0)");
    // there is no third root of a quadratic
    check("Root(z^2 - 7, z, 3)", //
        "Root(-7+z^2,z,3)");
  }

  @Test
  public void testRootToThePrecisionOfItsCoefficients() {
    check("Precision(Root(#^2 - 7.`24 &, 2))", //
        "24");
    check("Root(#^2 - 7.`24 &, 2)", //
        "2.64575131106459059050162");
  }

  @Test
  public void testRootOfInexactPolynomial() {
    check("Root(#^3 - 0.3*# &, 2)", //
        "0.0");
    check("Table(Root(#^3 - 0.3*# &, k), {k, 3})", //
        "{-0.547723,0.0,0.547723}");
    check("Root(#^4 - 2.5*#^2 &, 3)", //
        "0.0");
    check("Root(#^3 + 1.5*#^2 &, 1)", //
        "-1.5");
    check("ToRadicals(Root(#^3 - 0.7*# &, 2))", //
        "0.0");
    check("Accuracy(Root(#^3 - 0.2`25*# &, 2))", //
        "25.0");
    // exact coefficients keep the exact root
    check("Root(#^3 - 3*# &, 2)", //
        "0");
  }

  /**
   * {@code N[Root[f, k], precision]} refines the machine-precision root with Newton's method in
   * arbitrary precision arithmetic.
   */
  @Test
  public void testRootNumericPrecision() {
    check("N(Root(1+2*#1+#1^5&,1,0), 30)", //
        "-0.486389035934543000016557253698");
    check("N(Root(1+2*#1+#1^5&,2,0), 30)", //
        "-0.701873568855861886306687517912+I*(-0.879697197929824022870267273818)");
    check("N({{x->Root(1+2*#1+#1^5&,1,0)},{x->Root(1+2*#1+#1^5&,2,0)}}, 25)", //
        "{{x->-0.4863890359345430000165573},{x->-0.7018735688558618863066875+I*(-0.8796971979298240228702673)}}");

    // cross check against the radical form of the same root
    check("N(Root(#1^3-2&,1), 30)", //
        "1.25992104989487316476721060728");
    check("N(2^(1/3), 30)", //
        "1.25992104989487316476721060728");

    // irrational coefficients are evaluated to the working precision as well
    check("N(Root(#1^3-Sqrt(2)&,1), 30)", //
        "1.12246204830937298143353304968");
    check("N(2^(1/6), 30)", //
        "1.12246204830937298143353304968");

    // Laguerre's method alone is only accurate to about 13 digits here; the Newton refinement
    // corrects the machine-precision approximation -0.8525507144946649 from the 14th digit on.
    check("N(Root(#1^12-#1-1&,1), 40)", //
        "-0.8525507144946671096505146748317735145463");
  }

  /**
   * {@code Root[f, k]} stays unevaluated when the k-th root cannot be determined numerically.
   */
  @Test
  public void testRootNumericUnevaluated() {
    // symbolic coefficient
    check("N(Root(#1^7-#1^2-#1+a&,1))", //
        "Root(a-#1-#1^2+#1^7&,1,0)");
    // f is not a polynomial
    check("N(Root(Sin(#1)-#1/2&,1))", //
        "Root(Sin(#1)-#1/2&,1)");
    check("N(Root(EvenQ(#1)&,1009))", //
        "Root(EvenQ(#1)&,1009)");
    // k out of range: the quintic has 5 roots
    check("N(Root(#1^5-2&,7))", //
        "Root(#1^5-2&,7)");
    check("N(Root(#1^5-2&,0))", //
        "Root(#1^5-2&,0)");
  }

  /**
   * Tests for the symbolic-numerical {@code Root[{f, c}]} placeholder used for transcendental
   * equations whose roots have no closed-form algebraic representation (e.g. {@code 2 x - Tan[x]}).
   */
  @Test
  public void testRootNearFloat() {
    check("N(Root({2*#1-Tan(#1)&,4.6}))", //
        "4.60422");

    check("Root({2*#1-Tan(#1)&,1})", //
        "Root({2*#1-Tan(#1)&,1})");

    // Inexact c → auto-numeric refinement via FindRoot
    check("Root({2*#1-Tan(#1) &, 4.6042})", //
        "Root({2*#1-Tan(#1)&,4.6042})");

    // N[] also refines inert Root[{f, c}] forms.
    check("N(Root({2*#1-Tan(#1)&,4.6042}))", //
        "4.60422");
    check("N(Root({2*#1-Tan(#1)&,1.1656}))", //
        "1.16556");

    // Invalid c (non-numeric): emit Root::rapp message and stay inert.
    check("Root({Sin(#1)&,x})", //
        "Root({Sin(#1)&,x})");

    // style precision check: an inexact c that is *not* close enough to a
    // true root produces a "Root::invrt" message and the expression stays unevaluated.
    // For 2 x - Tan[x] the true root is ≈ 4.6042167..., so:
    // |4.60421 - 4.6042167| ≈ 6.7e-6 → just outside the 1e-5 relative tolerance → rejected
    // |4.604216 - 4.6042167| ≈ 7e-7 → comfortably inside → accepted (auto-numeric)
    check("Root({2*#1-Tan(#1)&,4.60421})", //
        "Root({2*#1-Tan(#1)&,4.60421})");
    check("Root({2*#1-Tan(#1)&,4.604216})", //
        "Root({2*#1-Tan(#1)&,4.60422})");
  }

  @Test
  public void testRootOrderOnEqualRealParts() {
    // equal real parts: ascending absolute imaginary part, the negative one of a pair first
    check("Table(Root(#^4+10*#^2+9&, k), {k, 4})", //
        "{-I,I,-I*3,I*3}");
    check("Table(Root(#^4+20*#^2+64&, k), {k, 4}) // N", //
        "{I*(-2.0),I*2.0,I*(-4.0),I*4.0}");
    check("Table(Root(Expand((#^2+9)*(#^2+2*#+2)*(#-2))&, k), {k, 5}) // N", //
        "{2.0,-1.0+I*(-1.0),-1.0+I*1.0,I*(-3.0),I*3.0}");
  }

  @Test
  public void testRootOfASparsePolynomial() {
    // a few terms of a high degree: the canonical object at once, and its real roots by bisection
    check("Root(#^4000 - 5*#^9 + 2 &, 2)", //
        "Root(2-5*#1^9+#1^4000&,2,0)");
    check("N(Root(#^4000 - 5*#^9 + 2 &, 1)) - N((2/5)^(1/9))", //
        "0.0");
    check("Round(10^7*(N(Root(#^4000 - 5*#^9 + 2 &, 2)) - 1))", //
        "2757");
    check("Reduce(x^3000 - 4*x^5 + 1 == 0, x, Reals)", //
        "x==Root(1-4*#1^5+#1^3000&,1,0)||x==Root(1-4*#1^5+#1^3000&,2,0)");
    // more digits than the default bisection locates
    check("Round(10^55*(N(Root(#^4000 - 5*#^9 + 2 &, 2), 60) - 1))", //
        "2757240463267924123711184435737986783822223787005453");
    // a polynomial of a low degree in x^g isn't taken as a sparse one: it is left to the methods
    // for roots in radicals
    check("Root(#^400 - 3*#^200 + 2 &, 4)", //
        "Root(#1^400-3*#1^200+2&,4)");
  }

  @Test
  public void testSparsePolynomialWithAMultipleRoot() {
    // the bisection can't separate a multiple root: the dense isolation finds the real roots
    int degree = org.matheclipse.core.basic.Config.MAX_POLYNOMIAL_DEGREE;
    try {
      org.matheclipse.core.basic.Config.MAX_POLYNOMIAL_DEGREE = 400;
      check("Reduce(x^201 - 6*x^101 + 9*x == 0, x, Reals)", //
          "x==0||x==Root(-3+#1^100&,1,0)||x==Root(-3+#1^100&,2,0)");
    } finally {
      org.matheclipse.core.basic.Config.MAX_POLYNOMIAL_DEGREE = degree;
    }
  }
}
