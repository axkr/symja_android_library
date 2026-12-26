package org.matheclipse.core.eval.util.positions;

import java.util.IdentityHashMap;
import java.util.function.Function;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.external.fastutil.ints.IntArrayList;

public class MapPositions extends PositionsVisitor {
  final Function<IExpr, IExpr> f;

  public MapPositions(Function<IExpr, IExpr> f, IAST ast) {
    this(f, ast, F.CEmptyList);
  }

  public MapPositions(Function<IExpr, IExpr> f, IAST ast, IAST positions) {
    super(ast, positions);
    this.f = f;
  }

  /**
   * Map a function `f` over the elements of a list of positions
   * <code>{{p11, p12, ...},{p21, p22, ...}}</code>. The function `f` is applied to the part of the
   * expression at each position.
   * 
   * @param f function to apply
   * @param ast
   * @param listOfListsOfPositions
   */
  public static IExpr mapListOfPositions(Function<IExpr, IExpr> f, IAST ast,
      IAST listOfListsOfPositions) {
    MapPositions mapPositions = new MapPositions(f, ast);
    // a deeper position first: applying f at {1} first would move the part at {1, 2} into f(...)
    Integer[] order = new Integer[listOfListsOfPositions.argSize()];
    for (int i = 0; i < order.length; i++) {
      order[i] = i + 1;
    }
    java.util.Arrays.sort(order, (i, j) -> Integer.compare(
        listOfListsOfPositions.get(j).argSize(), listOfListsOfPositions.get(i).argSize()));
    for (int i : order) {
      IAST subList = (IAST) listOfListsOfPositions.get(i);
      if (subList.isEmpty()) {
        IExpr temp = f.apply(ast);
        if (temp.isPresent()) {
          if (temp.isASTOrAssociation()) {
            ast = (IAST) temp;
          }
        }
        continue;
      }

      mapPositions.reset(subList);
      IExpr temp = mapPositions.mapAtRecursive(ast);
      if (temp.isPresent()) {
        if (temp.isASTOrAssociation()) {
          ast = (IAST) temp;
        }
      }
    }
    removeIsCopiedRecursive(ast);
    return ast;
  }

  /**
   * Map a function `f` over the elements of a list of positions <code>{p1, p1, ...}</code>. The
   * function `f` is applied to the part of the expression at each position.
   * 
   * @param f function to apply
   * @param ast
   * @param listOfPositions list of positions
   * @return
   */
  public static IAST mapPositions(Function<IExpr, IExpr> f, IAST ast, IAST listOfPositions) {
    if (listOfPositions.isEmpty()) {
      return ast;
    }
    MapPositions mapPositions = new MapPositions(f, ast, listOfPositions);
    IAST result = mapPositions.mapAtRecursive(ast);
    removeIsCopiedRecursive(result);
    return result;
  }

  @Override
  protected IAST visitOther(IAST ast, IExpr position) {
    if (position == S.All) {
      return mapAtRecursiveSpan(ast, 1, ast.size(), 1);
    }
    if (position.isAST(S.Span, 3, 4)) {
      return mapAtRecursiveSpan(ast, (IAST) position);
    }
    return null;
  }

  @Override
  protected IAST keyLeaf(IAST ast, int index, IAST rule) {
    IExpr temp = f.apply(rule.second());
    if (temp.isPresent()) {
      IASTAppendable association = getAppendableAST(ast);
      association.set(index, rule.setAtCopy(2, temp));
      return association;
    }
    return null;
  }

  @Override
  protected IAST indexLeaf(IAST ast, int p) {
    IExpr temp = f.apply(ast.get(p));
    if (temp.isPresent()) {
      if (ast.isAssociation()) {
        IExpr rule = ((IAST) ast.getRule(p)).setAtCopy(2, temp);
        return ast.setAtCopy(p, rule);
      }
      return ast.setAtCopy(p, temp);
    }
    return null;
  }

