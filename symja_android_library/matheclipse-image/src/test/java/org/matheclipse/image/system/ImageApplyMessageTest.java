package org.matheclipse.image.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;

public class ImageApplyMessageTest extends AbstractTestCase {
  private void checkQuietly(String input, String expected) {
    EvalEngine engine = (EvalEngine) fScriptEngine.get("EVAL_ENGINE");
    PrintStream oldStream = engine.getErrorPrintStream();
    EvalEngine.MessageListener oldListener = engine.getMessageListener();
    List<String> messages = new ArrayList<>();
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (PrintStream stream = new PrintStream(output)) {
      engine.setErrorPrintStream(stream);
      engine.setMessageListener((symbol, tag) -> messages.add(symbol + "::" + tag));
      check(input, expected);
      assertEquals("", output.toString());
      assertEquals(List.of(), messages);
    } finally {
      engine.setErrorPrintStream(oldStream);
      engine.setMessageListener(oldListener);
    }
  }

  @Test
  public void underflowingPixelFunctionsAreQuiet() {
    checkQuietly("ImageData(ImageApply(2*Exp(-(#-0.16)^2/(2*0.011^2))-1.0&,"
        + "Image({{0.6,0.7,0.8,0.9,1.0}})))", "{{-1.0,-1.0,-1.0,-1.0,-1.0}}");
    checkQuietly("ImageData(ImageApply(Exp(-1000.-#)&,Image({{{0.6,0.7,0.8}}}),"
        + "Interleaving->False))", "{{{0.0,0.0,0.0}}}");
  }

  @Test
  public void checksInsideThePixelFunctionStillSeeMessages() {
    checkQuietly("ImageData(ImageApply(Check(Exp(-1000.-#),99.0)&,"
        + "Image({{0.6,0.7}})))", "{{99.0,99.0}}");
    checkQuietly("ImageData(Check(ImageApply(Exp(-1000.-#)&,Image({{0.6,0.7}})),failed))",
        "{{0.0,0.0}}");
    checkQuietly("f::test=\"pixel message\"; ImageData(ImageApply("
        + "Function(x,Check(Message(f::test);x,99.0)),Image({{0.6,0.7}})))", "{{99.0,99.0}}");
  }

  @Test
  public void evaluationOutsideImageApplyStillReportsUnderflow() {
    checkQuietly("ImageApply(Exp(-1000.-#)&,Image({{0.6}}));"
        + "Quiet(Check(Exp(-1001.),caught))", "caught");
    assertEquals(false, ((EvalEngine) fScriptEngine.get("EVAL_ENGINE")).isQuietMode());
  }
}
