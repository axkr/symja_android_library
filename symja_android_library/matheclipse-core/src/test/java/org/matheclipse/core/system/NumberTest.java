package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.BigFractionSym;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.FractionSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;

public class NumberTest extends ExprEvaluatorTestCase {

  @Test
  public void testComplexNum() {
    // test for Android bug:
    // https://github.com/tranleduy2000/symja_android_library/commit/2f03d0b6c8095c2c71b1f56c8e5fc5f0b30f927d
    // 3802951800684688204490109616127/1267650600228229401496703205376
    IFraction f = AbstractFractionSym.valueOf(new BigInteger("3802951800684688204490109616127"),
        new BigInteger("1267650600228229401496703205376"));
    ComplexNum cn = f.complexNumValue();
    assertEquals(cn.toString(), "(3.0)");
    // 2535301200456458802993406410751/1267650600228229401496703205376
    f = AbstractFractionSym.valueOf(new BigInteger("2535301200456458802993406410751"),
        new BigInteger("1267650600228229401496703205376"));
    cn = f.complexNumValue();
    assertEquals(cn.toString(), "(2.0)");
  }

  @Test
  public void testPower() {
    IFraction f = AbstractFractionSym.valueOf(2, 3);

    assertEquals(f.powerRational(-2).toString(), "9/4");

    IFraction f0 = AbstractFractionSym.valueOf(5, 14);
    assertEquals(f0.powerRational(2).toString(), "25/196");
  }

  @Test
  public void testApcomplexIntegerPower() {
    // an integer exponent multiplies: the square of an imaginary number is real and its cube
    // imaginary, without rounding noise in the other part
    check("w = N(I*(1/3 + Sqrt(2)), 120); {Head(w^2), Im(w^2), Re(w^3), Head(w^(-2)), Im(w^(-2))}", //
        "{Real,0.0,0,Real,0.0}");
    check("N(w^2, 30)", //
        "-3.05392015269317447697890359392");
  }

  /**
   * Format a double value with a <code>java.text.DecimalFormat</code> object.
   *
   * <p>
   * See: <a href="https://docs.oracle.com/javase/tutorial/java/data/numberformat.html">numberformat
   * article</a>
   */
  @Test
  public void testNumberFormat() {
    StringBuilder buf = new StringBuilder();
    try {
      // DecimalFormatSymbols otherSymbols = new DecimalFormatSymbols(Locale.US);
      // DecimalFormat decimalFormat = new DecimalFormat("0.0####", otherSymbols);
      OutputFormFactory factory = OutputFormFactory.get(true, false, 5, 7);

      IExpr expr = F.num("12345.123456789");
      if (!factory.convert(buf, expr)) {
        fail();
      }
    } catch (RuntimeException rex) {
      rex.printStackTrace();
      fail("NumberTest.testNumberFormat() failed");
    }
    assertEquals(buf.toString(), "12345.12");
  }

  @Test
  public void testDoubleFormat() {
    double a = 1.3;
    double b = 1.0;
    double result = a - b;

    assertEquals("0.30000000000000004", Double.toString(result));
    // prints 0.30000000000000004
    // System.out.println(result);

    DecimalFormatSymbols otherSymbols = new DecimalFormatSymbols(Locale.US);
    DecimalFormat decimalFormat = new DecimalFormat("0.0####", otherSymbols);
    assertEquals("0.3", decimalFormat.format(result));
    // prints 0.3
    // System.out.println(decimalFormat.format(result));
  }

  @Test
  public void testApfloatRounding() {
    int precision = 30;
    ApfloatNum num = (ApfloatNum) ApfloatNum.valueOf("3.306158858189456", precision)
        .divide(ApfloatNum.valueOf("0.01", precision));
    IInteger round = num.roundExpr();
    assertEquals(round.toString(), "331");
  }

  @Test
  public void testApfloatRounding2() {
    int precision = 30;
    ApfloatNum num = (ApfloatNum) ApfloatNum.valueOf("3.304158858189456", precision)
        .divide(ApfloatNum.valueOf("0.01", precision));
    IInteger round = num.roundExpr();
    assertEquals(round.toString(), "330");
  }

