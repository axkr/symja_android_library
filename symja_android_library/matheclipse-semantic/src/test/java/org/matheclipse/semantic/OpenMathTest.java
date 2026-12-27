package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** The format <code>"OpenMath"</code> in both of its forms. */
public class OpenMathTest extends AbstractSemanticTest {

  private void popcorn(String expr, String expected) {
    check("ExportString(" + expr + ", \"OpenMath\", \"Syntax\"->\"Popcorn\")", expected);
  }

  private void read(String popcorn, String expected) {
    check("ImportString(\"" + popcorn.replace("\"", "\\\"") + "\", \"OpenMath\")", expected);
  }

  @Test
  public void testXml() {
    assertEquals("<OMOBJ xmlns=\"http://www.openmath.org/OpenMath\" version=\"2.0\"> <OMA> "
        + "<OMS cd=\"transc1\" name=\"cos\"/> <OMA> <OMS cdbase=\"https://matheclipse.org/cd\" "
        + "cd=\"symja\" name=\"Erf\"/> <OMV name=\"x\"/> </OMA> </OMA> </OMOBJ>", //
        text("ExportString(Cos(Erf(x)), \"OpenMath\")"));
    read("<OMOBJ><OMA><OMS cd=\"arith1\" name=\"plus\"/><OMI id=\"n\"> 2 0 </OMI>"
        + "<OMR href=\"#n\"/><OMI>-x1F</OMI><OMF dec=\"0.5\"/></OMA></OMOBJ>", "9.5");
    read("<m:OMATTR xmlns:m=\"http://www.openmath.org/OpenMath\"><m:OMATP><m:OMS cd=\"a\" "
        + "name=\"b\"/><m:OMI>1</m:OMI></m:OMATP><m:OMV name=\"z\"/></m:OMATTR>", "z");
  }

  @Test
  public void testNumbers() {
    popcorn("{3/7, 1.25, 2-3*I, I, \"a\\\"b\", -Infinity, True}", //
        "list1.list(nums1.rational(3, 7), 1.25, complex1.complex_cartesian(2, -3), nums1.i, "
            + "\"a\\\"b\", arith1.unary_minus(nums1.infinity), logic1.true)");
    popcorn("N(1/4, 20)", "bigfloat1.bigfloat(25000000000000000000, 10, -20)");
    read("nums1.based_integer(2, \"101\")", "5");
  }

  @Test
  public void testElementaryFunctions() {
    popcorn("Sqrt(x) - Exp(y)/z", //
        "arith1.plus(arith1.root($x, 2), arith1.unary_minus(arith1.divide(transc1.exp($y), $z)))");
    popcorn("Log(x) + ArcTan(a, b)", "arith1.plus(transc2.arctan($a, $b), transc1.ln($x))");
    read("transc1.log(2, 32)", "5");
    read("arith1.root(27, 3)", "3");
  }

  @Test
  public void testDivisionRoundsTowardsZero() {
    read("integer1.quotient(-17, 5)", "-3");
    read("integer1.remainder(-17, 5)", "-2");
    read("integer1.factorof(5, 15)", "True");
  }

  @Test
  public void testBinders() {
    popcorn("Function({x,y}, x*y)", "fns1.lambda[$x, $y -> arith1.times($x, $y)]");
    popcorn("Integrate(f(x), {x, 0, 1})", //
        "calculus1.defint(interval1.interval(0, 1), fns1.lambda[$x -> $f($x)])");
    popcorn("ForAll(x, x^2>=0)", //
        "quant1.forall[$x -> relation1.geq(arith1.power($x, 2), 0)]");
    read("calculus1.defint(interval1.interval_cc(0, 2), "
        + "fns1.lambda[$t -> arith1.power($t, 3)])", "4");
    read("calculus1.diff(transc1.sin)(0)", "1");
    read("calculus1.partialdiff(list1.list(2), "
        + "fns1.lambda[$x, $y -> arith1.times($x, arith1.power($y, 2))])(3, 5)", "30");
    read("arith1.sum(interval1.integer_interval(1, 4), fns1.lambda[$k -> arith1.power($k, 2)])",
        "30");
    read("limit1.limit(0, limit1.above, fns1.lambda[$x -> arith1.divide(1, $x)])", "Infinity");
  }

  @Test
  public void testSetsAndPieces() {
    popcorn("Max(a, 2)", "minmax1.max(set1.set(2, $a))");
    popcorn("Piecewise({{1, x<0}}, 2)", //
        "piece1.piecewise(piece1.piece(1, relation1.lt($x, 0)), piece1.otherwise(2))");
    popcorn("a<b<c", "logic1.and(relation1.lt($a, $b), relation1.lt($b, $c))");
    read("set1.in(7, setname1.P)", "True");
    read("s_data1.variance(1, 3, 5)", "8/3");
  }

  @Test
  public void testRoundTrips() {
    for (String expr : new String[] {"Sin(x)^2-a/3+Sqrt(y)+1/z+E^x+(a*b)/(c*d)",
        "{{1,2},{3,x}}", "<|\"a\"->1, 2->{b}|>", "Quantity(3, \"Meters\")", "f'(x)+f''(2)",
        "Derivative(1,2)[f][x,y]", "#^2&", "BesselJ(2, x)*Gamma(x)", "ComplexInfinity",
        "N(Pi, 40)", "Piecewise({{x, x>0}}, y)", //
        "Integrate(Integrate(f(x, y), {y, 0, x}), {x, 0, 1})",
        "Sum(f(k), {k, 1, n})", "Limit(f(x), x->a, Direction->\"FromBelow\")",
        "Element(x, Reals) && !p || q", "NotElement(x, Integers)", "a|b", //
        "Interval({1, 2})", "\"<&> \\\"\"", "Slot"}) {
      for (String syntax : new String[] {"XML", "Popcorn"}) {
        check("ImportString(ExportString(e = " + expr + ", \"OpenMath\", \"Syntax\"->\"" + syntax
            + "\"), \"OpenMath\") === e", "True");
      }
    }
  }