  protected IAST mapAtRecursiveSpan(IAST ast, IAST span) {
    final int size = ast.argSize();
    final int step = span.isAST3() && span.arg3() != S.All ? Validate.checkIntType(span, 3, Integer.MIN_VALUE) : 1;
    final int start = span.arg1() == S.All ? 1 : Validate.checkIntType(span, 1, Integer.MIN_VALUE);
    final int end = span.arg2() == S.All ? size : Validate.checkIntType(span, 2, Integer.MIN_VALUE);
    final int startPosition = start < 0 ? size + 1 + start : start;
    final int endPosition = end < 0 ? size + 1 + end : end;
    // a span may end right before its start: 4;;3 selects no element of three
    final boolean empty = step > 0 && endPosition == startPosition - 1;
    if (step == 0 || (step > 0 && endPosition < startPosition - 1)
        || (step < 0 && endPosition > startPosition + 1) || startPosition < 1 || startPosition > (empty ? size + 1 : size)
        || endPosition < (empty ? 0 : 1) || endPosition > size) {
      // Cannot take positions `1` through `2` in `3`.
      throw new ArgumentTypeException("take", F.list(span.arg1(), span.arg2(), ast));
    }
    return mapAtRecursiveSpan(ast, startPosition, step > 0 ? endPosition + 1 : endPosition - 1,
        step);
  }


  protected IAST mapAtRecursiveSpan(IAST ast, int startPosition, int endPosition, int step) {
    IASTMutable result = getAppendableAST(ast);
    if (level == positions.argSize()) {
      for (int i = startPosition; step > 0 ? i < endPosition : i > endPosition; i += step) {
        IExpr temp = f.apply(ast.get(i));
        if (temp.isPresent()) {
          result.set(i, temp);
        }
      }
    } else {
      level++;
      for (int i = startPosition; step > 0 ? i < endPosition : i > endPosition; i += step) {
        IExpr temp = mapAtRecursive(result.getAST(i));
        if (temp.isPresent()) {
          result.set(i, temp);
        }
      }
      level--;
    }
    return result;
  }

  private static IASTMutable getMutableAST(IAST ast) {
    if (ast.hasFlag(Flag.IS_COPIED)) {
      return (IASTMutable) ast;
    }
    IASTMutable mutable = ast.copy();
    mutable.addFlag(Flag.IS_COPIED);
    return mutable;
  }

  /**
   * Get the pair of [{@link IASTAppendable}, {@link IntArrayList}] list of already inserted
   * original position numbers. A not yet copied <code>ast</code> is copied, flagged as
   * {@link Flag#IS_COPIED} and registered in <code>cache</code> with an empty list.
   *
   * @param ast
   * @param cache the inserted positions of the copied ASTs
   * @return
   */
  static Object[] appendableIntPair(IAST ast, IdentityHashMap<IAST, IntArrayList> cache) {
    if (ast.hasFlag(Flag.IS_COPIED)) {
      IntArrayList value = cache.get(ast);
      return new Object[] {ast, value};
    }
    IASTAppendable appendable = ast.copyAppendable();
    appendable.addFlag(Flag.IS_COPIED);
    IntArrayList list = new IntArrayList();
    cache.put(appendable, list);
    return new Object[] {appendable, list};
  }

  /**
   * The part index <code>position</code> as an <code>int</code>.
   *
   * @throws ArgumentTypeException "partw" if <code>position</code> is not a machine integer
   */
  static int partIndex(IExpr position, IAST positions, IAST originalAST) {
    int p = position.toIntDefault();
    if (F.isNotPresent(p)) {
      // Part `1` of `2` does not exist.
      throw new ArgumentTypeException("partw", F.list(positions, originalAST));
    }
    return p;
  }

  protected static void removeIsCopiedRecursive(IAST list) {
    if (list.hasFlag(Flag.IS_COPIED)) {
      list.clearFlag(Flag.IS_COPIED);
      for (int i = 0; i < list.size(); i++) {
        IExpr element = list.getRule(i);
        if (element.hasFlag(Flag.IS_COPIED)) {
          removeIsCopiedRecursive((IAST) element);
        }
      }
    }
  }
}