  @Test
  public void testFractionSymToDouble() {
    // (102/100)^181
    String input = "(102/100)^181";
    ExprEvaluator exprEvaluator = new ExprEvaluator();
    IExpr result = exprEvaluator.eval(input);
    assertInstanceOf(BigFractionSym.class, result);
    assertEquals(result.evalf(), 36.027247984128934, 1E-8);
    assertEquals(((BigFractionSym) result).complexNumValue().getRealPart(), 36.027247984128934,
        1E-8);
  }

  @Test
  public void testFractionSymToDouble2() {
    String input = "N[140^(769/500)]";
    ExprEvaluator exprEvaluator = new ExprEvaluator();
    IExpr result = exprEvaluator.eval(input);
    assertEquals(result.toString(), "1998.688");
    assertEquals(result.evalf(), 1998.6876036465665, 1E-8);
  }

  @Test
  public void testFractionSymToDouble3() {
    String input = "N[140^(1538/1000)]";
    ExprEvaluator exprEvaluator = new ExprEvaluator();
    IExpr result = exprEvaluator.eval(input);
    assertEquals(result.toString(), "1998.688");
    assertEquals(result.evalf(), 1998.6876036465665, 1E-8);
  }

  @Test
  public void testFractionValueOfReducedBigIntegers() {
    // 79100000000000000000000/2000000000000000000000 cancels down to 791/20: the FractionSym which
    // valueOf(long, long) gives for 791/20, equal to it in both directions
    IFraction reduced = AbstractFractionSym.valueOf(new BigInteger("79100000000000000000000"),
        new BigInteger("2000000000000000000000"));
    IFraction typed = AbstractFractionSym.valueOf(791, 20);
    assertInstanceOf(FractionSym.class, reduced);
    assertEquals(typed, reduced);
    assertEquals(reduced, typed);

    // the sign of a negative denominator moves to the numerator
    reduced = AbstractFractionSym.valueOf(new BigInteger("79100000000000000000000"),
        new BigInteger("-2000000000000000000000"));
    assertInstanceOf(FractionSym.class, reduced);
    assertEquals(AbstractFractionSym.valueOf(-791, 20), reduced);

    // the int range decides: 2147483647/3 and 1/2147483647 are a FractionSym ...
    reduced = AbstractFractionSym.valueOf(new BigInteger("214748364700000000000000000000"),
        new BigInteger("300000000000000000000"));
    assertInstanceOf(FractionSym.class, reduced);
    assertEquals("2147483647/3", reduced.toString());
    reduced = AbstractFractionSym.valueOf(new BigInteger("100000000000000000000"),
        new BigInteger("214748364700000000000000000000"));
    assertInstanceOf(FractionSym.class, reduced);
    assertEquals("1/2147483647", reduced.toString());

    // ... 2147483648/3 and 1/2147483648 stay a BigFractionSym, as valueOf(long, long) leaves them
    reduced = AbstractFractionSym.valueOf(new BigInteger("214748364800000000000000000000"),
        new BigInteger("300000000000000000000"));
    assertInstanceOf(BigFractionSym.class, reduced);
    assertEquals(AbstractFractionSym.valueOf(2147483648L, 3L), reduced);
    reduced = AbstractFractionSym.valueOf(new BigInteger("100000000000000000000"),
        new BigInteger("214748364800000000000000000000"));
    assertInstanceOf(BigFractionSym.class, reduced);
    assertEquals(AbstractFractionSym.valueOf(1L, 2147483648L), reduced);
  }

