package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.parser.client.operator.OperatorTable;
import org.matheclipse.parser.client.operator.OperatorTable.Affix;
import org.matheclipse.parser.client.operator.OperatorTable.Row;

/**
 * The infix operators which have no built-in meaning, such as <code>RightArrow</code> or
 * <code>SquareUnion</code>: each reads from its character and from its <code>\\[Name]</code>
 * form, prints with its character, and reads back from what it prints. A chain of three operands
 * is one call for a flat operator and nests in the operator's direction otherwise.
 */
public class InfixOperatorTest extends ExprEvaluatorTestCase {

  /** The operators checked here. */
  private static final String[] NAMES = {
      "SuchThat", "UpArrow", "CircleMinus",
      "Coproduct", "CupCap", "DotEqual", "DoubleDownArrow", "DoubleLeftArrow",
      "DoubleLeftRightArrow", "DoubleLeftTee", "DoubleLongLeftArrow",
      "DoubleLongLeftRightArrow", "DoubleLongRightArrow", "DoubleRightArrow",
      "DoubleRightTee", "DoubleUpArrow", "DoubleUpDownArrow", "DownArrow", "DownArrowBar",
      "DownArrowUpArrow", "DownLeftRightVector", "DownLeftTeeVector", "DownLeftVector",
      "DownLeftVectorBar", "DownRightTeeVector", "DownRightVector", "DownRightVectorBar",
      "DownTee", "DownTeeArrow", "EqualTilde", "Equilibrium", "GreaterEqualLess",
      "GreaterFullEqual", "GreaterGreater", "GreaterLess", "GreaterTilde", "HumpDownHump",
      "HumpEqual", "LeftArrow", "LeftArrowBar", "LeftArrowRightArrow", "LeftDownTeeVector",
      "LeftDownVector", "LeftDownVectorBar", "LeftRightArrow", "LeftRightVector", "LeftTee",
      "LeftTeeArrow", "LeftTeeVector", "LeftTriangle", "LeftTriangleBar",
      "LeftTriangleEqual", "LeftUpDownVector", "LeftUpTeeVector", "LeftUpVector",
      "LeftUpVectorBar", "LeftVector", "LeftVectorBar", "LessEqualGreater", "LessFullEqual",
      "LessGreater", "LessLess", "LessTilde", "LongLeftArrow", "LongLeftRightArrow",
      "LongRightArrow", "LowerLeftArrow", "LowerRightArrow", "NestedGreaterGreater",
      "NestedLessLess", "NotCongruent", "NotCupCap", "NotDoubleVerticalBar", "NotGreater",
      "NotGreaterEqual", "NotGreaterFullEqual", "NotGreaterLess", "NotGreaterTilde",
      "NotLeftTriangle", "NotLeftTriangleEqual", "NotLess", "NotLessEqual",
      "NotLessFullEqual", "NotLessGreater", "NotLessTilde", "NotPrecedes",
      "NotPrecedesSlantEqual", "NotPrecedesTilde", "NotReverseElement", "NotRightTriangle",
      "NotRightTriangleEqual", "NotSquareSubsetEqual", "NotSquareSupersetEqual",
      "NotSubset", "NotSubsetEqual", "NotSucceeds", "NotSucceedsSlantEqual",
      "NotSucceedsTilde", "NotSuperset", "NotSupersetEqual", "NotTilde", "NotTildeEqual",
      "NotTildeFullEqual", "NotTildeTilde", "Precedes", "PrecedesEqual",
      "PrecedesSlantEqual", "PrecedesTilde", "Proportion", "Proportional", "ReverseElement",
      "ReverseEquilibrium", "ReverseUpEquilibrium", "RightArrow", "RightArrowBar",
      "RightArrowLeftArrow", "RightDownTeeVector", "RightDownVector", "RightDownVectorBar",
      "RightTee", "RightTeeArrow", "RightTeeVector", "RightTriangle", "RightTriangleBar",
      "RightTriangleEqual", "RightUpDownVector", "RightUpTeeVector", "RightUpVector",
      "RightUpVectorBar", "RightVector", "RightVectorBar", "SquareIntersection",
      "SquareSubset", "SquareSubsetEqual", "SquareSuperset", "SquareSupersetEqual",
      "SquareUnion", "Subset", "SubsetEqual", "Succeeds", "SucceedsEqual",
      "SucceedsSlantEqual", "SucceedsTilde", "Superset", "SupersetEqual", "TildeEqual",
      "TildeFullEqual", "TildeTilde", "UnionPlus", "UpArrowBar", "UpArrowDownArrow",
      "UpDownArrow", "UpEquilibrium", "UpTee", "UpTeeArrow", "UpperLeftArrow",
      "UpperRightArrow", "VerticalTilde"};

  private static final int PLUS_PRECEDENCE = infixRow("Plus").precedence;

  private static Row infixRow(String name) {
    for (Row row : OperatorTable.ROWS) {
      if (row.head.equals(name) && row.affix == Affix.INFIX) {
        return row;
      }
    }
    return null;
  }

