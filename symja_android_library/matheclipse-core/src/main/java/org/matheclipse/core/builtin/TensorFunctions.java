package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.generic.PredicateSort;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IArraySymbol;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ISymbolicArray;
import org.matheclipse.core.interfaces.ITensorAccess;
import org.matheclipse.core.visit.VisitorLevelSpecification;
import org.matheclipse.external.fastutil.ints.IntList;
import org.matheclipse.parser.trie.Trie;

public class TensorFunctions {
  /**
   * Test if the 0-based <code>position</code> lies inside a tensor of dimensions
   * <code>tensorDim</code>.
   */
  private static boolean insideTensor(int[] tensorDim, int[] position) {
    for (int d = 0; d < position.length; d++) {
      if (position[d] < 0 || position[d] >= tensorDim[d]) {
        return false;
      }
    }
    return true;
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.ArrayReduce.setEvaluator(new ArrayReduce());
      S.ArrayReshape.setEvaluator(new ArrayReshape());
      S.Ordering.setEvaluator(new Ordering());
      S.HodgeDual.setEvaluator(new HodgeDual());
      S.KroneckerProduct.setEvaluator(new KroneckerProduct());
      S.LeviCivitaTensor.setEvaluator(new LeviCivitaTensor());
      S.ListConvolve.setEvaluator(new ListConvolve());
      S.ListCorrelate.setEvaluator(new ListCorrelate());
      S.ListDeconvolve
          .setEvaluator(new org.matheclipse.core.reflection.system.ListDeconvolve());
      S.SymbolicDeltaProductArray.setEvaluator(new SymbolicDeltaProductArray());
      S.SymbolicOnesArray.setEvaluator(new SymbolicOnesArray());
      S.SymbolicIdentityArray.setEvaluator(new SymbolicIdentityArray());
      S.SymbolicZerosArray.setEvaluator(new SymbolicZerosArray());
      S.TensorDimensions.setEvaluator(new TensorDimensions());
      S.TensorRank.setEvaluator(new TensorRank());
      S.TensorSymmetry.setEvaluator(new TensorSymmetry());
      S.TensorWedge.setEvaluator(new TensorWedge());

      S.AffineTransform.setEvaluator(new AffineTransform());
      S.GeometricTransformation.setEvaluator(new GeometricTransformation());
      S.ReflectionTransform.setEvaluator(new ReflectionTransform());
      S.ScalingTransform.setEvaluator(new ScalingTransform());
      S.RotationTransform.setEvaluator(new RotationTransform());
      S.ShearingTransform.setEvaluator(new ShearingTransform());
      S.TransformationFunction.setEvaluator(new TransformationFunction());
      S.TranslationTransform.setEvaluator(new TranslationTransform());
    }
  }

  /**
   * Embed the <code>dim x dim</code> linear part <code>linear</code> and the translation vector
   * <code>translation</code> into the <code>(dim+1) x (dim+1)</code> homogeneous transformation
   * matrix <code>{{linear, translation}, {0, ..., 0, 1}}</code>.
   *
   * @param linear the <code>dim x dim</code> linear part of the transformation
   * @param translation the translation vector or <code>null</code> if the transformation doesn't
   *        translate
   * @param dim the dimension of the transformation
   */
  private static IAST homogeneousMatrix(IAST linear, IAST translation, int dim) {
    return F.mapRange(0, dim + 1, i -> {
      if (i == dim) {
        // last row {0, ..., 0, 1}
        return F.mapRange(0, dim + 1, j -> j == dim ? F.C1 : F.C0);
      }
      IAST row = (IAST) linear.get(i + 1);
      return F.mapRange(0, dim + 1, j -> j == dim //
          ? (translation == null ? F.C0 : translation.get(i + 1)) //
          : row.get(j + 1));
    });
  }

  /**
   * The squared euclidean norm <code>Sum(Abs(vector_k)^2)</code> of <code>vector</code>.
   *
   * @param vector a vector with <code>dim</code> elements
   * @param dim the number of elements of <code>vector</code>
   * @param engine the evaluation engine
   */
  private static IExpr squaredNorm(IAST vector, int dim, EvalEngine engine) {
    return engine.evaluate(F.mapRange(S.Plus, 0, dim, k -> F.Sqr(F.Abs(vector.get(k + 1)))));
  }

  /**
   * The <code>dim x dim</code> matrix of a scaling by the factor <code>s</code> along the direction
   * <code>direction</code>:
   * <code>KroneckerDelta(i,j) + (s-1)*direction_i*Conjugate(direction_j) / magnitude</code>.
   *
   * <p>
   * The entries are built as a single fraction, so that for example the symbolic diagonal entry is
   * printed as <code>1/2*(1+s)</code> instead of <code>1/2+s/2</code>.
   *
   * @param s the scaling factor
   * @param direction the direction vector along which is scaled
   * @param magnitude the squared norm of <code>direction</code>; must not be zero
   * @param dim the number of elements of <code>direction</code>
   */
  private static IAST directionalScalingMatrix(IExpr s, IAST direction, IExpr magnitude, int dim) {
    return F.mapRange(0, dim, i -> F.mapRange(0, dim, j -> {
      IExpr entry =
          F.Times(F.Plus(F.CN1, s), direction.get(i + 1), F.Conjugate(direction.get(j + 1)));
      return F.Divide(i == j ? F.Plus(magnitude, entry) : entry, magnitude);
    }));
  }

  /**
   * Move the fixed point of <code>transform</code> from the origin to the point <code>p</code> with
   * <code>TranslationTransform(p) . transform . TranslationTransform(-p)</code>. The {@link S#Dot}
   * operator fuses the three {@link S#TransformationFunction}s into a single one.
   *
   * @param transform the transformation which leaves the origin fixed
   * @param p the point which should be left fixed
   * @param dim the dimension of <code>transform</code>; <code>p</code> has to be a vector with
   *        <code>dim</code> elements, otherwise the homogeneous matrices wouldn't be composable
   */
  private static @AllowNIL IExpr centeredTransform(IExpr transform, IExpr p, int dim) {
    if (p.isVector() == dim) {
      return F.Dot(F.TranslationTransform(p), transform, F.TranslationTransform(F.Negate(p)));
    }
    return F.NIL;
  }

  private static class AffineTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int[] dims = arg1.isMatrix(false);
      if (dims != null) {
        if (dims[0] != dims[1] || dims[0] == 0) {
          return F.NIL;
        }
        // AffineTransform(m) maps the vector r to m.r
        return F
            .TransformationFunction(homogeneousMatrix((IAST) arg1.normal(false), null, dims[0]));
      }
      if (arg1.isList2()) {
        // AffineTransform({m, v}) maps the vector r to m.r+v
        IExpr m = arg1.first();
        IExpr v = arg1.second();
        int[] mDims = m.isMatrix(false);
        if (mDims != null && mDims[0] == mDims[1] && mDims[0] > 0 && v.isVector() == mDims[0]) {
          return F.TransformationFunction(
              homogeneousMatrix((IAST) m.normal(false), (IAST) v.normal(false), mDims[0]));
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }
  }

  private static final class ArrayReduce extends AbstractEvaluator {
    /**
     * Reduce a sparse array, with one evaluation of <code>f</code> for all the vectors which only
     * have default values.
     *
     * @return {@link F#NIL} if a value of <code>f</code> isn't an element or if no level is left
     */
    private static @AllowNIL IExpr reduceSparse(IExpr f, SparseArrayExpr array, int[] levels,
        EvalEngine engine) {
      final SparseArrayExpr reduced =
          array.reduceLevels(levels, list -> engine.evaluate(F.unaryAST1(f, list)));
      return reduced != null ? reduced.normal(false) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr array = ast.arg2();
      if (!array.isList() && !array.isSparseArray()) {
        return F.NIL;
      }
      final IExpr f = ast.arg1();
      final IntList dimensions = LinearAlgebraUtil.dimensions((ITensorAccess) array, S.List);
      final int depth = dimensions.size();
      final IExpr arg3 = ast.arg3();
      final int[] levels;
      if (arg3.isList()) {
        if (arg3.isEmptyList()) {
          // no level is reduced: f of every element
          return F.Map(f, array.normal(false), F.list(F.ZZ(depth)));
        }
        final int[] list = Validate.checkListOfInts(ast, arg3, 1, depth, engine);
        if (list == null) {
          return F.NIL;
        }
        levels = Arrays.stream(list).distinct().toArray();
      } else {
        levels = new int[] {arg3.toIntDefault()};
        if (levels[0] < 1 || levels[0] > depth) {
          return F.NIL;
        }
      }
      if (array instanceof SparseArrayExpr) {
        final IExpr reduced = reduceSparse(f, (SparseArrayExpr) array, levels, engine);
        if (reduced.isPresent()) {
          return reduced;
        }
      }
      // the elements at the levels become lists at the last level, in the order of the levels
      final IASTAppendable groups = F.ListAlloc(depth);
      for (int i = 1; i <= depth; i++) {
        final int level = i;
        if (Arrays.stream(levels).noneMatch(x -> x == level)) {
          groups.append(F.list(F.ZZ(i)));
        }
      }
      final int otherLevels = groups.argSize();
      if (otherLevels > 0 && dimensions.contains(0)) {
        // nested lists without elements don't show the dimensions of the result
        return F.NIL;
      }
      groups.append(F.mapRange(0, levels.length, i -> F.ZZ(levels[i])));
      final IExpr lists = engine.evaluate(F.Flatten(array, groups));
      if (!lists.isList() && !lists.isSparseArray()) {
        return F.NIL;
      }
      if (otherLevels == 0) {
        return F.unaryAST1(f, lists);
      }
      return F.Map(f, lists instanceof SparseArrayExpr
          ? ((SparseArrayExpr) lists).nestedParts(otherLevels)
          : lists, F.list(F.ZZ(otherLevels)));
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }


  /**
   *
   *
   * <pre>
   * ArrayReshape(list - of - values, list - of - dimension)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>list-of-values</code> elements reshaped as nested list with dimensions
   * according to the <code>list-of-dimension</code>.
   *
   * </blockquote>
   *
   * <pre>
   * ArrayReshape(list - of - values, list - of - dimension, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Use <code>expr</code> to fill up elements, if there are too little elements in the <code>
   * list-of-values</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * A list of non-negative integers is expected at position 2. The optional third argument
   * <code>x</code> is used to fill up the structure:
   *
   * <pre>
   * &gt;&gt; ArrayReshape({a, b, c, d, e, f}, {2, 3, 3, 2}, x)
   * {{{{a,b},{c,d},{e,f}},{{x,x},{x,x},{x,x}},{{x,x},{x,x},{x,x}}},{{{x,x},{x,x},{x,x}},{{x,x},{x,x},{x,x}},{{x,x},{x,x},{x,x}}}}
   * </pre>
   *
   * <p>
   * Ignore unnecessary elements
   *
   * <pre>
   * &gt;&gt; ArrayReshape(Range(1000), {3, 2, 2})
   * {{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}}}
   * </pre>
   */
  private static final class ArrayReshape extends AbstractEvaluator {
    static class Reshaper {
      final IAST list;
      final int[] dimension;
      final IExpr padding;
      int listPosition;

      public Reshaper(IAST list, int[] dimension, IExpr padding) {
        this.list = list;
        this.dimension = dimension;
        this.padding = padding;
        listPosition = 1;
      }

      /**
       * @param dimensionIndex the dimension[dimensionIndex] which should be used on this recursion
       *        level.
       * @return
       */
      public IAST recursiveCall(int dimensionIndex) {
        int dim = dimension[dimensionIndex];
        if (dimension.length == dimensionIndex + 1) {
          return F.mapRange(0, dim, i -> {
            if (list.size() <= listPosition) {
              return padding;
            }
            return list.get(listPosition++);
          });
        } else {
          return F.mapRange(0, dim, i -> recursiveCall(dimensionIndex + 1));
        }
      }
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof SparseArrayExpr) {
        final int[] newDimension = dimensions(ast.arg2());
        if (newDimension != null && newDimension.length > 0) {
          final SparseArrayExpr reshaped = ((SparseArrayExpr) arg1).reshape(newDimension,
              ast.isAST3() ? ast.arg3() : F.C0);
          if (reshaped != null) {
            return reshaped;
          }
        }
      }
      if (!arg1.isList()) {
        arg1 = arg1.normal(false);
      }
      if (!arg1.isList()) {
        // an unevaluated SparseArray(...) call whose rules were rejected is no array either
        // List or SparseArray or structured array expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "listrp", ast, 1, engine);
      }
      final int[] dimension = dimensions(ast.arg2());
      if (dimension == null) {
        // Single or list of non-negative machine-sized integers expected at position `1` of `2`.
        // the message names the dimensions as the position
        return Errors.printMessage(ast.topHead(), "ilsmn", F.list(ast.arg2(), ast), engine);
      }
      // the elements are taken in the order of a full flattening, also from a ragged list
      final IAST list = EvalAttributes.flattenDeep(S.List, (IAST) arg1).orElse((IAST) arg1);
      final IExpr padding = ast.isAST3() ? ast.arg3() : F.C0;
      if (dimension.length == 0) {
        // the scalar of rank 0 is the first element
        return list.isEmpty() ? padding : list.arg1();
      }
      long size = 1;
      for (int d : dimension) {
        size *= d;
        if (size > Config.MAX_AST_SIZE) {
          ASTElementLimitExceeded.throwIt(size);
        }
      }
      return new Reshaper(list, dimension, padding).recursiveCall(0);
    }

    /**
     * The dimensions of the reshaped array: a non-negative machine integer <code>n</code> is the
     * same as <code>{n}</code>.
     *
     * @return <code>null</code> if <code>dims</code> isn't a non-negative machine integer or a
     *         list of them
     */
    private static int[] dimensions(IExpr dims) {
      if (dims.isInteger()) {
        final int n = dims.toIntDefault();
        return n >= 0 ? new int[] {n} : null;
      }
      if (!dims.isList()) {
        return null;
      }
      final IAST list = (IAST) dims;
      final int[] result = new int[list.argSize()];
      for (int i = 1; i < list.size(); i++) {
        final IExpr d = list.get(i);
        final int n = d.isInteger() ? d.toIntDefault() : -1;
        if (n < 0) {
          return null;
        }
        result[i - 1] = n;
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  private static class HodgeDual extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Normalize to a dense nested list
      IExpr tensorExpr = ast.arg1().normal(false);
      if (!tensorExpr.isList()) {
        if (ast.isAST2() && tensorExpr.isNumber()) {
          // the dual of a scalar x in dimension n is x*LeviCivitaTensor(n)
          int dim = ast.arg2().toIntDefault();
          if (dim > 0) {
            return engine.evaluate(F.Times(tensorExpr, F.LeviCivitaTensor(F.ZZ(dim), S.List)));
          }
        }
        return F.NIL;
      }
      IAST tensor = (IAST) tensorExpr;

      final IntList dims = LinearAlgebraUtil.dimensions(tensor);
      final int totalRank = dims.size();
      if (totalRank == 0) {
        return F.NIL;
      }

      if (ast.isAST1()) {
        // HodgeDual[tensor] — all slots must have the same dimension
        int n = dims.getInt(0);
        for (int i = 1; i < totalRank; i++) {
          if (dims.getInt(i) != n) {
            // Tensor dimensions are not all equal
            return F.NIL;
          }
        }
        int[] contractedSlots = new int[totalRank];
        for (int i = 0; i < totalRank; i++) {
          contractedSlots[i] = i;
        }
        return hodgeDualSlots(tensor, contractedSlots, new int[0], dims, n, engine);

      } else if (ast.isAST2()) {
        // HodgeDual[tensor, dim] — dualize all slots with dimension == dim
        int dim = ast.arg2().toIntDefault();
        if (F.isNotPresent(dim) || dim <= 0) {
          return F.NIL;
        }
        // no slot of the given dimension: the tensor product with LeviCivitaTensor(dim)
        int[] contractedSlots = findMatchingSlots(dims, dim);
        int[] spectatorSlots = findNonMatchingSlots(dims, dim);
        return hodgeDualSlots(tensor, contractedSlots, spectatorSlots, dims, dim, engine);

      } else { // isAST3
        // HodgeDual[tensor, dim, slots] — dualize only the given slots
        int dim = ast.arg2().toIntDefault();
        if (F.isNotPresent(dim) || dim <= 0) {
          return F.NIL;
        }
        IExpr slotsExpr = ast.arg3();
        if (!slotsExpr.isList()) {
          return F.NIL;
        }
        IAST slotsList = (IAST) slotsExpr;
        int r = slotsList.argSize();
        int[] contractedSlots = new int[r];
        boolean[] isContracted = new boolean[totalRank];
        for (int i = 0; i < r; i++) {
          int s = slotsList.get(i + 1).toIntDefault();
          if (F.isNotPresent(s)) {
            return F.NIL;
          }
          s--; // convert to 0-based
          if (s < 0 || s >= totalRank || dims.getInt(s) != dim) {
            return F.NIL;
          }
          contractedSlots[i] = s;
          isContracted[s] = true;
        }
        int spectatorCount = totalRank - r;
        int[] spectatorSlots = new int[spectatorCount];
        int j = 0;
        for (int i = 0; i < totalRank; i++) {
          if (!isContracted[i]) {
            spectatorSlots[j++] = i;
          }
        }
        return hodgeDualSlots(tensor, contractedSlots, spectatorSlots, dims, dim, engine);
      }
    }

    /**
     * Core computation: contract the given {@code contractedSlots} (0-based) using the Levi-Civita
     * tensor of the given {@code dim}. Spectator slots remain as the trailing indices of the
     * result.
     */
    private static @AllowNIL IExpr hodgeDualSlots(IAST tensor, int[] contractedSlots, int[] spectatorSlots,
        IntList dims, int dim, EvalEngine engine) {
      int r = contractedSlots.length;
      int dualRank = dim - r;
      if (dualRank < 0) {
        return F.NIL;
      }

      // Build Levi-Civita tensor as a dense nested list
      IExpr lct = engine.evaluate(F.LeviCivitaTensor(F.ZZ(dim), S.List));
      if (!lct.isList()) {
        return F.NIL;
      }
      IAST leviCivita = (IAST) lct;

      int[] spectatorDims = new int[spectatorSlots.length];
      for (int i = 0; i < spectatorSlots.length; i++) {
        spectatorDims[i] = dims.getInt(spectatorSlots[i]);
      }

      int[] freeIdx = new int[dualRank];
      int[] spectIdx = new int[spectatorSlots.length];
      int[] contrIdx = new int[r];

      IExpr result = buildHodgeDualResult(tensor, leviCivita, contractedSlots, spectatorSlots,
          spectatorDims, dim, r, dualRank, freeIdx, 0, spectIdx, contrIdx, engine);
      if (result.isNIL()) {
        return F.NIL;
      }

      // Divide by r! to compensate for antisymmetrization
      if (r > 1) {
        result = engine.evaluate(F.Divide(result, F.Factorial(F.ZZ(r))));
      }
      return result;
    }

    /**
     * Recursively build the result tensor. Outer indices are the {@code dualRank} new "free" (Hodge
     * dual) indices; inner indices are the spectator indices.
     */
    private static @AllowNIL IExpr buildHodgeDualResult(IAST tensor, IAST lct, int[] contractedSlots,
        int[] spectatorSlots, int[] spectatorDims, int dim, int r, int dualRank, int[] freeIdx,
        int freeLevel, int[] spectIdx, int[] contrIdx, EvalEngine engine) {

      if (freeLevel < dualRank) {
        IASTAppendable list = F.ListAlloc(dim);
        for (int j = 0; j < dim; j++) {
          freeIdx[freeLevel] = j;
          IExpr elem = buildHodgeDualResult(tensor, lct, contractedSlots, spectatorSlots,
              spectatorDims, dim, r, dualRank, freeIdx, freeLevel + 1, spectIdx, contrIdx, engine);
          if (elem.isNIL()) {
            return F.NIL;
          }
          list.append(elem);
        }
        return list;
      }

      // All free indices are fixed; now iterate spectator indices
      return buildSpectatorResult(tensor, lct, contractedSlots, spectatorSlots, spectatorDims, dim,
          r, dualRank, freeIdx, spectIdx, 0, contrIdx, engine);
    }

    private static @AllowNIL IExpr buildSpectatorResult(IAST tensor, IAST lct, int[] contractedSlots,
        int[] spectatorSlots, int[] spectatorDims, int dim, int r, int dualRank, int[] freeIdx,
        int[] spectIdx, int spectLevel, int[] contrIdx, EvalEngine engine) {

      if (spectLevel == spectatorDims.length) {
        // Leaf: compute the contraction over all contracted index combinations
        return computeContraction(tensor, lct, contractedSlots, spectatorSlots, spectIdx, dim, r,
            dualRank, freeIdx, contrIdx, 0, engine);
      }
      IASTAppendable list = F.ListAlloc(spectatorDims[spectLevel]);
      for (int k = 0; k < spectatorDims[spectLevel]; k++) {
        spectIdx[spectLevel] = k;
        IExpr elem = buildSpectatorResult(tensor, lct, contractedSlots, spectatorSlots,
            spectatorDims, dim, r, dualRank, freeIdx, spectIdx, spectLevel + 1, contrIdx, engine);
        if (elem.isNIL()) {
          return F.NIL;
        }
        list.append(elem);
      }
      return list;
    }

    /**
     * Recursively sum over the contracted indices, accumulating
     * {@code T[contractedIdx..., spectIdx...] * ε[contractedIdx..., freeIdx...]}.
     */
    private static IExpr computeContraction(IAST tensor, IAST lct, int[] contractedSlots,
        int[] spectatorSlots, int[] spectIdx, int dim, int r, int dualRank, int[] freeIdx,
        int[] contrIdx, int contrLevel, EvalEngine engine) {

      if (contrLevel == r) {
        // Look up ε[contrIdx..., freeIdx...]
        int[] lctIdx = new int[r + dualRank]; // equals dim
        System.arraycopy(contrIdx, 0, lctIdx, 0, r);
        System.arraycopy(freeIdx, 0, lctIdx, r, dualRank);
        IExpr lctVal = getNestedElement(lct, lctIdx);
        if (lctVal.isZero()) {
          return F.C0;
        }

        // Look up T[...] with the contracted and spectator indices mapped back to
        // their original positions in the tensor
        int totalRank = contractedSlots.length + spectatorSlots.length;
        int[] tensorIdx = new int[totalRank];
        for (int k = 0; k < contractedSlots.length; k++) {
          tensorIdx[contractedSlots[k]] = contrIdx[k];
        }
        for (int k = 0; k < spectatorSlots.length; k++) {
          tensorIdx[spectatorSlots[k]] = spectIdx[k];
        }
        IExpr tVal = getNestedElement(tensor, tensorIdx);
        if (tVal.isZero()) {
          return F.C0;
        }
        return engine.evaluate(F.Times(tVal, lctVal));
      }

      IASTAppendable plus = F.PlusAlloc(dim);
      boolean allZero = true;
      for (int i = 0; i < dim; i++) {
        contrIdx[contrLevel] = i;
        IExpr term = computeContraction(tensor, lct, contractedSlots, spectatorSlots, spectIdx, dim,
            r, dualRank, freeIdx, contrIdx, contrLevel + 1, engine);
        if (!term.isZero()) {
          plus.append(term);
          allZero = false;
        }
      }
      return allZero ? F.C0 : engine.evaluate(plus.oneIdentity0());
    }

    /**
     * Navigate a nested IAST list using a 0-based multi-index array. Returns {@link F#C0} if any
     * level is not a list or the index is out of range.
     */
    private static IExpr getNestedElement(IAST tensor, int[] indices) {
      IExpr current = tensor;
      for (int idx : indices) {
        if (!current.isList()) {
          return F.C0;
        }
        int astIdx = idx + 1; // IAST is 1-based
        if (astIdx >= ((IAST) current).size()) {
          return F.C0;
        }
        current = ((IAST) current).get(astIdx);
      }
      return current;
    }

    /** Collect the 0-based positions of all slots whose dimension equals {@code dim}. */
    private static int[] findMatchingSlots(IntList dims, int dim) {
      return findSlots(dims, dim, true);
    }

    /** Collect the 0-based positions of all slots whose dimension does NOT equal {@code dim}. */
    private static int[] findNonMatchingSlots(IntList dims, int dim) {
      return findSlots(dims, dim, false);
    }

    /**
     * Collect the 0-based positions of the slots whose dimension equals {@code dim} when
     * {@code matching} is <code>true</code>, and of those where it differs otherwise.
     */
    private static int[] findSlots(IntList dims, int dim, boolean matching) {
      int count = 0;
      for (int i = 0; i < dims.size(); i++) {
        if ((dims.getInt(i) == dim) == matching) {
          count++;
        }
      }
      int[] slots = new int[count];
      int j = 0;
      for (int i = 0; i < dims.size(); i++) {
        if ((dims.getInt(i) == dim) == matching) {
          slots[j++] = i;
        }
      }
      return slots;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <code>KroneckerProduct(t1, t2, ...)</code>. Unlike <code>TensorProduct</code> this symbol is
   * neither <code>Flat</code> nor <code>OneIdentity</code> in WMA, so it deliberately does not
   * override {@link #setUp}.
   */
  private static class KroneckerProduct extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 2 && ast.exists(IExpr::isSparseArray)) {
        final IExpr product = sparseProduct(ast, engine);
        if (product != null) {
          return product;
        }
      }
      if (ast.exists(x -> x.isSparseArray())) {
        // sparse when a factor is sparse
        IExpr dense =
            SparseArrayExpr.evalNormal(ast, false, engine);
        if (dense.isList()) {
          IExpr sparse = SparseArrayExpr.newDenseList((IAST) dense, F.C0);
          return sparse != null ? sparse : dense;
        }
        return dense;
      }
      // expectedArgSize() is >= 2; validate every factor before computing anything
      boolean rect = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        int rank = arg.isList() ? rank((IAST) arg) : -1;
        if (rank < 1) {
          if (arg.isNumber() || arg.isList()) {
            rect = true;
            continue;
          }
          // a symbolic factor
          return F.NIL;
        }
        if (ast.argSize() > 2 && i < ast.argSize() && rank > 2) {
          // the factors are combined from the left: only the last one may have rank > 2
          return F.NIL;
        }
      }
      if (rect) {
        // Nonrectangular tensor encountered
        return Errors.printMessage(S.KroneckerProduct, "rect", F.CEmptyList, engine);
      }
      IExpr product = ast.arg1();
      for (int i = 2; i < ast.size(); i++) {
        product = kronecker((IAST) product, (IAST) ast.get(i), engine);
        if (product.isNIL()) {
          return F.NIL;
        }
      }
      return product;
    }

    /**
     * The product of sparse arrays and lists: the products of the stored elements only.
     *
     * @return <code>null</code> if a factor isn't a full array or has another default value than 0
     *         and {@link F#NIL} if the product is too large, which is reported
     */
    private static @AllowNIL IExpr sparseProduct(IAST ast, EvalEngine engine) {
      SparseArrayExpr product = null;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        // the lists of a product with a sparse array are sparse arrays too
        final SparseArrayExpr factor = arg instanceof SparseArrayExpr ? (SparseArrayExpr) arg
            : arg.isList() ? SparseArrayExpr.newDenseList((IAST) arg, F.C0) : null;
        if (factor == null || (ast.argSize() > 2 && i < ast.argSize()
            && factor.getDimension().length > 2)) {
          return null;
        }
        if (product == null) {
          product = factor;
          continue;
        }
        final int ra = product.getDimension().length;
        final int rb = factor.getDimension().length;
        final Layout layout = Layout.of(product.getDimension(), factor.getDimension());
        if (layout == null
            || Arrays.stream(layout.dimension).anyMatch(n -> n > Integer.MAX_VALUE)) {
          // neither a sparse nor a dense array has that many rows or columns
          return Errors.printMessage(S.KroneckerProduct, "error",
              F.list(F.$str("The product has more rows or columns than an array can hold.")),
              engine);
        }
        final int r = layout.stride.length;
        product = SparseArrayExpr.kroneckerProduct(product, factor,
            Arrays.stream(layout.dimension).mapToInt(n -> (int) n).toArray(),
            Arrays.copyOf(layout.stride, ra), Arrays.copyOfRange(layout.stride, r - rb, r),
            engine);
        if (product == null) {
          return null;
        }
      }
      return product;
    }

    /** The dimensions of a product of two arrays and the places of the products in it. */
    private static final class Layout {
      /** The dimensions of the factors, one behind the other. */
      final long[] factorDimension;
      /** The distance in the product of two neighbouring positions of each of these levels. */
      final long[] stride;
      final long[] dimension;

      private Layout(long[] factorDimension, long[] stride, long[] dimension) {
        this.factorDimension = factorDimension;
        this.stride = stride;
        this.dimension = dimension;
      }

      /** Return <code>null</code> if the product has too many elements to count them. */
      static Layout of(int[] dimsA, int[] dimsB) {
        final int ra = dimsA.length;
        final int rb = dimsB.length;
        final boolean row = ra == 2 && rb == 1;
        final int r = ra + rb + (row ? 1 : 0);
        long[] d = new long[r];
        for (int i = 0; i < ra; i++) {
          d[i] = dimsA[i];
        }
        final int bStart = ra + (row ? 1 : 0);
        if (row) {
          d[ra] = 1;
        }
        for (int i = 0; i < rb; i++) {
          d[bStart + i] = dimsB[i];
        }
        final boolean outer = (ra == 1 && rb == 1) || (ra == 1 && rb >= 4 && rb % 2 == 0)
            || (rb == 1 && ra >= 4 && ra % 2 == 0);
        long[] stride = new long[r];
        long[] dims;
        try {
          if (outer) {
            dims = d;
            long s = 1;
            for (int t = r - 1; t >= 0; t--) {
              stride[t] = s;
              s = Math.multiplyExact(s, Math.max(d[t], 1));
            }
          } else {
            final int h = r / 2;
            dims = new long[r - h];
            for (int j = 0; j < h; j++) {
              dims[j] = Math.multiplyExact(d[j], d[h + j]);
            }
            if ((r & 1) == 1) {
              dims[h] = d[r - 1];
            }
            long[] rowMajor = new long[dims.length];
            long s = 1;
            for (int j = dims.length - 1; j >= 0; j--) {
              rowMajor[j] = s;
              s = Math.multiplyExact(s, Math.max(dims[j], 1));
            }
            for (int t = 0; t < h; t++) {
              stride[t] = Math.multiplyExact(d[h + t], rowMajor[t]);
              stride[h + t] = rowMajor[t];
            }
            if ((r & 1) == 1) {
              stride[r - 1] = rowMajor[h];
            }
          }
        } catch (ArithmeticException ae) {
          return null;
        }
        return new Layout(d, stride, dims);
      }
    }

    /**
     * The Kronecker product of two rectangular arrays of ranks <code>ra</code> and
     * <code>rb</code>, or {@link F#NIL}. It regroups the indices of the tensor product (the
     * indices of <code>a</code> followed by the indices of <code>b</code>):
     * <ul>
     * <li>two vectors, or a vector beside an array of even rank <code>&gt;= 4</code>: the tensor
     * product itself,
     * <li>a matrix and a vector: the vector stands for a row,
     * <li>otherwise with <code>h = (ra + rb) / 2</code> axis <code>j &lt; h</code> of the result
     * joins the indices <code>j</code> (major part) and <code>h + j</code> (minor part); for an odd
     * total rank the last index is a final axis of its own. For equal ranks the dimensions
     * multiply element-wise.
     * </ul>
     */
    private static @AllowNIL IExpr kronecker(IAST a, IAST b, EvalEngine engine) {
      int[] dimsA = LinearAlgebraUtil.dimensions(a, S.List, Integer.MAX_VALUE, true).toIntArray();
      int[] dimsB = LinearAlgebraUtil.dimensions(b, S.List, Integer.MAX_VALUE, true).toIntArray();
      final Layout layout = Layout.of(dimsA, dimsB);
      if (layout == null) {
        return F.NIL;
      }
      final int ra = dimsA.length;
      final int rb = dimsB.length;
      final int r = layout.factorDimension.length;
      final long[] d = layout.factorDimension;
      final int bStart = r - rb;
      final long[] stride = layout.stride;
      final long[] dims = layout.dimension;
      long total = 1;
      for (long dim : dims) {
        total *= dim;
        if (total > Config.MAX_AST_SIZE) {
          ASTElementLimitExceeded.throwIt(total);
        }
      }
      IExpr[] leavesA = leaves(a, ra);
      IExpr[] leavesB = leaves(b, rb);
      long[] offsetsA = offsets(dimsA, Arrays.copyOfRange(stride, 0, ra));
      long[] offsetsB = offsets(dimsB, Arrays.copyOfRange(stride, bStart, bStart + rb));
      IExpr[] flat = new IExpr[(int) total];
      for (int i = 0; i < leavesA.length; i++) {
        for (int j = 0; j < leavesB.length; j++) {
          flat[(int) (offsetsA[i] + offsetsB[j])] =
              engine.evaluate(F.Times(leavesA[i], leavesB[j]));
        }
        engine.checkTimeLimit();
      }
      int[] position = new int[1];
      return nest(flat, dims, 0, position);
    }

    /** The elements of a rectangular array of the given rank in row-major order. */
    private static IExpr[] leaves(IAST array, int rank) {
      IASTAppendable result = F.ListAlloc();
      appendLeaves(array, rank, result);
      IExpr[] leaves = new IExpr[result.argSize()];
      for (int i = 0; i < leaves.length; i++) {
        leaves[i] = result.get(i + 1);
      }
      return leaves;
    }

    private static void appendLeaves(IExpr expr, int rank, IASTAppendable result) {
      if (rank == 0) {
        result.append(expr);
        return;
      }
      if (!expr.isList()) {
        throw new IllegalArgumentException();
      }
      ((IAST) expr).forEach(x -> appendLeaves(x, rank - 1, result));
    }

    /**
     * The offset in the result for every element (row-major) of an array with dimensions
     * <code>dims</code>, when index <code>k</code> moves the offset by <code>stride[k]</code>.
     */
    private static long[] offsets(int[] dims, long[] stride) {
      int n = 1;
      for (int dim : dims) {
        n *= dim;
      }
      long[] result = new long[n];
      int[] index = new int[dims.length];
      long offset = 0;
      for (int i = 0; i < n; i++) {
        result[i] = offset;
        // step the multi-index like an odometer
        for (int k = dims.length - 1; k >= 0; k--) {
          index[k]++;
          offset += stride[k];
          if (index[k] < dims[k]) {
            break;
          }
          offset -= stride[k] * index[k];
          index[k] = 0;
        }
      }
      return result;
    }

    /** The nested list with dimensions <code>dims[level..]</code> over <code>flat</code>. */
    private static IAST nest(IExpr[] flat, long[] dims, int level, int[] position) {
      int n = (int) dims[level];
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        if (level == dims.length - 1) {
          result.append(flat[position[0]++]);
        } else {
          result.append(nest(flat, dims, level + 1, position));
        }
      }
      return result;
    }

    /** The rank of a rectangular array, or <code>-1</code> if it is ragged. */
    private static int rank(IAST array) {
      try {
        IntList dims = LinearAlgebraUtil.dimensions(array, S.List, Integer.MAX_VALUE, true);
        int rank = dims.size();
        for (IExpr leaf : leaves(array, rank)) {
          if (leaf.isList()) {
            // a list beside a scalar on the same level
            return -1;
          }
        }
        return rank;
      } catch (IllegalArgumentException iae) {
        return -1;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

  }

  private static class LeviCivitaTensor extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int n = arg1.toMachineInt();
      if (n <= 0) {
        if (!arg1.isInteger()) {
          if (arg1.isNumber()) {
            // Positive integer expected at position `2` in `1`.
            return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
          }
          return F.NIL;
        }
        // Positive machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 1, engine);
      }

      // Factorial growth is fast; prevent OutOfMemory errors for extremely large n
      IInteger maxElements = AbstractIntegerSym.factorial(n);
      if (maxElements.isGT(F.ZZ(Config.MAX_AST_SIZE))) {
        ASTElementLimitExceeded.throwIt(Config.MAX_AST_SIZE);
      }

      // Prepare the Sparse Array components
      final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
      int[] dimension = new int[n];
      for (int i = 0; i < n; i++) {
        dimension[i] = n;
      }

      // Generate permutations and populate the Trie using Heap's Algorithm
      generateLeviCivitaTrie(n, trie);

      SparseArrayExpr sparseArray = new SparseArrayExpr(trie, dimension, F.C0, false);

      // Handle the optional dense list format request: LeviCivitaTensor(n, List)
      if (ast.isAST2() && ast.second() == S.List) {
        return sparseArray.normal(false);
      }

      return sparseArray;
    }

    /**
     * Uses Heap's Algorithm to generate all permutations of 1..n, keeping track of the
     * permutation's parity (sign) to populate the Levi-Civita sparse tensor.
     */
    private void generateLeviCivitaTrie(int n, Trie<int[], IExpr> trie) {
      int[] elements = new int[n];
      for (int i = 0; i < n; i++) {
        elements[i] = i + 1; // 1-based indexing for the tensor coordinates
      }

      int[] c = new int[n];
      int sign = 1;

      // Add the initial permutation (even parity)
      trie.put(elements.clone(), F.C1);

      int i = 0;
      while (i < n) {
        if (c[i] < i) {
          if (i % 2 == 0) {
            swap(elements, 0, i);
          } else {
            swap(elements, c[i], i);
          }

          // Every swap flips the sign of the permutation
          sign = -sign;
          trie.put(elements.clone(), sign == 1 ? F.C1 : F.CN1);

          c[i] += 1;
          i = 0;
        } else {
          c[i] = 0;
          i += 1;
        }
      }
    }

    private void swap(int[] arr, int i, int j) {
      int temp = arr[i];
      arr[i] = arr[j];
      arr[j] = temp;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * The correlation of numeric arrays with direct loops over flat <code>double</code> or
   * <code>long</code> arrays instead of a <code>Plus</code> of <code>Times</code> terms for every
   * element of the result. Machine numbers give a machine result; arrays of integers only give
   * the exact result as long as no <code>long</code> overflows.
   */
  private static final class MachineCorrelation {
    /** The flat row-major entries of a numeric array. */
    private static final class Flat {
      double[] doubles;
      /** <code>null</code> if an entry isn't an integer of the <code>long</code> range */
      long[] longs;
      boolean inexact;
      int count;
    }

    /**
     * The correlation of <code>kernel</code> with <code>tensor</code> of the same rank: entry
     * <code>o</code> of the result is the sum over the kernel indices <code>q</code> of
     * <code>kernel[[q]] * tensor[[o + q + 1 - left]]</code> (0-based), positions outside of
     * <code>tensor</code> taken cyclically from it, from the cyclically repeated list
     * <code>padding</code> or being the scalar <code>padding</code>.
     *
     * @param padding <code>null</code> for the cyclic continuation of <code>tensor</code>
     * @param paddingDim the dimensions of a list <code>padding</code>, otherwise <code>null</code>
     * @return {@link F#NIL} if an entry isn't a real number, or exact entries aren't all integers
     */
    static @AllowNIL IExpr correlate(IAST kernel, IAST tensor, IExpr padding, int[] kernelDim,
        int[] tensorDim, int[] paddingDim, int[] left, int[] outputDim) {
      final int rank = kernelDim.length;
      Flat k = flatten(kernel, kernelDim);
      if (k == null) {
        return F.NIL;
      }
      Flat t = flatten(tensor, tensorDim);
      if (t == null) {
        return F.NIL;
      }
      Flat p = null;
      if (padding != null) {
        if (paddingDim != null) {
          if (!padding.isList()) {
            return F.NIL;
          }
          p = flatten((IAST) padding, paddingDim);
        } else {
          p = flatten(F.list(padding), new int[] {1});
        }
        if (p == null) {
          return F.NIL;
        }
      }
      final boolean inexact = k.inexact || t.inexact || (p != null && p.inexact);
      if (!inexact && (k.longs == null || t.longs == null || (p != null && p.longs == null))) {
        return F.NIL;
      }
      boolean inside = true;
      for (int d = 0; d < rank; d++) {
        // the tensor positions of the first and the last window
        if (1 - left[d] < 0 || outputDim[d] - left[d] + kernelDim[d] > tensorDim[d]) {
          inside = false;
        }
      }
      final int[] tensorStride = strides(tensorDim);
      final int[] kernelOffset = new int[k.count];
      final int[] kernelIndex = new int[rank];
      for (int j = 0; j < k.count; j++) {
        int rest = j;
        for (int d = rank - 1; d >= 0; d--) {
          kernelIndex[d] = rest % kernelDim[d];
          rest /= kernelDim[d];
          kernelOffset[j] += kernelIndex[d] * tensorStride[d];
        }
      }
      int outputCount = 1;
      for (int d = 0; d < rank; d++) {
        outputCount *= outputDim[d];
      }
      final double[] doubleResult = inexact ? new double[outputCount] : null;
      final long[] longResult = inexact ? null : new long[outputCount];
      final int[] outputIndex = new int[rank];
      final int[] position = new int[rank];
      try {
        for (int o = 0; o < outputCount; o++) {
          if (inside) {
            int base = 0;
            for (int d = 0; d < rank; d++) {
              base += (outputIndex[d] + 1 - left[d]) * tensorStride[d];
            }
            if (inexact) {
              double sum = 0.0;
              for (int j = 0; j < k.count; j++) {
                sum += k.doubles[j] * t.doubles[base + kernelOffset[j]];
              }
              doubleResult[o] = sum;
            } else {
              long sum = 0L;
              for (int j = 0; j < k.count; j++) {
                sum = Math.addExact(sum,
                    Math.multiplyExact(k.longs[j], t.longs[base + kernelOffset[j]]));
              }
              longResult[o] = sum;
            }
          } else {
            double doubleSum = 0.0;
            long longSum = 0L;
            for (int j = 0; j < k.count; j++) {
              int rest = j;
              for (int d = rank - 1; d >= 0; d--) {
                kernelIndex[d] = rest % kernelDim[d];
                rest /= kernelDim[d];
                position[d] = outputIndex[d] + kernelIndex[d] + 1 - left[d];
              }
              int entry = paddedEntry(p, tensorDim, paddingDim, position);
              Flat source = entry >= 0 ? t : p;
              int index = entry >= 0 ? entry : -1 - entry;
              if (inexact) {
                doubleSum += k.doubles[j] * source.doubles[index];
              } else {
                longSum =
                    Math.addExact(longSum, Math.multiplyExact(k.longs[j], source.longs[index]));
              }
            }
            if (inexact) {
              doubleResult[o] = doubleSum;
            } else {
              longResult[o] = longSum;
            }
          }
          for (int d = rank - 1; d >= 0; d--) {
            if (++outputIndex[d] < outputDim[d]) {
              break;
            }
            outputIndex[d] = 0;
          }
        }
      } catch (ArithmeticException aex) {
        // a long overflowed: the exact terms are summed symbolically
        return F.NIL;
      }
      return nested(doubleResult, longResult, outputDim, 0, new int[] {0});
    }

    /**
     * The flat index in the tensor of the 0-based <code>position</code>, or <code>-1 - index</code>
     * of the padding entry for a position outside of the tensor.
     */
    private static int paddedEntry(Flat padding, int[] tensorDim, int[] paddingDim,
        int[] position) {
      boolean inside = insideTensor(tensorDim, position);
      if (padding != null && !inside && paddingDim == null) {
        return -1;
      }
      final boolean fromTensor = inside || padding == null;
      final int[] dims = fromTensor ? tensorDim : paddingDim;
      int index = 0;
      for (int d = 0; d < position.length; d++) {
        index = index * dims[d] + Math.floorMod(position[d], dims[d]);
      }
      return fromTensor ? index : -1 - index;
    }

    private static int[] strides(int[] dims) {
      int[] stride = new int[dims.length];
      int s = 1;
      for (int d = dims.length - 1; d >= 0; d--) {
        stride[d] = s;
        s *= dims[d];
      }
      return stride;
    }

    /** @return <code>null</code> if an entry of <code>array</code> isn't a real number */
    private static Flat flatten(IAST array, int[] dims) {
      long count = 1L;
      for (int d : dims) {
        count *= d;
      }
      if (count <= 0 || count > Config.MAX_AST_SIZE) {
        return null;
      }
      Flat flat = new Flat();
      flat.doubles = new double[(int) count];
      flat.longs = new long[(int) count];
      if (!flattenRecursive(array, dims, 0, flat)) {
        return null;
      }
      return flat;
    }

    private static boolean flattenRecursive(IAST array, int[] dims, int level, Flat flat) {
      if (array.argSize() != dims[level]) {
        return false;
      }
      for (int i = 1; i <= dims[level]; i++) {
        IExpr entry = array.get(i);
        if (level < dims.length - 1) {
          if (!entry.isList() || !flattenRecursive((IAST) entry, dims, level + 1, flat)) {
            return false;
          }
          continue;
        }
        if (!entry.isReal()) {
          return false;
        }
        long value = entry.isInteger() ? entry.toLongDefault(Long.MIN_VALUE) : Long.MIN_VALUE;
        if (value == Long.MIN_VALUE) {
          flat.longs = null;
          if (entry.isInexactNumber()) {
            flat.inexact = true;
          }
        } else if (flat.longs != null) {
          flat.longs[flat.count] = value;
        }
        flat.doubles[flat.count++] = ((IReal) entry).doubleValue();
      }
      return true;
    }

    private static IAST nested(double[] doubles, long[] longs, int[] dims, int level,
        int[] counter) {
      IASTAppendable list = F.ListAlloc(dims[level]);
      for (int i = 0; i < dims[level]; i++) {
        if (level < dims.length - 1) {
          list.append(nested(doubles, longs, dims, level + 1, counter));
        } else {
          int index = counter[0]++;
          list.append(doubles != null ? F.num(doubles[index]) : F.ZZ(longs[index]));
        }
      }
      return list;
    }
  }

  /**
   *
   *
   * <pre>
   * ListConvolve(kernel - list, tensor - list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create the convolution of the <code>kernel-list</code> with <code>tensor-list</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ListConvolve({x, y}, {a, b, c, d, e, f})
   * {b*x+a*y,c*x+b*y,d*x+c*y,e*x+d*y,f*x+e*y}
   * </pre>
   */
  private static class ListConvolve extends AbstractEvaluator {
    /**
     * See: <a href=
     * "https://github.com/idsc-frazzoli/tensor/blob/master/src/main/java/ch/ethz/idsc/tensor/alg/ListConvolve.java">tensor/alg/ListConvolve.java</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 3) {
        // CPD-OFF ListConvolve and ListCorrelate check their arguments differently
        return ListCorrelate.aligned(ast, true);
      }
      if (ast.isAST2()) {
        // normalize both arguments, as ListCorrelate does, so that a SparseArray kernel is
        // accepted rather than left unevaluated
        final IExpr sparse = ListCorrelate.correlateSparse(ast, true, engine);
        if (sparse.isPresent()) {
          return sparse;
        }
        IExpr k = ast.arg1().normal(false);
        IExpr t = ast.arg2().normal(false);
        if (k.isAST() && t.isAST()) {
          IAST kernel = (IAST) k;
          IAST tensor = (IAST) t;
          IntList kernelDims = LinearAlgebraUtil.dimensions(kernel);
          IntList tensorDims = LinearAlgebraUtil.dimensions(tensor);
          if (kernelDims.size() > 0 && kernelDims.size() == tensorDims.size()) {
          // CPD-ON
            final IAST noPosition =
                ListCorrelate.kernelDoesNotFit(ast, kernel, tensor, kernelDims, tensorDims, engine);
            if (noPosition.isPresent()) {
              return noPosition;
            }
            int kernelSize = kernel.size();
            int tensorSize = tensor.size();
            if (kernelSize <= tensorSize) {
              IAST reversed = nestedReverseRecursive(kernel, kernelDims, 0);
              return ListCorrelate.listCorrelate(reversed, tensor, S.Plus, S.Times);
            }
          }
        }

      }
      return F.NIL;
    }

    /**
     * Reverse <code>kernel</code> on all nested levels.
     *
     * @param rootKernelDimensions the dimensions of the root kernel
     * @param dimensionLevel the current level within <code>rootKernelDimensions</code>
     * @return the reversed kernel AST
     */
    private static IAST nestedReverseRecursive(IAST kernel, IntList rootKernelDimensions,
        int dimensionLevel) {

      int argSize = kernel.argSize(); //

      // Pre-allocate the exact size to reduce garbage collection and resizing overhead
      IASTAppendable reversedList = F.ast(kernel.head(), argSize);

      if (dimensionLevel == rootKernelDimensions.size() - 1) {
        // Stop recursion: reverse the dense leaf list efficiently in a single pass
        for (int i = argSize; i >= 1; i--) {
          reversedList.append(kernel.get(i));
        }
      } else {
        // Intermediate levels: reverse order and recurse downwards
        for (int i = argSize; i >= 1; i--) {
          IAST reversed = nestedReverseRecursive((IAST) kernel.get(i).normal(false),
              rootKernelDimensions, dimensionLevel + 1);
          reversedList.append(reversed);
        }
      }

      return reversedList;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_6;
    }
  }


  /**
   *
   *
   * <pre>
   * ListCorrelate(kernel - list, tensor - list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create the correlation of the <code>kernel-list</code> with <code>tensor-list</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ListCorrelate({x, y}, {a, b, c, d, e, f})
   * {a*x+b*y,b*x+c*y,c*x+d*y,d*x+e*y,e*x+f*y}
   * </pre>
   */
  private static class ListCorrelate extends AbstractEvaluator {
    /**
     * See: <a href=
     * "https://github.com/idsc-frazzoli/tensor/blob/master/src/main/java/ch/ethz/idsc/tensor/alg/ListCorrelate.java">tensor/alg/ListCorrelate.java</a>
     *
     * @return correlation of kernel with tensor
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 3) {
        // CPD-OFF ListConvolve and ListCorrelate check their arguments differently
        return aligned(ast, false);
      }
      if (ast.isAST2()) {
        final IExpr sparse = correlateSparse(ast, false, engine);
        if (sparse.isPresent()) {
          return sparse;
        }
        IExpr k = ast.arg1().normal(false);
        IExpr t = ast.arg2().normal(false);
        if (k.isAST() && t.isAST()) {
          IAST kernel = (IAST) k;
          IAST tensor = (IAST) t;
          IntList kernelDims = LinearAlgebraUtil.dimensions(kernel);
          IntList tensorDims = LinearAlgebraUtil.dimensions(tensor);
          if (kernelDims.size() > 0 && kernelDims.size() == tensorDims.size()) {
            final IAST noPosition =
                kernelDoesNotFit(ast, kernel, tensor, kernelDims, tensorDims, engine);
            if (noPosition.isPresent()) {
              return noPosition;
            }
            return listCorrelate(kernel, tensor, S.Plus, S.Times);
          }
          // CPD-ON
        }

      }
      return F.NIL;
    }

    /**
     * The correlation or convolution with a sparse array, from the stored elements.
     *
     * @return {@link F#NIL} if the last argument isn't a sparse array or if the kernel doesn't fit
     */
    static @AllowNIL IExpr correlateSparse(IAST ast, boolean convolve, EvalEngine engine) {
      if (ast.arg2() instanceof SparseArrayExpr) {
        final SparseArrayExpr array = (SparseArrayExpr) ast.arg2();
        final IExpr arg1 = ast.arg1();
        final SparseArrayExpr kernel = arg1 instanceof SparseArrayExpr ? (SparseArrayExpr) arg1
            : arg1.isList() ? SparseArrayExpr.newDenseList((IAST) arg1, F.C0) : null;
        // the machine numbers of a list with inexact numbers have inexact zeros too
        if (kernel != null && !array.exists(IExpr::isInexactNumber)
            && !kernel.exists(IExpr::isInexactNumber)) {
          final SparseArrayExpr result =
              SparseArrayExpr.correlate(kernel, array, convolve, engine);
          if (result != null) {
            return result.normal(false);
          }
        }
      }
      return F.NIL;
    }

    /**
     * The result of a kernel which is longer than the list in a dimension: there is no position for
     * it, and the result has no element in that dimension, as <code>{}</code> or
     * <code>{{}}</code>.
     *
     * @return {@link F#NIL} if the kernel fits in every dimension, or if the kernel or the tensor
     *         is not a list
     */
    static @AllowNIL IAST kernelDoesNotFit(final IAST ast, final IAST kernel, final IAST tensor,
        IntList kernelDims, IntList tensorDims, EvalEngine engine) {
      if (!kernel.isList() || !tensor.isList()) {
        return F.NIL;
      }
      final int rank = kernelDims.size();
      final int[] counts = new int[rank];
      boolean fits = true;
      for (int d = 0; d < rank; d++) {
        counts[d] = Math.max(0, tensorDims.getInt(d) - kernelDims.getInt(d) + 1);
        fits &= counts[d] > 0 || kernelDims.getInt(d) == 0;
      }
      if (fits) {
        return F.NIL;
      }
      // The end conditions cannot be satisfied. A zero-length list will be returned.
      Errors.printMessage(ast.topHead(), "nlen", F.CEmptyList, engine);
      return emptyLevels(counts, 0);
    }

    /** Nested lists of the given lengths, of which one is <code>0</code>. */
    private static IAST emptyLevels(final int[] counts, final int level) {
      if (counts[level] == 0) {
        return F.CEmptyList;
      }
      final IAST inner = emptyLevels(counts, level + 1);
      return F.constantArray(inner, counts[level]);
    }

    /**
     * <code>ListCorrelate(ker, list, k)</code> or <code>ListCorrelate(ker, list, k, p)</code> and
     * the same forms of <code>ListConvolve</code>. The alignment <code>k</code> is an index of the
     * kernel, <code>{kL, kR}</code> or <code>{{kL1, kL2, ...}, {kR1, kR2, ...}}</code>: the first
     * element of the result contains <code>ker[[kL]]*list[[1]]</code>, the last one
     * <code>ker[[kR]]*list[[-1]]</code>. Positions outside of <code>list</code> are taken
     * cyclically from <code>list</code> itself, from the cyclically repeated padding list
     * <code>p</code>, or are the value <code>p</code>; with the padding <code>{}</code> their
     * terms are left out. The optional arguments 5 and 6 are the functions which are used in place
     * of <code>Times</code> and <code>Plus</code>.
     *
     * @param convolve <code>true</code> for <code>ListConvolve</code>
     * @return {@link F#NIL} if the arguments don't fit
     */
    static @AllowNIL IExpr aligned(final IAST ast, boolean convolve) {
      IExpr k = ast.arg1().normal(false);
      IExpr t = ast.arg2().normal(false);
      if (!k.isList() || !t.isList()) {
        return F.NIL;
      }
      IAST kernel = (IAST) k;
      IAST tensor = (IAST) t;
      IntList kernelDims = LinearAlgebraUtil.dimensions(kernel);
      IntList tensorDims = LinearAlgebraUtil.dimensions(tensor);
      final int rank = kernelDims.size();
      if (rank == 0 || tensorDims.size() < rank) {
        return F.NIL;
      }
      int[] kernelDim = new int[rank];
      int[] tensorDim = new int[rank];
      for (int d = 0; d < rank; d++) {
        kernelDim[d] = kernelDims.getInt(d);
        tensorDim[d] = tensorDims.getInt(d);
      }
      int[] left = new int[rank];
      int[] right = new int[rank];
      IExpr alignment = ast.arg3();
      if (alignment.has(x -> x.isZero(), false)) {
        // Overhang parameters in `1` must be nonzero machine-sized integers or lists of nonzero
        // machine-sized integers.
        return Errors.printMessage(ast.topHead(), "ohp", F.list(alignment), EvalEngine.get());
      }
      if (alignment.isList2()) {
        if (!alignmentIndices(alignment.first(), kernelDim, left)
            || !alignmentIndices(alignment.second(), kernelDim, right)) {
          return F.NIL;
        }
      } else if (!alignmentIndices(alignment, kernelDim, left)
          || !alignmentIndices(alignment, kernelDim, right)) {
        return F.NIL;
      }
      IExpr padding = null;
      int[] paddingDim = null;
      final IExpr timesFunction = ast.argSize() >= 5 ? ast.arg5() : S.Times;
      final IExpr plusFunction = ast.argSize() >= 6 ? ast.get(6) : S.Plus;
      final boolean unpadded = ast.argSize() >= 4 && ast.arg4().isEmptyList();
      if (ast.argSize() >= 4 && !unpadded) {
        padding = ast.arg4().normal(false);
        if (padding.isList()) {
          IntList dims = LinearAlgebraUtil.dimensions((IAST) padding);
          if (dims.size() < rank || dims.size() != tensorDims.size()) {
            // the padding is a list of the same depth as the tensor
            return F.NIL;
          }
          paddingDim = new int[rank];
          for (int d = 0; d < rank; d++) {
            paddingDim[d] = dims.getInt(d);
          }
        }
      }
      if (convolve) {
        // a convolution is the correlation with the reversed kernel
        kernel = ListConvolve.nestedReverseRecursive(kernel, kernelDims, 0);
        for (int d = 0; d < rank; d++) {
          left[d] = kernelDim[d] + 1 - left[d];
          right[d] = kernelDim[d] + 1 - right[d];
        }
      }
      int[] outputDim = new int[rank];
      int windowSize = 1;
      long outputSize = 1L;
      for (int d = 0; d < rank; d++) {
        final long dimension = (long) tensorDim[d] - right[d] + left[d];
        if (dimension <= 0) {
          // The end conditions cannot be satisfied. A zero-length list will be returned.
          Errors.printMessage(ast.topHead(), "nlen", F.CEmptyList, EvalEngine.get());
          return F.CEmptyList;
        }
        if (dimension > Config.MAX_AST_SIZE || outputSize * dimension > Config.MAX_AST_SIZE) {
          throw new ASTElementLimitExceeded(outputSize * dimension);
        }
        outputDim[d] = (int) dimension;
        outputSize *= dimension;
        windowSize *= kernelDim[d];
      }
      if (rank == tensorDims.size() && !unpadded && timesFunction == S.Times
          && plusFunction == S.Plus) {
        IExpr fast = MachineCorrelation.correlate(kernel, tensor, padding, kernelDim, tensorDim,
            paddingDim, left, outputDim);
        if (fast.isPresent()) {
          return fast;
        }
      }
      return alignedLevel(kernel, tensor, unpadded ? F.NIL : padding, kernelDim, tensorDim,
          paddingDim, left, outputDim, new int[rank], 0, windowSize, timesFunction, plusFunction);
    }

    /**
     * Stores the alignment index <code>spec</code> for every axis in <code>result</code>, a
     * negative index counted from the end of the kernel. An index beyond the kernel moves the first
     * or the last window further into the padding.
     */
    private static boolean alignmentIndices(IExpr spec, int[] kernelDim, int[] result) {
      for (int d = 0; d < kernelDim.length; d++) {
        IExpr value = spec;
        if (spec.isList()) {
          if (spec.argSize() != kernelDim.length) {
            return false;
          }
          value = ((IAST) spec).get(d + 1);
        }
        int index = value.toIntDefault();
        if (index == 0 || Math.abs((long) index) > Integer.MAX_VALUE / 4) {
          return false;
        }
        if (index < 0) {
          index += kernelDim[d] + 1;
        }
        result[d] = index;
      }
      return true;
    }

    /**
     * @param padding <code>null</code> for a cyclic <code>tensor</code>, {@link F#NIL} to leave out
     *        the terms outside of <code>tensor</code>
     */
    private static IExpr alignedLevel(IAST kernel, IAST tensor, IExpr padding, int[] kernelDim,
        int[] tensorDim, int[] paddingDim, int[] left, int[] outputDim, int[] offset, int level,
        int windowSize, IExpr timesFunction, IExpr plusFunction) {
      final int rank = outputDim.length;
      if (level == rank) {
        IASTAppendable sum = F.ast(plusFunction, windowSize);
        int[] index = new int[rank];
        int[] position = new int[rank];
        for (int w = 0; w < windowSize; w++) {
          // the kernel index of term w, the last axis varying fastest
          int rest = w;
          for (int d = rank - 1; d >= 0; d--) {
            index[d] = rest % kernelDim[d];
            rest /= kernelDim[d];
          }
          IExpr kernelElement = kernel;
          for (int d = 0; d < rank; d++) {
            kernelElement = ((IAST) kernelElement).get(index[d] + 1);
            // the 0-based position in tensor aligned with this kernel element
            position[d] = offset[d] + index[d] + 1 - left[d];
          }
          IExpr tensorElement = paddedElement(tensor, padding, tensorDim, paddingDim, position);
          if (tensorElement.isPresent()) {
            sum.append(F.binaryAST2(timesFunction, kernelElement, tensorElement));
          }
        }
        return sum;
      }
      IASTAppendable result = F.ListAlloc(outputDim[level]);
      for (int i = 0; i < outputDim[level]; i++) {
        offset[level] = i;
        result.append(alignedLevel(kernel, tensor, padding, kernelDim, tensorDim, paddingDim, left,
            outputDim, offset, level + 1, windowSize, timesFunction, plusFunction));
      }
      return result;
    }

    /**
     * The element of <code>tensor</code> at the 0-based <code>position</code>, or the padding
     * there if the position is outside of <code>tensor</code>.
     *
     * @return {@link F#NIL} if the position is outside and <code>padding</code> is {@link F#NIL}
     */
    private static @AllowNIL IExpr paddedElement(IAST tensor, IExpr padding, int[] tensorDim,
        int[] paddingDim, int[] position) {
      boolean inside = insideTensor(tensorDim, position);
      if (padding != null && !inside && paddingDim == null) {
        return padding;
      }
      IExpr element = inside || padding == null ? tensor : padding;
      int[] dims = inside || padding == null ? tensorDim : paddingDim;
      for (int d = 0; d < position.length; d++) {
        element = ((IAST) element).get(Math.floorMod(position[d], dims[d]) + 1);
      }
      return element;
    }

    /**
     * The "valid"-mode correlation of {@code kernel} with {@code tensor}: entry {@code o} of the
     * result is the sum over every kernel index {@code q} of {@code kernel[[q]] * tensor[[o + q]]}.
     * Works for any rank; when the kernel has fewer levels than the tensor, the trailing levels are
     * carried along as whole sub-tensors.
     *
     * @return {@link F#NIL} if the ranks do not fit or the kernel is larger than the tensor
     */
    public static @AllowNIL IExpr listCorrelate(IAST kernel, IAST tensor, final ISymbol plusFunction,
        final ISymbol timesFunction) {
      IntList kernelDimension = LinearAlgebraUtil.dimensions(kernel);
      IntList tensorDimension = LinearAlgebraUtil.dimensions(tensor);
      final int rank = kernelDimension.size();
      if (rank == 0 || rank > tensorDimension.size()) {
        return F.NIL;
      }
      int[] kernelDim = new int[rank];
      int[] outputDim = new int[rank];
      int windowSize = 1;
      for (int i = 0; i < rank; i++) {
        kernelDim[i] = kernelDimension.getInt(i);
        outputDim[i] = tensorDimension.getInt(i) - kernelDim[i] + 1;
        if (outputDim[i] <= 0) {
          return F.NIL;
        }
        windowSize *= kernelDim[i];
      }
      if (plusFunction == S.Plus && timesFunction == S.Times
          && rank == tensorDimension.size()) {
        int[] tensorDim = new int[rank];
        int[] left = new int[rank];
        for (int i = 0; i < rank; i++) {
          tensorDim[i] = tensorDimension.getInt(i);
          // the first kernel element is aligned with the first tensor element
          left[i] = 1;
        }
        IExpr fast = MachineCorrelation.correlate(kernel, tensor, null, kernelDim, tensorDim, null,
            left, outputDim);
        if (fast.isPresent()) {
          return fast;
        }
      }
      return correlateLevel(kernel, tensor, kernelDim, outputDim, new int[rank], 0, windowSize,
          plusFunction, timesFunction);
    }

    /**
     * Builds the result list for axis {@code level}, or the sum over one kernel window once every
     * axis carries an offset.
     */
    private static IExpr correlateLevel(IAST kernel, IAST tensor, int[] kernelDim, int[] outputDim,
        int[] offset, int level, int windowSize, ISymbol plusFunction, ISymbol timesFunction) {
      if (level == outputDim.length) {
        IASTAppendable sum = F.ast(plusFunction, windowSize);
        correlateWindow(kernel, tensor, kernelDim, offset, new int[kernelDim.length], 0, sum,
            timesFunction);
        return sum;
      }
      IASTAppendable result = F.ListAlloc(outputDim[level]);
      for (int i = 0; i < outputDim[level]; i++) {
        offset[level] = i;
        result.append(correlateLevel(kernel, tensor, kernelDim, outputDim, offset, level + 1,
            windowSize, plusFunction, timesFunction));
      }
      return result;
    }

    /**
     * Appends {@code kernel[[q]] * tensor[[offset + q]]} for every kernel index {@code q}, the last
     * axis varying fastest, which is the term order the rank 1 and rank 2 forms have always used.
     */
    private static void correlateWindow(IAST kernel, IAST tensor, int[] kernelDim, int[] offset,
        int[] index, int level, IASTAppendable sum, ISymbol timesFunction) {
      if (level == kernelDim.length) {
        IExpr kernelElement = kernel;
        IExpr tensorElement = tensor;
        for (int d = 0; d < index.length; d++) {
          kernelElement = ((IAST) kernelElement).get(index[d] + 1);
          tensorElement = ((IAST) tensorElement).get(offset[d] + index[d] + 1);
        }
        sum.append(F.binaryAST2(timesFunction, kernelElement, tensorElement));
        return;
      }
      for (int i = 0; i < kernelDim[level]; i++) {
        index[level] = i;
        correlateWindow(kernel, tensor, kernelDim, offset, index, level + 1, sum, timesFunction);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_6;
    }

  }


  /**
   *
   *
   * <pre>
   * Ordering(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the permutation list of the elements in the sorted <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Ordering(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the first <code>n</code> indexes of the permutation list of the elements in the
   * sorted <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Ordering(list, -n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the last <code>n</code> indexes of the permutation list of the elements in the sorted
   * <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Ordering(list, n, head)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the first <code>n</code> indexes of the permutation list of the elements in the
   * sorted <code>list</code> using comparator operation <code>head</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Ordering({1,3,4,2,5,9,6})
   * {1,4,2,3,5,7,6}
   *
   * &gt;&gt; Ordering({1,3,4,2,5,9,6}, All, Greater)
   * {6,7,5,3,2,4,1}
   * </pre>
   */
  private static class Ordering extends AbstractEvaluator {

    /**
     * See <a href="https://stackoverflow.com/a/4859279/24819">Get the indices of an array after
     * sorting?</a>
     */
    private static class ArrayIndexComparator implements Comparator<Integer> {
      protected final IAST ast;

      public ArrayIndexComparator(IAST ast) {
        this.ast = ast;
      }

      public Integer[] createIndexArray() {
        return ListFunctions.argumentIndexes(ast);
      }

      @Override
      public int compare(Integer index1, Integer index2) {
        return ast.get(index1).compareTo(ast.get(index2));
      }
    }

    private static class PredicateComparator extends ArrayIndexComparator {
      final Comparator<IExpr> comparator;

      public PredicateComparator(IAST ast, Comparator<IExpr> comparator) {
        super(ast);
        this.comparator = comparator;
      }

      @Override
      public int compare(Integer index1, Integer index2) {
        return comparator.compare(ast.get(index1), ast.get(index2));
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isASTOrAssociation()) {
        IAST list = (IAST) ast.arg1();
        Integer[] indexes;
        if (ast.size() >= 4 && list.isAssociation()) {
          // the positions Sort(assoc, p) puts the values in, with WMA's placement of ties
          // - see PredicateSort
          IExpr[] elements = new IExpr[list.argSize()];
          for (int i = 1; i < list.size(); i++) {
            elements[i - 1] = list.get(i);
          }
          int[] permutation = PredicateSort.permutation(elements, ast.arg3(), engine);
          indexes = new Integer[permutation.length];
          for (int i = 0; i < permutation.length; i++) {
            indexes[i] = permutation[i] + 1;
          }
        } else {
          ArrayIndexComparator comparator;
          if (ast.size() >= 4) {
            // use the 3rd argument as a head for the comparator operation:
            comparator = new PredicateComparator(list, new Predicates.IsBinaryFalse(ast.arg3()));
          } else if (list.exists(x -> x.isQuantity())) {
            // quantities order by magnitude, not canonically - see Comparators.QuantityComparator
            comparator = new PredicateComparator(list, new Comparators.QuantityComparator(engine));
          } else {
            // use the default IExpr#compareTo() method
            comparator = new ArrayIndexComparator(list);
          }
          indexes = comparator.createIndexArray();
          Arrays.sort(indexes, comparator);
        }
        int n = indexes.length;
        if (ast.size() >= 3) {
          IExpr arg2 = ast.arg2();
          if (arg2.isList()) {
            // a sequence specification {m, n} or {m, n, s} of the whole ordering
            IExpr taken = engine.evaluate(F.Take(F.tensorList(n, indexes), arg2));
            return taken.isList() ? taken : F.NIL;
          }
          if (arg2 != S.All) {
            if (!arg2.isReal()) {
              // neither All nor a number of elements; do not silently fall back to All
              return Errors.printPositionMessage(ast.topHead(), "int", ast, 2, engine);
            }
            n = ((IReal) arg2).toIntDefault();
            if (F.isNotPresent(n)) {
              return Errors.printPositionMessage(ast.topHead(), "int", ast, 2, engine);
            }
          }
        }
        if (Math.abs((long) n) > indexes.length) {
          // Cannot take positions `1` through `2` in `3`.
          return Errors.printMessage(S.Take, "take", F.List(n < 0 ? F.ZZ(n) : F.C1,
              n < 0 ? F.CN1 : F.ZZ(n), F.tensorList(indexes.length, indexes)), engine);
        }
        // a negative n gives the last positions, in the same order
        int from = n < 0 ? indexes.length + n : 0;
        int to = n < 0 ? indexes.length : n;
        return F.mapRange(from, to, i -> F.ZZ(indexes[i]));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

  }


  /**
   * The dimensions of <code>tensor</code>, evaluated with the assumptions given by the
   * <code>Assumptions</code> option of <code>ast</code> installed in the engine. Shared by
   * <code>TensorDimensions</code> and <code>TensorRank</code>.
   *
   * @return the dimensions list, or {@link F#NIL} if the shape is not known
   */
  private static @AllowNIL IExpr dimensionsUnderAssumptions(IAST ast, IExpr tensor,
      EvalEngine engine) {
    return SymbolicArrayFunctions.withAssumptions(ast, engine,
        () -> SymbolicArrayUtil.tensorDimensions(tensor, engine));
  }

  private static class TensorDimensions extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // SymbolicArrayUtil looks through the arithmetic and array operations, so the shape of
      // a.b or Transpose(a) follows from the shapes of the symbolic arrays inside
      return dimensionsUnderAssumptions(ast, ast.arg1(), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // 1_2 rather than 1_1, so that the Assumptions option registered in setUp can be given, as
      // it can for TensorRank
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Assumptions, S.$Assumptions)));
    }
  }


  /**
   * <code>TensorWedge(t1, t2, ...)</code> - the antisymmetrized tensor product of arrays whose slots
   * all have the same dimension, times the multinomial coefficient of the ranks.
   */
  private static class TensorWedge extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int rank = 0;
      int dim = -1;
      IInteger factor = F.C1;
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i).normal(false);
        if (arg.isNumber()) {
          continue;
        }
        if (!arg.isList()) {
          return F.NIL;
        }
        IntList dims = LinearAlgebraUtil.dimensions((IAST) arg);
        if (dims.isEmpty()) {
          return F.NIL;
        }
        for (int k = 0; k < dims.size(); k++) {
          if (dim < 0) {
            dim = dims.getInt(k);
          }
          if (dims.getInt(k) != dim) {
            return F.NIL;
          }
        }
        rank += dims.size();
        factor = factor.multiply(AbstractIntegerSym.binomial(rank, dims.size()));
      }
      if (rank == 0 || dim < 1) {
        return F.NIL;
      }
      int[] dimensions = new int[rank];
      Arrays.fill(dimensions, dim);
      SlotSymmetryProjection projection =
          SlotSymmetryProjection.of(dimensions, F.unaryAST1(S.Antisymmetric, S.All));
      if (projection == null) {
        return F.NIL;
      }
      IExpr product = ast.isAST1() ? ast.arg1() : engine.evaluate(ast.apply(S.TensorProduct));
      if (!projection.putArray(product.normal(false))) {
        return F.NIL;
      }
      return engine.evaluate(F.Times(factor, projection.dense(engine)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static class TensorSymmetry extends AbstractEvaluator {

    /**
     * The slot permutations which keep an array of rank 3 or more or negate it, found by a search
     * for a strong generating set.
     *
     * <p>
     * The elements are numbered by value, so a permutation is tested on integers. The search
     * assigns the slots one after the other and compares after each step what the assigned slots
     * can see of the array, see {@link #partialHash(int[], int, int[])}, so a wrong assignment
     * ends early.
     */
    private static final class SlotSymmetry {
      private final EvalEngine engine;
      private final int rank;
      private final int[] dims;
      /** The distance in {@link #value} of two neighbouring positions of a slot. */
      private final int[] stride;
      /** The number of each element; equal elements have the same number. */
      private final int[] value;
      /** The number of the negated element for a number, or <code>-1</code>. */
      private final int[] negated;
      /** The {@link #partialHash(int[], int, int[])} of the first slots for both signs. */
      private final long[] keepHash;
      private final long[] negateHash;
      private final long[] fiber;

      SlotSymmetry(IAST tensor, IntList dimensions, EvalEngine engine) {
        this.engine = engine;
        this.rank = dimensions.size();
        this.dims = dimensions.toIntArray();
        this.stride = new int[rank];
        int size = 1;
        for (int k = rank - 1; k >= 0; k--) {
          stride[k] = size;
          size *= dims[k];
        }
        List<IExpr> elements = new ArrayList<>(size);
        collect(tensor, 0, elements);
        Map<IExpr, Integer> numbers = new HashMap<>();
        // all zeros, exact or not, have the number 0
        List<IExpr> distinct = new ArrayList<>();
        distinct.add(F.C0);
        numbers.put(F.C0, 0);
        this.value = new int[size];
        for (int i = 0; i < size; i++) {
          IExpr element = elements.get(i);
          if (!element.isZero()) {
            Integer number = numbers.get(element);
            if (number == null) {
              number = distinct.size();
              numbers.put(element, number);
              distinct.add(element);
            }
            value[i] = number;
          }
        }
        this.negated = new int[distinct.size()];
        for (int i = 1; i < negated.length; i++) {
          negated[i] = numbers.getOrDefault(engine.evaluate(F.Negate(distinct.get(i))), -1);
        }
        this.fiber = new long[size];
        this.keepHash = new long[rank + 1];
        this.negateHash = new long[rank + 1];
        int[] identity = new int[rank];
        Arrays.setAll(identity, k -> k);
        int[] negatedValue = new int[size];
        boolean negatable = true;
        for (int i = 0; i < size; i++) {
          negatedValue[i] = negated[value[i]];
          negatable = negatable && negatedValue[i] >= 0;
        }
        for (int k = 1; k <= rank; k++) {
          keepHash[k] = partialHash(identity, k, value);
          // a different hash if there is an element without its negation
          negateHash[k] = negatable ? partialHash(identity, k, negatedValue) : ~keepHash[k];
        }
      }

      private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
      }

      /**
       * A hash of what the slots <code>p[0], ..., p[length-1]</code> can see of the array: for each
       * choice of positions in the other slots the subarray in these slots, without the order of
       * these subarrays. It is the same for the slots <code>0, ..., length-1</code> and their
       * images under a symmetry.
       *
       * @param numbers the numbers of the elements
       */
      private long partialHash(int[] p, int length, int[] numbers) {
        engine.checkTimeLimit();
        Arrays.fill(fiber, 0L);
        for (int i = 0; i < numbers.length; i++) {
          int rest = i;
          long position = 0L;
          for (int k = 0; k < length; k++) {
            int slot = p[k];
            int coordinate = i / stride[slot] % dims[slot];
            rest -= coordinate * stride[slot];
            position = position * dims[slot] + coordinate;
          }
          fiber[rest] += mix((position << 32) + numbers[i] + 0x9E3779B97F4A7C15L);
        }
        long hash = 0L;
        for (long h : fiber) {
          hash += mix(h);
        }
        return hash;
      }

      private void collect(IExpr part, int level, List<IExpr> elements) {
        if (level == rank) {
          elements.add(part);
          return;
        }
        for (IExpr x : (IAST) part) {
          collect(x, level + 1, elements);
        }
      }

      boolean isZero() {
        return negated.length == 1;
      }

      /**
       * <code>1</code> if the permutation, which maps slot <code>k</code> to slot
       * <code>p[k]</code>, keeps the array, <code>-1</code> if it negates it, else <code>0</code>.
       */
      private int sign(int[] p) {
        engine.checkTimeLimit();
        boolean keeps = true;
        boolean negates = true;
        for (int i = 0; i < value.length; i++) {
          int image = 0;
          for (int k = 0; k < rank; k++) {
            image += (i / stride[k] % dims[k]) * stride[p[k]];
          }
          keeps = keeps && value[image] == value[i];
          negates = negates && value[image] == negated[value[i]];
          if (!keeps && !negates) {
            return 0;
          }
        }
        return keeps ? 1 : -1;
      }

      /**
       * Complete <code>p</code> from the position <code>k</code> on to the lexicographically first
       * symmetry.
       *
       * @param keeps whether the assigned slots allow a symmetry which keeps the array
       * @param negates whether they allow one which negates it
       * @return the sign of the symmetry, or <code>0</code> if there is none
       */
      private int complete(int[] p, boolean[] used, int k, boolean keeps, boolean negates) {
        if (k > 0) {
          if (dims[k - 1] != dims[p[k - 1]]) {
            return 0;
          }
          long hash = partialHash(p, k, value);
          keeps = keeps && hash == keepHash[k];
          negates = negates && hash == negateHash[k];
          if (!keeps && !negates) {
            return 0;
          }
        }
        if (k == rank) {
          return sign(p);
        }
        for (int image = 0; image < rank; image++) {
          if (!used[image]) {
            used[image] = true;
            p[k] = image;
            int sign = complete(p, used, k + 1, keeps, negates);
            used[image] = false;
            if (sign != 0) {
              return sign;
            }
          }
        }
        return 0;
      }

      /** The slots to which the generators map the slot <code>start</code>. */
      private boolean[] orbit(int start, List<int[]> generators) {
        boolean[] orbit = new boolean[rank];
        int[] queue = new int[rank];
        int length = 1;
        orbit[start] = true;
        queue[0] = start;
        for (int next = 0; next < length; next++) {
          for (int[] p : generators) {
            int image = p[queue[next]];
            if (!orbit[image]) {
              orbit[image] = true;
              queue[length++] = image;
            }
          }
        }
        return orbit;
      }

      /**
       * <code>Symmetric(slots)</code> or <code>Antisymmetric(slots)</code> if the symmetries are
       * all permutations of some slots with this behaviour, else the list of the generators
       * <code>{Cycles(...), sign}</code>. The generators which fix the most leading slots come
       * first.
       */
      IAST symmetry() {
        List<int[]> generators = new ArrayList<>();
        IASTAppendable result = F.ListAlloc();
        for (int fixed = rank - 2; fixed >= 0; fixed--) {
          for (int image = fixed + 1; image < rank; image++) {
            if (orbit(fixed, generators)[image]) {
              continue;
            }
            int[] p = new int[rank];
            boolean[] used = new boolean[rank];
            for (int k = 0; k < fixed; k++) {
              p[k] = k;
              used[k] = true;
            }
            p[fixed] = image;
            used[image] = true;
            int sign = complete(p, used, fixed + 1, true, true);
            if (sign != 0) {
              generators.add(p);
              result.append(F.list(cycles(p), F.ZZ(sign)));
            }
          }
        }
        if (generators.isEmpty()) {
          return F.CEmptyList;
        }
        IASTAppendable slots = F.ListAlloc();
        for (int k = 0; k < rank; k++) {
          final int slot = k;
          if (generators.stream().anyMatch(p -> p[slot] != slot)) {
            slots.append(F.ZZ(k + 1));
          }
        }
        int common = exchangeSign(slots);
        return common == 0 ? result : common > 0 ? F.Symmetric(slots) : F.Antisymmetric(slots);
      }

      /** The common sign of the exchanges of two of the slots, or <code>0</code>. */
      private int exchangeSign(IAST slots) {
        int common = 0;
        for (int i = 1; i < slots.size(); i++) {
          for (int j = i + 1; j < slots.size(); j++) {
            int[] p = new int[rank];
            Arrays.setAll(p, k -> k);
            int first = slots.get(i).toIntDefault() - 1;
            int second = slots.get(j).toIntDefault() - 1;
            p[first] = second;
            p[second] = first;
            int sign = dims[first] == dims[second] ? sign(p) : 0;
            if (sign == 0 || (common != 0 && sign != common)) {
              return 0;
            }
            common = sign;
          }
        }
        return common;
      }

      private IAST cycles(int[] p) {
        IASTAppendable cycles = F.ListAlloc();
        boolean[] seen = new boolean[rank];
        for (int start = 0; start < rank; start++) {
          if (seen[start] || p[start] == start) {
            continue;
          }
          IASTAppendable cycle = F.ListAlloc();
          for (int k = start; !seen[k]; k = p[k]) {
            seen[k] = true;
            cycle.append(F.ZZ(k + 1));
          }
          cycles.append(cycle);
        }
        return F.Cycles(cycles);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAssumptions oldAssumptions = engine.getAssumptions();
      OptionArgs options = null;
      IExpr sameTest = S.SameQ;
      if (ast.size() > 2) {
        options = new OptionArgs(ast.topHead(), ast, ast.argSize(), engine);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        IExpr option = options.getOption(S.SameTest);
        if (option.isPresent()) {
          sameTest = option;
        }
      }
      IExpr assumptionExpr = OptionArgs.determineAssumptions(ast, 2, options);

      IExpr arg1 = ast.arg1();
      if (arg1 instanceof IArraySymbol) {
        // IArraySymbol#getSymmetry() answers S.None when no symmetry was declared; TensorSymmetry
        // reports the absence of a symmetry as an empty list of generators
        IExpr symmetry = ((IArraySymbol) arg1).getSymmetry();
        return symmetry.isNone() ? F.CEmptyList : symmetry;
      }
      if (arg1.isNumber()) {
        // a scalar has no slots to permute
        return F.CEmptyList;
      }
      if (arg1 instanceof SparseArrayExpr) {
        final SparseArrayExpr array = (SparseArrayExpr) arg1;
        final int[] dimension = array.getDimension();
        if (dimension.length == 1 || (dimension.length == 2 && dimension[0] != dimension[1])) {
          return F.CEmptyList;
        }
        if (dimension.length == 2) {
          return sparseSquareMatrixSymmetry(array, sameTest(sameTest, engine));
        }
      }
      arg1 = arg1.normal(false);
      if (arg1.isAST()) {
        IAST tensor = (IAST) arg1;
        final IntList dims = LinearAlgebraUtil.dimensions(tensor, tensor.head());
        final int dimsSize = dims.size();
        if (tensor.isList() && (dimsSize == 1
            || (dimsSize == 2 && dims.getInt(0) != dims.getInt(1)))) {
          // a vector has one slot, and the two slots of a non-square matrix can't be exchanged
          return F.CEmptyList;
        }
        if (tensor.isList() && dimsSize >= 3) {
          // the option SameTest only applies to matrices
          SlotSymmetry slots = new SlotSymmetry(tensor, dims, engine);
          return slots.isZero() ? F.ZeroSymmetric(F.CEmptyList) : slots.symmetry();
        }
        if (dimsSize > 0) {
          if (dimsSize == 2 && dims.getInt(0) == dims.getInt(1)) {
            // square matrix
            int rowColumnSize = dims.getInt(0) + 1;
            if (rowColumnSize == 2) {
              if (tensor.getPart(1, 1).isZero()) {
                return F.ZeroSymmetric(F.CEmptyList);
              }
              return F.Symmetric(F.list(F.C1, F.C2));
            }
            return tensorSymmetrySquareMatrix(tensor, rowColumnSize, sameTest, engine);
          }
        }
      }

      // no assumptions are installed here: tensorProperties() reads the map out of the argument
      // directly, so there is nothing to restore afterwards
      {
        Map<IExpr, IAST> tensorProperties = tensorProperties(oldAssumptions, assumptionExpr);
        if (tensorProperties != null) {
          IAST tensorArg1 = tensorProperties.get(arg1);
          if (tensorArg1 != null) {
            if (tensorArg1.isAST(S.Vectors)) {
              return F.CEmptyList;
            }
            if (tensorArg1.isAST(S.Arrays) || tensorArg1.isAST(S.Matrices)) {
              // the stored domain is Arrays(dimensions, elementDomain[, symmetry]); a declared
              // symmetry is always its last argument
              if (tensorArg1.last().isAST()) {
                IAST symmetry = (IAST) tensorArg1.last();
                if (symmetry.isAST(S.Symmetric, 2) //
                    || symmetry.isAST(S.Antisymmetric, 2) || symmetry.isAST(S.ZeroSymmetric, 2)) {
                  return symmetry;
                }
              }
              return F.CEmptyList;
            }
          }
        }

      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** The symmetry of a square sparse matrix, from the stored elements and their mirror images. */
    private static IExpr sparseSquareMatrixSymmetry(SparseArrayExpr matrix,
        BiPredicate<IExpr, IExpr> same) {
      if (matrix.isZeroTensor()) {
        return F.ZeroSymmetric(F.CEmptyList);
      }
      if (matrix.getDimension()[0] == 1 || matrix.forAllMirrored(same)) {
        return F.Symmetric(F.list(F.C1, F.C2));
      }
      if (matrix.forAllMirrored((x, y) -> same.test(x, y.negate()))) {
        return F.Antisymmetric(F.list(F.C1, F.C2));
      }
      return F.CEmptyList;
    }

    /**
     * @param squareMatrix
     * @param rowColumnSize the row and column size of the square matrix
     * @param engine the evaluation engine
     * @return
     */
    private static IExpr tensorSymmetrySquareMatrix(IAST squareMatrix, int rowColumnSize,
        IExpr sameTest, EvalEngine engine) {
      IExpr temp = isZeroSymmetricSquareMatrix(squareMatrix, rowColumnSize);
      if (temp.isPresent()) {
        return temp;
      }
      // the two hypotheses are independent: a matrix whose upper triangle happens to satisfy one of
      // them in some row says nothing about the other
      BiPredicate<IExpr, IExpr> same = sameTest(sameTest, engine);
      if (isSymmetricSquareMatrix(squareMatrix, rowColumnSize, same)) {
        return F.Symmetric(F.list(F.C1, F.C2));
      }
      if (isAntiSymmetricSquareMatrix(squareMatrix, rowColumnSize, same)) {
        return F.Antisymmetric(F.list(F.C1, F.C2));
      }
      return F.CEmptyList;
    }

    /**
     * The equality predicate for the <code>SameTest</code> option. {@link S#Automatic} is the
     * registered default and means {@link S#SameQ}, which is tested structurally rather than by
     * evaluating <code>SameQ</code>.
     */
    private static BiPredicate<IExpr, IExpr> sameTest(IExpr sameTest, EvalEngine engine) {
      if (sameTest == S.SameQ || sameTest == S.Automatic) {
        return (a, b) -> a.equals(b);
      }
      return (a, b) -> engine.evalTrue(sameTest, a, b);
    }

    /** Tests <code>m[[i,j]] == m[[j,i]]</code> over the upper triangle. */
    private static boolean isSymmetricSquareMatrix(IAST squareMatrix, int rowColumnSize,
        BiPredicate<IExpr, IExpr> same) {
      for (int i = 1; i < rowColumnSize; i++) {
        for (int j = i + 1; j < rowColumnSize; j++) {
          if (!same.test(squareMatrix.getPart(i, j), squareMatrix.getPart(j, i))) {
            return false;
          }
        }
      }
      return true;
    }

    /**
     * Tests <code>m[[i,j]] == -m[[j,i]]</code> over the upper triangle. The diagonal is included,
     * because that relation forces <code>m[[i,i]]</code> to vanish.
     */
    private static boolean isAntiSymmetricSquareMatrix(IAST squareMatrix, int rowColumnSize,
        BiPredicate<IExpr, IExpr> same) {
      for (int i = 1; i < rowColumnSize; i++) {
        for (int j = i; j < rowColumnSize; j++) {
          if (!same.test(squareMatrix.getPart(i, j), squareMatrix.getPart(j, i).negate())) {
            return false;
          }
        }
      }
      return true;
    }

    /**
     * @param squareMatrix
     * @param rowColumnSize the row and column size of the square matrix
     * @return
     */
    private static @AllowNIL IExpr isZeroSymmetricSquareMatrix(IAST squareMatrix, int rowColumnSize) {
      boolean isZero = true;
      for (int i = 1; i < rowColumnSize; i++) {
        for (int j = 1; j < rowColumnSize; j++) {
          if (!squareMatrix.getPart(i, j).isZero()) {
            isZero = false;
            break;
          }
        }
        if (!isZero) {
          break;
        }
      }
      if (isZero) {
        return F.ZeroSymmetric(F.List());
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Assumptions, S.$Assumptions), //
          F.Rule(S.SameTest, S.Automatic)));
    }
  }


  private static class TensorRank extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a QuantityArray ranks as the array it stands for, not as its two arguments
      IExpr arg1 = QuantityFunctions.normalizeQuantityArray(ast.arg1());
      if (arg1.isAST(S.MatrixSymbol, 2)) {
        // MatrixSymbol(a) is a matrix of unknown dimensions
        return F.C2;
      }
      if (arg1.isAST(S.VectorSymbol, 2)) {
        // VectorSymbol(v) is a vector of unknown length
        return F.C1;
      }

      IExpr dimensions = dimensionsUnderAssumptions(ast, arg1, engine);
      if (dimensions.isPresent()) {
        return F.ZZ(((IAST) dimensions).argSize());
      }

      if (arg1.isNumericFunction()) {
        if (engine.evalN(arg1).isNumber()) {
          return F.C0;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          F.list(F.Rule(S.Assumptions, S.$Assumptions)));
    }
  }


  private static class ReflectionTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int dim = arg1.isVector();
      if (dim > 0) {
        IAST v = (IAST) arg1.normal(false);
        IExpr magnitude = squaredNorm(v, dim, engine);
        if (magnitude.isZero()) {
          // Direction vector `1` has zero magnitude.
          return Errors.printMessage(S.ReflectionTransform, "idir", F.list(arg1), engine);
        }
        // a reflection normal to `v` is a scaling by the factor -1 along `v`
        IAST matrix =
            homogeneousMatrix(directionalScalingMatrix(F.CN1, v, magnitude, dim), null, dim);
        if (ast.isAST2()) {
          // ReflectionTransform(v, p) - the mirror goes through the point `p`
          return centeredTransform(F.TransformationFunction(matrix), ast.arg2(), dim);
        }
        return F.TransformationFunction(matrix);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }
  }


  private static class RotationTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr phi = ast.arg1();
      if (phi.isList()) {
        // RotationTransform({u, v}) - rotate the vector `u` into the direction of the vector `v`
        int pairDim = VectorAnalysisFunctions.vectorPairDimension(phi);
        if (pairDim <= 0 || ast.size() > 3) {
          return F.NIL;
        }
        IAST linear = VectorAnalysisFunctions.rotationMatrixPlane(F.NIL, phi, engine);
        if (linear.isNIL()) {
          return F.NIL;
        }
        IAST matrix = homogeneousMatrix(linear, null, pairDim);
        if (ast.isAST2()) {
          // RotationTransform({u, v}, p) - rotate around the point `p`
          return centeredTransform(F.TransformationFunction(matrix), ast.arg2(), pairDim);
        }
        return F.TransformationFunction(matrix);
      }
      if (ast.isAST1()) {
        // TransformationFunction({{Cos(phi), -Sin(phi), 0}, {Sin(phi), Cos(phi), 0}, {0, 0, 1}})
        return F.TransformationFunction(F.list(F.list(F.Cos(phi), F.Negate(F.Sin(phi)), F.C0),
            F.list(F.Sin(phi), F.Cos(phi), F.C0), F.list(F.C0, F.C0, F.C1)));
      }

      IExpr arg2 = ast.arg2();
      int dim = arg2.isVector();
      if (dim == 3) {
        // RotationTransform(phi, w) - rotate around the axis `w` through the origin; the 3x3
        // rotation has to be embedded in a 4x4 homogeneous matrix
        IAST linear = VectorAnalysisFunctions.rotationMatrix3D(phi, (IAST) arg2.normal(false), //
            engine);
        if (linear.isNIL()) {
          // Direction vector `1` has zero magnitude.
          return Errors.printMessage(S.RotationTransform, "idir", F.list(arg2), engine);
        }
        IAST matrix = homogeneousMatrix(linear, null, 3);
        if (ast.isAST3()) {
          // RotationTransform(phi, w, p) - rotate around the axis `w` through the point `p`
          return centeredTransform(F.TransformationFunction(matrix), ast.arg3(), 3);
        }
        return F.TransformationFunction(matrix);
      }
      if (ast.isAST2() && dim == 2) {
        // RotationTransform(phi, p) - rotate around the point `p`
        return centeredTransform(F.RotationTransform(phi), arg2, 2);
      }
      int pairDim = VectorAnalysisFunctions.vectorPairDimension(arg2);
      if (pairDim > 0) {
        // RotationTransform(phi, {u, v}) - rotate from the direction of `u` towards the direction
        // of `v` in the plane they span
        IAST linear = VectorAnalysisFunctions.rotationMatrixPlane(phi, arg2, engine);
        if (linear.isNIL()) {
          return F.NIL;
        }
        IAST matrix = homogeneousMatrix(linear, null, pairDim);
        if (ast.isAST3()) {
          // RotationTransform(phi, {u, v}, p) - rotate around the point `p`
          return centeredTransform(F.TransformationFunction(matrix), ast.arg3(), pairDim);
        }
        return F.TransformationFunction(matrix);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }
  }


  private static class ScalingTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr s = ast.arg1();
      int scalingDim = s.isVector();
      if (scalingDim > 0) {
        // ScalingTransform({s1, s2, ...}) - scale along the coordinate axes
        // TransformationFunction(DiagonalMatrix(Join(s, {1})))
        IExpr scaling = F.TransformationFunction(F.DiagonalMatrix(F.Join(s, F.list(F.C1))));
        if (ast.isAST1()) {
          return scaling;
        }
        if (ast.isAST2()) {
          // ScalingTransform({s1, s2, ...}, p) - leave the point `p` fixed
          return centeredTransform(scaling, ast.arg2(), scalingDim);
        }
        return F.NIL;
      }
      if (ast.size() >= 3) {
        // ScalingTransform(s, v) - scale by the factor `s` along the direction `v`
        IExpr direction = ast.arg2();
        int dim = direction.isVector();
        if (dim > 0) {
          IAST v = (IAST) direction.normal(false);
          IExpr magnitude = squaredNorm(v, dim, engine);
          if (magnitude.isZero()) {
            // Direction vector `1` has zero magnitude.
            return Errors.printMessage(S.ScalingTransform, "idir", F.list(direction), engine);
          }
          IAST matrix =
              homogeneousMatrix(directionalScalingMatrix(s, v, magnitude, dim), null, dim);
          if (ast.isAST3()) {
            // ScalingTransform(s, v, p) - leave the point `p` fixed
            return centeredTransform(F.TransformationFunction(matrix), ast.arg3(), dim);
          }
          return F.TransformationFunction(matrix);
        }
      }
      return F.NIL;

    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }
  }
  private static class SymbolicDeltaProductArray extends AbstractFunctionEvaluator
      implements ISymbolicArray {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NONTHREADABLE);
    }

    @Override
    public IAST getDimensions(IAST ast) {
      if (ast.isAST2() && ast.first().isList()) {
        return (IAST) ast.first();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

  }

  private static final class SymbolicIdentityArray extends SymbolicShapeArray {

    /**
     * {@inheritDoc}
     *
     * <p>
     * <code>SymbolicIdentityArray({n1,...,nk})</code> stands for the
     * <code>n1 x ... x nk x n1 x ... x nk</code> array whose entry is <code>1</code> where all
     * index pairs agree, so its dimensions are the argument written twice - which is the shape
     * {@link S#Normal} builds as well.
     * </p>
     */
    @Override
    public IAST getDimensions(IAST ast) {
      IAST dimensions = super.getDimensions(ast);
      if (dimensions.isPresent()) {
        return SymbolicArrayUtil.joinDimensions(dimensions, dimensions);
      }
      return F.NIL;
    }
  }

  /**
   * An inert one-argument symbolic array whose shape is its own first argument, such as
   * <code>SymbolicOnesArray({2,3})</code>. It never evaluates; it exists so that the shape is known
   * to {@link ISymbolicArray#getDimensions(IAST)} and so that arithmetic does not thread it into
   * the elements of a list.
   */
  private abstract static class SymbolicShapeArray extends AbstractFunctionEvaluator
      implements ISymbolicArray {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NONTHREADABLE);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public IAST getDimensions(IAST ast) {
      if (ast.isAST1() && ast.first().isList()) {
        return (IAST) ast.first();
      }
      return F.NIL;
    }
  }

  /** <code>SymbolicOnesArray({d1,d2,...})</code> */
  private static final class SymbolicOnesArray extends SymbolicShapeArray {
  }

  /** <code>SymbolicZerosArray({d1,d2,...})</code> */
  private static final class SymbolicZerosArray extends SymbolicShapeArray {
  }

  private static class ShearingTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr phi = ast.arg1();
      IExpr direction = ast.arg2();
      IExpr normal = ast.arg3();
      int dim = direction.isVector();
      if (dim <= 0 || normal.isVector() != dim) {
        return F.NIL;
      }
      IAST u = (IAST) direction.normal(false);
      IAST n = (IAST) normal.normal(false);
      IExpr normU = engine.evaluate(F.Norm(u));
      if (normU.isZero()) {
        // Direction vector `1` has zero magnitude.
        return Errors.printMessage(S.ShearingTransform, "idir", F.list(direction), engine);
      }
      IExpr normN = engine.evaluate(F.Norm(n));
      if (normN.isZero()) {
        // Direction vector `1` has zero magnitude.
        return Errors.printMessage(S.ShearingTransform, "idir", F.list(normal), engine);
      }
      // KroneckerDelta(i,j) + Tan(phi)*u_i*Conjugate(n_j) / (Norm(u)*Norm(n))
      IExpr tan = F.Tan(phi);
      IExpr scale = F.Times(normU, normN);
      IAST linear = F.mapRange(0, dim, i -> F.mapRange(0, dim, j -> {
        IExpr entry = F.Divide(F.Times(tan, u.get(i + 1), F.Conjugate(n.get(j + 1))), scale);
        return i == j ? F.Plus(F.C1, entry) : entry;
      }));
      IAST matrix = homogeneousMatrix(linear, null, dim);
      if (ast.size() == 5) {
        // ShearingTransform(phi, u, n, p) - leave the point `p` fixed
        return centeredTransform(F.TransformationFunction(matrix), ast.arg4(), dim);
      }
      return F.TransformationFunction(matrix);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }
  }


  /**
   * <code>GeometricTransformation(g, tf)</code> - the graphics primitive <code>g</code> with the
   * transformation <code>tf</code> applied to it.
   *
   * <p>
   * A {@link S#TransformationFunction} second argument is rewritten as the pair
   * <code>{linear, translation}</code>, which is the form the result is displayed in. The primitive
   * itself is left alone: the transformation is applied when the graphic is rendered, not here.
   */
  private static class GeometricTransformation extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST2()) {
        return F.NIL;
      }
      IExpr transformation = affinePair(ast.arg2());
      // NIL when nothing was rewritten, which is also what stops this from re-evaluating
      return transformation.isNIL() ? F.NIL : ast.setAtCopy(2, transformation);
    }

    /**
     * The <code>{linear, translation}</code> pair of a {@link S#TransformationFunction}, or of
     * every such function in a list of transformations.
     *
     * @return {@link F#NIL} if there is nothing to rewrite
     */
    private static @AllowNIL IExpr affinePair(IExpr transformation) {
      if (transformation.isAST(S.TransformationFunction, 2)) {
        return splitHomogeneous(transformation.first());
      }
      if (transformation.isList()) {
        IAST list = (IAST) transformation;
        IASTAppendable result = F.NIL;
        for (int i = 1; i < list.size(); i++) {
          IExpr pair = affinePair(list.get(i));
          if (pair.isPresent()) {
            if (result.isNIL()) {
              result = list.copyAppendable();
            }
            result.set(i, pair);
          }
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * Split the <code>(dim+1) x (dim+1)</code> homogeneous matrix
     * <code>{{linear, translation}, {0, ..., 0, 1}}</code> back into its two parts - the inverse of
     * {@link TensorFunctions#homogeneousMatrix(IAST, IAST, int)}.
     *
     * @return {@link F#NIL} if the matrix does not have that shape, in which case the
     *         transformation is projective and has no <code>{linear, translation}</code> form
     */
    private static @AllowNIL IExpr splitHomogeneous(IExpr expr) {
      if (!expr.isList()) {
        return F.NIL;
      }
      IAST matrix = (IAST) expr;
      int dim = matrix.argSize() - 1;
      if (dim < 1) {
        return F.NIL;
      }
      for (int i = 1; i < matrix.size(); i++) {
        if (!matrix.get(i).isList() || matrix.get(i).argSize() != dim + 1) {
          return F.NIL;
        }
      }
      IAST lastRow = (IAST) matrix.get(dim + 1);
      for (int j = 1; j <= dim; j++) {
        if (!lastRow.get(j).isZero()) {
          return F.NIL;
        }
      }
      if (!lastRow.get(dim + 1).isOne()) {
        return F.NIL;
      }
      IASTAppendable linear = F.ListAlloc(dim);
      IASTAppendable translation = F.ListAlloc(dim);
      for (int i = 1; i <= dim; i++) {
        IAST row = (IAST) matrix.get(i);
        linear.append(row.subList(1, dim + 1));
        translation.append(row.get(dim + 1));
      }
      return F.list(linear, translation);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class TransformationFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.TransformationFunction, 2)) {
        if (ast.isAST(S.TransformationFunction, 2) && ast.arg1().isList()) {
          // The wrapped matrix should be printed on a single line, so clear the matrix formatting
          // flag which `F.matrix()`, `DiagonalMatrix`, `Dot` or `Inverse` may have set.
          IAST matrix = (IAST) ast.arg1();
          matrix.clearFlag(Flag.IS_MATRIX);
          if (matrix.isMatrix(false) != null && !matrix.isFree(IExpr::isInexactNumber, false)
              && matrix.forAll(row -> ((IAST) row).forAll(x -> x.isNumericFunction(true)))) {
            // a numeric matrix with an inexact entry is a matrix of inexact numbers
            IExpr numeric = engine.evalN(matrix);
            if (numeric.isList() && !numeric.equals(matrix)) {
              ((IAST) numeric).clearFlag(Flag.IS_MATRIX);
              return F.TransformationFunction(numeric);
            }
          }
        }
        return F.NIL;
      }

      IAST operator = (IAST) ast.head();
      IExpr m = operator.arg1();
      if (!ast.isAST1()) {
        // `1` called with `2` arguments; 1 argument is expected.
        return Errors.printMessage(S.TransformationFunction, "argx",
            F.List(ast, F.ZZ(ast.argSize())), engine);
      }
      int dim = ast.arg1().isVector();
      int[] matrixDimension = m.isMatrix(false);
      if (dim > 0) {
        if (matrixDimension != null && matrixDimension[1] != dim + 1) {
          // a point of another dimension than the transformation's stays as it is
          return F.NIL;
        }
        IAST v = (IAST) ast.arg1().normal(false);
        return transformPoint(m, v, dim);
      }
      // a list of points: every one of them is transformed
      int[] dims = ast.arg1().isMatrix(false);
      int[] matrixDims = m.isMatrix(false);
      if (dims != null && matrixDims != null && dims[1] == matrixDims[0] - 1) {
        IAST points = (IAST) ast.arg1().normal(false);
        return points.map(point -> transformPoint(m, (IAST) point, dims[1]), 1);
      }
      if (ast.arg1().isAST() && matrixDims != null && matrixDims[0] == matrixDims[1]
          && matrixDims[0] > 1) {
        return transformRegion((IAST) m.normal(false), (IAST) ast.arg1(), engine);
      }
      return F.NIL;
    }

    /**
     * The image <code>Take(w, n)/w(n+1)</code> of the point <code>v</code> of dimension
     * <code>n</code> with <code>w = m . Join(v, {1})</code>; an affine <code>m</code>, whose last
     * row is <code>{0, ..., 0, 1}</code>, needs no division.
     */
    private static IExpr transformPoint(IExpr m, IAST v, int n) {
      IExpr w = F.Dot(m, F.Join(v, F.list(F.C1)));
      if (m.isList() && m.last().isList()) {
        IAST lastRow = (IAST) m.last();
        boolean affine = lastRow.argSize() == n + 1 && lastRow.last().isOne();
        for (int j = 1; affine && j <= n; j++) {
          affine = lastRow.get(j).isZero();
        }
        if (!affine) {
          // a projective transformation divides by the homogeneous coordinate
          return F.Divide(F.Take(w, F.ZZ(n)), F.Last(w));
        }
      }
      return F.Take(w, F.ZZ(n));
    }

    /**
     * The primitive mapped by the affine transformation <code>m</code>, if the image is a primitive
     * of the same kind: the point lists of <code>Point, Line, Polygon,...</code> under every affine
     * map, the round primitives <code>Sphere, Ball, Disk, Circle, Cylinder, Cone</code> of a
     * positive numeric radius under a similarity (a rotation or reflection, a translation and a
     * uniform scaling) and every one of them under a translation. A filled <code>Disk</code> or
     * <code>Ball</code> becomes an <code>Ellipsoid</code> otherwise, a <code>Rectangle</code> a
     * <code>Polygon</code> if the axes are not only scaled.
     *
     * @param m the <code>(n+1) x (n+1)</code> homogeneous matrix of the transformation
     * @param region the primitive
     * @return {@link F#NIL} if the image is not such a primitive
     */
    private static @AllowNIL IExpr transformRegion(IAST m, IAST region, EvalEngine engine) {
      final int n = m.argSize() - 1;
      final IAST lastRow = (IAST) m.get(n + 1);
      for (int j = 1; j <= n; j++) {
        if (!lastRow.get(j).isZero()) {
          // a projective transformation bends no straight line, but it doesn't keep proportions
          return F.NIL;
        }
      }
      if (!lastRow.get(n + 1).isOne()) {
        return F.NIL;
      }
      final IExpr head = region.head();
      if (head == S.Point || head == S.Line || head == S.Polygon || head == S.Triangle
          || head == S.Simplex || head == S.Tetrahedron || head == S.Hexahedron
          || head == S.Pyramid || head == S.Prism) {
        if (!region.isAST1()) {
          // options like VertexNormals don't follow the points
          return F.NIL;
        }
        final IExpr points = transformPoints(m, n, region.arg1(), 3, engine);
        return points.isPresent() ? F.unaryAST1(head, points) : F.NIL;
      }
      if (head == S.Rectangle) {
        return n == 2 ? transformRectangle(m, region, engine) : F.NIL;
      }
      final boolean axisPrimitive = head == S.Cylinder || head == S.Cone;
      final boolean filled = head == S.Disk || head == S.Ball;
      if (!axisPrimitive && !filled && head != S.Sphere && head != S.Circle) {
        return F.NIL;
      }
      if (region.argSize() < 1 || region.argSize() > 2) {
        return F.NIL;
      }
      final IExpr radius = region.isAST2() ? region.arg2() : F.C1;
      final IExpr points;
      if (axisPrimitive) {
        final int[] axisDims = region.arg1().isMatrix(false);
        points = axisDims != null && axisDims[0] == 2
            ? transformPoints(m, n, region.arg1(), 2, engine)
            : F.NIL;
      } else {
        points = transformPoints(m, n, region.arg1(), 2, engine);
      }
      if (points.isNIL()) {
        return F.NIL;
      }
      final IAST linear = linearPart(m, n);
      if (linear.forAll((row, i) -> ((IAST) row).forAll((x, j) -> i == j ? x.isOne() : x.isZero()),
          1)) {
        // a translation moves the primitive as it is, also an ellipse given by its semi-axes
        return F.binaryAST2(head, points, radius);
      }
      if (n == 2 && !radius.isList() && !radius.isNumericFunction(true)) {
        // in the plane a rotation or reflection with a uniform scaling c keeps a disk or a circle
        // with a symbolic radius r round: Sqrt(c^2*r^2); a ball becomes an ellipsoid
        final IExpr square = similaritySquare(linear, n, engine);
        if (square.isPresent()) {
          return F.binaryAST2(head, points,
              engine.evaluate(F.Sqrt(F.Times(square, F.Sqr(radius)))));
        }
      }
      if (!radius.isList() && radius.isNumericFunction(true) && radius.isPositiveResult()) {
        // a radius which is a positive number, also an exact one like Sqrt(2) or Pi
        final IExpr square = similaritySquare(linear, n, engine);
        if (square.isPresent()) {
          // a rotation or reflection with a uniform scaling keeps the primitive round
          return F.binaryAST2(head, points, engine.evaluate(F.Times(radius, F.Sqrt(square))));
        }
      }
      if (filled && points.isVector() == n) {
        // the image of a filled ellipse or ellipsoid with the semi-axes r is the ellipsoid of the
        // matrix A.DiagonalMatrix(r^2).Transpose(A)
        final IExpr squares = radius.isList() ? radius : F.constantArray(radius, n);
        if (!squares.isList() || squares.argSize() != n || squares.exists(IExpr::isList)) {
          return F.NIL;
        }
        final IExpr matrix = LinearAlgebraUtil.dotTogether(engine, linear,
            F.DiagonalMatrix(((IAST) squares).map(r -> F.Sqr(r), 1)), F.Transpose(linear));
        if (!matrix.isList()) {
          return F.NIL;
        }
        final IAST simplifiedMatrix =
            ((IAST) matrix).map(row -> ((IAST) row).map(x -> simplified(x, engine), 1), 1);
        return F.binaryAST2(S.Ellipsoid, points, simplifiedMatrix);
      }
      return F.NIL;
    }

    /**
     * The image of <code>Rectangle(p1, p2)</code>: a rectangle if the transformation scales the
     * axes by numbers, otherwise the polygon of the mapped corners <code>{x1, y1}, {x1, y2}, {x2,
     * y2}, {x2, y1}</code>.
     */
    private static @AllowNIL IExpr transformRectangle(IAST m, IAST rectangle, EvalEngine engine) {
      final IExpr p1;
      final IExpr p2;
      if (rectangle.argSize() == 0) {
        p1 = F.List(F.C0, F.C0);
        p2 = F.List(F.C1, F.C1);
      } else if (rectangle.argSize() == 1) {
        p1 = rectangle.arg1();
        p2 = engine.evaluate(F.Plus(p1, F.List(F.C1, F.C1)));
      } else if (rectangle.argSize() == 2) {
        p1 = rectangle.arg1();
        p2 = rectangle.arg2();
      } else {
        return F.NIL;
      }
      if (p1.isVector() != 2 || p2.isVector() != 2) {
        return F.NIL;
      }
      final IExpr x1 = p1.first();
      final IExpr y1 = p1.second();
      final IExpr x2 = p2.first();
      final IExpr y2 = p2.second();
      final IAST linear = linearPart(m, 2);
      final IExpr a = linear.getPart(1, 1);
      final IExpr d = linear.getPart(2, 2);
      if (linear.getPart(1, 2).isZero() && linear.getPart(2, 1).isZero() && a.isReal()
          && d.isReal() && !a.isZero() && !d.isZero()) {
        // the axes are scaled: a negative factor swaps the sides
        final IExpr q1 = transformPoints(m, 2, F.List(a.isNegative() ? x2 : x1,
            d.isNegative() ? y2 : y1), 1, engine);
        final IExpr q2 = transformPoints(m, 2, F.List(a.isNegative() ? x1 : x2,
            d.isNegative() ? y1 : y2), 1, engine);
        return q1.isPresent() && q2.isPresent() ? F.binaryAST2(S.Rectangle, q1, q2) : F.NIL;
      }
      final IExpr corners = transformPoints(m, 2,
          F.List(F.List(x1, y1), F.List(x1, y2), F.List(x2, y2), F.List(x2, y1)), 2, engine);
      return corners.isPresent() ? F.unaryAST1(S.Polygon, corners) : F.NIL;
    }

    /**
     * Map a point, or a list of points (nested at most <code>depth</code> levels), by the affine
     * transformation <code>m</code>.
     *
     * @return {@link F#NIL} if <code>coordinates</code> are no such points of dimension
     *         <code>n</code>
     */
    private static @AllowNIL IExpr transformPoints(IAST m, int n, IExpr coordinates, int depth,
        EvalEngine engine) {
      final IExpr list = coordinates.normal(false);
      if (!list.isList() || list.argSize() == 0 || depth <= 0) {
        return F.NIL;
      }
      if (list.isVector() == n && ((IAST) list).forAll(x -> !x.isList())) {
        return engine.evaluate(F.Take(F.Dot(m, F.Join(list, F.list(F.C1))), F.ZZ(n)));
      }
      final IASTAppendable result = F.ListAlloc(list.argSize());
      for (IExpr element : (IAST) list) {
        final IExpr image = transformPoints(m, n, element, depth - 1, engine);
        if (image.isNIL()) {
          return F.NIL;
        }
        result.append(image);
      }
      return result;
    }

    /** The <code>n x n</code> linear part of the homogeneous matrix <code>m</code>. */
    private static IAST linearPart(IAST m, int n) {
      return F.mapRange(1, n + 1, i -> F.mapRange(1, n + 1, j -> ((IAST) m.get(i)).get(j)));
    }

    /**
     * The square <code>s^2</code> of the factor of a similarity, whose linear part <code>A</code>
     * satisfies <code>Transpose(A).A == s^2 * IdentityMatrix(n)</code>.
     *
     * @return {@link F#NIL} if the linear part distorts angles or is singular
     */
    private static @AllowNIL IExpr similaritySquare(IAST linear, int n, EvalEngine engine) {
      final IExpr gram = LinearAlgebraUtil.dotTogether(engine, F.Transpose(linear), linear);
      if (gram.isMatrix(false) == null) {
        return F.NIL;
      }
      final IExpr square = simplified(((IAST) gram).getPart(1, 1), engine);
      if (square.isPossibleZero(true) || (square.isNumber() && !square.isPositiveResult())) {
        return F.NIL;
      }
      for (int i = 1; i <= n; i++) {
        for (int j = 1; j <= n; j++) {
          final IExpr entry = ((IAST) gram).getPart(i, j);
          final IExpr difference = simplified(i == j ? F.Subtract(entry, square) : entry, engine);
          if (!difference.isPossibleZero(true)) {
            return F.NIL;
          }
        }
      }
      return square;
    }

    private static IExpr simplified(IExpr expr, EvalEngine engine) {
      final IExpr value = engine.evaluate(expr);
      return value.isNumber() ? value : engine.evaluate(F.Simplify(value));
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }


  }


  private static class TranslationTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int dim = ast.arg1().isVector();

      if (dim > 0) {
        IAST v = (IAST) ast.arg1().normal(false);
        int len = dim + 1;

        IAST matrix = F.matrix((i, j) -> {
          if (i == j) {
            return F.C1;
          }
          if (j == dim && i < len) {
            return v.get(i + 1);
          }
          return F.C0;
        }, len, len);

        return F.TransformationFunction(matrix);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.READPROTECTED);
    }

  }

  private static Map<IExpr, IAST> tensorProperties(IAssumptions oldAssumptions,
      IExpr assumptionExpr) {
    if (assumptionExpr.isPresent() && assumptionExpr.isAST()) {
      IAssumptions assumptions =
          org.matheclipse.core.eval.util.Assumptions.getInstance(assumptionExpr);
      if (assumptions != null) {
        return assumptions.getTensorsMap();
      }
    } else {
      if (oldAssumptions != null) {
        return oldAssumptions.getTensorsMap();
      }
    }
    return null;
  }

  public static void initialize() {
    Initializer.init();
  }

  private TensorFunctions() {}
}
