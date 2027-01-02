package org.matheclipse.io.others;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.io.system.AbstractTestCase;

/**
 * Tests for <code>VerificationTest</code> and <code>TestReport</code>.
 */
@Isolated("sets Config.FILESYSTEM_ENABLED")
public class UnitTestingTest extends AbstractTestCase {

  @Test
  public void testVerificationTest() {
    check("VerificationTest(3! < 3^3)", //
        "TestResultObject(Outcome->Success,TestID->None)");
    check("VerificationTest(3^3, 27)", //
        "TestResultObject(Outcome->Success,TestID->None)");
    check("VerificationTest(RandomInteger({1, 10}), _Integer, SameTest -> MatchQ)", //
        "TestResultObject(Outcome->Success,TestID->None)");
    check("VerificationTest(2*2, 3)", //
        "TestResultObject(Outcome->Failure,ExpectedOutput->3,ActualOutput->4,TestID->None)");
    check("VerificationTest(Sin(E) > Cos(Pi))", //
        "TestResultObject(Outcome->Success,TestID->None)");
  }

  @Test
  public void testTestReport() {
    check(
        "TestReport({VerificationTest(Sin(E) > Cos(E)), VerificationTest(MatrixQ({{1, 2, 3}, {4, 5, 6, 7}})), VerificationTest(1/0, ComplexInfinity)})", //
        "TestReportObject(TestResults-><|1->TestResultObject(Outcome->Success,TestID->None),2->TestResultObject(Outcome->Failure,ExpectedOutput->True,ActualOutput->False,TestID->None),\n"
            + //
            "3->TestResultObject(Outcome->Success,TestID->None)|>)");
  }

  /** The JUnit setup method */
  // @BeforeEach as well as @Override: JUnit 5 does not carry a lifecycle annotation onto
  // an overriding method, so without it neither this method nor the one it overrides runs
  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    Config.FILESYSTEM_ENABLED = true;
  }

  @AfterEach
  public void tearDown() {
    Config.FILESYSTEM_ENABLED = false;
  }
}
