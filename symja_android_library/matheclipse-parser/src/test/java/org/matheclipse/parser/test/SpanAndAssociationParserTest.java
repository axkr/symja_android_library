package org.matheclipse.parser.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.parser.client.Parser;

/** An association as a factor and a span in front of a semicolon. */
public class SpanAndAssociationParserTest {

  private static String parse(String input) {
    return new Parser(false).parse(input).toString();
  }

  @Test
  public void testAssociationAsFactor() {
    assertEquals("Times(3, Association(List(Rule(p, 1))))", parse("3 <|p -> 1|>"));
  }

  @Test
  public void testSpanBeforeSemicolon() {
    assertEquals("CompoundExpression(Set(r, Span(4, All)), 9)", parse("r = 4;; ; 9"));
  }

  /** The span is an operand of the operators on both of its sides. */
  @Test
  public void testOperatorAfterSpan() {
    assertEquals("Set(r, g(Span(4, All)))", parse("r = 4;; // g"));
    assertEquals("Set(r, g(Span(4, 6)))", parse("r = 4;;6 // g"));
    assertEquals("SetDelayed(r, ReplaceAll(Span(4, All), t))", parse("r := 4;; /. t"));
    assertEquals("Or(p, And(Span(4, All), q))", parse("p || 4;; && q"));
    assertEquals("Or(p, Span(4, 6), q)", parse("p || 4;;6 || q"));
    assertEquals("Rule(p, Rule(Span(4, All), q))", parse("p -> 4;; -> q"));
    assertEquals("And(Not(Span(4, All)), q)", parse("!4;; && q"));
    assertEquals("Rule(p, Span(4, All, 2))", parse("p -> 4;;;;2"));
  }
}
