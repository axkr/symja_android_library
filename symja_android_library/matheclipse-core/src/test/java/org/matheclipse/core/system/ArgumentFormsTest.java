package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Argument forms, orders and messages of several functions. */
public class ArgumentFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testGroupByOrder() {
    check("GroupBy({5,2,7,4,1},OddQ)", //
        "<|True->{5,7,1},False->{2,4}|>");
    check("GroupBy({{b,1},{a,2},{b,3}},First)", //
        "<|b->{{b,1},{b,3}},a->{{a,2}}|>");
    check("GroupBy({\"pear\",\"fig\",\"plum\",\"kiwi\"},StringLength)", //
        "<|4->{pear,plum,kiwi},3->{fig}|>");
  }

  @Test
  public void testJoinAcross() {
    check("JoinAcross({<|\"a\"->1|>,<|\"a\"->2|>},{<|\"k\"->1|>,<|\"k\"->3|>}," //
        + "\"a\"->\"k\",\"Outer\")", //
        "{<|a->1,k->1|>,<|a->2,k->Missing(Unmatched)|>,<|a->Missing(Unmatched),k->3|>}");
    check("JoinAcross({<|\"a\"->1,\"b\"->x|>,<|\"a\"->2,\"b\"->y|>},{<|\"a\"->1,\"c\"->u|>}," //
        + "\"a\",\"Left\")", //
        "{<|a->1,b->x,c->u|>,<|a->2,b->y,c->Missing(Unmatched)|>}");
  }

  @Test
  public void testTrigOfArcTan() {
    check("Sin(ArcTan(3,4))", //
        "4/5");
    check("Cos(ArcTan(-3,4))", //
        "-3/5");
    check("Tan(ArcTan(x,y))", //
        "y/x");
  }

  @Test
  public void testBooleans() {
    check("BooleanTable({p||q,p&&q},{p,q})", //
        "{{True,True},{True,False},{True,False},{False,False}}");
    check("TautologyQ(p||!p,{1})", //
        "TautologyQ(p||!p,{1})");
    check("BooleanFunction(6,{p,q})", //
        "(p&&!q)||(!p&&q)");
    check("BooleanFunction(6,2,{p,q},\"CNF\")", //
        "(!p||!q)&&(p||q)");
    check("BooleanFunction(6,{p,q},\"Foo\")", //
        "BooleanFunction(6,{p,q},Foo)");
  }

  @Test
  public void testCapitalize() {
    check("Capitalize(\"the birth of the cool\")", //
        "The birth of the cool");
    check("Capitalize(\"the birth of the cool\",\"TitleCase\")", //
        "The Birth of the Cool");
    check("Capitalize(\"the birth of the cool\",\"AllWords\")", //
        "The Birth Of The Cool");
  }

  @Test
  public void testPolynomials() {
    check("PolynomialExtendedGCD(x^2-1,x-1)", //
        "{-1+x,{0,1}}");
    check("PrimitivePolynomialQ(x^2+x+1,2)", //
        "True");
    check("PrimitivePolynomialQ(x^2+1,4)", //
        "PrimitivePolynomialQ(1+x^2,4)");
    check("Decompose(x^4+2*x^2+3,y)", //
        "{3+2*x^2+x^4}");
    check("FindInstance(x^2==4,x,foo)", //
        "FindInstance(x^2==4,x,foo)");
  }

  @Test
  public void testFindRepeat() {
    check("FindRepeat({{1,2,1,2},{3,4,3,4},{1,2,1,2},{3,4,3,4}},{2,2})", //
        "{{1,2},{3,4}}");
    check("FindRepeat({1,2,1,2},{2,2})", //
        "FindRepeat({1,2,1,2},{2,2})");
  }

  @Test
  public void testDates() {
    check("MinDate(<|a->DateObject({2023,5,1}),b->DateObject({2021,7,3})|>)", //
        "DateObject({2021,7,3},Day)");
    check("MaxDate(<|a->DateObject({2023,5,1}),b->DateObject({2021,7,3})|>)", //
        "DateObject({2023,5,1},Day)");
    check("DayCount(DateObject({2023,5,1}),DateObject({2023,5,9}),\"Foo\")", //
        "DayCount(DateObject({2023,5,1},Day),DateObject({2023,5,9},Day),Foo)");
    check("NextDate(DateObject({2023,5,3}),\"Month\")", //
        "DateObject({2023,6},Month)");
    check("NextDate(DateObject({2023,5,3}),\"Foo\")", //
        "NextDate(DateObject({2023,5,3},Day),Foo)");
  }

  @Test
  public void testQuantities() {
    check("2*Quantity(MixedMagnitude({5,7}),MixedUnit({\"Feet\",\"Inches\"}))", //
        "Quantity(MixedMagnitude({11,2}),MixedUnit({\"Feet\",\"Inches\"}))");
    check("Quantity(MixedMagnitude({5,7}),MixedUnit({\"Feet\",\"Inches\"}))+" //
        + "Quantity(5,\"Inches\")", //
        "Quantity(72,\"Inches\")");
    check("UnitSimplify(Quantity(6,\"Newtons\"*\"Meters\"))", //
        "Quantity(6,\"Joules\")");
    check("Quantity(1,\"Hours\")+Quantity(30,\"Minutes\")", //
        "Quantity(3/2,\"Hours\")");
  }

  @Test
  public void testTransformedField() {
    // the metric tensor has the same components in every orthonormal basis
    check("TransformedField(\"Polar\"->\"Cartesian\",{{1,0},{0,1}},{r,t}->{x,y})", //
        "{{1,0},{0,1}}");
    check("TransformedField(\"Cartesian\"->\"Cylindrical\",x^2+z,{x,y,z}->{r,t,z})", //
        "TransformedField(Cartesian->Cylindrical,x^2+z,{x,y,z}->{r,t,z})");
    check("TransformedField(\"Polar\"->\"Cartesian\",r^2*Cos(t),{r,t}->{x,y})", //
        "x*Sqrt(x^2+y^2)");
    check("TransformedField(\"Cartesian\"->\"Polar\",{x,y},{x,y}->{r,t})", //
        "{r,0}");
  }

  @Test
  public void testDistributions() {
    check("ExtremeValueDistribution()", //
        "ExtremeValueDistribution(0,1)");
    check("TsallisQGaussianDistribution(3/2)", //
        "TsallisQGaussianDistribution(0,1,3/2)");
    check("StableDistribution(1,1/2)", //
        "StableDistribution(1,1,1/2,0,1)");
    check("MarginalDistribution(BinormalDistribution({a,b},{c,d},r),2)", //
        "NormalDistribution(b,d)");
  }

  @Test
  public void testFilters() {
    check("ButterworthFilterModel(0)", //
        "ButterworthFilterModel(0)");
    check("ButterworthFilterModel(3/2)", //
        "TransferFunctionModel({{{1.0}},{{(0.707107+I*(-0.707107)+s)*(0.707107+I*0.707107+" //
            + "s)}}},s)");
  }

  @Test
  public void testCapitalizeCombiningMark() {
    check("ToCharacterCode(Capitalize(FromCharacterCode({99,97,102,101,769,115,32,98,97,114})," //
        + "\"AllWords\"))", //
        "{67,97,102,101,769,115,32,66,97,114}");
  }

  @Test
  public void testNextDateAfterWholeMonth() {
    check("NextDate(DateObject({2024,1}),\"Weekday\")", //
        "DateObject({2024,2,1},Day)");
    check("NextDate(DateObject({2024,1}),\"EndOfMonth\")", //
        "DateObject({2024,2,29},Day)");
    check("NextDate(DateObject({2024,1}),Monday)", //
        "DateObject({2024,2,5},Day)");
    check("NextDate(DateObject({2024,1,5}),\"Weekday\")", //
        "DateObject({2024,1,8},Day)");
  }

  @Test
  public void testSimplifiedUnits() {
    check("UnitSimplify(Quantity(7,\"Kilonewtons\"*\"Meters\"))", //
        "Quantity(7,\"Kilojoules\")");
    check("UnitSimplify(Quantity(7,\"Newtons\"/\"Millimeters\"^2))", //
        "Quantity(7,\"Megapascals\")");
    check("UnitSimplify(Quantity(7,\"Milligrams\"*\"Meters\"/\"Seconds\"^2))", //
        "Quantity(7,\"Micronewtons\")");
    check("UnitSimplify(Quantity(7,\"Minutes\"*\"Watts\"))", //
        "Quantity(7,\"Minutes\"*\"Watts\")");
    check("UnitSimplify(Quantity(7,\"Millimeters\"*\"Meters\"))", //
        "Quantity(7000,\"Millimeters\"^2)");
    check("UnitSimplify(Quantity(7,\"Amperes\"/\"Volts\"))", //
        "Quantity(7,1/\"Ohms\")");
    check("UnitSimplify(Quantity(7,\"Liters\"/\"Meters\"^2))", //
        "Quantity(7,\"Millimeters\")");
  }

  @Test
  public void testNonpositiveParts() {
    check("IntegerPartitions(3,4,{4,-1,1})", //
        "{{1,1,1},{1,-1,-1,4},{-1,4}}");
    check("IntegerPartitions(3,4,{1,4,-1})", //
        "{{-1,-1,4,1},{-1,4},{1,1,1}}");
    check("NumberExpand(0.75)", //
        "{0,7/10,1/20,0,0,0,0,0,0,0,0,0,0,0,0,0,0.0}");
    check("FactorSquareFreeList(3*x/7-3)", //
        "{{3,1},{7,-1},{-7+x,1}}");
    check("FactorSquareFreeList(x^2/5-1/5)", //
        "{{5,-1},{-1+x^2,1}}");
  }

  @Test
  public void testInvalidArgumentsStay() {
    check("Gather(Pi)", //
        "Gather(Pi)");
    check("KeySort(17)", //
        "KeySort(17)");
    check("Root(#^3-5&,4)", //
        "Root(#1^3-5&,4)");
    check("Root(a*x+3,1)", //
        "Root(3+a*x,1)");
    check("SymmetricReduction(a+b,{})", //
        "{a+b,0}");
    check("Capitalize(\"one of THE best\",\"TitleCase\")", //
        "One of the Best");
    check("Capitalize(\"one of us\",\"FirstWord\")", //
        "One of us");
  }

  @Test
  public void testLongWordsAndTitles() {
    check("Capitalize(\"we like the green tea more\",\"LongWords\")", //
        "we Like the Green tea More");
    check("Capitalize(\"ON THE ROAD\",\"TitleCase\")", //
        "On the ROAD");
  }

  @Test
  public void testDatesWithTheSameStart() {
    check("MaxDate({DateObject({2019,6,1}),DateObject({2019,6})})", //
        "DateObject({2019,6,1},Day)");
    check("MinDate({DateObject({2019,6,1}),DateObject({2019,6})})", //
        "DateObject({2019,6,1},Day)");
    check("MaxDate({DateObject({2019,6}),DateObject({2019,6,1})})", //
        "DateObject({2019,6},Month)");
  }

  @Test
  public void testUnitsOfAPowerOfTen() {
    check("UnitSimplify(Quantity(3,\"Newtons\"*\"Decimeters\"))", //
        "Quantity(300,\"Millijoules\")");
    check("UnitSimplify(Quantity(3,\"Newtons\"/\"Centimeters\"^2))", //
        "Quantity(3,\"Decibars\")");
    check("UnitSimplify(Quantity(3,\"Millimeters\"*\"Kilometers\"))", //
        "Quantity(3,\"Meters\"^2)");
    check("UnitSimplify(Quantity(3,\"Milliamperes\"/\"Volts\"))", //
        "Quantity(3/1000,1/\"Ohms\")");
  }

  @Test
  public void testFractionalNonpositiveParts() {
    check("IntegerPartitions(5/2,3,{3/2,-1/2,1})", //
        "{{1,3/2},{-1/2,3/2,3/2}}");
  }
}
