package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.sympy.combinatorics.NamedGroups;
import org.matheclipse.core.sympy.combinatorics.PermGroups;
import org.matheclipse.core.sympy.combinatorics.Permutations;
import org.matheclipse.core.sympy.exception.ValueError;

/**
 * Functions for permutations and permutation groups. The algorithms are implemented in the
 * package <code>org.matheclipse.core.sympy.combinatorics</code>.
 */
public class PermutationGroupFunctions {

  /** The maximum number of elements in <code>GroupElements, GroupMultiplicationTable</code> */
  private static final int MAX_ELEMENTS = 50000;

  /** The maximum number of elements in <code>GroupMultiplicationTable</code> */
  private static final int MAX_TABLE_SIZE = 2000;

  /** The maximum degree of a named group */
  private static final int MAX_DEGREE = 4096;

  private static class Initializer {

    private static void init() {
      S.InversePermutation.setEvaluator(new PermutationFunction(PermutationFunction.INVERSE));
      S.PermutationPower.setEvaluator(new PermutationFunction(PermutationFunction.POWER));
      S.PermutationOrder.setEvaluator(new PermutationFunction(PermutationFunction.ORDER));
      S.PermutationSupport.setEvaluator(new PermutationFunction(PermutationFunction.SUPPORT));
      S.PermutationLength.setEvaluator(new PermutationFunction(PermutationFunction.LENGTH));
      S.PermutationMax.setEvaluator(new PermutationFunction(PermutationFunction.MAX));
      S.PermutationMin.setEvaluator(new PermutationFunction(PermutationFunction.MIN));
      S.PermutationMatrix.setEvaluator(new PermutationMatrix());

      S.CayleyGraph.setEvaluator(new CayleyGraph());
      S.GroupOrder.setEvaluator(new GroupFunction(GroupFunction.ORDER));
      S.GroupElements.setEvaluator(new GroupFunction(GroupFunction.ELEMENTS));
      S.GroupGenerators.setEvaluator(new GroupFunction(GroupFunction.GENERATORS));
      S.GroupOrbits.setEvaluator(new GroupFunction(GroupFunction.ORBITS));
      S.GroupStabilizer.setEvaluator(new GroupFunction(GroupFunction.STABILIZER));
      S.GroupSupport.setEvaluator(new GroupFunction(GroupFunction.SUPPORT));
      S.GroupElementQ.setEvaluator(new GroupFunction(GroupFunction.ELEMENTQ));
      S.GroupElementPosition.setEvaluator(new GroupFunction(GroupFunction.POSITION));
      S.GroupMultiplicationTable.setEvaluator(new GroupFunction(GroupFunction.TABLE));
      S.CycleIndexPolynomial.setEvaluator(new CycleIndexPolynomial());
    }
  }

  /** Largest degree of a symmetric or alternating group whose cycle index is built. */
  private static final int MAX_CYCLE_INDEX_DEGREE = 60;