  @Test
  public void testSameQReducedBigQuotient() {
    // the quotient of the big integers is 791/20, the same number as 791/20 typed in, whichever
    // side of the comparison it is on
    check("(791*10^20)/(20*10^20) === 791/20", //
        "True");
    check("791/20 === (791*10^20)/(20*10^20)", //
        "True");
    check("(791*10^20)/(20*10^20) == 791/20", //
        "True");
    check("(791*10^20)/(20*10^20) != 791/20", //
        "False");
    check("(791*10^20)/(-20*10^20) === -791/20", //
        "True");
    check("395500000000000/10^13 === 791/20", //
        "True");
    check("Round(791/20, 10^-15) === 791/20", //
        "True");

    // one element for the list functions
    check("DeleteDuplicates({(791*10^20)/(20*10^20), 791/20})", //
        "{791/20}");
    check("Tally({791/20, (791*10^20)/(20*10^20)})", //
        "{{791/20,2}}");
    check("DuplicateFreeQ({791/20, (791*10^20)/(20*10^20)})", //
        "False");
    check("Count({791/20}, (791*10^20)/(20*10^20))", //
        "1");
    check("MemberQ({(791*10^20)/(20*10^20)}, 791/20)", //
        "True");

    // up to the bounds of the int range; beyond them both sides are a BigFractionSym
    check("(2147483647*10^20)/(3*10^20) === 2147483647/3", //
        "True");
    check("(-2147483647*10^20)/(3*10^20) === -2147483647/3", //
        "True");
    check("10^20/(2147483647*10^20) === 1/2147483647", //
        "True");
    check("(2147483648*10^20)/(3*10^20) === 2147483648/3", //
        "True");
    check("(-2147483648*10^20)/(3*10^20) === -2147483648/3", //
        "True");
    check("10^20/(2147483648*10^20) === 1/2147483648", //
        "True");
  }

  @Test
  public void testApfloatNumToString() {
    ApfloatNum apfloatNum = ApfloatNum.valueOf(new Apfloat("-1.44224957030740838"));
    OutputFormFactory outputFormFactory = OutputFormFactory.get(true, true, false, 3, 18);
    outputFormFactory.reset(true);
    StringBuilder buf = new StringBuilder();
    assertTrue(outputFormFactory.convert(buf, apfloatNum));
    assertEquals(buf.toString(), "-1.44224957030740838");
  }

