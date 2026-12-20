package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Significance arithmetic of arbitrary precision numbers: real-valued precision marks, the errors
 * of sums and products, zeros with an accuracy, <code>N</code> with a real precision, and the
 * precision of function values from the condition numbers of the functions.
 */
public class SignificanceArithmeticTest extends ExprEvaluatorTestCase {

  @Test
  public void testRealPrecisionMark() {
    check("Precision(2.25`7.3)", //
        "7.3");
    check("InputForm(2.25`7.3)", //
        "2.25`7.3");
    // the accuracy 12 of 0.5 is the precision 12 + log10(0.5)
    check("Precision(0.5``12)", //
        "11.69897");
    // the accuracy 10 of 3.75 is 10 - log10(3.75)
    check("Accuracy(3.75`10)", //
        "9.42597");
  }

  @Test
  public void testPlusAddsAbsoluteErrors() {
    // the accuracies 19.9031 and 14.3233 give the accuracy 14.3233 of 6
    check("Precision(1.25`20 + 4.75`15)", //
        "15.10146");
    // the exact 6 cancels all digits: a zero with the accuracy of the sum
    check("InputForm((1.25`20 + 4.75`15) - 6)", //
        "0``14.3233");
    check("InputForm(1.75`20 - 1.75`20)", //
        "0``19.4559");
    check("Accuracy(1.75`20 - 1.75`20)", //
        "19.45593");
    check("Precision(1.75`20 - 1.75`20)", //
        "0");
    // a machine number counts as exact: the absolute error of N(Pi,30) next to 4.64...
    check("Precision(1.5 + N(Pi,30))", //
        "30.16951715139201");
  }

  @Test
  public void testTimesAddsRelativeErrors() {
    check("Precision(2.5`12 * 3.5`14)", //
        "11.99568");
    check("Precision(2.5`20^3)", //
        "19.52288");
  }

  @Test
  public void testZeroWithAccuracy() {
    check("InputForm(0``12)", //
        "0``12");
    check("Accuracy(0``12)", //
        "12.0");
  }

  @Test
  public void testNRealPrecision() {
    check("Precision(N(E, 25.5))", //
        "25.5");
    // N doesn't raise the precision of a number
    check("Precision(N(2.5`10, 30))", //
        "10");
  }

  @Test
  public void testNOfExactExpressionKeepsPrecision() {
    // the working digits of a difference of nearly equal values are no errors of the exact input
    check("Precision(N(GammaRegularized(4,2,3), 40))", //
        "40");
    check("Precision(N(Sqrt(7)-2645751311/10^9, 30))", //
        "30");
    check("Precision(N(LerchPhi(-1,3,7/2), 25))", //
        "25");
  }

  @Test
  public void testConditionNumbers() {
    // Sqrt halves the relative error
    check("Precision(Sqrt(2.75`25))", //
        "25.30103");
    check("InputForm(Sqrt(2.75`25))", //
        "1.658312395177699924557466`25.301");
    // the condition number of Exp is |x|
    check("Precision(Exp(3.25`20))", //
        "19.48812");
    // the condition number of Log is 1/|Log(x)|
    check("Precision(Log(5.5`20))", //
        "20.23166");
    check("Precision(Log(2, 6.5`20))", //
        "20.27226");
    // |x*Cot(x)|, |x*Tan(x)|, |x*(1+Tan(x)^2)/Tan(x)|
    check("Precision(Sin(0.75`20))", //
        "20.09417");
    check("Precision(Cos(0.75`20))", //
        "20.15571");
    check("Precision(Tan(0.75`20))", //
        "19.82282");
    check("Precision(Sec(0.75`20))", //
        "20.15571");
    // the cosine next to its zero loses digits
    check("Precision(Cos(1.5707963`20))", //
        "12.23193");
    check("Precision(ArcSin(0.25`20))", //
        "19.99062");
    check("Precision(ArcTan(2.5`20))", //
        "20.53805");
    check("Precision(ArcCot(2.5`20))", //
        "20.04276");
  }

  @Test
  public void testFunctionWithoutConditionNumbers() {
    // the value gets the precision of the argument
    check("Precision(LaguerreL(7, 0, 2.5`20))", //
        "20");
  }