  @Test
  public void testObjectsAreData() {
    // a function which isn't mathematical stays an address, and a variable is a user's symbol
    read("symja.Run(\"ls\")", "URL(https://matheclipse.org/cd/symja#Run)[ls]");
    check("Context(Evaluate(Head(ImportString(\"$Run(1)\", \"OpenMath\"))))", "Global`");
    read("group1.group($a)", "URL(http://www.openmath.org/cd/group1#group)[a]");
    popcorn("ImportString(\"group1.group($a)\", \"OpenMath\")", "group1.group($a)");
  }

  @Test
  public void testErrorObject() {
    read("<OMOBJ><OME><OMS cd=\"error\" name=\"unhandled_symbol\"/><OMV name=\"a\"/></OME></OMOBJ>",
        "URL(http://www.openmath.org/cd/error#unhandled_symbol)[a]");
  }

  @Test
  public void testMalformedObjects() {
    read("arith1.plus(1,", "$Failed");
    read("1 2", "$Failed");
    read("<OMOBJ><OMA/></OMOBJ>", "$Failed");
    read("<!DOCTYPE x [<!ENTITY e 'v'>]><OMOBJ><OMSTR>&e;</OMSTR></OMOBJ>", "$Failed");
    read("arith1.plus(".repeat(2000) + "1" + ")".repeat(2000), "$Failed");
    check("Head(ExportString(SparseArray({1, 2}), \"OpenMath\"))", "ExportString");
  }

  @Test
  public void testSharedPartsDontExplode() {
    StringBuilder object = new StringBuilder("<OMOBJ><OMA><OMS cd='list1' name='list'/>");
    object.append("<OMI id='n0'>1</OMI>");
    for (int i = 1; i <= 60; i++) {
      object.append("<OMA id='n").append(i).append("'><OMS cd='list1' name='list'/>")
          .append(("<OMR href='#n" + (i - 1) + "'/>").repeat(2)).append("</OMA>");
    }
    read(object.append("</OMA></OMOBJ>").toString(), "$Failed");
  }

  @Test
  public void testDeepObjects() {
    check("ImportString(ExportString(Nest(Sin, x, 300), \"OpenMath\"), \"OpenMath\")"
        + "===Nest(Sin, x, 300)", "True");
    check("ImportString(\"arith1.plus($x)\"<>StringRepeat(\"(1)\", 20000), \"OpenMath\")",
        "$Failed");
  }

  /** A chain f(x)(y)(z) is refused while it is read, whatever the size of the stack is. */
  @Test
  public void testDeepChains() throws IOException {
    int max = OpenMathXml.maxDepth();
    Popcorn.read("$f" + "(1)".repeat(max - 1));
    assertThrows(IOException.class, () -> Popcorn.read("$f" + "(1)".repeat(max)));
    assertThrows(IOException.class, () -> Popcorn.read("$f" + "[$x -> 1]".repeat(max)));
    read("$f" + "[$x -> 1]".repeat(20000), "$Failed");
    read("<OMOBJ>" + "<OMA><OMV name='f'/>".repeat(max) + "<OMI>1</OMI>" + "</OMA>".repeat(max)
        + "</OMOBJ>", "$Failed");
  }

  @Test
  public void testVariableWithoutName() {
    check("ImportString(\"<OMV name=\\\"\\\"/>\", \"OpenMath\")", "$Failed");
    check("ImportString(\"<OMV name=\\\"`\\\"/>\", \"OpenMath\")", "$Failed");
  }

  @Test
  public void testIntegralNeedsAnInterval() {
    check("FreeQ(ImportString(\"calculus1.defint(setname1.N, fns1.lambda[$x -> "
        + "transc1.exp(arith1.unary_minus($x))])\", \"OpenMath\"), Integrate)"
        + " && !NumberQ(ImportString(\"calculus1.defint(setname1.N, fns1.lambda[$x -> "
        + "transc1.exp(arith1.unary_minus($x))])\", \"OpenMath\"))", "True");
  }

  @Test
  public void testOptionsInAList() {
    check("ExportString(Sin(x), \"OpenMath\", {\"Syntax\"->\"Popcorn\"})", "transc1.sin($x)");
  }

  /** A variable has a name only, so symbols of two contexts would become the same one. */
  @Test
  public void testSymbolsOfOtherContexts() {
    check("Head(ExportString(my`x+x, \"OpenMath\"))", "ExportString");
    check("Head(ExportString(Function({my`x}, 1), \"OpenMath\"))", "ExportString");
    check("Head(ExportString(Integrate(f(my`x), my`x), \"OpenMath\"))", "ExportString");
    popcorn("Global`x+y", "arith1.plus($x, $y)");
    // the variable which the import makes up isn't the one of the object
    popcorn("ImportString(\"calculus1.int($g($x))($y)\", \"OpenMath\")", //
        "calculus1.int(fns1.lambda[$y -> $g($x)($y)])($y)");
  }
}
