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
  public void failingPixelFunctionReportsItsMessage() {
    EvalEngine engine = (EvalEngine) fScriptEngine.get("EVAL_ENGINE");
    PrintStream oldStream = engine.getErrorPrintStream();
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (PrintStream stream = new PrintStream(output)) {
      engine.setErrorPrintStream(stream);
      // the pixel gives no sample: ImageApply stays unevaluated and the message says why
      check("Head(ImageApply(Part(#,3)&,Image({{0.25,0.5}})))", "ImageApply");
      assertEquals(true, output.toString().contains("Part"));
      output.reset();
      check("Head(ImageApply(Part(#,3)&,Image({{{0.1,0.2,0.3}}}),Interleaving->False))",
          "ImageApply");
      assertEquals(true, output.toString().contains("Part"));
      // an enclosing Check sees the failure
      check("Check(ImageApply(Part(#,3)&,Image({{0.25,0.5}})),failed)", "failed");
    } finally {
      engine.setErrorPrintStream(oldStream);
    }
  }

  /** The messages printed while <code>input</code> is evaluated to <code>expected</code>. */
  private String printed(String input, String expected) {
    EvalEngine engine = (EvalEngine) fScriptEngine.get("EVAL_ENGINE");
    PrintStream oldStream = engine.getErrorPrintStream();
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try (PrintStream stream = new PrintStream(output)) {
      engine.setErrorPrintStream(stream);
      check(input, expected);
    } finally {
      engine.setErrorPrintStream(oldStream);
    }
    return output.toString();
  }

  @Test
  public void otherPixelFunctionsAreQuiet() {
    checkQuietly("ImageData(ImageFilter(Exp(-1000.-Total(Flatten(#)))&,Image({{0.6,0.7}}),1))",
        "{{0.0,0.0}}");
    checkQuietly("ImageData(Binarize(Image({{0.6,0.7}}),Exp(-1000.-#)<1&))", "{{1,1}}");
    checkQuietly("ImageDimensions(ImageTransformation(Image({{0.6,0.7}}),"
        + "{#[[1]]+Exp(-1000.-#[[1]]),#[[2]]}&))", "{2,1}");
  }

  @Test
  public void otherFailingPixelFunctionsReportTheirMessage() {
    // a block of radius 1 has 3 rows
    assertEquals(true, printed("Head(ImageFilter(Part(#,5)&,Image({{0.6,0.7}}),1))",
        "ImageFilter").contains("Part"));
    assertEquals(true,
        printed("Head(Binarize(Image({{0.6,0.7}}),Part(#,2)>0&))", "Binarize").contains("Part"));
    // no point maps: the padded image, and the message of one call
    assertEquals(true,
        printed("Head(ImageTransformation(Image({{0.6,0.7}}),Part(#,3)&))", "Image")
            .contains("Part"));
    // points which don't map in a transformation which maps others are padding, quietly
    checkQuietly("Head(ImageTransformation(Image({{0.6,0.7}}),"
        + "If(#[[1]]<0.5,{#[[1]],#[[2]]},Part(#,3))&))", "Image");
  }

  @Test
  public void imageScanPrintsTheMessagesOfItsFunction() {
    assertEquals(true,
        printed("ImageScan(Part(#,3)&,Image({{0.6}}))", "").contains("Part"));
  }

  @Test
  public void evaluationOutsideImageApplyStillReportsUnderflow() {
    checkQuietly("ImageApply(Exp(-1000.-#)&,Image({{0.6}}));"
        + "Quiet(Check(Exp(-1001.),caught))", "caught");
    assertEquals(false, ((EvalEngine) fScriptEngine.get("EVAL_ENGINE")).isQuietMode());
  }
}