  @Test
  public void testHyperbolicConditionNumbers() {
    // |x*Coth(x)| and |x*Tanh(x)|
    check("Precision(Sinh(0.4`20))", //
        "19.97767");
    check("Precision(Cosh(2.5`20))", //
        "19.60791");
    check("Precision(Sech(0.7`20))", //
        "20.3736");
    check("Precision(Csch(2.5`20))", //
        "19.59621");
    // below 1 as Sinh/Cosh, above 1 as |2*x/Sinh(2*x)|: a large argument gains digits
    check("Precision(Tanh(0.6`20))", //
        "19.8418");
    check("Precision(Tanh(30.0`20))", //
        "43.97849");
    check("Precision(Coth(2.5`20))", //
        "21.17145");
    check("Precision(ArcSinh(0.6`20))", //
        "20.0436");
    check("Precision(ArcCosh(3.5`20))", //
        "20.2659");
    check("Precision(ArcTanh(0.95`20))", //
        "19.27415");
    check("Precision(ArcCoth(2.5`20))", //
        "19.94923");
    check("Precision(ArcSech(0.6`20))", //
        "19.94393");
    check("Precision(ArcCsch(0.6`20))", //
        "20.17527");
    // beyond the range of a double value
    check("Accuracy(Sinh(2000.0`3))", //
        "-868.589");
  }

  @Test
  public void testZeroArgumentAndDomainEnds() {
    // a zero has no relative error: the change of the function within its error
    check("Accuracy(Sin(0``15))", //
        "15.0");
    check("Accuracy(Tanh(0``15))", //
        "15.0");
    // the cosine changes to the second order only
    check("Precision(Cos(0``15))", //
        "30.30103");
    check("Precision(Sech(0``15))", //
        "30.30103");
    // at the end of the domain the change is Sqrt(2*10^-16)
    check("Accuracy(ArcCos(1.0`16))", //
        "7.84949");
    check("Accuracy(ArcCosh(1.0`16))", //
        "7.84949");
    check("Precision(ArcSin(0.99999`16))", //
        "13.8454");
  }

  @Test
  public void testPolesAndBounds() {
    // not one digit is known next to a pole
    check("Cot(3.14159`4)", //
        "ComplexInfinity");
    check("Coth(0``12)", //
        "ComplexInfinity");
    check("Csch(0``12)", //
        "ComplexInfinity");
    check("Csch(0.0)", //
        "ComplexInfinity");
    // the error of a bounded function is bounded too
    check("Accuracy(Cos(1.0`15*10^25))", //
        "0.0");
  }

  @Test
  public void testInexactZeroInPlusAndTimes() {
    check("Precision(2.5`15 + 0``8)", //
        "8.39794");
    check("Precision(0``8 + 3)", //
        "8.47712");
    check("Accuracy(0``8 + 0``12)", //
        "7.99996");
    // the error of the zero times the other factors
    check("Accuracy(2.5`15 * 0``8)", //
        "7.60206");
    check("Accuracy(3*0``8)", //
        "7.52288");
    check("Accuracy(0``8*0``12)", //
        "20.0");
    // the exact zero gives the exact zero, a machine number the machine zero
    check("0*2.5`15*3.5`20", //
        "0");
    check("0*0``8", //
        "0");
    check("0*2.5", //
        "0.0");
    // a low precision stays an arbitrary precision: 2 isn't made a machine number
    check("Precision(1.5`5 + 2)", //
        "5.36798");
  }

  @Test
  public void testPowersOfInexactZero() {
    // below 10^-20, so the square root is below 10^-10
    check("InputForm(Sqrt(0``20))", //
        "0``10");
    check("InputForm((0``10)^2)", //
        "0``20");
  }

  @Test
  public void testInexactZeroNextToSymbols() {
    // kept as the error bound of the sum
    check("InputForm(x + 0``10)", //
        "0``10 + x");
    check("InputForm(x + 0``10 + 0)", //
        "0``10 + x");
    // with a number it adds its error
    check("InputForm(2 + 0``10 + x)", //
        "2`10.301 + x");
  }

  @Test
  public void testMachineZeroProducts() {
    // 10.0^400 is an arbitrary precision number of 52 bits: the exact zero times it is exact
    check("0 * 10.0^400", //
        "0");
    check("0.0 * 2.5`20", //
        "0.0");
    check("0 * I * 2.5`15", //
        "0");
  }

  @Test
  public void testNLowersToTheRequestedPrecision() {
    check("Precision(N(1.5`40, 20))", //
        "20");
    // a precision of the numbers set, which is above the one of the evaluation, stays: Sin of a
    // number of the precision 35 keeps about 4 digits
    check("Precision(SetAccuracy(Sin(10^30), 5))", //
        "3.95658");
  }

