package org.matheclipse.discord;

import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assertions;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.image.expression.data.ImageExpr;
import org.matheclipse.parser.client.ParserConfig;

public class InterpreterTest {

  @BeforeEach
  public void setUp() throws Exception {
    Locale.setDefault(Locale.US);
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    ToggleFeature.COMPILE = false;
    ToggleFeature.COMPILE_PRINT = true;
    Config.JAVA_UNSAFE = true;
    Config.SHORTEN_STRING_LENGTH = 512;
    Config.FILESYSTEM_ENABLED = false;
    Config.FUZZY_PARSER = true;
    Config.UNPROTECT_ALLOWED = false;
    Config.JAS_NO_THREADS = true;
    Config.MATHML_TRIG_LOWERCASE = false;
    Config.MAX_AST_SIZE = 20000;
    Config.MAX_OUTPUT_SIZE = 10000;
    Config.MAX_BIT_LENGTH = 200000;
    Config.MAX_POLYNOMIAL_DEGREE = 100;
    Config.MAX_INPUT_LEAVES = 100L;
    Config.MAX_MATRIX_DIMENSION_SIZE = 100;
    Config.PRIME_FACTORS = new Primality();
    EvalEngine.get().setPackageMode(true);
    F.initSymja();
  }

  @Test
  public void testInterpreter() throws Exception {
    Object result = SymjaBot.interpreter("ListPlot(Prime(Range(100)))", 3600);
    Assertions.assertTrue(result instanceof ImageExpr);
  }

  /** A transparent picture can't be read on a dark background. */
  @Test
  public void testPlotBackground() {
    for (String input : new String[] {"Plot(Sin(x),{x,0,6})", "Graphics3D(Sphere())"}) {
      ImageExpr image = (ImageExpr) SymjaBot.interpreter(input, 30);
      Assertions.assertFalse(image.getBufferedImage().getColorModel().hasAlpha(), input);
      Assertions.assertEquals(0xFFFFFFFF, image.getBufferedImage().getRGB(0, 0), input);
    }
    ImageExpr image =
        (ImageExpr) SymjaBot.interpreter("Graphics(Disk(),Background->Yellow)", 30);
    Assertions.assertEquals(0xFFFFFF00, image.getBufferedImage().getRGB(2, 2));
  }
}
