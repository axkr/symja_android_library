package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Root</code> objects which are no roots, parametric roots and parametric root sums. */
public class RootObjectTest extends ExprEvaluatorTestCase {

  /** A constant has no roots: the object stays as it is. */
  @Test
  public void testRootOfConstant() {
    check("Root(5&,1)", //
        "Root(5&,1)");
    check("ToRadicals(Root(5&,1))", //
        "Root(5&,1)");
    check("Root(3+c&,2)", //
        "Root(3+c&,2)");
    check("PossibleZeroQ(Root(5&,1)-1)", //
        "False");
  }

  /** A root of a polynomial with a parameter has a value at each value of the parameter. */
  @Test
  public void testPossibleZeroQParametricRoot() {
    check("PossibleZeroQ(Root(#^3-c*#-2&,1)^3-c*Root(#^3-c*#-2&,1)-2)", //
        "True");
    check("PossibleZeroQ(Root(#^4+c*#^2-3&,2)^4+c*Root(#^4+c*#^2-3&,2)^2-3)", //
        "True");
    check("PossibleZeroQ(Root(#^3-c*#-2&,1)-1)", //
        "False");
  }

  /** A substitution into the held summand of a RootSum leaves terms which evaluate. */
  @Test
  public void testRootSumSummandEvaluated() {
    check("RootSum(#^5-#+3&,Log(2+1*y^1-#)&)", //
        "RootSum(#1^5-#1+3&,Log(2+y-#1)&)");
    check("RootSum(#^5-#+3&,Log(y-#)&)", //
        "RootSum(#1^5-#1+3&,Log(y-#1)&)");
    // a function of the root has its value at each root only
    check("RootSum(#^3-2&,Log(y-#)+Length(#)&)", //
        "RootSum(#1^3-2&,Log(y-#1)+Length(#1)&)");
    check("RootSum(#^3-2&,Log(y-#)*#[[1]]&)", //
        "RootSum(#1^3-2&,Log(y-#1)*#1[[1]]&)");
  }

  /** A factor of the summand which is free of the root is a factor of the sum. */
  @Test
  public void testRootSumParameterContent() {
    check("RootSum(#^3-3&,(a+1)*b/(Sqrt(a)-#)&)", //
        "(3*a*(b+a*b))/(-3+a^(3/2))");
    check("RootSum(#^3+#+1&,Sqrt(x+1)*#/((x+1)^(1/4)-#)&)", //
        "(Sqrt(1+x)*(-3-2*(1+x)^(1/4)))/(1+(1+x)^(1/4)+(1+x)^(3/4))");
  }

  @Test
  public void testRootsNextToEachOther() {
    // the two roots next to Sqrt(3) differ by about 3*10^-31
    check("N(Root((#^2-3)^2*10^60-1&,3),45)", //
        "1.73205080756887729352744634150558369180821044");
    check("N(Root((#^2-3)^2*10^60-1&,4),45)", //
        "1.73205080756887729352744634150616104207740007");
    // an irreducible polynomial
    check("N(Root((#^2-3)^2*10^60-7&,3),45)", //
        "1.73205080756887729352744634150510860432697928");
    check("N(Root((#^2-3)^2*10^60-7&,4),45)", //
        "1.73205080756887729352744634150663612955863123");
  }
}
