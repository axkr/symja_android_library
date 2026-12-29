package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;

/** Loads Modelica source code and checks the values of a simulation. */
abstract class ModelicaTestCase {

  static {
    F.initSymja();
    ModelInit.init();
  }

  protected final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  protected void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  /** Load Modelica source code in which <code>'</code> stands for <code>"</code>. */
  protected IExpr load(String source) {
    return evaluator.eval(F.binaryAST2(S.ImportString,
        F.stringx(source.replace('\'', '"')), F.stringx("MO")));
  }

  /** Check the values of variables at a time in a simulation up to the time 3. */
  protected void checkValues(String model, String variables, String time, String expected) {
    // a comma may belong to the subscripts of an element
    String[] names = variables.split(",(?![^\\[]*\\])");
    IExpr actual = evaluator.eval("N(SystemModelSimulate(\"" + model + "\", 3)[{\""
        + String.join("\",\"", names) + "\"}, " + time + "])");
    double[] values = actual.toDoubleVector();
    assertTrue(values != null, actual.toString());
    double[] exact = evaluator.eval("N({" + expected + "})").toDoubleVector();
    assertEquals(exact.length, values.length);
    for (int i = 0; i < values.length; i++) {
      assertEquals(exact[i], values[i], 1.0e-5 * Math.max(1.0, Math.abs(exact[i])),
          names[i]);
    }
  }

  protected void checkValue(String input, String expected) {
    double[] value = evaluator.eval("N(Flatten({" + input + "}))").toDoubleVector();
    assertTrue(value != null && value.length == 1, input);
    assertEquals(evaluator.eval("N(" + expected + ")").evalf(), value[0], 1.0e-5);
  }

  /** Check a part of the message for a model which can't be simulated. */
  protected void checkError(String expected, String model) {
    checkMessage("SystemModelSimulate(\"" + model + "\", 1)", expected);
    check("SystemModelSimulate(\"" + model + "\", 1)", "SystemModelSimulate(" + model + ",1)");
  }

  /** Check a part of the message of an input. */
  protected void checkMessage(String input, String expected) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    evaluator.getEvalEngine().setErrorPrintStream(new PrintStream(out, true));
    evaluator.eval(input);
    assertTrue(out.toString().contains(expected), out.toString());
  }

  /** Check a variable in a simulation up to the time 3 for a value of the parameter <code>k</code>. */
  protected void checkParametric(String model, String variable, String parameter, String time,
      String expected) {
    checkValue("SystemModelParametricSimulate(\"" + model + "\", {\"" + variable
        + "\"}, 3, {\"k\"})[" + parameter + "][[1]][" + time + "]", expected);
  }
}
