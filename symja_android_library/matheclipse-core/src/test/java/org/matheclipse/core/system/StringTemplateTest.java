package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Templates, their filling, and the text of expressions and dates. */
public class StringTemplateTest extends ExprEvaluatorTestCase {
  @Test
  public void testTemplateObject() {
    check("StringTemplate(\"a `` b\")", //
        "TemplateObject({a ,TemplateSlot(1), b},CombinerFunction->StringJoin,InsertionFunctio"
            + "n->TextString,MetaInformation-><||>)");
    check("StringTemplate(\"`x` and `2`\")", //
        "TemplateObject({TemplateSlot(x), and ,TemplateSlot(2)},CombinerFunction->StringJoin,"
            + "InsertionFunction->TextString,MetaInformation-><||>)");
  }

  @Test
  public void testPositionalSlots() {
    check("StringTemplate(\"`` is `` years old\")[\"Eve\", 34]", //
        "Eve is 34 years old");
    check("StringTemplate(\"`2`-`1`\")[\"left\", \"right\"]", //
        "right-left");
    check("TemplateApply(StringTemplate(\"(`1`|`1`)\"), {7/2})", //
        "(3.5|3.5)");
    check("StringTemplate(\"`city` at `t`\")[<|\"city\"->\"Rome\",\"t\"->12|>]", //
        "Rome at 12");
    check("TemplateApply(\"Dear `name`!\", <|\"name\"->\"Kim\"|>)", //
        "Dear Kim!");
  }

  @Test
  public void testExpressions() {
    check("TemplateApply(\"2^10 is <* 2^10 *>.\")", //
        "2^10 is 1024.");
    check("TemplateApply(\"<* StringLength(\\\"abcd\\\") *> letters\")", //
        "4 letters");
    check("TemplateApply(StringTemplate(\"`` + ``\", InsertionFunction->(ToString(#^2)&)),"
        + " {3,5})", //
        "9 + 25");
  }

  @Test
  public void testTextString() {
    check("TextString(3/8)", //
        "0.375");
    check("TextString({a,b^2,\"c\"})", //
        "{a, Power(b, 2), c}");
    check("TextString(<|u->1,v->{2,3}|>)", //
        "<|u -> 1, v -> {2, 3}|>");
    check("TextString(f(x+1,\"y\"))", //
        "f(Plus(1, x), y)");
  }

  @Test
  public void testDateString() {
    check("DateString(TimeObject({17,5}))", //
        "17:05");
    check("DateString(TimeObject({17,5,9}), {\"Hour12\",\":\",\"Minute\",\" \",\"AMPM\"})", //
        "05:05 PM");
    check("DateString(DateObject({2031}))", //
        "2031");
    check("DateString(DateObject({2031,4}))", //
        "Apr 2031");
    check("DateString(DateObject({2031,4,9}))", //
        "Wed 9 Apr 2031");
  }

  @Test
  public void testAssociationAsValue() {
    check("StringTemplate(\"`1`\")[<|1->\"u\"|>]", //
        "<|1 -> u|>");
    check("TemplateApply(\"`1`\",<|1->\"u\"|>)", //
        "u");
    check("TemplateApply(\"`1`\",{<|1->\"u\"|>})", //
        "<|1 -> u|>");
    check("StringTemplate(\"`a`\")[<|\"a\"->\"u\"|>]", //
        "u");
  }

  @Test
  public void testXmlSlots() {
    check("XMLTemplate(\"<b><wolfram:slot id='1'/>-<wolfram:slot id = 'k'/></b>\")[\"r\",<|\"k\"->x^2|>]", //
        "<b>r-x^2</b>");
    check("XMLTemplate(\"<b>`2`</b>\")", //
        "TemplateObject({<b>,TemplateSlot(2),</b>},CombinerFunction->StringJoin,InsertionFunction->HTMLFragment,MetaInformation-><||>)");
  }

  @Test
  public void testQuantityText() {
    check("TextString(Quantity(5,\"Years\"))", //
        "5 yr");
    check("TextString(Quantity(4,\"Meters\"/\"Seconds\"))", //
        "4 m/s");
    check("TextString(Quantity(4,\"Meters\"/\"Seconds\"^2))", //
        "4 meters per second squared");
    check("TextString(Quantity(1,\"Meters\"^2))", //
        "1 meter squared");
    check("TextString(ComplexInfinity)", //
        "∞");
  }
}
