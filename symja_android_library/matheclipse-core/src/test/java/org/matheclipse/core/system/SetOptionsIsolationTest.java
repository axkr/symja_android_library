package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>SetOptions</code> of a built-in function changes the calls of the user, and not the ones
 * other built-in functions make of it.
 */
public class SetOptionsIsolationTest extends ExprEvaluatorTestCase {

  /** Checks an input after <code>SetOptions(head, option)</code> and restores the options. */
  private void checkWith(String head, String option, String input, String expected) {
    check("isoOld=Options(" + head + ");SetOptions(" + head + "," + option + ")//Head", //
        "List");
    try {
      check(input, //
          expected);
    } finally {
      check("SetOptions(" + head + ",Sequence@@isoOld);Options(" + head + ")===isoOld", //
          "True");
    }
  }

  @Test
  public void testFactorModulus() {
    checkWith("Factor", "Modulus->3", "Solve(x^3-5*x==0,x)", //
        "{{x->0},{x->-Sqrt(5)},{x->Sqrt(5)}}");
    checkWith("Factor", "Modulus->5", "Sum(1/(k^2+5*k),{k,1,Infinity})", //
        "137/300");
    checkWith("Factor", "Modulus->5", "Factor(x^2+1)", //
        "(2+x)*(3+x)");
    checkWith("Factor", "Modulus->5", "Map(Factor,{x^2+1})", //
        "{(2+x)*(3+x)}");
    check("Factor(x^2+1)", //
        "1+x^2");
  }

  @Test
  public void testFactorExtension() {
    // the factors without the extension are remembered
    checkWith("Factor", "Extension->None", "isoP=Factor(x^2-11);"
        + "SetOptions(Factor,Extension->Sqrt(11));{isoP,Factor(x^2-11)}", //
        "{-11+x^2,(-Sqrt(11)+x)*(Sqrt(11)+x)}");
    check("Factor(x^2-11)", //
        "-11+x^2");
  }

  @Test
  public void testExpandModulus() {
    checkWith("Expand", "Modulus->2", "Integrate((x+3)^2,x)", //
        "(3+x)^3/3");
    checkWith("ExpandAll", "Modulus->2", "Solve((x+3)^2==4,x)", //
        "{{x->-5},{x->-1}}");
    checkWith("Expand", "Modulus->2", "Expand((x+3)^2)", //
        "1+x^2");
  }

  @Test
  public void testReplaceRepeatedMaxIterations() {
    checkWith("ReplaceRepeated", "MaxIterations->2", "g(g(g(g(1))))//.g(a_):>a", //
        "g(g(1))");
    check("g(g(g(g(1))))//.g(a_):>a", //
        "1");
  }
}
