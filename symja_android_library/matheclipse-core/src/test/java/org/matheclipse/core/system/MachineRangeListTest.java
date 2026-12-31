package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * A numeric function of a list or matrix of machine numbers gives the values it gives for the single
 * numbers, also where a value is beyond the machine range or the argument is a pole.
 */
public class MachineRangeListTest extends ExprEvaluatorTestCase {

  /** <code>f</code> of the list and of the matrix is the same as <code>f</code> of each number. */
  private void checkThreads(String function, String numbers) {
    check("Quiet(With({v=" + numbers + "},{" + function + "(v)===Map(" + function + ",v)," //
        + function + "({v,v})==={Map(" + function + ",v),Map(" + function + ",v)}}))", //
        "{True,True}");
  }

  @Test
  public void testOverflow() {
    checkThreads("Sinh", "{725.5,-725.5,0.25}");
    checkThreads("Cosh", "{725.5,-725.5,0.25}");
    checkThreads("Exp", "{725.5,-725.5,0.25}");
    check("With({v=Sinh({725.5,0.25})},{v[[1]]<Infinity,Log(v[[1]])+Log(2)-725.5<10^(-9)})", //
        "{True,True}");
  }

  @Test
  public void testPole() {
    checkThreads("Csc", "{0.0,0.25}");
    checkThreads("Coth", "{0.0,0.25}");
    checkThreads("Csch", "{0.0,0.25}");
    checkThreads("Csch", "{3.0*10^(-310),0.25}");
    check("Cot({0.0,0.25})", //
        "{ComplexInfinity,3.91632}");
  }

  @Test
  public void testCotOfSmallNumber() {
    check("Cot(2.0*10^(-200))", //
        "5.*10^199");
    check("Cot(-2.0*10^(-20))", //
        "-5.*10^19");
    check("Cot({2.0*10^(-200),0.25})", //
        "{5.*10^199,3.91632}");
    check("Cot(0.0)", //
        "ComplexInfinity");
    // the machine number next to Pi is no pole
    check("Cot(N(Pi))+Csc(N(Pi))", //
        "0.0");
  }

  @Test
  public void testOrdinaryValues() {
    check("Sinh({0.5,1.5})", //
        "{0.521095,2.12928}");
    check("Tanh({{0.5,1.5},{800.0,-800.0}})", //
        "{{0.462117,0.905148},\n" + " {1.0,-1.0}}");
  }
}
