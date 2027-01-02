package org.matheclipse.core.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * {@link Config#MAX_AST_SIZE} is the number of arguments an expression may have: a list in an array
 * and a persistent list can be filled up to it in every way, but not beyond it.
 */
@Isolated("changes a size limit of the JVM")
class AstSizeLimitTest {

  private static final int LIMIT = 2000;

  private int maxAstSizeBefore;

  @BeforeEach
  void setLimit() throws InterruptedException {
    F.await();
    maxAstSizeBefore = Config.MAX_AST_SIZE;
    Config.MAX_AST_SIZE = LIMIT;
  }

  @AfterEach
  void restoreLimit() {
    Config.MAX_AST_SIZE = maxAstSizeBefore;
  }

  /** An empty list in an array and an empty persistent list. */
  private static List<IASTAppendable> emptyLists() {
    IASTAppendable array = F.ListAlloc();
    IASTAppendable tree = ASTRRBTree.newInstance(0, S.List);
    assertTrue(array instanceof HMArrayList);
    return List.of(array, tree);
  }

  private static List<IExpr> elements(int n) {
    return new ArrayList<>(Collections.nCopies(n, F.C1));
  }

  @Test
  void testAppendUpToTheLimit() {
    for (IASTAppendable list : emptyLists()) {
      for (int i = 0; i < LIMIT; i++) {
        list.append(F.C1);
      }
      assertEquals(LIMIT, list.argSize());
      assertEquals(LIMIT, list.copyAppendable().argSize());
      assertThrows(ASTElementLimitExceeded.class, () -> list.append(F.C1));
    }
  }

  @Test
  void testInsertUpToTheLimit() {
    for (IASTAppendable list : emptyLists()) {
      list.append(F.C1);
      for (int i = 1; i < LIMIT; i++) {
        list.append(1, F.C2);
      }
      assertEquals(LIMIT, list.argSize());
      assertEquals(F.C1, list.last());
      assertThrows(ASTElementLimitExceeded.class, () -> list.append(1, F.C2));
    }
  }

  @Test
  void testAppendManyUpToTheLimit() {
    for (IASTAppendable list : emptyLists()) {
      // half of the limit and once more half of it: the reserve of an array would exceed the limit
      list.appendAll(elements(LIMIT / 2 + 100));
      list.appendAll(elements(LIMIT / 2 - 100));
      assertEquals(LIMIT, list.argSize());
      assertThrows(ASTElementLimitExceeded.class, () -> list.appendAll(elements(1)));
    }
  }

  @Test
  void testKnownSize() {
    assertEquals(LIMIT, F.ast(S.List, elements(LIMIT)).argSize());
    assertThrows(ASTElementLimitExceeded.class, () -> F.ast(S.List, elements(LIMIT + 1)));
    // a capacity may count the head, the arguments are limited all the same
    IASTAppendable list = F.ListAlloc(LIMIT + 1);
    list.appendAll(elements(LIMIT));
    assertThrows(ASTElementLimitExceeded.class, () -> list.append(F.C1));
    assertThrows(ASTElementLimitExceeded.class, () -> F.ListAlloc(LIMIT + 2));
  }

  /** Built-in functions give a result of exactly the largest length and refuse a longer one. */
  @Test
  void testBuiltinsUpToTheLimit() {
    ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);
    for (String function : new String[] {"Range(%d)", "Table(i,{i,%d})", "Table(i,{i,Range(%d)})",
        "Array(f,%d)", "Reverse(Range(%d))", "PadRight({1},%d)", "Cases(Range(%d),_Integer)",
        "ConstantArray(1,%d)", "Riffle(Range(%d/2),Range(%d/2))"}) {
      String call = function.replace("%d", Integer.toString(LIMIT));
      assertEquals(F.ZZ(LIMIT), evaluator.eval("Length(" + call + ")"), call);
      String longer = function.replace("%d", Integer.toString(LIMIT + 2));
      assertTrue(evaluator.eval("Length(" + longer + ")").isAST(S.Length), longer);
    }
  }

  /** An upper bound is only a hint for the capacity, it doesn't refuse the list. */
  @Test
  void testUpperBoundIsNoLimit() {
    assertEquals(0, F.allocAtMost(-1L));
    assertEquals(3, F.allocAtMost(3L));
    IASTAppendable list = F.ListAlloc(F.allocAtMost(Long.MAX_VALUE));
    assertTrue(list instanceof HMArrayList);
    list.append(F.C1);
    assertEquals(1, list.argSize());
  }
}
