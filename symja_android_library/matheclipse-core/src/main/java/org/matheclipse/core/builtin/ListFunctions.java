package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import org.apache.commons.text.similarity.LevenshteinDistance;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import org.hipparchus.stat.StatUtils;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ArgumentTypeStopException;
import org.matheclipse.core.eval.exception.FlowControlException;
import org.matheclipse.core.eval.exception.NoEvalException;
import org.matheclipse.core.eval.exception.ResultException;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.util.ISequence;
import org.matheclipse.core.eval.util.Iterator;
import org.matheclipse.core.eval.util.LevelSpec;
import org.matheclipse.core.eval.util.LevelSpecification;
import org.matheclipse.core.eval.util.NumberAccumulator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.PerLevelIntSpec;
import org.matheclipse.core.eval.util.Sequence;
import org.matheclipse.core.eval.util.positions.DeletePositions;
import org.matheclipse.core.eval.util.positions.InsertPositions;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.RealNumberComparison;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.DispatchExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr.RangeException;
import org.matheclipse.core.expression.data.NumericArrayExpr.TypeException;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.generic.Comparators.SameTestComparator;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IIterator;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumericArray;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.reflection.system.Product;
import org.matheclipse.core.reflection.system.Sum;
import org.matheclipse.core.visit.VisitorLevelSpecification;
import org.matheclipse.core.visit.VisitorRemoveLevelSpecification;
import org.matheclipse.core.visit.VisitorReplaceAll;

public final class ListFunctions {

  /**
   * Internal signal which ends a traversal early (enough results in <code>Cases</code>, mismatched
   * shapes in <code>Pick</code>). It is distinct from {@link AbortException}, so that an
   * <code>Abort[]</code> evaluated in a user test or rule reaches the caller.
   */
  private static final class StopVisit extends FlowControlException {
    private static final long serialVersionUID = 4312218935227347071L;

    static final StopVisit STOP = new StopVisit();
  }

  /**
   * The argument positions <code>1, 2, ..., ast.argSize()</code>, to be sorted by an index
   * comparator.
   */
  static Integer[] argumentIndexes(IAST ast) {
    final int argSize = ast.argSize();
    Integer[] indexes = new Integer[argSize];
    for (int i = 1; i <= argSize; i++) {
      indexes[i - 1] = i;
    }
    return indexes;
  }

  /**
   * See <a href="https://stackoverflow.com/a/4859279/24819">Get the indices of an array after
   * sorting?</a>
   */
  private static class LargestIndexComparator implements Comparator<Integer> {
    protected final IAST ast;
    protected EvalEngine engine;

    public LargestIndexComparator(IAST ast, EvalEngine engine) {
      this.ast = ast;
      this.engine = engine;
    }

    public Integer[] createIndexArray() {
      return argumentIndexes(ast);
    }

    @Override
    public int compare(Integer index1, Integer index2) {
      IExpr arg1 = ast.get(index1);
      IExpr arg2 = ast.get(index2);
      if (arg1.isReal() && arg2.isReal()) {
        // ordered by value: Greater calls nearly equal machine numbers equal
        return RealNumberComparison.order((IReal) arg2, (IReal) arg1);
      }
      if (arg1.isNumericFunction(false) && arg2.isNumericFunction(false)) {
        if (engine.evalGreater(arg1, arg2)) {
          return -1;
        }
        if (engine.evalLess(arg1, arg2)) {
          return 1;
        }
        if (engine.evalEqual(arg1, arg2)) {
          return 0;
        }
      }
      throw NoEvalException.CONST;
    }
  }

  private static final class SmallestIndexComparator extends LargestIndexComparator {
    public SmallestIndexComparator(IAST ast, EvalEngine engine) {
      super(ast, engine);
    }

    @Override
    public int compare(Integer index1, Integer index2) {
      IExpr arg1 = ast.get(index1);
      IExpr arg2 = ast.get(index2);
      if (arg1.isReal() && arg2.isReal()) {
        return RealNumberComparison.order((IReal) arg1, (IReal) arg2);
      }
      if (arg1.isNumericFunction(false) && arg2.isNumericFunction(false)) {
        if (engine.evalLess(arg1, arg2)) {
          return -1;
        }
        if (engine.evalGreater(arg1, arg2)) {
          return 1;
        }
        if (engine.evalEqual(arg1, arg2)) {
          return 0;
        }
      }
      throw NoEvalException.CONST;
    }
  }

  private interface IVariablesFunction {
    public IExpr evaluate(final ISymbol[] variables, final IExpr[] index);
  }

  private static class TableFunction implements IVariablesFunction {
    final EvalEngine fEngine;

    final IExpr fValue;

    public TableFunction(final EvalEngine engine, final IExpr value) {
      fEngine = engine;
      fValue = value;
    }

    /**
     * The locals of the <code>Module</code>, <code>With</code> and <code>Function</code> constructs
     * in {@link #fValue}, determined on first use.
     */
    private Set<ISymbol> fScopeLocals = null;

    /**
     * An iterator variable which is also a local of a nested <code>Module</code>,
     * <code>With</code>, <code>Function</code> or dynamic block must not be replaced inside it:
     * <code>With({i = i}, f(i))</code> takes the current value of <code>i</code>. The iterator
     * values are then assigned like in a <code>Block</code>.
     *
     * @return {@link F#NIL} if no iterator variable is a local of a nested scope
     */
    private @AllowNIL IExpr evaluateScoped(final ISymbol[] variables, final IExpr[] index) {
      if (fScopeLocals == null) {
        fScopeLocals = org.matheclipse.core.patternmatching.CaptureAvoidance.scopeLocals(fValue);
        collectDynamicLocals(fValue, fScopeLocals);
      }
      if (fScopeLocals.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable blockVariables = null;
      for (int i = 0; i < variables.length; i++) {
        if (variables[i] != null && fScopeLocals.contains(variables[i])) {
          blockVariables = F.ListAlloc(variables.length);
          break;
        }
      }
      if (blockVariables == null) {
        return F.NIL;
      }
      for (int i = 0; i < variables.length; i++) {
        if (variables[i] != null) {
          blockVariables.append(F.Set(variables[i], index[i]));
        }
      }
      return fEngine.evaluate(F.Block(blockVariables, fValue));
    }

    /**
     * The iterator variables of the nested <code>Table</code>, <code>Sum</code>,
     * <code>Product</code> and <code>Do</code> constructs in <code>expr</code>. Such a construct
     * binds its variable again: <code>Table(Table(i, {i, 3}), {i, 2})</code> is
     * <code>{{1,2,3},{1,2,3}}</code>. Block and the internal block variants also bind
     * their locals again, so substituting iterator values into their declarations is invalid, as
     * it is for the name of a pattern.
     */
    private static void collectDynamicLocals(IExpr expr, Set<ISymbol> variables) {
      if (expr instanceof IPatternObject) {
        // a pattern binds its name: k_:>k+1 in a Table over k isn't 1_:>1+1
        ISymbol name = ((IPatternObject) expr).getSymbol();
        if (name != null) {
          variables.add(name);
        }
      }
      if (!expr.isAST()) {
        return;
      }
      IAST ast = (IAST) expr;
      if (ast.isAST2() && ast.arg1().isList() && isDynamicBlock(ast.head())) {
        for (IExpr local : (IAST) ast.arg1()) {
          IExpr name =
              local.isAST(S.Set, 3) || local.isAST(S.SetDelayed, 3) ? local.first() : local;
          if (name.isSymbol()) {
            variables.add((ISymbol) name);
          }
        }
      }
      if (ast.size() > 2 && (ast.isAST(S.Table) || ast.isAST(S.Sum) || ast.isAST(S.Product)
          || ast.isAST(S.Do) || ast.isAST(S.ParallelTable))) {
        for (int i = 2; i < ast.size(); i++) {
          IExpr iterator = ast.get(i);
          if (iterator.isList() && iterator.argSize() >= 2 && iterator.first().isSymbol()) {
            variables.add((ISymbol) iterator.first());
          }
        }
      }
      for (int i = 0; i < ast.size(); i++) {
        collectDynamicLocals(ast.get(i), variables);
      }
    }

    private static boolean isDynamicBlock(IExpr head) {
      if (head == S.Block) {
        return true;
      }
      if (head.isSymbol()) {
        ISymbol symbol = (ISymbol) head;
        if ("Internal`".equals(symbol.getContext().completeContextName())) {
          String name = symbol.getSymbolName();
          return "LocalizedBlock".equals(name) || "InheritedBlock".equals(name);
        }
      }
      return false;
    }

    @Override
    public IExpr evaluate(final ISymbol[] variables, final IExpr[] index) {
      IExpr scoped = evaluateScoped(variables, index);
      if (scoped.isPresent()) {
        return scoped;
      }
      if (variables.length == 1) {
        if (variables[0] == null) {
          return fEngine.evaluate(fValue);
        }
        IExpr temp = F.subst(fValue, x -> x.equals(variables[0]), index[0]);
        return fEngine.evaluate(temp);
      }
      Map<ISymbol, IExpr> map = new IdentityHashMap<ISymbol, IExpr>();
      for (int i = 0; i < variables.length; i++) {
        ISymbol variable = variables[i];
        if (variable != null) {
          map.put(variable, index[i]);
        }
      }
      if (map.isEmpty()) {
        return fEngine.evaluate(fValue);
      }
      IExpr temp = map.size() == 0 ? fValue : F.subst(fValue, map);
      return fEngine.evaluate(temp);
    }

  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Accumulate.setEvaluator(new Accumulate());
      S.Append.setEvaluator(new Append());
      S.AppendTo.setEvaluator(new AppendTo());
      S.Array.setEvaluator(new Array());
      S.ArrayPad.setEvaluator(new ArrayPad());
      S.Cases.setEvaluator(new Cases());
      S.Catenate.setEvaluator(new Catenate());
      S.Commonest.setEvaluator(new Commonest());
      S.Complement.setEvaluator(new Complement());
      S.Composition.setEvaluator(new Composition());
      S.Curry.setEvaluator(new Curry(S.Curry));
      S.OperatorApplied.setEvaluator(new Curry(S.OperatorApplied));
      S.CurryApplied.setEvaluator(new Curry(S.CurryApplied));
      S.ComposeList.setEvaluator(new ComposeList());
      S.ConstantArray.setEvaluator(new ConstantArray());
      S.Count.setEvaluator(new Count());
      S.CountDistinct.setEvaluator(new CountDistinct());
      S.CountDistinctBy.setEvaluator(new CountDistinctBy());
      S.Delete.setEvaluator(new Delete());
      S.DeleteDuplicates.setEvaluator(new DeleteDuplicates());
      S.DeleteDuplicatesBy.setEvaluator(new DeleteDuplicatesBy());
      S.DeleteMissing.setEvaluator(new DeleteMissing());
      S.DeleteCases.setEvaluator(new DeleteCases());
      S.Dispatch.setEvaluator(new Dispatch());
      S.DuplicateFreeQ.setEvaluator(new DuplicateFreeQ());
      S.Drop.setEvaluator(new Drop());
      S.Entropy.setEvaluator(new Entropy());
      S.First.setEvaluator(new First());
      S.FirstCase.setEvaluator(new FirstCase());
      S.FirstPosition.setEvaluator(new FirstPosition());
      S.Fold.setEvaluator(new Fold());
      S.FoldList.setEvaluator(new FoldList());
      S.FoldPairList.setEvaluator(new FoldPairList());
      S.TakeDrop.setEvaluator(new TakeDrop());
      S.SubstitutionSystem.setEvaluator(new SubstitutionSystem());
      S.Gather.setEvaluator(new Gather());
      S.GatherBy.setEvaluator(new GatherBy());
      S.GroupBy.setEvaluator(new GroupBy());
      S.Insert.setEvaluator(new Insert());
      S.Intersection.setEvaluator(new Intersection());
      S.Join.setEvaluator(new Join());
      S.Last.setEvaluator(new Last());
      S.Length.setEvaluator(new Length());
      S.LengthWhile.setEvaluator(new LengthWhile());
      S.LevelQ.setEvaluator(new LevelQ());
      S.Level.setEvaluator(new Level());
      S.Most.setEvaluator(new Most());
      S.Nearest.setEvaluator(new Nearest());
      S.NearestFunction.setEvaluator(new NearestFunction());
      S.NearestTo.setEvaluator(new NearestTo());
      S.PadLeft.setEvaluator(new PadLeft());
      S.PadRight.setEvaluator(new PadRight());
      S.Pick.setEvaluator(new Pick());
      S.Position.setEvaluator(new Position());
      S.Prepend.setEvaluator(new Prepend());
      S.PrependTo.setEvaluator(new PrependTo());
      S.Range.setEvaluator(new Range());
      S.RankedMax.setEvaluator(new RankedMax());
      S.RankedMin.setEvaluator(new RankedMin());
      S.Rest.setEvaluator(new Rest());
      S.Reverse.setEvaluator(new Reverse());
      S.Replace.setEvaluator(new Replace());
      S.ReplaceAll.setEvaluator(new ReplaceAll());
      S.ReplaceList.setEvaluator(new ReplaceList());
      S.ReplacePart.setEvaluator(new ReplacePart());
      S.ReplaceRepeated.setEvaluator(new ReplaceRepeated());
      S.RightComposition.setEvaluator(new RightComposition());
      S.Riffle.setEvaluator(new Riffle());
      S.RotateLeft.setEvaluator(new RotateLeft());
      S.RotateRight.setEvaluator(new RotateRight());
      S.Select.setEvaluator(new Select());
      S.Discard.setEvaluator(new Discard());
      S.SelectFirst.setEvaluator(new SelectFirst());
      S.Split.setEvaluator(new Split());
      S.SplitBy.setEvaluator(new SplitBy());
      S.Subdivide.setEvaluator(new Subdivide());
      S.Table.setEvaluator(new Table());
      S.SubsetMap.setEvaluator(new SubsetMap());
      S.Take.setEvaluator(new Take());
      S.TakeLargest.setEvaluator(new TakeLargestSmallest(false));
      S.TakeLargestBy.setEvaluator(new TakeLargestSmallestBy(false));
      S.TakeList.setEvaluator(new TakeList());
      S.TakeSmallest.setEvaluator(new TakeLargestSmallest(true));
      S.TakeSmallestBy.setEvaluator(new TakeLargestSmallestBy(true));
      S.TakeWhile.setEvaluator(new TakeWhile());
      S.Tally.setEvaluator(new Tally());
      S.Total.setEvaluator(new Total());
      S.Union.setEvaluator(new Union());
      S.UpTo.setEvaluator(new UpTo());
    }
  }

  private static class PositionConverter {
    /**
     * Convert the integer position number >= 0 into an object
     *
     * @param position which should be converted to an object
     * @return the Symja integer number representation
     */
    public IExpr toObject(final int position) {
      return F.ZZ(position);
    }

    /**
     * Convert the object into an integer number >= 0
     *
     * @param position the object which should be converted
     * @return -1 if the conversion is not possible
     */
    public int toInt(final IExpr position) {
      int val = position.toIntDefault();
      if (val < 0) {
        return -1;
      }
      return val;
    }
  }

  public static class MultipleConstArrayFunction implements IVariablesFunction {
    final IExpr fConstantExpr;

    public MultipleConstArrayFunction(final IExpr expr) {
      fConstantExpr = expr;
    }

    @Override
    public IExpr evaluate(final ISymbol[] variables, final IExpr[] index) {
      return fConstantExpr;
    }

  }

  private static class ArrayIterator implements IIterator<IExpr> {
    private final IInteger fOrigin;

    private final int fLength;

    private int fCounter;

    public ArrayIterator(final int to) {
      this(1, to);
    }

    public ArrayIterator(final int origin, final int length) {
      fOrigin = F.ZZ(origin);
      fLength = length;
      fCounter = 0;
    }

    @Override
    public boolean setUp() {
      return true;
    }

    @Override
    public void tearDown() {
      fCounter = 0;
    }

    @Override
    public boolean hasNext() {
      return fCounter < fLength;
    }

    @Override
    public IExpr next() {
      return fOrigin.add(F.ZZ(fCounter++));
    }

    @Override
    public void remove() {
      throw new UnsupportedOperationException();
    }

    @Override
    public int allocHint() {
      return fLength;
    }
  }

  /** Table structure generator (i.e. lists, vectors, matrices, tensors) */
  public static class TableGenerator {

    private final List<? extends IIterator<IExpr>> fIterList;

    private final IExpr fDefaultValue;

    private final IAST fPrototypeList;

    private final IVariablesFunction fFunction;

    private int fIndex;

    /** The position of the iterator which didn't determine its values, or <code>-1</code>. */
    private int fInvalidIterator = -1;

    /** The number of elements the enclosing levels of the table under construction will hold. */
    private long fEnclosingElements = 1L;

    private final IExpr[] fCurrentIndex;

    private final ISymbol[] fCurrentVariable;

    public TableGenerator(final List<? extends IIterator<IExpr>> iterList, final IAST prototypeList,
        final IVariablesFunction function) {
      this(iterList, prototypeList, function, F.NIL);
    }

    public TableGenerator(final List<? extends IIterator<IExpr>> iterList, final IAST prototypeList,
        final IVariablesFunction function, IExpr defaultValue) {
      fIterList = iterList;
      fPrototypeList = prototypeList;
      fFunction = function;
      fIndex = 0;
      fCurrentIndex = new IExpr[iterList.size()];
      fCurrentVariable = new ISymbol[iterList.size()];
      fDefaultValue = defaultValue;
    }

    public IExpr tableRecursive() {
      return tableRecursive(false);
    }

    /**
     * Like {@link #tableRecursive()}, but throws a {@link NoEvalException#CONST} flow control
     * exception if the iterator does not determine the values it iterates over.
     *
     * @return {@link F#NIL} if the iterator is empty
     * @throws FlowControlException
     */
    public IExpr tableThrowRecursive() throws FlowControlException {
      return tableRecursive(true);
    }

    /**
     * Walk the iterator at {@link #fIndex}, recursing into the iterators behind it and handing the
     * innermost variable bindings to {@link #fFunction}.
     *
     * @param throwOnInvalidIterator use {@link IIterator#setUpThrow()}, which raises
     *        {@link NoEvalException} for an iterator that does not determine its values, instead of
     *        {@link IIterator#setUp()}
     */
    private @AllowNIL IExpr tableRecursive(boolean throwOnInvalidIterator) {
      if (fIndex >= fIterList.size()) {
        try {
          return fFunction.evaluate(fCurrentVariable, fCurrentIndex);
        } catch (final ReturnException e) {
          if (e.getForm() == S.Table || !e.isFor(S.Table)) {
            // Return(value, form) leaves the Table, the evaluation of the named construct takes
            // the value
            throw e;
          }
          // A `Return` in the body of a Table is not control flow for the function around it.
          // Letting the exception through made `f() := (Table(Return(1), {2}); 9)` answer 1
          // instead of 9 - the Return escaped two levels out.
          //
          // The returned value becomes the element. WMA instead leaves an unevaluated
          // `Return(1)` sitting in the list, which cannot be reproduced here: `Return` throws
          // whenever it is evaluated, and the result list is evaluated again on the way out.
          return e.getValue();
        }
      }
      final int position = fIndex;
      final IIterator<IExpr> iter = fIterList.get(position);
      try {
        // setUp() saves the value the iterator variable had before the iteration, so tearDown()
        // has to run even when the set up fails
        if (!(throwOnInvalidIterator ? iter.setUpThrow() : iter.setUp())) {
          return fDefaultValue;
        }
        final int index = fIndex++;
        try {
          if (fPrototypeList.head() == S.Plus || fPrototypeList.head() == S.Times) {
            if (iter.hasNext()) {
              return tableAccumulate(iter, index, fPrototypeList.head() == S.Times);
            }
            if (iter.isInvalidNumeric()) {
              return fDefaultValue;
            }
            return F.NIL;
          }
          return createGenericTable(iter, index, iter.allocHint(), null, null);
        } finally {
          // only decrement what was incremented above
          --fIndex;
        }
      } catch (final NoEvalException nee) {
        if (fInvalidIterator < 0) {
          fInvalidIterator = position;
        }
        throw nee;
      } finally {
        iter.tearDown();
      }
    }

    /**
     * The elements of <code>iter</code> as the sum or product of <code>Sum()</code> and
     * <code>Product()</code>: the numbers are folded into one number by a
     * {@link NumberAccumulator}, the other elements are collected in a <code>Plus</code> or
     * <code>Times</code> which isn't evaluated, so the total isn't evaluated again for every element.
     * All factors of a product are evaluated, also after an exact <code>0</code>: a pole after it
     * makes the product <code>Indeterminate</code>.
     *
     * @param iter the iterator to consume
     * @param index the position of <code>iter</code> in the iterator list
     * @param product <code>true</code> for a product, <code>false</code> for a sum
     */
    private IExpr tableAccumulate(final IIterator<IExpr> iter, final int index, boolean product) {
      final IASTAppendable expressions = fPrototypeList.copyHead(fPrototypeList.size() + 8);
      expressions.appendArgs(fPrototypeList);
      final NumberAccumulator accumulator = product //
          ? NumberAccumulator.product(expressions, false)
          : NumberAccumulator.sum(expressions, false);
      while (iter.hasNext()) {
        fCurrentIndex[index] = iter.next();
        fCurrentVariable[index] = iter.getVariable();
        IExpr temp = tableRecursive();
        if (temp == null || temp.isNIL()) {
          temp = fDefaultValue;
        }
        accumulator.add(temp);
      }
      return accumulator.result();
    }

    /**
     * @param iter the current Iterator index
     * @param index index
     * @return
     */
    private IExpr createGenericTable(final IIterator<IExpr> iter, final int index,
        final int allocationHint, IExpr arg1, IExpr arg2) {
      final long enclosingElements = fEnclosingElements;
      if (allocationHint > 1) {
        // the elements of this level in every row of the enclosing levels
        final long elements = enclosingElements > Long.MAX_VALUE / allocationHint ? Long.MAX_VALUE
            : enclosingElements * allocationHint;
        ASTElementLimitExceeded.checkMemory(elements);
        fEnclosingElements = elements;
      }
      try {
        return createGenericTableRows(iter, index, allocationHint, arg1, arg2);
      } finally {
        fEnclosingElements = enclosingElements;
      }
    }

    private IExpr createGenericTableRows(final IIterator<IExpr> iter, final int index,
        final int allocationHint, IExpr arg1, IExpr arg2) {
      final long capacity = fPrototypeList.argSize() + (allocationHint > 0 ? allocationHint : 8L);
      if (capacity > Integer.MAX_VALUE) {
        ASTElementLimitExceeded.throwIt(capacity);
      }
      final IASTAppendable result = fPrototypeList.copyHead((int) capacity);
      result.appendArgs(fPrototypeList);
      if (arg1 != null) {
        result.append(arg1);
      }
      if (arg2 != null) {
        result.append(arg2);
      }
      while (iter.hasNext()) {
        fCurrentIndex[index] = iter.next();
        fCurrentVariable[index] = iter.getVariable();
        IExpr temp = tableRecursive();
        if (temp == null || temp.isNIL()) {
          result.append(fDefaultValue);
        } else {
          result.append(temp);
        }
      }
      return result;
    }
  }

  /**
   *
   *
   * <pre>
   * Accumulate(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * accumulate the values of <code>list</code> returning a new list.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Accumulate({1, 2, 3})
   * {1,3,6}
   * </pre>
   */
  /**
   * A number, symbol or string: an atom without parts, unlike a sparse or numeric array, which
   * stands for a list.
   */
  private static boolean isPlainAtom(IExpr x) {
    return x.isNumber() || x.isSymbol() || x.isString();
  }

  private static final class Accumulate extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isSparseArray()) {
        // the running sums of a sparse array are dense
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      if (arg1.isASTOrAssociation()) {
        IAST list = (IAST) arg1;
        int size = list.size();
        IASTAppendable resultList = list.copyHead(list.argSize());
        // each running sum is evaluated before the next one is added: a nested unevaluated sum
        // of a long list exceeds the recursion limit
        return foldLeft(null, list, 1, size,
            (x, y) -> engine.evaluate(F.binaryAST2(S.Plus, x, y)), resultList);
      }
      if (isPlainAtom(arg1)) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Accumulate, "normal", ast, 1, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * Append(expr, item)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with <code>item</code> appended to its leaves.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Append({1, 2, 3}, 4)
   * {1,2,3,4}
   * </pre>
   *
   * <p>
   * <code>Append</code> works on expressions with heads other than <code>List</code>:
   *
   * <pre>
   * &gt;&gt; Append(f(a, b), c)
   * f(a,b,c)
   * </pre>
   *
   * <p>
   * Unlike <code>Join</code>, <code>Append</code> does not flatten lists in <code>item</code>: <br>
   *
   * <pre>
   * &gt;&gt; Append({a, b}, {c, d})
   * {a,b,{c,d}}
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.<br>
   *
   * <pre>
   * &gt;&gt; Append(a, b)
   * Append(a,b)
   * </pre>
   */
  private static final class Append extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(engine.evaluate(ast.arg1()));
      if (arg1.isDataset()) {
        // Append holds its arguments, so the dataset is only here once arg1 is evaluated - the
        // call still carries the unevaluated one, which is what onDatasetRows would look at
        return IASTDataset
            .restoreDataset(engine.evaluate(ast.setAtCopy(1, IASTDataset.normalizeDataset(arg1))));
      }
      if (arg1 instanceof ISparseArray) {
        // CPD-OFF Append and Prepend handle associations differently
        return appendSparse(S.Append, arg1, engine.evaluate(ast.arg2()), engine);
      }
      IAST arg1AST = Validate.checkASTOrAssociationType(ast, arg1, 1, engine);
      if (arg1AST.isNIL()) {
        return F.NIL;
      }
      IExpr arg2 = engine.evaluate(ast.arg2());
      if (arg1.isAssociation()) {
        if (arg2.isRuleAST() || arg2.isListOfRules() || arg2.isAssociation()) {
          IAssociation result = ((IAssociation) arg1).copy();
          // CPD-ON
          // an existing key moves to the end: Append(<|a->1,b->2|>, a->9) is <|b->2,a->9|>
          IAST rules = arg2.isRuleAST() ? F.list(arg2)
              : arg2.isAssociation() ? ((IAssociation) arg2).normal(false) : (IAST) arg2;
          for (int i = 1; i < rules.size(); i++) {
            result.removeRule(rules.get(i).first());
          }
          result.appendRules(rules);
          return result;
        } else {
          // The argument is not a rule or a list of rules.
          return Errors.printMessage(ast.topHead(), "invdt", F.CEmptyList, EvalEngine.get());
        }
      }
      final IASTAppendable result = arg1AST.appendClone(arg2);
      EvalEngine.markExtendedList(arg1AST, result, arg2);
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /**
   * <code>Append</code> or <code>Prepend</code> of an element to a sparse vector or of a row to a
   * sparse array: the result is a sparse array with the same background value.
   */
  private static IExpr appendSparse(IBuiltInSymbol head, IExpr sparseArray, IExpr value,
      EvalEngine engine) {
    if (sparseArray instanceof SparseArrayExpr) {
      final SparseArrayExpr result =
          ((SparseArrayExpr) sparseArray).append(value, head == S.Prepend);
      if (result != null) {
        return result;
      }
    }
    return SparseArrayExpr.evalNormal(F.binaryAST2(head, sparseArray, value), true, engine);
  }

  /**
   *
   *
   * <pre>
   * AppendTo(s, item)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * append <code>item</code> to value of <code>s</code> and sets <code>s</code> to the result.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; s = {}
   * &gt;&gt; AppendTo(s, 1)
   * {1}
   *
   * &gt;&gt; s
   * {1}
   * </pre>
   *
   * <p>
   * 'Append' works on expressions with heads other than 'List':<br>
   *
   * <pre>
   * &gt;&gt; y = f()
   * &gt;&gt; AppendTo(y, x)
   * f(x)
   *
   * &gt;&gt; y
   * f(x)
   * </pre>
   *
   * <p>
   * {} is not a variable with a value, so its value cannot be changed.
   *
   * <pre>
   * &gt;&gt; AppendTo({}, 1)
   * AppendTo({}, 1)
   * </pre>
   *
   * <p>
   * a is not a variable with a value, so its value cannot be changed.
   *
   * <pre>
   * &gt;&gt; AppendTo(a, b)
   * AppendTo(a, b)
   * </pre>
   */
  /**
   * <code>PrependTo[DownValues[f], rule]</code> and its relatives: a list of definitions which an
   * assignment can replace - the rules of a symbol, or its options - is changed by assigning the
   * changed list to it. Packages add a rule in front of all others that way.
   *
   * @return {@link F#NIL} if <code>target</code> is no such list
   */
  private static @AllowNIL IExpr assignDefinitionListTo(IExpr target, Function<IExpr, IExpr> update,
      EvalEngine engine) {
    if (!target.isAST1() || !target.first().isSymbol()) {
      return F.NIL;
    }
    IExpr head = target.head();
    if (head != S.DownValues && head != S.UpValues && head != S.OwnValues && head != S.SubValues
        && head != S.DefaultValues && head != S.FormatValues && head != S.Options) {
      return F.NIL;
    }
    IExpr value = engine.evaluate(target);
    if (!value.isList()) {
      return F.NIL;
    }
    IExpr changed = update.apply(((IAST) value).copy());
    if (changed.isNIL()) {
      return F.NIL;
    }
    engine.evaluate(F.Set(target, changed));
    return changed;
  }

  /**
   * Apply an in-place update to an indexed target such as {@code AppendTo(bucket["a"], 3)}.
   *
   * <p>
   * The target has to have a value already - from a specific down value, or from a general one like
   * {@code bucket[_] := {}}. {@code Set} then writes back the specific rule.
   *
   * @return {@link F#NIL} if {@code target} is not an indexed expression with a value
   */
  private static @AllowNIL IExpr assignIndexedTo(IExpr target, Function<IExpr, IExpr> update,
      EvalEngine engine) {
    if (!target.isAST() || !target.head().isSymbol() || target.isBuiltInFunction()) {
      return F.NIL;
    }
    IExpr oldValue = engine.evaluate(target);
    if (oldValue.equals(target)) {
      // nothing evaluated, so the target has no value to update
      return F.NIL;
    }
    IExpr newValue = update.apply(oldValue);
    if (newValue.isNIL()) {
      return F.NIL;
    }
    engine.evaluate(F.Set(target, newValue));
    return newValue;
  }

  /**
   * The update function of <code>AppendTo</code> and <code>PrependTo</code>: adds the value at the
   * end or at the start of the old value.
   */
  private static final class AppendPrependToFunction implements Function<IExpr, IExpr> {
    private final IExpr value;

    /** The <code>AppendTo(...)</code> or <code>PrependTo(...)</code> expression. */
    private final IAST ast;

    /** <code>true</code> for <code>PrependTo</code>. */
    private final boolean prepend;

    AppendPrependToFunction(final IExpr value, final IAST ast, boolean prepend) {
      this.value = value;
      this.ast = ast;
      this.prepend = prepend;
    }

    @Override
    public IExpr apply(final IExpr symbolValue) {
      final ISymbol head = prepend ? S.PrependTo : S.AppendTo;
      if (symbolValue.isAssociation()) {
        if (value.isRuleAST() || value.isListOfRules() || value.isAssociation()) {
          IAssociation result = ((IAssociation) symbolValue);
          EvalEngine.get().changeRules(result, (IAST) value, () -> {
            if (prepend) {
              result.prependRules((IAST) value);
            } else {
              result.appendRules((IAST) value);
            }
          });
          return result;
        } else {
          // The argument is not a rule or a list of rules.
          return Errors.printMessage(head, "invdt", F.CEmptyList, EvalEngine.get());
        }
      }
      if (symbolValue instanceof ISparseArray) {
        return appendSparse(prepend ? S.Prepend : S.Append, symbolValue, value, EvalEngine.get());
      }
      if (!symbolValue.isASTOrAssociation()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(head, "normal", ast, 1, EvalEngine.get());
      }
      final IAST list = (IAST) symbolValue;
      final IASTAppendable result =
          prepend ? list.appendAtClone(1, value) : list.appendClone(value);
      EvalEngine.markExtendedList(list, result, value);
      return result;
    }
  }

  /**
   * Evaluate <code>AppendTo(target, value)</code> or <code>PrependTo(target, value)</code>; the
   * value is evaluated once.
   */
  private static @AllowNIL IExpr appendPrependTo(final IAST ast, boolean prepend, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isASTSizeGE(S.Part, 3) && arg1.first().isSymbol()) {
      ISymbol sym = (ISymbol) arg1.first();
      return assignPartTo(sym, (IAST) arg1, prepend ? S.Prepend : S.Append, ast, engine);
    }
    IExpr arg2 = engine.evaluate(ast.arg2());
    Function<IExpr, IExpr> function = new AppendPrependToFunction(arg2, ast, prepend);
    IExpr indexed = assignIndexedTo(arg1, function, engine);
    if (indexed.isPresent()) {
      return indexed;
    }
    IExpr definitions = assignDefinitionListTo(arg1, function, engine);
    if (definitions.isPresent()) {
      return definitions;
    }

    if (arg1.isAST() && !arg1.isList() && arg1.head().isSymbol()
        && ((ISymbol) arg1.head()).hasProtectedAttribute()) {
      // a rule, or an expression with a protected head which evaluates to another value, is used
      // with its value, but it can't be assigned to
      IExpr value = engine.evaluate(arg1);
      if (arg1.isRuleAST() || !value.equals(arg1)) {
        IExpr result = engine.evaluate(F.binaryAST2(prepend ? S.Prepend : S.Append, value, arg2));
        // Tag `1` in `2` is Protected.
        Errors.printMessage(S.Set, "write", F.list(arg1.head(), arg1), engine);
        return result;
      }
    }
    if (!arg1.isSymbol()) {
      // `1` is not a variable with a value, so its value cannot be changed.
      return Errors.printMessage(ast.topHead(), "rvalue", F.list(arg1), engine);
    }
    IExpr sym = Validate.checkIsVariable(ast, 1, engine);
    if (sym.isSymbol()) {
      IExpr[] results = ((ISymbol) sym).reassignSymbolValue(function, ast.topHead(), engine);
      if (results != null) {
        return results[1];
      }
    }
    return F.NIL;
  }

  private static final class AppendTo extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return appendPrependTo(ast, false, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /**
   *
   *
   * <pre>
   * Array(f, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>n</code>-element list <code>{f(1), ..., f(n)}</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Array(f, n, a)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the n-element list <code>{f(a), ..., f(a + n)}</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Array(f, {n, m}, {a, b})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an <code>n</code>-by-<code>m</code> matrix created by applying <code>f</code> to
   * indices ranging from <code>(a, b)</code> to <code>(a + n, b + m)</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Array(f, dims, origins, h)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an expression with the specified dimensions and index origins, with head <code>h
   * </code> (instead of <code>List</code>).
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Array(f, 4)
   * {f(1),f(2),f(3),f(4)}
   *
   * &gt;&gt; Array(f, {2, 3})
   * {{f(1,1),f(1,2),f(1,3)},{f(2,1),f(2,2),f(2,3)}}
   *
   * &gt;&gt; Array(f, {2, 3}, {4, 6})
   * {{f(4,6),f(4,7),f(4,8)},{f(5,6),f(5,7),f(5,8)}}
   *
   * &gt;&gt; Array(f, 4)
   * {f(1), f(2), f(3), f(4)}
   *
   * &gt;&gt; Array(f, {2, 3})
   * {{f(1, 1), f(1, 2), f(1, 3)}, {f(2, 1), f(2, 2), f(2, 3)}}
   *
   * &gt;&gt; Array(f, {2, 3}, 3)
   * {{f(3, 3), f(3, 4), f(3, 5)}, {f(4, 3), f(4, 4), f(4, 5)}}
   *
   * &gt;&gt; Array(f, {2, 3}, {4, 6})
   * {{f(4,6),f(4,7),f(4,8)},{f(5,6),f(5,7),f(5,8)}}
   *
   * &gt;&gt; Array(f, {2, 3}, 1, Plus)
   * f(1,1)+f(1,2)+f(1,3)+f(2,1)+f(2,2)+f(2,3)
   * </pre>
   *
   * <p>
   * {2, 3} and {1, 2, 3} should have the same length.
   *
   * <pre>
   * &gt;&gt; Array(f, {2, 3}, {1, 2, 3})
   * Array(f, {2, 3}, {1, 2, 3})
   * </pre>
   *
   * <p>
   * Single or list of non-negative integers expected at position 2.
   *
   * <pre>
   * &gt;&gt; Array(f, a)
   * Array(f, a)
   * </pre>
   *
   * <p>
   * Single or list of non-negative integers expected at position 3.
   *
   * <pre>
   * &gt;&gt; Array(f, 2, b)
   * Array(f, 2, b)
   * </pre>
   */
  private static final class Array extends AbstractFunctionEvaluator {

    private static class ExprArrayIterator implements IIterator<IExpr> {
      private final IExpr fOrigin;
      private int fCounter;
      private final int fLength;

      public ExprArrayIterator(final IExpr origin, final int length) {
        fOrigin = origin;
        this.fCounter = 0;
        this.fLength = length;
      }

      @Override
      public boolean setUp() {
        return true;
      }

      @Override
      public void tearDown() {
        this.fCounter = 0;
      }

      @Override
      public boolean hasNext() {
        return fCounter < fLength;
      }

      @Override
      public IExpr next() {
        if (fCounter >= fLength) {
          throw new NoSuchElementException();
        }
        return F.Plus(fOrigin, F.ZZ(fCounter++));
      }

      @Override
      public void remove() {
        throw new UnsupportedOperationException();
      }

      @Override
      public int allocHint() {
        return fLength;
      }
    }

    /** The elements of a list as an iterator. */
    private static final class ListIterator implements IIterator<IExpr> {
      private final IAST fList;
      private int fCounter;

      ListIterator(IAST list) {
        fList = list;
      }

      @Override
      public boolean setUp() {
        return true;
      }

      @Override
      public void tearDown() {
        fCounter = 0;
      }

      @Override
      public boolean hasNext() {
        return fCounter < fList.argSize();
      }

      @Override
      public IExpr next() {
        if (!hasNext()) {
          throw new NoSuchElementException();
        }
        return fList.get(++fCounter);
      }

      @Override
      public void remove() {
        throw new UnsupportedOperationException();
      }

      @Override
      public int allocHint() {
        return fList.argSize();
      }
    }

    /** The <code>length</code> indices <code>origin, origin+1, ...</code>. */
    private static IIterator<IExpr> indexIterator(IExpr origin, int length) {
      final int intOrigin = origin.toIntDefault();
      return F.isPresent(intOrigin) ? new ArrayIterator(intOrigin, length)
          : new ExprArrayIterator(origin, length);
    }

    /**
     * The <code>n</code> equally spaced sample points of the interval <code>{from, to}</code>; the
     * middle of the interval for <code>n == 1</code>.
     */
    private static IIterator<IExpr> samplePoints(IAST interval, int n, EvalEngine engine) {
      final IExpr from = interval.arg1();
      final IExpr to = interval.arg2();
      if (n == 1) {
        return new ListIterator(
            F.list(engine.evaluate(F.Times(F.C1D2, F.Plus(from, to)))));
      }
      final IExpr step = n == 0 ? F.C0 : F.Divide(F.Subtract(to, from), F.ZZ(n - 1));
      return new ListIterator(
          F.mapRange(0, n, i -> engine.evaluate(F.Plus(from, F.Times(F.ZZ(i), step)))));
    }

    private static class MultipleArrayFunction implements IVariablesFunction {
      final EvalEngine fEngine;

      final IAST fHeadAST;

      public MultipleArrayFunction(final EvalEngine engine, final IAST headAST) {
        fEngine = engine;
        fHeadAST = headAST;
      }

      @Override
      public IExpr evaluate(final ISymbol[] variables, final IExpr[] index) {
        final IASTAppendable ast = fHeadAST.copyAppendable(index.length);
        return fEngine.evaluate(ast.appendArgs(0, index.length, i -> index[i]));
      }

    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IAST prototypeList;
        IExpr head = S.List;
        if (ast.size() == 5) {
          head = ast.arg4();
          prototypeList = F.ast(head);
        } else {
          prototypeList = F.CEmptyList;
        }
        final IExpr arg1 = ast.arg1();
        final IExpr arg2 = ast.arg2();
        final List<IIterator<IExpr>> iterList = new ArrayList<IIterator<IExpr>>();
        if (ast.size() >= 4) {
          final IExpr arg3 = ast.arg3();
          if (arg2.isInteger() && !arg3.isList()) {
            int length = arg2.toIntDefault();
            if (length < 0) {
              // Single or list of non-negative machine-sized integers expected at position `1` of
              // `2`.
              return Errors.printPositionMessage(ast.topHead(), "ilsmn", ast, 2, engine);
            }
            iterList.add(indexIterator(arg3, length));
          } else if (arg2.isList() && !arg3.isList()) {
            final IAST dimIter = (IAST) arg2; // dimensions
            for (int i = 1; i < dimIter.size(); i++) {
              int indx2 = Validate.checkIntType(dimIter, i);
              iterList.add(indexIterator(arg3, indx2));
            }
          } else if (arg2.isInteger() && arg3.isList2()) {
            int n = arg2.toIntDefault();
            if (n < 0) {
              // Single or list of non-negative machine-sized integers expected at position `1` of
              // `2`.
              return Errors.printPositionMessage(ast.topHead(), "ilsmn", ast, 2, engine);
            }
            if (n == 0) {
              // no sample points in the interval: the empty head
              return engine.evaluate(F.ast(head));
            }
            final IAST interval = (IAST) arg3;
            final IExpr from = interval.arg1();
            final IExpr to = interval.arg2();
            if (n == 1) {
              // the one sample point is the middle of the interval
              return engine.evaluate(F.unaryAST1(head, F.unaryAST1(arg1,
                  F.Times(F.C1D2, F.Plus(from, to)))));
            }
            final IExpr subdivideResult = engine.evaluate(F.Subdivide(from, to, F.ZZ(n - 1)));
            if (subdivideResult.isList()) {
              IAST list = (IAST) subdivideResult;
              if (head != S.List) {
                list = list.setAtCopy(0, head);
              }
              return list.mapThread(F.unaryAST1(arg1, F.Slot1), 1);
            }
            return F.NIL;
          } else if (arg2.isList() && arg3.isList()) {
            final IAST dimIter = (IAST) arg2; // dimensions
            final IAST originIter = (IAST) arg3; // origins
            if (dimIter.size() != originIter.size()) {
              // `1` and `2` should have the same length.
              return Errors.printMessage(ast.topHead(), "plen", F.list(dimIter, originIter),
                  engine);
            }
            for (int i = 1; i < dimIter.size(); i++) {
              int indx2 = Validate.checkIntType(dimIter, i);
              if (originIter.get(i).isList2()) {
                // the sample points of an interval
                iterList.add(samplePoints((IAST) originIter.get(i), indx2, engine));
                continue;
              }
              if (originIter.get(i).isList()) {
                // neither an index origin nor an interval
                return F.NIL;
              }
              iterList.add(indexIterator(originIter.get(i), indx2));
            }
          }
        } else if (ast.size() >= 3 && arg2.isInteger()) {
          int indx1 = Validate.checkIntType(ast, 2);
          iterList.add(new ArrayIterator(indx1));
        } else if (ast.size() >= 3 && arg2.isList()) {
          final IAST dimIter = (IAST) arg2;
          for (int i = 1; i < dimIter.size(); i++) {
            int indx1 = Validate.checkIntType(dimIter, i);
            iterList.add(new ArrayIterator(indx1));
          }
        } else {
          // Single or list of non-negative machine-sized integers expected at position `1` of
          // `2`.
          return Errors.printPositionMessage(ast.topHead(), "ilsmn", ast, 2, engine);
        }

        if (iterList.isEmpty() && arg2.isList() && arg2.argSize() == 0) {
          // no dimensions: the function without arguments
          return engine.evaluate(F.headAST0(arg1));
        }
        if (iterList.size() > 0) {
          if (head != S.Plus && head != S.Times) {
            // a sum or a product is accumulated, every other array is built in full
            final long[] lengths = new long[iterList.size()];
            for (int i = 0; i < lengths.length; i++) {
              // the hint of the array iterators is their length
              lengths[i] = iterList.get(i).allocHint();
            }
            ASTElementLimitExceeded.checkAllocation(lengths);
          }
          final IAST list = F.ast(arg1);
          // the empty sum or product stands for a dimension of length 0
          final IExpr empty = head == S.Plus ? F.C0 : head == S.Times ? F.C1 : F.NIL;
          final TableGenerator generator = new TableGenerator(iterList, prototypeList,
              new MultipleArrayFunction(engine, list), empty);
          IExpr result = generator.tableRecursive();
          return result.isNIL() ? empty : result;
        }

      } catch (final ClassCastException | ArithmeticException e) {
        // ClassCastException: the iterators are generated only from IASTs
        // ArithmeticException: the toInt() function throws ArithmeticExceptions
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  /**
   *
   *
   * <pre>
   * ArrayPad(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds <code>n</code> times <code>0</code> on the left and right of the <code>list</code>. A
   * negative <code>n</code> removes <code>n</code> elements from the left and right instead.
   *
   * </blockquote>
   *
   * <pre>
   * ArrayPad(list, {m,n})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds <code>m</code> times <code>0</code> on the left and <code>n</code> times <code>0</code> on
   * the right.
   *
   * </blockquote>
   *
   * <pre>
   * ArrayPad(list, {m, n}, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds <code>m</code> times <code>x</code> on the left and <code>n</code> times <code>x</code> on
   * the right.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ArrayPad({a, b, c}, 1, x)
   * {x,a,b,c,x}
   *
   * &gt;&gt; ArrayPad({1, 2, 3, 4, 5}, -1)
   * {2,3,4}
   * </pre>
   */
  private static final class ArrayPad extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 3 && ast.arg3().isString("Extrapolated")) {
        return extrapolated(ast, engine);
      }
      if (ast.argSize() > 3) {
        return F.NIL;
      }
      if (ast.arg1().isAST() && !ast.arg1().isList() && !ast.arg1().isSparseArray()) {
        // First argument `1` to `2` should be an array.
        Errors.printMessage(S.ArrayPad, "arr", F.list(ast.arg1(), S.ArrayPad), engine);
        return ast.arg1();
      }
      if (ast.arg1() instanceof SparseArrayExpr) {
        return padSparse(ast, (SparseArrayExpr) ast.arg1(), engine);
      }
      if (ast.arg1().isAST()) {
        IAST arg1 = (IAST) ast.arg1();
        IExpr general = padLevels(ast, arg1, engine);
        if (general.isPresent()) {
          return general;
        }
        int m = Config.INVALID_INT;
        int n = Config.INVALID_INT;
        final int[] margin = padMargin(ast.arg2());
        if (margin != null) {
          m = margin[0];
          n = margin[1];
        }
        // a positive amount pads that side, a negative amount trims that many elements from it,
        // and 0 leaves the side unchanged
        if (m != Config.INVALID_INT && n != Config.INVALID_INT) {
          IExpr atom = ast.size() > 3 ? ast.arg3() : F.C0;
          int[] dim = arg1.isMatrix();
          if (dim != null) {
            return arrayPadMatrixAtom(arg1, dim, m, n, atom);
          }
          return arrayPadAtom(arg1, m, n, atom);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    /** A sparse array padded with a single element is computed from the stored elements. */
    private static @AllowNIL IExpr padSparse(IAST ast, SparseArrayExpr array, EvalEngine engine) {
      final IExpr padding = ast.argSize() > 2 ? ast.arg3() : F.C0;
      if (!padding.isString() && !padding.isList() && !padding.isSparseArray()) {
        final int[] oldDimension = array.getDimension();
        final boolean perLevel = ast.arg2().isList() && ast.arg2().argSize() > 0
            && ((IAST) ast.arg2()).forAll(x -> x.isList());
        final int[][] margins = padMargins(ast.arg2(), perLevel, oldDimension.length);
        if (margins == null) {
          return F.NIL;
        }
        final int[] before = new int[oldDimension.length];
        final int[] dimension = oldDimension.clone();
        for (int i = 0; i < margins.length; i++) {
          final long size = (long) dimension[i] + margins[i][0] + margins[i][1];
          if (size > Integer.MAX_VALUE) {
            ASTElementLimitExceeded.throwIt(size);
          }
          before[i] = margins[i][0];
          dimension[i] = (int) Math.max(size, 0L);
        }
        return array.pad(before, dimension, padding);
      }
      return SparseArrayExpr.evalNormal(ast, true, engine);
    }

    /**
     * <code>ArrayPad(list, {m, n}, "Extrapolated", InterpolationOrder -> k)</code> - continue a
     * vector on each side by the polynomial of degree <code>k</code> (default 1) through the
     * <code>k + 1</code> elements at that end. <code>k = Infinity</code> uses all elements.
     */
    private static @AllowNIL IExpr extrapolated(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isList() || arg1.argSize() == 0 || ((IAST) arg1).exists(x -> x.isList())) {
        return F.NIL;
      }
      IAST list = (IAST) arg1;
      int[] margin = padMargin(ast.arg2());
      if (margin == null || margin[0] < 0 || margin[1] < 0) {
        return F.NIL;
      }
      int length = list.argSize();
      int order = 1;
      if (ast.argSize() == 4) {
        IExpr option = ast.arg4();
        if (!option.isRuleAST() || option.first() != S.InterpolationOrder) {
          return F.NIL;
        }
        IExpr value = option.second();
        if (value.isInfinity()) {
          order = length - 1;
        } else {
          order = value.toIntDefault();
          if (order < 0) {
            return F.NIL;
          }
        }
      }
      order = Math.min(order, length - 1);
      long size = (long) length + margin[0] + margin[1];
      if (size > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(size);
      }
      IASTAppendable result = F.ListAlloc((int) size);
      IAST reversed = list.reverse(F.ListAlloc(length));
      for (int j = margin[0]; j >= 1; j--) {
        engine.checkTimeLimit();
        result.append(engine.evaluate(lagrange(reversed, order, length - 1 + j)));
      }
      result.appendArgs(list);
      for (int j = 1; j <= margin[1]; j++) {
        engine.checkTimeLimit();
        result.append(engine.evaluate(lagrange(list, order, length - 1 + j)));
      }
      return result;
    }

    /**
     * The value at the position <code>t</code> of the polynomial through the last
     * <code>order + 1</code> elements of <code>list</code>, which stand at the positions
     * <code>0, 1, ..., order</code>, counted from the first of them.
     */
    private static IExpr lagrange(IAST list, int order, int t) {
      int offset = list.argSize() - order;
      // the position t counts from the first element of the list
      t = t - (list.argSize() - 1 - order);
      IASTAppendable sum = F.PlusAlloc(order + 1);
      for (int i = 0; i <= order; i++) {
        java.math.BigInteger numerator = java.math.BigInteger.ONE;
        java.math.BigInteger denominator = java.math.BigInteger.ONE;
        for (int k = 0; k <= order; k++) {
          if (k != i) {
            numerator = numerator.multiply(java.math.BigInteger.valueOf(t - k));
            denominator = denominator.multiply(java.math.BigInteger.valueOf(i - k));
          }
        }
        sum.append(F.Times(F.QQ(F.ZZ(numerator), F.ZZ(denominator)), list.get(offset + i)));
      }
      return sum;
    }

    /**
     * The forms of an array of any rank: the named schemes <code>"Fixed"</code>,
     * <code>"Periodic"</code> (or <code>"Cyclic"</code>), <code>"Reflected"</code> and
     * <code>"Reversed"</code>, the margins <code>{{m1, n1}, {m2, n2}, ...}</code> per level and an
     * array of a rank greater than 2.
     *
     * @return {@link F#NIL} if the call is none of these or the margins are invalid
     */
    private static @AllowNIL IExpr padLevels(IAST ast, IAST array, EvalEngine engine) {
      IExpr padding = ast.argSize() > 2 ? ast.arg3() : F.C0;
      boolean named = padding.isString("Fixed") || padding.isString("Periodic")
          || padding.isString("Cyclic") || padding.isString("Reflected")
          || padding.isString("Reversed");
      boolean perLevel = ast.arg2().isList() && ast.arg2().argSize() > 0
          && ((IAST) ast.arg2()).forAll(x -> x.isList());
      int[] dimensions = array.isList() ? S.Dimensions.of(engine, array).toIntVector() : null;
      if (dimensions == null || dimensions.length == 0
          || !(named || perLevel || dimensions.length > 2)) {
        return F.NIL;
      }
      int[][] margins = padMargins(ast.arg2(), perLevel, dimensions.length);
      if (margins == null) {
        return F.NIL;
      }
      long total = 1L;
      int[] newDimensions = dimensions.clone();
      for (int i = 0; i < margins.length; i++) {
        long size = (long) dimensions[i] + margins[i][0] + margins[i][1];
        if (size < 0L || (named && dimensions[i] == 0)) {
          return F.NIL;
        }
        if (Config.MAX_AST_SIZE < size) {
          ASTElementLimitExceeded.throwIt(size);
        }
        newDimensions[i] = (int) size;
      }
      for (int size : newDimensions) {
        total *= size;
        if (Config.MAX_AST_SIZE < total) {
          ASTElementLimitExceeded.throwIt(total);
        }
      }
      return padLevel(array, margins, newDimensions, 0, named ? padding.toString() : null, padding,
          engine);
    }

    /**
     * The margins <code>{before, after}</code> of the levels of the array, or <code>null</code>
     * for an invalid specification.
     */
    private static int[][] padMargins(IExpr spec, boolean perLevel, int rank) {
      if (perLevel) {
        if (spec.argSize() > rank) {
          return null;
        }
        int[][] margins = new int[spec.argSize()][];
        for (int i = 0; i < margins.length; i++) {
          margins[i] = padMargin(((IAST) spec).get(i + 1));
          if (margins[i] == null) {
            return null;
          }
        }
        return margins;
      }
      int[] margin = padMargin(spec);
      if (margin == null) {
        return null;
      }
      int[][] margins = new int[rank][];
      Arrays.fill(margins, margin);
      return margins;
    }

    /** <code>n</code>, <code>{n}</code> or <code>{m, n}</code> as <code>{m, n}</code>. */
    private static int[] padMargin(IExpr spec) {
      IExpr before = spec.isList() && spec.argSize() >= 1 ? spec.first() : spec;
      IExpr after = spec.isList2() ? spec.second() : before;
      if (spec.isList() && spec.argSize() > 2) {
        return null;
      }
      int m = before.toIntDefault();
      int n = after.toIntDefault();
      return F.isNotPresent(m) || F.isNotPresent(n) ? null : new int[] {m, n};
    }

    /**
     * Pad the levels <code>level, level + 1, ...</code> of <code>array</code>: a new position is
     * filled by the element which the scheme maps it to, or by the padding array.
     *
     * @param scheme the named scheme, or <code>null</code> to pad with <code>padding</code>
     */
    private static @AllowNIL IExpr padLevel(IExpr array, int[][] margins, int[] newDimensions, int level,
        String scheme, IExpr padding, EvalEngine engine) {
      if (level == margins.length) {
        return array;
      }
      engine.checkTimeLimit();
      IAST elements = (IAST) array;
      int size = elements.argSize();
      IExpr[] padded = new IExpr[size];
      IExpr fill = F.NIL;
      IASTAppendable result = F.ListAlloc(newDimensions[level]);
      for (int position = 0; position < newDimensions[level]; position++) {
        int index = padIndex(position - margins[level][0], size, scheme);
        if (index >= 0) {
          if (padded[index] == null) {
            padded[index] = padLevel(elements.get(index + 1), margins, newDimensions, level + 1,
                scheme, padding, engine);
          }
          result.append(padded[index]);
        } else {
          if (fill.isNIL()) {
            fill = padding;
            for (int i = newDimensions.length - 1; i > level; i--) {
              fill = F.constantArray(fill, newDimensions[i]);
            }
          }
          result.append(fill);
        }
      }
      return result;
    }

    /**
     * The position in <code>0..size-1</code> which a scheme gives the padded position
     * <code>i</code>, or <code>-1</code> for a position outside of the array without a scheme.
     */
    private static int padIndex(int i, int size, String scheme) {
      if (scheme == null) {
        return i >= 0 && i < size ? i : -1;
      }
      switch (scheme) {
        case "Fixed":
          return Math.max(0, Math.min(size - 1, i));
        case "Reversed":
          int reversed = Math.floorMod(i, 2 * size);
          return reversed < size ? reversed : 2 * size - 1 - reversed;
        case "Reflected":
          if (size == 1) {
            return 0;
          }
          int period = 2 * (size - 1);
          int reflected = Math.floorMod(i, period);
          return reflected < size ? reflected : period - reflected;
        default:
          return Math.floorMod(i, size);
      }
    }

    private static @AllowNIL IExpr arrayPadMatrixAtom(IAST matrix, int[] dim, int m, int n, IExpr atom) {
      final int mPad = Math.max(0, m);
      final int nPad = Math.max(0, n);
      final int mTrim = Math.max(0, -m);
      final int nTrim = Math.max(0, -n);
      // trimming must not remove more rows/columns than the matrix contains
      if (mTrim + nTrim > dim[0] || mTrim + nTrim > dim[1]) {
        return F.NIL;
      }

      final long columnDim = (long) dim[1] + m + n;
      if (Config.MAX_AST_SIZE < columnDim) {
        ASTElementLimitExceeded.throwIt(columnDim);
      }
      final long rowDim = (long) dim[0] + m + n;
      if (Config.MAX_AST_SIZE < rowDim) {
        ASTElementLimitExceeded.throwIt(rowDim);
      }

      IASTAppendable result = matrix.copyHead((int) rowDim);
      // prepend mPad padding rows
      result.appendArgs(0, mPad, i -> atom.constantArray(S.List, 0, (int) columnDim));

      // pad/trim the columns of each retained row
      result.appendArgs(1 + mTrim, (dim[0] + 1) - nTrim,
          i -> arrayPadAtom(matrix.getAST(i), m, n, atom));

      // append nPad padding rows
      result.appendArgs(0, nPad, i -> atom.constantArray(S.List, 0, (int) columnDim));
      return result;
    }

    private static @AllowNIL IExpr arrayPadAtom(IAST ast, int m, int n, IExpr atom) {
      final int argSize = ast.argSize();
      final int mPad = Math.max(0, m);
      final int nPad = Math.max(0, n);
      final int mTrim = Math.max(0, -m);
      final int nTrim = Math.max(0, -n);
      final int keepStart = 1 + mTrim; // inclusive
      final int keepEndExclusive = (argSize + 1) - nTrim; // exclusive
      if (keepStart > keepEndExclusive) {
        // trimming removes more elements than the list contains
        return F.NIL;
      }
      final long keptSize = keepEndExclusive - keepStart;
      long intialCapacity = (long) mPad + (long) nPad + keptSize;
      if (Config.MAX_AST_SIZE < intialCapacity) {
        ASTElementLimitExceeded.throwIt(intialCapacity);
      }
      IASTAppendable result = ast.copyHead((int) intialCapacity);
      result.appendArgs(0, mPad, i -> atom);
      if (mTrim == 0 && nTrim == 0) {
        result.appendArgs(ast);
      } else {
        result.appendArgs(0, (int) keptSize, i -> ast.get(keepStart + i));
      }
      result.appendArgs(0, nPad, i -> atom);
      return result;
    }
  }

  /**
   *
   *
   * <pre>
   * Cases(list, pattern)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the elements of <code>list</code> that match <code>pattern</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Cases(list, pattern, ls)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the elements matching at levelspec <code>ls</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Cases({a, 1, 2.5, \"string\"}, _Integer|_Real)
   * {1,2.5}
   *
   * &gt;&gt; Cases(_Complex)[{1, 2I, 3, 4-I, 5}]
   * {I*2,4-I}
   *
   * &gt;&gt; Cases(1, 2)
   * {}
   *
   * &gt;&gt; Cases(f(1, 2), 2)
   * {2}
   *
   * &gt;&gt; Cases(f(f(1, 2), f(2)), 2)
   * {}
   *
   * &gt;&gt; Cases(f(f(1, 2), f(2)), 2, 2)
   * {2,2}
   *
   * &gt;&gt; Cases(f(f(1, 2), f(2), 2), 2, Infinity)
   * {2,2,2}
   *
   * &gt;&gt; Cases({1, f(2), f(3, 3, 3), 4, f(5, 5)}, f(x__) :&gt; Plus(x))
   * {2,9,10}
   *
   * &gt;&gt; Cases({1, f(2), f(3, 3, 3), 4, f(5, 5)}, f(x__) -&gt; Plus(x))
   * {2, 3, 3, 3, 5, 5}
   * </pre>
   */
  private static final class Cases extends AbstractCoreFunctionOptionEvaluator {

    @Override
    public int emptyOptionListPosition() {
      // no level specification is an empty list
      return 3;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      // Cases holds its arguments: a list of options in a variable is only seen evaluated
      return super.evaluate(AbstractFunctionEvaluator.spliceOptionList(ast, 3, engine), engine);
    }

    private static class CasesPatternMatcherFunctor implements Function<IExpr, IExpr> {
      protected final IPatternMatcher matcher;
      protected IASTAppendable resultCollection;
      final int maximumResults;
      private int resultsCounter;

      /**
       * @param matcher the pattern-matcher
       * @param resultCollection
       * @param maximumResults maximum number of results. -1 for for no limitation
       */
      public CasesPatternMatcherFunctor(final IPatternMatcher matcher,
          IASTAppendable resultCollection, int maximumResults) {
        this.matcher = matcher;
        this.resultCollection = resultCollection;
        this.maximumResults = maximumResults;
        this.resultsCounter = 0;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) throws AbortException {
        if (matcher.test(arg)) {
          resultCollection.append(arg);
          if (maximumResults >= 0) {
            resultsCounter++;
            if (resultsCounter >= maximumResults) {
              throw StopVisit.STOP;
            }
          }
        }
        return F.NIL;
      }
    }

    private static class CasesRulesFunctor implements Function<IExpr, IExpr> {
      protected final Function<IExpr, IExpr> function;
      protected IASTAppendable resultCollection;
      final int maximumResults;
      private int resultsCounter;

      /**
       * @param function the funtion which should determine the results
       * @param resultCollection
       * @param maximumResults maximum number of results. -1 for for no limitation
       */
      public CasesRulesFunctor(final Function<IExpr, IExpr> function,
          IASTAppendable resultCollection, int maximumResults) {
        this.function = function;
        this.resultCollection = resultCollection;
        this.maximumResults = maximumResults;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) throws AbortException {
        IExpr temp = function.apply(arg);
        if (temp.isPresent()) {
          resultCollection.append(temp);
          if (maximumResults >= 0) {
            resultsCounter++;
            if (resultsCounter >= maximumResults) {
              throw StopVisit.STOP;
            }
          }
        }
        return F.NIL;
      }
    }


    @Override
    protected @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {

      try {
        boolean includeHeads = options[0].isTrue();
        if (argSize >= 2 && argSize <= 4) {
          // final OptionArgs options = OptionArgs.createOptionArgs(ast, engine);
          // if (options != null) {
          // IExpr option = options.getOption(S.Heads);
          // if (option.isTrue()) {
          // includeHeads = true;
          // }
          // ast = ast.most();
          // }
          final IExpr arg1 = engine.evaluate(ast.arg1());
          if (arg1.isDataset()) {
            // Cases holds its arguments, so the dataset is only here once arg1 is evaluated - the
            // call itself still carries the unevaluated first argument, and onDatasetRows looks at
            // that. Ask the rows, and give a Dataset back - see IASTDataset#onDatasetRows
            return IASTDataset.restoreDataset(
                engine.evaluate(ast.setAtCopy(1, IASTDataset.normalizeDataset(arg1))));
          }
          if (arg1.isASTOrAssociation() || argSize >= 3) {
            // an atom is the expression at level 0: Cases(7, _Integer, {0}) is {7}
            // the pattern may be computed, as in Alternatives @@ (HoldPattern[#[___]] & /@ heads);
            // a condition must not be evaluated outside of the pattern matcher
            IExpr pattern = ast.arg2();
            if (pattern.isFree(S.Condition, true)) {
              pattern = engine.evaluate(pattern);
            }
            final IExpr arg2 = engine.evalPattern(pattern);
            if (argSize >= 3) {
              final IExpr arg3 = engine.evaluate(ast.arg3());
              int maximumResults = -1;
              if (argSize == 4) {
                final IExpr arg4 = engine.evaluate(ast.arg4());
                if (arg4.isEmptyList() || arg4.isListOfRules(true) || arg4.isRuleAST()) {
                  // an expression like FilterRules[...] which gives the options
                  IExpr rules = arg4.isList() ? F.Flatten(arg4) : F.list(arg4);
                  for (IExpr rule : (IAST) engine.evaluate(rules)) {
                    if (rule.isRuleAST() && rule.first() == S.Heads) {
                      includeHeads = rule.second().isTrue();
                      break;
                    }
                  }
                } else {
                  maximumResults = Validate.checkIntType(ast.setAtCopy(4, arg4), 4);
                  if (maximumResults == 0) {
                    // the functors count after the first result
                    return F.CEmptyList;
                  }
                }
              }
              IASTAppendable result = F.ListAlloc(8);
              if (arg2.isRuleAST()) {
                try {
                  Function<IExpr, IExpr> function = Functors.rules(arg2, engine);
                  CasesRulesFunctor crf = new CasesRulesFunctor(function, result, maximumResults);
                  VisitorLevelSpecification level =
                      new VisitorLevelSpecification(crf, arg3, includeHeads, engine);
                  arg1.accept(level);
                } catch (StopVisit stop) {
                  // reached maximum number of results
                }
                return result;
              }

              try {
                final IPatternMatcher matcher = engine.evalPatternMatcher(arg2);
                CasesPatternMatcherFunctor cpmf =
                    new CasesPatternMatcherFunctor(matcher, result, maximumResults);
                VisitorLevelSpecification level =
                    new VisitorLevelSpecification(cpmf, arg3, includeHeads, engine);
                arg1.accept(level);
              } catch (StopVisit stop) {
                // reached maximum number of results
              }
              return result;
            } else {
              return cases((IAST) arg1, arg2, includeHeads, engine);
            }
          }
          return F.CEmptyList;
        }
      } catch (final ValidateException ve) {
        // see level specification and int number validation
        return Errors.printMessage(S.Cases, ve, engine);
      } catch (final FlowControlException fce) {
        // Break(), Continue() or Throw() in a condition of the pattern
        throw fce;
      } catch (final RuntimeException rex) {
        return Errors.printMessage(S.Cases, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4_1;
    }

    public static IAST cases(final IAST ast, final IExpr pattern, boolean heads,
        EvalEngine engine) {
      if (pattern.isRuleAST()) {
        Function<IExpr, IExpr> function = Functors.rules(pattern, engine);
        IAST[] results = ast.filterNIL(function);
        return results[0];
      }
      final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
      IASTAppendable resultAST = F.ListAlloc(ast.size());
      ast.forEach(heads ? 0 : 1, ast.size(), appendIfMatched(matcher, resultAST));
      return resultAST;
    }

    /**
     * Create a <code>Consumer</code> which, if <code>matcher</code> returns <code>true</code>,
     * appends the argument to the <code>resultAST
     * </code>
     *
     * @param matcher
     * @param resultAST
     * @return
     */
    private static Consumer<? super IExpr> appendIfMatched(final IPatternMatcher matcher,
        IASTAppendable resultAST) {
      return x -> {
        if (matcher.test(x)) {
          resultAST.append(x);
        }
      };
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, S.Heads, S.False);
    }

  }

  /**
   *
   *
   * <pre>
   * Catenate({l1, l2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * concatenates the lists <code>l1, l2, ...</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Catenate({{1, 2, 3}, {4, 5}})
   * {1, 2, 3, 4, 5}
   * </pre>
   */
  private static final class Catenate extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset is a collection of rows - see IASTDataset#normalizeDataset
      IExpr arg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        int[] calculatedAllocSize = {1};
        if (list.forAll(isListOrAssociation(calculatedAllocSize))) {
          IASTAppendable resultList = F.ast(S.List, calculatedAllocSize[0]);
          list.forEach(x -> resultList.appendArgs((IAST) x));
          return resultList;
        }
      }
      return F.NIL;
    }

    /**
     * Gives a <code>Predicate</code> which tests if the arguments are all a <code>List</code> or an
     * <code>Association</code>.
     *
     * @param calculatedAllocSize the size needed to allocate for a reuslt list
     * @return
     */
    private static Predicate<? super IExpr> isListOrAssociation(int[] calculatedAllocSize) {
      return x -> {
        if (x.isList() || x.isAssociation()) {
          calculatedAllocSize[0] += x.argSize();
          return true;
        }
        return false;
      };
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Commonest(dataValueList)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the mode of a list of data values is the value that appears most often.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Commonest(dataValueList, n)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the <code>n</code> values that appears most often.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Mode_(statistics)">Wikipedia - Mode (statistics)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Commonest({1, 3, 6, 6, 6, 6, 7, 7, 12, 12, 17})
   * {6}
   * </code>
   * </pre>
   *
   * <p>
   * Given the list of data <code>{1, 1, 2, 4, 4}</code> the mode is not unique – the dataset may be
   * said to be <strong>bimodal</strong>, while a set with more than two modes may be described as
   * <strong>multimodal</strong>.
   *
   * <pre>
   * <code>&gt;&gt; Commonest({1, 1, 2, 4, 4})
   * {1,4}
   * </code>
   * </pre>
   */
  private static final class Commonest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isSparseArray()) {
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isRealVector() && ast.isAST1()) {
        double[] values = arg1.toDoubleVector();
        if (values == null) {
          return F.NIL;
        }
        // The mode of a set of data is implemented as Commonest(data).
        return new ASTRealVector(StatUtils.mode(values), false);
      }
      if (!ast.arg1().isListOrAssociation()) {
        // List expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
      }
      IAST list = (IAST) ast.arg1();
      int n = -1;
      // UpTo(n) asks for at most n elements: fewer distinct elements are no reason to warn
      boolean upTo = false;
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isAST(S.UpTo, 2)) {
          upTo = true;
          arg2 = arg2.first();
        }
        n = Validate.checkIntType(S.Commonest, arg2, 0, engine);
        if (F.isNotPresent(n)) {
          return F.NIL;
        }
      }

      IASTAppendable tallyResult = tally(list);
      EvalAttributes.sort(//
          tallyResult, //
          (o1, o2) -> o2.second().compareTo(o1.second()));

      int size = tallyResult.size();
      if (size > 1) {
        if (n == -1) {
          IInteger max = (IInteger) ((IAST) tallyResult.arg1()).arg2();
          IASTAppendable result = F.ListAlloc(size);
          result.append(((IAST) tallyResult.arg1()).arg1());
          tallyResult.exists(x -> {
            if (max.equals(x.second())) {
              result.append(x.first());
              return false;
            }
            return true;
          }, 2);
          return result;
        } else {
          int counter = 0;
          IASTAppendable result = F.ListAlloc(size);
          for (int i = 1; i < size; i++) {
            if (counter < n) {
              result.append(((IAST) tallyResult.get(i)).arg1());
              counter++;
            } else {
              break;
            }
          }
          if (counter < n && !upTo) {
            // print warning (not an error)
            // The requested number of elements `1` is greater than the number of distinct
            // elements `2` only `2` elements will be returned.
            Errors.printMessage(ast.topHead(), "dstlms", F.List(F.ZZ(n), F.ZZ(counter)), engine);
          }
          return result;
        }
      }
      return F.CEmptyList;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * Complement(set1, set2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the complement set from <code>set1</code> and <code>set2</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Complement_(set_theory)">Wikipedia - Complement (set
   * theory)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Complement({1,2,3},{2,3,4})
   * {1}
   *
   * &gt;&gt; Complement({2,3,4},{1,2,3})
   * {4}
   * </pre>
   */
  private static final class Complement extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize == 1) {
        if (ast.arg1().isAST() && !ast.arg1().isAssociation()) {
          // nothing is removed: the sorted elements without duplicates, with the same head
          final IAST arg1 = (IAST) ast.arg1();
          final BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(option[0], engine);
          return complement(arg1.head(), arg1, F.headAST0(arg1.head()),
              new Comparators.SameTestComparator(test), option[0] == S.Automatic);
        }
        return F.NIL;
      }
      if (ast.arg1().isASTOrAssociation() && ast.arg2().isASTOrAssociation()) {
        final BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(option[0], engine);
        SameTestComparator sameTest = new Comparators.SameTestComparator(test);
        IExpr head1 = ast.arg1().head();
        if (!ast.arg2().head().equals(head1)) {
          // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
          return Errors.printMessage(S.Complement, "heads2",
              F.List(ast.arg2().head(), head1, F.C2, F.C1), engine);
        }
        if (ast.exists(x -> !x.isASTOrAssociation(), 3)) {
          return F.NIL;
        }
        if (ast.arg1().isAssociation()) {
          return complementOfAssociations(ast, argSize, option[0] == S.Automatic);
        }
        final IAST arg1 = (IAST) ast.arg1();
        final IAST arg2 = (IAST) ast.arg2();
        IAST result = complement(head1, arg1, arg2, sameTest,
            option[0] == S.Automatic);
        if (result.isPresent()) {
          for (int i = 3; i < argSize + 1; i++) {
            IExpr expr = ast.get(i);
            if (!expr.head().equals(head1)) {
              // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
              return Errors.printMessage(S.Complement, "heads2",
                  F.List(expr.head(), head1, F.ZZ(i), F.C1), engine);
            }
            if (expr.isASTOrAssociation()) {
              result = complement(head1, result, (IAST) expr, sameTest,
                  option[0] == S.Automatic);
            }
          }
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    /**
     * The entries of the first association which are in none of the other ones, a key with its
     * value.
     *
     * @return {@link F#NIL} with a test, or if an argument is no association
     */
    private static @AllowNIL IExpr complementOfAssociations(IAST ast, int argSize,
        boolean automatic) {
      final IASTAppendable others = F.ListAlloc();
      for (int i = 2; i <= argSize; i++) {
        if (!automatic || !ast.get(i).isAssociation()) {
          return F.NIL;
        }
        others.appendArgs(((IAssociation) ast.get(i)).normal(false));
      }
      final IAST kept = ((IAssociation) ast.arg1()).normal(false);
      final Set<IExpr> removed = new HashSet<>();
      others.forEach(x -> removed.add(x));
      return F.assoc(kept.select(rule -> !removed.contains(rule)));
    }

    private static IAST complement(IExpr head, final IAST arg1, IAST arg2,
        SameTestComparator sameTest, boolean automatic) {
      if (!automatic) {
        final IAST sorted = EvalAttributes.copySort(arg1);
        return firstOfEachClass(head,
            sorted.select(x -> !arg2.exists(y -> sameTest.isSame(x, y))), sameTest);
      }
      Set<IExpr> set2 = arg2.asSortedSet(sameTest);
      if (set2 != null) {
        Set<IExpr> set3 = new TreeSet<IExpr>(sameTest);
        IASTMutable arg1Copy = arg1.copy();
        EvalAttributes.sort(arg1Copy);
        arg1Copy.forEach(x -> {
          if (!set2.contains(x)) {
            set3.add(x);
          }
        });
        IASTAppendable result = F.ast(head, set3.size());
        result.appendAll(set3);
        EvalAttributes.sort(result);
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }
  }

  /**
   *
   *
   * <pre>
   * Composition(sym1, sym2,...)[arg1, arg2,...]
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * creates a composition of the symbols applied at the arguments.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Composition(u, v, w)[x, y]
   * u(v(w(x,y)))
   * </pre>
   */
  /**
   * <code>Curry(f)(a)(b)</code> - <code>f(b, a)</code>; <code>Curry(f, n)(x1)...(xn)</code> -
   * <code>f(x1, ..., xn)</code>; <code>Curry(f, {i1, ..., in})(x1)...(xn)</code> -
   * <code>f(x_i1, ..., x_in)</code>. The arguments may also be given several at a time; those
   * left over are applied to the result.
   *
   * <p>
   * <code>OperatorApplied</code> is the same operator. <code>CurryApplied(f, n)</code> and
   * <code>CurryApplied(f, {i1, ..., in})</code> too, but a bare <code>CurryApplied(f)</code> stays
   * as it is, and <code>CurryApplied(n)(f)</code> is <code>CurryApplied(f, n)</code>.
   */
  private static final class Curry extends AbstractFunctionEvaluator {
    private final IBuiltInSymbol operator;

    Curry(IBuiltInSymbol operator) {
      this.operator = operator;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == operator) {
        // the operator itself
        return F.NIL;
      }
      if (operator == S.CurryApplied && ast.head().isAST(S.CurryApplied, 2)
          && ast.head().first().isInteger() && ast.isAST1()) {
        // CurryApplied(n)(f)
        return F.binaryAST2(S.CurryApplied, ast.arg1(), ast.head().first());
      }
      // the applications from the innermost Curry(...)(x1, ...) outwards
      java.util.ArrayDeque<IAST> applications = new java.util.ArrayDeque<IAST>();
      IExpr expr = ast;
      while (expr.isAST() && expr.head() != operator) {
        applications.push((IAST) expr);
        expr = expr.head();
      }
      if (!expr.isAST() || expr.argSize() < 1 || expr.argSize() > 2) {
        return F.NIL;
      }
      IAST curry = (IAST) expr;
      int[] order;
      if (curry.isAST1()) {
        if (operator == S.CurryApplied) {
          return F.NIL;
        }
        order = new int[] {2, 1};
      } else if (curry.arg2().isList()) {
        IAST list = (IAST) curry.arg2();
        order = new int[list.argSize()];
        for (int i = 0; i < order.length; i++) {
          order[i] = list.get(i + 1).toIntDefault();
          if (order[i] < 1 || order[i] > order.length) {
            return F.NIL;
          }
        }
      } else {
        int n = curry.arg2().toIntDefault();
        if (n < 1) {
          return F.NIL;
        }
        order = new int[n];
        for (int i = 0; i < n; i++) {
          order[i] = i + 1;
        }
      }
      IExpr[] arguments = new IExpr[order.length];
      int count = 0;
      while (count < order.length) {
        if (applications.isEmpty()) {
          if (operator == S.CurryApplied && count > 0 && ast.head() != curry) {
            // not enough arguments yet: CurryApplied(f, n)(a)(b) collects them as
            // CurryApplied(f, n)(a, b)
            IASTAppendable partial = F.ast(curry, count);
            for (int i = 0; i < count; i++) {
              partial.append(arguments[i]);
            }
            return partial;
          }
          // not enough arguments yet
          return F.NIL;
        }
        IAST application = applications.pop();
        int i = 1;
        while (i < application.size() && count < order.length) {
          arguments[count++] = application.get(i++);
        }
        if (i < application.size()) {
          // the arguments beyond the arity are applied to the result
          IASTAppendable rest = F.ast(F.Slot1, application.size() - i);
          rest.appendArgs(i, application.size(), j -> application.get(j));
          applications.push(rest);
        }
      }
      IASTAppendable result = F.ast(curry.arg1(), order.length);
      for (int i = 0; i < order.length; i++) {
        result.append(arguments[order[i] - 1]);
      }
      IExpr head = result;
      while (!applications.isEmpty()) {
        head = applications.pop().setAtCopy(0, head);
      }
      return head;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the applications of the operator take any number of arguments
      return ast.head() == operator ? ARGS_1_2 : null;
    }
  }

  private static final class Composition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Composition) {
        if (ast.isAST0()) {
          return S.Identity;
        }
        return composition(ast, false);
      }
      if (ast.head().isAST()) {

        IAST headList = (IAST) ast.head();
        if (headList.size() > 1) {
          IASTAppendable inner = F.ast(headList.arg1());
          IAST result = inner;
          IASTAppendable temp;
          for (int i = 2; i < headList.size(); i++) {
            temp = F.ast(headList.get(i));
            inner.append(temp);
            inner = temp;
          }
          inner.appendArgs(ast);
          return result;
        }
      }
      return F.NIL;
    }

    /**
     * Simplify a <code>Composition(...)</code> or <code>RightComposition(...)</code> call:
     * <code>Identity</code> drops out, a composition of one function is the function, and adjacent
     * transformation functions are fused.
     *
     * @param ast the call with at least one argument
     * @param rightComposition <code>true</code> for <code>RightComposition(...)</code>
     * @return {@link F#NIL} if nothing changed
     */
    static IExpr composition(IAST ast, boolean rightComposition) {
      IAST removed = ast.remove(x -> x == S.Identity);
      IAST functions = removed.orElse(ast);
      if (functions.isAST0()) {
        return S.Identity;
      }
      if (functions.isAST1()) {
        return functions.arg1();
      }
      IExpr composed = composeTransformationFunctions(functions, rightComposition);
      if (composed.isPresent()) {
        return composed;
      }
      return removed;
    }

    /**
     * Fuse runs of adjacent {@link S#TransformationFunction} arguments into a single
     * {@link S#TransformationFunction} of the matrix product of their matrices, because
     * <code>Composition(TransformationFunction(a), TransformationFunction(b))</code> is the
     * transformation <code>TransformationFunction(a.b)</code>. In a
     * <code>RightComposition(...)</code> the first function is applied first, so the product is
     * taken in the reverse order: <code>RightComposition(TransformationFunction(a),
     * TransformationFunction(b))</code> is <code>TransformationFunction(b.a)</code>.
     *
     * @param composition a <code>Composition(...)</code> or <code>RightComposition(...)</code>
     *        expression
     * @param rightComposition <code>true</code> if <code>composition</code> applies its arguments
     *        from left to right
     * @return {@link F#NIL} if no two adjacent {@link S#TransformationFunction}s were found
     */
    private static @AllowNIL IExpr composeTransformationFunctions(IAST composition,
        boolean rightComposition) {
      final int size = composition.size();
      IASTAppendable result = F.ast(composition.head(), size);
      boolean evaled = false;
      int i = 1;
      while (i < size) {
        int j = i;
        if (composition.get(i).isAST(S.TransformationFunction, 2)) {
          // only transformations of the same dimension are fused
          final int dimension = composition.get(i).first().argSize();
          j++;
          while (j < size && composition.get(j).isAST(S.TransformationFunction, 2)) {
            if (composition.get(j).first().argSize() != dimension) {
              // `1` and `2` in Composition have incompatible dimensions.
              Errors.printMessage(S.TransformationFunction, "comp",
                  F.List(composition.get(j - 1), composition.get(j)), EvalEngine.get());
              break;
            }
            j++;
          }
        }
        if (j > i + 1) {
          IASTAppendable dot = F.ast(S.Dot, j - i);
          if (rightComposition) {
            for (int k = j - 1; k >= i; k--) {
              dot.append(composition.get(k).first());
            }
          } else {
            for (int k = i; k < j; k++) {
              dot.append(composition.get(k).first());
            }
          }
          result.append(F.TransformationFunction(dot));
          evaled = true;
          i = j;
          continue;
        }
        result.append(composition.get(i));
        i++;
      }
      if (!evaled) {
        return F.NIL;
      }
      return result.isAST1() ? result.arg1() : result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
    }
  }

  /**
   *
   *
   * <pre>
   * ComposeList(list - of - symbols, variable)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * creates a list of compositions of the symbols applied at the argument <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ComposeList({f,g,h}, x)
   * {x,f(x),g(f(x)),h(g(f(x)))}
   * </pre>
   */
  private static class ComposeList extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evaluateComposeList(ast, F.ListAlloc(8), engine);
    }

    /**
     * <code>{x, f1(x), f2(f1(x)), ...}</code>: every element is evaluated once and is the argument
     * of the next function, so a function is applied once and a long list needs no deep recursion.
     */
    public static @AllowNIL IExpr evaluateComposeList(final IAST ast,
        final IASTAppendable resultList, EvalEngine engine) {
      if ((ast.isAST2()) && (ast.arg1().isAST())) {
        final IAST list = (IAST) ast.arg1();
        IExpr current = ast.arg2();
        resultList.append(current);
        for (int i = 1; i < list.size(); i++) {
          current = engine.evaluate(F.unaryAST1(list.get(i), current));
          resultList.append(current);
        }
        return resultList;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * ConstantArray(expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of <code>n</code> copies of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ConstantArray(a, 3)
   * {a, a, a}
   *
   * &gt;&gt; ConstantArray(a, {2, 3})
   * {{a, a, a}, {a, a, a}}
   * </pre>
   */
  private static final class ConstantArray extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if ((ast.size() >= 3) && (ast.size() <= 5)) {
          int indx1, indx2;
          final List<ArrayIterator> iterList = new ArrayList<ArrayIterator>();
          final IExpr constantExpr = ast.arg1();
          if (ast.isAST2() && ast.arg2().isNumber() && !ast.arg2().isInteger()) {
            // Single or list of non-negative machine-sized integers expected at position `1` of
            // `2`.
            return Errors.printPositionMessage(S.ConstantArray, "ilsmn", ast, 2, engine);
          }
          if ((ast.isAST2()) && (ast.arg2().isInteger())) {
            indx1 = Validate.checkIntType(ast, 2);
            return constantExpr.constantArray(S.List, 0, indx1);
          } else if ((ast.isAST2()) && ast.arg2().isList()) {
            final IAST dimensions = (IAST) ast.arg2();
            int[] dim = new int[dimensions.argSize()];
            for (int i = 1; i < dimensions.size(); i++) {
              indx1 = Validate.checkIntType(dimensions, i);
              dim[i - 1] = indx1;
            }
            if (dim.length == 0) {
              // an array of no dimensions is the element itself
              return constantExpr;
            }
            return constantExpr.constantArray(S.List, 0, dim);
          } else if (ast.size() >= 4) {
            if (ast.arg2().isInteger() && ast.arg3().isInteger()) {
              indx1 = Validate.checkIntType(ast, 3);
              indx2 = Validate.checkIntType(ast, 2);
              iterList.add(new ArrayIterator(indx1, indx2));
            } else if (ast.arg2().isList() && ast.arg3().isList()) {
              final IAST dimIter = (IAST) ast.arg2(); // dimensions
              final IAST originIter = (IAST) ast.arg3(); // origins
              for (int i = 1; i < dimIter.size(); i++) {
                indx1 = Validate.checkIntType(originIter, i);
                indx2 = Validate.checkIntType(dimIter, i);
                iterList.add(new ArrayIterator(indx1, indx2));
              }
            }
          }

          if (iterList.size() > 0) {
            IAST resultList = F.CEmptyList;
            if (ast.size() == 5) {
              resultList = F.ast(ast.arg4());
            }
            final TableGenerator generator = new TableGenerator(iterList, resultList,
                new MultipleConstArrayFunction(constantExpr));
            return generator.tableRecursive();
          }
        }
      } catch (final ValidateException ve) {
        // int number validation
        return Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final ClassCastException | ArithmeticException e) {
        // ClassCastException: the iterators are generated only from IASTs
        // ArithmeticException: the toInt() function throws ArithmeticExceptions
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   *
   *
   * <pre>
   * Count(list, pattern)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the number of times <code>pattern</code> appears in <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Count(list, pattern, ls)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * counts the elements matching at levelspec <code>ls</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Count({3, 7, 10, 7, 5, 3, 7, 10}, 3)
   * 2
   *
   * &gt;&gt; Count({{a, a}, {a, a, a}, a}, a, {2})
   * 5
   * </pre>
   */
  private static final class Count extends AbstractFunctionOptionEvaluator {

    @Override
    public int emptyOptionListPosition() {
      // no level specification is an empty list
      return 3;
    }
    private static class CountFunctor implements Function<IExpr, IExpr> {
      protected final IPatternMatcher matcher;
      protected int counter;

      /** @return the counter */
      public int getCounter() {
        return counter;
      }

      public CountFunctor(final IPatternMatcher patternMatcher) {
        this.matcher = patternMatcher;
        counter = 0;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) {
        if (matcher.test(arg)) {
          counter++;
        }
        return F.NIL;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {

      boolean includeHeads = option[0].isTrue();

      if (ast.headID() != ID.Count) {
        // operator form
        if (!ast.isAST1()) {
          return Errors.printArgMessage(ast, ARGS_1_1, engine);
        }
        if (!ast.head().isAST1()) {
          return Errors.printArgMessage((IAST) ast.head(), ARGS_1_1, engine);
        }
        return F.Count(ast.arg1(), ast.head().first());
      } else {
        if (ast.isAST1()) {
          return F.NIL;
        }
        // a Dataset counts its rows - see IASTDataset#onDatasetRows. The count is a number, so
        // restoreDataset leaves it bare
        IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
        if (onRows.isPresent()) {
          return onRows;
        }
        final IExpr arg1 = ast.arg1();
        final VisitorLevelSpecification level;
        CountFunctor mf = new CountFunctor(engine.evalPatternMatcher(ast.arg2()));
        if (argSize >= 3) {
          final IExpr arg3 = engine.evaluate(ast.arg3());
          level = new VisitorLevelSpecification(mf, arg3, includeHeads, engine);
        } else {
          level = new VisitorLevelSpecification(mf, 1, includeHeads);
        }
        arg1.accept(level);
        return F.ZZ(mf.getCounter());
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CountDistinct(list)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the number of distinct entries in <code>list</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; CountDistinct({3, 7, 10, 7, 5, 3, 7, 10})
   * 4
   *
   * &gt;&gt; CountDistinct({{a, a}, {a, a, a}, a, a})
   * 3
   * </code>
   * </pre>
   */
  private static final class CountDistinct extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1.isASTOrAssociation()) {
        final Set<IExpr> map = new HashSet<IExpr>();
        ((IAST) arg1).forEach(x -> map.add(x));
        return F.ZZ(map.size());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>CountDistinctBy(list, f)</code> - the number of distinct values <code>f(x)</code> of the
   * elements of <code>list</code> (the values of an association).
   */
  private static final class CountDistinctBy extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      if (arg1.isASTOrAssociation()) {
        final Set<IExpr> set = new HashSet<IExpr>();
        final IExpr f = ast.arg2();
        ((IAST) arg1).forEach(x -> set.add(engine.evaluate(F.unaryAST1(f, x))));
        return F.ZZ(set.size());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /** Delete(list,n) - delete the n-th argument from the list. Negative n counts from the end. */
  /**
   * Apply the operation of <code>Delete</code>, <code>Insert</code> or <code>FlattenAt</code> at
   * the positions <code>spec</code> of <code>ast1</code>: an integer (also a string or a key if
   * <code>keys</code> is set) is a single position, a list of lists several positions.
   *
   * @param ast the evaluated call, whose head reports the messages
   * @param keys whether a string or a <code>Key</code> is a position as well
   * @param stopOnArgumentType whether an {@link ArgumentTypeStopException} prints its message and
   *        returns <code>ast1</code> unchanged
   * @param many the operation at a list of positions
   * @param one the operation at one position; {@link F#NIL} leaves <code>ast1</code> unchanged
   * @return {@link F#NIL} if <code>spec</code> is no position specification
   */
  static @AllowNIL IExpr applyAtPositions(IAST ast, IAST ast1, IExpr spec, boolean keys,
      boolean stopOnArgumentType, Function<IAST, IExpr> many, Function<IAST, IExpr> one,
      EvalEngine engine) {
    try {
      if (spec.isInteger() || (keys && (spec.isString() || spec.isKey()))) {
        // `All` and `Span` cannot be used in Delete and Insert
        spec = spec.makeList();
      }
      if (spec.isListOfLists()) {
        return many.apply((IAST) spec);
      } else if (spec.isList()) {
        IExpr temp = one.apply((IAST) spec);
        return temp.isPresent() ? temp : ast1;
      }
    } catch (final ValidateException ve) {
      return Errors.printMessage(ast.topHead(), ve, engine);
    } catch (RuntimeException rex) {
      if (stopOnArgumentType && rex instanceof ArgumentTypeStopException) {
        Errors.printMessage(ast.topHead(), (ArgumentTypeStopException) rex, engine);
        return ast1;
      }
      if (Config.DEBUG) {
        rex.printStackTrace();
      }
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(ast.topHead(), rex, engine);
    }
    return F.NIL;
  }

  private static class Delete extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      if (arg1.isASTOrAssociation()) {
        IAST ast1 = (IAST) arg1;
        return applyAtPositions(ast, ast1, arg2, true, false,
            positions -> keepHeadDeletionSequence(
                DeletePositions.deleteListOfPositions(ast1, positions)),
            position -> {
              IExpr temp = DeletePositions.deletePositions(ast1, position);
              return temp.isPresent() ? keepHeadDeletionSequence(temp) : F.NIL;
            }, engine);
      }
      if (arg1 instanceof SparseArrayExpr) {
        final SparseArrayExpr array = (SparseArrayExpr) arg1;
        final int[] parts = partPositions(array, arg2, false);
        final int[] distinct = parts == null ? null : Arrays.stream(parts).distinct().toArray();
        if (distinct != null && distinct.length < array.getDimension()[0]) {
          return array.deleteParts(distinct);
        }
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      return F.NIL;
    }

    /**
     * The parts at level 1 of a sparse array which a position specification of <code>Delete</code>
     * or <code>Insert</code> selects.
     *
     * @param behind whether the position behind the last part is a position, too
     * @return the 1-based positions in ascending order; <code>null</code> if a position is no part
     *         at level 1
     */
    private static int[] partPositions(SparseArrayExpr array, IExpr spec, boolean behind) {
      final IAST list = spec.isListOfLists() ? (IAST) spec : F.list(spec);
      final int size = array.getDimension()[0];
      final int[] result = new int[list.argSize()];
      for (int i = 0; i < result.length; i++) {
        final int[] position = literalPosition(list.get(i + 1));
        if (position == null || position.length != 1) {
          return null;
        }
        final long last = behind ? size + 1L : size;
        final long part = position[0] < 0 ? last + 1 + position[0] : position[0];
        if (part < 1 || part > last) {
          return null;
        }
        result[i] = (int) part;
      }
      Arrays.sort(result);
      return result;
    }

    /**
     * Deleting the head (position <code>0</code>) yields a bare <code>Sequence(...)</code>. Mark it
     * with {@link IAST#BUILT_IN_EVALED} so the top-level {@code Sequence} evaluator keeps it as
     * <code>Sequence(...)</code> instead of rewriting it to <code>Identity(...)</code>. As an
     * argument of another expression the sequence still splices normally.
     */
    private static IExpr keepHeadDeletionSequence(IExpr result) {
      if (result.isAST(S.Sequence)) {
        ((IAST) result).addFlag(Flag.BUILT_IN_EVALED);
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /**
   *
   *
   * <pre>
   * DeleteCases(list, pattern)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the elements of <code>list</code> that do not match <code>pattern</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; DeleteCases({a, 1, 2.5, "string"}, _Integer|_Real)
   * {a,"string"}
   *
   * &gt;&gt; DeleteCases({a, b, 1, c, 2, 3}, _Symbol)
   * {1,2,3}
   * </pre>
   */
  private static final class DeleteCases extends AbstractCoreFunctionEvaluator {

    private static class DeleteCasesPatternMatcherFunctor implements Function<IExpr, IExpr> {
      private final IPatternMatcher matcher;

      /** @param matcher the pattern-matcher */
      public DeleteCasesPatternMatcherFunctor(final IPatternMatcher matcher) {
        this.matcher = matcher;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) {
        if (matcher.test(arg)) {
          return S.Null;
        }
        return F.NIL;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      if (isPlainAtom(arg1) || arg1.isSparseArray()) {
        // an atom has no parts to delete; it is deleted itself if the levels include level 0
        IAST spliced = AbstractFunctionEvaluator.spliceOptionList(ast, 3, engine);
        if (spliced.argSize() >= 3 && !spliced.arg3().isRuleAST()
            && (spliced.argSize() < 4 || !engine.evaluate(spliced.arg4()).isZero())) {
          try {
            final IPatternMatcher matcher = engine.evalPatternMatcher(spliced.arg2());
            boolean[] matched = {false};
            VisitorLevelSpecification level = new VisitorLevelSpecification(x -> {
              matched[0] |= matcher.test(x);
              return F.NIL;
            }, engine.evaluate(spliced.arg3()), false, engine);
            arg1.accept(level);
            if (matched[0]) {
              return F.Sequence();
            }
          } catch (final ValidateException ve) {
            return Errors.printMessage(S.DeleteCases, ve, engine);
          }
        }
        return arg1;
      }
      if (arg1.isASTOrAssociation()) {
        final IPatternMatcher matcher = engine.evalPatternMatcher(ast.arg2());
        boolean includeHeads = false;
        // a list of options in the place of the level specification or of the count
        ast = AbstractFunctionEvaluator.spliceOptionList(ast, 3, engine);
        if (ast.argSize() > 2 && ast.last().isRuleAST() && ast.last().first() == S.Heads) {
          includeHeads = engine.evaluate(ast.last().second()).isTrue();
          ast = ast.removeAtClone(ast.argSize());
        }
        if (ast.isAST3() || ast.size() == 5 || includeHeads) {
          final IExpr arg3 = ast.isAST2() ? F.C1 : engine.evaluate(ast.arg3());
          int maximumRemoveOperations = -1;
          IASTAppendable arg1RemoveClone = ((IAST) arg1).copyAppendable();
          try {
            if (ast.size() == 5) {
              if (ast.arg4().isInfinity()) {
                maximumRemoveOperations = Integer.MAX_VALUE;
              } else {
                maximumRemoveOperations = Validate.checkIntType(ast, 4);
              }
              if (maximumRemoveOperations == 0) {
                return arg1;
              }
            }

            DeleteCasesPatternMatcherFunctor cpmf = new DeleteCasesPatternMatcherFunctor(matcher);
            VisitorRemoveLevelSpecification level = new VisitorRemoveLevelSpecification(cpmf, arg3,
                maximumRemoveOperations, includeHeads, engine);
            arg1RemoveClone.accept(level);
            if (level.getRemovedCounter() == 0) {
              return arg1;
            }
            return arg1RemoveClone;
          } catch (VisitorRemoveLevelSpecification.StopException se) {
            // reached maximum number of results
          }

          return arg1RemoveClone;
        } else {
          return deleteCases((IAST) arg1, matcher);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_5;
    }

    public static IAST deleteCases(final IAST ast, final IPatternMatcher matcher) {
      return ast.removeIf(matcher);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>DeleteDuplicates(list)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * deletes duplicates from <code>list</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; DeleteDuplicates({1, 7, 8, 4, 3, 4, 1, 9, 9, 2, 1})
   * {1,7,8,4,3,9,2}
   * </code>
   * </pre>
   *
   * <pre>
   * <code>&gt;&gt; DeleteDuplicates({3,2,1,2,3,4}, Less)
   * {3,2,1}
   * </code>
   * </pre>
   */
  private static final class DeleteDuplicates extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.arg1() instanceof SparseArrayExpr) {
        return F.DeleteDuplicates(
            ((SparseArrayExpr) ast.arg1()).partsWithoutRepeatedDefaults());
      }
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      // the default test is SameQ: 1 and 1. are two elements
      IExpr test = S.SameQ;
      if (ast.isAST2()) {
        test = ast.arg2();
      }
      IExpr arg1 = ast.arg1();
      // the arguments of any head, f(1, 2, 1) gives f(1, 2)
      if (arg1.isASTOrAssociation()) {
        IAST list = (IAST) arg1;

        BiPredicate<IExpr, IExpr> biPredicate = Predicates.duplicateTest(test);
        int size = list.size();
        final IASTAppendable result = list.copyHead(size - 1);
        iLoop: for (int i = 1; i < size; i++) {
          IExpr listElement = list.getRule(i);
          IExpr value = list.isAssociation() ? listElement.second() : listElement;
          for (int j = 1; j < result.size(); j++) {
            if (biPredicate.test(result.get(j), value)) {
              continue iLoop;
            }
          }
          result.append(listElement);
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class DeleteDuplicatesBy extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      if (ast.isAST2()) {
        if (ast.arg1().isASTOrAssociation()) {
          IExpr test = ast.arg2();
          Set<IExpr> set = new HashSet<IExpr>();
          if (!ast.arg1().isAssociation()) {
            // the arguments of any head
            IAST list = (IAST) ast.arg1();
            int size = list.size();
            final IASTAppendable result = list.copyHead(size);
            for (int i = 1; i < size; i++) {
              IExpr listElement = list.get(i);
              IExpr x = StructureFunctions.sortKey(test, listElement, engine);
              if (!set.contains(x)) {
                result.append(listElement);
                set.add(x);
              }
            }
            return result;
          } else {
            IAssociation assoc = (IAssociation) ast.arg1();
            int size = assoc.size();
            final IASTAppendable result = assoc.copyHead(size);
            for (int i = 1; i < size; i++) {
              IExpr assocRule = assoc.getRule(i);
              IExpr x = StructureFunctions.sortKey(test, assocRule.second(), engine);
              if (!set.contains(x)) {
                result.append(assocRule);
                set.add(x);
              }
            }
            return result;
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }
  }

  private static final class DeleteMissing extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      if (ast.isAST1()) {
        if (ast.arg1().isList()) {
          IAST list = (IAST) ast.arg1();
          return list.select(x -> !x.isAST(S.Missing));
        } else if (ast.arg1().isAssociation()) {
          IAssociation assoc = (IAssociation) ast.arg1();
          return assoc.select(x -> !x.isAST(S.Missing));
        }
      } else if (ast.arg1().isListOrAssociation()) {
        int[] levels = levelRange(ast.arg2());
        int depth = ast.isAST3() ? ast.arg3().toIntDefault(-1) : 0;
        if (levels != null && depth >= 0) {
          return deleteMissing((IAST) ast.arg1(), 1, levels[0], levels[1], depth);
        }
      }

      return F.NIL;
    }

    /**
     * The levels of <code>DeleteMissing(expr, spec)</code>: <code>n</code> is level 1 through
     * <code>n</code>, <code>{n}</code> only level <code>n</code>.
     *
     * @return the first and the last level, or <code>null</code> if <code>spec</code> is no such
     *         level specification
     */
    private static int[] levelRange(IExpr spec) {
      if (spec.isInfinity()) {
        return new int[] {1, Integer.MAX_VALUE};
      }
      if (!spec.isList()) {
        int n = spec.toIntDefault(-1);
        return n < 0 ? null : new int[] {1, n};
      }
      if (spec.argSize() < 1 || spec.argSize() > 2) {
        return null;
      }
      int from = spec.first().toIntDefault(-1);
      int to = spec.argSize() == 1 ? from
          : spec.second().isInfinity() ? Integer.MAX_VALUE : spec.second().toIntDefault(-1);
      return from < 0 || to < 0 ? null : new int[] {from, to};
    }

    /**
     * Drop the elements on the levels <code>from..to</code> which have the head
     * <code>Missing</code> or a part with this head at most <code>depth</code> levels below them.
     *
     * @param level the level of the elements of <code>expr</code>
     */
    private static IAST deleteMissing(IAST expr, int level, int from, int to, int depth) {
      IAST kept = level >= from ? expr.select(x -> !hasMissing(x, depth)) : expr;
      if (level >= to) {
        return kept;
      }
      return kept.map(x -> x.isListOrAssociation()
          ? deleteMissing((IAST) x, level + 1, from, to, depth)
          : x);
    }

    private static boolean hasMissing(IExpr expr, int depth) {
      if (expr.isAST(S.Missing)) {
        return true;
      }
      return depth > 0 && expr.isListOrAssociation()
          && ((IAST) expr).exists(x -> hasMissing(x, depth - 1));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static class Dispatch extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast instanceof DispatchExpr) {
        return F.NIL;
      }
      if (ast.isAST1()) {
        // print no message if args have wrong type
        try {
          IExpr evaledArg1 = engine.evaluate(ast.arg1());

          if (evaledArg1 instanceof DispatchExpr) {
            // Dispatch of a dispatch table is the table
            return evaledArg1;
          }
          if (evaledArg1.isListOfRules(false)) {
            return DispatchExpr.newInstance((IAST) evaledArg1);
          } else if (evaledArg1.isRuleAST()) {
            return DispatchExpr.newInstance(F.list(evaledArg1));
          } else if (evaledArg1.isAssociation()) {
            return DispatchExpr.newInstance((IAssociation) evaledArg1);
            // } else {
            // throw new ArgumentTypeException(
            // "rule expressions (x->y) expected instead of " + arg1.toString());
          }
        } catch (ValidateException ve) {
          // return engine.printMessage(ast.topHead(), ve);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class DuplicateFreeQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // the default test is SameQ: 1 and 1. are no duplicates
      IExpr test = S.SameQ;
      if (ast.isAST2()) {
        test = ast.arg2();
      }
      if (ast.arg1().isAssociation()) {
        // the values are tested
        IAssociation association = (IAssociation) ast.arg1();
        return ast.setAtCopy(1, F.mapRange(1, association.size(), i -> association.getValue(i)));
      }
      if (ast.arg1() instanceof SparseArrayExpr) {
        final SparseArrayExpr array = (SparseArrayExpr) ast.arg1();
        if (ast.isAST1()) {
          final IAST parts = array.partsWithoutRepeatedDefaults();
          return parts.argSize() < array.getDimension()[0] ? S.False : ast.setAtCopy(1, parts);
        }
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      if (ast.arg1().isAtom()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(S.DuplicateFreeQ, "normal", ast, 1, engine);
      }
      if (ast.arg1().isAST()) {
        // the arguments of any head are tested
        IAST list = (IAST) ast.arg1();

        BiPredicate<IExpr, IExpr> biPredicate = Predicates.duplicateTest(test);
        int size = list.size();
        for (int i = 1; i < size; i++) {
          IExpr listElement = list.get(i);
          for (int j = i + 1; j < list.size(); j++) {
            if (biPredicate.test(list.get(j), listElement)) {
              return S.False;
            }
          }
        }
        return S.True;
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * Drop(expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with the first <code>n</code> leaves removed.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Drop({a, b, c, d}, 3)
   * {d}
   *
   * &gt;&gt; Drop({a, b, c, d}, -2)
   * {a,b}
   *
   * &gt;&gt; Drop({a, b, c, d, e}, {2, -2})
   * {a,e}
   * </pre>
   *
   * <p>
   * Drop a submatrix:
   *
   * <pre>
   * &gt;&gt; A = Table(i*10 + j, {i, 4}, {j, 4})
   * {{11,12,13,14},{21,22,23,24},{31,32,33,34},{41,42,43,44}}
   *
   * &gt;&gt; Drop(A, {2, 3}, {2, 3})
   * {{11,14},{41,44}}
   *
   * &gt;&gt; Drop(Range(10), {-2, -6, -3})
   * {1,2,3,4,5,7,8,10}
   *
   * &gt;&gt; Drop(Range(10), {10, 1, -3})
   * {2, 3, 5, 6, 8, 9}
   * </pre>
   *
   * <p>
   * Cannot drop positions -5 through -2 in {1, 2, 3, 4, 5, 6}.
   *
   * <pre>
   * &gt;&gt; Drop(Range(6), {-5, -2, -2})
   * Drop({1, 2, 3, 4, 5, 6}, {-5, -2, -2})
   * </pre>
   */
  /**
   * <code>Take</code> and <code>Drop</code> of a byte array: the same positions as of the list of
   * its bytes, answered as a byte array again.
   *
   * <p>
   * A WebSocket frame is read this way - the header is dropped and the payload is what remains - so
   * what comes back has to be a byte array, not the list it was worked out on.
   */
  private static @AllowNIL IExpr byteArrayPart(IAST ast, ByteArrayExpr bytes, EvalEngine engine) {
    IASTAppendable onList = ast.copyAppendable();
    onList.set(1, bytes.normal(false));
    IExpr result = engine.evaluate(onList);
    if (!result.isList()) {
      return F.NIL;
    }
    IAST list = (IAST) result;
    byte[] taken = new byte[list.argSize()];
    for (int i = 1; i < list.size(); i++) {
      int value = list.get(i).toIntDefault();
      if (value < 0 || value > 255) {
        return F.NIL;
      }
      taken[i - 1] = (byte) value;
    }
    return ByteArrayExpr.newInstance(taken);
  }

  private static final class Drop extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      final IExpr arg1 = ast.arg1();
      if (arg1 instanceof ByteArrayExpr) {
        // bytes are dropped from a byte array and the rest is one again
        return byteArrayPart(ast, (ByteArrayExpr) arg1, engine);
      }
      if (arg1.isNumericArray()) {
        // the rest of a numeric array keeps its type
        return NumericArrayExpr.evalNormal(ast, true, engine);
      }
      if (!arg1.isASTOrAssociation() && !arg1.isSparseArray()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
      }
      if (ast.isAST2() && ast.arg2().isZero()) {
        return arg1;
      }
      try {
        final ISequence[] sequ =
            Sequence.createSequences(ast, 2, ast.size(), "drop", S.Drop, engine);
        if (sequ == null) {
          return F.NIL;
        }
        if (arg1.isASTOrAssociation()) {
          final IAST list = (IAST) arg1;
          final IASTAppendable resultList = list.copyAppendable();
          drop(resultList, 0, sequ);
          return resultList;
        } else if (arg1.isSparseArray()) {
          return dropSparse((SparseArrayExpr) arg1, sequ, engine);
        }
      } catch (ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (IndexOutOfBoundsException e) {
        Errors.printMessage(S.Drop, e, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NHOLDREST);
    }

    /** Drop from a sparse array; the result is a sparse array with the same default value. */
    private static @AllowNIL IExpr dropSparse(SparseArrayExpr array, ISequence[] sequ,
        EvalEngine engine) {
      final int[] dimension = array.getDimension();
      if (sequ.length > dimension.length) {
        throw new ArgumentTypeException(
            "Cannot execute drop for argument: " + array.getDefaultValue().toString());
      }
      final int[] start = new int[sequ.length];
      final int[] step = new int[sequ.length];
      final int[] count = new int[sequ.length];
      for (int l = 0; l < sequ.length; l++) {
        final int[] range = Sequence.range(sequ[l], dimension[l]);
        if (range == null) {
          // Cannot drop positions `1` through `2` in `3`.
          throw new ArgumentTypeException(
              Errors.getMessage("drop", F.list(F.ZZ(sequ[l].getStartOffset()),
                  F.ZZ(Sequence.reportedEnd(sequ[l])), array), EvalEngine.get()));
        }
        start[l] = range[0];
        step[l] = range[2];
        count[l] = Sequence.rangeCount(range);
        if (count[l] == dimension[l]) {
          // a sparse array has at least one position at each level
          // Cannot drop positions `1` through `2` in `3`.
          return Errors.printMessage(S.Drop, "drop", F.list(F.ZZ(sequ[l].getStartOffset()),
              F.ZZ(Sequence.reportedEnd(sequ[l])), array), engine);
        }
      }
      return array.dropRanges(start, step, count);
    }

    /**
     * Drop (remove) the list elements according to the <code>sequenceSpecifications</code> for the
     * list indexes.
     *
     * @param resultList
     * @param level recursion level
     * @param sequenceSpecifications one or more ISequence specifications
     * @return
     */
    private static IAST drop(final IASTAppendable resultList, final int level,
        final ISequence[] sequenceSpecifications) {
      final ISequence sequ = sequenceSpecifications[level];
      final int newLevel = level + 1;
      final int[] range = Sequence.range(sequ, resultList.argSize());
      if (range == null) {
        // Cannot drop positions `1` through `2` in `3`.
        String str = Errors.getMessage("drop", F.list(F.ZZ(sequ.getStartOffset()),
            F.ZZ(Sequence.reportedEnd(sequ)), resultList), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      final int count = Sequence.rangeCount(range);
      if (count > 0) {
        // from the highest position downwards, so that the positions still to remove stay valid
        final int absStep = Math.abs(range[2]);
        int position = range[2] > 0 ? range[0] + (count - 1) * absStep : range[0];
        for (int i = 0; i < count; i++) {
          resultList.remove(position);
          position -= absStep;
        }
      }
      for (int j2 = 1; j2 < resultList.size(); j2++) {
        if (sequenceSpecifications.length > newLevel) {
          if (resultList.get(j2).isAST()) {
            final IASTAppendable tempList = ((IAST) resultList.get(j2)).copyAppendable();
            resultList.set(j2, drop(tempList, newLevel, sequenceSpecifications));
          } else {
            throw new ArgumentTypeException(
                "Cannot execute drop for argument: " + resultList.get(j2).toString());
          }
        }
      }
      return resultList;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Entropy(list)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the base <code>E</code> (Shannon) information entropy of the elements in <code>list
   * </code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Entropy(b, list)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the base <code>b</code> (Shannon) information entropy of the elements in <code>list
   * </code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Entropy_(information_theory)">Wikipedia - Entropy
   * (information theory)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Entropy({a, b, b})
   * 2/3*Log(3/2)+Log(3)/3
   *
   * &gt;&gt; Entropy({a, b, b,c,c,c,d})
   * 3/7*Log(7/3)+2/7*Log(7/2)+2/7*Log(7)
   *
   * &gt;&gt; Entropy(b,{a,c,c})
   * 2/3*Log(3/2)/Log(b)+Log(3)/(3*Log(b))
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Commonest.md">Commonest</a>, <a href="Counts.md">Counts</a>, <a href="E.md">E</a>,
   * <a href="Tally.md">Tally</a>
   */
  private static final class Entropy extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr data = ast.last();
      if (data.isSparseArray()) {
        ISparseArray sparseArray = (ISparseArray) data;
        if (sparseArray.getDimension().length == 1 && sparseArray.getDimension()[0] > 0) {
          // the entropy of the elements of a vector, counted without building the dense list
          final IAST logAST =
              ast.isAST1() ? F.Log(F.Slot1) : F.Log(ast.arg1(), F.Slot1);
          return sparseVectorEntropy(sparseArray, logAST, ast.isAST1() ? 1 : 2);
        }
        // the elements of a matrix or array are its rows
        return engine.evaluate(ast.setAtCopy(ast.argSize(), data.normal(false)));
      }
      IAST list = F.NIL;
      if (ast.isAST1()) {
        IAST logAST = F.Log(F.Slot1);
        if (ast.arg1().isString()) {
          return stringEntropy(ast.arg1().toString(), logAST, 1);
        } else {
          list = Validate.checkListType(ast, 1, engine);
          if (list.isPresent()) {
            // use base E logarithm
            return listEntropy(list, logAST, 1);
          }
        }
      } else if (ast.isAST2()) {
        IExpr shannonBase = ast.arg1();
        final IAST logAST = F.Log(shannonBase, F.Slot1);
        if (ast.arg2().isString()) {
          return stringEntropy(ast.arg2().toString(), logAST, 2);
        } else {
          list = Validate.checkListType(ast, 2, engine);
          if (list.isPresent()) {
            return listEntropy(list, logAST, 2);
          }
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    private static IExpr listEntropy(IAST list, IAST logAST, int logASTIndex) {
      final int n = list.argSize();
      java.util.Map<IExpr, Integer> map = new LinkedHashMap<IExpr, Integer>();
      for (int i = 1; i <= n; i++) {
        Integer value = map.get(list.get(i));
        if (value == null) {
          map.put(list.get(i), 1);
        } else {
          map.put(list.get(i), value + 1);
        }
      }
      return calcEntropy(logAST, logASTIndex, n, map);
    }

    private static IExpr stringEntropy(String str, IAST logAST, int logASTIndex) {
      final int n = str.length();
      java.util.Map<Character, Integer> map = new LinkedHashMap<Character, Integer>();
      for (int i = 0; i < n; i++) {
        Character ch = str.charAt(i);
        Integer value = map.get(ch);
        if (value == null) {
          map.put(ch, Integer.valueOf(1));
        } else {
          map.put(ch, value + 1);
        }
      }
      return calcEntropy(logAST, logASTIndex, n, map);
    }

    /**
     * The entropy of the elements of a sparse vector: the values which are stored, and the default
     * value at every other position.
     */
    private static IExpr sparseVectorEntropy(ISparseArray sparseArray, IAST logAST,
        int logASTIndex) {
      final int n = sparseArray.getDimension()[0];
      java.util.Map<IExpr, Integer> map = new LinkedHashMap<IExpr, Integer>();
      int stored = 0;
      for (IExpr rule : sparseArray.arrayRules()) {
        if (rule.isRuleAST() && rule.first().isList() && ((IAST) rule.first()).argSize() == 1
            && rule.first().first().isInteger()) {
          stored++;
          map.merge(rule.second(), 1, Integer::sum);
        }
      }
      if (stored < n) {
        map.merge(sparseArray.getDefaultValue(), n - stored, Integer::sum);
      }
      return calcEntropy(logAST, logASTIndex, n, map);
    }

    private static IExpr calcEntropy(IAST logAST, int logASTIndex, final int n,
        java.util.Map<?, Integer> map) {
      IASTAppendable result = F.PlusAlloc(map.size());
      for (java.util.Map.Entry<?, Integer> entry : map.entrySet()) {
        int count = entry.getValue();
        IRational p = F.QQ(count, n);
        IAST times = F.Times(p, logAST.setAtCopy(logASTIndex, p));
        result.append(times);
      }
      return result.oneIdentity0().negate();
    }
  }

  /**
   *
   *
   * <pre>
   * First(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the first element in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>First(expr)</code> is equivalent to <code>expr[[1]]</code>.
   *
   * <pre>
   * &gt;&gt; First({a, b, c})
   * a
   *
   * &gt;&gt; First(a + b + c)
   * a
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.
   *
   * <pre>
   * &gt;&gt; First(x)
   * First(x)
   * </pre>
   */
  private static final class First extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(ast.arg1());
      if (arg1 instanceof org.matheclipse.core.expression.data.DateObjectExpr) {
        // the date list of DateObject(dateList, ...)
        return ((org.matheclipse.core.expression.data.DateObjectExpr) arg1).dateList();
      }
      IExpr first = arg1.size() > 1 ? arg1.first() : F.NIL;
      if (first.isPresent()) {
        return first;
      }
      if (ast.isAST2()) {
        // default value
        return ast.arg2();
      }
      if (arg1.size() == 1) {
        // `1` has zero length and no first element.
        // CPD-OFF sibling list functions with their own argument checks
        return Errors.printMessage(ast.topHead(), "nofirst", F.list(ast.arg1()), engine);
      }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
    }
  }

  private static final class FirstCase extends AbstractFunctionOptionEvaluator {
  // CPD-ON

    private static class FirstCasePatternMatcherFunctor implements Function<IExpr, IExpr> {
      protected final IPatternMatcher matcher;

      /** @param matcher the pattern-matcher */
      public FirstCasePatternMatcherFunctor(final IPatternMatcher matcher) {
        this.matcher = matcher;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) throws AbortException {
        if (matcher.test(arg)) {
          throw new ResultException(arg);
        }
        return F.NIL;
      }
    }

    private static class FirstCaseRulesFunctor implements Function<IExpr, IExpr> {
      protected final Function<IExpr, IExpr> function;

      /** @param function the function which should determine the results */
      public FirstCaseRulesFunctor(final Function<IExpr, IExpr> function) {
        this.function = function;
      }

      @Override
      public @AllowNIL IExpr apply(final IExpr arg) throws AbortException {
        IExpr temp = function.apply(arg);
        if (temp.isPresent()) {
          throw new ResultException(temp);
        }
        return F.NIL;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {

      boolean includeHeads = option[0].isTrue();

      try {
        IExpr defaultValue = F.CMissingNotFound;
        if (argSize >= 2 && argSize <= 4) {
          final IExpr arg1 = ast.arg1();
          if (arg1.isASTOrAssociation()) {
            final IExpr arg2 = engine.evalPattern(ast.arg2());
            if (argSize == 3 || argSize == 4) {
              defaultValue = ast.arg3();
              IExpr levelValue = F.CListC1;
              if (argSize == 4) {
                levelValue = engine.evaluate(ast.arg4());
              }

              if (arg2.isRuleAST()) {
                Function<IExpr, IExpr> function = Functors.rules(arg2, engine);
                FirstCaseRulesFunctor fcrf = new FirstCaseRulesFunctor(function);
                VisitorLevelSpecification level =
                    new VisitorLevelSpecification(fcrf, levelValue, includeHeads, engine);
                arg1.accept(level);
              } else {
                final IPatternMatcher matcher = engine.evalPatternMatcher(arg2);
                matcher.throwExceptionArgIfMatched(true);
                FirstCasePatternMatcherFunctor cpmf = new FirstCasePatternMatcherFunctor(matcher);
                VisitorLevelSpecification level =
                    new VisitorLevelSpecification(cpmf, levelValue, includeHeads, engine);
                arg1.accept(level);
              }
              return defaultValue;
            } else {
              return firstCase((IAST) arg1, arg2, defaultValue, includeHeads, engine);
            }
          }
          return defaultValue;
        }
      } catch (ResultException frex) {
        // we get the result with this exception
        return frex.getValue();
      } catch (final ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final RuntimeException rex) {
        Errors.printMessage(S.FirstCase, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4_1;
    }

    private static @AllowNIL IExpr firstCase(final IAST list, final IExpr pattern, IExpr defaultValue,
        boolean heads, EvalEngine engine) {
      if (pattern.isRuleAST()) {
        Function<IExpr, IExpr> function = Functors.rules(pattern, engine);
        IExpr[] result = new IExpr[] {F.NIL};
        int index = list.indexOf(x -> ruleEval(x, function, result));
        if (index > 0 && result[0].isPresent()) {
          return result[0];
        }
        return defaultValue;
      }
      final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
      int index = list.indexOf(matcher, heads ? 0 : 1);
      if (index >= 0) {
        return list.get(index);
      }
      return defaultValue;
    }

    private static boolean ruleEval(IExpr x, Function<IExpr, IExpr> function, IExpr[] result) {
      result[0] = function.apply(x);
      return result[0].isPresent();
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  private static final class FirstPosition extends AbstractFunctionOptionEvaluator {

    private static class RecursionData {
      final LevelSpec level;
      final Predicate<? super IExpr> matcher;
      final PositionConverter positionConverter;
      int headOffset;

      private RecursionData(final LevelSpec level, final Predicate<? super IExpr> matcher,
          final PositionConverter positionConverter, int headOffset) {
        this.level = level;
        this.matcher = matcher;
        this.positionConverter = positionConverter;
        this.headOffset = headOffset;
      }

      /**
       * Throw an exception with the result of the first positions where the matching expression
       * appears in <code>list</code>. The <code>positionConverter</code> converts the <code>int
       * </code> position into a result object.
       *
       * @param ast
       */
      private void positionRecursive(final IAST ast, IAST prototypeList) {
        // an expression without arguments has depth 2, like one of atoms
        int minDepth = -1;
        level.incCurrentLevel();
        IASTAppendable clone = null;
        final int size = ast.size();
        for (int i = headOffset; i < size; i++) {
          if (ast.get(i).isASTOrAssociation()) {
            clone = prototypeList.copyAppendable(1);
            if (ast.isAssociation()) {
              clone.append(((IAssociation) ast).getKey(i));
            } else {
              clone.append(positionConverter.toObject(i));
            }
            positionRecursive((IAST) ast.get(i), clone);
            if (level.getCurrentDepth() < minDepth) {
              minDepth = level.getCurrentDepth();
            }
          } else {
            // an atom has depth 1
            level.setCurrentDepth(-1);
          }
          if (matcher.test(ast.get(i))) {
            if (level.isInRange()) {
              clone = prototypeList.copyAppendable(1);
              if (ast.isAssociation() && i > 0) {
                clone.append(((IAssociation) ast).getKey(i));
              } else {
                clone.append(positionConverter.toObject(i));
              }
              throw new ResultException(clone);
            }
          }
        }
        level.setCurrentDepth(--minDepth);
        level.decCurrentLevel();
      }
    }

    /**
     * @param ast
     * @param pattern
     * @param level
     * @param engine
     */
    private static void position(final IAST ast, final IExpr pattern, final LevelSpec level,
        EvalEngine engine) {
      final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
      final PositionConverter positionConverter = new PositionConverter();

      final IAST cloneList = F.CEmptyList;
      int headOffset = 1;
      if (level.isIncludeHeads()) {
        headOffset = 0;
      }
      RecursionData recursionData =
          new RecursionData(level, matcher, positionConverter, headOffset);
      recursionData.positionRecursive(ast, cloneList);
      if (level.getFromLevel() == 0 && matcher.test(ast)) {
        // the whole expression is at level 0, and comes last in depth-first order
        throw new ResultException(F.CEmptyList);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {

      boolean includeHeads = option[0].isTrue();
      if (argSize < 2) {
        return F.NIL;
      }

      final IExpr arg1 = ast.arg1();
      if (arg1.isSparseArray()) {
        // a sparse array is an atom for the pattern search: only the whole expression at level 0
        // can match
        final LevelSpec level = argSize >= 4
            ? new LevelSpecification(engine.evaluate(ast.arg4()), includeHeads)
            : new LevelSpec(0, Integer.MAX_VALUE, includeHeads);
        if (level.getFromLevel() == 0
            && engine.evalPatternMatcher(engine.evalPattern(ast.arg2())).test(arg1, engine)) {
          return F.CEmptyList;
        }
        return argSize >= 3 ? ast.arg3() : F.CMissingNotFound;
      }
      IExpr defaultValue = F.CMissingNotFound;
      try {
        if (arg1.isASTOrAssociation()) {
          final IExpr arg2 = engine.evalPattern(ast.arg2());
          if (argSize == 2) {
            final LevelSpec level = new LevelSpec(0, Integer.MAX_VALUE, includeHeads);
            position((IAST) arg1, arg2, level, engine);
            return defaultValue;
          }

          defaultValue = ast.arg3();
          if (argSize == 3) {
            final LevelSpec level = new LevelSpec(0, Integer.MAX_VALUE, includeHeads);
            position((IAST) arg1, arg2, level, engine);
            return defaultValue;
          }
          IExpr arg4 = engine.evaluate(ast.arg4());
          final LevelSpec level = new LevelSpecification(arg4, includeHeads);
          position((IAST) arg1, arg2, level, engine);
          return defaultValue;
        }
      } catch (final ResultException frex) {
        return frex.getValue();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
      setOptions(newSymbol, S.Heads, S.True);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Fold[f, x, {a, b}]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>f[f[x, a], b]</code>, and this nesting continues for lists of arbitrary length.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   */
  private static final class Fold extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (ast.isAST2()) {
          if (!arg2.isAST()) {
            // Nonatomic expression expected at position `1` in `2`.
            return Errors.printPositionMessage(S.Fold, "normal", ast, 2, engine);
          }
          if (arg2.size() <= 1) {
            // an empty IAST cannot be folded
            return F.NIL;
          }
          return F.Fold(ast.arg1(), arg2.first(), arg2.rest());
        }
        IExpr temp = engine.evaluate(ast.arg3());
        if (temp.isAST()) {
          final IAST list = (IAST) temp;
          // each step is evaluated before the next one: a nested unevaluated f(f(f(x, a), b), ...)
          // of a long list exceeds the recursion limit
          return list.foldLeft((x, y) -> engine.evaluate(F.binaryAST2(arg1, x, y)), arg2, 1);
        }
        if (!temp.isSparseArray()) {
          // Nonatomic expression expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Fold, "normal", ast, 3, engine);
        }
      } catch (final ArithmeticException e) {

      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>FoldList[f, x, {a, b}]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>{x, f[x, a], f[f[x, a], b]}</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   */
  private static final class FoldList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg2 = ast.arg2();
        if (ast.size() == 3) {
          if (!arg2.isAST()) {
            // Nonatomic expression expected at position `1` in `2`.
            return Errors.printPositionMessage(S.FoldList, "normal", ast, 2, engine);
          }
          return evaluateNestList3(ast, engine);
        } else if (ast.size() == 4) {
          if (!ast.arg3().isAST() && !ast.arg3().isSparseArray()) {
            // Nonatomic expression expected at position `1` in `2`.
            return Errors.printPositionMessage(S.FoldList, "normal", ast, 3, engine);
          }
          return evaluateNestList4(ast, engine);
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.FoldList, rex, engine);
      }
      return F.NIL;
    }

    private static IAST evaluateNestList3(final IAST ast, EvalEngine engine) {
      IExpr temp = ast.arg2();
      if (temp.isAST()) {
        IAST list = (IAST) temp;
        IExpr arg1 = ast.arg1();
        if (list.isEmpty() || list.size() == 2) {
          return list;
        }
        final IASTAppendable resultList = F.ast(list.head(), list.size());
        IExpr arg2 = list.arg1();
        list = list.rest();
        return foldLeft(arg2, list, 1, list.size(),
            (x, y) -> engine.evaluate(F.binaryAST2(arg1, x, y)), resultList);
      }
      return F.NIL;
    }

    private static IAST evaluateNestList4(final IAST ast, EvalEngine engine) {

      IExpr temp = ast.arg3();
      if (temp.isAST()) {
        final IAST list = (IAST) temp;
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (list.isEmpty()) {
          return F.unaryAST1(list.head(), arg2);
        }
        final IASTAppendable resultList = F.ast(list.head(), list.size());
        return foldLeft(arg2, list, 1, list.size(),
            (x, y) -> engine.evaluate(F.binaryAST2(arg1, x, y)), resultList);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * <code>SubstitutionSystem(rules, init, n)</code> - the states <code>0, 1, ..., n</code> of the
   * substitution system which replaces every element of a list (or every substring of a string)
   * by the rules in each step; a list element which is replaced by a list is spliced in.
   * <code>{n}</code> gives a list of the state at step <code>n</code>, <code>{{n}}</code> that state
   * alone, <code>{m, n}</code> and <code>{m, n, s}</code> the steps from <code>m</code> to
   * <code>n</code> in steps of <code>s</code>. <code>SubstitutionSystem(rules)</code> stays
   * unevaluated.
   */
  private static final class SubstitutionSystem extends AbstractFunctionEvaluator {

    /** The longest state which is computed. */
    private static final int MAX_STATE_LENGTH = 1_000_000;

    private static final String STEPS_MESSAGE =
        "Number of steps `1` should be a non-negative machine-sized integer.";

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() != 3) {
        return F.NIL;
      }
      IExpr rules = ast.arg1();
      IExpr state = ast.arg2();
      if (!(state.isString() || state.isList())
          || !(rules.isRuleAST() || (rules.isList() && ((IAST) rules).forAll(r -> r.isRuleAST())))) {
        return F.NIL;
      }
      IExpr spec = ast.arg3();
      int first;
      int last;
      int step = 1;
      boolean single = false;
      if (spec.isList1() && spec.first().isList1()) {
        // {{t}}: the state at step t only
        single = true;
        first = spec.first().first().toIntDefault();
        last = first;
      } else if (spec.isList1()) {
        // {t}: a list of the state at step t
        first = spec.first().toIntDefault();
        last = first;
      } else if (spec.isList2() || spec.isList3()) {
        // {t1, t2} and {t1, t2, dt}: the steps t1..t2
        first = spec.first().toIntDefault();
        last = spec.second().toIntDefault();
        if (spec.isList3()) {
          step = spec.get(3).toIntDefault();
        }
      } else {
        // t: the steps 0..t
        first = 0;
        last = spec.toIntDefault();
      }
      if (first < 0 || last < first || step <= 0) {
        // Number of steps `1` should be a non-negative machine-sized integer.
        return Errors.printMessage(S.SubstitutionSystem, "steps", F.list(spec), engine);
      }
      IASTAppendable result = F.ListAlloc((last - first) / step + 1);
      // with rules which give the same result for the same element every time, each distinct
      // element is replaced only once
      Map<IExpr, IExpr> replacements = isDeterministic(rules) ? new HashMap<IExpr, IExpr>() : null;
      for (int i = 0; i <= last; i++) {
        engine.checkTimeLimit();
        if (i >= first && (i - first) % step == 0) {
          result.append(state);
        }
        if (i == last) {
          break;
        }
        state = substitute(rules, state, replacements, engine);
        if (state.isNIL()) {
          return F.NIL;
        }
      }
      return single ? result.arg1() : result;
    }

    /** The heads besides numeric functions which a deterministic rule may contain. */
    private static final java.util.Set<ISymbol> DETERMINISTIC_HEADS = java.util.Set.of(S.Rule,
        S.RuleDelayed, S.List, S.Condition, S.PatternTest, S.Alternatives, S.Optional,
        S.HoldPattern, S.Equal, S.Unequal, S.Less, S.LessEqual, S.Greater, S.GreaterEqual, S.And,
        S.Or, S.Not, S.True, S.False, S.If, S.Which, S.EvenQ, S.OddQ, S.IntegerQ, S.PrimeQ, S.Join,
        S.Append, S.Prepend, S.Reverse);

    /**
     * Whether the rules replace equal elements by equal results in every step: no symbol in them
     * has a definition, and every built-in symbol is a numeric function or one of
     * {@link #DETERMINISTIC_HEADS}. A rule which calls <code>RandomChoice</code>, assigns a value or
     * calls a defined function is not.
     */
    private static boolean isDeterministic(IExpr rules) {
      return rules.isFree(x -> {
        if (!x.isSymbol()) {
          return false;
        }
        ISymbol symbol = (ISymbol) x;
        if (symbol.isBuiltInSymbol()) {
          return !symbol.hasNumericFunctionAttribute() && !DETERMINISTIC_HEADS.contains(symbol);
        }
        return symbol.hasAssignedSymbolValue() || symbol.getRulesData() != null;
      }, true);
    }

    /** The replacement of an element, or the element itself if no rule matches. */
    private static IExpr replace(IExpr rules, IExpr element, Map<IExpr, IExpr> replacements,
        EvalEngine engine) {
      IExpr replacement = replacements == null ? null : replacements.get(element);
      if (replacement == null) {
        replacement = engine.evaluate(F.Replace(element, rules));
        if (replacements != null) {
          replacements.put(element, replacement);
        }
      }
      return replacement;
    }

    /**
     * The replacements of the elements of a matrix in one step of a two-dimensional system.
     *
     * @return {@link F#NIL} if an element isn't replaced by a matrix, so that the system isn't
     *         two-dimensional
     */
    private static @AllowNIL IAST substituteMatrix(IExpr rules, IAST matrix,
        Map<IExpr, IExpr> replacements, EvalEngine engine) {
      IASTAppendable blocks = F.ListAlloc(matrix.argSize());
      for (int i = 1; i < matrix.size(); i++) {
        IAST row = (IAST) matrix.get(i);
        IASTAppendable blockRow = F.ListAlloc(row.argSize());
        for (int j = 1; j < row.size(); j++) {
          IExpr block = replace(rules, row.get(j), replacements, engine);
          if (!block.isList() || block.isMatrix() == null || row.get(j).isList()) {
            return F.NIL;
          }
          blockRow.append(block);
        }
        blocks.append(blockRow);
      }
      return blocks;
    }

    /**
     * Join the blocks of one step of a two-dimensional system.
     *
     * @return {@link F#NIL} if the matrix grows too large or if the blocks don't fit together
     */
    private static @AllowNIL IExpr joinBlocks(IAST blocks, EvalEngine engine) {
      long elements = 0;
      for (int i = 1; i < blocks.size(); i++) {
        engine.checkTimeLimit();
        IAST blockRow = (IAST) blocks.get(i);
        for (int j = 1; j < blockRow.size(); j++) {
          int[] dimension = blockRow.get(j).isMatrix();
          elements += (long) dimension[0] * dimension[1];
          if (elements > MAX_STATE_LENGTH) {
            return F.NIL;
          }
        }
      }
      IExpr next = engine.evaluate(F.unaryAST1(S.ArrayFlatten, blocks));
      return next.isList() && next.isMatrix() != null ? next : F.NIL;
    }

    /**
     * One step of the system, or {@link F#NIL} if the state grows too long or if the blocks of a
     * two-dimensional system don't fit together.
     *
     * @param replacements the replacements of the elements seen so far, or <code>null</code> if
     *        every element is replaced anew
     */
    private static @AllowNIL IExpr substitute(IExpr rules, IExpr state,
        Map<IExpr, IExpr> replacements, EvalEngine engine) {
      if (state.isString()) {
        IExpr next = engine.evaluate(F.binaryAST2(S.StringReplace, state, rules));
        if (!next.isString() || next.toString().length() > MAX_STATE_LENGTH) {
          return F.NIL;
        }
        return next;
      }
      IAST list = (IAST) state;
      if (list.isMatrix() != null) {
        IAST blocks = substituteMatrix(rules, list, replacements, engine);
        if (blocks.isPresent()) {
          return joinBlocks(blocks, engine);
        }
      }
      IASTAppendable next = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        IExpr element = replace(rules, list.get(i), replacements, engine);
        if (element.isList()) {
          next.appendArgs((IAST) element);
        } else {
          next.append(element);
        }
        if (next.argSize() > MAX_STATE_LENGTH) {
          return F.NIL;
        }
      }
      return next;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // SubstitutionSystem(rules) alone names the system, as RulePlot takes it
      return ast.argSize() == 1 ? ARGS_1_1 : ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "steps", F.stringx(STEPS_MESSAGE));
      super.setUp(newSymbol);
    }
  }

  /**
   * <code>TakeDrop(list, spec)</code> - the pair <code>{Take(list, spec), Drop(list, spec)}</code>.
   */
  /**
   * <code>SubsetMap(f, expr, positions)</code> applies <code>f</code> to the parts of
   * <code>expr</code> at <code>positions</code> and puts the elements of the result back at these
   * positions. <code>SubsetMap(f, positions)(expr)</code> is the operator form.
   *
   * <p>
   * The parts are taken with <code>Part</code>: a list of integers names positions on the first
   * level, a span its range, a list of other specifications (such as <code>{All, 2}</code>) one
   * specification for each level. A list of lists names the positions themselves, as
   * <code>Extract</code> takes them.
   */
  private static final class SubsetMap extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST call = ast;
      if (ast.head().isAST(S.SubsetMap, 3)) {
        if (!ast.isAST1()) {
          return F.NIL;
        }
        IAST head = (IAST) ast.head();
        call = F.ternaryAST3(S.SubsetMap, head.arg1(), ast.arg1(), head.arg2());
        IExpr result = evaluateSubsetMap(call, engine);
        return result.isPresent() ? result : call;
      }
      if (!ast.head().equals(S.SubsetMap)) {
        return F.NIL;
      }
      if (ast.argSize() < 2 || ast.argSize() > 3) {
        return Errors.printArgMessage(ast, ARGS_2_3, engine);
      }
      if (ast.isAST2()) {
        // the operator form waits for its argument
        return F.NIL;
      }
      return evaluateSubsetMap(call, engine);
    }

    private static @AllowNIL IExpr evaluateSubsetMap(final IAST ast, EvalEngine engine) {
      final IExpr function = ast.arg1();
      final IExpr expr = ast.arg2();
      final IExpr spec = ast.arg3();
      if (expr instanceof SparseArrayExpr) {
        return subsetMapSparse(ast, (SparseArrayExpr) expr, engine);
      }
      if (!expr.isAST() || expr.isAssociation()) {
        return F.NIL;
      }
      final IExpr parts;
      final IExpr labels;
      if (spec.isListOfLists() && spec.argSize() > 0) {
        // explicit positions
        parts = engine.evaluate(F.Extract(expr, spec));
        if (parts.isAST(S.Extract)) {
          return F.NIL;
        }
        labels = ((IAST) spec).map(position -> F.Hold(position), 1);
      } else {
        // one Part specification for each level; a list of integers is one specification
        final IAST levels =
            spec.isList() && !((IAST) spec).forAll(x -> x.isInteger()) ? (IAST) spec
                : F.list(spec);
        if (levels.argSize() == 0) {
          return F.NIL;
        }
        IASTAppendable part = F.ast(S.Part, levels.argSize() + 1);
        part.append(expr);
        part.appendArgs(levels);
        parts = engine.evaluate(part);
        if (parts.isAST(S.Part)) {
          return F.NIL;
        }
        IASTAppendable labelPart = F.ast(S.Part, levels.argSize() + 1);
        labelPart.append(positionLabels(expr, levels.argSize(), F.CEmptyList));
        labelPart.appendArgs(levels);
        labels = engine.evalQuiet(labelPart);
        if (labels.isAST(S.Part)) {
          return F.NIL;
        }
      }
      final IExpr mapped = engine.evaluate(F.unaryAST1(function, parts));
      final List<IAST> positions = new ArrayList<IAST>();
      final List<IExpr> values = new ArrayList<IExpr>();
      if (!collectAssignments(labels, mapped, positions, values)) {
        // The function `1` does not give a list of the same length when applied to list `2`.
        return Errors.printMessage(S.SubsetMap, "newls", F.list(function, parts), engine);
      }
      IExpr result = expr;
      for (int i = 0; i < positions.size(); i++) {
        result = setPart(result, positions.get(i), 1, values.get(i));
        if (result.isNIL()) {
          return F.NIL;
        }
      }
      return result;
    }

    /**
     * Change parts of a sparse array. The result is a sparse array with the same default value, or
     * a list if a new value doesn't fit into it.
     */
    private static @AllowNIL IExpr subsetMapSparse(IAST ast, SparseArrayExpr array,
        EvalEngine engine) {
      final int[][] positions = literalPositions(array, ast.arg3());
      if (positions != null) {
        final IExpr mapped = engine.evaluate(F.unaryAST1(ast.arg1(),
            F.mapRange(0, positions.length, i -> array.getPart(positions[i])))).normal(false);
        if (mapped.isList() && mapped.argSize() == positions.length) {
          final IExpr[] values = new IExpr[positions.length];
          for (int i = 0; i < values.length; i++) {
            values[i] = ((IAST) mapped).get(i + 1);
          }
          final SparseArrayExpr result = array.replaceParts(positions, values);
          if (result != null) {
            return result;
          }
        }
      }
      final IExpr result = SparseArrayExpr.evalNormal(ast, false, engine);
      final SparseArrayExpr sparse = result.isList()
          ? SparseArrayExpr.newDenseList((IAST) result, array.getDefaultValue())
          : null;
      return sparse != null ? sparse : result;
    }

    /**
     * The positions of a list of integers or of a list of positions in a sparse array.
     *
     * @return <code>null</code> for another specification
     */
    private static int[][] literalPositions(SparseArrayExpr array, IExpr spec) {
      if (!spec.isList() || spec.argSize() == 0) {
        return null;
      }
      final boolean several = spec.isListOfLists();
      final int[][] result = new int[spec.argSize()][];
      for (int i = 0; i < result.length; i++) {
        final IExpr position = ((IAST) spec).get(i + 1);
        final int[] literal = several || position.isInteger() ? literalPosition(position) : null;
        result[i] = literal == null ? null : array.resolvePositions(literal);
        if (result[i] == null) {
          return null;
        }
      }
      return result;
    }

    /**
     * A copy of <code>expr</code> whose parts at level <code>depth</code> are replaced by
     * <code>Hold(position)</code>.
     */
    private static IExpr positionLabels(IExpr expr, int depth, IAST position) {
      if (depth == 0) {
        return F.Hold(position);
      }
      if (!expr.isAST() || expr.isAssociation()) {
        return expr;
      }
      IAST ast = (IAST) expr;
      IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (int i = 1; i < ast.size(); i++) {
        result.append(positionLabels(ast.get(i), depth - 1, position.appendClone(F.ZZ(i))));
      }
      return result;
    }

    /**
     * Pair the positions in <code>labels</code> with the parts of <code>mapped</code> which have
     * the same place in it.
     *
     * @return <code>false</code> if <code>mapped</code> doesn't have the shape of
     *         <code>labels</code>
     */
    private static boolean collectAssignments(IExpr labels, IExpr mapped, List<IAST> positions,
        List<IExpr> values) {
      if (labels.isAST(S.Hold, 2)) {
        positions.add((IAST) labels.first());
        values.add(mapped);
        return true;
      }
      if (!labels.isList() || !mapped.isList() || labels.argSize() != mapped.argSize()) {
        return false;
      }
      for (int i = 1; i < labels.size(); i++) {
        if (!collectAssignments(((IAST) labels).get(i), ((IAST) mapped).get(i), positions,
            values)) {
          return false;
        }
      }
      return true;
    }

    /** A copy of <code>expr</code> with <code>value</code> at <code>position</code>. */
    private static @AllowNIL IExpr setPart(IExpr expr, IAST position, int index, IExpr value) {
      if (index >= position.size()) {
        return value;
      }
      if (!expr.isAST()) {
        return F.NIL;
      }
      IAST ast = (IAST) expr;
      int i = position.get(index).toIntDefault();
      if (i < 0) {
        i = ast.size() + i;
      }
      if (i <= 0 || i >= ast.size()) {
        return F.NIL;
      }
      IExpr part = setPart(ast.get(i), position, index + 1, value);
      return part.isPresent() ? ast.setAtCopy(i, part) : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the operator form SubsetMap(f, positions)(expr) puts expr in the middle, which the
      // generic operator forms don't do: the arguments are checked in evaluate()
      return null;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.PROTECTED, Attribute.READPROTECTED);
    }
  }

  private static final class TakeDrop extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      final IExpr take;
      if (arg1.isASTOrAssociation()) {
        // a specification which doesn't fit is reported for this function, not for the two it is
        // made of
        take = engine.evalQuiet(F.Take(arg1, ast.arg2()));
        if (take.isAST(S.Take)) {
          // Invalid sequence specification `1` for an expression of length `2`.
          return Errors.printMessage(S.TakeDrop, "iseq",
              F.list(ast.arg2(), F.ZZ(arg1.argSize())), engine);
        }
      } else {
        take = engine.evaluate(F.Take(arg1, ast.arg2()));
        if (take.isAST(S.Take)) {
          return F.NIL;
        }
      }
      IExpr drop = engine.evaluate(F.Drop(ast.arg1(), ast.arg2()));
      if (drop.isAST(S.Drop)) {
        return F.NIL;
      }
      return F.list(take, drop);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>FoldPairList(f, y0, list)</code> applies <code>f</code> to the state and the next element
   * of <code>list</code>; the result <code>{x, y}</code> contributes <code>x</code> to the output
   * and <code>y</code> becomes the new state. <code>FoldPairList(f, y0, list, g)</code> outputs
   * <code>g({x, y})</code> instead. The output keeps the head of <code>list</code>.
   */
  private static final class FoldPairList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg3 = ast.arg3();
      if (!arg3.isAST()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(S.FoldPairList, "normal", ast, 3, engine);
      }
      final IAST list = (IAST) arg3;
      final IExpr function = ast.arg1();
      final IExpr output = ast.isAST(S.FoldPairList, 5) ? ast.arg4() : S.First;
      IExpr state = ast.arg2();
      final IASTAppendable result = F.ast(list.head(), list.argSize());
      for (int i = 1; i < list.size(); i++) {
        engine.checkTimeLimit();
        IExpr pair = engine.evaluate(F.binaryAST2(function, state, list.get(i)));
        if (!pair.isList() || pair.argSize() < 2) {
          return F.NIL;
        }
        result.append(engine.evaluate(F.unaryAST1(output, pair)));
        state = pair.second();
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Gather(list, test)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gathers leaves of <code>list</code> into sub lists of items that are the same according to
   * <code>test</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Gather(list)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gathers leaves of <code>list</code> into sub lists of items that are the same.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The order of the items inside the sub lists is the same as in the original list.
   *
   * <pre>
   * <code>&gt;&gt; Gather({1, 7, 3, 7, 2, 3, 9})
   * {{1},{7,7},{3,3},{2},{9}}
   *
   * &gt;&gt; Gather({1/3, 2/6, 1/9})
   * {{1/3,1/3},{1/9}}
   * </code>
   * </pre>
   */
  private static final class Gather extends AbstractEvaluator {

    /**
     * Gather the elements into groups. An element belongs to the first group for whose first
     * element <code>sameTest</code> is <code>True</code>; the test needs no relation to the order
     * of the elements, as <code>Abs(#1)==Abs(#2)&amp;</code> has none.
     */
    private static IAST gather(IAST list, BiPredicate<IExpr, IExpr> sameTest, EvalEngine engine) {
      final List<IASTAppendable> groups = new ArrayList<IASTAppendable>();
      for (int i = 1; i < list.size(); i++) {
        engine.checkTimeLimit();
        final IExpr element = list.get(i);
        IASTAppendable group = null;
        for (IASTAppendable candidate : groups) {
          if (sameTest.test(candidate.arg1(), element)) {
            group = candidate;
            break;
          }
        }
        if (group == null) {
          group = F.ListAlloc();
          groups.add(group);
        }
        group.append(element);
      }
      return F.mapRange(0, groups.size(), groups::get);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int size = ast.size();
      if (ast.arg1().isAST() && !ast.arg1().isDirectedInfinity()) {
        IAST arg1AST = (IAST) ast.arg1();
        if (size > 2 && ast.arg2() != S.SameQ) {
          final BiPredicate<IExpr, IExpr> sameTest = Predicates.isBinaryTrue(ast.arg2());
          return ast.arg2() == S.Equal ? EqualGroups.gather(arg1AST, sameTest, engine)
              : gather(arg1AST, sameTest, engine);
        }
        SameQGroups groups = new SameQGroups(arg1AST.size());
        for (int i = 1; i < arg1AST.size(); i++) {
          groups.add(arg1AST.get(i), arg1AST.get(i));
        }
        return groups.result;
      }
      if (ast.arg1().isSparseArray()) {
        return F.NIL;
      }
      // List expected at position `1` in `2`.
      return Errors.printMessage(S.Gather, "list", F.List(F.C1, ast), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>GatherBy(list, f)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gathers leaves of <code>list</code> into sub lists of items whose image under <code>f</code>
   * identical.
   *
   * </blockquote>
   *
   * <pre>
   * <code>GatherBy(list, {f, g,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gathers leaves of <code>list</code> into sub lists of items whose image under <code>f</code>
   * identical. Then, gathers these sub lists again into sub sub lists, that are identical under
   * <code>g</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; GatherBy({{1, 3}, {2, 2}, {1, 1}}, Total)
   * {{{1,3},{2,2}},{{1,1}}}
   *
   * &gt;&gt; GatherBy({&quot;xy&quot;, &quot;abc&quot;, &quot;ab&quot;}, StringLength)
   * {{xy,ab},{abc}}
   *
   * &gt;&gt; GatherBy({{2, 0}, {1, 5}, {1, 0}}, Last)
   * {{{2,0},{1,0}},{{1,5}}}
   *
   * &gt;&gt; GatherBy({{1, 2}, {2, 1}, {3, 5}, {5, 1}, {2, 2, 2}}, {Total, Length})
   * {{{{1,2},{2,1}}},{{{3,5}}},{{{5,1}},{{2,2,2}}}}
   * </code>
   * </pre>
   */
  private static final class GatherBy extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
      }
      IAST list1 = (IAST) ast.arg1();
      if (ast.isAST1()) {
        return F.GatherBy(list1, S.Identity);
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isList()) {
        final IAST list2 = (IAST) arg2;
        final int size2 = list2.argSize();
        switch (size2) {
          case 0:
            return F.GatherBy(ast.arg1(), S.Identity);
          case 1:
            return F.GatherBy(ast.arg1(), list2.arg1());
          case 2:
            return F.Map(F.Function(F.GatherBy(F.Slot1, list2.arg2())),
                F.GatherBy(list1, list2.arg1()));
        }
        IAST r = list2.copyUntil(size2);
        IExpr f = list2.last();
        // GatherBy(l_, {r__, f_}) := Map(GatherBy(#, f)&, GatherBy(l, {r}), {Length({r})})
        return F.Map(F.Function(F.GatherBy(F.Slot1, f)), F.GatherBy(list1, r),
            F.list(F.ZZ(r.argSize())));
      }
      SameQGroups groups = new SameQGroups(F.allocMin8(list1.size()));
      for (int i = 1; i < list1.size(); i++) {
        IExpr list1Element = list1.get(i);
        groups.add(engine.evaluate(F.unaryAST1(arg2, list1Element)), list1Element);
      }
      return groups.result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /** A column name or a list of them, which is a dataset's own way of naming what to group on. */
  /**
   * The sorted list of the distinct elements of <code>arg1</code>, as returned by the one-argument
   * forms of <code>Intersection</code> and <code>Union</code>.
   *
   * @param arg1 the single argument
   * @param sameTest the comparator which identifies equal elements
   * @return {@link F#NIL} if <code>arg1</code> is no list or association
   */
  private static @AllowNIL IExpr sortedUnion1(IExpr arg1, IExpr sameTestOption,
      SameTestComparator sameTest) {
    if (arg1.isDirectedInfinity()) {
      // an infinite quantity is no collection of its direction
      return arg1;
    }
    if (arg1.isASTOrAssociation()) {
      IAST sorted = EvalAttributes.copySort((IAST) arg1);
      // the elements of f(3,1,2) keep their head f; built-in data like Quantity or SeriesData
      // give a list
      final IExpr head =
          arg1.isAST() && !arg1.isAssociation() && !arg1.head().isBuiltInSymbol() ? arg1.head()
              : S.List;
      if (sameTestOption != S.Automatic) {
        return firstOfEachClass(head, sorted, sameTest);
      }
      Set<IExpr> set = sorted.asSortedSet(sameTest);
      if (set != null) {
        IASTAppendable result = F.ast(head, set.size());
        set.forEach(result::append);
        return result;
      }
    }
    return F.NIL;
  }

  /**
   * The elements of <code>sorted</code> which are not the same as an element before them under
   * <code>sameTest</code>. Each element is compared with every element kept so far: a sorted set
   * would compare it only with its neighbours in the order, which loses the classes of a test
   * like <code>Mod(#1-#2,3)==0&amp;</code> whose equal elements are not next to each other.
   *
   * @param head the head of the result
   * @param sorted the elements in canonical order
   * @param sameTest the test of the <code>SameTest</code> option
   * @return the first element of each class
   */
  private static IASTMutable firstOfEachClass(IExpr head, IAST sorted,
      SameTestComparator sameTest) {
    IASTAppendable result = F.ast(head, sorted.argSize());
    for (int i = 1; i < sorted.size(); i++) {
      final IExpr element = sorted.get(i);
      if (!result.exists(kept -> sameTest.isSame(kept, element))) {
        result.append(element);
      }
    }
    return result;
  }

  private static boolean isColumnSpecification(IExpr expr) {
    return expr.isString() || (expr.isList() && ((IAST) expr).forAll(x -> x.isString()));
  }

  private static final class GroupBy extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows - but only when the
      // grouping key is a function. A string names a *column*, and grouping a dataset on one of
      // its columns is something only matheclipse-dataset can do, through dataset[GroupBy[name]];
      // taking the rows here would hand that name over as a function of a row instead
      if (ast.size() >= 3 && !isColumnSpecification(ast.arg2())) {
        IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
        if (onRows.isPresent()) {
          return onRows;
        }
      }
      if (ast.size() >= 3) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        IAST list2 = arg2.makeList();
        if (list2.isEmptyList()) {
          return arg1;
        }

        if (arg1.isListOrAssociation()) {
          return recurseGroupBy((IAST) arg1, list2, 1, ast, engine);
        } else if (arg1.isDataset()) {
          List<String> listOfStrings = Convert.toStringList(arg2);
          if (listOfStrings != null) {
            return ((IASTDataset) arg1).groupBy(listOfStrings);
          }
        }
      }
      return F.NIL;
    }

    /**
     * @param list first argument of GroupBy
     * @param listOfHeads second argument of GroupBy
     * @param positionOfHeads the current position in <code>listOfHeads</code>
     * @param ast
     * @param engine
     * @return
     */
    private @AllowNIL IExpr recurseGroupBy(IAST list, IAST listOfHeads, int positionOfHeads, IAST ast,
        EvalEngine engine) {
      IExpr arg = listOfHeads.get(positionOfHeads);
      IExpr rule;
      IExpr first = arg;
      IExpr last = F.NIL;
      if (arg.isRuleAST()) {
        first = arg.first();
        last = arg.second();
      }

      // the groups are in the order of their first elements
      Map<IExpr, IASTAppendable> map = new LinkedHashMap<IExpr, IASTAppendable>();
      for (int i = 1; i < list.size(); i++) {
        arg = list.get(i);
        rule = list.getRule(i);
        IExpr group = engine.evaluate(F.unaryAST1(first, arg));
        IASTAppendable rhs = map.get(group);
        if (rhs == null) {
          rhs = list.copyHead(F.allocMin32(list));
          map.put(group, rhs);
        }
        if (last.isPresent()) {
          IExpr temp = engine.evaluate(F.unaryAST1(last, arg));
          if (rhs.isAssociation() || rhs.head() == S.Association) {
            rhs.appendRule(F.Rule(rule.first(), temp));
          } else {
            rhs.append(temp);
          }
        } else {
          rhs.appendRule(rule);
        }
      }

      positionOfHeads++;
      IAssociation result = F.assoc();
      IExpr reduce = (ast.isAST3() && positionOfHeads >= listOfHeads.size()) ? ast.arg3() : F.NIL;
      for (Map.Entry<IExpr, IASTAppendable> entry : map.entrySet()) {
        IExpr temp;
        if (reduce.isPresent()) {
          temp = engine.evaluate(F.unaryAST1(reduce, entry.getValue()));
        } else {
          temp = engine.evaluate(entry.getValue());
        }

        if (positionOfHeads < listOfHeads.size()) {
          // recurse with next argument in listOfHeads
          if (temp.isListOrAssociation()) {
            temp = recurseGroupBy((IAST) temp, listOfHeads, positionOfHeads, ast, engine);
            if (temp.isPresent()) {
              result.appendRule(F.Rule(entry.getKey(), temp));
              continue;
            }
          }
          return F.NIL;
        }

        result.appendRule(F.Rule(entry.getKey(), temp));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * Intersection(set1, set2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the intersection set from <code>set1</code> and <code>set2</code> &hellip;.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Intersection_(set_theory)">Wikipedia - Intersection
   * (set theory)</a>
   * </ul>
   */
  private static final class Intersection extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize > 0) {
        final BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(option[0], engine);
        SameTestComparator sameTest = new Comparators.SameTestComparator(test);
        if (argSize == 1) {
          return sortedUnion1(ast.arg1(), option[0], sameTest);
        }

        if (ast.arg1().isASTOrAssociation()) {
          IAST result = ((IAST) ast.arg1());
          if (ast.exists(x -> !x.isASTOrAssociation(), 2)) {
            return F.NIL;
          }
          IExpr head1 = result.head();
          for (int i = 2; i < argSize + 1; i++) {
            IAST expr = (IAST) ast.get(i);
            if (!expr.head().equals(head1)) {
              // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
              return Errors.printMessage(S.Intersection, "heads2",
                  F.List(expr.head(), head1, F.ZZ(i), F.C1), engine);
            }

            if (option[0] == S.Automatic) {
              result = intersection(head1, result, expr);
            } else {
              result = intersection(head1, result, expr, sameTest);
            }
          }
          if (result.size() > 2) {
            EvalAttributes.sort((IASTMutable) result, Comparators.CANONICAL_COMPARATOR);
          }
          return result;
        }
      }
      return F.NIL;
    }



    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }
  }

  private static class Insert extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      if (ast.isAST3()) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        IExpr arg3 = ast.arg3();

        if (arg1.isAssociation() && arg3.isList() && arg3.argSize() >= 2
            && !arg3.first().isInteger() && ((IAssociation) arg1).isKey(arg3.first())) {
          // a position {key, i, ...} inserts into the value of the key
          IAssociation assoc = (IAssociation) arg1;
          IExpr key = arg3.first();
          IExpr value = engine.evaluate(F.Insert(assoc.getValue(key), arg2, arg3.rest()));
          if (value.isAST(S.Insert)) {
            return F.NIL;
          }
          IAssociation result = assoc.copy();
          result.appendRule(F.Rule(key, value));
          return result;
        }
        if (arg1.isASTOrAssociation()) {
          IAST ast1 = (IAST) arg1;
          return applyAtPositions(ast, ast1, arg3, true, true,
              positions -> InsertPositions.insertListOfPositions(ast1, arg2, positions),
              position -> InsertPositions.insertPositions(ast1, arg2, position), engine);
        }
        if (arg1 instanceof SparseArrayExpr) {
          final SparseArrayExpr array = (SparseArrayExpr) arg1;
          final int[] parts = Delete.partPositions(array, arg3, true);
          final SparseArrayExpr result = parts == null ? null : array.insertParts(arg2, parts);
          return result != null ? result : SparseArrayExpr.evalNormal(ast, false, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }
  }

  /**
   *
   *
   * <pre>
   * Join(l1, l2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * concatenates the lists <code>l1</code> and <code>l2</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>Join</code> concatenates lists:
   *
   * <pre>
   * &gt;&gt; Join({a, b}, {c, d, e})
   * {a,b,c,d,e}
   *
   * &gt;&gt; Join({{a, b}, {c, d}}, {{1, 2}, {3, 4}})
   * {{a,b},{c,d},{1,2},{3,4}}
   * </pre>
   *
   * <p>
   * The concatenated expressions may have any head:
   *
   * <pre>
   * &gt;&gt; Join(a + b, c + d, e + f)
   * a+b+c+d+e+f
   * </pre>
   *
   * <p>
   * However, it must be the same for all expressions:
   *
   * <pre>
   * &gt;&gt; Join(a + b, c * d)
   * Join(a+b,c*d)
   *
   * &gt;&gt; Join(x, y)
   * Join(x,y)
   *
   * &gt;&gt; Join(x + y, z)
   * Join(x+y,z)
   *
   * &gt;&gt; Join(x + y, y * z, a)
   * Join(x + y, y z, a)
   *
   * &gt;&gt; Join(x, y + z, y * z)
   * Join(x,y+z,y*z)
   * </pre>
   */
  private static final class Join extends AbstractFunctionEvaluator {

    /**
     * The arguments without the empty lists among them, or {@link F#NIL} when there are none to
     * remove and when removing them would change nothing. An association joined with an empty list
     * is the association, and two lists joined with one are still two lists.
     */
    private static IAST removeEmptyLists(IAST ast) {
      boolean hasEmptyList = false;
      boolean hasAssociation = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isList() && arg.isAST0() && !arg.isAssociation()) {
          hasEmptyList = true;
        } else if (arg.isAssociation()) {
          hasAssociation = true;
        }
      }
      if (!hasEmptyList || !hasAssociation) {
        return F.NIL;
      }
      IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (!(arg.isList() && arg.isAST0() && !arg.isAssociation())) {
          result.append(arg);
        }
      }
      return result;
    }


    /**
     * Byte arrays join into a byte array, the way lists join into a list. Reassembling a request
     * that arrived in several packets is written as <code>Join @@ pieces</code>.
     */
    private static @AllowNIL IExpr joinByteArrays(IAST ast) {
      if (ast.argSize() == 0) {
        return F.NIL;
      }
      for (int i = 1; i < ast.size(); i++) {
        if (!(ast.get(i) instanceof ByteArrayExpr)) {
          return F.NIL;
        }
      }
      java.io.ByteArrayOutputStream joined = new java.io.ByteArrayOutputStream();
      for (int i = 1; i < ast.size(); i++) {
        byte[] bytes = ((ByteArrayExpr) ast.get(i)).toData();
        joined.write(bytes, 0, bytes.length);
      }
      return ByteArrayExpr.newInstance(joined.toByteArray());
    }

    /**
     * Join the lists <code>arrays</code> at the given level: the elements at the positions of the
     * levels above have to be joined.
     *
     * @return {@link F#NIL} if the lists have different heads above the level
     */
    private static @AllowNIL IExpr joinAtLevel(IAST arrays, int level, EvalEngine engine) {
      if (level == 1) {
        return engine.evaluate(arrays.setAtCopy(0, S.Join));
      }
      IExpr first = arrays.arg1();
      if (!arrays.forAll(x -> x.isAST() && !x.isAssociation() && x.head().equals(first.head()))) {
        return F.NIL;
      }
      int argSize = 0;
      for (IExpr array : arrays) {
        argSize = Math.max(argSize, array.argSize());
      }
      IASTAppendable result = F.ast(first.head(), argSize);
      for (int i = 1; i <= argSize; i++) {
        final int position = i;
        // a shorter array has no element to join at the last positions
        IExpr joined = joinAtLevel(
            arrays.select(x -> position < x.size()).map(x -> ((IAST) x).get(position), 1),
            level - 1, engine);
        if (joined.isNIL()) {
          return F.NIL;
        }
        result.append(joined);
      }
      return result;
    }

    /**
     * <code>Join(array1, array2, ..., level)</code>; the result is a sparse array if all the
     * arrays are sparse arrays with the same default value.
     */
    private static @AllowNIL IExpr joinArrays(IAST ast, int level, EvalEngine engine) {
      IAST arrays = ast.most();
      if (arrays.forAll(x -> x instanceof SparseArrayExpr)) {
        final java.util.List<SparseArrayExpr> sparseArrays = new java.util.ArrayList<>();
        arrays.forEach(x -> sparseArrays.add((SparseArrayExpr) x));
        final SparseArrayExpr joinedArray = SparseArrayExpr.join(sparseArrays, level);
        if (joinedArray != null) {
          return joinedArray;
        }
        final IExpr defaultValue = sparseArrays.get(0).getDefaultValue();
        if (!sparseArrays.stream().allMatch(x -> x.getDefaultValue().equals(defaultValue))) {
          // there is no common default value for the result
          return F.NIL;
        }
      }
      boolean sparse = arrays.forAll(x -> x.isSparseArray() && ((ISparseArray) x).getDefaultValue()
          .equals(((ISparseArray) ast.arg1()).getDefaultValue()));
      IExpr joined = joinAtLevel(F.mapList(arrays, x -> x.isSparseArray() ? x.normal(false) : x), level, engine);
      if (joined.isNIL()) {
        // incompatible elements in `1` cannot be joined.
        return Errors.printMessage(ast.topHead(), "incpt", F.list(ast), engine);
      }
      if (sparse && joined.isList()) {
        return SparseArrayExpr.newDenseList((IAST) joined,
            ((ISparseArray) ast.arg1()).getDefaultValue());
      }
      return joined;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.CEmptyList;
      }
      IExpr bytes = joinByteArrays(ast);
      if (bytes.isPresent()) {
        return bytes;
      }
      if (ast.argSize() > 2 && ast.last().isInteger() && ast.last().toIntDefault() > 0
          && ast.most().forAll(x -> x.isAST() || x.isSparseArray())) {
        return joinArrays(ast, ast.last().toIntDefault(), engine);
      }
      // Join takes several, so every one of them is unwrapped, and a Dataset first argument makes
      // the result one - see IASTDataset#onDatasetRows
      boolean anyDataset = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr rows = IASTDataset.normalizeDataset(ast.get(i));
        if (rows != ast.get(i)) {
          anyDataset = true;
          ast = ast.setAtCopy(i, rows);
        }
      }
      if (anyDataset) {
        return IASTDataset.restoreDataset(engine.evaluate(ast));
      }
      if (ast.exists(IExpr::isNumericArray)) {
        // numeric arrays join into a numeric array of the type of the first one
        return NumericArrayExpr.evalNormal(ast, true, engine);
      }
      int index = ast.indexOf(x -> x.isAtom() && !x.isAssociation() && !x.isSparseArray());
      if (index > 0) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "normal", ast, index, engine);
      }
      if (ast.size() == 2) {
        return ast.arg1();
      }

      // An empty list contributes nothing and joins with anything, associations included:
      // Join[<|…|>, {}] is the association. A package builds a list of what it found and joins it
      // in, and there is nothing incompatible about having found nothing.
      IAST withoutEmptyLists = removeEmptyLists(ast);
      if (withoutEmptyLists.isPresent()) {
        if (withoutEmptyLists.argSize() == 0) {
          return F.CEmptyList;
        }
        if (withoutEmptyLists.argSize() == 1) {
          return withoutEmptyLists.arg1();
        }
        if (!ast.exists(IExpr::isSparseArray)) {
          // the positions of the message count the empty lists too
          int first = 0;
          for (int i = 1; i < ast.size(); i++) {
            IExpr arg = ast.get(i);
            if (arg.isEmptyList()) {
              continue;
            }
            if (first == 0) {
              first = i;
            } else if (!arg.head().equals(ast.get(first).head())) {
              // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
              return Errors.printMessage(ast.topHead(), "heads",
                  F.List(ast.get(first).head(), arg.head(), F.ZZ(first), F.ZZ(i)), engine);
            }
          }
        }
        return evaluate(withoutEmptyLists, engine);
      }

      int astSize = ast.size();
      int size = 0;
      IExpr head = null;
      IAST temp;
      boolean isAssociation = false;
      boolean isSparseArray = false;
      boolean useNormal = false;
      int headPosition = 0;
      int sparsePosition = 0;
      for (int i = 1; i < astSize; i++) {
        IExpr arg = ast.get(i);
        if (arg.isSparseArray()) {
          isSparseArray = true;
          if (sparsePosition == 0) {
            sparsePosition = i;
          }
          if (head != null && head != S.List) {
            // a sparse array joins with lists only, not with f(...) or a failed SparseArray(...)
            // construction
            // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
            return Errors.printMessage(ast.topHead(), "heads",
                F.List(head, S.SparseArray, F.ZZ(headPosition), F.ZZ(i)), engine);
          }
          if (head == S.List || useNormal) {
            useNormal = true;
            continue;
          }
          if (i > 1 && !isSparseArray) {
            // incompatible elements in `1` cannot be joined.
            return Errors.printMessage(ast.topHead(), "incpt", F.list(ast), engine);
          }
          continue;
        }

        useNormal = true;
        temp = (IAST) arg;
        size += temp.argSize();
        if (isSparseArray && !temp.isList()) {
          // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
          return Errors.printMessage(ast.topHead(), "heads",
              F.List(S.SparseArray, temp.head(), F.ZZ(sparsePosition), F.ZZ(i)), engine);
        }
        if (head == null) {
          headPosition = i;
          head = temp.head();
          isAssociation = temp.isAssociation();
        } else {
          if (!head.equals(temp.head())) {
            // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
            return Errors.printMessage(ast.topHead(), "heads",
                F.List(head, temp.head(), F.ZZ(headPosition), F.ZZ(i)), engine);
          }
          if (temp.isAssociation() != isAssociation) {
            // incompatible elements in `1` cannot be joined.
            return Errors.printMessage(ast.topHead(), "incpt", F.list(ast), engine);
          }
        }
      }
      if (isAssociation) {
        if (isSparseArray) {
          // incompatible elements in `1` cannot be joined.
          return Errors.printMessage(ast.topHead(), "incpt", F.list(ast), engine);
        }
        final IAssociation result = F.assoc(F.CEmptyList);
        for (int i = 1; i < ast.size(); i++) {
          IExpr arg = ast.get(i);
          result.appendRules((IAST) arg);
        }
        return result;
      }
      if (isSparseArray && !useNormal) {
        ISparseArray result = (ISparseArray) ast.arg1();
        int[] dim1 = result.getDimension();
        IExpr defaultValue1 = result.getDefaultValue();
        for (int i = 2; i < ast.size(); i++) {
          ISparseArray arg = (ISparseArray) ast.get(i);
          int[] dim = arg.getDimension();
          if (dim.length != dim1.length) {
            return F.NIL;
          }
          // the arrays are joined along their first dimension: vectors of any length, matrices
          // with rows of the same length
          for (int j = 1; j < dim.length; j++) {
            if (dim[j] != dim1[j]) {
              return F.NIL;
            }
          }
          if (!defaultValue1.equals(arg.getDefaultValue())) {
            return F.NIL;
          }
        }
        for (int i = 2; i < ast.size(); i++) {
          ISparseArray arg = (ISparseArray) ast.get(i);
          result = result.join(arg);
        }
        return result;
      }
      final IASTAppendable result = F.ast(head, size);
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isSparseArray()) {
          if (useNormal) {
            arg = arg.normal(false);
          }
        }
        result.appendArgs((IAST) arg);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // Join() is the empty list
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
    }
  }

  /**
   *
   *
   * <pre>
   * Last(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the last element in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>Last(expr)</code> is equivalent to <code>expr[[-1]]</code>.
   *
   * <pre>
   * &gt;&gt; Last({a, b, c})
   * c
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.
   *
   * <pre>
   * &gt;&gt; Last(x)
   * Last(x)
   * </pre>
   */
  private static final class Last extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(ast.arg1());
      IExpr last = arg1.size() > 1 ? arg1.last() : F.NIL;
      if (last.isPresent()) {
        return last;
      }
      if (ast.isAST2()) {
        // default value
        return ast.arg2();
      }
      if (arg1.size() == 1) {
        // `1` has zero length and no last element.
        // CPD-OFF sibling list functions with their own argument checks
        return Errors.printMessage(ast.topHead(), "nolast", F.list(ast.arg1()), engine);
      }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
    }
  }

  /**
  // CPD-ON
   *
   *
   * <pre>
   * Length(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the number of leaves in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Length of a list:
   *
   * <pre>
   * &gt;&gt; Length({1, 2, 3})
   * 3
   * </pre>
   *
   * <p>
   * 'Length' operates on the 'FullForm' of expressions:
   *
   * <pre>
   * &gt;&gt; Length(Exp(x))
   * 2
   *
   * &gt;&gt; FullForm(Exp(x))
   * Power(E, x)
   * </pre>
   *
   * <p>
   * The length of atoms is 0:
   *
   * <pre>
   * &gt;&gt; Length(a)
   * 0
   * </pre>
   *
   * <p>
   * Note that rational and complex numbers are atoms, although their 'FullForm' might suggest the
   * opposite:
   *
   * <pre>
   * &gt;&gt; Length(1/3)
   * 0
   *
   * &gt;&gt; FullForm(1/3)
   * Rational(1, 3)
   * </pre>
   */
  private static final class Length extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1 instanceof IPatternObject) {
        // a pattern object is an atom, count the elements of its FullForm structure
        arg1 = ((IPatternObject) arg1).toFullFormAST();
      }
      // a QuantityArray is as long as the array it stands for, not as its two arguments
      arg1 = QuantityFunctions.normalizeQuantityArray(arg1);
      if (arg1.isAST(S.Tabular, 2)) {
        // a table is as long as its columns
        IAST dimensions = TabularFunctions.dimensions(arg1);
        if (dimensions.isPresent()) {
          return dimensions.arg1();
        }
      }
      if (arg1.isAST(S.TemporalData, 5)) {
        // a time series is as long as its list of time stamps
        int pathLength =
            org.matheclipse.core.reflection.system.TemporalData.pathLength(arg1, engine);
        if (pathLength >= 0) {
          return F.ZZ(pathLength);
        }
      }
      final int size = arg1.size();
      if (size > 0) {
        return F.ZZ(size - 1);
      }
      return F.C0;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class LengthWhile extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isASTOrAssociation()) {
        return lengthWhile((IAST) arg1, arg2, engine);
      }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    private static IExpr lengthWhile(IAST astOrAssociation, IExpr arg2, EvalEngine engine) {
      int lengthCounter = 0;
      for (int i = 1; i < astOrAssociation.size(); i++) {
        IExpr x = astOrAssociation.getRule(i);
        if (astOrAssociation.isAssociation()) {
          IExpr rhs = x.second();
          if (engine.evalTrue(arg2, rhs)) {
            lengthCounter++;
          } else {
            break;
          }
        } else if (engine.evalTrue(arg2, x)) {
          lengthCounter++;
        } else {
          break;
        }
      }
      return F.ZZ(lengthCounter);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   *
   *
   * <pre>
   * Level(expr, levelspec)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives a list of all sub-expressions of <code>expr</code> at the level(s) specified by <code>
   * levelspec</code>.
   *
   * </blockquote>
   *
   * <p>
   * Level uses standard level specifications:
   *
   * <pre>
   * n
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * levels <code>1</code> through <code>n</code>
   *
   * </blockquote>
   *
   * <pre>
   * Infinity
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * all levels from level <code>1</code>
   *
   * </blockquote>
   *
   * <pre>
   * {n}
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * level <code>n</code> only
   *
   * </blockquote>
   *
   * <pre>
   * {m, n}
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * levels <code>m</code> through <code>n</code>
   *
   * </blockquote>
   *
   * <p>
   * Level 0 corresponds to the whole expression. A negative level <code>-n</code> consists of parts
   * with depth <code>n</code>.
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Level <code>-1</code> is the set of atoms in an expression:
   *
   * <pre>
   * &gt;&gt; Level(a + b ^ 3 * f(2 x ^ 2), {-1})
   * {a,b,3,2,x,2}
   *
   * &gt;&gt; Level({{{{a}}}}, 3)
   * {{a},{{a}},{{{a}}}}
   *
   * &gt;&gt; Level({{{{a}}}}, -4)
   * {{{{a}}}}
   *
   * &gt;&gt; Level({{{{a}}}}, -5)
   * {}
   *
   * &gt;&gt; Level(h0(h1(h2(h3(a)))), {0, -1})
   * {a,h3(a),h2(h3(a)),h1(h2(h3(a))),h0(h1(h2(h3(a))))}
   * </pre>
   *
   * <p>
   * Use the option <code>Heads -&gt; True</code> to include heads:
   *
   * <pre>
   * &gt;&gt; Level({{{{a}}}}, 3, Heads -&gt; True)
   * {List,List,List,{a},{{a}},{{{a}}}}
   *
   * &gt;&gt; Level(x^2 + y^3, 3, Heads -&gt; True)
   * {Plus,Power,x,2,x^2,Power,y,3,y^3}
   *
   * &gt;&gt; Level(a ^ 2 + 2 * b, {-1}, Heads -&gt; True)
   * {Plus,Power,a,2,Times,2,b}
   *
   * &gt;&gt; Level(f(g(h))[x], {-1}, Heads -&gt; True)
   * {f,g,h,x}
   *
   * &gt;&gt; Level(f(g(h))[x], {-2, -1}, Heads -&gt; True)
   * {f,g,h,g(h),x,f(g(h))[x]}
   * </pre>
   */
  private static final class Level extends AbstractFunctionOptionEvaluator {

    @Override
    public int emptyOptionListPosition() {
      // in the place of the head an empty list is an empty list of options
      return 3;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {

      boolean includeHeads = option[0].isTrue();
      // a Dataset walks as rows, not as a structure - see IASTDataset#normalizeDataset
      IExpr levelArg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (levelArg1 != ast.arg1()) {
        ast = ast.setAtCopy(1, levelArg1);
      }

      if (ast.arg1().isASTOrAssociation()) {
        final IAST arg1 = (IAST) ast.arg1();
        int allocSize = F.allocMin32(arg1.argSize() * 8);
        IExpr head = (argSize == 3) ? ast.arg3() : S.List;
        IASTAppendable resultList = F.ast(head, allocSize);
        final VisitorLevelSpecification level = new VisitorLevelSpecification(x -> {
          resultList.append(x);
          return F.NIL;
        }, ast.arg2(), includeHeads, engine);
        arg1.accept(level);

        return resultList;
      }
      // an atom is the expression at level 0 and at level -1
      IExpr head = (argSize == 3) ? ast.arg3() : S.List;
      IASTAppendable resultList = F.ast(head, 1);
      final VisitorLevelSpecification level = new VisitorLevelSpecification(x -> {
        resultList.append(x);
        return F.NIL;
      }, ast.arg2(), includeHeads, engine);
      ast.arg1().accept(level);
      return resultList;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   *
   *
   * <pre>
   * LevelQ(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * tests whether <code>expr</code> is a valid level specification.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LevelQ(2)
   * True
   *
   * &gt;&gt; LevelQ({2, 4})
   * True
   *
   * &gt;&gt; LevelQ(Infinity)
   * True
   *
   * &gt;&gt; LevelQ(a + b)
   * False
   * </pre>
   */
  private static final class LevelQ extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      try {
        // throws MathException if Level isn't defined correctly
        new VisitorLevelSpecification(null, arg1, false, engine);
        return S.True;
      } catch (final RuntimeException rex) {
        // ArgumentTypeException from VisitorLevelSpecification level specification checks
        // return engine.printMessage("LevelQ: " + rex.getMessage());
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * Most(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with the last element removed.
   *
   * </blockquote>
   *
   * <p>
   * <code>Most(expr)</code> is equivalent to <code>expr[[;;-2]]</code>.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Most({a, b, c})
   * {a,b}
   *
   * &gt;&gt; Most(a + b + c)
   * a+b
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.
   *
   * <pre>
   * &gt;&gt; Most(x)
   * Most(x)
   * </pre>
   */
  // CPD-OFF sibling list functions with their own argument checks
  private static final class Most extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(ast.arg1());
      if (arg1.size() > 0) {
        if (arg1.size() == 1) {
          // Cannot take Most of expression `1` with length zero.
          return Errors.printMessage(ast.topHead(), "nomost", F.list(ast.arg1()), engine);
          // CPD-ON
        }
        IExpr most = arg1.most();
        if (most.isPresent()) {
          return most;
        }
      }

      // if (arg1.isASTOrAssociation()) {
      // if (arg1.argSize() > 0) {
      // return ((IAST) arg1).most();
      // }
      // // Cannot take Most of expression `1` with length zero.
      // return Errors.printMessage(ast.topHead(), "nomost", F.list(arg1), engine);
      // }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>NearestFunction(Hold(Nearest(data, options)))(x)</code> - the elements of
   * <code>data</code> nearest to <code>x</code>; <code>(x, n)</code> the <code>n</code> nearest
   * ones. A point which isn't numeric while the data is stays applied.
   */
  private static final class NearestFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.head() == S.NearestFunction || !ast.head().isAST(S.NearestFunction)
          || ast.head().argSize() < 1) {
        return F.NIL;
      }
      // the search it stands for is the last argument of the function object
      IExpr held = ast.head().last();
      if (!held.isAST(S.Hold, 2) || !held.first().isAST(S.Nearest)
          || held.first().argSize() < 1 || ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      IAST nearest = (IAST) held.first();
      IExpr data = nearest.arg1();
      IExpr x = ast.arg1();
      if (isNumericArray(data) && !isNumericArray(x)) {
        return F.NIL;
      }
      IASTAppendable call = F.ast(S.Nearest, nearest.argSize() + ast.argSize());
      call.append(data);
      call.appendArgs(ast);
      for (int i = 2; i < nearest.size(); i++) {
        call.append(nearest.get(i));
      }
      return call;
    }

    /** A number, or a list of numbers or of such lists. */
    private static boolean isNumericArray(IExpr expr) {
      if (expr.isList()) {
        return ((IAST) expr).forAll(NearestFunction::isNumericArray);
      }
      return expr.isNumericFunction(true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the applications of the function object take their own arguments
      return ast.head() == S.NearestFunction ? ARGS_1_INFINITY : null;
    }
  }

  private static final class Nearest extends AbstractFunctionOptionEvaluator {

    /**
     * Data Nearest searches: a non-empty list or association, or the rule
     * <code>{e1, e2, ...} -> values</code>.
     */
    private static boolean isNearestData(IExpr data) {
      if (data.isRuleAST()) {
        return data.first().isList() && data.first().argSize() > 0;
      }
      return (data.isList() || data.isAssociation()) && data.argSize() > 0;
    }

    /** Return all elements with minimal distance, i.e. no number of elements was specified. */
    private static final int ALL_NEAREST = -1;

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      IAST dense = SparseArrayExpr.withDenseArguments(originalAST);
      if (dense.isPresent()) {
        return dense;
      }
      if (ast.headID() != ID.Nearest) {
        // Nearest(data, options) is a NearestFunction, which is applied to the point
        return F.NIL;
      }
      if (argSize == 1 && isNearestData(ast.arg1())) {
        // Nearest(data, options) is the function which finds the elements of data nearest to its
        // argument
        return F.unaryAST1(S.NearestFunction, F.Hold(originalAST));
      }
      if (ast.arg1().isASTOrAssociation()) {
        IAST listArg1 = (IAST) ast.arg1();
        if (!listArg1.isList() && !listArg1.isRuleAST() && !listArg1.isAssociation()) {
          // the data is a list, a list of rules, a rule or an association
          return Errors.printMessage(S.Nearest, "near1", F.list(listArg1), engine);
        }
        if (listArg1.argSize() > 0) {
          if (argSize == 2 || argSize == 3) {
            // the number of elements which should be returned; all elements with minimal distance
            // if no number is given
            int n = ALL_NEAREST;
            // the maximum distance of the returned elements; F.NIL if the distance isn't limited
            IExpr radius = F.NIL;
            if (argSize == 3) {
              IExpr countSpec = ast.arg3();
              if (countSpec.isList2()) {
                // {n, r} - up to n nearest elements within radius r
                radius = countSpec.second();
                if (radius.isInfinity()) {
                  radius = F.NIL;
                }
                countSpec = countSpec.first();
              }
              if (countSpec == S.All) {
                n = Integer.MAX_VALUE;
              } else {
                n = countSpec.toMachineInt();
                if (F.isNotPresent(n) || n < 0) {
                  return F.NIL;
                }
              }
            }
            // the elements whose distance is measured and the values which are returned for them
            IAST elements = listArg1;
            IAST values = listArg1;
            // the requested property (or list of properties) of {elem1, elem2,...} -> "Index"
            IExpr properties = F.NIL;
            if (listArg1.isRuleAST()) {
              IExpr leftHandSide = listArg1.first();
              if (leftHandSide.isAssociation()) {
                // an association already gives its keys, it has no values or properties
                return Errors.printMessage(S.Nearest, "near1", F.list(listArg1), engine);
              }
              if (!leftHandSide.isList()) {
                return F.NIL;
              }
              elements = (IAST) leftHandSide;
              IExpr rightHandSide = listArg1.second();
              if (rightHandSide == S.Automatic) {
                // {elem1, elem2,...} -> Automatic - return the positions of the nearest elements
                values = IAST.range(elements.size());
              } else if (isPropertySpec(rightHandSide)) {
                // {elem1, elem2,...} -> "Index" or {"Index", "Distance"} and similar
                properties = rightHandSide;
              } else if (rightHandSide.isList() && rightHandSide.argSize() == elements.argSize()) {
                // {elem1, elem2,...} -> {v1, v2,...} - return the value at the position of the
                // nearest element
                values = (IAST) rightHandSide;
              } else if (rightHandSide.isList()) {
                // no values for some elements
                return Errors.printMessage(S.Nearest, "near1", F.list(listArg1), engine);
              } else {
                return F.NIL;
              }
              if (elements.argSize() == 0) {
                return F.NIL;
              }
            } else if (listArg1.isAssociation()) {
              // <|k1 -> elem1, k2 -> elem2,...|> - determine the nearest elem, but return its key
              elements = ((IAssociation) listArg1).values();
              values = ((IAssociation) listArg1).keys();
            } else if (listArg1.isListOfRules(false)) {
              // {elem1 -> v1, elem2 -> v2,...} - determine the nearest elem, but return the
              // corresponding value
              IASTAppendable keys = F.ListAlloc(listArg1.argSize());
              IASTAppendable ruleValues = F.ListAlloc(listArg1.argSize());
              for (int i = 1; i < listArg1.size(); i++) {
                IAST rule = (IAST) listArg1.get(i);
                keys.append(rule.first());
                ruleValues.append(rule.second());
              }
              elements = keys;
              values = ruleValues;
            }
            ResultValue resultValue = resultValue(elements, values, properties);
            int elementDepth = commonDepth(elements);
            if (option[0] == S.Automatic
                && (elementDepth < 0 || !sameDimensions(elements, elementDepth))) {
              // the default distance needs elements of one shape
              return Errors.printMessage(S.Nearest, "near1", F.list(listArg1), engine);
            }
            boolean machineElements = elements.forAll(Nearest::isMachineData);
            return nearestAt(listArg1, ast.arg2(), elements, elementDepth, machineElements,
                resultValue, ast.arg2(), option[0], n, radius, engine);
          }
        }
      }


      return F.NIL;
    }

    /**
     * The nearest elements to the query <code>x</code>: a point with the shape of the elements, or
     * a (possibly nested) list of such points, which gives a result for each point.
     *
     * @param data the data argument, for messages
     * @param query the query argument, for messages
     * @param elementDepth the depth all elements share, or -1 if they differ
     * @param machineElements whether all elements are made of machine numbers
     */
    private static @AllowNIL IAST nearestAt(IAST data, IExpr query, IAST elements,
        int elementDepth, boolean machineElements, ResultValue resultValue, IExpr x,
        IExpr distanceOption, int n, IExpr radius, EvalEngine engine) {
      if (elementDepth >= 0 && x.isList()) {
        if (x.argSize() == 0) {
          // no query points
          return F.CEmptyList;
        }
        int depth = pointDepth(x);
        if (depth < 0) {
          // empty or differently shaped query points
          return Errors.printMessage(S.Nearest, "dmtch", F.list(data, query), engine);
        }
        if (depth > elementDepth) {
          // a list of query points: one result for each of them
          IAST points = (IAST) x;
          IASTAppendable results = F.ListAlloc(points.argSize());
          for (int i = 1; i < points.size(); i++) {
            IAST result = nearestAt(data, query, elements, elementDepth, machineElements,
                resultValue, points.get(i), distanceOption, n, radius, engine);
            if (result.isNIL()) {
              return F.NIL;
            }
            results.append(result);
          }
          return results;
        }
      }
      if (distanceOption == S.Automatic && elementDepth > 0 && elements.arg1().isList()
          && !x.isString()) {
        // the default distance measures points of one shape
        if (!sameShape(elements.arg1(), x)) {
          return Errors.printMessage(S.Nearest, "dmtch", F.list(data, query), engine);
        }
      }
      return nearestTo(elements, machineElements, resultValue, x, distanceOption, n, radius,
          engine);
    }

    /** Whether the list elements of the given depth all have the shape of the first. */
    private static boolean sameDimensions(IAST elements, int elementDepth) {
      if (elementDepth == 0) {
        return true;
      }
      IExpr first = elements.arg1();
      return elements.forAll(e -> sameShape(first, e), 2);
    }

    /** Lists with the same lengths at every level, or two non-lists. */
    private static boolean sameShape(IExpr a, IExpr b) {
      if (!a.isList() || !b.isList()) {
        return !a.isList() && !b.isList();
      }
      if (a.argSize() != b.argSize()) {
        return false;
      }
      for (int i = 1; i <= a.argSize(); i++) {
        if (!sameShape(a.getAt(i), b.getAt(i))) {
          return false;
        }
      }
      return true;
    }

    /** The value returned for the element at a 0-based position and its distance. */
    @FunctionalInterface
    private interface ResultValue {
      IExpr apply(int position, IExpr distance);
    }

    /** The names of the properties Nearest can return for an element. */
    private static boolean isProperty(IExpr expr) {
      if (expr.isString()) {
        String name = expr.toString();
        return name.equals("Element") || name.equals("Index") || name.equals("Distance");
      }
      return false;
    }

    /** A property name, or a non-empty list of property names. */
    private static boolean isPropertySpec(IExpr expr) {
      if (expr.isList()) {
        return expr.argSize() > 0 && ((IAST) expr).forAll(Nearest::isProperty);
      }
      return isProperty(expr);
    }

    /**
     * The value returned for a nearest element: its entry in <code>values</code>, or with
     * <code>properties</code> present the requested property, or a list of the requested
     * properties.
     */
    private static ResultValue resultValue(IAST elements, IAST values, IExpr properties) {
      if (properties.isNIL()) {
        return (position, distance) -> values.get(position + 1);
      }
      if (!properties.isList()) {
        return propertyValue(elements, properties.toString());
      }
      ResultValue[] parts = new ResultValue[properties.argSize()];
      for (int i = 0; i < parts.length; i++) {
        parts[i] = propertyValue(elements, properties.getAt(i + 1).toString());
      }
      return (position, distance) -> {
        IASTAppendable row = F.ListAlloc(parts.length);
        for (ResultValue part : parts) {
          row.append(part.apply(position, distance));
        }
        return row;
      };
    }

    /** One property of a nearest element: "Index", "Distance" or "Element". */
    private static ResultValue propertyValue(IAST elements, String name) {
      if (name.equals("Index")) {
        return (position, distance) -> F.ZZ(position + 1);
      }
      if (name.equals("Distance")) {
        return (position, distance) -> distance;
      }
      return (position, distance) -> elements.get(position + 1);
    }

    /**
     * The depth of a point: 0 for a non-list, 1 + the depth of its entries for a non-empty list
     * whose entries have one depth, -1 otherwise.
     */
    private static int pointDepth(IExpr expr) {
      if (!expr.isList()) {
        return 0;
      }
      if (expr.argSize() == 0) {
        return -1;
      }
      int depth = commonDepth((IAST) expr);
      return depth < 0 ? -1 : depth + 1;
    }

    /** The depth all entries of a list share, or -1 if they differ. */
    private static int commonDepth(IAST list) {
      int depth = pointDepth(list.arg1());
      for (int i = 2; i < list.size() && depth >= 0; i++) {
        if (pointDepth(list.get(i)) != depth) {
          return -1;
        }
      }
      return depth;
    }

    /** The nearest elements to the single point <code>x</code>. */
    private static @AllowNIL IAST nearestTo(IAST elements, boolean machineElements,
        ResultValue resultValue, IExpr x, IExpr distanceOption, int n, IExpr radius,
        EvalEngine engine) {
      if (distanceOption == S.Automatic && x.isString() && elements.forAll(e -> e.isString())) {
        // the default distance of strings is their edit distance
        return nearestStrings(elements, resultValue, x.toString(), n, radius, engine);
      }
      IExpr distanceFunction;
      final boolean defaultDistance = distanceOption == S.Automatic;
      // the Euclidean distances of machine numbers are machine numbers
      final boolean machineDistances =
          (defaultDistance || distanceOption == S.EuclideanDistance) && machineElements
              && isMachineData(x);
      if (defaultDistance) {
        // Norm() is the default distance function for numeric data
        distanceFunction = F.Function(F.Norm(F.Subtract(F.Slot1, F.Slot2)));
      } else {
        distanceFunction = F.Function(F.binary(distanceOption, F.Slot1, F.Slot2));
      }
      return nearest(elements, resultValue, x, distanceFunction, defaultDistance,
          machineDistances, n, radius, engine);
    }

    /**
     * Integers, machine reals, quantities with such a magnitude, and lists of these.
     */
    private static boolean isMachineData(IExpr expr) {
      if (expr.isList()) {
        return ((IAST) expr).forAll(Nearest::isMachineData);
      }
      if (expr.isQuantity()) {
        return isMachineData(expr.first());
      }
      return expr.isInteger() || (expr.isReal() && expr.isMachineNumber());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.DistanceFunction, S.Automatic);
    }

    /**
     * {@link #nearest(IAST, ResultValue, IExpr, IExpr, boolean, boolean, int, IExpr, EvalEngine)} for strings, measured by
     * their edit distance.
     */
    private static @AllowNIL IAST nearestStrings(IAST inputList, ResultValue resultValue, String x, int n,
        IExpr radius, EvalEngine engine) {
      double maxDistance = Double.POSITIVE_INFINITY;
      if (radius.isPresent()) {
        maxDistance = radius.evalfNaN();
        if (Double.isNaN(maxDistance)) {
          return F.NIL;
        }
      }
      LevenshteinDistance levenshtein = LevenshteinDistance.getDefaultInstance();
      final int size = inputList.argSize();
      int[] distances = new int[size];
      Integer[] positions = new Integer[size];
      for (int i = 0; i < size; i++) {
        engine.checkTimeLimit();
        distances[i] = levenshtein.apply(x, inputList.get(i + 1).toString());
        positions[i] = i;
      }
      // stable: elements with equal distance keep their order
      Arrays.sort(positions, Comparator.comparingInt(i -> distances[i]));
      int resultSize = n == ALL_NEAREST ? 1 : Math.min(n, size);
      if (n == ALL_NEAREST) {
        while (resultSize < size
            && distances[positions[resultSize]] == distances[positions[0]]) {
          resultSize++;
        }
      }
      IASTAppendable result = F.ListAlloc(resultSize);
      for (int i = 0; i < resultSize && distances[positions[i]] <= maxDistance; i++) {
        result.append(resultValue.apply(positions[i], F.ZZ(distances[positions[i]])));
      }
      return result;
    }

    /** A real numeric distance, or a quantity with a real numeric magnitude. */
    private static boolean isRealDistance(IExpr distance) {
      IExpr magnitude = distance.isQuantity() ? distance.first() : distance;
      return magnitude.isNumericFunction(true) && magnitude.isRealResult();
    }

    /** Equal distances; machine real distances must agree exactly. */
    private static boolean sameDistance(IExpr d1, IExpr d2, EvalEngine engine) {
      if (d1.isReal() && d1.isMachineNumber() && d2.isReal() && d2.isMachineNumber()) {
        return d1.evalf() == d2.evalf();
      }
      return S.Equal.ofQ(engine, d1, d2);
    }

    /**
     * Gives the values of the elements in <code>inputList</code> which are nearest to x, ordered
     * by increasing distance. Elements with equal distance keep
     * the order they have in <code>inputList</code>.
     *
     * @param inputList the elements whose distance to <code>x</code> is measured
     * @param resultValue the value returned for a nearest element, given its position and
     *        distance
     * @param x
     * @param distanceFunction
     * @param n the number of elements which should be returned; {@link #ALL_NEAREST} returns all
     *        elements with minimal distance
     * @param radius the maximum distance of the returned elements; {@link F#NIL} if the distance
     *        isn't limited
     * @param defaultDistance <code>true</code> if <code>distanceFunction</code> is the default
     *        distance, which must give real numbers or quantities
     * @param machineDistances <code>true</code> if the distances are reported as machine numbers
     * @param engine
     * @return {@link F#NIL} if the distances of two elements can't be compared
     */
    private static @AllowNIL IAST nearest(IAST inputList, ResultValue resultValue, IExpr x,
        IExpr distanceFunction, boolean defaultDistance, boolean machineDistances, int n,
        IExpr radius, EvalEngine engine) {
      try {
        final int size = inputList.argSize();
        IExpr[] distances = new IExpr[size];
        for (int i = 0; i < size; i++) {
          IASTAppendable distance = F.ast(distanceFunction);
          distance.append(x);
          distance.append(inputList.get(i + 1));
          distances[i] = engine.evaluate(distance);
          if (defaultDistance && !isRealDistance(distances[i])) {
            return Errors.printMessage(S.Nearest, "neard", F.list(x, inputList.get(i + 1)),
                engine);
          }
        }

        // sort the positions of the elements by increasing distance; Arrays#sort() is stable, so
        // elements with equal distance keep their original order
        Integer[] positions = new Integer[size];
        for (int i = 0; i < size; i++) {
          positions[i] = i;
        }
        final boolean[] undefined = new boolean[] {false};
        Arrays.sort(positions, (i, j) -> {
          if (distances[i].isReal() && distances[i].isMachineNumber() && distances[j].isReal()
              && distances[j].isMachineNumber()) {
            // machine distances are compared exactly, without the tolerance of Equal
            return Double.compare(distances[i].evalf(), distances[j].evalf());
          }
          IExpr comparisonResult = engine.evaluate(F.Greater(distances[i], distances[j]));
          if (comparisonResult.isTrue()) {
            return 1;
          }
          if (comparisonResult.isFalse()) {
            return S.Equal.ofQ(engine, distances[i], distances[j]) ? 0 : -1;
          }
          undefined[0] = true;
          return 0;
        });
        if (undefined[0]) {
          return F.NIL;
        }

        int resultSize;
        if (n == ALL_NEAREST) {
          // all elements with minimal distance
          resultSize = 1;
          while (resultSize < size
              && sameDistance(distances[positions[0]], distances[positions[resultSize]], engine)) {
            resultSize++;
          }
        } else {
          resultSize = n < size ? n : size;
        }
        if (radius.isPresent()) {
          // the positions are sorted by increasing distance, so the elements within the radius are
          // a prefix of the result
          int withinRadius = 0;
          while (withinRadius < resultSize) {
            IExpr comparisonResult =
                engine.evaluate(F.LessEqual(distances[positions[withinRadius]], radius));
            if (comparisonResult.isTrue()) {
              withinRadius++;
            } else if (comparisonResult.isFalse()) {
              break;
            } else {
              // undefined
              return F.NIL;
            }
          }
          resultSize = withinRadius;
        }
        IASTAppendable result = F.ListAlloc(resultSize);
        for (int i = 0; i < resultSize; i++) {
          IExpr distance = distances[positions[i]];
          if (machineDistances) {
            distance = engine.evalN(distance);
          }
          result.append(resultValue.apply(positions[i], distance));
        }
        return result;
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
      }
      return F.NIL;
    }
  }

  private static class NearestTo extends AbstractFunctionOptionEvaluator {

    final IBuiltInSymbol operatorHead;
    final IBuiltInSymbol comparatorHead;

    public NearestTo() {
      this.operatorHead = S.NearestTo;
      this.comparatorHead = S.Nearest;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      if (ast.argSize() == 1) {
        IExpr head = ast.head();
        if (head.isAST(operatorHead)) {
          option = new IExpr[1];
          argSize = AbstractFunctionEvaluator.determineOptions(option, (IAST) head, head.argSize(),
              ARGS_1_1, optionSymbols, engine);


          IAST distanceFunction = F.Rule(S.DistanceFunction, option[0]);
          if (argSize == 1) {
            return F.ternaryAST3(comparatorHead, ast.arg1(), head.first(), distanceFunction);
          } else if (argSize == 2) {
            return F.quaternary(comparatorHead, ast.arg1(), head.first(), head.second(),
                distanceFunction);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.DistanceFunction, S.Automatic);
    }
  }

  /**
   *
   *
   * <pre>
   * PadLeft(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads <code>list</code> to length <code>n</code> by adding <code>0</code> on the left.
   *
   * </blockquote>
   *
   * <pre>
   * PadLeft(list, n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads <code>list</code> to length <code>n</code> by adding <code>x</code> on the left.
   *
   * </blockquote>
   *
   * <pre>
   * PadLeft(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * turns the ragged list <code>list</code> into a regular list by adding '0' on the left.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PadLeft({1, 2, 3}, 5)
   * {0,0,1,2,3}
   *
   * &gt;&gt; PadLeft(x(a, b, c), 5)
   * x(0,0,a,b,c)
   *
   * &gt;&gt; PadLeft({1, 2, 3}, 2)
   * {2, 3}
   *
   * &gt;&gt; PadLeft({{}, {1, 2}, {1, 2, 3}})
   * {{0,0,0},{0,1,2},{1,2,3}}
   * </pre>
   */
  public static class PadLeft extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return padEvaluate(ast, engine, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /**
   *
   *
   * <pre>
   * PadRight(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads <code>list</code> to length <code>n</code> by adding <code>0</code> on the right.
   *
   * </blockquote>
   *
   * <pre>
   * PadRight(list, n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads <code>list</code> to length <code>n</code> by adding <code>x</code> on the right.
   *
   * </blockquote>
   *
   * <pre>
   * PadRight(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * turns the ragged list <code>list</code> into a regular list by adding '0' on the right.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PadRight({1, 2, 3}, 5)
   * {1,2,3,0,0}
   *
   * &gt;&gt; PadRight(x(a, b, c), 5)
   * x(a,b,c,0,0)
   *
   * &gt;&gt; PadRight({1, 2, 3}, 2)
   * {1,2}
   *
   * &gt;&gt; PadRight({{}, {1, 2}, {1, 2, 3}})
   * {{0,0,0},{1,2,0},{1,2,3}}
   * </pre>
   */
  public static class PadRight extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return padEvaluate(ast, engine, false);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Pick(nestedList, nestedSelection)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the elements of <code>nestedList</code> that have value <code>True</code> in the
   * corresponding position in <code>nestedSelection</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Pick(nestedList, nestedSelection, pattern)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the elements of <code>nestedList</code> those values in the corresponding position in
   * <code>nestedSelection</code> match the <code>pattern</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Pick({{1, 2}, {2, 3}, {5, 6}}, {{1}, {2, 3}, {{3, 4}, {4, 5}}}, {1} | 2 | {4, 5})
   * {{1,2},{2},{6}}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Cases.md">Cases</a>, <a href="Select.md">Select</a>
   */
  private static final class Pick extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr list = ast.arg1();
      IExpr selection = ast.arg2();
      IExpr pattern = S.True;
      if (ast.isAST3()) {
        pattern = ast.arg3();
      }
      final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
      if (matcher.test(selection)) {
        return list;
      }
      if ((list.isASTOrAssociation() || list.isSparseArray())
          && (selection.isASTOrAssociation() || selection.isSparseArray())) {
        // TODO optimize for SparseArray
        // an association stays one: its values are picked and what is picked keeps its key
        IAST arg1AST = list.isAssociation() ? (IAST) list : (IAST) list.normal(false);
        IAST arg2AST =
            selection.isAssociation() ? (IAST) selection : (IAST) selection.normal(false);
        if (arg1AST.size() != arg2AST.size()) {
          // Expressions `1` and `2` have incompatible shapes.
          return Errors.printMessage(ast.topHead(), "incomp", F.list(list, selection), engine);
        }
        try {
          return pickRecursive(arg1AST, arg2AST, matcher);
        } catch (StopVisit stop) {
          // Expressions `1` and `2` have incompatible shapes.
          return Errors.printMessage(ast.topHead(), "incomp", F.list(list, selection), engine);
        }
      }
      return F.CEmptySequence;
    }

    /**
     * Return the elements of <code>list</code> those values in the corresponding position in <code>
     * selection</code> match with <code>matcher</code>. See:
     * <a href="https://mathematica.stackexchange.com/a/119235/21734">Stackexchange - The Pick
     * Process</a>
     *
     * <p>
     * The elements of an association are its values: a picked value keeps its key in the result,
     * which is an association again.
     *
     * @param list
     * @param selection
     * @param matcher
     * @return the elements of <code>list</code> those values in the corresponding position in
     *         <code>selection</code> match with <code>matcher</code>.
     */
    private static @AllowNIL IExpr pickRecursive(IAST list, IAST selection, IPatternMatcher matcher) {
      final IAssociation association = list.isAssociation() ? (IAssociation) list : null;
      final IAssociation selectionAssociation =
          selection.isAssociation() ? (IAssociation) selection : null;
      final IASTAppendable result = association != null ? F.assoc() : list.copyHead();
      for (int i = 1; i < list.size(); i++) {
        final IAST rule = association != null ? association.getRule(i) : F.NIL;
        final IExpr arg1 = rule.isPresent() ? rule.second() : list.get(i);
        final IExpr arg2 = selectionAssociation != null ? selectionAssociation.getValue(i)
            : selection.get(i);
        IExpr picked = F.NIL;
        if (matcher.test(arg2)) {
          picked = arg1;
        } else if (arg1.isASTOrAssociation() && arg2.isASTOrAssociation()) {
          if (arg1.size() != arg2.size()) {
            throw StopVisit.STOP;
          }
          picked = pickRecursive((IAST) arg1, (IAST) arg2, matcher);
        }
        if (picked.isPresent()) {
          if (rule.isPresent()) {
            result.appendRule(picked == arg1 ? rule : rule.setAtCopy(2, picked));
          } else {
            result.append(picked);
          }
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   *
   *
   * <pre>
   * Position(expr, patt)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the list of positions for which <code>expr</code> matches <code>patt</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Position(expr, patt, ls)
   * &gt; returns the positions on levels specified by levelspec `ls`.
   *
   * ### Examples
   * </pre>
   *
   * <blockquote>
   *
   * <blockquote>
   *
   * <p>
   * Position({1, 2, 2, 1, 2, 3, 2}, 2) {{2},{3},{5},{7}}
   *
   * </blockquote>
   *
   * </blockquote>
   *
   * <p>
   * Find positions upto 3 levels deep
   *
   * <pre>
   * &gt;&gt; Position({1 + Sin(x), x, (Tan(x) - y)^2}, x, 3)
   * {{1,2,1},{2}}
   * </pre>
   *
   * <p>
   * Find all powers of x
   *
   * <pre>
   * &gt;&gt; Position({1 + x^2, x y ^ 2,  4 y,  x ^ z}, x^_)
   * {{1,2},{4}}
   * </pre>
   *
   * <p>
   * Use Position as an operator
   *
   * <pre>
   * &gt;&gt; Position(_Integer)({1.5, 2, 2.5})
   * {{2}}
   * </pre>
   */
  private static final class Position extends AbstractFunctionEvaluator {

    private static class RecursionData {
      final IASTAppendable resultCollection;
      final int maxResults;
      final LevelSpec level;
      final Predicate<? super IExpr> matcher;
      final PositionConverter positionConverter;
      final int headOffset;

      /**
       * @param resultCollection
       * @param maxResults the maximum number of results which should be returned in <code>
       *     resultCollection</code>
       * @param level
       * @param matcher
       * @param positionConverter
       * @param headOffset
       */
      private RecursionData(final IASTAppendable resultCollection, int maxResults,
          final LevelSpec level, final Predicate<? super IExpr> matcher,
          final PositionConverter positionConverter, int headOffset) {
        this.resultCollection = resultCollection;
        this.maxResults = maxResults;
        this.level = level;
        this.matcher = matcher;
        this.positionConverter = positionConverter;
        this.headOffset = headOffset;
      }

      /**
       * Add the positions to the <code>resultCollection</code> where the matching expressions
       * appear in <code>list</code>. The <code>positionConverter</code> converts the <code>int
       * </code> position into an object for the <code>resultCollection</code>.
       *
       * @param ast
       * @param prototypeList
       * @return
       */
      private IAST positionRecursive(final IAST ast, final IAST prototypeList) {
        // an expression without arguments has depth 2, like one of atoms
        int minDepth = -1;
        level.incCurrentLevel();
        IASTAppendable clone = null;
        final int size = ast.size();
        for (int i = headOffset; i < size; i++) {
          IExpr arg = ast.get(i);
          if (arg.isASTOrAssociation()) {
            // clone = (INestedList<IExpr>) prototypeList.clone();
            clone = prototypeList.copyAppendable(1);
            if (ast.isAssociation()) {
              clone.append(((IAssociation) ast).getKey(i));
            } else {
              clone.append(positionConverter.toObject(i));
            }
            positionRecursive((IAST) arg, clone);
            if (level.getCurrentDepth() < minDepth) {
              minDepth = level.getCurrentDepth();
            }
          } else {
            // an atom has depth 1
            level.setCurrentDepth(-1);
          }
          if (matcher.test(arg)) {
            if (level.isInRange()) {
              clone = prototypeList.copyAppendable(1);
              if (ast.isAssociation() && i > 0) {
                clone.append(((IAssociation) ast).getKey(i));
              } else {
                clone.append(positionConverter.toObject(i));
              }
              if (maxResults >= resultCollection.size()) {
                resultCollection.append(clone);
              } else {
                break;
              }
            }
          }
        }
        level.setCurrentDepth(--minDepth);
        level.decCurrentLevel();
        return resultCollection;
      }
    }

    /**
     * @param expr
     * @param pattern
     * @param level
     * @param maxResults the maximum number of results which should be returned in the resulting
     *        <code>List</code>
     * @param engine
     * @return a <code>F.list()</code> of result positions
     */
    private static IAST position(final IExpr expr, final IExpr pattern, final LevelSpec level,
        int maxResults, EvalEngine engine) {
      final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);

      if (expr.isASTOrAssociation()) {
        final PositionConverter positionConverter = new PositionConverter();
        final IAST ast = (IAST) expr;
        final IAST cloneList = F.CEmptyList;
        final IASTAppendable resultList = F.ListAlloc();
        int headOffset = 1;
        if (level.isIncludeHeads()) {
          headOffset = 0;
        }
        RecursionData recursionData = new RecursionData(resultList, maxResults, level, matcher,
            positionConverter, headOffset);
        recursionData.positionRecursive(ast, cloneList);
        // the whole expression at level 0 comes after its subexpressions
        if (maxResults >= resultList.size() && level.isInRange() && matcher.test(expr)) {
          resultList.append(F.CEmptyList);
        }
        return resultList;
      }
      if (matcher.test(expr)) {
        if (level.isInRange()) {
          return F.List(F.CEmptyList);
        }
      }
      return F.CEmptyList;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.size() < 3) {
        return F.NIL;
      }
      // a Dataset walks as rows, not as a structure - see IASTDataset#normalizeDataset
      IExpr positionArg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (positionArg1 != ast.arg1()) {
        ast = ast.setAtCopy(1, positionArg1);
      }
      // a list of options in the place of the level specification, of the count or after them
      ast = AbstractFunctionEvaluator.spliceOptionList(ast, 3, engine);

      // Position(expr, pattern[, levelspec[, n]], options): the options come last, and the level
      // specification and the count keep their places whether options follow them or not
      int end = ast.size();
      while (end > 3 && ast.get(end - 1).isRuleAST()) {
        end--;
      }
      IExpr heads = F.NIL;
      if (end < ast.size()) {
        final OptionArgs options =
            new OptionArgs(ast.topHead(), ast, ast.size() - 1, engine, false);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        if (options.getInvalidPosition() != ast.argSize()) {
          heads = options.getOption(S.Heads);
        }
        if (heads.isPresent() && !heads.isTrue() && !heads.isFalse()) {
          return F.NIL;
        }
      }
      int maxResults = Integer.MAX_VALUE;
      if (end >= 5) {
        maxResults = engine.evaluate(ast.arg4()).toIntDefault();
        if (maxResults < 0) {
          if (ast.arg4().isInfinity()) {
            maxResults = Integer.MAX_VALUE;
          } else {
            // Non-negative integer or Infinity expected at position `1` in `2`.
            return Errors.printPositionMessage(S.Position, "innf", ast, 4, engine);
          }
        }
      }
      final IExpr arg1 = ast.arg1();
      final IExpr arg2 = engine.evalPattern(ast.arg2());
      final LevelSpec level;
      if (end >= 4) {
        level = new LevelSpecification(engine.evaluate(ast.arg3()),
            heads.isPresent() ? heads.isTrue() : true);
      } else if (heads.isPresent()) {
        level = new LevelSpec(0, Integer.MAX_VALUE, heads.isTrue());
      } else {
        level = new LevelSpec(0, Integer.MAX_VALUE);
      }
      return position(arg1, arg2, level, maxResults, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
      setOptions(newSymbol, //
          F.list(F.Rule(S.Heads, S.True)));
    }
  }

  /**
   *
   *
   * <pre>
   * Prepend(expr, item)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with <code>item</code> prepended to its leaves.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>Prepend</code> is similar to <code>Append</code>, but adds <code>item</code> to the
   * beginning of <code>expr</code>:
   *
   * <pre>
   * &gt;&gt; Prepend({2, 3, 4}, 1)
   * {1,2,3,4}
   * </pre>
   *
   * <p>
   * <code>Prepend</code> works on expressions with heads other than 'List':<br>
   *
   * <pre>
   * &gt;&gt; Prepend(f(b, c), a)
   * f(a,b,c)
   * </pre>
   *
   * <p>
   * Unlike <code>Join</code>, <code>Prepend</code> does not flatten lists in <code>item</code>:
   * <br>
   *
   * <pre>
   * &gt;&gt; Prepend({c, d}, {a, b})
   * {{a,b},c,d}
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.<br>
   *
   * <pre>
   * &gt;&gt; Prepend(a, b)
   * Prepend(a,b)
   * </pre>
   */
  private static final class Prepend extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(engine.evaluate(ast.arg1()));
      if (arg1 instanceof ISparseArray) {
        // CPD-OFF Append and Prepend handle associations differently
        return appendSparse(S.Prepend, arg1, engine.evaluate(ast.arg2()), engine);
      }
      IAST arg1AST = Validate.checkASTOrAssociationType(ast, arg1, 1, engine);
      if (arg1AST.isNIL()) {
        return F.NIL;
      }
      IExpr arg2 = engine.evaluate(ast.arg2());
      if (arg1.isAssociation()) {
        if (arg2.isRuleAST() || arg2.isListOfRules() || arg2.isAssociation()) {
          IAssociation result = ((IAssociation) arg1).copy();
          // CPD-ON
          result.prependRules((IAST) arg2);
          return result;
        } else {
          // The argument is not a rule or a list of rules.
          return Errors.printMessage(ast.topHead(), "invdt", F.CEmptyList, EvalEngine.get());
        }
      }
      final IASTAppendable result = arg1AST.appendAtClone(1, arg2);
      EvalEngine.markExtendedList(arg1AST, result, arg2);
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /**
   *
   *
   * <pre>
   * PrependTo(s, item)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prepend <code>item</code> to value of <code>s</code> and sets <code>s</code> to the result.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * Assign s to a list
   * &gt;&gt; s = {1, 2, 4, 9}
   * {1,2,4,9}
   * </pre>
   *
   * <p>
   * Add a new value at the beginning of the list:<br>
   *
   * <pre>
   * &gt;&gt; PrependTo(s, 0)
   * {0,1,2,4,9}
   * </pre>
   *
   * <p>
   * The value assigned to s has changed:<br>
   *
   * <pre>
   * &gt;&gt; s
   * {0,1,2,4,9}
   * </pre>
   *
   * <p>
   * 'PrependTo' works with a head other than 'List':
   *
   * <pre>
   * &gt;&gt; y = f(a, b, c)
   * &gt;&gt; PrependTo(y, x)
   * f(x,a,b,c)
   *
   * &gt;&gt; y
   * f(x,a,b,c)
   * </pre>
   *
   * <p>
   * {a, b} is not a variable with a value, so its value cannot be changed.
   *
   * <pre>
   * &gt;&gt; PrependTo({a, b}, 1)
   * PrependTo({a,b},1)
   * </pre>
   *
   * <p>
   * a is not a variable with a value, so its value cannot be changed.
   *
   * <pre>
   * &gt;&gt; PrependTo(a, b)
   * PrependTo(a,b)
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt; x = 1 + 2
   * 3
   * </pre>
   *
   * <p>
   * Nonatomic expression expected at position 1 in PrependTo
   *
   * <pre>
   * &gt;&gt; PrependTo(x, {3, 4})
   * PrependTo(x,{3,4})
   * </pre>
   */
  private static final class PrependTo extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return appendPrependTo(ast, true, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /**
   *
   *
   * <pre>
   * Range(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of integers from <code>1</code> to <code>n</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Range(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of integers from <code>a</code> to <code>b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Range(5)
   * {1,2,3,4,5}
   *
   * &gt;&gt; Range(-3, 2)
   * {-3,-2,-1,0,1,2}
   *
   * &gt;&gt; Range(0, 2, 1/3)
   * {0,1/3,2/3,1,4/3,5/3,2}
   * </pre>
   */
  private static final class Range extends AbstractEvaluator {
    private static class UnaryRangeFunction implements IVariablesFunction {

      public UnaryRangeFunction() {}

      @Override
      public IExpr evaluate(final ISymbol[] variables, final IExpr[] index) {
        return index[0];
      }

    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isEmptyList()) {
        return ast.arg1();
      }
      if (ast.isAST1() && ast.arg1().isReal()) {
        int size = ast.arg1().toIntDefault();
        if (F.isPresent(size)) {
          ASTElementLimitExceeded.checkMemory(size);
          return IAST.range(size + 1);
        }
        if (ast.arg1().isReal()) {
          return evaluateTable(ast, F.List(), engine);
        }
        // `1`.
        return Errors.printMessage(S.Range, "error",
            F.List("argument " + ast.arg1() + " is greater than Javas Integer.MAX_VALUE-3."));
      }
      if (ast.isAST3()) {
        if (F.isExactZero(ast.arg3())
            && !(ast.arg1().isNumber() && ast.arg1().equals(ast.arg2()))) {
          // Range specification in `1` does not have appropriate bounds.
          // A step of 0 never advances; saying so beats leaking the 1/0 that computing the number
          // of steps would produce.
          return Errors.printMessage(S.Range, "range", F.list(ast), engine);
        }
        if (ast.arg3().isDirectedInfinity()) {
          return ast.arg1();
        }
      }

      IExpr result = evaluateTable(ast, F.List(), engine);
      if (result.isEmptyList()) {
        // An empty result means one of two different things. Range(0), Range(-1) and Range(5,1)
        // really are empty ranges. Range(x) is not: the generator could make no rows of it and the
        // empty list was answered for both, so an unanswerable specification looked like an empty
        // one. Bounds that are not numbers can still describe a range - Range(a,b,(b-a)/Pi) has
        // four elements, because the step count is what has to be determinable, not the bounds -
        // so this asks the question only where nothing was generated.
        for (int i = 1; i < ast.size(); i++) {
          if (!ast.get(i).isNumericFunction(true)) {
            // Range specification in `1` does not have appropriate bounds.
            return Errors.printMessage(S.Range, "range", F.list(ast), engine);
          }
        }
      }
      return result;
    }

    public @AllowNIL IExpr evaluateTable(final IAST ast, final IAST resultList, EvalEngine engine) {
      List<IIterator<IExpr>> iterList = null;
      try {
        if ((ast.size() > 1) && (ast.size() <= 4)) {
          iterList = new ArrayList<IIterator<IExpr>>();
          iterList.add(Iterator.create(ast, null, engine));

          final TableGenerator generator =
              new TableGenerator(iterList, resultList, new UnaryRangeFunction(), F.CEmptyList);
          return generator.tableRecursive();
        }
      } catch (NoEvalException nev) {
        // Range specification in `1` does not have appropriate bounds.
        return Errors.printMessage(ast.topHead(), "range", F.list(ast), engine);
      } catch (final ArithmeticException | ClassCastException e) {
        // ClassCastException: the iterators are generated only from IASTs
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   * The call of a function which looks for the <code>n</code> largest or smallest elements, with a
   * list in place of the sparse array: the list has only as many of the default values as can be
   * among these elements.
   *
   * @param position the position of the argument <code>n</code>
   */
  private static @AllowNIL IExpr ofFewDefaults(IAST ast, int position, EvalEngine engine) {
    final SparseArrayExpr array = (SparseArrayExpr) ast.arg1();
    final int n = ast.get(position).toIntDefault();
    if (array.getDimension().length == 1 && F.isPresent(n)) {
      return ast.setAtCopy(1, array.elementsWithFewDefaults(Math.abs(n)));
    }
    return SparseArrayExpr.evalNormal(ast, false, engine);
  }

  private static class RankedMax extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      if (ast.arg1() instanceof SparseArrayExpr) {
        // only the elements of a vector are ranked
        return ast.arg1().isVector() < 0 ? F.NIL : ofFewDefaults(ast, 2, engine);
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        int argSize = list.argSize();
        int n = arg2.toMachineInt();
        if (F.isPresent(n)) {
          if (n == 1) {
            return list.setAtCopy(0, S.Max);
          } else if (n == -1 || n == argSize) {
            return list.setAtCopy(0, S.Min);
          }
          if (n < 0) {
            // nth smallest element
            int pn = -n;
            if (pn < 1 || pn > argSize) {
              // The rank `1` is not an integer between `2` and `3`.
              return Errors.printMessage(ast.topHead(), "rank",
                  F.list(F.ZZ(n), F.C1, F.ZZ(argSize)), engine);
            }
            return rankedMin(list, pn, ast, engine);
          } else {
            // nth largest element
            if (n < 1 || n > argSize) {
              // The rank `1` is not an integer between `2` and `3`.
              return Errors.printMessage(ast.topHead(), "rank",
                  F.list(F.ZZ(n), F.C1, F.ZZ(argSize)), engine);
            }
            return rankedMin(list, list.size() - n, ast, engine);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class RankedMin extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      if (ast.arg1() instanceof SparseArrayExpr) {
        // only the elements of a vector are ranked
        return ast.arg1().isVector() < 0 ? F.NIL : ofFewDefaults(ast, 2, engine);
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isListOrAssociation()) {
        IAST list = (IAST) arg1;
        int argSize = list.argSize();
        int n = arg2.toMachineInt();
        if (F.isPresent(n)) {
          if (n == 1) {
            return list.setAtCopy(0, S.Min);
          } else if (n == -1 || n == argSize) {
            return list.setAtCopy(0, S.Max);
          }
          if (n < 0) {
            // nth largest element
            int pn = -n;
            if (pn < 1 || pn > argSize) {
              // The rank `1` is not an integer between `2` and `3`.
              return Errors.printMessage(ast.topHead(), "rank",
                  F.list(F.ZZ(n), F.C1, F.ZZ(argSize)), engine);
            }
            return rankedMin(list, list.size() + n, ast, engine);
          } else {
            // nth smallest element
            if (n < 1 || n > argSize) {
              // The rank `1` is not an integer between `2` and `3`.
              return Errors.printMessage(ast.topHead(), "rank",
                  F.list(F.ZZ(n), F.C1, F.ZZ(argSize)), engine);
            }
            return rankedMin(list, n, ast, engine);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * Test if <code>rules</code> is a list of rule sets in which at least one element is an
   * {@link IAssociation}, so that the replacement threads over the elements like it does for a list
   * of lists of rules. <code>{{x -> a}, &lt;|x -> b|&gt;}</code> is such a list,
   * <code>{x -> a, x -> b}</code> - a plain list of rules - is not.
   *
   * @param rules the second argument of a replacement function
   */
  private static boolean isListOfRuleSets(IExpr rules) {
    if (rules.isList() && rules.size() > 1) {
      boolean containsAssociation = false;
      for (IExpr element : (IAST) rules) {
        if (element.isAssociation()) {
          containsAssociation = true;
        } else if (!element.isList()) {
          return false;
        }
      }
      return containsAssociation;
    }
    return false;
  }

  private static final class Replace extends AbstractFunctionOptionEvaluator {

    private static final class ReplaceFunction implements Function<IExpr, IExpr> {
      private final EvalEngine engine;
      private IExpr rules;

      public ReplaceFunction(final IExpr rules, final EvalEngine engine) {
        this.rules = rules;
        this.engine = engine;
      }

      /**
       * Replace the <code>input</code> expression with the given rules.
       *
       * @param input the expression which should be replaced by the given rules
       * @return the expression created by the replacements or <code>null</code> if no replacement
       *         occurs
       */
      @Override
      public IExpr apply(IExpr input) {
        if (rules.isRuleAST()) {
          return replaceRule(input, (IAST) rules, engine);
        } else if (rules.isListOfRules()) {
          Function<IExpr, IExpr> function = Functors.wholeRules(rules, engine);
          IExpr temp = function.apply(input);
          if (temp.isPresent()) {
            return temp;
          }
          return input;
        } else if (rules instanceof DispatchExpr) {
          DispatchExpr dispatch = (DispatchExpr) rules;
          IExpr temp = dispatch.applyWhole(input);
          if (temp.isPresent()) {
            return temp;
          }
          return input;
        } else if (rules.isAssociation()) {
          // an association is a lookup table of its keys, not a list of rules
          return replaceRule(input, (IAST) rules, engine);
        }

        // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot be
        // used for replacing.
        throw new ArgumentTypeException("reps", F.list(rules));
      }

      public void setRule(IExpr rules) {
        this.rules = rules;
      }
    }

    private static IExpr replaceExpr(final IAST ast, IExpr arg1, IExpr rules,
        final EvalEngine engine) {
      final IExpr originalRules = rules;
      if (rules instanceof DispatchExpr) {
        IExpr temp = ((DispatchExpr) rules).applyWhole(arg1);
        return temp.isPresent() ? temp : arg1;
      }
      if (rules.isAssociation()) {
        // an association is a lookup table of its keys, not a list of rules
        return replaceRule(arg1, (IAST) rules, engine);
      }
      if (rules.isList()) {
        for (IExpr element : (IAST) rules) {
          if (element.isRuleAST()) {
            IAST rule = (IAST) element;
            Function<IExpr, IExpr> function = Functors.wholeRules(rule, engine);
            IExpr temp = function.apply(arg1);
            if (temp.isPresent()) {
              return temp;
            }
          } else {
            // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot
            // be used for replacing.
            throw new ArgumentTypeException("reps", F.list(originalRules));
          }
        }
        return arg1;
      }
      if (rules.isRuleAST()) {
        return replaceRule(arg1, (IAST) rules, engine);
      }
      // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot be
      // used for replacing.
      throw new ArgumentTypeException("reps", F.list(originalRules));
    }

    private static IExpr replaceExprWithLevelSpecification(final IAST ast, IExpr arg1, IExpr rules,
        IExpr levelSpecification, boolean includeHeads, EvalEngine engine) {
      // use replaceFunction#setRule() method to set the current rules which
      // are initialized with an empty list { }
      ReplaceFunction replaceFunction = new ReplaceFunction(F.CEmptyList, engine);
      VisitorLevelSpecification level = new VisitorLevelSpecification(replaceFunction,
          levelSpecification, includeHeads, 0, engine);
      replaceFunction.setRule(rules);
      return arg1.accept(level).orElse(arg1);
    }

    /**
     * Try to apply one single rule.
     *
     * @param arg1
     * @param rule
     * @return
     */
    private static IExpr replaceRule(IExpr arg1, IAST rule, EvalEngine engine) {
      Function<IExpr, IExpr> function = Functors.wholeRules(rule, engine);
      IExpr temp = function.apply(arg1);
      if (temp.isPresent()) {
        return temp;
      }
      return arg1;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize < 2 || argSize > 3) {
        return F.NIL;
      }
      IExpr arg1 = ast.arg1();
      IExpr rules = ast.arg2();
      if (rules.isListOfLists() || isListOfRuleSets(rules)) {
        return rules.mapThread(ast, 2);
      }

      if (argSize == 3) {
        // arg3 should contain a "level specification":
        return replaceExprWithLevelSpecification(ast, arg1, rules, ast.arg3(), option[0].isTrue(),
            engine);
      }
      // the whole expression is level 0, which has no head to include
      return replaceExpr(ast, arg1, rules, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   *
   *
   * <pre>
   * ReplaceAll(expr, i -&gt; new)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * expr /. i -&gt; new
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * replaces all <code>i</code> in <code>expr</code> with <code>new</code>.
   *
   * </blockquote>
   *
   * <pre>
   * ReplaceAll(expr, {i1 -&gt; new1, i2 -&gt; new2, ... } )
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * expr /. {i1 -&gt; new1, i2 -&gt; new2, ... }
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * replaces all <code>i</code>s in <code>expr</code> with <code>new</code>s.
   *
   * </blockquote>
   *
   * <pre>
   * expr /. &lt;|i1 -&gt; new1, i2 -&gt; new2, ... |&gt;
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * an association is used as a lookup table: its keys are matched literally, so a key which
   * contains a pattern is <i>not</i> matched as a pattern. A <code>Dispatch</code> table is
   * accepted as well.
   *
   * </blockquote>
   *
   * <pre>
   * &gt;&gt; f(a) + f(b) /. f(x_) -&gt; x^2
   * a^2+b^2
   *
   * &gt;&gt; "a" /. &lt;|"a" -&gt; 1, "b" -&gt; 2|&gt;
   * 1
   *
   * &gt;&gt; f(a) /. &lt;|f(x_) -&gt; x^2|&gt;
   * f(a)
   * </pre>
   */
  private static class ReplaceAll extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {

      if (ast.size() == 3) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (arg2.isListOfLists() || isListOfRuleSets(arg2)) {
          return arg2.mapThread(ast, 2);
        }

        VisitorReplaceAll visitor = VisitorReplaceAll.createVisitor(arg2);
        return arg1.accept(visitor).orElse(arg1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>ReplaceList(expr, lhs -&gt; rhs)
   * </code>
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * <code>ReplaceList(expr, lhs :&gt; rhs)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * replaces the left-hand-side pattern expression <code>lhs</code> in <code>expr</code> with the
   * right-hand-side <code>rhs</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>ReplaceList(expr, &lt;|lhs1 -&gt; rhs1, lhs2 -&gt; rhs2, ... |&gt;)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * an association is used as a lookup table: its keys are matched literally, so a key which
   * contains a pattern is <i>not</i> matched as a pattern. A <code>Dispatch</code> table is
   * accepted as well.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; ReplaceList(a+b+c,(x_+y_) :&gt; {{x},{y}})
   * {{{a},{b+c}},{{b},{a+c}},{{c},{a+b}},{{a+b},{c}},{{a+c},{b}},{{b+c},{a}}}
   *
   * &gt;&gt; ReplaceList("a", &lt;|"a" -&gt; 1, "b" -&gt; 2|&gt;)
   * {1}
   * </code>
   * </pre>
   */
  private static final class ReplaceList extends AbstractEvaluator {

    private static IExpr replaceExpr(final IAST ast, IExpr arg1, IExpr rules, IASTAppendable result,
        int maxNumberOfResults, final EvalEngine engine) {
      final IExpr originalRules = rules;
      if (rules instanceof DispatchExpr) {
        rules = ((DispatchExpr) rules).normal(false);
      }
      if (rules.isAssociation()) {
        // an association is a lookup table of its keys, not a list of rules
        Function<IExpr, IExpr> function = Functors.listRules((IAST) rules, result, engine);
        function.apply(arg1);
        return result;
      }
      if (rules.isList()) {
        IAST rulesList = (IAST) rules;
        for (IExpr element : rulesList) {
          if (element.isRuleAST()) {
            IAST rule = (IAST) element;
            Function<IExpr, IExpr> function = Functors.listRules(rule, result, engine);
            // https://errorprone.info/bugpattern/ReturnValueIgnored
            IExpr temp = function.apply(arg1);
          } else {
            // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot
            // be used for replacing.
            throw new ArgumentTypeException("reps", F.list(originalRules));
          }
        }

        return result;
      }
      if (rules.isRuleAST()) {
        Function<IExpr, IExpr> function = Functors.listRules((IAST) rules, result, engine);
        IExpr temp = function.apply(arg1);
        if (temp.isPresent()) {
          if (temp.isList() && maxNumberOfResults < temp.argSize() && maxNumberOfResults > 0) {
            return ((IAST) temp).copyUntil(maxNumberOfResults + 1);
          }
          return temp;
        }
      } else {
        // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot be
        // used for replacing.
        throw new ArgumentTypeException("reps", F.list(originalRules));
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.size() == 2 && ast.head().isAST(S.ReplaceList, 2)) {
        return F.ReplaceList(ast.first(), ast.head().first());
      }
      if (ast.size() >= 3 && ast.size() <= 4) {
        try {
          int maxNumberOfResults = Integer.MAX_VALUE;
          IExpr arg1 = ast.arg1();
          IExpr rules = ast.arg2();
          if (ast.isAST3()) {
            IExpr arg3 = engine.evaluate(ast.arg3());
            if (!ast.arg3().isInfinity()) {
              maxNumberOfResults = arg3.toMachineInt();
            }
            if (maxNumberOfResults < 0) {
              // Non-negative integer or Infinity expected at position `1` in `2`.
              return Errors.printPositionMessage(S.ReplaceList, "innf", ast, 3, engine);
            }
            if (maxNumberOfResults == 0) {
              return F.CEmptyList;
            }
          }
          IASTAppendable result = F.ListAlloc();
          return replaceExpr(ast, arg1, rules, result, maxNumberOfResults, engine);
        } catch (ArithmeticException ae) {
          return Errors.printMessage(S.ReplaceList, ae, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }

  }

  private static final class ReplacePart extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      IExpr result = ast.arg1();
      if (result instanceof SparseArrayExpr) {
        // the result has the same background
        final SparseArrayExpr replaced = replaceSparseParts((SparseArrayExpr) result, ast, argSize);
        return replaced != null ? replaced : SparseArrayExpr.evalNormal(originalAST, true, engine);
      }
      COMPARE_TERNARY heads = COMPARE_TERNARY.UNDECIDABLE;
      IExpr headsOption = option[0];
      if (headsOption.isTrue()) {
        heads = COMPARE_TERNARY.TRUE;
      } else if (headsOption.isFalse()) {
        heads = COMPARE_TERNARY.FALSE;
      } else {
        if (headsOption != S.Automatic) {
          // Value of option `1` -> `2` should be True, False or Automatic.
          return Errors.printOptionValue(S.ReplacePart, "opttfa", S.Heads, headsOption, engine);
        }
      }
      if (argSize == 4) {
        // ReplacePart(expr, new, {pos1, pos2, ...}, {npos1, npos2, ...}): the part posi becomes
        // the part nposi of new
        IExpr positions = ast.arg3();
        IExpr newPositions = ast.arg4();
        if (!positions.isList() || !newPositions.isList()
            || positions.argSize() != newPositions.argSize()) {
          return F.NIL;
        }
        for (int i = 1; i <= positions.argSize(); i++) {
          IExpr newPosition = newPositions.getAt(i);
          IASTAppendable part = F.ast(S.Part, 3);
          part.append(ast.arg2());
          if (newPosition.isList()) {
            part.appendArgs((IAST) newPosition);
          } else {
            part.append(newPosition);
          }
          IExpr value = engine.evaluate(part);
          if (value.isAST(S.Part)) {
            return F.NIL;
          }
          result = result.replacePart(F.Rule(positions.getAt(i), value), heads).orElse(result);
        }
        return result;
      }
      if (argSize == 3) {
        IExpr lhs = ast.arg3();
        IExpr rhs = ast.arg2();
        if (lhs.isList() && lhs.argSize() > 0 && ((IAST) lhs).forAll(x -> x.isList())) {
          // ReplacePart(expr, new, {pos1, pos2, ...}): every position gets new, {} is the whole
          // expression
          final int length = lhs.first().argSize();
          final boolean sameLength =
              length > 0 && ((IAST) lhs).forAll(position -> position.argSize() == length);
          for (IExpr position : (IAST) lhs) {
            if (position.exists(x -> !x.isInteger() || F.isNotPresent(x.toIntDefault()))) {
              // Position specification `1` in `2` is not a machine sized integer or a list of
              // machine-sized integers.
              return Errors.printMessage(S.ReplacePart, "psl", F.List(position, ast), engine);
            }
            if (!partExists(ast.arg1(), (IAST) position)) {
              // Part `1` of `2` does not exist.
              return Errors.printMessage(S.ReplacePart, "partw", F.List(position, ast.arg1()),
                  engine);
            }
            if (!sameLength) {
              result = position.argSize() == 0 ? rhs
                  : result.replacePart(position, rhs, heads).orElse(result);
            }
          }
          if (sameLength) {
            final IExpr literal =
                replaceLiteralParts(result, ((IAST) lhs).map(x -> F.Rule(x, rhs), 1));
            if (literal.isPresent()) {
              return literal;
            }
            for (IExpr position : (IAST) lhs) {
              result = result.replacePart(position, rhs, heads).orElse(result);
            }
          }
          return result;
        }
        if (lhs.isList()) {
          if (lhs.exists(x -> !x.isInteger())) {
            // Position specification `1` in `2` is not a machine sized integer or a list of
            // machine-sized integers.
            return Errors.printMessage(S.ReplacePart, "psl", F.List(F.C3, ast), engine);
          }
        } else {
          int position = lhs.toIntDefault();
          if (F.isNotPresent(position)) {
            // Position specification `1` in `2` is not a machine sized integer or a list of
            // machine-sized integers.
            return Errors.printMessage(S.ReplacePart, "psl", F.List(F.C3, ast), engine);
          }
        }
        IExpr literal = replaceLiteralParts(result, F.list(F.Rule(lhs, rhs)));
        if (literal.isPresent()) {
          return literal;
        }
        // Note: Rubi uses this kind of rule:
        return result.replacePart(lhs, rhs, heads).orElse(result);
      }

      // the keys of an association are the positions
      final IExpr arg2 = ast.arg2().isAssociation() //
          ? ((IAssociation) ast.arg2()).normal(false)
          : ast.arg2();
      final IExpr checkedRules = withoutInvalidPositions(arg2, engine);
      if (checkedRules.isPresent()) {
        return ast.setAtCopy(2, checkedRules);
      }
      if (arg2.isRuleAST()) {
        IAST ruleAST = (IAST) arg2;
        IExpr literal = replaceLiteralParts(ast.arg1(), F.list(ruleAST));
        if (literal.isPresent()) {
          return literal;
        }
        return ast.arg1().replacePart(ruleAST.arg1(), ruleAST.arg2(), heads).orElse(ast.arg1());
      }

      if (arg2.isList()) {
        IAST listAST = (IAST) arg2;
        if (arg2.isListOfRules()) {
          IExpr literal = replaceLiteralParts(result, listAST);
          if (literal.isPresent()) {
            return literal;
          }
          IExpr expr = result.replacePart(listAST, heads);
          if (expr.isPresent()) {
            result = expr;
          }
          return result;
        }
        for (IExpr subList : listAST) {
          IExpr expr = result.replacePart(F.Rule(subList, ast.arg2()), heads);
          if (expr.isPresent()) {
            result = expr;
          }
        }
        return result;
      }
      // The expression `1` cannot be used as a part specification
      Errors.printMessage(S.ReplacePart, "pkspec1", F.List(arg2), engine);
      return result;
    }

    /**
     * The rules without the positions which can't stand for a part, like <code>1.0</code> or the
     * symbol <code>x</code> in <code>{{x},{2}}-&gt;t</code>. A message is printed for each of them.
     *
     * @return {@link F#NIL} if there is no such position
     */
    private static @AllowNIL IExpr withoutInvalidPositions(IExpr rules, EvalEngine engine) {
      if (!rules.isRuleAST() && !rules.isListOfRules()) {
        return F.NIL;
      }
      final IAST list = rules.isRuleAST() ? F.list(rules) : (IAST) rules;
      final IASTAppendable result = F.ListAlloc(list.argSize());
      boolean invalid = false;
      for (IExpr rule : list) {
        final IExpr positions = rule.first();
        if (positions.isInexactNumber() || positions.isVariable()) {
          // The expression `1` cannot be used as a part specification.
          Errors.printMessage(S.ReplacePart, "pkspec1", F.List(positions), engine);
          invalid = true;
          continue;
        }
        if (positions.isListOfLists()) {
          final IASTAppendable valid = F.ListAlloc(positions.argSize());
          for (IExpr position : (IAST) positions) {
            final int index =
                ((IAST) position).indexOf(x -> x.isInexactNumber() || x.isVariable());
            if (index > 0) {
              // The expression `1` cannot be used as a part specification.
              Errors.printMessage(S.ReplacePart, "pkspec1", F.List(position.getAt(index)), engine);
            } else {
              valid.append(position);
            }
          }
          if (valid.argSize() < positions.argSize()) {
            invalid = true;
            if (valid.argSize() > 0) {
              result.append(((IAST) rule).setAtCopy(1, valid));
            }
            continue;
          }
        }
        result.append(rule);
      }
      return invalid ? result : F.NIL;
    }

    /**
     * Replace the parts of a sparse array for rules or a new value with literal integer positions
     * of the same length.
     *
     * @return <code>null</code> for other positions or if the result isn't an array
     */
    private static SparseArrayExpr replaceSparseParts(SparseArrayExpr array, IAST ast,
        int argSize) {
      IAST rules;
      if (argSize == 2) {
        rules = ast.arg2().isRuleAST() ? F.list(ast.arg2())
            : ast.arg2().isListOfRules() ? (IAST) ast.arg2() : F.NIL;
      } else if (argSize == 3) {
        final IExpr value = ast.arg2();
        rules = ast.arg3().isListOfLists() ? ((IAST) ast.arg3()).map(x -> F.Rule(x, value), 1)
            : F.list(F.Rule(ast.arg3(), value));
      } else {
        return null;
      }
      if (rules.isNIL() || rules.argSize() == 0) {
        return null;
      }
      final java.util.List<int[]> positions = new ArrayList<>();
      final java.util.List<IExpr> values = new ArrayList<>();
      // the first rule for a position wins, so the rules are applied from the last one
      for (int i = rules.argSize(); i >= 1; i--) {
        final IExpr rule = rules.get(i);
        final int[] indices = rule.isAST(S.Rule, 3) ? literalPosition(rule.first()) : null;
        if (indices == null || (i < rules.argSize()
            && indices.length != literalPosition(rules.last().first()).length)) {
          return null;
        }
        final int[] position = array.resolvePositions(indices);
        if (position != null) {
          positions.add(position);
          values.add(rule.second());
        } else if (argSize == 3) {
          // a position which doesn't exist is reported
          return null;
        }
      }
      return array.replaceParts(positions.toArray(new int[0][]), values.toArray(new IExpr[0]));
    }

    /**
     * Replace the parts of <code>expr</code> at the literal positions of the rules
     * <code>{pos1 -> new1, pos2 -> new2, ...}</code> directly, copying only the expressions on the
     * way to each part. A position is a non-zero integer or a list of them, a negative index
     * counting from the end; positions which don't exist are skipped.
     *
     * A rule for a part inside a part which another rule replaces is dropped.
     *
     * @return {@link F#NIL} if a rule is no <code>Rule</code> with a literal position or if a part
     *         lies inside an association; then the general matcher decides
     */
    private static @AllowNIL IExpr replaceLiteralParts(IExpr expr, IAST rules) {
      if (!expr.isAST() || expr.isAssociation()) {
        return F.NIL;
      }
      if (rules.argSize() == 0) {
        return F.NIL;
      }
      final PartNode root = new PartNode();
      for (IExpr rule : rules) {
        if (!rule.isAST(S.Rule, 3)) {
          return F.NIL;
        }
        final int[] position = literalPosition(rule.first());
        if (position == null) {
          return F.NIL;
        }
        // resolve the negative indices against the expression
        IExpr part = expr;
        boolean exists = true;
        for (int k = 0; k < position.length; k++) {
          int index = position[k];
          if (index == 0 || part.isAssociation()) {
            return F.NIL;
          }
          if (!part.isAST()) {
            exists = false;
            break;
          }
          final int size = part.size();
          if (index < 0) {
            index += size;
            if (index == 0) {
              // the head: left to the general matcher
              return F.NIL;
            }
          }
          if (index <= 0 || index >= size) {
            exists = false;
            break;
          }
          position[k] = index;
          part = ((IAST) part).get(index);
        }
        if (exists) {
          root.add(position, rule.second());
        }
      }
      return root.replaceIn(expr);
    }

    /** The new parts at literal positions, as a tree with the indices of the positions. */
    private static final class PartNode {
      private IExpr value = null;
      private Map<Integer, PartNode> children = null;

      /** Add a new part; the first one for a position wins. */
      private void add(int[] position, IExpr newPart) {
        PartNode node = this;
        for (int index : position) {
          if (node.children == null) {
            node.children = new HashMap<>();
          }
          node = node.children.computeIfAbsent(index, i -> new PartNode());
        }
        if (node.value == null) {
          node.value = newPart;
        }
      }

      /** A part which is replaced isn't visited: the rules for positions inside it are dropped. */
      private IExpr replaceIn(IExpr part) {
        if (value != null) {
          return value;
        }
        if (children == null) {
          return part;
        }
        final IAST ast = (IAST) part;
        if (children.size() == 1) {
          final Map.Entry<Integer, PartNode> child = children.entrySet().iterator().next();
          final int index = child.getKey();
          return ast.setAtCopy(index, child.getValue().replaceIn(ast.get(index)));
        }
        final IASTAppendable result = ast.copyAppendable();
        children.forEach((index, child) -> result.set(index, child.replaceIn(ast.get(index))));
        return result;
      }
    }

    /** Test if the integer <code>position</code> (a negative index counts from the end) exists. */
    private static boolean partExists(IExpr expr, IAST position) {
      for (IExpr index : position) {
        int i = index.toIntDefault();
        if (!expr.isAST() || F.isNotPresent(i) || Math.abs(i) > expr.argSize()) {
          return false;
        }
        expr = i < 0 ? ((IAST) expr).get(expr.argSize() + 1 + i) : ((IAST) expr).get(i);
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.Automatic);
    }


  }

  private static final class ReplaceRepeated extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg2.isListOfLists() || isListOfRuleSets(arg2)) {
        return arg2.mapThread(ast, 2);
      }

      int maxIterations = -1;
      if (ast.isAST3() || (EvalEngine.hasBuiltinOptions()
          && engine.getBuiltinOptions(S.ReplaceRepeated) != null)) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        maxIterations = options.getOptionMaxIterations(S.MaxIterations);
        if (F.isNotPresent(maxIterations)) {
          return F.NIL;
        }
      }
      VisitorReplaceAll visitor = VisitorReplaceAll.createVisitor(arg2);
      return arg1.replaceRepeated(visitor, maxIterations);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.MaxIterations, F.ZZ(65536))));
    }
  }

  /**
   *
   *
   * <pre>
   * Rest(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with the first element removed.
   *
   * </blockquote>
   *
   * <p>
   * <code>Rest(expr)</code> is equivalent to <code>expr[[2;;]]</code>.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Rest({a, b, c})
   * {b,c}
   *
   * &gt;&gt; Rest(a + b + c)
   * b+c
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.
   *
   * <pre>
   * &gt;&gt; Rest(x)
   * Rest(x)
   * </pre>
   */
  // CPD-OFF sibling list functions with their own argument checks
  private static final class Rest extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(ast.arg1());
      if (arg1.size() > 0) {
        if (arg1.size() == 1) {
          // Cannot take Rest of expression `1` with length zero.
          return Errors.printMessage(ast.topHead(), "norest", F.list(ast.arg1()), engine);
          // CPD-ON
        }
        IExpr rest = arg1.rest();
        if (rest.isPresent()) {
          return rest;
        }
      }

      // if (arg1.isASTOrAssociation() && ((IAST) arg1).size() > 1) {
      // return arg1.rest();
      // }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * Reverse(list)
   * Reverse(expr, n)
   * Reverse(expr, {n1, n2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * reverse the elements of the <code>list</code>, or at level(s) <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Reverse({1, 2, 3})
   * {3,2,1}
   *
   * &gt;&gt; Reverse({{a, b, c}, {d, e, f}}, {1, 2})
   * {{f, e, d}, {c, b, a}}
   * 
   * &gt;&gt; Reverse(<|a :> {1, 2}, b -> {3, 4}, c -> {5, 6}|>, {1, 2})
   * <|c -> {6, 5}, b -> {4, 3}, a :> {2, 1}|>
   * </pre>
   */
  private static final class Reverse extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      // a pattern object has the parts of its FullForm
      IExpr arg1 = IPatternObject.normalForm(ast.arg1());
      if (arg1.isNumericArray()) {
        // reverse the array and keep its type
        return NumericArrayExpr.evalNormal(ast, true, engine);
      }
      if (arg1.isSparseArray()) {
        // reverse the array and keep it sparse, with the same background
        final int[] levels = ast.isAST1() ? new int[] {1} : reversedLevels(ast.arg2());
        final int depth = ((SparseArrayExpr) arg1).getDimension().length;
        if (levels != null && Arrays.stream(levels).allMatch(n -> n <= depth)) {
          return ((SparseArrayExpr) arg1).reverse(levels);
        }
        return SparseArrayExpr.evalNormal(ast, true, engine);
      }
      if (!arg1.isASTOrAssociation()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Reverse, "normal", ast, 1, engine);
      }
      if (ast.isAST1()) {
        return reverseAtLevel(arg1, 1);
      } else if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isList()) {
          IAST levels = (IAST) arg2;
          if (levels.forAll(x -> x.isInteger() && x.toIntDefault() > 0)) {
            IExpr current = arg1;
            for (int i = 1; i <= levels.argSize(); i++) {
              current = reverseAtLevel(current, levels.get(i).toIntDefault());
            }
            return current;
          }
        } else if (arg2.isInteger()) {
          int n = arg2.toIntDefault();
          if (n > 0) {
            return reverseAtLevel(arg1, n);
          }
        }
      }
      // Single or list of positive machine-sized integers expected at position `1` of `2`.
      return Errors.printPositionMessage(S.Reverse, "ilsmp", ast, 2, engine);
    }

    /** The positive levels of the second argument, or <code>null</code> for another argument. */
    private static int[] reversedLevels(IExpr arg2) {
      final IAST levels = arg2.isList() ? (IAST) arg2 : F.list(arg2);
      if (!levels.forAll(x -> x.isInteger() && x.toIntDefault() > 0)) {
        return null;
      }
      final int[] result = new int[levels.argSize()];
      for (int i = 0; i < result.length; i++) {
        result[i] = levels.get(i + 1).toIntDefault();
      }
      return result;
    }

    private static IExpr reverseAtLevel(IExpr expr, int n) {
      if (n == 1) {
        if (expr.isAssociation()) {
          return ((IAssociation) expr).reverse(F.assoc());
        } else if (expr.isAST()) {
          return reverse((IAST) expr);
        }
        return expr;
      }
      if (n > 1 && expr.isASTOrAssociation()) {
        IAST ast = (IAST) expr;
        IASTAppendable result = ast.copyHead(ast.argSize());
        if (ast.isAssociation()) {
          IAssociation assoc = (IAssociation) ast;
          for (int i = 1; i <= assoc.argSize(); i++) {
            IAST rule = assoc.getRule(i);
            IExpr reversedValue = reverseAtLevel(rule.second(), n - 1);
            result.appendRule(rule.setAtCopy(2, reversedValue));
          }
        } else {
          for (int i = 1; i <= ast.argSize(); i++) {
            result.append(reverseAtLevel(ast.get(i), n - 1));
          }
        }
        return result;
      }
      return expr;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class RightComposition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.RightComposition) {
        if (ast.isAST0()) {
          return S.Identity;
        }
        return Composition.composition(ast, true);
      }
      if (ast.head().isAST()) {

        IAST headList = (IAST) ast.head();
        if (headList.size() > 1) {
          IASTAppendable inner = F.ast(headList.last());
          IAST result = inner;
          IASTAppendable temp;
          for (int i = headList.size() - 2; i >= 1; i--) {
            temp = F.ast(headList.get(i));
            inner.append(temp);
            inner = temp;
          }
          inner.appendArgs(ast);
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
    }
  }

  /**
   *
   *
   * <pre>
   * Riffle(list1, list2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * insert elements of <code>list2</code> between the elements of <code>list1</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Riffle({a, b, c}, x)
   * {a,x,b,x,c}
   *
   * &gt;&gt; Riffle({a, b, c}, {x, y, z})
   * {a,x,b,y,c,z}
   * </pre>
   */
  private static final class Riffle extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1.isSparseArray()) {
        arg1 = arg1.normal(false);
      }
      if (!arg1.isAST()) {
        // List expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
      }
      IExpr arg2 = engine.evaluate(ast.arg2());
      if (!arg1.isList()) {
        // the elements of f(a, b) or of a SparseArray(...) call which didn't evaluate to an array
        // are not riffled
        // List or SparseArray or structured array expected at position `1` in `2`.
        IAST call = ast.setAtCopy(1, arg1).setAtCopy(2, arg2);
        return Errors.printPositionMessage(ast.topHead(), "listrp", call, 1, engine);
      }

      IAST list = (IAST) arg1;
      if (ast.isAST3()) {
        IExpr spec = engine.evaluate(ast.arg3());
        if (!isRifflePositions(spec)) {
          // `1` is not a valid `2` specification.
          return Errors.printMessage(S.Riffle, "bspec", F.list(spec, F.stringx("position")),
              engine);
        }
        if (arg2.isList() && arg2.isEmpty()) {
          // nothing to insert, as in the two argument form
          return list;
        }
        IExpr result = riffleAtPositions(list, arg2, (IAST) spec);
        if (result.isNIL()) {
          // The start and end positions and the spacing between riffled elements given in `1`
          // cannot be satisfied for the input list of length `2`.
          return Errors.printMessage(S.Riffle, "inclen", F.list(spec, F.ZZ(list.argSize())),
              engine);
        }
        return result;
      }
      if (arg2.isList()) {
        // only the elements of a list are inserted cyclically; f(a, b) is a single element
        return riffleAST(list, (IAST) arg2);
      } else {
        return riffleAtom(list, arg2);
      }
    }

    /**
     * Test if <code>spec</code> is <code>{imin, imax, n}</code> with non-zero machine integers
     * <code>imin</code> and <code>imax</code> and a positive machine integer <code>n</code>.
     */
    private static boolean isRifflePositions(IExpr spec) {
      if (!spec.isList3()) {
        return false;
      }
      final int imin = spec.first().toIntDefault();
      final int imax = spec.second().toIntDefault();
      final int step = spec.last().toIntDefault();
      return imin != 0 && imax != 0 && step >= 1 && F.isPresent(imin) && F.isPresent(imax);
    }

    /**
     * <code>Riffle(list, x, {imin, imax, n})</code>: the result has <code>x</code> at all the
     * positions <code>imin, imin+n, imin+2*n, ...</code> up to <code>imax</code> and the elements
     * of <code>list</code> in order at the other positions. A negative position counts from the end
     * of the result, whose length is the length of <code>list</code> plus the number of
     * insertions; <code>imax</code> has to be a position of the result. The elements of a list
     * <code>x</code> are inserted cyclically. <code>{2, -2, 2}</code> is the two argument form.
     *
     * @param spec a list <code>{imin, imax, n}</code> of machine integers, see
     *        {@link #isRifflePositions(IExpr)}
     * @param x the element or the non-empty list of elements to insert
     * @return {@link F#NIL} if no number of insertions satisfies the specification, or if the number
     *         isn't unique: with <code>n == 1</code>, <code>imin &gt; 0</code> and
     *         <code>imax &lt; 0</code> every long enough run of insertions at the end may do
     */
    private static @AllowNIL IExpr riffleAtPositions(IAST list, IExpr x, IAST spec) {
      final int imin = spec.arg1().toIntDefault();
      final int imax = spec.arg2().toIntDefault();
      final int step = spec.arg3().toIntDefault();
      final int m = list.argSize();
      final IAST xs = x.isList() ? (IAST) x : null;
      // a bound of the insertions: with n >= 2 at most m+1, with n == 1 at most |imin| or imax
      final long maxInsertions = (long) m + 1L + Math.abs((long) imin) + Math.abs((long) imax);
      if (maxInsertions > Math.min(Config.MAX_AST_SIZE, 1_000_000)) {
        return F.NIL;
      }
      int insertions = -1;
      for (int r = (int) maxInsertions; r >= 0; r--) {
        final long length = (long) m + r;
        final long first = imin > 0 ? imin : length + 1 + imin;
        final long last = imax > 0 ? imax : length + 1 + imax;
        if (first < 1 || last > length || last < 0) {
          continue;
        }
        // r positions first, first+step, ... are <= last and the next one is beyond it
        if (first + (long) (r - 1) * step <= last && last < first + (long) r * step) {
          insertions = r;
          break;
        }
      }
      if (insertions < 0 || insertions == maxInsertions) {
        // the bound itself satisfies the specification only if every larger number does too
        return F.NIL;
      }
      final int length = m + insertions;
      final int first = imin > 0 ? imin : length + 1 + imin;
      IASTAppendable result = list.copyHead(length + 1);
      int listIndex = 1;
      int inserted = 0;
      for (int position = 1; position <= length; position++) {
        if (inserted < insertions && position == first + inserted * step) {
          result.append(xs == null ? x : xs.get(inserted % xs.argSize() + 1));
          inserted++;
        } else {
          result.append(list.get(listIndex++));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    public static IExpr riffleAtom(IAST arg1, final IExpr arg2) {
      if (arg1.size() < 2) {
        return arg1;
      }
      IASTAppendable result = arg1.copyHead(arg1.argSize() * 2 + 1);
      for (int i = 1; i < arg1.argSize(); i++) {
        result.append(arg1.get(i));
        result.append(arg2);
      }
      result.append(arg1.last());
      return result;
    }

    /**
     * Insert the elements of <code>arg2</code> cyclically between the elements of <code>arg1</code>
     * . If both have the same number of elements, the last element of <code>arg2</code> is appended
     * too.
     */
    public static IAST riffleAST(IAST arg1, IAST arg2) {
      final int size = arg1.argSize();
      final int insertSize = arg2.argSize();
      if (size < 1 || insertSize < 1) {
        return arg1;
      }
      IASTAppendable result = arg1.copyHead(2 * size + 1);
      if (size == insertSize) {
        for (int i = 1; i <= size; i++) {
          result.append(arg1.get(i));
          result.append(arg2.get(i));
        }
        return result;
      }
      for (int i = 1; i < size; i++) {
        result.append(arg1.get(i));
        result.append(arg2.get((i - 1) % insertSize + 1));
      }
      result.append(arg1.last());
      return result;
    }
  }

  /**
   *
   *
   * <pre>
   * RotateLeft(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * rotates the items of <code>list</code> by one item to the left.
   *
   * </blockquote>
   *
   * <pre>
   * RotateLeft(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * rotates the items of <code>list</code> by <code>n</code> items to the left.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; RotateLeft({1, 2, 3})
   * {2,3,1}
   *
   * &gt;&gt; RotateLeft(Range(10), 3)
   * {4,5,6,7,8,9,10,1,2,3}
   *
   * &gt;&gt; RotateLeft(x(a, b, c), 2)
   * x(c,a,b)
   * </pre>
   */
  private static final class RotateLeft extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evalRotate(ast, true, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * RotateRight(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * rotates the items of <code>list</code> by one item to the right.
   *
   * </blockquote>
   *
   * <pre>
   * RotateRight(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * rotates the items of <code>list</code> by <code>n</code> items to the right.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; RotateRight({1, 2, 3})
   * {3,1,2}
   *
   * &gt;&gt; RotateRight(Range(10), 3)
   * {8,9,10,1,2,3,4,5,6,7}
   *
   * &gt;&gt; RotateRight(x(a, b, c), 2)
   * x(b,c,a)
   * </pre>
   */
  private static final class RotateRight extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evalRotate(ast, false, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * Evaluate <code>RotateLeft(list, n)</code> or <code>RotateRight(list, n)</code>, where <code>n
   * </code> can be omitted, a machine-sized integer or a list of machine-sized integers which
   * rotates the elements at the corresponding level.
   *
   * @param ast the <code>RotateLeft(...)</code> or <code>RotateRight(...)</code> expression
   * @param left rotate to the left if <code>true</code>, otherwise rotate to the right
   * @param engine the evaluation engine
   */
  private static IExpr evalRotate(final IAST ast, boolean left, EvalEngine engine) {
    final ISymbol head = left ? S.RotateLeft : S.RotateRight;
    IExpr arg1 = ast.arg1();
    if (arg1.isSparseArray()) {
      final int[] shifts = rotationShifts(ast, left);
      if (shifts != null && shifts.length <= ((SparseArrayExpr) arg1).getDimension().length) {
        return ((SparseArrayExpr) arg1).rotateLeft(shifts);
      }
      return SparseArrayExpr.evalNormal(ast, true, engine);
    }
    if (arg1.isASTOrAssociation()) {
      if (arg1.argSize() == 0) {
        return arg1;
      }
      IAST list = (IAST) arg1;
      if (ast.isAST1()) {
        return rotateLevel(list, 1, left);
      }
      IExpr arg2 = ast.arg2();
      PerLevelIntSpec rotations = PerLevelIntSpec.create(arg2);
      if (rotations == null) {
        // Rotation specification `1` should be a machine-sized integer or list of machine-sized
        // integers.
        return Errors.printMessage(head, "rspec", F.List(arg2), engine);
      }
      return rotateLevels(list, rotations, 1, left);
    }
    // Nonatomic expression expected at position `1` in `2`.
    return Errors.printPositionMessage(head, "normal", ast, 1, engine);
  }

  /**
   * The rotations to the left for the first levels, or <code>null</code> if the second argument is
   * neither a machine-sized integer nor a list of them.
   */
  private static int[] rotationShifts(IAST ast, boolean left) {
    if (ast.isAST1()) {
      return new int[] {left ? 1 : -1};
    }
    final IAST rotations = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
    final int[] shifts = new int[rotations.argSize()];
    for (int i = 0; i < shifts.length; i++) {
      final int n = rotations.get(i + 1).toIntDefault();
      if (n == Integer.MIN_VALUE) {
        return null;
      }
      shifts[i] = left ? n : -n;
    }
    return shifts;
  }

  /**
   * Rotate the elements of <code>list</code> by <code>n</code> places. A negative <code>n</code>
   * rotates into the opposite direction.
   *
   * @param list the list which should be rotated
   * @param n the number of places
   * @param left rotate to the left if <code>true</code>, otherwise rotate to the right
   */
  private static IAST rotateLevel(IAST list, int n, boolean left) {
    final int argSize = list.argSize();
    if (argSize == 0) {
      return list;
    }
    if (n < 0) {
      n = -n;
      left = !left;
    }
    n = n % argSize;
    final IASTAppendable result = F.ast(list.head(), list.size() + n);
    return left ? list.rotateLeft(result, n) : list.rotateRight(result, n);
  }

  /**
   * Rotate the elements of <code>expr</code> at level <code>level</code> by <code>
   * rotations.get(level)</code> places and recurse into the elements for the remaining levels.
   * Subexpressions which are atoms are left unchanged.
   *
   * @param expr the expression which should be rotated
   * @param rotations the number of places for each level
   * @param level the current (one-based) level
   * @param left rotate to the left if <code>true</code>, otherwise rotate to the right
   */
  private static IExpr rotateLevels(IExpr expr, PerLevelIntSpec rotations, int level,
      boolean left) {
    if (level > rotations.levels() || !expr.isASTOrAssociation()) {
      return expr;
    }
    IAST rotated = rotateLevel((IAST) expr, rotations.get(level), left);
    if (level == rotations.levels()) {
      return rotated;
    }
    IASTAppendable result = F.ast(rotated.head(), rotated.size());
    for (int i = 1; i < rotated.size(); i++) {
      result.append(rotateLevels(rotated.get(i), rotations, level + 1, left));
    }
    return result;
  }

  /**
   *
   *
   * <pre>
   * Select({e1, e2, ...}, f)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of the elements <code>ei</code> for which <code>f(ei)</code> returns <code>
   * True</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Find numbers greater than zero:
   *
   * <pre>
   * &gt;&gt; Select({-3, 0, 1, 3, a}, #&gt;0&amp;)
   * {1,3}
   * </pre>
   *
   * <p>
   * <code>Select</code> works on an expression with any head:
   *
   * <pre>
   * &gt;&gt; Select(f(a, 2, 3), NumberQ)
   * f(2,3)
   * </pre>
   *
   * <p>
   * Nonatomic expression expected.
   *
   * <pre>
   * &gt;&gt; Select(a, True)
   * Select(a,True)
   * </pre>
   */
  /**
   * A count which is a positive integer beyond the machine range, like <code>10^30</code>: it is
   * a valid count, and one no expression reaches.
   */
  private static boolean isBeyondMachineCount(IExpr count) {
    return count.isInteger() && count.isPositive() && F.isNotPresent(count.toIntDefault());
  }

  private static final class Select extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        if (ast.arg1().isSparseArray()) {
          return engine.evaluate(ast.setAtCopy(1, ((ISparseArray) ast.arg1()).parts()));
        }
        if (ast.arg1().isASTOrAssociation()) {
          int maxNumberOfResults = Integer.MAX_VALUE;
          IAST list = (IAST) ast.arg1();
          IExpr predicateHead = ast.arg2();
          if (ast.isAST2()) {
            return list.select(x -> engine.evalTrue(predicateHead, x));
          } else if (ast.isAST3()) {
            IExpr arg3 = engine.evaluate(ast.arg3());
            if (!ast.arg3().isInfinity() && !isBeyondMachineCount(arg3)) {
              maxNumberOfResults = arg3.toMachineInt();
              if (maxNumberOfResults < 0) {
                // Non-negative integer or Infinity expected at position `1` in `2`.
                return Errors.printPositionMessage(S.Select, "innf", ast, 3, engine);
              }
              if (maxNumberOfResults == 0) {
                // no element, in the container of the argument: f() or an empty association
                return list.select(x -> false);
              }
            }
            return list.select(x -> engine.evalTrue(predicateHead, x), maxNumberOfResults);
          }
        }
        if (isPlainAtom(ast.arg1())) {
          // Nonatomic expression expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Select, "normal", ast, 1, engine);
        }
      } catch (IllegalArgumentException iae) {
        return Errors.printMessage(S.Select, iae, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * <code>Discard(list, crit)</code> - the elements of <code>list</code> for which
   * <code>crit</code> doesn't give <code>True</code>; <code>Discard(list, crit, n)</code> drops
   * only the first <code>n</code> elements which satisfy <code>crit</code>.
   */
  private static final class Discard extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // the rows of a sparse matrix are sparse arrays
      final IExpr arg1 =
          ast.arg1().isSparseArray() ? ((ISparseArray) ast.arg1()).parts() : ast.arg1();
      if (!arg1.isASTOrAssociation()) {
        return F.NIL;
      }
      IAST list = (IAST) arg1;
      IExpr crit = ast.arg2();
      int n = Integer.MAX_VALUE;
      if (ast.isAST3() && !ast.arg3().isInfinity() && !isBeyondMachineCount(ast.arg3())) {
        n = ast.arg3().toIntDefault();
        if (n < 0) {
          // Non-negative integer or Infinity expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Discard, "innf", ast, 3, engine);
        }
      }
      final int maxDropped = n;
      final int[] dropped = {0};
      return list.select(x -> {
        if (dropped[0] < maxDropped && engine.evalTrue(crit, x)) {
          dropped[0]++;
          return false;
        }
        return true;
      });
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }
  }

  private static final class SelectFirst extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {

      int argSize = ast.argSize();
      if (argSize > 1) {
        // a sparse array is searched like the list it represents
        IExpr arg1 = ast.arg1().isSparseArray() ? ast.arg1().normal(false) : ast.arg1();
        if (arg1.isASTOrAssociation()) {
          IAST list = (IAST) arg1;
          IExpr predicateHead = ast.arg2();
          IExpr defaultValue = F.CMissingNotFound;
          if (argSize == 3) {
            defaultValue = ast.arg3();
          }
          int index = list.indexOf(x -> engine.evalTrue(predicateHead, x));
          if (index > 0) {
            return list.get(index);
          }
          return defaultValue;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
    }
  }

  /**
   *
   *
   * <pre>
   * Split(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * splits <code>list</code> into collections of consecutive identical elements.
   *
   * </blockquote>
   *
   * <pre>
   * Split(list, test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * splits <code>list</code> based on whether the function <code>test</code> yields 'True' on
   * consecutive elements.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Split({x, x, x, y, x, y, y, z})
   * {{x,x,x},{y},{x},{y,y},{z}}
   *
   * &gt;&gt; Split({x, x, x, y, x, y, y, z}, x)
   * {{x},{x},{x},{y},{x},{y},{y},{z}}
   * </pre>
   *
   * <p>
   * Split into increasing or decreasing runs of elements
   *
   * <pre>
   * &gt;&gt; Split({1, 5, 6, 3, 6, 1, 6, 3, 4, 5, 4}, Less)
   * {{1,5,6},{3,6},{1,6},{3,4,5},{4}}
   *
   * &gt;&gt; Split({1, 5, 6, 3, 6, 1, 6, 3, 4, 5, 4}, Greater)
   * {{1},{5},{6,3},{6,1},{6,3},{4},{5,4}}
   * </pre>
   *
   * <p>
   * Split based on first element
   *
   * <pre>
   * &gt;&gt; Split({x -&gt; a, x -&gt; y, 2 -&gt; a, z -&gt; c, z -&gt; a}, First(#1) === First(#2) &amp;)
   * {{x-&gt;a,x-&gt;y},{2-&gt;a},{z-&gt;c,z-&gt;a}}
   *
   * &gt;&gt; Split({})
   * {}
   * </pre>
   */
  private static final class Split extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isAssociation()) {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Split, "normal", ast, 1, engine);
      }
      if (ast.arg1().isAST()) {
        IExpr predicateHead = S.Equal;
        if (ast.isAST2()) {
          predicateHead = ast.arg2();
        }
        BiPredicate<IExpr, IExpr> pred = Predicates.isBinaryTrue(predicateHead);
        IAST list = (IAST) ast.arg1();
        // the runs and the result keep the head of a general expression: Split(f(1,1,2)) gives
        // f(f(1,1),f(2))
        final IExpr head = list.head();

        IASTAppendable result = F.ast(head, 8);
        if (list.size() > 1) {
          IExpr current = list.arg1();
          IASTAppendable subResultList = F.ast(head, 8);
          result.append(subResultList);
          subResultList.append(current);
          for (int i = 2; i < list.size(); i++) {
            IExpr listElement = list.get(i);
            if (pred.test(current, listElement)) {
            } else {
              subResultList = F.ast(head, 8);
              result.append(subResultList);
            }
            subResultList.append(listElement);
            current = listElement;
          }
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * SplitBy(list, f)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * splits <code>list</code> into collections of consecutive elements that give the same result
   * when <code>f</code> is applied.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SplitBy(Range(1, 3, 1/3), Round)
   * {{1,4/3},{5/3,2,7/3},{8/3,3}}
   * {{1, 4 / 3}, {5 / 3, 2, 7 / 3}, {8 / 3, 3}}
   *
   * &gt;&gt; SplitBy({1, 2, 1, 1.2}, {Round, Identity})
   * {{{1}},{{2}},{{1},{1.2}}}
   *
   * &gt;&gt; SplitBy(Tuples({1, 2}, 3), First)
   * {{{1,1,1},{1,1,2},{1,2,1},{1,2,2}},{{2,1,1},{2,1,2},{2,2,1},{2,2,2}}}
   * </pre>
   */
  private static final class SplitBy extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg1().isASTOrAssociation()) {
        return splitByFunction(ast.arg2().makeList(), 1, (IAST) ast.arg1(), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    private @AllowNIL IExpr splitByFunction(IAST functorList, int pos, IAST list, EvalEngine engine) {
      if (pos >= functorList.size()) {
        return F.NIL;
      }
      IExpr functorHead = functorList.get(pos);
      final Function<IExpr, IExpr> function = x -> engine.evaluate(F.unaryAST1(functorHead, x));

      IASTAppendable result = F.ListAlloc(8);
      if (list.size() > 1) {
        IExpr last = function.apply(list.arg1());
        IExpr current;
        IASTAppendable temp = F.ListAlloc(8);

        temp.append(list.arg1());
        for (int i = 2; i < list.size(); i++) {
          IExpr listElement = list.get(i);
          current = function.apply(listElement);
          if (current.isSame(last)) {
          } else {
            IExpr subList = splitByFunction(functorList, pos + 1, temp, engine);
            if (subList.isPresent()) {
              result.append(subList);
            } else {
              result.append(temp);
            }
            temp = F.ListAlloc(8);
          }
          temp.append(listElement);
          last = current;
        }
        IExpr subList = splitByFunction(functorList, pos + 1, temp, engine);
        if (subList.isPresent()) {
          result.append(subList);
        } else {
          result.append(temp);
        }
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class Subdivide extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr arg1 = ast.arg1();
      if (ast.isAST1()) {
        int n = arg1.toIntDefault(-1);
        if (n <= 0) {
          // The number of subdivisions given in position `1` of `2` should be a positive
          // machine-sized integer.
          return Errors.printMessage(S.Subdivide, "sdmint", F.list(F.C1, ast), engine);
        }
        return F.subdivide(n);
      }
      IExpr arg2 = ast.arg2();
      if (ast.isAST2()) {
        int n = arg2.toIntDefault(-1);
        if (n <= 0) {
          // The number of subdivisions given in position `1` of `2` should be a positive
          // machine-sized integer.
          return Errors.printMessage(S.Subdivide, "sdmint", F.list(F.C2, ast), engine);
        }
        IAST factorList = subdivide(arg2, n);
        return factorList.map(x -> arg1.times(x), 1);
      }

      if (arg1.isList() && arg2.isList()) {
        if (arg1.size() != arg2.size()) {
          return F.NIL;
        }
      }
      IExpr arg3 = ast.arg3();
      int n = arg3.toIntDefault(-1);
      if (n <= 0) {
        // The number of subdivisions given in position `1` of `2` should be a positive
        // machine-sized integer.
        return Errors.printMessage(S.Subdivide, "sdmint", F.list(F.C3, ast), engine);
      }
      IAST factorList = subdivide(arg3, n);
      return factorList.map(x -> arg1.plus(arg2.times(x).subtract(arg1.times(x))), 1);
    }

    public static IAST subdivide(IExpr arg1, int n) {
      return IAST.range(0, n + 1).map(x -> x.divide(arg1), 1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * Table(expr, {i, n})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> with <code>i</code> ranging from <code>1</code> to <code>n
   * </code>, returning a list of the results.
   *
   * </blockquote>
   *
   * <pre>
   * Table(expr, {i, start, stop, step})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> with <code>i</code> ranging from <code>start</code> to <code>
   * stop</code>, incrementing by <code>step</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Table(expr, {i, {e1, e2, ..., ei}})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> with <code>i</code> taking on the values <code>e1, e2, ..., ei
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Table(x!, {x, 8})
   * {1,2,6,24,120,720,5040,40320}
   *
   * &gt;&gt; Table(x, {4})
   * {x,x,x,x}
   *
   * &gt;&gt; n=0
   * &gt;&gt; Table(n= n + 1, {5})
   * {1,2,3,4,5}
   *
   * &gt;&gt; Table(i, {i, 4})
   * {1,2,3,4}
   *
   * &gt;&gt; Table(i, {i, 2, 5})
   * {2,3,4,5}
   *
   * &gt;&gt; Table(i, {i, 2, 6, 2})
   * {2,4,6}
   *
   * &gt;&gt; Table(i, {i, Pi, 2*Pi, Pi / 2})
   * {Pi,3/2*Pi,2*Pi}
   *
   * &gt;&gt; Table(x^2, {x, {a, b, c}})
   * {a^2,b^2,c^2}
   * </pre>
   *
   * <p>
   * <code>Table</code> supports multi-dimensional tables:
   *
   * <pre>
   * &gt;&gt; Table({i, j}, {i, {a, b}}, {j, 1, 2})
   * {{{a,1},{a,2}},{{b,1},{b,2}}}
   *
   * &gt;&gt; Table(x, {x,0,1/3})
   * {0}
   *
   * &gt;&gt; Table(x, {x, -0.2, 3.9})
   * {-0.2,0.8,1.8,2.8,3.8}
   * </pre>
   */
  public static class Table extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Table[..., {Subscript[a, 1], 3}]: a subscript as the iterator variable, or a formal symbol
      IExpr localized =
          org.matheclipse.core.eval.util.Iterator.evaluateWithLocalizedVariables(ast, engine);
      if (localized != null) {
        return localized;
      }
      return evaluateTable(ast, F.CEmptyList, F.CEmptyList, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    /**
     * Test if an iterator position of <code>ast</code> holds neither a list, <code>{i, imax}</code>
     * or <code>{i, imin, imax}</code>, nor a bare symbol. A count like the <code>3</code> in
     * <code>Table(x, 3)</code> is valid for a table only, not for a sum or product.
     */
    protected static boolean hasInvalidIterator(IAST ast) {
      for (int i = 2; i < ast.size(); i++) {
        IExpr iterator = ast.get(i);
        if (!iterator.isList() && !iterator.isSymbol()) {
          return true;
        }
      }
      return false;
    }

    /**
     * Print the <code>reclim2</code> message of <code>head</code> for <code>expr</code>.
     *
     * @return {@link F#NIL}
     */
    protected static @AllowNIL IExpr recursionLimitMessage(ISymbol head, IAST expr, EvalEngine engine) {
      int recursionLimit = engine.getRecursionLimit();
      Errors.printMessage(head, "reclim2",
          F.list(recursionLimit < 0 ? F.CInfinity : F.ZZ(recursionLimit), expr), engine);
      return F.NIL;
    }

    /**
     * Generate a table from standard iterator notation.
     *
     * @param ast
     * @param resultList the result list to which the generated expressions should be appended.
     * @param defaultValue the default value used in the iterator
     * @param engine the current evaluation engine
     * @return {@link F#NIL} if no evaluation is possible
     */
    protected static @AllowNIL IExpr evaluateTable(final IAST ast, final IAST resultList, IExpr defaultValue,
        EvalEngine engine) {
      if (ast.size() <= 2) {
        return F.NIL;
      }
      return generate(ast.topHead(), ast, Iterator.createIterators(ast, false, engine), resultList,
          ast.arg1(), defaultValue, false, engine);
    }

    /**
     * Like {@link #evaluateTable(IAST, IAST, IExpr, EvalEngine)}, but an argument which is not a
     * list is taken as the only element of an iterator specification, and an iterator which does
     * not determine the values it iterates over aborts the generation instead of being skipped.
     *
     * @see Product
     * @see Sum
     */
    protected static @AllowNIL IExpr evaluateTableThrow(final IAST ast, final IAST resultList,
        IExpr defaultValue, EvalEngine engine) {
      if (ast.size() <= 2) {
        return F.NIL;
      }
      return generate(ast.topHead(), ast, Iterator.createIterators(ast, true, engine), resultList,
          ast.arg1(), defaultValue, true, engine);
    }

    /**
     * Evaluate only the last iterator in <code>iter</code> for <code>Sum()</code> or <code>
     * Product()</code> function calls.
     *
     * @param expr
     * @param iter the iterator function
     * @param resultList the result list to which the generated expressions should be appended.
     * @param defaultValue the default value used if the iterator is invalid
     * @param head the head to report a message for
     * @return {@link F#NIL} if no evaluation is possible
     * @see Product
     * @see Sum
     */
    protected static @AllowNIL IExpr evaluateLast(final IExpr expr, final IIterator<IExpr> iter,
        final IAST resultList, IExpr defaultValue, ISymbol head) {
      final List<IIterator<IExpr>> iterList = new ArrayList<IIterator<IExpr>>();
      iterList.add(iter);
      return generate(head, F.NIL, iterList, resultList, expr, defaultValue, false,
          EvalEngine.get());
    }

    /**
     * Run a {@link TableGenerator} over <code>iterList</code>, the shared tail of
     * {@link #evaluateTable(IAST, IAST, IExpr, EvalEngine)},
     * {@link #evaluateTableThrow(IAST, IAST, IExpr, EvalEngine)} and
     * {@link #evaluateLast(IExpr, IIterator, IAST, IExpr)}.
     *
     * @param head the head to report a message for
     * @param ast the function call with the iterators, or {@link F#NIL}
     * @param throwOnInvalidIterator abort on an iterator which does not determine its values
     * @return {@link F#NIL} if no evaluation is possible
     */
    private static @AllowNIL IExpr generate(ISymbol head, IAST ast, List<IIterator<IExpr>> iterList,
        final IAST resultList, IExpr expr, IExpr defaultValue, boolean throwOnInvalidIterator,
        EvalEngine engine) {
      final TableGenerator generator =
          new TableGenerator(iterList, resultList, new TableFunction(engine, expr), defaultValue);
      try {
        return throwOnInvalidIterator ? generator.tableThrowRecursive()
            : generator.tableRecursive();
      } catch (final ArrayIndexOutOfBoundsException e) {
        return Errors.printMessage(head, e, engine);
      } catch (final NoEvalException e) {
        // an iterator which does not determine the values it iterates over
        if (head == S.Table && ast.isPresent()) {
          // Iterator `1` does not have appropriate bounds.
          return Errors.printMessage(head, "iterb",
              F.list(ast.get(generator.fInvalidIterator + 2)), engine);
        }
      } catch (final ClassCastException | ArithmeticException e) {
        // ClassCastException: the iterators are generated only from IASTs
        // ArithmeticException example: division / by zero if step==-1
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }

    /**
     * Reindex an iterator whose step differs from <code>1</code> onto a fresh variable with step
     * <code>1</code>: <code>{var, from, to, step}</code> becomes
     * <code>{j, 0, Floor((to-from)/step)}</code> and <code>expr</code> is rewritten in terms of
     * <code>from + step*j</code>. The symbolic <code>Sum()</code> and <code>Product()</code>
     * engines all assume a step of <code>1</code>; this is what makes them applicable to a stepped
     * iterator.
     *
     * @param expr the summand or the factor
     * @param iterator an iterator with a lower limit, an upper limit and a step
     * @return <code>{rewrittenExpr, {j, 0, count}}</code> or {@link F#NIL} if the iterator cannot
     *         be reindexed
     * @see Product
     * @see Sum
     */
    protected static IAST reindexStepIterator(final IExpr expr, final IIterator<IExpr> iterator) {
      final ISymbol variable = iterator.getVariable();
      IExpr from = iterator.getLowerLimit();
      IExpr to = iterator.getUpperLimit();
      IExpr step = iterator.getStep();
      if (variable == null || from == null || to == null || step == null || step.isZero()
          || from.isDirectedInfinity() || to.isDirectedInfinity() || !step.isFree(variable, true)
          || !from.isFree(variable, true) || !to.isFree(variable, true)) {
        return F.NIL;
      }
      // F.Dummy(String) is not unique - two reindexings of the same variable name would both
      // produce "step$i" and the outer substitution could capture the inner iterator's variable
      ISymbol newVariable = F.Dummy(EvalEngine.uniqueName("step$" + variable.getSymbolName()));
      IExpr count = F.Floor(F.Divide(F.Subtract(to, from), step));
      IExpr rewritten =
          F.subst(expr, x -> x.equals(variable), F.Plus(from, F.Times(step, newVariable)));
      return F.List(rewritten, F.list(newVariable, F.C0, count));
    }

    /**
     * Determine all local variables of the iterators starting with index <code>2</code> in the
     * given <code>ast</code>.
     *
     * @param ast
     * @return the variable set of local variables
     */
    public static VariablesSet determineIteratorExprVariables(final IAST ast) {
      VariablesSet variableList = new VariablesSet();
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isVariable()) {
          variableList.add(arg);
        } else {
          if (arg.isList() && arg.size() >= 2 && arg.first().isVariable()) {
            variableList.add(arg.first());
          }
        }
      }
      return variableList;
    }

    /**
     * Disable the <code>Reap() and Sow()</code> mode temporary and evaluate an expression for the
     * given &quot;local variables list&quot;. If evaluation is not possible return the input
     * object.
     *
     * @param expr the expression which should be evaluated
     * @param localVariablesList a list of symbols which should be used as local variables inside
     *        the block
     * @return the evaluated object
     */
    public static IExpr evalBlockWithoutReap(IExpr expr, IAST localVariablesList) {
      EvalEngine engine = EvalEngine.get();
      java.util.List<IExpr> reapList = engine.getReapList();
      boolean quietMode = engine.isQuietMode();
      try {
        engine.setQuietMode(true);
        engine.setReapList(null);
        return engine.evalBlock(expr, localVariablesList);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // ignore
      } finally {
        engine.setReapList(reapList);
        engine.setQuietMode(quietMode);
      }
      return expr;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Tally(list)
   * </code>
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * <code>Tally(list, binaryPredicate)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the elements and their number of occurrences in <code>list</code> in a new result list.
   * The <code>binaryPredicate</code> tests if two elements are equivalent. <code>SameQ
   * </code> is used as the default <code>binaryPredicate</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; str=&quot;The quick brown fox jumps over the lazy dog&quot;;
   *
   * &gt;&gt; Tally(Characters(str)) // InputForm
   * {{&quot;T&quot;,1},{&quot;h&quot;,2},{&quot;e&quot;,3},{&quot; &quot;,8},{&quot;q&quot;,1},{&quot;u&quot;,2},{&quot;i&quot;,1},{&quot;c&quot;,1},{&quot;k&quot;,1},{&quot;b&quot;,1},{&quot;r&quot;,2},{&quot;o&quot;,4},{&quot;w&quot;,1},{&quot;n&quot;,1},{&quot;f&quot;,1},{&quot;x&quot;,1},{&quot;j&quot;,1},{&quot;m&quot;,1},{&quot;p&quot;,1},{&quot;s&quot;,1},{&quot;v&quot;,1},{&quot;t&quot;,1},{&quot;l&quot;,1},{&quot;a&quot;,1},{&quot;z&quot;,1},{&quot;y&quot;,1},{&quot;d&quot;,1},{&quot;g&quot;,1}}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Commonest.md">Commonest</a>, <a href="Counts.md">Counts</a>
   */
  private static final class Tally extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      // a Dataset walks as rows, not as a structure - see IASTDataset#normalizeDataset
      final IExpr tallyArg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (!tallyArg1.isListOrAssociation()) {
        // List expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
      }
      IAST list = (IAST) tallyArg1;
      if (list.isPresent()) {
        int size = ast.size();
        if (size == 2) {
          return tallySameQ(list);
        } else if (size == 3) {
          BiPredicate<IExpr, IExpr> biPredicate = Predicates.isBinaryTrue(ast.arg2());
          return tally(list, biPredicate);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

  }

  /**
   *
   *
   * <pre>
   * Take(expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code> with all but the first <code>n</code> leaves removed.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Take({a, b, c, d}, 3)
   * {a,b,c}
   *
   * &gt;&gt; Take({a, b, c, d}, -2)
   * {c,d}
   *
   * &gt;&gt; Take({a, b, c, d, e}, {2, -2})
   * {b,c,d}
   * </pre>
   *
   * <p>
   * Take a submatrix:
   *
   * <pre>
   * &gt;&gt; A = {{a, b, c}, {d, e, f}}
   * &gt;&gt; Take(A, 2, 2)
   * {{a,b},{d,e}}
   * </pre>
   *
   * <p>
   * Take a single column:
   *
   * <pre>
   * &gt;&gt; Take(A, All, {2})
   * {{b},{e}}
   *
   * &gt;&gt; Take(Range(10), {8, 2, -1})
   * {8,7,6,5,4,3,2}
   *
   * &gt;&gt; Take(Range(10), {-3, -7, -2})
   * {8,6,4}
   * </pre>
   *
   * <p>
   * Cannot take positions <code>-5</code> through <code>-2</code> in <code>{1, 2, 3, 4, 5, 6}
   * </code>.
   *
   * <pre>
   * &gt;&gt; Take(Range(6), {-5, -2, -2})
   * Take({1, 2, 3, 4, 5, 6}, {-5, -2, -2})
   * </pre>
   *
   * <p>
   * Nonatomic expression expected at position <code>1</code> in <code>Take(l, {-1})</code>.
   *
   * <pre>
   * &gt;&gt; Take(l, {-1})
   * Take(l,{-1})
   * </pre>
   *
   * <p>
   * Empty case
   *
   * <pre>
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {-1, -2})
   * {}
   *
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {0, -1})
   * {}
   *
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {1, 0})
   * {}
   *
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {2, 1})
   * {}
   *
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {1, 0, 2})
   * {}
   * </pre>
   *
   * <p>
   * Cannot take positions <code>1</code> through <code>0</code> in <code>{1, 2, 3, 4, 5}</code>.
   *
   * <pre>
   * &gt;&gt; Take({1, 2, 3, 4, 5}, {1, 0, -1})
   * Take({1, 2, 3, 4, 5}, {1, 0, -1})
   * </pre>
   */
  private static final class Take extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      // IAST evaledAST = (IAST) engine.evalAttributes(S.Take, ast);
      // if (evaledAST.isNIL()) {
      // evaledAST = ast;
      // }

      if (ast.arg1() instanceof ByteArrayExpr) {
        // bytes are taken from a byte array and what is taken is one again
        return byteArrayPart(ast, (ByteArrayExpr) ast.arg1(), engine);
      }
      if (ast.isAST2() && ast.arg1().isASTOrAssociation()) {
        IExpr from = F.NIL;
        IExpr to = F.NIL;
        final IExpr spec = ast.arg2();
        if (spec.isInteger()) {
          from = spec.isNegative() ? spec : F.C1;
          to = spec.isNegative() ? F.CN1 : spec;
        } else if ((spec.isList2() || spec.isList3()) && spec.first().isInteger()
            && spec.second().isInteger()) {
          from = spec.first();
          to = spec.second();
        }
        if (from.isPresent() && (((IInteger) from).abs().isGT(F.ZZ(Integer.MAX_VALUE))
            || ((IInteger) to).abs().isGT(F.ZZ(Integer.MAX_VALUE)))) {
          // a position beyond a machine integer is beyond every list
          // Cannot take positions `1` through `2` in `3`.
          return Errors.printMessage(S.Take, "take", F.List(from, to, ast.arg1()), engine);
        }
      }
      try {
        final ISequence[] sequ =
            Sequence.createSequences(ast, 2, ast.size(), "take", S.Take, engine);
        if (sequ == null) {
          return F.NIL;
        }
        if (ast.arg1().isASTOrAssociation()) {
          final IAST arg1 = (IAST) ast.arg1();
          if (arg1.isAssociation()) {
            return take((IAssociation) arg1, 0, sequ);
          }
          return take(arg1, 0, sequ);
        } else if (ast.arg1().isSparseArray()) {
          ISparseArray sparseArray = (ISparseArray) ast.arg1();
          if (sparseArray instanceof SparseArrayExpr) {
            int[] invalidLevel = new int[] {-1};
            SparseArrayExpr sparseTake =
                takeSparse((SparseArrayExpr) sparseArray, sequ, invalidLevel);
            if (sparseTake != null) {
              return sparseTake;
            }
            long totalSize = 1L;
            for (int d : sparseArray.getDimension()) {
              totalSize *= d;
            }
            final ISequence invalid = invalidLevel[0] < 0 ? null : sequ[invalidLevel[0]];
            if (invalid != null && (totalSize > Config.MAX_AST_SIZE || Sequence.range(invalid,
                sparseArray.getDimension()[invalidLevel[0]]) != null)) {
              // Cannot take positions `1` through `2` in `3`.
              return Errors.printMessage(S.Take, "take",
                  F.List(F.ZZ(invalid.getStartOffset()), F.ZZ(invalid.getEndOffset()),
                      ast.arg1()),
                  engine);
            }
          }
          // the invalid specifications give their messages from the dense form
          final IAST normal = sparseArray.normal(false);
          IAST take = take(normal, 0, sequ);
          try {
            ISparseArray result = F.sparseArray(take, sparseArray.getDefaultValue());
            if (result == null) {
              // F#sparseArray answers null rather than throwing when the dense list has no sparse
              // representation, which an empty one never has. Returning that straight to the
              // engine is what made Take answer null instead of an expression.
              if (take.size() <= 1) {
                // Cannot take positions `1` through `2` in `3`.
                return Errors.printMessage(S.Take, "take",
                    F.List(F.ZZ(sequ[0].getStart()), F.ZZ(sequ[0].getEnd() - 1), ast.arg1()),
                    engine);
              }
              return F.NIL;
            }
            return result;
          } catch (RuntimeException rex) {
            return F.NIL;
          }
        } else if (ast.arg1().isNumericArray()) {
          INumericArray numericArray = (INumericArray) ast.arg1();
          // TODO create numeric array directly instead of using Normal
          final IAST normal = numericArray.normal(false);
          IAST take = take(normal, 0, sequ);
          try {
            return NumericArrayExpr.newList(take, numericArray.getType());
          } catch (RangeException | TypeException rex) {
            return F.NIL;
          }
        } else {
          // Nonatomic expression expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
        }
      } catch (

      final ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final RuntimeException rex) {
        Errors.printMessage(S.Take, rex, EvalEngine.get());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    /**
     * Take the positions of the <code>sequenceSpecifications</code> from the stored entries of a
     * sparse array, without its dense form.
     *
     * @param invalidLevel set to the level of an invalid specification
     * @return <code>null</code> if a specification is invalid, so that the caller answers its
     *         message
     */
    private static SparseArrayExpr takeSparse(SparseArrayExpr sparseArray,
        final ISequence[] sequenceSpecifications, int[] invalidLevel) {
      final int[] dims = sparseArray.getDimension();
      final int levels = sequenceSpecifications.length;
      if (levels > dims.length) {
        return null;
      }
      final int[] start = new int[levels];
      final int[] step = new int[levels];
      final int[] count = new int[levels];
      for (int l = 0; l < levels; l++) {
        final int[] range = Sequence.range(sequenceSpecifications[l], dims[l]);
        if (range == null) {
          invalidLevel[0] = l;
          return null;
        }
        count[l] = Sequence.rangeCount(range);
        if (count[l] == 0) {
          // a sparse array has at least one position at each level
          invalidLevel[0] = l;
          return null;
        }
        start[l] = range[0];
        step[l] = range[2];
      }
      return sparseArray.takeRanges(start, step, count);
    }

    /**
     * The range of positions which <code>sequ</code> takes from <code>list</code>.
     *
     * @throws ArgumentTypeException if the specification doesn't fit the list
     * @see Sequence#range(ISequence, int)
     */
    private static int[] takeRange(ISequence sequ, IAST list) {
      final int[] range = Sequence.range(sequ, list.argSize());
      if (range == null) {
        // Cannot take positions `1` through `2` in `3`.
        String str = Errors.getMessage("take",
            F.list(F.ZZ(sequ.getStartOffset()), F.ZZ(Sequence.reportedEnd(sequ)), list),
            EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return range;
    }

    /**
     * Take the list elements according to the <code>sequenceSpecifications</code> for the list
     * indexes.
     *
     * @param list
     * @param level recursion level
     * @param sequenceSpecifications one or more ISequence specifications
     */
    private static IAST take(final IAST list, final int level,
        final ISequence[] sequenceSpecifications) {
      final int[] range = takeRange(sequenceSpecifications[level], list);
      final int size = list.size();
      final IASTAppendable resultList = list.copyHead(10 > size ? size : 10);
      final int newLevel = level + 1;
      final int end = range[1];
      final int step = range[2];
      // a negative step runs down to the end, a positive one up to it
      for (int i = range[0]; step < 0 ? i >= end : i <= end; i += step) {
        IExpr arg = list.get(i);
        if (sequenceSpecifications.length > newLevel) {
          if (arg.isAssociation()) {
            resultList.append(take((IAssociation) arg, newLevel, sequenceSpecifications));
          } else if (arg.isASTOrAssociation()) {
            resultList.append(take((IAST) arg, newLevel, sequenceSpecifications));
          } else {
            // List expected at position `1` in `2`.
            String str = Errors.getMessage("list", Errors.positionMessageArguments("list", list, i),
                EvalEngine.get());
            throw new ArgumentTypeException(str);
          }
        } else {
          resultList.append(arg);
        }
      }
      return resultList;
    }

    private static IAST take(final IAssociation assoc2, final int level,
        final ISequence[] sequenceSpecifications) {
      final int[] range = takeRange(sequenceSpecifications[level], assoc2);
      final int size = assoc2.size();
      final IASTAppendable resultAssoc = assoc2.copyHead(10 > size ? size : 10);
      final int newLevel = level + 1;
      final int end = range[1];
      final int step = range[2];
      for (int i = range[0]; step < 0 ? i >= end : i <= end; i += step) {
        appendTaken(resultAssoc, assoc2, i, newLevel, sequenceSpecifications);
      }
      return resultAssoc;
    }

    /**
     * Append the rule at position <code>i</code> of <code>assoc2</code> to
     * <code>resultAssoc</code>, with its value taken at the deeper levels of
     * <code>sequenceSpecifications</code> from <code>newLevel</code> on.
     */
    private static void appendTaken(final IASTAppendable resultAssoc, final IAssociation assoc2,
        int i, final int newLevel, final ISequence[] sequenceSpecifications) {
      IAST rule = assoc2.getRule(i);
      IExpr arg = rule.second();
      if (sequenceSpecifications.length > newLevel) {
        if (arg.isAssociation()) {
          resultAssoc.appendRule(
              F.Rule(rule.first(), take((IAssociation) arg, newLevel, sequenceSpecifications)));
        } else if (arg.isASTOrAssociation()) {
          resultAssoc.appendRule(
              F.Rule(rule.first(), take((IAST) arg, newLevel, sequenceSpecifications)));
        } else {
          // List expected at position `1` in `2`.
          String str = Errors.getMessage("list", Errors.positionMessageArguments("list", assoc2, i),
              EvalEngine.get());
          throw new ArgumentTypeException(str);
        }
      } else {
        resultAssoc.appendRule(rule);
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NHOLDREST);
    }
  }


  /**
   * The elements of <code>list</code> at the <code>n</code> positions of the largest (or smallest)
   * <code>values</code>, in that order.
   *
   * @param values the numeric values to compare, one per element of <code>list</code>
   * @param smallest <code>true</code> for the smallest values
   * @throws NoEvalException if two values cannot be compared
   */
  private static IAST takeByValues(IAST list, IAST values, int n, boolean smallest,
      EvalEngine engine) {
    LargestIndexComparator comparator = smallest ? new SmallestIndexComparator(values, engine)
        : new LargestIndexComparator(values, engine);
    Integer[] indexes = comparator.createIndexArray();
    Arrays.sort(indexes, comparator);
    int[] firstIndexes = new int[n];
    for (int i = 0; i < n; i++) {
      firstIndexes[i] = indexes[i];
    }
    return list.getItems(firstIndexes, firstIndexes.length);
  }

  /**
   * The number of elements which <code>TakeLargest</code>, <code>TakeSmallest</code> and their
   * <code>By</code> forms take from a list of <code>length</code> elements: <code>n</code>, or the
   * smaller one of <code>n</code> and <code>length</code> for <code>UpTo(n)</code>.
   *
   * @return <code>-1</code> if it isn't valid, after the message <code>insuff</code> for more
   *         elements than there are and <code>innfup</code> for another specification
   */
  private static int takeCount(IAST ast, int position, int length, EvalEngine engine) {
    final IExpr spec = ast.get(position);
    final boolean isUpTo = spec.isAST(S.UpTo, 2);
    final IExpr count = isUpTo ? spec.first() : spec;
    final boolean beyondMachineInt = count.isInfinity()
        || (count.isInteger() && count.isPositive() && F.isNotPresent(count.toIntDefault()));
    final int n = beyondMachineInt ? Integer.MAX_VALUE : count.toMachineInt();
    if (n < 0) {
      // Non-negative integer, Infinity or valid UpTo specification expected instead of `1`.
      Errors.printMessage(ast.topHead(), "innfup", F.list(spec), engine);
      return -1;
    }
    if (isUpTo) {
      return Math.min(n, length);
    }
    if (n > length) {
      // Cannot take `1` element(s) from a list of length `2`.
      Errors.printMessage(ast.topHead(), "insuff", F.list(spec, F.ZZ(length)), engine);
      return -1;
    }
    return n;
  }

  /**
   * The elements of <code>list</code> with the <code>n</code> last (or first) <code>values</code>
   * in the <code>ordering</code>, the largest (or smallest) first. Elements with equal values keep
   * their order.
   */
  private static @AllowNIL IExpr takeByOrdering(IAST list, IExpr values, int n,
      boolean smallest, Comparator<IExpr> ordering) {
    if (!values.isListOrAssociation() || values.argSize() != list.argSize()) {
      return F.NIL;
    }
    final IAST valueList = (IAST) values;
    int[] firstIndexes = Comparators.firstIndexes(valueList.argSize(), n,
        (i, j) -> smallest ? ordering.compare(valueList.get(i + 1), valueList.get(j + 1))
            : ordering.compare(valueList.get(j + 1), valueList.get(i + 1)));
    for (int i = 0; i < firstIndexes.length; i++) {
      firstIndexes[i]++;
    }
    return list.getItems(firstIndexes, n);
  }

  /** <code>TakeLargest(list, n)</code> and <code>TakeSmallest(list, n)</code> */
  private static final class TakeLargestSmallest extends AbstractEvaluator {

    /** <code>true</code> for <code>TakeSmallest</code> */
    private final boolean smallest;

    TakeLargestSmallest(boolean smallest) {
      this.smallest = smallest;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST2() || ast.isAST3()) {
        // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows. Asked before anything
        // else because the cleaning below reads a dataset as a plain AST and hands N something it
        // cannot make a number of, which aborted the evaluation rather than declining it
        IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
        if (onRows.isPresent()) {
          return onRows;
        }
        if (ast.arg1() instanceof SparseArrayExpr) {
          return ofFewDefaults(ast, 2, engine);
        }
        try {
          if (ast.arg1().isASTOrAssociation()) {
            IAST cleanedList = cleanList((IAST) ast.arg1());
            try {
              int n = takeCount(ast, 2, cleanedList.argSize(), engine);
              if (n >= 0) {
                if (ast.isAST3()) {
                  return takeByOrdering(cleanedList, cleanedList, n, smallest,
                      new Predicates.IsBinaryFalse(ast.arg3(), engine));
                }
                IExpr temp = engine.evalN(cleanedList);
                if (temp.isListOrAssociation()) {
                  return takeByValues(cleanedList, (IAST) temp, n, smallest, engine);
                }
              }
            } catch (NoEvalException neex) {
              // the values are not all real: numbers in their order, then other expressions
              return takeByOrdering(cleanedList, cleanedList,
                  takeCount(ast, 2, cleanedList.argSize(), engine), smallest,
                  new Predicates.IsBinaryFalse(S.NumericalOrder, engine));
            }
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(ast.topHead(), rex, EvalEngine.get());
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /** <code>TakeLargestBy(list, f, n)</code> and <code>TakeSmallestBy(list, f, n)</code> */
  private static final class TakeLargestSmallestBy extends AbstractEvaluator {

    /** <code>true</code> for <code>TakeSmallestBy</code> */
    private final boolean smallest;

    TakeLargestSmallestBy(boolean smallest) {
      this.smallest = smallest;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      if (ast.isAST3() || ast.argSize() == 4) {
        if (ast.arg1() instanceof SparseArrayExpr) {
          return ofFewDefaults(ast, 3, engine);
        }
        try {
          if (ast.arg1().isASTOrAssociation()) {
            IAST cleanedList = cleanList((IAST) ast.arg1());
            int n = takeCount(ast, 3, cleanedList.argSize(), engine);
            if (n >= 0) {
              if (StructureFunctions.isFunctionList(ast.arg2())) {
                // the first function whose values differ decides
                IAST keys = F.mapRange(1, cleanedList.size(),
                    i -> StructureFunctions.sortKey(ast.arg2(), cleanedList.get(i), engine));
                return takeByOrdering(cleanedList, keys, n, smallest,
                    ast.isAST3() ? Comparators.CANONICAL_COMPARATOR
                        : new Predicates.IsBinaryFalse(ast.arg4(), engine));
              }
              IAST list = cleanedList.mapThread(F.unary(ast.arg2(), F.Slot1), 1);
              if (ast.argSize() == 4) {
                return takeByOrdering(cleanedList, engine.evaluate(list), n, smallest,
                    new Predicates.IsBinaryFalse(ast.arg4(), engine));
              }
              IExpr temp = engine.evalN(list);
              if (temp.isListOrAssociation()) {
                list = (IAST) temp;
                try {
                  return takeByValues(cleanedList, list, n, smallest, engine);
                } catch (NoEvalException neex) {
                  // Values `1` produced by the function `2` cannot be used for numerical sorting
                  // because they are not all real.
                  return Errors.printMessage(ast.topHead(), "tbnval", F.list(list, ast.arg2()),
                      engine);
                }
              }
            }
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(ast.topHead(), rex, EvalEngine.get());
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the third entry declares the operator form: TakeLargestBy[f, n][list] becomes
      // TakeLargestBy[list, f, n], rewritten by EvalEngine#checkBuiltinArguments. The guard that
      // used to stand in for this asked isAST2(), which F#operatorForm1Append can never accept
      return ARGS_2_4_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class TakeList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        return ast.arg1();
      }
      if (ast.argSize() > 1) {
        IExpr result = ast.arg1();
        for (int i = 2; i < ast.size(); i++) {
          result = mapProcess(result, ast.get(i), i - 2, i - 2, engine);
          if (result.isNIL()) {
            return F.NIL;
          }
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * Maps the sequence partition process over `expr` at the required `mapLevel`.
     */
    private static @AllowNIL IExpr mapProcess(IExpr expr, IExpr seq, int depth, int mapLevel,
        EvalEngine engine) {
      if (mapLevel == 0) {
        return process(expr, seq, depth, engine);
      }
      if (expr.isASTOrAssociation()) {
        IAST ast = (IAST) expr;
        IASTAppendable res = ast.copyHead();
        if (ast.isAssociation()) {
          for (int i = 1; i < ast.size(); i++) {
            IAST rule = ((IAssociation) ast).getRule(i);
            IExpr mapped = mapProcess(rule.second(), seq, depth, mapLevel - 1, engine);
            if (mapped.isNIL())
              return F.NIL;
            res.append(F.Rule(rule.first(), mapped));
          }
        } else {
          for (int i = 1; i < ast.size(); i++) {
            IExpr mapped = mapProcess(ast.get(i), seq, depth, mapLevel - 1, engine);
            if (mapped.isNIL())
              return F.NIL;
            res.append(mapped);
          }
        }
        return res;
      }
      return F.NIL;
    }

    /**
     * Applies `seq` partitioning to the inner elements at `depth` and transposes the newly
     * generated chunks to the outside of the current evaluation block.
     */
    private static @AllowNIL IExpr process(IExpr expr, IExpr seq, int depth, EvalEngine engine) {
      if (depth == 0) {
        return splitList1D(expr, seq, engine);
      }
      if (!expr.isASTOrAssociation() && !expr.isSparseArray()) {
        return F.NIL;
      }

      IAST ast;
      if (expr.isSparseArray()) {
        ast = ((ISparseArray) expr).normal(false);
      } else {
        ast = (IAST) expr;
      }

      List<IAST> mapped = new ArrayList<>();
      int L = -1;

      if (ast.isAssociation()) {
        for (int i = 1; i < ast.size(); i++) {
          IAST rule = ((IAssociation) ast).getRule(i);
          IExpr processed = process(rule.second(), seq, depth - 1, engine);
          if (processed.isNIL())
            return F.NIL;
          IAST processedAST = (IAST) processed;
          if (L == -1)
            L = processedAST.argSize();
          mapped.add(processedAST);
        }
      } else {
        for (int i = 1; i < ast.size(); i++) {
          IExpr processed = process(ast.get(i), seq, depth - 1, engine);
          if (processed.isNIL())
            return F.NIL;
          IAST processedAST = (IAST) processed;
          if (L == -1)
            L = processedAST.argSize();
          mapped.add(processedAST);
        }
      }

      if (L == -1) {
        if (!seq.isList())
          return F.NIL;
        L = ((IAST) seq).argSize();
      }

      // Transpose dimensions: pull the generated chunk dimension (L) to the outside
      IASTAppendable result = F.ListAlloc(L);
      for (int c = 1; c <= L; c++) {
        IASTAppendable col = ast.copyHead();
        if (ast.isAssociation()) {
          for (int r = 0; r < mapped.size(); r++) {
            IExpr key = ((IAssociation) ast).getKey(r + 1);
            col.append(F.Rule(key, mapped.get(r).get(c)));
          }
        } else {
          for (int r = 0; r < mapped.size(); r++) {
            col.append(mapped.get(r).get(c));
          }
        }
        result.append(col);
      }
      return result;
    }

    private static void copyElements(IAST source, IASTAppendable dest, int start, int end) {
      if (source.isAssociation() && dest.isAssociation()) {
        IAssociation assocSource = (IAssociation) source;
        IAssociation assocDest = (IAssociation) dest;
        for (int j = start; j < end; j++) {
          assocDest.appendRule(assocSource.getRule(j));
        }
      } else {
        for (int j = start; j < end; j++) {
          dest.append(source.getRule(j));
        }
      }
    }

    private static @AllowNIL IExpr splitList1D(IExpr listExpr, IExpr seqsExpr, EvalEngine engine) {
      if (!listExpr.isASTOrAssociation() && !listExpr.isSparseArray()) {
        return F.NIL;
      }
      IAST list;
      if (listExpr.isSparseArray()) {
        list = ((ISparseArray) listExpr).normal(false);
      } else {
        list = (IAST) listExpr;
      }

      if (!seqsExpr.isList()) {
        return F.NIL;
      }
      IAST seqs = (IAST) seqsExpr;
      IASTAppendable result = F.ListAlloc(seqs.size());
      IAST currentList = list;

      for (int i = 1; i < seqs.size(); i++) {
        IExpr spec = seqs.get(i);
        IASTAppendable taken = currentList.copyHead();
        IASTAppendable remainder = currentList.copyHead();

        if (spec.isInteger()) {
          int n = spec.toIntDefault();
          if (!F.isPresent(n)) {
            return F.NIL;
          }
          if (n >= 0) {
            if (n > currentList.argSize()) {
              // Cannot take list `1` of sequence specifications at level `2` of `3`.
              return Errors.printMessage(S.TakeList, "iseqs", F.list(seqs, F.C1, currentList),
                  EvalEngine.get());
            }
            copyElements(currentList, taken, 1, n + 1);
            copyElements(currentList, remainder, n + 1, currentList.size());
          } else {
            int nAbs = -n;
            if (nAbs > currentList.argSize()) {
              // Cannot take list `1` of sequence specifications at level `2` of `3`.
              return Errors.printMessage(S.TakeList, "iseqs", F.list(seqs, F.C1, currentList),
                  EvalEngine.get());
            }
            int split = currentList.size() - nAbs;
            copyElements(currentList, taken, split, currentList.size());
            copyElements(currentList, remainder, 1, split);
          }
        } else if (spec == S.All) {
          copyElements(currentList, taken, 1, currentList.size());
        } else if (spec.isAST(S.UpTo, 2)) {
          int k = spec.first().toMachineInt();
          if (k < 0) {
            return F.NIL;
          }
          int n = Math.min(k, currentList.argSize());
          copyElements(currentList, taken, 1, n + 1);
          copyElements(currentList, remainder, n + 1, currentList.size());
        } else {
          return F.NIL;
        }
        result.append(taken);
        currentList = remainder;
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static final class TakeWhile extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isASTOrAssociation()) {
        return takeWhile((IAST) arg1, arg2, engine);
      }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    private static IExpr takeWhile(IAST astOrAssociation, IExpr arg2, EvalEngine engine) {
      IASTAppendable result = astOrAssociation.copyHead();
      for (int i = 1; i < astOrAssociation.size(); i++) {
        IExpr x = astOrAssociation.getRule(i);
        if (astOrAssociation.isAssociation()) {
          IExpr rhs = x.second();
          if (engine.evalTrue(arg2, rhs)) {
            result.append(x);
          } else {
            break;
          }
        } else if (engine.evalTrue(arg2, x)) {
          result.append(x);
        } else {
          break;
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }


  /**
   *
   *
   * <pre>
   * Total(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds all values in <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Total(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds all values up to level <code>n</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Total(list, {n})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * totals only the values at level <code>{n}</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Total({1, 2, 3})
   * 6
   *
   * &gt;&gt; Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}})
   * {12,15,18}
   *
   * &gt;&gt; Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}}, 2)
   * 45
   *
   * &gt;&gt; Total({{1, 2, 3}, {4, 5, 6}, {7, 8 ,9}}, {2})
   * {6,15,24}
   * </pre>
   */
  private static final class Total extends AbstractFunctionEvaluator {

    private static class TotalLevelSpecification extends VisitorLevelSpecification {
      public TotalLevelSpecification(final Function<IExpr, IExpr> function,
          final IExpr unevaledLevelExpr, boolean includeHeads, final EvalEngine engine) {
        super(function, unevaledLevelExpr, includeHeads, engine);
      }

      public TotalLevelSpecification(final Function<IExpr, IExpr> function, final int level,
          final boolean includeHeads) {
        super(function, level, includeHeads);
      }

      @Override
      public IASTMutable createResult(IAST ast, final IExpr x) {
        if (x.isASTOrAssociation()) {
          // a machine matrix can't hold the sum of a row, which isn't evaluated yet
          return super.createResult(ast, x);
        }
        return ast.setAtCopy(0, S.Plus);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 2 && ast.last().isRuleAST() && ast.last().first() == S.Method) {
        // the summation method doesn't change the exact or machine sums
        return engine.evaluate(ast.most());
      }
      if (ast.argSize() >= 2 && isEmptyOptions(ast.last())) {
        return engine.evaluate(ast.most());
      }
      if (ast.argSize() == 3) {
        // only a Method option may follow the level specification
        // `1` called with `2` arguments; `3` or `4` arguments are expected.
        return Errors.printMessage(S.Total, "argt", F.List(S.Total, F.C3, F.C1, F.C2), engine);
      }

      if (ast.isAST2() && ast.arg1().isList() && ast.arg2().isList1()
          && ast.arg2().first().isInteger()) {
        // {n}, a single level
        if (ast.arg1().argSize() == 0) {
          return F.C0;
        }
        final int single = ast.arg2().first().toIntDefault();
        if (F.isPresent(single) && Math.abs(single) > listDepth(ast.arg1())) {
          // there is no such level
          return ast.arg1();
        }
      }

      VisitorLevelSpecification level = null;
      Function<IExpr, IExpr> tf = x -> x.isASTOrAssociation() ? ((IAST) x).setAtCopy(0, S.Plus) : x;

      if (ast.isAST2()) {
        level = new TotalLevelSpecification(tf, ast.arg2(), false, engine);
        // increment level because we select only subexpressions
      } else {
        level = new TotalLevelSpecification(tf, 1, false);
      }

      // a QuantityArray is totalled as the array of quantities it stands for
      IExpr arg1 = QuantityFunctions.normalizeQuantityArray(ast.arg1());
      if (isPlainAtom(arg1)) {
        // the total of a number is the number; a symbol may stand for a list
        return arg1.isSymbol() ? F.NIL : arg1;
      }
      if (arg1.isNumericArray()) {
        // the sums are ordinary numbers and lists
        return NumericArrayExpr.evalNormal(ast, false, engine);
      }
      if (arg1.isSparseArray()) {
        ISparseArray sparseArray = (ISparseArray) arg1;
        final int depth = sparseArray.getDimension().length;
        final int[] levels = totalLevels(ast, depth);
        if (levels != null) {
          final IExpr total = ((SparseArrayExpr) sparseArray).totalLevels(levels[0], levels[1],
              terms -> compensatedSum(terms, engine)
                  .orElseGet(() -> engine.evaluate(terms.setAtCopy(0, S.Plus))));
          return total.isSparseArray() ? total.normal(false) : total;
        }
        arg1 = sparseArray.normal(false);
      }
      // the rows of a Dataset are what there is to total; the level visitor below cannot walk the
      // dataset itself - see IASTDataset#normalizeDataset
      arg1 = IASTDataset.normalizeDataset(arg1);
      if (arg1.isList() && (ast.isAST1() || ast.arg2().isOne())) {
        IExpr machineSum = compensatedSum((IAST) arg1, engine);
        if (machineSum.isPresent()) {
          return machineSum;
        }
      }
      if ((arg1.isList() || arg1.isAssociation()) && ast.isAST2()) {
        // Total over the levels 1..n only adds up the elements of nested lists and the values of
        // associations: f(1,2) or z^2 at a deeper level are elements, not collections to total
        IExpr arg2 = ast.arg2();
        int n = arg2.isInfinity() || arg2.isMinusOne() ? Integer.MAX_VALUE : arg2.toIntDefault();
        if (n >= 2) {
          // exact numbers are added up as they are met, without a sum of every element
          IRational exactSum = exactTotal(arg1, n, F.C0, engine);
          if (exactSum != null) {
            return exactSum;
          }
          IASTAppendable sum = F.PlusAlloc(16);
          totalElements(arg1, n, sum);
          IExpr machineSum = compensatedSum(sum, engine);
          if (machineSum.isPresent()) {
            return machineSum;
          }
          return engine.evaluate(sum);
        }
      }
      if (arg1 instanceof ASTSeriesData) {
        // A series answers a size of seven and serves every position, so the level visitor below
        // reads its variable, expansion point, coefficient list, exponents and denominator as if
        // they were elements of a collection and adds them together - Total(SeriesData(x,0,{1},0,
        // 3,1)) came out as {5+x}. They are the fields of an object, not a list of terms, and
        // there is no total of a series to give.
        return F.NIL;
      }
      if (arg1.isASTOrAssociation()) {
        // increment level because we select only subexpressions
        level.incCurrentLevel();
        IExpr temp = ((IAST) arg1).copyAST().accept(level);
        if (temp.isPresent()) {
          try {
            if (temp.isListableAST() && temp.exists(x -> x.isList())) {
              IAST total = (IAST) temp;
              IExpr resultList = engine.threadASTListArgs(total, S.Total, "tllen");
              if (resultList.isPresent()) {
                return engine.evaluate(resultList);
              } else {
                return F.NIL;
              }
            }
            return engine.evaluate(temp);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            Errors.printMessage(S.Total, rex, EvalEngine.get());
            return F.NIL;
          }
        }
      }

      return F.NIL;
    }

    /** Whether <code>options</code> is a list of options without an option. */
    private static boolean isEmptyOptions(IExpr options) {
      return options.isList() && ((IAST) options).forAll(x -> isEmptyOptions(x));
    }

    /** The largest number of nested lists. */
    private static int listDepth(IExpr expr) {
      int depth = 0;
      if (expr.isList()) {
        for (IExpr element : (IAST) expr) {
          depth = Math.max(depth, listDepth(element));
        }
        depth++;
      }
      return depth;
    }

    /**
     * The first and the last level of a <code>Total</code> of an array with <code>depth</code>
     * levels.
     *
     * @return <code>null</code> if the second argument is another level specification
     */
    private static int[] totalLevels(IAST ast, int depth) {
      if (ast.isAST1()) {
        return new int[] {1, 1};
      }
      final IExpr arg2 = ast.arg2();
      if (arg2.isInfinity()) {
        return new int[] {1, depth};
      }
      final boolean single = arg2.isList1();
      final int n = (single ? arg2.first() : arg2).toIntDefault();
      if (n < 1 || (single && n > depth)) {
        return null;
      }
      return new int[] {single ? n : 1, Math.min(n, depth)};
    }

    /**
     * The sum of the terms <code>terms.get(1), ..., terms.get(argSize)</code> with the machine
     * numbers added by Neumaier's compensated summation, which carries the rounding error of every
     * addition along: <code>Total(Table(0.1, 10))</code> is <code>1.0</code>, where adding the
     * elements one after the other gives <code>0.9999999999999999</code>. Real and imaginary parts
     * of machine complex numbers are summed separately, exact numbers stay exact until they meet
     * the machine sum, and the terms which aren't numbers are added to it with <code>Plus</code>.
     *
     * @param terms the terms; the head is ignored
     * @return {@link F#NIL} if there are less than two terms, no machine number, an arbitrary
     *         precision number, a term which <code>Plus</code> threads over (a list, association,
     *         sparse or numeric array), or if the machine sum is infinite or NaN: the plain sum
     *         knows what to do with them
     */
    private static @AllowNIL IExpr compensatedSum(IAST terms, EvalEngine engine) {
      final int size = terms.argSize();
      if (size < 2) {
        return F.NIL;
      }
      boolean hasMachineNumber = false;
      for (int i = 1; i <= size; i++) {
        IExpr term = terms.get(i);
        if (term.isNumber()) {
          if ((term instanceof Num || term instanceof ComplexNum) && term.isMachineNumber()) {
            hasMachineNumber = true;
          } else if (!term.isExactNumber()) {
            return F.NIL;
          }
        } else if (term.isListOrAssociation() || term.isSparseArray() || term.isNumericArray()) {
          return F.NIL;
        }
      }
      if (!hasMachineNumber) {
        return F.NIL;
      }
      final NumberAccumulator accumulator = NumberAccumulator.sum(F.PlusAlloc(4), false);
      for (int i = 1; i <= size; i++) {
        accumulator.add(terms.get(i));
      }
      final INumber number = accumulator.number();
      if (!isFiniteMachineNumber(number)) {
        return F.NIL;
      }
      final IExpr result = accumulator.result();
      if (accumulator.isNumeric()) {
        return result;
      }
      try {
        return engine.evaluate(result);
      } catch (RuntimeException rex) {
        // like the plain sum: an error in Plus is reported by Total, which stays unevaluated
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Total, rex, engine);
        return F.NIL;
      }
    }

    /** <code>true</code> for a machine number with finite real and imaginary parts. */
    private static boolean isFiniteMachineNumber(INumber number) {
      if (number instanceof Num) {
        return Double.isFinite(((Num) number).doubleValue());
      }
      if (number instanceof ComplexNum) {
        return Double.isFinite(((ComplexNum) number).getRealPart())
            && Double.isFinite(((ComplexNum) number).getImaginaryPart());
      }
      // an arbitrary precision number
      return false;
    }

    /**
     * Add the elements of <code>expr</code> down to level <code>depth</code> to
     * <code>sum</code>, going through lists and the values of associations only.
     *
     * @return <code>null</code> if an element is no integer or fraction
     */
    private static IRational exactTotal(IExpr expr, int depth, IRational sum, EvalEngine engine) {
      if (depth > 0 && (expr.isList() || expr.isAssociation())) {
        IAST collection = (IAST) expr;
        engine.checkTimeLimit();
        for (int i = 1; i < collection.size(); i++) {
          // the value of a rule of an association
          sum = exactTotal(collection.get(i), depth - 1, sum, engine);
          if (sum == null) {
            return null;
          }
        }
        return sum;
      }
      return expr instanceof IRational ? sum.add((IRational) expr) : null;
    }

    /**
     * Append the elements of <code>expr</code> down to level <code>depth</code> to
     * <code>sum</code>, going through lists and the values of associations only.
     */
    private static void totalElements(IExpr expr, int depth, IASTAppendable sum) {
      if (depth > 0 && (expr.isList() || expr.isAssociation())) {
        IAST collection = (IAST) expr;
        for (int i = 1; i < collection.size(); i++) {
          // the value of a rule of an association
          totalElements(collection.get(i), depth - 1, sum);
        }
        return;
      }
      sum.append(expr);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }


  /**
   * <code>UpTo(n)</code> - at most <code>n</code> elements. A real number with an integer value is
   * that integer: <code>UpTo(3.0)</code> is <code>UpTo(3)</code>.
   */
  private static final class UpTo extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = Sequence.integerValuedReal(ast.arg1());
      return n == ast.arg1() ? F.NIL : ast.setAtCopy(1, n);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * Union(set1, set2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the union set from <code>set1</code> and <code>set2</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Union_(set_theory)">Wikipedia - Union (set
   * theory)</a><br>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Union({1,2,3},{2,3,4})
   * {1,2,3,4}
   * </pre>
   */
  private static final class Union extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize == 0) {
        // the union of no lists is empty, Union@@{} is {}
        return F.CEmptyList;
      }
      if (argSize > 0) {
        // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows, which takes the rows of
        // every dataset argument so that Union[dataset1, dataset2] works as well as Union[dataset]
        IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
        if (onRows.isPresent()) {
          return onRows;
        }
        final BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(option[0], engine);
        SameTestComparator sameTest = new Comparators.SameTestComparator(test);
        if (argSize == 1) {
          return sortedUnion1(ast.arg1(), option[0], sameTest);
        }

        if (ast.arg1().isASTOrAssociation()) {
          if (ast.exists(x -> !x.isASTOrAssociation(), 2)) {
            return F.NIL;
          }
          IAST result = ((IAST) ast.arg1());
          IExpr head1 = result.head();
          for (int i = 2; i < argSize + 1; i++) {
            IAST expr = (IAST) ast.get(i);
            if (!expr.head().equals(head1)) {
              // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
              return Errors.printMessage(S.Union, "heads2",
                  F.List(expr.head(), head1, F.ZZ(i), F.ZZ(1)), engine);
            }
            if (option[0] == S.Automatic) {
              result = union(head1, result, expr);
            } else {
              result = union(head1, result, expr, sameTest);
            }
          }
          return result;
        }
      }
      return F.NIL;
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }

  }

  /**
   * Fold the list from <code>start</code> index including to <code>end</code> index excluding into
   * the <code>resultCollection</code>. If the <i>binaryFunction</i> returns <code>null</code>, the
   * left element will be added to the result list, otherwise the result will be <i>folded</i> again
   * with the next element in the list.
   *
   * @param expr initial value. If <code>null</code>use first element of list as initial value.
   * @param list
   * @param start
   * @param end
   * @param binaryFunction
   * @param resultCollection
   */
  public static IAST foldLeft(final IExpr expr, final IAST list, final int start, final int end,
      final BiFunction<IExpr, IExpr, ? extends IExpr> binaryFunction,
      final IASTAppendable resultCollection) {
    if (start < end) {
      IExpr elem;
      int from = start;
      if (expr != null) {
        elem = expr;
        resultCollection.append(elem);
      } else {
        if (resultCollection.isAssociation()) {
          resultCollection.appendRule(list.getRule(from));
          elem = list.getRule(from++).second();
        } else {
          resultCollection.append(list.get(from));
          elem = list.get(from++);
        }
      }

      IExpr temp = elem;
      for (int i = from; i < end; i++) {
        IExpr x = list.getRule(i);
        if (resultCollection.isAssociation()) {
          IExpr val = x.second();
          temp = binaryFunction.apply(temp, val);
          resultCollection.appendRule(F.Rule(x.first(), temp));
        } else {
          temp = binaryFunction.apply(temp, x);
          resultCollection.append(temp);
        }
      }
      // list.forEach( i -> {
      // IExpr x = list.getRule(i);
      // if (resultCollection.isAssociation()) {
      // IExpr val = x.second();
      // temp[0] = binaryFunction.apply(temp[0], val);
      // resultCollection.appendRule(F.Rule(x.first(), temp[0]));
      // } else {
      // temp[0] = binaryFunction.apply(temp[0], x);
      // resultCollection.append(temp[0]);
      // }
      // return temp[0];
      // });
    }
    return resultCollection;
  }

  /**
   * Assign the evaluated modified part to symbol.
   *
   * @param symbol
   * @param part the <code>Part(symbol,...)</code> expression
   * @param header <code>Append</code> or <code>Prepend</code>
   * @param ast
   * @param engine
   * @return
   */
  private static IExpr assignPartTo(ISymbol symbol, IAST part, IBuiltInSymbol header,
      final IAST ast, EvalEngine engine) {
    if (symbol.hasAssignedSymbolValue()) {
      IExpr arg2 = engine.evaluate(ast.arg2());
      IExpr partAppend = engine.evaluate(F.binaryAST2(header, part, arg2));
      engine.evaluate(F.Set(part, partAppend));
      return partAppend;
    }
    // `1` is not a variable with a value, so its value cannot be changed.
    return Errors.printMessage(ast.topHead(), "rvalue", F.list(symbol), engine);
  }

  /**
   * Create the (ordered) intersection set from both ASTs.
   *
   * @param ast1 first AST set
   * @param ast2 second AST set
   * @return the intersection set of the sets ast1 and ast2
   */
  public static IAST intersection(IExpr head, IAST ast1, IAST ast2) {
    if (ast1.isEmpty() || ast2.isEmpty()) {
      return head == S.List ? F.CEmptyList : F.headAST0(head);
    }
    final IAST smaller = ast1.size() > ast2.size() ? ast2 : ast1;
    final IASTMutable larger = (smaller == ast1 ? ast2 : ast1).copy();
    final SortedSet<IExpr> set = smaller.asSortedSet(Comparators.CANONICAL_COMPARATOR);
    final IASTAppendable result = F.ast(head, Math.max(smaller.size() / 10, 2));
    larger.sortInplace(Comparators.REVERSE_CANONICAL_COMPARATOR);
    for (final IExpr expr : larger) {
      if (set.remove(expr)) {
        result.append(expr);
      }
    }
    return result;
  }

  /**
   * Create the (ordered) intersection set from both ASTs.
   * 
   * @param head
   * @param ast1 first AST set
   * @param ast2 second AST set
   * @param sameTest comparator for identifying the same objects
   * @return the intersection set of the sets ast1 and ast2 according to the <code>sameTest</code>
   */
  public static IAST intersection(IExpr head, IAST ast1, IAST ast2,
      SameTestComparator sameTest) {
    if (ast1.isEmpty() || ast2.isEmpty()) {
      if (head == S.List) {
        return F.CEmptyList;
      }
      return F.headAST0(head);
    }
    IAST smaller = ast1;
    IAST larger = ast2;
    if (smaller.size() > larger.size()) {
      IAST temp = smaller;
      smaller = larger;
      larger = temp;
    }
    final List<IExpr> rest = new ArrayList<>();
    firstOfEachClass(S.List, EvalAttributes.copySort(smaller), sameTest)
        .forEach(x -> {
          rest.add(x);
        });
    IASTAppendable result = F.ast(head, Math.max(smaller.size() / 10, 2));
    IASTMutable largerCopy = larger.copy();
    largerCopy.sortInplace(Comparators.REVERSE_CANONICAL_COMPARATOR);
    for (final IExpr expr : largerCopy) {
      for (int i = 0; i < rest.size(); i++) {
        if (sameTest.isSame(expr, rest.get(i))) {
          result.append(expr);
          rest.remove(i);
          break;
        }
      }
    }
    return result;
  }


  /**
   * Create the (ordered) union from both ASTs.
   * 
   * @param ast1 first AST set
   * @param ast2 second AST set
   *
   * @return the union of the sets ast1 and ast2
   */
  public static IASTMutable union(IExpr newHead, IAST ast1, IAST ast2) {
    SortedSet<IExpr> resultSet = ast1.asSortedSet();
    int size = ast2.size();
    for (int i = 1; i < size; i++) {
      resultSet.add(ast2.get(i));
    }
    IASTAppendable result = F.ast(newHead, resultSet.size());
    result.appendAll(resultSet);
    return result;
  }

  /**
   * Create the (ordered) union from both ASTs.
   * 
   * @param ast1 first AST set
   * @param ast2 second AST set
   *
   * @return the union of the sets ast1 and ast2
   */
  public static IASTMutable union(IExpr newHead, IAST ast1, IAST ast2,
      SameTestComparator sameTest) {
    IASTAppendable unionList = F.ListAlloc(ast1.size() + ast2.size());
    unionList.appendArgs(ast1);
    unionList.appendArgs(ast2);
    unionList.sortInplace();
    return firstOfEachClass(newHead, unionList, sameTest);
  }

  /**
   * Exclude <code>Indeterminate, Missing(), None, Null</code> and other symbolic expressions from
   * list.
   *
   * @param list
   * @return
   */
  private static IAST cleanList(IAST list) {
    return list
        .select(x -> !(x.isIndeterminate() || x == S.Null || x == S.None || x.isAST(S.Missing)));
  }

  private static int determinePaddingLevel(IExpr expr) {
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      // an empty list has one level
      if (ast.isEmpty()) {
        return 1;
      }
      int minLevel = Integer.MAX_VALUE;
      // Find the minimum depth across all sub-elements in this AST
      for (int i = 1; i < ast.size(); i++) {
        minLevel = Math.min(minLevel, determinePaddingLevel(ast.get(i)));
      }
      if (minLevel == Integer.MAX_VALUE) {
        return Integer.MAX_VALUE;
      }
      return 1 + minLevel;
    }
    // Scalars (non-AST expressions) have a base level of 0
    return 0;
  }

  private static void determineMaxDimensions(IExpr expr, int depth,
      java.util.List<Integer> maxDims) {
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      int size = ast.argSize();
      if (depth >= maxDims.size()) {
        maxDims.add(size);
      } else {
        maxDims.set(depth, Math.max(maxDims.get(depth), size));
      }
      // Recurse into sub-elements to find nested maximums
      for (int i = 1; i <= size; i++) {
        determineMaxDimensions(ast.get(i), depth + 1, maxDims);
      }
    }
  }

  /**
   * <code>PadLeft</code> or <code>PadRight</code> of a sparse array with a length for every level
   * and a single element as the padding.
   *
   * @return <code>null</code> if the call isn't of this form
   */
  private static SparseArrayExpr padSparse(IAST ast, SparseArrayExpr array, boolean isLeft) {
    final IExpr padding = ast.argSize() >= 3 ? ast.arg3() : F.C0;
    if (ast.argSize() < 2 || ast.argSize() > 3 || padding.isList() || padding.isSparseArray()) {
      return null;
    }
    final PerLevelIntSpec lengths = PerLevelIntSpec.create(ast.arg2());
    final int[] oldDimension = array.getDimension();
    if (lengths == null || lengths.levels() != oldDimension.length
        || !lengths.allMatch(n -> n != Integer.MIN_VALUE)) {
      return null;
    }
    final int[] dimension = lengths.toArray();
    final int[] before = new int[dimension.length];
    for (int i = 0; i < dimension.length; i++) {
      // a negative length pads on the opposite side of this level
      final boolean left = dimension[i] < 0 ? !isLeft : isLeft;
      dimension[i] = Math.abs(dimension[i]);
      before[i] = left ? dimension[i] - oldDimension[i] : 0;
    }
    return array.pad(before, dimension, padding);
  }

  /**
   * The literal position of a part: an integer or a non-empty list of integers.
   *
   * @return <code>null</code> if <code>expr</code> is another position specification
   */
  public static int[] literalPosition(IExpr expr) {
    final IAST list = expr.isList() ? (IAST) expr : F.list(expr);
    final int[] position = new int[list.argSize()];
    for (int i = 0; i < position.length; i++) {
      final IExpr index = list.get(i + 1);
      position[i] = index.isInteger() ? index.toIntDefault() : 0;
      if (position[i] == 0 || F.isNotPresent(position[i])) {
        return null;
      }
    }
    return position.length == 0 ? null : position;
  }

  private static @AllowNIL IExpr padEvaluate(final IAST ast, EvalEngine engine, boolean isLeft) {
    IExpr list = ast.arg1();
    if (list instanceof SparseArrayExpr) {
      final SparseArrayExpr padded = padSparse(ast, (SparseArrayExpr) list, isLeft);
      return padded != null ? padded : SparseArrayExpr.evalNormal(ast, true, engine);
    }
    if (!list.isAST()) {
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }
    IExpr nExpr = ast.argSize() >= 2 ? ast.arg2() : F.NIL;
    IExpr padding = ast.argSize() >= 3 ? ast.arg3() : F.C0;
    IExpr marginExpr = ast.argSize() >= 4 ? ast.arg4() : F.C0;

    int[] dims;
    boolean[] isLeftArr;
    boolean explicitDims = true;

    if (nExpr.isList() && nExpr.has(S.Automatic)) {
      // the largest length of a level replaces Automatic
      java.util.List<Integer> maxDimsList = new java.util.ArrayList<>();
      determineMaxDimensions(list, 0, maxDimsList);
      IAST lengths = (IAST) nExpr;
      IASTAppendable resolved = F.ListAlloc(lengths.argSize());
      for (int i = 1; i < lengths.size(); i++) {
        if (lengths.get(i) != S.Automatic) {
          resolved.append(lengths.get(i));
        } else if (i <= maxDimsList.size()) {
          resolved.append(F.ZZ(maxDimsList.get(i - 1)));
        } else {
          return F.NIL;
        }
      }
      nExpr = resolved;
    }
    if (nExpr.isNIL() || nExpr == S.Automatic) {
      java.util.List<Integer> maxDimsList = new java.util.ArrayList<>();
      determineMaxDimensions(list, 0, maxDimsList);
      dims = new int[maxDimsList.size()];
      isLeftArr = new boolean[maxDimsList.size()];
      for (int i = 0; i < maxDimsList.size(); i++) {
        dims[i] = maxDimsList.get(i);
        isLeftArr[i] = isLeft;
      }
      explicitDims = false;
    } else {
      // a negative length pads on the opposite side of this level
      PerLevelIntSpec lengths = PerLevelIntSpec.create(nExpr);
      if (lengths == null) {
        // a length beyond a machine integer is a size no memory can hold
        final IAST lengthList = nExpr.isList() ? (IAST) nExpr : F.list(nExpr);
        if (lengthList
            .exists(x -> x.isInteger() && ((IInteger) x).abs().isGT(F.ZZ(Integer.MAX_VALUE)))) {
          ASTElementLimitExceeded.checkMemory(Long.MAX_VALUE);
        }
        return F.NIL;
      }
      dims = lengths.toArray();
      isLeftArr = new boolean[dims.length];
      for (int i = 0; i < dims.length; i++) {
        isLeftArr[i] = dims[i] < 0 ? !isLeft : isLeft;
        dims[i] = Math.abs(dims[i]);
      }
    }

    // 2. Validate expression level depth
    if (explicitDims) {
      int exprLevel = determinePaddingLevel(list);
      int effectiveLevel = Math.max(1, exprLevel);
      if (dims.length > effectiveLevel) {
        Errors.printMessage(ast.topHead(), "padlevel",
            F.List(nExpr, F.ZZ(dims.length), list, F.ZZ(exprLevel)), engine);
        return F.NIL;
      }
    }

    // 3. Parse margins; a single margin is used for every level
    PerLevelIntSpec marginSpec = PerLevelIntSpec.create(marginExpr);
    if (marginSpec == null) {
      return F.NIL;
    }
    int[] margins = marginSpec.toArray(dims.length, 0);

    // 4. Extract cyclic padding elements
    IExpr[] padElements;
    if (padding.isList()) {
      IAST padList = (IAST) padding;
      if (padList.isEmptyList()) {
        padElements = new IExpr[] {F.C0};
      } else {
        padElements = new IExpr[padList.argSize()];
        for (int i = 0; i < padList.argSize(); i++) {
          padElements[i] = padList.get(i + 1);
        }
      }
    } else {
      padElements = new IExpr[] {padding};
    }

    IExpr rootHead = list.isAST() ? list.head() : S.List;
    final long[] sizes = new long[dims.length];
    for (int i = 0; i < dims.length; i++) {
      sizes[i] = dims[i];
    }
    ASTElementLimitExceeded.checkAllocation(sizes);

    return padRecursive(list, dims, margins, padElements, 0, isLeftArr, rootHead);
  }

  private static IExpr padRecursive(IExpr list, int[] dims, int[] margins, IExpr[] padElements,
      int depth, boolean[] isLeftArr, IExpr defaultHead) {
    if (depth >= dims.length) {
      return list;
    }

    int targetSize = dims[depth];
    int margin = margins[depth];
    boolean currentIsLeft = isLeftArr[depth];

    int origSize;
    IAST origAST;
    IExpr head;

    if (list.isAST()) {
      origAST = (IAST) list;
      origSize = origAST.argSize();
      head = origAST.head();
    } else {
      IASTAppendable tempAST = F.ast(defaultHead, 2);
      tempAST.append(list);
      origAST = tempAST;
      origSize = 1;
      head = defaultHead;
    }

    IASTAppendable result = F.ast(head, targetSize + 1);

    for (int resultIndex = 0; resultIndex < targetSize; resultIndex++) {
      int origIndex;

      if (currentIsLeft) {
        origIndex = resultIndex - (targetSize - origSize - margin);
      } else {
        origIndex = resultIndex - margin;
      }

      if (origIndex >= 0 && origIndex < origSize) {
        IExpr origElement = origAST.get(origIndex + 1);
        result.append(
            padRecursive(origElement, dims, margins, padElements, depth + 1, isLeftArr, head));
      } else {
        // The cycle of the padding runs on under the list, on both sides of it with a margin. Its
        // last element meets the last one of the list for PadLeft, its first the first one for
        // PadRight:
        // PadLeft[{a, b, c}, 9, {x, y}] is {y, x, y, x, y, x, a, b, c} and
        // PadRight[{a, b, c}, 9, {x, y}] is {a, b, c, y, x, y, x, y, x},
        // PadLeft[{a, b, c}, 9, {x, y}, 2] is {y, x, y, x, a, b, c, x, y}.
        final int cyclicIndex = Math.floorMod(currentIsLeft ? origIndex - origSize : origIndex,
            padElements.length);

        result.append(buildPadding(dims, padElements, cyclicIndex, depth + 1, head));
      }
    }
    return result;
  }

  private static IExpr buildPadding(int[] dims, IExpr[] padElements, int startIndex, int depth,
      IExpr defaultHead) {
    if (depth >= dims.length) {
      return padElements[startIndex % padElements.length];
    }
    IASTAppendable result = F.ast(defaultHead, dims[depth] + 1);
    for (int i = 0; i < dims[depth]; i++) {
      // Smoothly distribute the cyclic alignment across deeper tensor shells
      result.append(buildPadding(dims, padElements, startIndex + i, depth + 1, defaultHead));
    }
    return result;
  }

  /**
   * Sort the list of real numbers and return the n-th smallest element, or sort the values of an
   * association of real numbers and return the n-th smallest element.
   *
   * @param listOrAssociation list or association of real elements
   * @param n must be in the range (1..list.argSize())
   * @param ast
   * @param engine
   * @return {@link F#NIL} if not all elements are real
   */
  private static @AllowNIL IExpr rankedMin(IAST listOrAssociation, int n, final IAST ast, EvalEngine engine) {
    // TODO choose better algorithm: https://www.baeldung.com/cs/k-smallest-numbers-array

    // check for non real elements (especially complex numbers)
    int quantities = 0;
    for (int i = 1; i < listOrAssociation.size(); i++) {
      IExpr element = listOrAssociation.getValue(i);
      if (element.isQuantity()) {
        quantities++;
        continue;
      }
      IReal r = element.evalReal();
      if (r == null //
          && !(element.isInfinity() || element.isNegativeInfinity())) {
        for (int j = i; j < listOrAssociation.size(); j++) {
          element = listOrAssociation.get(j);
          if (element.isComplexNumeric() || element.isComplex()) {
            // Input `1` is not a vector of reals or integers.
            return Errors.printMessage(ast.topHead(), "rvec", F.list(listOrAssociation), engine);
          }
        }
        return F.NIL;
      }
    }
    if (quantities > 0 && quantities != listOrAssociation.argSize()) {
      return F.NIL;
    }
    IASTMutable orderedList = listOrAssociation.copyAST();
    return EvalAttributes.copySortLess(orderedList).get(n);
  }

  /**
   * Reverse the elements in the given <code>list</code>.
   *
   * @param list
   * @return
   */
  public static IAST reverse(IAST list) {
    return list.reverse(list.copyHead(list.size()));
  }

  private static IASTAppendable createResultList(java.util.Map<IExpr, Integer> map) {
    IASTAppendable result = F.ListAlloc(map.size());
    for (java.util.Map.Entry<IExpr, Integer> entry : map.entrySet()) {
      result.append(F.list(entry.getKey(), F.ZZ(entry.getValue())));
    }
    return result;
  }

  /**
   * Tallies the elements in <code>list</code>, listing all distinct elements together with their
   * multiplicities.
   * 
   * @param list
   * @return
   */
  public static IASTAppendable tally(IAST list) {
    java.util.Map<IExpr, Integer> map = new LinkedHashMap<IExpr, Integer>();
    for (int i = 1; i < list.size(); i++) {
      IExpr arg = list.get(i);
      Integer value = map.get(arg);
      map.put(arg, value == null ? 1 : value + 1);
    }
    return createResultList(map);
  }

  /**
   * Tallies the elements in <code>list</code>, listing all distinct elements together with their
   * multiplicities. Test is used for determining equivalent elements.
   * 
   * @param list
   * @param test
   * @return
   */
  /**
   * Count the elements of a list which are the same for <code>SameQ</code>: an inexact real number
   * is looked up among the inexact real numbers found so far, because two of them are the same if
   * they differ in their last bit; every other element is looked up by its hash value.
   * <p>
   * A number is counted with the first group it is the same as. Because "differs in the last bit"
   * is not transitive, the groups of three or more nearly equal numbers depend on their order; no
   * grouping is the right one for them.
   */
  private static IAST tallySameQ(IAST list) {
    java.util.Map<IExpr, Integer> map = new LinkedHashMap<IExpr, Integer>();
    SameQIndex inexactKeys = new SameQIndex();
    for (int i = 1; i < list.size(); i++) {
      IExpr arg = list.get(i);
      if (!map.containsKey(arg) && hasInexactNumber(arg)) {
        IExpr key = inexactKeys.find(arg);
        if (key.isPresent()) {
          map.merge(key, 1, Integer::sum);
          continue;
        }
        inexactKeys.add(arg);
      }
      map.merge(arg, 1, Integer::sum);
    }
    return createResultList(map);
  }

  /**
   * Whether <code>expr</code> is or contains an inexact number: such an expression is the same for
   * <code>SameQ</code> as others with numbers which differ in their last bits, so it can't be looked
   * up by its hash value.
   */
  private static boolean hasInexactNumber(IExpr expr) {
    return expr.isInexactNumber() || (expr.isAST() && !expr.isFree(x -> x.isInexactNumber(), false));
  }

  /**
   * The keys with inexact numbers found so far, to look up the first of them which is the same for
   * <code>SameQ</code> as a new key, without comparing the new key with all of them. Two such keys
   * have the same structure, and their machine numbers differ in at most their last bits. So the
   * keys are sorted into cells by the bit patterns of their first two machine numbers, and a key is
   * compared with the keys of its own cell and of the adjacent cells only. A key with an arbitrary
   * precision number among these first numbers is compared with all keys: its tolerance is wider.
   */
  private static final class SameQIndex {
    /**
     * The low bits of a machine number which are dropped for its cell: many more than the bits in
     * which two numbers that are the same may differ.
     */
    private static final int CELL_SHIFT = 8;

    /** The number of machine numbers which determine the cell of a key. */
    private static final int CELL_COORDINATES = 2;

    /** A key and its position in the order in which the keys were added. */
    private static final class Entry {
      final IExpr key;
      final int index;

      Entry(IExpr key, int index) {
        this.key = key;
        this.index = index;
      }
    }

    private final java.util.Map<List<Long>, List<Entry>> cells =
        new HashMap<List<Long>, List<Entry>>();
    /** The keys which have no cell. */
    private final List<Entry> wide = new ArrayList<Entry>();
    private final List<Entry> all = new ArrayList<Entry>();

    /**
     * The cell coordinates of a machine number, monotone in its value: neighbouring numbers are in
     * the same or in adjacent cells.
     */
    private static long cellOf(double value) {
      long bits = Double.doubleToLongBits(value);
      long monotone = bits >= 0 ? bits : -(bits & Long.MAX_VALUE);
      return monotone >> CELL_SHIFT;
    }

    /**
     * The cell coordinates of the first machine numbers of <code>key</code>, in the order of
     * <code>SameQ</code>'s comparison, or <code>null</code> if an arbitrary precision number comes
     * first or there is no machine number.
     */
    private static long[] cellOf(IExpr key) {
      if (key.isSparseArray() || key instanceof IASTDataset) {
        return null;
      }
      long[] cell = new long[CELL_COORDINATES];
      int count = 0;
      java.util.ArrayDeque<IExpr> stack = new java.util.ArrayDeque<IExpr>();
      stack.push(key);
      while (!stack.isEmpty() && count < CELL_COORDINATES) {
        IExpr expr = stack.pop();
        if (expr instanceof Num) {
          cell[count++] = cellOf(((Num) expr).doubleValue());
        } else if (expr instanceof org.matheclipse.core.expression.ComplexNum) {
          org.matheclipse.core.expression.ComplexNum c =
              (org.matheclipse.core.expression.ComplexNum) expr;
          cell[count++] = cellOf(c.reDoubleValue());
          if (count < CELL_COORDINATES) {
            cell[count++] = cellOf(c.imDoubleValue());
          }
        } else if (expr.isInexactNumber()) {
          return null;
        } else if (expr.isAST()) {
          if (expr.isSparseArray() || expr instanceof IASTDataset) {
            return null;
          }
          IAST ast = (IAST) expr;
          for (int i = ast.size() - 1; i >= 0; i--) {
            stack.push(ast.get(i));
          }
        }
      }
      return count == 0 ? null : Arrays.copyOf(cell, count);
    }

    /**
     * The first key added which is the same for <code>SameQ</code> as <code>key</code>.
     *
     * @return {@link F#NIL} if there is none
     */
    @AllowNIL
    IExpr find(IExpr key) {
      long[] cell = cellOf(key);
      Entry first = null;
      if (cell == null) {
        for (Entry entry : all) {
          if (Predicates.isDuplicate(entry.key, key)) {
            return entry.key;
          }
        }
        return F.NIL;
      }
      int neighbours = 1;
      for (int i = 0; i < cell.length; i++) {
        neighbours *= 3;
      }
      for (int n = 0; n < neighbours; n++) {
        List<Long> neighbour = new ArrayList<Long>(cell.length);
        int offsets = n;
        for (long coordinate : cell) {
          neighbour.add(coordinate + (offsets % 3) - 1);
          offsets /= 3;
        }
        first = firstSame(cells.get(neighbour), key, first);
      }
      first = firstSame(wide, key, first);
      return first == null ? F.NIL : first.key;
    }

    /** The earlier of <code>first</code> and the first entry of <code>entries</code> like key. */
    private static Entry firstSame(List<Entry> entries, IExpr key, Entry first) {
      if (entries != null) {
        for (Entry entry : entries) {
          if (first != null && entry.index > first.index) {
            break;
          }
          if (Predicates.isDuplicate(entry.key, key)) {
            return entry;
          }
        }
      }
      return first;
    }

    void add(IExpr key) {
      Entry entry = new Entry(key, all.size());
      all.add(entry);
      long[] cell = cellOf(key);
      if (cell == null) {
        wide.add(entry);
        return;
      }
      List<Long> coordinates = new ArrayList<Long>(cell.length);
      for (long coordinate : cell) {
        coordinates.add(coordinate);
      }
      cells.computeIfAbsent(coordinates, c -> new ArrayList<Entry>()).add(entry);
    }
  }

  /**
   * Groups of elements whose keys are the same for <code>SameQ</code>, in the order of their first
   * elements: a key with inexact numbers is looked up in a {@link SameQIndex}, because two numbers
   * are the same if they differ in their last bits; every other key is looked up by its hash value.
   */
  private static final class SameQGroups {
    private final java.util.Map<IExpr, IASTAppendable> groups = new HashMap<IExpr, IASTAppendable>();
    private final SameQIndex inexactNumbers = new SameQIndex();
    final IASTAppendable result;

    SameQGroups(int capacity) {
      result = F.ListAlloc(capacity);
    }

    void add(IExpr key, IExpr element) {
      IASTAppendable group = groups.get(key);
      if (group == null && hasInexactNumber(key)) {
        IExpr known = inexactNumbers.find(key);
        if (known.isPresent()) {
          group = groups.get(known);
        }
        if (group == null) {
          inexactNumbers.add(key);
        }
      }
      if (group == null) {
        group = F.ListAlloc();
        groups.put(key, group);
        result.append(group);
      }
      group.append(element);
    }
  }

  /**
   * Groups of elements for the test <code>Equal</code>. An element belongs to the first group whose
   * first element is equal to it, as for every other test, but most groups are excluded without an
   * evaluation: a real number is compared only with the ones close to it, and two different
   * literals, such as strings, symbols and lists of them, are never equal.
   */
  private static final class EqualGroups {
    /** More than the relative tolerance of <code>Equal</code> for machine numbers. */
    private static final double NEIGHBOURHOOD = 0x1.0p-44;

    private final BiPredicate<IExpr, IExpr> equal;
    private final EvalEngine engine;
    private final List<IASTAppendable> groups = new ArrayList<IASTAppendable>();
    /** The groups by their first elements. */
    private final java.util.Map<IExpr, Integer> first = new HashMap<IExpr, Integer>();
    /** The groups of real numbers by their machine values. */
    private final java.util.TreeMap<Double, List<Integer>> reals =
        new java.util.TreeMap<Double, List<Integer>>();
    /** The groups whose first element is neither in the range of machine numbers nor a literal. */
    private final List<Integer> others = new ArrayList<Integer>();

    private EqualGroups(BiPredicate<IExpr, IExpr> equal, EvalEngine engine) {
      this.equal = equal;
      this.engine = engine;
    }

    static IAST gather(IAST list, BiPredicate<IExpr, IExpr> equal, EvalEngine engine) {
      final EqualGroups result = new EqualGroups(equal, engine);
      for (int i = 1; i < list.size(); i++) {
        engine.checkTimeLimit();
        result.add(list.get(i));
      }
      return F.mapRange(0, result.groups.size(), result.groups::get);
    }

    private void add(IExpr element) {
      final double value = machineValue(element);
      final boolean isReal = !Double.isNaN(value);
      final boolean isLiteral = !isReal && !element.isRational() && isLiteral(element);
      int group = find(element, value, isReal, isLiteral);
      if (group < 0) {
        group = groups.size();
        groups.add(F.ListAlloc());
        first.putIfAbsent(element, group);
        if (isReal) {
          reals.computeIfAbsent(value, x -> new ArrayList<Integer>()).add(group);
        } else if (!isLiteral) {
          others.add(group);
        }
      }
      groups.get(group).append(element);
    }

    /** The position of the first group for <code>element</code>, or <code>-1</code>. */
    private int find(IExpr element, double value, boolean isReal, boolean isLiteral) {
      final Integer same = first.get(element);
      if (same != null && isEqual(same, element)) {
        // the groups before were compared with the first element of this one
        return same;
      }
      if (!isReal && !isLiteral) {
        for (int i = 0; i < groups.size(); i++) {
          if (isEqual(i, element)) {
            return i;
          }
        }
        return -1;
      }
      int result = Integer.MAX_VALUE;
      if (isReal) {
        final double distance = Math.abs(value) * NEIGHBOURHOOD;
        for (List<Integer> positions : reals.subMap(value - distance, true, value + distance, true)
            .values()) {
          for (int i : positions) {
            if (i < result && isEqual(i, element)) {
              result = i;
            }
          }
        }
      }
      for (int i : others) {
        if (i >= result) {
          break;
        }
        if (isEqual(i, element)) {
          return i;
        }
      }
      return result == Integer.MAX_VALUE ? -1 : result;
    }

    private boolean isEqual(int group, IExpr element) {
      engine.checkTimeLimit();
      final IExpr key = groups.get(group).arg1();
      return !isDifferent(key, element) && equal.test(key, element);
    }

    /** Whether two numbers, or two numbers at the same position of two lists, are different. */
    private static boolean isDifferent(IExpr a, IExpr b) {
      if (a.isRational() && b.isRational()) {
        return !a.equals(b);
      }
      if (a.isReal() && b.isReal()) {
        return !Double.isNaN(machineValue(a)) && !Double.isNaN(machineValue(b))
            && RealNumberComparison.compareWithTolerance((IReal) a, (IReal) b) != 0;
      }
      if (a.isList() && b.isList()) {
        if (a.size() != b.size()) {
          return true;
        }
        for (int i = 1; i < a.size(); i++) {
          if (isDifferent(((IAST) a).get(i), ((IAST) b).get(i))) {
            return true;
          }
        }
      }
      return false;
    }

    /**
     * The machine value of a rational number or an inexact real number whose tolerance is not larger
     * than the one of a machine number.
     *
     * @return <code>NaN</code> for all other expressions and beyond the range of machine numbers
     */
    private static double machineValue(IExpr x) {
      if (!(x instanceof Num) && !x.isRational()
          && !(x instanceof INum && ((INum) x).precision() >= 18)) {
        return Double.NaN;
      }
      final double value = ((IReal) x).doubleValue();
      if (value == 0.0) {
        // no difference between the signs of zero
        return x.isZero() ? 0.0 : Double.NaN;
      }
      return Math.abs(value) >= Double.MIN_NORMAL && Math.abs(value) <= Double.MAX_VALUE ? value
          : Double.NaN;
    }

    /**
     * Whether <code>x</code> is equal to no other literal and to no real number: an exact number, a
     * string, a symbol without a meaning of its own, or a list of them.
     */
    private boolean isLiteral(IExpr x) {
      if (x.isExactNumber() || x.isString()) {
        return true;
      }
      if (x.isSymbol()) {
        return x.isVariable() && ((ISymbol) x).getRulesData() == null
            && engine.getAssumptions() == null;
      }
      return x.isList() && ((IAST) x).forAll(this::isLiteral);
    }
  }

  public static IAST tally(IAST list, BiPredicate<IExpr, IExpr> test) {
    // only the test decides: two equal elements which don't pass it are counted on their own
    final List<IExpr> elements = new ArrayList<>();
    final List<int[]> counts = new ArrayList<>();
    iLoop: for (int i = 1; i < list.size(); i++) {
      final IExpr arg = list.get(i);
      for (int j = 0; j < elements.size(); j++) {
        if (test.test(elements.get(j), arg)) {
          counts.get(j)[0]++;
          continue iLoop;
        }
      }
      elements.add(arg);
      counts.add(new int[] {1});
    }
    return F.mapRange(0, elements.size(),
        j -> F.list(elements.get(j), F.ZZ(counts.get(j)[0])));
  }

  public static void initialize() {
    Initializer.init();
  }

  private ListFunctions() {}
}