  /**
   * <code>CycleIndexPolynomial(group, {x1, x2, ..., xn})</code> - the average over the elements of
   * the group of the products <code>x1^c1*x2^c2*...</code>, where <code>ck</code> is the number of
   * cycles of length <code>k</code> of the element acting on the points <code>1..n</code>.
   */
  private static final class CycleIndexPolynomial extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr groupExpr = ast.arg1();
      if (!ast.arg2().isList()) {
        return F.NIL;
      }
      IAST vars = (IAST) ast.arg2();
      if (groupExpr.isAST1()
          && (groupExpr.head() == S.SymmetricGroup || groupExpr.head() == S.AlternatingGroup)) {
        int n = groupExpr.first().toIntDefault();
        if (n >= 1 && n <= MAX_CYCLE_INDEX_DEGREE) {
          // A(1) is the trivial group S(1)
          boolean alternating = groupExpr.head() == S.AlternatingGroup && n >= 2;
          IASTAppendable sum = F.PlusAlloc(16);
          int[] counts = new int[n + 1];
          symmetricCycleIndex(n, n, counts, alternating, vars, sum, engine);
          return sum.oneIdentity0();
        }
      }
      PermGroups group = toGroup(groupExpr, engine);
      if (group == null) {
        return F.NIL;
      }
      int degree = group.degree();
      List<int[]> elements = group.elements(MAX_ELEMENTS);
      if (elements == null) {
        return F.NIL;
      }
      java.util.Map<String, int[]> types = new java.util.TreeMap<String, int[]>();
      java.util.Map<String, Integer> multiplicity = new java.util.HashMap<String, Integer>();
      boolean[] seen = new boolean[degree];
      for (int[] element : elements) {
        int[] counts = new int[degree + 1];
        Arrays.fill(seen, false);
        for (int i = 0; i < degree; i++) {
          if (!seen[i]) {
            int length = 0;
            int j = i;
            while (!seen[j]) {
              seen[j] = true;
              j = element[j];
              length++;
            }
            counts[length]++;
          }
        }
        String key = Arrays.toString(counts);
        types.putIfAbsent(key, counts);
        multiplicity.merge(key, 1, Integer::sum);
      }
      IASTAppendable sum = F.PlusAlloc(types.size());
      for (java.util.Map.Entry<String, int[]> entry : types.entrySet()) {
        sum.append(F.Times(F.QQ(multiplicity.get(entry.getKey()), elements.size()),
            monomial(entry.getValue(), vars)));
      }
      return sum.oneIdentity0();
    }

    /**
     * Append the terms <code>x1^c1*...*xn^cn/(1^c1*c1!*...*n^cn*cn!)</code> of all partitions of
     * <code>n</code> into parts at most <code>max</code>; an alternating group keeps only the even
     * cycle types with twice the weight.
     */
    private static void symmetricCycleIndex(int remaining, int max, int[] counts,
        boolean alternating, IAST vars, IASTAppendable sum, EvalEngine engine) {
      if (remaining == 0) {
        int evenParts = 0;
        java.math.BigInteger denominator = java.math.BigInteger.ONE;
        for (int k = 1; k < counts.length; k++) {
          if (counts[k] > 0) {
            denominator = denominator.multiply(java.math.BigInteger.valueOf(k).pow(counts[k]))
                .multiply(org.matheclipse.core.expression.AbstractIntegerSym
                    .factorial(counts[k]).toBigNumerator());
            if ((k & 1) == 0) {
              evenParts += counts[k];
            }
          }
        }
        if (alternating) {
          if ((evenParts & 1) != 0) {
            return;
          }
          sum.append(F.Times(F.QQ(java.math.BigInteger.TWO, denominator), monomial(counts, vars)));
        } else {
          sum.append(F.Times(F.QQ(java.math.BigInteger.ONE, denominator), monomial(counts, vars)));
        }
        return;
      }
      engine.checkTimeLimit();
      for (int part = Math.min(remaining, max); part >= 1; part--) {
        counts[part]++;
        symmetricCycleIndex(remaining - part, part, counts, alternating, vars, sum, engine);
        counts[part]--;
      }
    }

    private static IExpr monomial(int[] counts, IAST vars) {
      IASTAppendable product = F.TimesAlloc(counts.length);
      for (int k = 1; k < counts.length; k++) {
        // a cycle length without a variable counts as 1
        if (counts[k] > 0 && k < vars.size()) {
          product.append(F.Power(vars.get(k), F.ZZ(counts[k])));
        }
      }
      return product.oneIdentity1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <pre>
   * PermutationMatrix(perm)
   * PermutationMatrix(perm, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the identity matrix of size <code>n</code> with the rows permuted by the permutation
   * list or the cycles <code>perm</code>.
   *
   * </blockquote>
   */
  private static final class PermutationMatrix extends LinearAlgebra.AbstractMatrixGenerator {

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      final int[] permutation = toPermutation(ast.arg1(), engine);
      if (permutation == null) {
        return F.NIL;
      }
      final int size = ast.isAST2() ? ast.arg2().toIntDefault() : permutation.length;
      if (size < permutation.length) {
        return F.NIL;
      }
      return F.matrix(
          (i, j) -> (i < permutation.length ? permutation[i] : i) == j ? F.C1 : F.C0, size, size);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * Convert a permutation list or a <code>Cycles({...})</code> expression into the 0-based array
   * form.
   *
   * @return <code>null</code> if the expression isn't a valid permutation
   */
  public static int[] toPermutation(IExpr expr, EvalEngine engine) {
    if (expr.isAST(S.Cycles, 2)) {
      if (expr.first().isEmptyList()) {
        return new int[0];
      }
      expr = engine.evaluate(F.unaryAST1(S.PermutationList, expr));
    }
    if (expr.isList()) {
      return Permutations.fromList((IAST) expr);
    }
    return null;
  }

  /**
   * Convert the 0-based array form into a <code>Cycles({...})</code> expression.
   */
  public static IExpr toCycles(int[] permutation, EvalEngine engine) {
    if (Permutations.isIdentity(permutation)) {
      return F.Cycles(F.CEmptyList);
    }
    return engine.evaluate(F.unaryAST1(S.PermutationCycles, Permutations.toList(permutation)));
  }

  private static IExpr toExpr(int[] permutation, boolean cycles, EvalEngine engine) {
    return cycles ? toCycles(permutation, engine) : Permutations.toList(permutation);
  }

  /**
   * Convert a group expression like <code>PermutationGroup({...}), SymmetricGroup(n),...</code>
   * into a permutation group.
   *
   * @return <code>null</code> if the expression isn't a valid group
   */
  public static PermGroups toGroup(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return null;
    }
    IAST group = (IAST) expr;
    try {
      if (group.isAST(S.PermutationGroup, 2) && group.arg1().isList()) {
        IAST gens = (IAST) group.arg1();
        List<int[]> list = new ArrayList<int[]>(gens.argSize());
        for (int i = 1; i < gens.size(); i++) {
          int[] permutation = toPermutation(gens.get(i), engine);
          if (permutation == null) {
            return null;
          }
          list.add(permutation);
        }
        if (list.isEmpty()) {
          list.add(new int[0]);
        }
        return new PermGroups(list);
      }
      if (group.isAST(S.AbelianGroup, 2) && group.arg1().isList()) {
        IAST orders = (IAST) group.arg1();
        int[] cyclicOrders = new int[orders.argSize()];
        int degree = 0;
        for (int i = 1; i < orders.size(); i++) {
          cyclicOrders[i - 1] = orders.get(i).toIntDefault();
          if (cyclicOrders[i - 1] < 1) {
            return null;
          }
          degree += cyclicOrders[i - 1];
          if (degree > MAX_DEGREE) {
            return null;
          }
        }
        return NamedGroups.abelianGroup(cyclicOrders);
      }
      if (group.isAST0()) {
        int[][][] cycles = mathieuGenerators(group.head());
        if (cycles != null) {
          return new PermGroups(fromCycles(cycles), maxPoint(cycles));
        }
      }
      if (group.isAST1()) {
        int n = group.arg1().toIntDefault();
        if (n < 1 || n > MAX_DEGREE) {
          return null;
        }
        if (group.head() == S.SymmetricGroup) {
          return NamedGroups.symmetricGroup(n);
        }
        if (group.head() == S.AlternatingGroup) {
          return NamedGroups.alternatingGroup(n);
        }
        if (group.head() == S.CyclicGroup) {
          return NamedGroups.cyclicGroup(n);
        }
        if (group.head() == S.DihedralGroup) {
          if (n == 2) {
            // WMA uses the generators Cycles({{1,2}}) and Cycles({{3,4}})
            List<int[]> list = new ArrayList<int[]>(2);
            list.add(new int[] {1, 0, 2, 3});
            list.add(new int[] {0, 1, 3, 2});
            return new PermGroups(list, 4);
          }
          return NamedGroups.dihedralGroup(n);
        }
      }
    } catch (ValueError ve) {
      //
    }
    return null;
  }

  // The generators of the Mathieu groups are the standard generators a, b of the ATLAS of Finite
  // Group Representations, as cycles of 1-based points.

  /** Generators of the Mathieu group M11 on 11 points. */
  private static final int[][][] M11 = {//
      {{2, 10}, {4, 11}, {5, 7}, {8, 9}}, //
      {{1, 4, 3, 8}, {2, 5, 6, 9}}};

  /** Generators of the Mathieu group M12 on 12 points. */
  private static final int[][][] M12 = {//
      {{1, 4}, {3, 10}, {5, 11}, {6, 12}}, //
      {{1, 8, 9}, {2, 3, 4}, {5, 12, 11}, {6, 10, 7}}};

  /** Generators of the Mathieu group M22 on 22 points. */
  private static final int[][][] M22 = {//
      {{1, 13}, {2, 8}, {3, 16}, {4, 12}, {6, 22}, {7, 17}, {9, 10}, {11, 14}}, //
      {{1, 22, 3, 21}, {2, 18, 4, 13}, {5, 12}, {6, 11, 7, 15}, {8, 14, 20, 10}, {17, 19}}};

  /** Generators of the Mathieu group M23 on 23 points. */
  private static final int[][][] M23 = {//
      {{1, 2}, {3, 4}, {7, 8}, {9, 10}, {13, 14}, {15, 16}, {19, 20}, {21, 22}}, //
      {{1, 16, 11, 3}, {2, 9, 21, 12}, {4, 5, 8, 23}, {6, 22, 14, 18}, {13, 20}, {15, 17}}};

  /** Generators of the Mathieu group M24 on 24 points. */
  private static final int[][][] M24 = {//
      {{1, 4}, {2, 7}, {3, 17}, {5, 13}, {6, 9}, {8, 15}, {10, 19}, {11, 18}, {12, 21}, {14, 16},
          {20, 24}, {22, 23}}, //
      {{1, 4, 6}, {2, 21, 14}, {3, 9, 15}, {5, 18, 10}, {13, 17, 16}, {19, 24, 23}}};

  /**
   * The generators of <code>MathieuGroupM11()</code>, ..., <code>MathieuGroupM24()</code>.
   *
   * @return <code>null</code> if <code>head</code> is not one of these
   */
  private static int[][][] mathieuGenerators(IExpr head) {
    if (head == S.MathieuGroupM11) {
      return M11;
    }
    if (head == S.MathieuGroupM12) {
      return M12;
    }
    if (head == S.MathieuGroupM22) {
      return M22;
    }
    if (head == S.MathieuGroupM23) {
      return M23;
    }
    if (head == S.MathieuGroupM24) {
      return M24;
    }
    return null;
  }

  private static int maxPoint(int[][][] generators) {
    int max = 0;
    for (int[][] generator : generators) {
      for (int[] cycle : generator) {
        for (int point : cycle) {
          max = Math.max(max, point);
        }
      }
    }
    return max;
  }

  /** The 0-based array forms of permutations given as cycles of 1-based points. */
  private static List<int[]> fromCycles(int[][][] generators) {
    final int degree = maxPoint(generators);
    List<int[]> list = new ArrayList<int[]>(generators.length);
    for (int[][] generator : generators) {
      int[] permutation = Permutations.identity(degree);
      for (int[] cycle : generator) {
        for (int i = 0; i < cycle.length; i++) {
          permutation[cycle[i] - 1] = cycle[(i + 1) % cycle.length] - 1;
        }
      }
      list.add(permutation);
    }
    return list;
  }

  private static IExpr toGroupExpr(List<int[]> generators, EvalEngine engine) {
    IASTAppendable gens = F.ListAlloc(generators.size());
    for (int[] generator : generators) {
      if (!Permutations.isIdentity(generator)) {
        gens.append(toCycles(generator, engine));
      }
    }
    return F.unaryAST1(S.PermutationGroup, gens);
  }

  private static final class PermutationFunction extends AbstractFunctionEvaluator {
    static final int INVERSE = 0;
    static final int POWER = 1;
    static final int ORDER = 2;
    static final int SUPPORT = 3;
    static final int LENGTH = 4;
    static final int MAX = 5;
    static final int MIN = 6;

    private final int kind;

    PermutationFunction(int kind) {
      this.kind = kind;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.PermutationGroup, 2) && arg1.first().isList()
          && (kind == SUPPORT || kind == MAX || kind == MIN)) {
        // the points moved by some generator of the group
        IASTAppendable union = F.ast(S.Union, arg1.first().argSize());
        for (IExpr generator : (IAST) arg1.first()) {
          union.append(F.unaryAST1(S.PermutationSupport, generator));
        }
        IExpr support = engine.evaluate(union);
        if (!support.isList()) {
          return F.NIL;
        }
        if (kind == SUPPORT) {
          return support;
        }
        if (support.argSize() == 0) {
          return kind == MAX ? F.C0 : F.CInfinity;
        }
        return kind == MAX ? support.last() : support.first();
      }
      final boolean cycles = arg1.isAST(S.Cycles, 2);
      if (!cycles && !arg1.isList()) {
        return F.NIL;
      }
      if (cycles && arg1.first().isList()) {
        final IExpr largePoints = withLargePoints((IAST) arg1.first(), kind);
        if (largePoints.isPresent()) {
          return largePoints;
        }
      }
      int[] permutation = toPermutation(arg1, engine);
      if (permutation == null) {
        // `1` is not a valid permutation.
        return Errors.printMessage(ast.topHead(), "perm", F.List(arg1), engine);
      }
      switch (kind) {
        case INVERSE:
          return toExpr(Permutations.inverse(permutation), cycles, engine);
        case POWER:
          if (ast.arg2().isInteger()) {
            return toExpr(
                Permutations.power(permutation, ((org.matheclipse.core.interfaces.IInteger) ast
                    .arg2()).toBigNumerator()),
                cycles, engine);
          }
          return F.NIL;
        case ORDER:
          return Permutations.order(permutation);
        case SUPPORT: {
          int[] support = Permutations.support(permutation);
          IASTAppendable list = F.ListAlloc(support.length);
          for (int i = 0; i < support.length; i++) {
            list.append(F.ZZ(support[i] + 1));
          }
          return list;
        }
        case LENGTH:
          return F.ZZ(Permutations.length(permutation));
        case MAX: {
          int max = Permutations.max(permutation);
          return max < 0 ? F.C0 : F.ZZ(max + 1);
        }
        case MIN: {
          int min = Permutations.min(permutation);
          return min < 0 ? F.CInfinity : F.ZZ(min + 1);
        }
        default:
          return F.NIL;
      }
    }

    /** A permutation of at most this many points is written out as a list. */
    private static final IInteger MAX_LISTED_POINT = F.ZZ(1 << 20);

    /**
     * The properties which the disjoint <code>cycles</code> show without the list of all images, if
     * a point is too large for such a list.
     *
     * @return {@link F#NIL} if all points are small, the cycles aren't disjoint cycles of positive
     *         integers, or for a function which needs the images
     */
    private static @AllowNIL IExpr withLargePoints(IAST cycles, int kind) {
      if (kind == INVERSE || kind == POWER) {
        return F.NIL;
      }
      final Set<IInteger> listed = new HashSet<IInteger>();
      // the points which are moved
      final TreeSet<IInteger> points = new TreeSet<IInteger>();
      IInteger order = F.C1;
      for (IExpr cycle : cycles) {
        if (!cycle.isList()) {
          return F.NIL;
        }
        for (IExpr point : (IAST) cycle) {
          if (!point.isInteger() || !point.isPositive() || !listed.add((IInteger) point)) {
            return F.NIL;
          }
          if (cycle.argSize() > 1) {
            points.add((IInteger) point);
          }
        }
        if (cycle.argSize() > 1) {
          order = order.lcm(F.ZZ(cycle.argSize()));
        }
      }
      if (points.isEmpty() || points.last().isLE(MAX_LISTED_POINT)) {
        return F.NIL;
      }
      switch (kind) {
        case ORDER:
          return order;
        case SUPPORT:
          return F.ListAlloc(points);
        case LENGTH:
          return F.ZZ(points.size());
        case MAX:
          return points.last();
        case MIN:
          return points.first();
        default:
          return F.NIL;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return kind == POWER ? ARGS_2_2 : ARGS_1_1;
    }
  }

  /** The largest degree of a symmetric group whose order is written out. */
  private static final int MAX_FACTORIAL_ORDER = 10000;

  /**
   * The order of a cyclic, dihedral, abelian, symmetric or alternating group from its parameters,
   * without its elements or generators.
   *
   * @return {@link F#NIL} for any other group
   */
  private static @AllowNIL IExpr orderOfNamedGroup(IExpr group) {
    if (group.isAST(S.AbelianGroup, 2) && group.first().isList()
        && ((IAST) group.first()).forAll(n -> n.isInteger() && n.isPositive())) {
      IInteger order = F.C1;
      for (IExpr n : (IAST) group.first()) {
        order = order.multiply((IInteger) n);
      }
      return order;
    }
    if (group.isAST1() && group.first().isZero() && (group.head() == S.SymmetricGroup
        || group.head() == S.AlternatingGroup || group.head() == S.CyclicGroup)) {
      // the trivial group
      return F.C1;
    }
    if (group.isAST1() && group.first().isInteger() && group.first().isPositive()) {
      final IInteger n = (IInteger) group.first();
      if (group.head() == S.CyclicGroup) {
        return n;
      }
      if (group.head() == S.DihedralGroup) {
        return n.multiply(2);
      }
      final boolean alternating = group.head() == S.AlternatingGroup;
      if (alternating || group.head() == S.SymmetricGroup) {
        final int degree = n.toIntDefault();
        if (degree > 0 && degree <= MAX_FACTORIAL_ORDER) {
          final IInteger order = AbstractIntegerSym.factorial(degree);
          return alternating && degree >= 2 ? order.quotient(F.C2) : order;
        }
      }
    }
    return F.NIL;
  }

  private static final class GroupFunction extends AbstractFunctionEvaluator {
    static final int ORDER = 0;
    static final int ELEMENTS = 1;
    static final int GENERATORS = 2;
    static final int ORBITS = 3;
    static final int STABILIZER = 4;
    static final int ELEMENTQ = 5;
    static final int TABLE = 6;
    static final int SUPPORT = 7;
    static final int POSITION = 8;

    private final int kind;

    GroupFunction(int kind) {
      this.kind = kind;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (kind == ORDER) {
        IExpr order = orderOfNamedGroup(ast.arg1());
        if (order.isPresent()) {
          return order;
        }
      }
      PermGroups group = toGroup(ast.arg1(), engine);
      if (group == null) {
        if (kind != ELEMENTQ
            && !(ast.arg1().isAST() && ast.arg1().head().toString().contains("Group"))) {
          // `1` is not a valid group.
          return Errors.printMessage(ast.topHead(), "grp", F.list(ast.arg1()), engine);
        }
        return kind == ELEMENTQ && ast.arg1().isAST(S.PermutationGroup) ? S.False : F.NIL;
      }
      try {
        switch (kind) {
          case ORDER:
            return group.order();
          case GENERATORS: {
            List<int[]> generators = group.generators();
            if (ast.arg1().isAST(S.SymmetricGroup, 2) && generators.size() == 2) {
              // WMA lists the transposition first
              generators = Arrays.asList(generators.get(1), generators.get(0));
            } else if (ast.arg1().isAST(S.DihedralGroup, 2) && generators.size() == 2
                && ast.arg1().first().toIntDefault() >= 3) {
              // WMA lists the reflection, which fixes the point 1, first
              final int n = group.degree();
              int[] reflection = new int[n];
              for (int i = 0; i < n; i++) {
                reflection[i] = (n - i) % n;
              }
              generators = Arrays.asList(reflection, generators.get(0));
            }
            IASTAppendable list = F.ListAlloc(generators.size());
            for (int[] generator : generators) {
              if (!Permutations.isIdentity(generator)) {
                list.append(toCycles(generator, engine));
              }
            }
            return list;
          }
          case ELEMENTS: {
            List<int[]> elements = group.elements(MAX_ELEMENTS);
            if (elements == null) {
              return F.NIL;
            }
            if (ast.isAST2()) {
              // only the elements at the given positions
              IExpr positions = ast.arg2();
              if (positions.isList()) {
                IAST list = (IAST) positions;
                IASTAppendable result = F.ListAlloc(list.argSize());
                for (int i = 1; i < list.size(); i++) {
                  int position = list.get(i).toIntDefault();
                  if (position < 0) {
                    // counted from the end
                    position += elements.size() + 1;
                  }
                  if (position < 1 || position > elements.size()) {
                    // Rank `1` is incompatible with group of order `2`.
                    return Errors.printMessage(S.GroupElements, "lrank",
                        F.list(list.get(i), F.ZZ(elements.size())), engine);
                  }
                  result.append(toCycles(elements.get(position - 1), engine));
                }
                return result;
              }
              return F.NIL;
            }
            IASTAppendable result = F.ListAlloc(elements.size());
            for (int[] element : elements) {
              result.append(toCycles(element, engine));
            }
            return result;
          }
          case POSITION:
            return position(ast, group, engine);
          case ORBITS:
            return orbits(ast, group);
          case STABILIZER:
            return stabilizer(ast, group, engine);
          case SUPPORT:
            return support(group);
          case ELEMENTQ: {
            int[] permutation = toPermutation(ast.arg2(), engine);
            if (permutation == null) {
              return S.False;
            }
            return F.booleSymbol(group.contains(permutation));
          }
          case TABLE: {
            List<int[]> elements = group.elements(MAX_TABLE_SIZE);
            if (elements == null) {
              return F.NIL;
            }
            final int n = elements.size();
            IASTAppendable table = F.ListAlloc(n);
            for (int i = 0; i < n; i++) {
              IASTAppendable row = F.ListAlloc(n);
              for (int j = 0; j < n; j++) {
                int[] product = Permutations.mul(elements.get(i), elements.get(j));
                int index = java.util.Collections.binarySearch(elements, product, Arrays::compare);
                row.append(F.ZZ(index + 1));
              }
              table.append(row);
            }
            return table;
          }
          default:
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(ast.topHead(), rex);
      }
      return F.NIL;
    }

    /**
     * <code>GroupElementPosition(group, g)</code> - the position of <code>g</code> in
     * <code>GroupElements(group)</code>, computed from a stabilizer chain without listing the
     * elements.
     */
    private static @AllowNIL IExpr position(final IAST ast, PermGroups group,
        EvalEngine engine) {
      if (!ast.isAST2()) {
        return F.NIL;
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isList()) {
        IASTAppendable result = F.ListAlloc(arg2.argSize());
        for (IExpr element : (IAST) arg2) {
          IExpr position = position(element, group, engine);
          if (position.isNIL()) {
            return F.NIL;
          }
          result.append(position);
        }
        return result;
      }
      return position(arg2, group, engine);
    }

    private static @AllowNIL IExpr position(IExpr element, PermGroups group, EvalEngine engine) {
      int[] permutation = toPermutation(element, engine);
      if (permutation == null) {
        return F.NIL;
      }
      if (!group.contains(permutation)) {
        // Permutation `1` does not belong to the group.
        return Errors.printMessage(S.GroupElementPosition, "noin", F.list(element), engine);
      }
      final int degree = group.degree();
      int[] g = Permutations.identity(degree);
      System.arraycopy(permutation, 0, g, 0, Math.min(permutation.length, degree));
      // the elements are sorted by their images of 0, 1, 2, ...; those which agree with g on the
      // points before i are g*s for s in the pointwise stabilizer G_i of these points, and their
      // image of i is g[o] for o in the orbit of i under G_i
      IInteger rank = F.C1;
      PermGroups stabilizer = group;
      for (int i = 0; i < degree; i++) {
        engine.checkTimeLimit();
        IInteger order = stabilizer.order();
        if (order.isOne()) {
          break;
        }
        PermGroups next = stabilizer.stabilizer(i);
        int smaller = 0;
        for (int point : stabilizer.orbit(i)) {
          if (g[point] < g[i]) {
            smaller++;
          }
        }
        if (smaller > 0) {
          rank = rank.add(next.order().multiply(F.ZZ(smaller)));
        }
        stabilizer = next;
      }
      return rank;
    }

    private static IAST toOrbit(int[] orbit) {
      IASTAppendable list = F.ListAlloc(orbit.length);
      for (int i = 0; i < orbit.length; i++) {
        list.append(F.ZZ(orbit[i] + 1));
      }
      return list;
    }

    private static @AllowNIL IExpr orbits(final IAST ast, PermGroups group) {
      if (ast.isAST2()) {
        if (!ast.arg2().isList()) {
          return F.NIL;
        }
        IAST points = (IAST) ast.arg2();
        IASTAppendable result = F.ListAlloc(points.argSize());
        boolean[] seen = new boolean[group.degree()];
        for (int i = 1; i < points.size(); i++) {
          int point = points.get(i).toIntDefault();
          if (point < 1) {
            return F.NIL;
          }
          if (point > group.degree()) {
            // a fixed point of the group
            IAST orbit = F.List(points.get(i));
            if (result.indexOf(orbit) < 0) {
              result.append(orbit);
            }
            continue;
          }
          if (!seen[point - 1]) {
            int[] orbit = group.orbit(point - 1);
            for (int j = 0; j < orbit.length; j++) {
              seen[orbit[j]] = true;
            }
            result.append(toOrbit(orbit));
          }
        }
        return result;
      }
      List<int[]> orbits = group.orbits();
      IASTAppendable result = F.ListAlloc(orbits.size());
      for (int[] orbit : orbits) {
        // WMA also lists the fixed points up to the largest moved point
        result.append(toOrbit(orbit));
      }
      return result;
    }

    /** The sorted list of the points which are moved by at least one generator. */
    private static IExpr support(PermGroups group) {
      boolean[] moved = new boolean[group.degree()];
      for (int[] generator : group.generators()) {
        for (int i = 0; i < generator.length && i < moved.length; i++) {
          if (generator[i] != i) {
            moved[i] = true;
          }
        }
      }
      IASTAppendable result = F.ListAlloc();
      for (int i = 0; i < moved.length; i++) {
        if (moved[i]) {
          result.append(F.ZZ(i + 1));
        }
      }
      return result;
    }

    private static @AllowNIL IExpr stabilizer(final IAST ast, PermGroups group, EvalEngine engine) {
      IAST points = ast.arg2().isList() ? (IAST) ast.arg2() : F.List(ast.arg2());
      for (int i = 1; i < points.size(); i++) {
        int point = points.get(i).toIntDefault();
        if (point < 1) {
          return F.NIL;
        }
        if (point <= group.degree()) {
          group = group.stabilizer(point - 1);
        }
      }
      return toGroupExpr(group.generators(), engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      switch (kind) {
        case STABILIZER:
        case ELEMENTQ:
        case POSITION:
          return ARGS_2_2;
        case ORBITS:
        case ELEMENTS:
          return ARGS_1_2;
        default:
          return ARGS_1_1;
      }
    }
  }

  /**
   * <code>CayleyGraph(group)</code> - the directed graph on the elements of the group, numbered as
   * <code>GroupElements</code> lists them, with an edge from an element to its product with each
   * of the generators.
   */
  private static final class CayleyGraph extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr elements = engine.evaluate(F.unaryAST1(S.GroupElements, ast.arg1()));
      IExpr generators = engine.evaluate(F.unaryAST1(S.GroupGenerators, ast.arg1()));
      if (!elements.isList() || !generators.isList()) {
        return F.NIL;
      }
      java.util.Map<IExpr, Integer> numbers = new java.util.HashMap<>();
      for (int i = 1; i <= elements.argSize(); i++) {
        numbers.put(elements.getAt(i), i);
      }
      final int n = elements.argSize();
      IASTAppendable edges = F.ListAlloc(n * generators.argSize());
      for (int i = 1; i <= n; i++) {
        engine.checkTimeLimit();
        for (IExpr generator : (IAST) generators) {
          Integer product = numbers
              .get(engine.evaluate(F.binaryAST2(S.PermutationProduct, elements.getAt(i), generator)));
          if (product == null) {
            return F.NIL;
          }
          edges.append(F.DirectedEdge(F.ZZ(i), F.ZZ(product)));
        }
      }
      IASTAppendable graph = F.ast(S.Graph);
      graph.append(F.mapRange(1, n + 1, i -> F.ZZ(i)));
      graph.append(edges);
      graph.appendArgs(ast.rest());
      return graph;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private PermutationGroupFunctions() {}
}