  @Test
  public void testSetAccuracyOfComplexNumbers() {
    // the real part is below the accuracy 3
    check("InputForm(SetAccuracy(0.0001 + I, 3))", //
        "0``3.15051+I*1`3.15051");
  }

  @Test
  public void testInexactZeroOutputForm() {
    // the exponent is the one of the first unknown digit, -Floor(accuracy)
    check("0``12.7", //
        "0.0*10^-12");
    check("1.5`15 - 1.5`15", //
        "0.0*10^-14");
    check("0``-1.5", //
        "0.0*10^2");
    check("InputForm(0``12.7)", //
        "0``12.7");
  }

  @Test
  public void testPrecisionWithMachineNumber() {
    // a machine number anywhere gives the machine precision
    check("Precision({2.5`15, 0.5})", //
        "16");
    check("Precision({x, 1.5``4, 2.0})", //
        "16");
    // a literal with more digits isn't a machine number: 23 digits
    check("Precision(1.3333333333333333333333)", //
        "23");
    check("Precision({1.3333333333333333333333, 2.5})", //
        "16");
  }

  @Test
  public void testSetPrecisionRealValued() {
    check("Precision(SetPrecision(2.5, 12.7))", //
        "12.7");
    check("Precision(SetPrecision(0.25`30, 8.5))", //
        "8.5");
    // a zero has no digits: the exact 0
    check("SetPrecision(0.0, 12)", //
        "0");
    // the exact exponent stays exact: the square root of a number of 25 digits
    check("Precision(SetPrecision(Sqrt(3), 25))", //
        "25.30103");
    check("Precision(SetPrecision(E, 12.5))", //
        "12.5");
    // set, then evaluated
    check("Precision(SetPrecision(Cos(3), 15))", //
        "15.36892");
  }

  @Test
  public void testSetAccuracy() {
    check("Precision(SetAccuracy(2.5, 12))", //
        "12.39794");
    check("Precision /@ SetAccuracy({2.5, 250.0}, 8)", //
        "{8.39794,10.39794}");
    // a zero, and a number of which no digit is left, are zeros of that accuracy
    check("Accuracy(SetAccuracy(0, 12.5))", //
        "12.5");
    check("Accuracy(SetAccuracy(0.0001, 3))", //
        "3.0");
  }

  @Test
  public void testLowPrecisionKeepsItsDigits() {
    // the accuracy of 2.7183, not of the 3 digits shown
    check("Accuracy(2.7183`3)", //
        "2.5657");
    // the difference is taken with 2.4007
    check("Precision(2.5`20 - 2.4007`3)", //
        "1.61661");
  }

  @Test
  public void testExactNumbersStayExactNextToTrackedNumbers() {
    // the fraction isn't made a machine number: its difference to N(1.234, 40) is a zero of 40
    // digits
    check("InputForm(-617/500 + N(1234/1000, 40))", //
        "0``39.9087");
  }

  @Test
  public void testLogOfZeroValue() {
    // the error of x divided by Log(3) at x=1; the base doesn't change a zero value
    check("InputForm(Log(3, 1.0`18))", //
        "0``18.0408");
    check("InputForm(Log(5.0`20, 1))", //
        "0");
    // a base which is 1, an inexact zero
    check("InputForm(Log(1.0`20, 1.0`20))", //
        "Indeterminate");
    check("Log(1.0`20, 3)", //
        "ComplexInfinity");
    check("InputForm(Log(4.0`20, 0``15))", //
        "Indeterminate");
  }

  @Test
  public void testChangeIsTheLeadingTerm() {
    // also at a low precision the leading term of the change, not the change itself
    check("Accuracy(Log(1.0`4))", //
        "4.0");
    check("Accuracy(Sin(0``2.5))", //
        "2.5");
    check("Accuracy(ArcCos(1.0`4))", //
        "1.84949");
  }

  @Test
  public void testComplexNumbersOfParts() {
    // parts of the same precision: the number has that precision
    check("Precision(2.25`18.5 + 1.75`18.5*I)", //
        "18.5");
    // the less precise part decides the error of the number, but each part keeps its own
    check("Precision(2.25`18.5 + 1.75`12*I)", //
        "12.21187");
    check("InputForm(2.25`18.5 + 1.75`12*I)", //
        "2.25`18.5+I*1.75`12");
    check("InputForm(Re(2.25`18.5 + 1.75`12*I))", //
        "2.25`18.5");
  }

