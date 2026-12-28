package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <p>
 * Implements <code>Groupings[list, k]</code>.
 * </p>
 * <p>
 * This implementation creates the ordering by processing split-sizes in "Outside-In" pairs
 * (Largest/Smallest, then 2nd-Largest/2nd-Smallest...). Within each pair, the results are
 * interleaved. This ensures unbalanced trees appear before balanced trees.
 * </p>
 */
public class Groupings extends AbstractFunctionEvaluator {

  public Groupings() {}

  /** A head with its number of arguments. */
  private static final class Arity {
    final IExpr head;
    final int k;

    Arity(IExpr head, int k) {
      this.head = head;
      this.k = k;
    }
  }

  /**
   * The trees over the leaves with the inner nodes of several arities, or with nodes of a single
   * argument. A node with a single argument is put around every tree once.
   */
  private static final class MixedGroupings {
    final IAST leaves;
    final List<Arity> unary = new ArrayList<>();
    final List<Arity> branching = new ArrayList<>();
    final Map<Long, List<IExpr>> trees = new HashMap<>();
    final EvalEngine engine;

    MixedGroupings(IAST leaves, List<Arity> arities, EvalEngine engine) {
      this.leaves = leaves;
      this.engine = engine;
      for (Arity arity : arities) {
        (arity.k == 1 ? unary : branching).add(arity);
      }
      // the nodes with the most arguments first
      branching.sort((x, y) -> Integer.compare(y.k, x.k));
    }

    /** The trees over the <code>length</code> leaves from the position <code>start</code>. */
    List<IExpr> trees(int start, int length) {
      final long key = ((long) start << 32) | length;
      List<IExpr> result = trees.get(key);
      if (result != null) {
        return result;
      }
      result = new ArrayList<>();
      if (length == 1) {
        appendWithUnary(result, leaves.get(start));
      } else {
        for (Arity arity : branching) {
          if (arity.k <= length) {
            for (IAST arguments : forests(start, length, arity.k)) {
              appendWithUnary(result, arguments.setAtCopy(0, arity.head));
            }
          }
        }
      }
      trees.put(key, result);
      return result;
    }

    private void appendWithUnary(List<IExpr> result, IExpr tree) {
      result.add(tree);
      for (Arity arity : unary) {
        result.add(F.unaryAST1(arity.head, tree));
      }
      checkSize(result.size());
    }

    private void checkSize(long size) {
      engine.checkTimeLimit();
      if (size > Config.MAX_AST_SIZE) {
        throw new ASTElementLimitExceeded(size);
      }
    }

    /** The lists of <code>count</code> trees over the leaves from <code>start</code>. */
    private List<IAST> forests(int start, int length, int count) {
      List<IAST> result = new ArrayList<>();
      if (count == 1) {
        for (IExpr tree : trees(start, length)) {
          result.add(F.list(tree));
        }
        return result;
      }
      int small = 1;
      int big = length - (count - 1);
      while (small <= big) {
        List<IAST> first = split(start, length, count, big);
        List<IAST> second = small == big ? List.of() : split(start, length, count, small);
        for (int i = 0; i < Math.max(first.size(), second.size()); i++) {
          if (i < first.size()) {
            result.add(first.get(i));
          }
          if (i < second.size()) {
            result.add(second.get(i));
          }
        }
        checkSize(result.size());
        small++;
        big--;
      }
      return result;
    }

    /** The forests whose first tree has <code>size</code> leaves, the simplest ones first. */
    private List<IAST> split(int start, int length, int count, int size) {
      List<IExpr> first = trees(start, size);
      List<IAST> rest = forests(start + size, length - size, count - 1);
      checkSize((long) first.size() * rest.size());
      List<IAST> result = new ArrayList<>();
      for (int sum = 0; sum <= first.size() + rest.size() - 2; sum++) {
        for (int i = 0; 2 * i <= sum; i++) {
          append(result, first, rest, i, sum - i);
          if (2 * i != sum) {
            append(result, first, rest, sum - i, i);
          }
        }
      }
      return result;
    }

