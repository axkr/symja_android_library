package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

@Isolated("changes a size limit of the JVM")
public class OutputFormTest extends ExprEvaluatorTestCase {

  @Override
  public void check(String evalString, String expectedResult) {
    check(evaluator, evalString, expectedResult, "", -1);
  }

  @Test
  public void testPlusReversed() {
    // github issue 694
    ExprEvaluator evaluator = new ExprEvaluator();
    IExpr input = evaluator.eval("I*27+(-46+I*46)*Sqrt(2)+27*Sqrt(3)");
    assertEquals(input.toString(), "I*27+(-46+I*46)*Sqrt(2)+27*Sqrt(3)");

    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, false);
    String str = outputFormFactory.toString(input);
    assertEquals(str, "I*27+(-46+I*46)*Sqrt(2)+27*Sqrt(3)");

    OutputFormFactory outputFormFactory2 = OutputFormFactory.get(true, true);
    String str2 = outputFormFactory2.toString(input);
    assertEquals(str2, "27*Sqrt(3)+(-46+I*46)*Sqrt(2)+I*27");

    assertEquals(evaluator.evalComplex(str), evaluator.evalComplex(str2));

  }

  @Test
  public void testComplexFormatSymbolic() {
    ExprEvaluator evaluator = new ExprEvaluator();
    IExpr input = evaluator.eval("4+(4*I)");
    assertEquals(input.toString(), "4+I*4");

    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, true, true, -1, -1);
    String str = outputFormFactory.toString(input);
    assertEquals(str, "4+4*I");

    input = evaluator.eval("-3/4-I*(2/3)");
    assertEquals(input.toString(), "-3/4-I*2/3");

    str = outputFormFactory.toString(input);
    assertEquals(str, "-3/4-2/3*I");

    input = evaluator.eval("a-3/4+I*(2/3)");
    assertEquals(input.toString(), "-3/4+I*2/3+a");

    str = outputFormFactory.toString(input);
    assertEquals(str, "a-3/4+2/3*I");

    input = evaluator.eval("a*(3/4-I*(2/3))");
    assertEquals(input.toString(), "(3/4-I*2/3)*a");

    str = outputFormFactory.toString(input);
    assertEquals(str, "(3/4-2/3*I)*a");
  }

  @Test
  public void testDoubleComplexFormat() {
    ExprEvaluator evaluator = new ExprEvaluator();
    IExpr input = evaluator.eval("4.0+(4.0*I)");
    assertEquals(input.toString(), "(4.0+I*4.0)");

    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, true, true, -1, -1);
    String str = outputFormFactory.toString(input);
    assertEquals(str, "4.0+4.0*I");

    input = evaluator.eval("-4.25*I");
    assertEquals(input.toString(), "(-I*4.25)");

    str = outputFormFactory.toString(input);
    assertEquals(str, "-4.25*I");

    input = evaluator.eval("-0.1-4.25*I");
    assertEquals(input.toString(), "(-0.1-I*4.25)");

    str = outputFormFactory.toString(input);
    assertEquals(str, "-0.1-4.25*I");
  }

  @Test
  public void testApcomplexFormat() {
    ExprEvaluator evaluator = new ExprEvaluator();
    IExpr input = evaluator.eval("N(4+(4*I),20)");
    assertEquals(input.toString(), "4+I*4");

    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, true, true, -1, -1);
    String str = outputFormFactory.toString(input);
    assertEquals(str, "4+4*I");

    input = evaluator.eval("N(3/7*I,20)");
    assertEquals(input.toString(), "I*0.42857142857142857143");

    str = outputFormFactory.toString(input);
    assertEquals(str, "0.42857142857142857143*I");

    input = evaluator.eval("N(-3/7*I,20)");
    assertEquals(input.toString(), "I*(-0.42857142857142857143)");

    str = outputFormFactory.toString(input);
    assertEquals(str, "-0.42857142857142857143*I");

    input = evaluator.eval("N(a+(-2/3-3/7*I),20)");
    assertEquals(input.toString(), "-0.66666666666666666667+I*(-0.42857142857142857143)+a");

    str = outputFormFactory.toString(input);
    assertEquals(str, "a-0.66666666666666666667-0.42857142857142857143*I");
  }

  @Test
  public void testInfix() {
    // the head is the operator
    check("Infix(f(x,y,z))", //
        "x ~f~ y ~f~ z");
    check("Infix(f(x,y,z), \"$~$\")", //
        "x$~$y$~$z");
  }

  @Test
  public void testInfixIsDisplayWrapper() {
    // the wrapper stays unevaluated
    check("Head(Infix({u, v}, \"&\"))", //
        "Infix");
    check("InputForm(Infix({u, v, w}, {\"<\", \">\"}))", //
        "Infix({u,v,w},{\"<\",\">\"})");
    check("Infix({p*q, r}, \"#\") // FullForm", //
        "Infix(List(Times(p, q), r), \"#\")");
    // a list of operators is written as the list it is
    check("Infix({u, v, w, s}, {\"<\", \">\"})", //
        "u{<,>}v{<,>}w{<,>}s");
    // a non-string operator is written as an expression
    check("Infix({u, v, w}, y^3)", //
        "uy^3vy^3w");
    // a single operand is written as it is
    check("Infix({u}, \"&\")", //
        "u");
    check("Infix(g(5, 7), \" : \")", //
        "5 : 7");
    // with a precedence an operand which binds less tightly is put in parentheses
    check("Infix({u + v, w}, \"%\", 400)", //
        "(u+v)%w");
    // without a precedence a product, or an operator binding still less tightly, is put in
    // parentheses
    check("Infix({u + v, w^2, s*w, s==v}, \"%\")", //
        "(u+v)%w^2%(s*w)%(s==v)");
    // a product written as a quotient or with a leading minus sign is not
    check("Infix({-3*w, u/v, s^(-2)*w, 2*u*v}, \"#\")", //
        "-3*w#u/v#w/s^2#(2*u*v)");
    check("Prefix(h(s*w))", //
        "h @ (s*w)");
    check("Prefix(h(-w))", //
        "h @ -w");
    check("Infix(f(u + v, w))", //
        "(u+v) ~f~ w");
    // the row itself is not put in parentheses
    check("w^Infix({u, v}, \"%\")", //
        "w^u%v");
    // a grouping as fourth argument: the wrapper is written as it is
    check("Infix({u*v, w*s}, \"%\", 400, Left)", //
        "Infix({u*v,s*w},%,400,Left)");
    check("Infix({u, v, w}, \"%\", 310, Right)", //
        "Infix({u,v,w},%,310,Right)");
    check("y^Infix({u, v}, \"%\", 310)", //
        "y^(u%v)");
    // arguments the wrapper can't be shown with
    check("Infix(u, \"%\")", //
        "Infix(u,%)");
    check("Infix({u, v}, \"%\", w)", //
        "Infix({u,v},%,w)");
  }

  @Test
  public void testPrivateUseCharacters() {
    // the output form shows the character of the same meaning, the input form the name
    check("\"u\\[ImaginaryI]v\\[ExponentialE]w\\[DifferentialD]\"", //
        "uⅈvⅇwⅆ");
    check("InputForm(\"u\\[ImaginaryI]v\")", //
        "\"u\\[ImaginaryI]v\"");
    check("ToExpression(ToString(\"u\\[ImaginaryI]v\", InputForm)) == \"u\\[ImaginaryI]v\"", //
        "True");
  }

  @Test
  public void testImpliesNesting() {
    // an implication on the right of an implication keeps its parentheses
    check("Implies(u, Implies(v, w))", //
        "u⇒(v⇒w)");
    check("Implies(Implies(u, v), w)", //
        "(u⇒v)⇒w");
    check("Implies(u, v && w)", //
        "u⇒v&&w");
    check("Implies(u, Implies(v, w)) // FullForm", //
        "Implies(u, Implies(v, w))");
  }

  @Test
  public void testPrefixPostfixAreDisplayWrappers() {
    check("Head(Prefix(g(u)))", //
        "Prefix");
    check("Head(Postfix(g(u), \"'\"))", //
        "Postfix");
    check("InputForm(Postfix(g(u)))", //
        "Postfix(g(u))");
    check("Postfix(g(u+v))", //
        "u+v // g");
    check("Prefix(g(u), \"~~\")", //
        "~~u");
    check("Prefix(g(u+v), \"%\", 400)", //
        "%(u+v)");
    // without a precedence a sum is put in parentheses, except in front of //
    check("Prefix(g(u+v))", //
        "g @ (u+v)");
    check("Postfix(g(u+v), \"'\")", //
        "(u+v)'");
    // no single operand
    check("Prefix(g(u, v))", //
        "Prefix(g(u,v))");
  }

  @Test
  public void testPrecedenceForm() {
    // Times precedence == 400
    check("Times(b, PrecedenceForm(3*A ,400))", //
        "b*(3*A)");
    check("Times(b, PrecedenceForm(3*A ,401))", //
        "b*3*A");

    check("Times(b, PrecedenceForm(A ,400))", //
        "b*(A)");
    check("Times(b, PrecedenceForm(A ,401))", //
        "b*A");
    check("Times(b, PrecedenceForm(A ,399))", //
        "b*(A)");

    check("a+PrecedenceForm(b*c, 10)", //
        "a+(b*c)");

    check("s=Infix(f(a,b), \"|>\")", //
        "a|>b");
    check("PrecedenceForm(s, 350)+y", //
        "y+a|>b");
    check("PrecedenceForm(s, 350)*y", //
        "y*(a|>b)");

    check("PrecedenceForm(s, 500)+y", //
        "y+a|>b");
    check("PrecedenceForm(s, 500)*y", //
        "y*a|>b");

    check("PrecedenceForm(s, 1)+y", //
        "y+(a|>b)");
    check("PrecedenceForm(s, 1)*y", //
        "y*(a|>b)");
  }

  @Test
  public void testPreFix() {
    check("PreFix(f(x))", //
        "f @ x");
    check("PreFix(f(x), \"$-$\")", //
        "$-$x");
  }


  @Test
  public void testPostFix() {
    check("PostFix(f(x))", //
        "x // f");
    check("PostFix(f(x), \"$+$\")", //
        "x$+$");
  }

  @Override
  public void setUp() {
    super.setUp();
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    }
  }

  /**
   * <code>Grid, Pane, TableForm</code> are display wrappers: they survive evaluation and only the
   * printed representation changes. Evaluating them repeatedly in one session must keep returning
   * the same result.
   */
  @Test
  public void testCases() {
    check("Grid({{a, b}, {c, d}})", "Grid({{a,b},{c,d}})");
    check("Grid({{a, b}, {c, d}}); Grid({a, b, c})", "Grid({a,b,c})");
    // OutputForm prints strings without the surrounding quotes
    check(
        "Grid({{a, b}, {c, d}}); Grid({a, b, c}); Grid({{\"first\", \"second\", \"third\"},{a},{1, 2, 3}})",
        "Grid({{first,second,third},{a},{1,2,3}})");
    check(
        "Grid({{a, b}, {c, d}}); Grid({a, b, c}); Grid({{\"first\", \"second\", \"third\"},{a},{1, 2, 3}}); Grid({\"This is a long title\", {\"first\", \"second\", \"third\"},{a},{1, 2, 3}})",
        "Grid({This is a long title,{first,second,third},{a},{1,2,3}})");
    // ... InputForm keeps them, so the grid can be read back
    check("InputForm(Grid({{\"first\", \"second\", \"third\"},{a},{1, 2, 3}}))",
        "Grid({{\"first\",\"second\",\"third\"},{a},{1,2,3}})");
    check("Pane(37!)", "Pane(13763753091226345046315979581580902400000000)");
    check("Pane(37!); {{Pane(a,3), Pane(expt, 3)}}//TableForm//TeXForm",
        "\\begin{array}{cc}\n a & expt \\\\\n\\end{array}");
    // the delayed rule is held, so the option value stays unevaluated
    check("Grid({{a,bc},{d,e}}, ColumnAlignments:>Symbol(\"Rig\"<>\"ht\"))",
        "Grid({{a,bc},{d,e}},ColumnAlignments:>Symbol(Rig<>ht))");
    // Grid is set as an array. ColumnAlignments is not a Wolfram option and is ignored; the
    // Alignment option is the one that moves the columns.
    check(
        "Grid({{a,bc},{d,e}}, ColumnAlignments:>Symbol(\"Rig\"<>\"ht\")); TeXForm@Grid({{a,bc},{d,e}}, ColumnAlignments->Left)",
        "\\begin{array}{cc}\n a & bc \\\\\n d & e \\\\\n\\end{array}");
    check(
        "Grid({{a,bc},{d,e}}, ColumnAlignments:>Symbol(\"Rig\"<>\"ht\")); TeXForm@Grid({{a,bc},{d,e}}, ColumnAlignments->Left); TeXForm(TableForm({{a,b},{c,d}}))",
        "\\begin{array}{cc}\n a & b \\\\\n c & d \\\\\n\\end{array}");
  }

  /**
   * <code>Overlay</code> composites graphics; an overlay of anything else is inert and has to keep
   * printing as itself rather than being swallowed by the graphics converter.
   */
  @Test
  public void testOverlayOfPlainExpressionsStaysInert() {
    check("Overlay({1, 2, 3})", "Overlay({1,2,3})");
    check("Overlay({1, 2, 3}); Overlay({a, b}, {2}, None)", "Overlay({a,b},{2},None)");
    check("Overlay({1, 2, 3}); Overlay({a, b}, {2}, None); Overlay(x)", "Overlay(x)");
  }

  /** <code>TableForm</code> stays in the expression tree - only its printed form is a table. */
  @Test
  public void testTableFormIsADisplayWrapper() {
    check("Head(TableForm({{a,b},{c,d}}))", "TableForm");
    check("FullForm(TableForm({{a,b},{c,d}}))", "TableForm(List(List(a, b), List(c, d)))");
    check("TableForm({{a,b},{c,d}})", " a  b \n c  d ");
  }

  /**
   * A number rendered in scientific notation (<code>1.5*10^30</code>) is a <code>Times</code>
   * expression, not an atom, so it needs parentheses under every operator that binds tighter than
   * <code>Times</code>. Printed without them, <code>Power(2.0, 1.5*10^30)</code> came out as
   * <code>2.0^1.500000000000000*10^30</code>, which reads back as <code>(2.0^1.5)*10^30</code> - a
   * different, finite value.
   */
  /** The imaginary unit goes last for arbitrary-precision numbers as for machine numbers. */
  @Test
  public void testDoubleComplexReImIArbitraryPrecision() throws java.io.IOException {
    ExprEvaluator evaluator = new ExprEvaluator();
    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, false);

    IExpr machine = evaluator.eval("N(5/4-7/2*I)");
    StringBuilder buf = new StringBuilder();
    outputFormFactory.convertDoubleComplexReImI(buf, (IComplexNum) machine, Integer.MIN_VALUE,
        false);
    assertEquals(buf.toString(), "1.25-3.5*I");

    IExpr arbitrary = evaluator.eval("N(5/4-7/2*I, 20)");
    buf = new StringBuilder();
    outputFormFactory.convertDoubleComplexReImI(buf, (IComplexNum) arbitrary, Integer.MIN_VALUE,
        false);
    assertEquals(buf.toString(), "1.25-3.5*I");
  }

  @Test
  public void testScientificNotationIsParenthesizedUnderPower() {
    ExprEvaluator evaluator = new ExprEvaluator();
    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, false);

    // the exponent is a single number, however many operators its printed form takes; the power
    // itself is beyond any number and evaluates to Overflow(), so it is built unevaluated
    IExpr exponent = F.Power(F.num(2.0), evaluator.eval("1.5`16*^30"));
    assertEquals(exponent.fullFormString(), "Power(2.0`, 1.5`16*^30)");
    assertEquals(outputFormFactory.toString(exponent), "2.0^(1.500000000000000*10^30)");

    // and the same in the base, where dropping them would read as 1.5*(10^30^2)
    IExpr base = F.Power(evaluator.eval("1.5`16*^30"), F.C2);
    assertEquals(outputFormFactory.toString(base), "(1.500000000000000*10^30)^2");

    // Times and Plus bind no tighter than the printed product, and the top level binds nothing,
    // so none of those gain parentheses
    assertEquals(outputFormFactory.toString(evaluator.eval("x*1.5`16*^30")),
        "1.500000000000000*10^30*x");
    assertEquals(outputFormFactory.toString(evaluator.eval("x+1.5`16*^30")),
        "1.500000000000000*10^30+x");
    assertEquals(outputFormFactory.toString(evaluator.eval("1.5`16*^30")),
        "1.500000000000000*10^30");
  }

  /**
   * A summand whose machine-number coefficient prints as <code>0.0</code> keeps its
   * <code>+</code>. Evaluation removes <code>0.0*y</code>, so this shows with held or unevaluated
   * sums: without the fix <code>Hold(x+0.0*y)</code> printed as <code>Hold(x0.0*y)</code>, which
   * reads back as the variable <code>x0</code> times <code>0.0*y</code>.
   */
  @Test
  public void testHeldSubtractionOfNumber() {
    // Times(-1, b) of a held a - b with a number b prints as a subtraction
    check("{With({a = -7, b = 0}, ToString(HoldForm(a - b))), "
        + "With({a = 2.5, b = -0.5}, ToString(HoldForm(a - b))), "
        + "With({a = u, b = 5}, ToString(HoldForm(a - b)))}", //
        "{-7-0,2.5-(-0.5),u-5}");
    // and of a multiple of a number
    check("{ToString(HoldForm(u - 3*I)), ToString(HoldForm(u - 3*I), InputForm), "
        + "ToString(HoldForm(u - 1/2*I)), ToString(HoldForm(u + 1/2*I))}", //
        "{u-3*I,HoldForm(u - 3*I),u-(1/2)*I,u+(1/2)*I}");
  }

  @Test
  public void testZeroCoefficientKeepsPlusIssue1597() {
    check("Hold(x+0.0*y)", //
        "Hold(x+0.0*y)");
    check("Hold(0.0*x+0.0*y+0.0*z)", //
        "Hold(0.0*x+0.0*y+0.0*z)");
    // a small coefficient prints with its value
    check("Hold(x+1.0*^-200*y)", //
        "Hold(x+1.*10^-200*y)");
    check("InputForm(Hold(x+0.0*y))", //
        "Hold(x + 0.0`*y)");
    // the printed form reads back as the same expression
    check("ToExpression(ToString(Hold(x+0.0*y)))", //
        "Hold(x+0.0*y)");
    // a non-zero coefficient was never affected
    check("Hold(x+2.0*y)", //
        "Hold(x+2.0*y)");

    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, false);
    ISymbol x = F.Dummy("x");
    ISymbol y = F.Dummy("y");
    // a tiny negative coefficient prints with its value and its sign
    assertEquals(outputFormFactory.toString(F.Plus(x, F.Times(F.num(-1.0E-200), y))),
        "x-1.0E-200*y");
    // a bare negative summand, in an unsorted Plus as the parser builds it
    IASTAppendable plus = F.PlusAlloc();
    plus.append(x);
    plus.append(F.num(-1.0E-200));
    assertEquals(outputFormFactory.toString(plus), "x-1.0E-200");

    // the input form keeps the - of a tiny negative coefficient, which separates the summand
    OutputFormFactory inputFormFactory = OutputFormFactory.get(true, false);
    inputFormFactory.setInputForm(true);
    assertEquals(inputFormFactory.toString(F.Plus(x, F.Times(F.num(-1.0E-200), y))),
        "x-1.0`*^-200*y");
  }
}