  @Test
  public void testComplexArithmetic() {
    // the relative errors of a product add
    check("Precision((2.0`19 + 1.0`23*I)*(1.5`21 - 3.0`17*I))", //
        "17.04412");
    check("Precision((1.5`20 + 2.0`20*I)^3)", //
        "19.27197");
  }

  @Test
  public void testPoleWithinTheError() {
    // the error of the argument covers the pole of ArcTanh and ArcCoth at 1 and -1
    check("ArcTanh(1.0`15)", //
        "Indeterminate");
    check("ArcTanh(-1.0`15)", //
        "Indeterminate");
    check("ArcCoth(1.0`15)", //
        "Indeterminate");
    // the error 10^-5 of 1.0000001`5 covers 1
    check("ArcTanh(1.0000001`5)", //
        "Indeterminate");
    // an exact argument keeps its value; a machine number may be the rounding of either side
    check("ArcTanh(1)", //
        "Infinity");
    check("ArcTanh(1.0)", //
        "Indeterminate");
    check("ArcTanh(-1.0)", //
        "Indeterminate");
    // the condition number 0.999/((1-0.999^2)*ArcTanh(0.999)) is 131.5
    check("Precision(ArcTanh(0.999`15))", //
        "12.88105");
  }

  @Test
  public void testComplexValuesAtRealArguments() {
    check("Precision(ArcSin(3.0`20))", //
        "20.34753");
    check("Precision(Log(-2.5`20))", //
        "20.51488");
    // the imaginary part Pi doesn't depend on the argument and has more digits, also when the
    // input has no literal of that precision
    check("InputForm(Log(-ToExpression(\"5.0`30\")))", //
        "1.60943791243410037460075933323`30.2067+I*3.1415926535897932384626433832795028841971693994`46.7528");
    check("Precision((-27.0`20)^(1/3))", //
        "20.47712");
    check("Precision(ArcSec(0.25`20))", //
        "20.30058");
    // the square root halves the relative error
    check("InputForm(Sqrt(-5.0`20))", //
        "I*2.2360679774997896964`20.301");
    // a zero of a given accuracy
    check("InputForm(ArcCosh(0``15))", //
        "I*1.5707963267949`15.1961");
  }

  @Test
  public void testLogarithmNearOne() {
    // a logarithm near 1 loses the digits its value has after the radix point: the input is
    // evaluated again with as many digits more
    check("N(Log(1 + 1/5^40), 30)", //
        "0.000000000000000000000000000109951162777599999999999999994");
    check("N(Log(1 + 1/2^130), 25)", //
        "7.346839692639296924804603*10^-40");
    // more than $MaxExtraPrecision digits lost: a zero with the accuracy which was reached
    check("Precision(N(Log(1 + 1/7^90), 20))", //
        "0");
    check("Block({$MaxExtraPrecision = 100}, N(Log(1 + 1/7^90), 20))", //
        "8.7332601785619664591*10^-77");
    // below the machine precision: the machine logarithm reports its lost digits too
    check("N(Log(1 + 1/5^40), 8)", //
        "1.0995116*10^-28");
    // an operand which lost every digit leaves the digits of the result above its error
    check("Precision(N(Log(1 + 1/3^158) + 1/10^74, 26))", //
        "2");
    check("N(1 + 10^70*Log(1 + 1/3^158), 26)", //
        "1");
    check("Precision(N(1 + 10^70*Log(1 + 1/3^158), 26))", //
        "6");
  }

