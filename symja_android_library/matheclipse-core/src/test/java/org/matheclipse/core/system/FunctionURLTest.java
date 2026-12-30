package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.Documentation;

/** The links to the source files of the built-in functions. */
public class FunctionURLTest extends ExprEvaluatorTestCase {

  private static final String CORE =
      "https://github.com/axkr/symja_android_library/blob/master/symja_android_library/"
          + "matheclipse-core/src/main/java/org/matheclipse/core/";

  @Test
  public void testFunctionURL() {
    // a class of its own
    check("FunctionURL(Limit)", //
        CORE + "reflection/system/Limit.java");
    // a class inside another class
    check("FunctionURL(Cosh)", //
        CORE + "builtin/ExpTrigsFunctions.java");
  }

  @Test
  public void testWithoutImplementation() {
    check("FunctionURL(notBuiltIn)", //
        "FunctionURL(notbuiltin)");
    // an option name has no evaluator
    check("FunctionURL(WorkingPrecision)", //
        "FunctionURL(WorkingPrecision)");
    assertNull(Documentation.functionURL(S.WorkingPrecision));
  }

  @Test
  public void testClassesInsideAClass() {
    final Supplier<String> lambda = () -> "";
    final Object anonymous = new Object() {};
    final String url = CORE + "system/FunctionURLTest.java";
    assertEquals(url, Documentation.buildURL(FunctionURLTest.class));
    assertEquals(url, Documentation.buildURL(anonymous.getClass()));
    assertEquals(url, Documentation.buildURL(lambda.getClass()));
  }
}