  @Test
  public void testRoundTrip() {
    List<String> failures = new ArrayList<String>();
    for (String name : NAMES) {
      Row row = infixRow(name);
      assertNotNull(row, name);
      String op = row.token;
      expect(failures, "FullForm(a " + op + " b)", name + "(a, b)");
      expect(failures, "FullForm(a \\[" + name + "] b)", name + "(a, b)");
      expect(failures, name + "(a, b)", "a" + op + "b");
      expect(failures, "ToExpression(ToString(" + name + "(a, b))) === " + name + "(a, b)",
          "True");
      // an operand which binds less tightly than the operator is put in parentheses
      if (row.precedence < PLUS_PRECEDENCE) {
        expect(failures, "FullForm(x + y " + op + " z)", name + "(Plus(x, y), z)");
        expect(failures, name + "(x + y, z)", "x+y" + op + "z");
      } else {
        expect(failures, "FullForm(x + y " + op + " z)", "Plus(x, " + name + "(y, z))");
        expect(failures, name + "(x + y, z)", "(x+y)" + op + "z");
      }
      expect(failures,
          "ToExpression(ToString(" + name + "(x + y, z))) === " + name + "(x + y, z)", "True");
      switch (row.grouping) {
        case FLAT:
          expect(failures, "FullForm(a " + op + " b " + op + " c)", name + "(a, b, c)");
          expect(failures, name + "(a, b, c)", "a" + op + "b" + op + "c");
          break;
        case RIGHT:
          expect(failures, "FullForm(a " + op + " b " + op + " c)",
              name + "(a, " + name + "(b, c))");
          expect(failures, name + "(" + name + "(a, b), c)", "(a" + op + "b)" + op + "c");
          break;
        case LEFT:
          expect(failures, "FullForm(a " + op + " b " + op + " c)",
              name + "(" + name + "(a, b), c)");
          expect(failures, name + "(a, " + name + "(b, c))", "a" + op + "(b" + op + "c)");
          break;
        default:
          failures.add(name + ": grouping " + row.grouping);
      }
    }
    assertEquals("", String.join("\n", failures));
  }

  private void expect(List<String> failures, String input, String expected) {
    String result = evalString(input);
    if (!expected.equals(result)) {
      failures.add(input + " gives " + result + " instead of " + expected);
    }
  }

  @Test
  public void testTeeOperatorNesting() {
    // the tee operators and SuchThat nest instead of collecting a chain into one call
    check("FullForm({a ∍ b ∍ c, a ⊢ b ⊢ c, a ⊨ b ⊨ c, " //
        + "a ⊣ b ⊣ c, a ⊤ b ⊤ c, a ⊥ b ⊥ c, a ⫤ b ⫤ c})", //
        "List(SuchThat(a, SuchThat(b, c)), RightTee(a, RightTee(b, c)), " //
            + "DoubleRightTee(a, DoubleRightTee(b, c)), LeftTee(LeftTee(a, b), c), " //
            + "DownTee(DownTee(a, b), c), UpTee(UpTee(a, b), c), " //
            + "DoubleLeftTee(DoubleLeftTee(a, b), c))");
    // UpTee binds less tightly than RightTee and groups left to right with DownTee
    check("FullForm({x ⊥ y ⊢ z, x ⊢ y ⊥ z, x ⊥ y ⊤ z, x ⊤ y ⊥ z})", //
        "List(UpTee(x, RightTee(y, z)), UpTee(RightTee(x, y), z), DownTee(UpTee(x, y), z), " //
            + "UpTee(DownTee(x, y), z))");
    check("{UpTee(x, RightTee(y, z)), UpTee(RightTee(x, y), z), RightTee(UpTee(x, y), z)}", //
        "{x⊥y⊢z,x⊢y⊥z,(x⊥y)⊢z}");
    // LeftTee and DoubleLeftTee share the level of DownTee and UpTee
    check("FullForm({x ⊥ y ⊣ z, x ⊣ y ⊥ z, x ⊤ y ⫤ z, " //
        + "x ⊥ y ⊨ z, x ⊢ y ⊣ z, x ⊣ y ⊢ z, x ⊨ y ⫤ z})", //
        "List(LeftTee(UpTee(x, y), z), UpTee(LeftTee(x, y), z), DoubleLeftTee(DownTee(x, y), z), " //
            + "UpTee(x, DoubleRightTee(y, z)), LeftTee(RightTee(x, y), z), " //
            + "LeftTee(x, RightTee(y, z)), DoubleLeftTee(DoubleRightTee(x, y), z))");
    // the tees bind more tightly than SuchThat and less tightly than RoundImplies
    check("FullForm({x ⊥ y ∍ z, x ∍ y ⊤ z, x ⊥ y ⥰ z, x ⥰ y ⊥ z})", //
        "List(SuchThat(UpTee(x, y), z), SuchThat(x, DownTee(y, z)), UpTee(x, RoundImplies(y, z)), " //
            + "UpTee(RoundImplies(x, y), z))");
    check("{LeftTee(UpTee(x, y), z), UpTee(x, LeftTee(y, z))}", //
        "{x⊥y⊣z,x⊥(y⊣z)}");
  }

  @Test
  public void testCircleMinusNesting() {
    // CircleMinus groups to the left like Subtract
    check("FullForm(a ⊖ b ⊖ c)", //
        "CircleMinus(CircleMinus(a, b), c)");
    check("{CircleMinus(CircleMinus(a, b), c), CircleMinus(a, CircleMinus(b, c))}", //
        "{a⊖b⊖c,a⊖(b⊖c)}");
  }

  @Test
  public void testSlantEqualCharacters() {
    // the slanted characters are other spellings of >= and <=
    check("{FullForm(a \u2a7e b \u2a7e c), FullForm(a \\[LessSlantEqual] b), 7 \u2a7e 4, 3 \u2a7d 2.5}", //
        "{GreaterEqual(a, b, c),LessEqual(a, b),True,False}");
    // the symbols have no operator and no built-in meaning
    check("{GreaterSlantEqual(3, 2), LessSlantEqual(x, y)}", //
        "{GreaterSlantEqual(3,2),LessSlantEqual(x,y)}");
  }
}