  @Test
  public void testMaxExtraPrecision() {
    check("$MaxExtraPrecision", //
        "50.0");
    // 10^40+1 needs about 40 extra digits to tell the difference from 10^20; with 20 the zero which
    // is left has the accuracy of 28 digits on terms near 10^20
    check("Block({$MaxExtraPrecision = 20}, N(Sqrt(10^40 + 1) - 10^20, 8))", //
        "0.0*10^-8");
    check("Block({$MaxExtraPrecision = 60}, N(Sqrt(10^40 + 1) - 10^20, 8))", //
        "5.0000000*10^-21");
    check("Block({$MaxExtraPrecision = Infinity}, N(Sqrt(10^40 + 1) - 10^20, 8))", //
        "5.0000000*10^-21");
    // no extra digits: the zero of 10 digits on terms near 10^12, without a message
    check("Check(Block({$MaxExtraPrecision = 0}, N(Sqrt(10^24 + 1) - 10^12, 10)), message)", //
        "0.0*10^2");
    // a hidden zero ends the search also without a limit
    check("Block({$MaxExtraPrecision = Infinity}, Head(N((Sqrt(2)+Sqrt(7))^2 - 2*Sqrt(14) - 9, 8)))", //
        "Real");
    check("$MaxExtraPrecision", //
        "50.0");
    // a value which isn't one is kept, the assignment gives what was assigned
    check("$MaxExtraPrecision = -3", //
        "-3");
    check("Check($MaxExtraPrecision = k, bad)", //
        "bad");
    check("$MaxExtraPrecision", //
        "50.0");
    check("$MaxExtraPrecision = 70; {$MaxExtraPrecision, N(Sqrt(10^40 + 1) - 10^20, 8)}", //
        "{70,5.0000000*10^-21}");
    check("Check(Clear($MaxExtraPrecision), special)", //
        "special");
    check("$MaxExtraPrecision", //
        "70");
    check("$MaxExtraPrecision = 50.0", //
        "50.0");
    // a delayed value is checked with what it evaluates to
    check("$MaxExtraPrecision := 15+15", //
        "");
    check("$MaxExtraPrecision", //
        "30");
    check("$MaxExtraPrecision = 50.0", //
        "50.0");
  }

  @Test
  public void testZeroAtThePrecisionLimit() {
    // the error of the terms: 28 digits on terms near 10^20, also inside a product
    check("Block({$MaxExtraPrecision = 20}, InputForm(N(3*(Sqrt(10^40 + 1) - 10^20), 8)))", //
        "0``7.52288");
    // terms beyond the range of a machine number: the zero is known to far less than 1
    check("Block({$MaxExtraPrecision = 20}, Accuracy(N(Sqrt(10^700 + 1) - 10^350, 8)) < -300)", //
        "True");
  }

  @Test
  public void testPrecisionBoundsOfArithmetic() {
    check("{$MinPrecision, $MaxPrecision}", //
        "{0,Infinity}");
    // equal bounds fix the precision of every step of an iteration
    check("Block({$MinPrecision = 25, $MaxPrecision = 25}, "
        + "Precision /@ NestList(# - (#^2 - 7)/(2*#) &, SetPrecision(7, 25), 4))", //
        "{25,25,25,25,25}");
    // a sum which lost digits gets the lower bound
    check("Block({$MinPrecision = 35}, Precision(N(E, 25) - 2))", //
        "35");
    check("Block({$MinPrecision = 35}, Precision(N(E, 25)^500))", //
        "35");
    // results above the lower bound keep their precision
    check("Block({$MinPrecision = 10}, Precision(N(E, 25) - 2))", //
        "24.422000397616795");
    // N uses the bounds for the requested precision
    check("Block({$MaxPrecision = 22}, Precision /@ {N(E, 25), N(E, 25) + 2, N(E, 25)^3})", //
        "{22,22,21.522878745280337}");
    check("Block({$MinPrecision = 35}, Precision(N(E, 25)))", //
        "35");
    // arithmetic results have at most the upper bound
    check("Block({$MaxPrecision = 12}, Precision /@ {SetPrecision(E, 25) + 2, "
        + "SetPrecision(E, 25)*3, SetPrecision(E, 25)^3})", //
        "{12,12,12}");
    // machine numbers are not arbitrary-precision numbers
    check("Block({$MinPrecision = 35}, MachineNumberQ(2.5*1.25 + 0.5))", //
        "True");
    // the bounds hold inside the Block only
    check("Block({$MinPrecision = 35}, 1); Precision(N(E, 25) - 2)", //
        "24.422000397616795");
  }

  @Test
  public void testComplexDigitsNotRaisedByOtherInput() {
    // the errors of the parts add up in a product and a power; a number of more digits elsewhere
    // in the input, which raises the working precision, adds no digits
    check("u = N(5 - 4*I, 26); v = N(5 - 4*I, 18); {Precision(v), Precision(v*v), Precision(v^3), "
        + "Precision(v + v)}", //
        "{18,17.551119423256562,17.270356689430635,18}");
    check("{Precision(N(2 + 3*I, 18)^2), Precision(N(7 - I, 33)*N(1 + 2*I, 18))}", //
        "{17.513791760816044,17.946395015176066}");
  }

  @Test
  public void testPrecisionBoundGivenAsSymbol() {
    // a bound given as a symbol is read like its value, also after it was evaluated once
    check("Block({$MinPrecision = MachinePrecision}, {Precision(N(E, 22) + 2), Precision(N(E, 22) * 3)})", //
        "{22.239489396335408,22}");
  }
}