  @Test
  public void testPrecisionOutOfConfigValue() {
    // Config.MAX_PRECISION_APFLOAT is 512 in ExprEvaluatorTestCase#setUp()
    assertTrue(Config.MAX_PRECISION_APFLOAT < 1000,
        "the 1001 digits requested below must exceed Config.MAX_PRECISION_APFLOAT="
            + Config.MAX_PRECISION_APFLOAT + ", otherwise nothing is truncated");
    boolean oldTruncate = Config.TRUNCATE_PRECISION_IN_N;
    try {
      Config.TRUNCATE_PRECISION_IN_N = true;
      // the 1001 requested digits are truncated to Config.MAX_PRECISION_APFLOAT == 512: an exact
      // zero has the accuracy 512 + $MaxExtraPrecision
      check("N(Simplify(-3858/3125+N(123456/100000,1001)),1001)", //
          "0.0*10^-562");
      check("Precision(N(Pi,1001))", //
          "512");

      // the truncation starts one digit above Config.MAX_PRECISION_APFLOAT, a request at or below
      // the limit is passed through unchanged
      check("Precision(N(Pi,513))", //
          "512");
      check("Precision(N(Pi,512))", //
          "512");
      check("Precision(N(Pi,511))", //
          "511");
      // The clamp target is pinned by Precision(): an over-bound request has the precision of the
      // bound, and not one digit less. SameQ, Equal and Subtract would NOT pin it, they
      // compare at the lower operand precision (N[1/3,20]===N[1/3,30] is True), so
      // N(Pi,1001)===N(Pi,511) is True and N(Pi,1001)-N(Pi,17) is 0.
      check("{Precision(N(Pi,1001)), Precision(N(Pi,1001))==Precision(N(Pi,511))}", //
          "{512,False}");
      check("N(Pi,1001)===N(Pi,512)", //
          "True");
      check("N(Pi,1001)===N(Pi,511)", //
          "True");
      check("N(Pi,512)===N(Pi,513)", //
          "True");
      // the clamped precision really is on the Apfloat, not only in Precision()'s bookkeeping
      assertEquals(512L, assertInstanceOf(ApfloatNum.class, evaluator.eval("N(Pi,1001)"))
          .apfloatValue().precision());
      check("StringLength(ToString(N(Pi,1001)))", //
          "513");
      check("StringTake(ToString(N(Pi,1001)),12)", //
          "3.1415926535");
      // one long number is cut into characters, as Mathematica shows Short[N[Pi, 300]]: about two
      // thirds from the front and one third from the back, <<k>> for the digits left out
      check("Short(N(Pi,1001))", //
          "3.141592653589793238462643383279502884<<456>>0119491298336733624");
      // the truncation is silent: Check() would return -1 if N::precgt had been emitted
      check("Precision(Check(N(Pi,1001),-1))", //
          "512");

      // the List/Association/Rule threading in N() truncates element by element, and so does the
      // second mapping site in evalN2() which only sees the List after symbolic evaluation
      check("Map(Precision,N({Pi,E},1001))", //
          "{512,512}");
      check("Map(Precision,N(<|a->Pi,b->E|>,1001))", //
          "<|a->512,b->512|>");
      check("Map(Precision,N(a->Pi,1001))", //
          "Infinity->512");
      check("Map(Precision,N(Table(Pi,{2}),1001))", //
          "{512,512}");
      check("Map(Precision,N({x,Pi},1001))", //
          "{Infinity,512}");
      // truncating an already truncated number is idempotent, and the truncation never invents
      // digits which the inner call didn't produce
      check("Precision(N(N(Pi,1001),1001))", //
          "512");
      check("Precision(N(N(Pi,50),1001))", //
          "50");
      check("N(N(Pi,1001),20)", //
          "3.1415926535897932385");
      // the argument shape doesn't matter: exact rational, complex, AST; a machine number stays one
      check("Precision(N(2/3,1001))", //
          "512");
      check("Precision(N(1.23456,1001))", //
          "16");
      check("Precision(N(Sqrt(-2),1001))", //
          "512");
      check("Precision(N(E^Pi,1001))", //
          "512");
      // the requested precision is Ceiling()ed before it is truncated, so the truncation starts at
      // a fractional request just above the limit
      check("Precision(N(Pi,1000.5))", //
          "512");
      check("Precision(N(Pi,2001/2))", //
          "512");
      check("Precision(N(Pi,512.5))", //
          "512");
      check("Precision(N(Pi,511.5))", //
          "511.5");
      check("Precision(N(Pi,Sqrt(2)*1000))", //
          "512");
      // the truncated result is a real number, not an unevaluated N(...)
      check("NumberQ(N(Pi,1001))", //
          "True");
      check("Head(N(Pi,1001))", //
          "Real");
      check("N(x,1001)", //
          "x");
      // N() restores the engine numeric mode, so the sibling fraction stays exact
      check("{Precision(N(Pi,1001)),2/3}", //
          "{512,2/3}");

      // the flag doesn't touch the lower bound: precision 0 gives a zero of accuracy
      // -Log10(Pi), a negative precision reports N::precsm and is raised to 0.
      // getMessageShortcut() has to be asserted immediately after its own check() -
      // EvalEngine#initInstance() nulls it at the start of the next evaluation.
      check("Accuracy(N(Pi,0))", //
          "-0.49714987269413385");
      check("N(Pi,-5)", //
          "0.0*10^1");
      assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut());
      // a second argument which isn't a real number is refused, the flag doesn't turn it into one
      check("N(Pi,1+I)", //
          "N(Pi,1+I)");
      assertEquals("precbd", evaluator.getEvalEngine().getMessageShortcut());
      // known limitation: the bound is tested on arg2.toIntDefault(), so a request which doesn't
      // fit an int collapses to Config.INVALID_INT and reports N::precsm instead of truncating.
      // 2147483646 is the largest request which is still truncated, Integer.MAX_VALUE is not.
      check("Precision(N(Pi,2147483646))", //
          "512");
      check("N(Pi,2147483647)", //
          "N(Pi,2147483647)");
      assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut(),
          "an int-overflowing precision must fall into the lower-bound branch");
      check("N(Pi,2^31)", //
          "N(Pi,2^31)");
      assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut());
      check("N(Pi,10^20)", //
          "N(Pi,10^20)");
      assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut());
      check("N(Pi,2^40)", //
          "N(Pi,2^40)");
      assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut());
      check("N(Pi,Infinity)", //
          "N(Pi,Infinity)");
      assertEquals("precbd", evaluator.getEvalEngine().getMessageShortcut());

      // the truncated precision is the precision of the value, also in sibling subexpressions
      check("Precision(N(Pi,1001)*1)", //
          "512");
    } finally {
      Config.TRUNCATE_PRECISION_IN_N = oldTruncate;
    }
  }

  @Test
  public void testPrecisionGreaterThanConfigValue() {
    // default: N() prints the N::precgt message and leaves the expression unevaluated
    assertFalse(Config.TRUNCATE_PRECISION_IN_N,
        "Config.TRUNCATE_PRECISION_IN_N must default to false - if this fails either the default "
            + "changed or testPrecisionOutOfConfigValue() didn't restore it");
    assertTrue(Config.MAX_PRECISION_APFLOAT < 1000,
        "the 1001 digits requested below must exceed Config.MAX_PRECISION_APFLOAT="
            + Config.MAX_PRECISION_APFLOAT + ", otherwise N() doesn't report N::precgt");
    check("N(Pi,1001)", //
        "N(Pi,1001)");
    assertEquals("precgt", evaluator.getEvalEngine().getMessageShortcut(),
        "an over-bound precision must report N::precgt, not N::precsm");
    // the mirror of the truncating test's headline assertion: Precision() of the unevaluated N()
    check("Precision(N(Pi,1001))", //
        "Infinity");
    check("N(Pi,1001)===N(Pi,512)", //
        "False");
    // one digit above the limit is already refused, the limit itself still evaluates - the same
    // boundary after the Ceiling() of a fractional request
    check("N(Pi,513)", //
        "N(Pi,513)");
    check("Precision(N(Pi,512))", //
        "512");
    check("N(Pi,512.5)", //
        "N(Pi,512.5)");
    check("Precision(N(Pi,511.5))", //
        "511.5");
    // Check() returns its second argument, so the N::precgt message really was emitted
    check("Check(N(Pi,1001),\"msg\")", //
        "msg");

    // whatever the first argument looks like, the call comes back unevaluated
    check("N(1.23456,1001)", //
        "N(1.23456,1001)");
    check("N(2/3,1001)", //
        "N(2/3,1001)");
    check("N(x,1001)", //
        "N(x,1001)");
    // the List/Rule threading happens before the precision is validated, so every element refuses
    check("N({Pi,E},1001)", //
        "{N(Pi,1001),N(E,1001)}");
    check("Map(Precision,N({Pi,E},1001))", //
        "{Infinity,Infinity}");
    check("N(a->Pi,1001)", //
        "N(a,1001)->N(Pi,1001)");
    check("N(Simplify(-3858/3125+N(1.23456,1001)),1001)", //
        "N(Simplify(-3858/3125+N(1.23456,1001)),1001)");
    // no number is produced at all - contrast with the 517 characters of the truncated result
    check("StringLength(ToString(N(Pi,1001)))", //
        "10");
    check("Short(N(Pi,1001))", //
        "N(Pi,1001)");
    check("Head(N(Pi,1001))", //
        "N");
    check("NumberQ(N(Pi,1001))", //
        "False");

    // the lower bound is unchanged by this feature
    check("Precision(N(Pi,0))", //
        "0");
    check("Precision(N(Pi,-5))", //
        "0");
    check("N(Pi,2147483646)", //
        "N(Pi,2147483646)");
    assertEquals("precgt", evaluator.getEvalEngine().getMessageShortcut());
    check("N(Pi,10^20)", //
        "N(Pi,10^20)");
    assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut(),
        "the int-overflowing precision reports N::precsm with the flag off too");
  }

  /** The expected values were calculated with mpmath. */
  private static void assertClose(String expectedReal, String expectedImaginary, IExpr actual) {
    Apcomplex expected =
        new Apcomplex(new Apfloat(expectedReal, 40), new Apfloat(expectedImaginary, 40));
    Apcomplex difference = ((INumber) actual).apcomplexValue().subtract(expected);
    assertTrue(ApcomplexMath.abs(difference).compareTo(new Apfloat("1e-28")) < 0,
        "expected " + expected + " but was " + actual);
  }

  @Test
  public void testReciprocalTrigApfloatNum() {
    ApfloatNum x = ApfloatNum.valueOf(new Apfloat("2.5", 30));
    assertClose("-1.33864812830415136021088702399024513004059", "0", x.cot());
    assertClose("-1.24821565146881783090643327407488299157829", "0", x.sec());
    assertClose("1.67092154555867992794667687039599880135105", "0", x.csc());
    assertClose("1.01356730981260846219203980180602556844858", "0", x.coth());
    assertClose("0.163071231929977826043195139320894767452351", "0", x.sech());
    assertClose("0.165283669855095564578652155098521114710007", "0", x.csch());
    assertClose("0.380506377112364886303587916810433104497406", "0", x.acot());
    assertClose("1.15927948072740859984658379402241583724288", "0", x.asec());
    assertClose("0.411516846067488019384737897617335604855701", "0", x.acsc());
    assertClose("0.423648930193601806855053753260327012494797", "0", x.acoth());
    assertClose("0.390035319770715276080163379883629644959705", "0", x.acsch());
    assertInstanceOf(ApfloatNum.class, x.cot());
    ApfloatNum third = ApfloatNum.valueOf(new Apfloat(1, 30).divide(new Apfloat(3, 30)));
    assertClose("1.76274717403908605046521864995958461805632", "0", third.asech());
    // complex where the function of a real argument is not real
    assertClose("0", "1.76274717403908605046521864995958461805632", third.asec());
    assertClose("0.34657359027997265470861606072908828403775",
        "-1.57079632679489661923132169163975144209858", third.acoth());
    assertClose("0", "1.15927948072740859984658379402241583724288", x.asech());
    // poles
    ApfloatNum zero = ApfloatNum.valueOf(new Apfloat(0));
    assertEquals(F.CComplexInfinity, zero.cot());
    assertEquals(F.CComplexInfinity, zero.csc());
    assertEquals(F.CComplexInfinity, zero.coth());
    assertEquals(F.CComplexInfinity, zero.csch());
    assertEquals(F.CComplexInfinity, zero.asec());
    assertEquals(F.CComplexInfinity, zero.acsc());
    assertEquals(F.CComplexInfinity, zero.acsch());
    assertEquals(S.Indeterminate, zero.asech());
  }

  @Test
  public void testReciprocalTrigApcomplexNum() {
    ApcomplexNum z = ApcomplexNum.valueOf(new Apcomplex(new Apfloat("0.5", 30), new Apfloat(1, 30)));
    assertClose("0.261172821133439187473697849087165974549693",
        "-1.12569224807059883019500857231964015543907", z.cot());
    assertClose("0.629485781359569554328159123381701857571619",
        "0.261904347488437633859126026134836275548645", z.sec());
    assertClose("0.459228271084788721662816074692450589835397",
        "-0.64020496704646348267016091998451863347132", z.csc());
    assertClose("0.599828866643342290068370358510918284512372",
        "-0.464110186344714939232521099036726273823637", z.coth());
    assertClose("1.08126832311555084753651176025030253627021",
        "-0.778194035118073232807267948161101312912095", z.sech());
    assertClose("0.287408174140753481448070428383036416612304",
        "-0.968610889043278923649599803102960088829516", z.csch());
    assertClose("0.66290883183401623252961960521423781559222",
        "-0.708303336014054020062383654468281633897051", z.acot());
    assertClose("1.25957052955013552390485015766575599054792",
        "0.763884345953711045406919441806476410345603", z.asec());
    assertClose("0.311225797244761095326471533973995451550666",
        "-0.763884345953711045406919441806476410345603", z.acsc());
    assertClose("0.238877861256859090363182027084782741319917",
        "-0.723220666124067592099983421237940208262707", z.acoth());
    assertClose("0.763884345953711045406919441806476410345603",
        "-1.25957052955013552390485015766575599054792", z.asech());
    assertClose("0.53321829058411214108324400278040499274759",
        "-0.77308635671950473342021856983828475662614", z.acsch());
    ApcomplexNum zero = ApcomplexNum.valueOf(Apcomplex.ZERO);
    assertEquals(F.CComplexInfinity, zero.cot());
    assertEquals(F.CComplexInfinity, zero.csch());
    assertEquals(F.CComplexInfinity, zero.asec());
    assertEquals(S.Indeterminate, zero.asech());
  }

  @Test
  public void testReciprocalTrigDefault() {
    // other expressions evaluate the built-in function
    assertEquals("1", F.CPiQuarter.cot().toString());
    assertEquals("Sec(x)", F.x.sec().toString());
    assertEquals("Pi/2", F.C0.acot().toString());
    assertEquals("ArcCsch(x)", F.x.acsch().toString());
  }
}