    private static void append(List<IAST> result, List<IExpr> first, List<IAST> rest, int i,
        int j) {
      if (i < first.size() && j < rest.size()) {
        IASTAppendable forest = F.ListAlloc(rest.get(j).argSize() + 1);
        forest.append(first.get(i));
        forest.appendArgs(rest.get(j));
        result.add(forest);
      }
    }
  }

  /**
   * Append the arity <code>k</code> or <code>head -&gt; k</code>.
   *
   * @return <code>false</code> if <code>spec</code> has another form
   */
  private static boolean addArity(IExpr spec, IExpr defaultHead, List<Arity> arities) {
    IExpr head = spec.isRuleAST() ? spec.first() : defaultHead;
    int k = (spec.isRuleAST() ? spec.second() : spec).toIntDefault();
    if (k < 1) {
      return false;
    }
    arities.add(new Arity(head, k));
    return true;
  }

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    IExpr result = groupings(ast, engine);
    // the third argument is a function which is applied to every tree
    return result.isPresent() && ast.isAST3()
        ? ((IAST) result).mapThread(F.unaryAST1(ast.arg3(), F.Slot1), 1)
        : result;
  }

  private @AllowNIL IExpr groupings(IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    IExpr arg2 = ast.arg2();
    List<Arity> arities = new ArrayList<>();
    if (arg2.isList()) {
      for (IExpr spec : (IAST) arg2) {
        if (!addArity(spec, S.List, arities)) {
          // Invalid list of arity specifications `1`.
          return Errors.printMessage(S.Groupings, "arities", F.List(arg2), engine);
        }
      }
    } else if (!addArity(arg2, S.List, arities)) {
      if (!arg2.isNumber() && !arg2.isRuleAST()) {
        return F.NIL;
      }
      // Invalid arity specification `1`.
      return Errors.printMessage(S.Groupings, "arity", F.List(arg2), engine);
    }

    IAST leafList;
    if (arg1.isInteger()) {
      int n = arg1.toIntDefault(-1);
      if (n < 0) {
        return F.NIL;
      }
      leafList = F.mapRange(1, n + 1, i -> F.ZZ(i));
    } else if (arg1.isList()) {
      leafList = (IAST) arg1;
    } else {
      return F.NIL;
    }
    int n = leafList.argSize();
    if (n == 0) {
      return F.CEmptyList;
    }
    if (arities.size() != 1 || arities.get(0).k == 1) {
      List<IExpr> trees = new MixedGroupings(leafList, arities, engine).trees(1, n);
      IASTAppendable result = F.ListAlloc(trees.size());
      for (IExpr tree : trees) {
        result.append(tree);
      }
      return result;
    }

    final int k = arities.get(0).k;
    // Condition: (n - 1) must be divisible by (k - 1)
    if (n > 1 && (n - 1) % (k - 1) != 0) {
      return F.CEmptyList;
    }
    return generateGroupings(leafList, k, arities.get(0).head);
  }

  private IAST generateGroupings(IAST elements, int k, IExpr head) {
    int n = elements.argSize();

    if (n == 1) {
      return F.List(elements.arg1());
    }

    // Determine all valid split sizes for the first child
    List<Integer> validSplits = new ArrayList<>();
    int maxFirstChildSize = n - (k - 1);
    // Standard ordered list: 1, 1+(k-1), ... max
    for (int s = 1; s <= maxFirstChildSize; s += (k - 1)) {
      validSplits.add(s);
    }

    IASTAppendable finalResults = F.ListAlloc();

    // Process splits using "Two-Pointer" approach (Outside-In)
    int leftIdx = 0;
    int rightIdx = validSplits.size() - 1;

    while (leftIdx <= rightIdx) {
      if (leftIdx == rightIdx) {
        // Center case (Single split size in the middle)
        // Just generate and append.
        int splitSize = validSplits.get(leftIdx);
        IAST singleResults = generateSplitResults(elements, splitSize, k, head);
        finalResults.appendArgs(singleResults);
      } else {
        // Pair case: Largest (Right) and Smallest (Left)
        // Prioritizes the "Big Left Child" (RightIdx) in the interleave
        int bigSplit = validSplits.get(rightIdx);
        int smallSplit = validSplits.get(leftIdx);

        IAST resultsBig = generateSplitResults(elements, bigSplit, k, head);
        IAST resultsSmall = generateSplitResults(elements, smallSplit, k, head);

        // Interleave these two lists
        interleaveAndAppend(finalResults, resultsBig, resultsSmall);
      }
      leftIdx++;
      rightIdx--;
    }

    return finalResults;
  }

  /**
   * Generates trees for a specific fixed size of the first child.
   */
  private IAST generateSplitResults(IAST elements, int splitSize, int k, IExpr head) {
    int n = elements.argSize();
    IASTAppendable results = F.ListAlloc();

    IAST firstChildOptions = generateGroupings(elements.subList(1, splitSize + 1), k, head);

    IAST remainingOptions;
    if (k == 2) {
      remainingOptions = generateGroupings(elements.subList(splitSize + 1, n + 1), 2, head);
    } else {
      remainingOptions = generateForest(elements.subList(splitSize + 1, n + 1), k, k - 1, head);
    }

    for (IExpr first : firstChildOptions) {
      for (IExpr rest : remainingOptions) {
        if (k == 2) {
          results.append(F.function(head, first, rest));
        } else {
          IASTAppendable tree = F.ast(head, k);
          tree.append(first);
          tree.appendArgs((IAST) rest);
          results.append(tree);
        }
      }
    }
    return results;
  }

  /**
   * Helper to interleave two lists A and B into destination. Order: A[0], B[0], A[1], B[1] ...
   */
  private void interleaveAndAppend(IASTAppendable dest, IAST listA, IAST listB) {
    int sizeA = listA.size();
    int sizeB = listB.size();
    int max = Math.max(sizeA, sizeB);

    // IAST is 1-based, but loop logic is simpler with 0-based offsets
    for (int i = 1; i <= max; i++) {
      if (i < sizeA)
        dest.append(listA.get(i));
      if (i < sizeB)
        dest.append(listB.get(i));
    }
  }

  private IAST generateForest(IAST elements, int k, int treesNeeded, IExpr head) {
    int n = elements.argSize();
    if (treesNeeded == 1) {
      IAST trees = generateGroupings(elements, k, head);
      IASTAppendable result = F.ListAlloc(trees.size());
      for (IExpr t : trees) {
        result.append(F.List(t));
      }
      return result;
    }

    // Apply the same "Outside-In" logic for Forests to maintain consistency
    List<Integer> validSplits = new ArrayList<>();
    int maxNextTreeSize = n - (treesNeeded - 1);
    for (int s = 1; s <= maxNextTreeSize; s += (k - 1)) {
      validSplits.add(s);
    }

    IASTAppendable finalResults = F.ListAlloc();
    int leftIdx = 0;
    int rightIdx = validSplits.size() - 1;

    while (leftIdx <= rightIdx) {
      if (leftIdx == rightIdx) {
        finalResults.appendArgs(
            generateForestSplit(elements, validSplits.get(leftIdx), k, treesNeeded, head));
      } else {
        IAST resBig =
            generateForestSplit(elements, validSplits.get(rightIdx), k, treesNeeded, head);
        IAST resSmall =
            generateForestSplit(elements, validSplits.get(leftIdx), k, treesNeeded, head);
        interleaveAndAppend(finalResults, resBig, resSmall);
      }
      leftIdx++;
      rightIdx--;
    }
    return finalResults;
  }

  private IAST generateForestSplit(IAST elements, int splitSize, int k, int treesNeeded,
      IExpr head) {
    int n = elements.argSize();
    IASTAppendable results = F.ListAlloc();

    IAST currentTreeOptions = generateGroupings(elements.subList(1, splitSize + 1), k, head);
    IAST tailForestOptions =
        generateForest(elements.subList(splitSize + 1, n + 1), k, treesNeeded - 1, head);

    for (IExpr tree : currentTreeOptions) {
      for (IExpr tail : tailForestOptions) {
        IASTAppendable forest = F.ListAlloc(treesNeeded);
        forest.append(tree);
        forest.appendArgs((IAST) tail);
        results.append(forest);
      }
    }
    return results;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }
}
