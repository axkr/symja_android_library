package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.awt.Color;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.convert.RGBColor;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.svg.ColorUtil;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * What counts as a colour when a {@code ColorFunction} answers with one.
 *
 * <p>
 * The predicate used to enumerate four heads, which quietly rejected the two commonest things a
 * colour function can produce: a named colour, and an {@code Opacity} or {@code Directive}. A
 * rejected answer falls back to the plot's own colouring, so the option looked as if it did
 * nothing.
 */
public class ColorDirectiveTest {

  private static ExprEvaluator evaluator;

  @BeforeAll
  public static void setUpEngine() {
    Locale.setDefault(Locale.US);
    try {
      F.await();
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ie);
    }
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    evaluator = new ExprEvaluator(engine, false, (short) 100);
    evaluator.eval("ClearAll(a,b,c,x,y,z)");
  }

  private static IExpr eval(String input) {
    return evaluator.eval(input);
  }

  // ------------------------------------------------------------- accepted

  @Test
  public void testTheColourSpaceHeadsAreColours() {
    for (String colour : new String[] {"RGBColor(1,0,0)", "RGBColor(1,0,0,0.5)", "Hue(0.5)",
        "Hue(0.5,1,1)", "GrayLevel(0.2)", "GrayLevel(0.2,0.5)", "CMYKColor(0,0,0,1)"}) {
      assertTrue(GraphicsOptions.isColorExpr(eval(colour)), colour + " should be a colour");
    }
  }

  /**
   * The one that mattered most: a named colour is a bare symbol in Symja, and
   * {@code If(#2 > 0, Red, Blue)} is how a colour function is usually written.
   */
  @Test
  public void testNamedColoursAreColours() {
    for (String colour : new String[] {"Red", "Blue", "Green", "Black", "White", "Orange",
        "LightBlue", "DarkGray", "Transparent"}) {
      assertTrue(GraphicsOptions.isColorExpr(eval(colour)), colour + " should be a colour");
    }
  }

  @Test
  public void testDerivedColoursAreColours() {
    for (String colour : new String[] {"Blend({Red, Blue}, 0.5)", "Lighter(Red)", "Darker(Blue)",
        "Opacity(0.5, Red)"}) {
      assertTrue(GraphicsOptions.isColorExpr(eval(colour)), colour + " should be a colour");
    }
  }

  @Test
  public void testABareOpacityIsADirective() {
    assertTrue(GraphicsOptions.isColorExpr(eval("Opacity(0.5)")),
        "Opacity(o) names no colour of its own, but it is something a renderer can apply");
  }

  @Test
  public void testADirectiveIsAcceptedWhenEveryPartIs() {
    assertTrue(GraphicsOptions.isColorExpr(eval("Directive(Red)")));
    assertTrue(GraphicsOptions.isColorExpr(eval("Directive(Opacity(0.5), Red)")));
    assertTrue(GraphicsOptions.isColorExpr(eval("Directive({Opacity(0.5), Orange})")));
    assertTrue(GraphicsOptions.isColorExpr(eval("Directive(Red, Thickness(0.02))")));
    // a bare list of directives means what Directive means, which is what ColorUtil already
    // implements for Background; the last colour in it wins
    assertTrue(GraphicsOptions.isColorExpr(eval("{Red, Blue}")));
    assertEquals(255, ColorUtil.parse(GraphicsOptions.toColorExpr(eval("{Red, Blue}"), F.NIL))
        .getBlue(), "the last colour of a directive list is the one that applies");
  }

  /**
   * The channels packed into one list are the same colour as the channels spread out -
   * {@code Table(RGBColor(RandomReal(1, 3)), ...)} produces the packed form. {@code Hue({h,s,b})}
   * used to read its list as the hue alone and draw red whatever the list said.
   */
  @Test
  public void testPackedChannelListsAreTheSameColour() {
    String[][] pairs = {{"RGBColor({1,0,0})", "RGBColor(1,0,0)"},
        {"RGBColor({1,0,0,0.5})", "RGBColor(1,0,0,0.5)"}, {"Hue({0.3,1,1})", "Hue(0.3,1,1)"},
        {"Hue({0.3,0.5,0.5,0.25})", "Hue(0.3,0.5,0.5,0.25)"}, {"GrayLevel({0.5})", "GrayLevel(0.5)"},
        {"GrayLevel({0.5,0.5})", "GrayLevel(0.5,0.5)"}, {"CMYKColor({0,1,1,0})", "CMYKColor(0,1,1,0)"},
        {"XYZColor({0.4,0.2,0.1})", "XYZColor(0.4,0.2,0.1)"},
        {"LABColor({0.5,0.1,-0.1})", "LABColor(0.5,0.1,-0.1)"}};
    for (String[] pair : pairs) {
      Color packed = ColorUtil.parse(eval(pair[0]));
      assertNotNull(packed, pair[0] + " should be a colour");
      assertEquals(ColorUtil.parse(eval(pair[1])), packed, pair[0] + " is " + pair[1]);
      assertTrue(GraphicsOptions.isColorExpr(eval(pair[0])), pair[0] + " should be a colour");
    }
    assertEquals(new Color(0, 255, 0), ColorUtil.parse(eval("Hue({1/3,1,1})")),
        "a packed hue of a third is green, not the red a misread list gave");
  }

  @Test
  public void testTheTwoColourSpacesTheChemModuleAlreadyUsed() {
    assertTrue(GraphicsOptions.isColorExpr(eval("XYZColor(0.4, 0.2, 0.1)")));
    assertTrue(GraphicsOptions.isColorExpr(eval("LABColor(0.5, 0.1, -0.1)")));
  }

  // ------------------------------------------------------------- rejected

  @Test
  public void testThingsThatAreNotColours() {
    for (String other : new String[] {"42", "\"red\"", "x", "Thickness(0.1)", "{}",
        "{1, 2}", "Sin(x)", "Glow(Red)"}) {
      assertFalse(GraphicsOptions.isColorExpr(eval(other)), other + " should not be a colour");
    }
    assertFalse(GraphicsOptions.isColorExpr(null));
    assertFalse(GraphicsOptions.isColorExpr(F.NIL));
  }

  // ------------------------------------------------------------- flattening

  @Test
  public void testADirectiveFoldsDownToOneColour() {
    IExpr flat = GraphicsOptions.toColorExpr(eval("Directive(Opacity(0.5), Red)"), F.NIL);
    assertTrue(flat.isAST(S.RGBColor), () -> "expected an RGBColor, got " + flat);
    Color c = ColorUtil.parse(flat);
    assertNotNull(c);
    assertEquals(255, c.getRed());
    assertEquals(0, c.getGreen());
    assertEquals(128, c.getAlpha(), 2, "the opacity has to survive into the alpha channel");
  }

  /** A bare opacity names no colour, so it fades whatever the plot would have drawn there. */
  @Test
  public void testABareOpacityFadesTheColourUnderIt() {
    IExpr flat = GraphicsOptions.toColorExpr(eval("Opacity(0.5)"), eval("Blue"));
    Color c = ColorUtil.parse(flat);
    assertNotNull(c);
    assertEquals(0, c.getRed());
    assertEquals(255, c.getBlue());
    assertEquals(128, c.getAlpha(), 2);
  }

  @Test
  public void testAThicknessIsDroppedButItsColourIsKept() {
    Color c = ColorUtil.parse(GraphicsOptions.toColorExpr(eval("Directive(Red, Thickness(0.02))"),
        F.NIL));
    assertNotNull(c, "a raster cell has no stroke, but it still has the colour");
    assertEquals(255, c.getRed());
  }

  @Test
  public void testSomethingUnrenderableFlattensToNothing() {
    assertFalse(GraphicsOptions.toColorExpr(eval("42"), F.NIL).isPresent());
    assertFalse(GraphicsOptions.toColorExpr(F.NIL, F.NIL).isPresent());
  }

  // ------------------------------------------------------------- the new colour spaces

  @Test
  public void testLabAndXyzLandWhereTheyShould() {
    // L* = 1 with no chroma is the white point
    Color white = ColorUtil.parse(eval("LABColor(1, 0, 0)"));
    assertNotNull(white);
    assertEquals(255, white.getRed(), 2);
    assertEquals(255, white.getGreen(), 2);
    assertEquals(255, white.getBlue(), 2);

    Color black = ColorUtil.parse(eval("LABColor(0, 0, 0)"));
    assertNotNull(black);
    assertEquals(0, black.getRed(), 2);
    assertEquals(0, black.getGreen(), 2);
    assertEquals(0, black.getBlue(), 2);

    // XYZ is relative to the D50 white point, which is white in sRGB too
    Color xyzWhite = ColorUtil.parse(eval("XYZColor(0.96422, 1.0, 0.82521)"));
    assertNotNull(xyzWhite);
    assertEquals(255, xyzWhite.getRed(), 2);
    assertEquals(255, xyzWhite.getGreen(), 2);
    assertEquals(255, xyzWhite.getBlue(), 2);
  }

  @Test
  public void testAnAlphaChannelSurvivesBothSpaces() {
    Color lab = ColorUtil.parse(eval("LABColor(0.5, 0, 0, 0.25)"));
    assertNotNull(lab);
    assertEquals(64, lab.getAlpha(), 2);
    Color xyz = ColorUtil.parse(eval("XYZColor(0.2, 0.2, 0.2, 0.25)"));
    assertNotNull(xyz);
    assertEquals(64, xyz.getAlpha(), 2);
  }

  // ------------------------------------------------------------- ColorRules

  /**
   * A rule names a value the way {@code Replace} names one, so an integer rule does not reach a
   * real: {@code 1.0 /. 1 -> Red} leaves the real alone, and so does the option.
   */
  @Test
  public void testColorRulesUseReplaceSemantics() {
    EvalEngine engine = EvalEngine.get();
    IAST rules = (IAST) eval("{1 -> Red, 2 -> Blue}");
    assertNotNull(GraphicsOptions.colorRule(rules, F.C1, engine), "1 matches the rule for 1");
    assertNull(GraphicsOptions.colorRule(rules, F.num(1.0), engine),
        "1.0 is not the integer the rule names");
    assertNotNull(GraphicsOptions.colorRule((IAST) eval("{1.0 -> Red}"), F.num(1.0), engine),
        "a rule written as a real matches a real");
    assertNull(GraphicsOptions.colorRule(rules, F.C3, engine));
  }

  /** A pattern on the left names every value it matches, and the first rule written wins. */
  @Test
  public void testColorRulesMatchPatterns() {
    EvalEngine engine = EvalEngine.get();
    // eval resolves a named colour to its RGBColor, so the expectations are written the same way
    IAST rules = (IAST) eval("{_?Positive -> Red, _Integer -> Blue}");
    assertEquals(eval("Red"), GraphicsOptions.colorRule(rules, F.C1, engine));
    assertEquals(eval("Blue"), GraphicsOptions.colorRule(rules, F.CN2, engine));
    assertNull(GraphicsOptions.colorRule(rules, F.num(-0.5), engine));
  }

  /** A delayed rule computes its colour from the value it matched. */
  @Test
  public void testColorRulesEvaluateADelayedRightHandSide() {
    EvalEngine engine = EvalEngine.get();
    IAST rules = (IAST) eval("{x_ :> GrayLevel(x)}");
    IExpr color = GraphicsOptions.colorRule(rules, F.num(0.25), engine);
    assertNotNull(color);
    assertEquals("GrayLevel(0.25)", color.toString());
  }

  /** A right hand side a renderer cannot draw is no rule at all - the colour scale still paints. */
  @Test
  public void testColorRulesIgnoreARightHandSideWhichIsNoColour() {
    EvalEngine engine = EvalEngine.get();
    assertNull(GraphicsOptions.colorRule((IAST) eval("{1 -> \"red\"}"), F.C1, engine));
  }

  /** A hue which rounding moved just below 0 or 1 is red like the 0, not black. */
  @Test
  public void testAHueBesideAFullTurnIsRed() {
    for (double hue : new double[] {0.0, -7.0e-18, -1.0e-12, -2.9e-8, 1.0 - 1.0e-9, 1.0, -1.0, 5.0,
        3.0 - 1.0e-9}) {
      final IAST colour = F.Hue(F.num(hue));
      assertEquals(Color.RED, ColorUtil.parse(colour), "hue " + hue);
      assertEquals(Color.RED.getRGB(), RGBColor.hueToRGB(colour).getRGB(), "hue " + hue);
    }
    // the other hues go round the circle
    assertEquals(Color.BLUE, ColorUtil.parse(eval("Hue(-1/3)")));
    assertEquals(Color.GREEN, ColorUtil.parse(eval("Hue(4/3)")));
  }
}
