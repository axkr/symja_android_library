package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * <code>SetOptions</code> of a built-in function changes the calls of the user, and not the ones
 * other built-in functions make of it.
 */
@Isolated("<code>SetOptions</code> of a built-in function holds for the JVM")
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

  @Test
  public void testSumWithSymbolicBound() {
    checkWith("Factor", "Modulus->3", "Sum(k^2,{k,0,m})", //
        "1/6*m*(1+m)*(1+2*m)");
    checkWith("Factor", "Modulus->3", "Sum(k^2,{k,m})", //
        "1/6*m*(1+m)*(1+2*m)");
    checkWith("Factor", "Modulus->3", "Product(k^2-9,{k,4,m})===Product((k-3)*(k+3),{k,4,m})", //
        "True");
    checkWith("Factor", "Modulus->3", "FreeQ(Product(k^2-9,{k,4,m}),Product)", //
        "True");
  }

  @Test
  public void testSumOverLongRange() {
    checkWith("Factor", "Modulus->3", "Sum(k^3+2*k,{k,1,250000})", //
        "976570312578125250000");
    checkWith("Factor", "Modulus->3", "Sum(1/(k^2+9*k+20),{k,1,70000})", //
        "2800/14001");
    checkWith("Factor", "Modulus->3", "Sum(k*j,{k,1,30000},{j,1,k})===Sum(k^2*(k+1)/2,{k,1,30000})", //
        "True");
  }

  @Test
  public void testStoredOptionsInSummand() {
    // the functions the user writes in the summand have the stored options
    checkWith("Factor", "Modulus->5", "Sum(Factor(x^2+1),{k,1,3})", //
        "3*(2+x)*(3+x)");
    checkWith("Factor", "Modulus->5", "Product(Factor(x^2+1),{k,1,m})", //
        "((2+x)*(3+x))^m");
    checkWith("Factor", "Modulus->5", "Sum(Factor(x^2+1)/3^k,{k,1,Infinity})", //
        "1/2*(2+x)*(3+x)");
    checkWith("Factor", "Modulus->5", "isoF(u_):=Factor(u);Product(isoF(x^2+1),{k,1,m})", //
        "((2+x)*(3+x))^m");
    // an index with a value outside
    checkWith("Factor", "Modulus->5", "Block({k=7},Product(Factor(x^2+1),{k,1,m}))", //
        "((2+x)*(3+x))^m");
  }

  /** The stored option gives the result of the option which is written into the call. */
  private void checkStored(String head, String option, String call, String expected) {
    check(call.substring(0, call.length() - 1) + "," + option + ")", //
        expected);
    checkWith(head, option, call, //
        expected);
  }

  @Test
  public void testStoredOptionsOfSum() {
    checkStored("Sum", "GenerateConditions->True", "Sum(3*k,{k,1,n})", //
        "ConditionalExpression(3/2*n*(1+n),n∈Integers&&n>=1)");
    checkStored("Sum", "GenerateConditions->True", "Sum(y^k,{k,0,Infinity})", //
        "ConditionalExpression(1/(1-y),Abs(y)<1)");
    checkStored("Sum", "VerifyConvergence->False", "Sum((-3)^k,{k,0,Infinity})", //
        "1/4");
    checkStored("Sum", "Regularization->\"Abel\"", "Sum((-1)^k,{k,0,Infinity})", //
        "1/2");
    checkStored("Sum", "Assumptions->b>0", "Sum(Simplify(Sqrt(b^2)),{k,1,4})", //
        "4*b");
    // without the options
    check("Sum(3*k,{k,1,n})", //
        "3/2*n*(1+n)");
  }

  @Test
  public void testStoredOptionsOfProduct() {
    checkStored("Product", "GenerateConditions->True", "Product(4,{k,1,n})", //
        "ConditionalExpression(4^n,n∈Integers&&n>=1)");
    checkStored("Product", "Assumptions->b>0", "Product(Simplify(Sqrt(b^2)),{k,1,4})", //
        "b^4");
    check("Product(4,{k,1,n})", //
        "4^n");
  }

  @Test
  public void testStoredOptionsOfSumAreOverwritten() {
    // an option in the call counts, also the default one
    checkWith("Sum", "GenerateConditions->True", "Sum(3*k,{k,1,n},GenerateConditions->False)", //
        "3/2*n*(1+n)");
    checkWith("Sum", "GenerateConditions->True",
        "Sum(3*k,{k,1,1+n+0},\"GenerateConditions\"->False)", //
        "3/2*(-2-n+(2+n)^2)");
    checkWith("Sum", "Regularization->\"Abel\"",
        "Sum(1/2^k,{k,0,Infinity},Regularization->None)", //
        "2");
  }

  @Test
  public void testStoredOptionsOfSumInOtherCalls() {
    // a sum in the summand is a call of the user
    checkWith("Sum", "GenerateConditions->True", "Sum(Sum(3*j,{j,1,m}),{k,1,2})", //
        "ConditionalExpression(3*m*(1+m),m∈Integers&&m>=1)");
    // the inner sums of a sum over numbers are the ones of the algorithm
    checkWith("Sum", "GenerateConditions->True", "Sum(k*j,{k,1,30},{j,1,k})", //
        "112840");
    checkWith("Sum", "GenerateConditions->True", "Sum(k^2,{k,1,12})", //
        "650");
    // a sum which stays unevaluated
    checkWith("Sum", "GenerateConditions->True", "Sum(isoh(k),{k,1,n})", //
        "Sum(isoh(k),{k,1,n})");
    // the sums other functions make have the default options
    checkWith("Sum", "GenerateConditions->True", "RSolve({a(n+1)==a(n)+n,a(1)==0},a(n),n)", //
        "{{a(n)->-n/2+n^2/2}}");
  }

  @Test
  public void testLongRangeOfUserFunction() {
    // a closed form: the terms can't be added one by one
    checkWith("Factor", "Modulus->3",
        "isoG(u_):=u^2+2;TimeConstrained(Sum(isoG(k),{k,1,10^12}),20)", //
        "333333333333833333333335500000000000");
    // the options change the summand for a symbolic index, but not for a number
    checkWith("Expand", "Modulus->3",
        "isoG(u_):=Expand(5*u);{Sum(isoG(k),{k,1,11000}),Total(Table(isoG(k),{k,1,11000}))}", //
        "{302527500,302527500}");
    // a function with another value for a symbolic index
    checkWith("Factor", "Modulus->3",
        "isoG(u_):=If(OddQ(u),u,2);Sum(isoG(k),{k,1,11000})", //
        "30261000");
    check("Sum(isoG(k),{k,1,11000})", //
        "30261000");
  }

  @Test
  public void testFrameLabelOfDensityPlot() {
    check("SetOptions(DensityPlot, FrameLabel -> Automatic); "
        + "l = FrameLabel /. Options(DensityPlot(s*r, {r, 0, 3}, {s, -1, 1})); "
        + "SetOptions(DensityPlot, FrameLabel -> None); l", //
        "{{s,None},{r,None}}");
  }
}
