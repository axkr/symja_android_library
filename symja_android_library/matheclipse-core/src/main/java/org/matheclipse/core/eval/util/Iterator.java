package org.matheclipse.core.eval.util;

import static org.matheclipse.core.expression.F.Divide;
import static org.matheclipse.core.expression.F.Less;
import static org.matheclipse.core.expression.F.Subtract;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.FlowControlException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.NoEvalException;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.FormalSymbol;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IIterator;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Create iterators for functions like <code>Table()</code>, <code>Sum()</code> or <code>Product()
 * </code>
 */
public class Iterator {
  /** The functions whose arguments from the second one on are iterators. */
  private static final java.util.Set<IExpr> ITERATOR_HEADS = java.util.Set.of(S.Sum, S.Product,
      S.Table, S.Do, S.NSum, S.NProduct, S.Integrate, S.NIntegrate);

  /**
   * <code>expr</code> with new names for the iterator variables of its calls of <code>Sum</code>,
   * <code>Table</code> and the like which are elements of <code>variables</code>. The bounds of an
   * iterator are outside of its own scope and keep the variable.
   */
  public static IExpr renameIterators(IExpr expr, java.util.Set<IExpr> variables) {
    if (!expr.isAST()) {
      return expr;
    }
    final IAST ast = (IAST) expr;
    IASTMutable result = ast.setAtCopy(0, renameIterators(ast.head(), variables));
    for (int i = 1; i < result.size(); i++) {
      result.set(i, renameIterators(result.get(i), variables));
    }
    if (!ITERATOR_HEADS.contains(result.head())) {
      // the second argument of Function, Module, With and Block is their body
      return result;
    }
    for (int i = 2; i < result.size(); i++) {
      final IExpr spec = result.get(i);
      if (spec.isList() && spec.argSize() >= 2 && spec.first().isSymbol()
          && variables.contains(spec.first())) {
        final IExpr variable = spec.first();
        final ISymbol renamed = F.Dummy(EvalEngine.uniqueName(variable.toString() + "$"));
        result.set(1, F.subst(result.arg1(), variable, renamed));
        result.set(i, ((IAST) spec).setAtCopy(1, renamed));
        for (int j = i + 1; j < result.size(); j++) {
          result.set(j, F.subst(result.get(j), variable, renamed));
        }
      }
    }
    return result;
  }

  /**
   * The local value an iteration gives its variable. The value from outside is saved before the
   * limits are evaluated and put back at the end, and every element is assigned once, so that a
   * value function of the variable is told about each element a single time.
   */
  private static final class IterationVariable {
    private final ISymbol variable;

    /** The value of the variable outside the iteration. */
    private IExpr valueBefore;

    /** The marks of the variable outside the iteration, -1 while it has no local value. */
    private int outerMarks = -1;

    /** The value {@link #start(IExpr)} assigned, until the first element is assigned. */
    private IExpr firstValue;

    private IterationVariable(ISymbol variable) {
      this.variable = variable;
    }

    static IterationVariable of(ISymbol variable) {
      return variable == null ? null : new IterationVariable(variable);
    }

    /** Remember the value from outside; called before the limits are evaluated. */
    void save() {
      firstValue = null;
      final EvalEngine engine = EvalEngine.get();
      // the iteration's bookkeeping is no read or change by a condition, even inside one
      final int conditionDepth = engine.suspendConditionScope();
      try {
        valueBefore = variable.assignedValue();
      } finally {
        engine.resumeConditionScope(conditionDepth);
      }
    }

    /**
     * The iteration starts: the variable gets a local scope and the first element, unless that is
     * <code>null</code>.
     */
    void start(IExpr first) {
      beginLocalScope();
      if (first != null) {
        firstValue = first;
        assignValue(first);
      }
    }

    /** Assign an element; the first one has its value from {@link #start(IExpr)} already. */
    void assign(IExpr value) {
      if (firstValue != null) {
        final IExpr first = firstValue;
        firstValue = null;
        if (value.equals(first)) {
          return;
        }
      }
      beginLocalScope();
      assignValue(value);
    }

    private void assignValue(IExpr value) {
      final EvalEngine engine = EvalEngine.get();
      final int conditionDepth = engine.suspendConditionScope();
      try {
        variable.assignValue(value, false);
      } finally {
        engine.resumeConditionScope(conditionDepth);
      }
    }

    /** Put the value from outside back, if the iteration started. */
    void restore() {
      if (outerMarks >= 0) {
        final EvalEngine engine = EvalEngine.get();
        final int conditionDepth = engine.suspendConditionScope();
        try {
          variable.clearValue(valueBefore);
        } finally {
          // also after a value function which failed on the restored value
          variable.endLocalScope(outerMarks);
          outerMarks = -1;
          engine.resumeConditionScope(conditionDepth);
        }
      }
    }

    private void beginLocalScope() {
      if (outerMarks < 0) {
        outerMarks = variable.beginLocalScope();
      }
    }
  }

  private static class ExprIterator implements IIterator<IExpr> {
    /** The distance in steps from the upper limit which is taken as having reached it. */
    private static final double ROUNDING_TOLERANCE = 1.0e-12;

    IExpr count;

    final boolean fNumericMode;

    EvalEngine evalEngine;

    IExpr lowerLimit;

    IExpr maxCounterOrList;

    /**
     * If <code>maxCounterOrList</code> is a list the <code>maxCounterOrListIndex</code> attribute
     * points to the current element.
     */
    int maxCounterOrListIndex;

    IExpr step;

    final IExpr originalLowerLimit;

    final IExpr originalUpperLimit;

    final IExpr originalStep;

    final ISymbol variable;

    /** The local value of {@link #variable}, or <code>null</code> without a variable. */
    private final IterationVariable local;

    /** The upper limit is infinite in the direction of the step: the iteration never ends. */
    boolean unbounded = false;

    /**
     * For limits which depend on the variable, like <code>{j, 1, j}</code>: the number of steps
     * <code>(max-min)/step</code> from the limits taken before the variable gets a local value,
     * otherwise <code>null</code>.
     */
    private IExpr stepsToLimit;

    /** The number of steps taken since {@link #setUp()}. */
    private int stepsTaken;

    public ExprIterator(final ISymbol symbol, final IExpr originalStart,
        final IExpr originalMaxCount, final IExpr originalStep, boolean numericMode,
        final EvalEngine engine) {
      this.variable = symbol;
      this.local = IterationVariable.of(symbol);
      this.evalEngine = engine;
      this.originalLowerLimit = originalStart;
      this.originalUpperLimit = originalMaxCount;
      this.originalStep = originalStep;
      this.fNumericMode = numericMode;
    }

    @Override
    public int allocHint() {
      return 10;
    }

    @Override
    public IExpr getLowerLimit() {
      return originalLowerLimit;
    }

    @Override
    public IExpr getStep() {
      return originalStep;
    }

    @Override
    public IExpr getUpperLimit() {
      return originalUpperLimit;
    }

    @Override
    public ISymbol getVariable() {
      return variable;
    }

    /**
     * Tests if this enumeration contains more elements.
     *
     * @return <code>true</code> if this enumeration contains more elements; <code>false</code>
     *         otherwise.
     */
    @Override
    public boolean hasNext() {
      if (maxCounterOrList == null) { // || (illegalIterator)) {
        throw NoEvalException.CONST;
      }
      if (unbounded) {
        return true;
      }
      if ((maxCounterOrList.isDirectedInfinity()) || count.isDirectedInfinity()) {
        throw NoEvalException.CONST;
      }
      // if (count == null || count.isDirectedInfinity()) {
      // throw new NoEvalException();
      // }
      if (maxCounterOrList.isList()) {
        if (maxCounterOrListIndex <= ((IAST) maxCounterOrList).size()) {
          return true;
        }
      } else {
        if (step.isZero()) {
          throw NoEvalException.CONST;
        }
        if (stepsToLimit != null) {
          // the limits must not be compared or evaluated with the local value of the variable:
          // only a number of steps from the limits outside decides the iteration
          if (!stepsToLimit.isReal()) {
            throw NoEvalException.CONST;
          }
          IExpr stepsLeft = stepsToLimit.subtract(F.ZZ(stepsTaken));
          if (stepsLeft.isRational()) {
            return !stepsLeft.isNegative();
          }
          return reachesLimit(stepsLeft, stepsLeft.evalf());
        }
        if (step.isReal()) {
          if (step.isNegative()) {
            if (maxCounterOrList.lessEqual(count).isTrue()) {
              // if (S.LessEqual.ofQ(evalEngine, maxCounterOrList, count)) {
              return true;
            }
          } else {
            if (count.lessEqual(maxCounterOrList).isTrue()) {
              // if (S.LessEqual.ofQ(evalEngine, count, maxCounterOrList)) {
              return true;
            }
          }
        }
        IExpr sub = evalEngine.evaluate(Divide(Subtract(maxCounterOrList, count), step));
        if (sub.isRational()) {
          // the sign of a tiny exact number gets lost in a machine number
          return !sub.isNegative();
        }
        if (sub.isReal()) {
          return reachesLimit(sub, sub.evalf());
        }
        double d = sub.evalfNaN();
        if (!Double.isNaN(d)) {
          return reachesLimit(sub, d);
        }
        IExpr together = evalEngine.evaluate(F.Together(sub));
        d = together.evalfNaN();
        if (!Double.isNaN(d)) {
          return reachesLimit(together, d);
        }
        // Whether the iteration is over cannot be decided, e.g. for {i,1,n} with a symbolic n.
        // Answering "no more elements" would silently produce an empty table for a range whose
        // length is simply unknown, so the whole iteration is abandoned instead.
        throw NoEvalException.CONST;
      }
      return false;
    }

    /**
     * Whether the number of steps up to the upper limit isn't negative. Inexact bounds of a
     * symbolic range end at the last step only up to rounding errors.
     *
     * @param stepsLeft the number of steps as an expression
     * @param value the numeric value of <code>stepsLeft</code>
     */
    private static boolean reachesLimit(IExpr stepsLeft, double value) {
      boolean inexact = !stepsLeft.isFree(x -> x.isInexactNumber(), false);
      return !(value < (inexact ? -ROUNDING_TOLERANCE : 0.0));
    }

    @Override
    public boolean isNumericFunction() {
      return originalLowerLimit.isNumericFunction(true) && originalStep.isNumericFunction(true)
          && originalUpperLimit.isNumericFunction(true);
    }

    @Override
    public boolean isSetIterator() {
      return variable != null && originalUpperLimit != null && originalUpperLimit.isList();
    }

    @Override
    public boolean isValidVariable() {
      return variable != null && originalLowerLimit != null && originalStep != null
          && originalUpperLimit != null && !originalUpperLimit.isList();
    }

    /**
     * Returns the next element of this enumeration.
     *
     * @return the next element of this enumeration.
     */
    @Override
    public IExpr next() {
      // a loop like Table(0, {10^10}) doesn't pass the evaluation loop
      evalEngine.checkTimeLimit();
      if (variable != null && variable != count) {
        local.assign(count);
      }
      final IExpr temp = count;
      if (maxCounterOrList.isList()) {
        if (maxCounterOrListIndex == ((IAST) maxCounterOrList).size()) {
          maxCounterOrListIndex++;
          return temp;
        }
        count = ((IAST) maxCounterOrList).get(maxCounterOrListIndex++);
      } else {
        count = evalEngine.evaluate(count.plus(step));
        stepsTaken++;
      }
      return temp;
    }

    /** Not implemented; throws UnsupportedOperationException */
    @Override
    public void remove() throws UnsupportedOperationException {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean setUp() {
      if (variable != null) {
        local.save();
      }
      lowerLimit = originalLowerLimit;
      if (!(originalLowerLimit.isReal())) {
        lowerLimit = evalEngine.evalWithoutNumericReset(originalLowerLimit);
      }
      maxCounterOrList = originalUpperLimit;
      if (!(originalUpperLimit.isReal())) {
        maxCounterOrList = evalEngine.evalWithoutNumericReset(originalUpperLimit);
      }
      // points to first element in maxCounterOrList if it's a list
      maxCounterOrListIndex = 1;

      step = originalStep;
      if (!(originalStep.isReal())) {
        step = evalEngine.evalWithoutNumericReset(originalStep);
      }
      if (step.isReal()) {
        if (step.isNegative()) {
          if (evalEngine.evaluate(Less(lowerLimit, maxCounterOrList)).isTrue()) {
            return false;
          }
        } else {
          if (evalEngine.evaluate(Less(maxCounterOrList, lowerLimit)).isTrue()) {
            return false;
          }
        }
      }
      stepsTaken = 0;
      stepsToLimit = null;
      if (maxCounterOrList.isList()) {
        if (maxCounterOrListIndex < maxCounterOrList.size()) {
          count = maxCounterOrList.getAt(maxCounterOrListIndex++);
        } else {
          return false;
        }
      } else {
        count = lowerLimit;
        if (variable != null && !(lowerLimit.isFree(variable) && maxCounterOrList.isFree(variable)
            && step.isFree(variable))) {
          // {x, x, x} has one step; {j, 1, j} an unknown number of them
          stepsToLimit = evalEngine
              .evaluate(Divide(Subtract(maxCounterOrList, lowerLimit), step));
          if (!lowerLimit.isFree(variable)
              && !(lowerLimit.equals(variable) && stepsToLimit.isZero())) {
            // {x, x, x+2} or {x, x+1, x+1} would give x a value with x in it, which never ends;
            // only {x, x, x} keeps x as it is
            stepsToLimit = S.Indeterminate;
          }
        }
      }
      if (variable != null) {
        local.start(variable != count ? count : null);
      }
      return true;
    }

    /** Method Declaration. */
    @Override
    public void tearDown() {
      if (variable != null) {
        local.restore();
      }
      EvalEngine.get().setNumericMode(fNumericMode);
    }
  }

  /**
   * An iterator <code>{i, s}</code> over a <code>SparseArray</code> runs through its level 1 parts:
   * the rows of a matrix, which are sparse arrays themselves, or the elements of a vector.
   *
   * @return the list of the parts, or <code>expr</code> itself if it is no sparse array
   */
  private static IExpr levelOneParts(IExpr expr) {
    if (!(expr instanceof ISparseArray)) {
      return expr;
    }
    ISparseArray sparseArray = (ISparseArray) expr;
    int n = sparseArray.getDimension()[0];
    IASTAppendable parts = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      parts.append(sparseArray.get(i));
    }
    return parts;
  }

  /** Iterate over a list of values. */
  private static class ExprListIterator implements IIterator<IExpr> {

    IExpr count;

    EvalEngine evalEngine;

    IAST maxCounterOrListAssoc;

    /**
     * If <code>maxCounterOrList</code> is a list the <code>maxCounterOrListIndex</code> attribute
     * points to the current element.
     */
    int maxCounterOrListIndex;

    final IAST originalListAssoc;

    final ISymbol variable;

    /** The local value of {@link #variable}, or <code>null</code> without a variable. */
    private final IterationVariable local;

    /**
     * Iterate over a list of values.
     *
     * @param symbol
     * @param originalList
     * @param engine
     */
    public ExprListIterator(final ISymbol symbol, final IAST originalList,
        final EvalEngine engine) {
      this.variable = symbol;
      this.local = IterationVariable.of(symbol);
      this.evalEngine = engine;
      this.originalListAssoc = originalList;
    }

    @Override
    public int allocHint() {
      return maxCounterOrListAssoc == null ? 10 : maxCounterOrListAssoc.argSize();
    }

    @Override
    public ISymbol getVariable() {
      return variable;
    }

    /**
     * Tests if this enumeration contains more elements.
     *
     * @return <code>true</code> if this enumeration contains more elements; <code>false</code>
     *         otherwise.
     */
    @Override
    public boolean hasNext() {
      if (maxCounterOrListAssoc == null) { // || (illegalIterator)) {
        throw NoEvalException.CONST;
      }

      if (maxCounterOrListIndex <= maxCounterOrListAssoc.size()) {
        return true;
      }
      return false;
    }

    @Override
    public boolean isNumericFunction() {
      return false;
    }

    /**
     * This iterator always iterates over a fixed set of values, whether or not they are assigned to
     * a variable. A <code>{{e1, e2,...}}</code> specification has no variable at all.
     */
    @Override
    public boolean isSetIterator() {
      return true;
    }

    @Override
    public boolean isValidVariable() {
      return variable != null;
    }

    /**
     * Returns the next element of this enumeration.
     *
     * @return the next element of this enumeration.
     */
    @Override
    public IExpr next() {
      // a loop like Table(0, {10^10}) doesn't pass the evaluation loop
      evalEngine.checkTimeLimit();
      if (variable != null && variable != count) {
        local.assign(count);
      }
      final IExpr temp = count;
      if (maxCounterOrListAssoc.isListOrAssociation()) {
        if (maxCounterOrListIndex == maxCounterOrListAssoc.size()) {
          maxCounterOrListIndex++;
          return temp;
        }
        count = maxCounterOrListAssoc.get(maxCounterOrListIndex++);
      }
      return temp;
    }

    /** Not implemented; throws UnsupportedOperationException */
    @Override
    public void remove() throws UnsupportedOperationException {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean setUp() {
      if (variable != null) {
        local.save();
      }
      maxCounterOrListAssoc = originalListAssoc;
      maxCounterOrListAssoc = originalListAssoc.map(x -> evalEngine.evalWithoutNumericReset(x));
      // points to first element in maxCounterOrList if it's a list
      maxCounterOrListIndex = 1;

      if (maxCounterOrListIndex < maxCounterOrListAssoc.size()) {
        count = maxCounterOrListAssoc.get(maxCounterOrListIndex++);
      } else {
        return false;
      }

      if (variable != null) {
        local.start(variable != count ? count : null);
      }
      return true;
    }

    /** Method Declaration. */
    @Override
    public void tearDown() {
      if (variable != null) {
        local.restore();
      }
    }
  }

  /**
   * The common part of the iterators over a range of numbers with fixed limits and step: saving and
   * restoring the value of the iterator variable, and assigning it the lower limit when the
   * iteration starts.
   */
  private abstract static class RangeIterator implements IIterator<IExpr> {
    final ISymbol variable;

    /** The local value of {@link #variable}, or <code>null</code> without a variable. */
    private final IterationVariable local;

    /** The engine of the evaluation the iterator runs in, for its time limit checkpoint. */
    final EvalEngine engine = EvalEngine.get();

    RangeIterator(final ISymbol variable) {
      this.variable = variable;
      this.local = IterationVariable.of(variable);
    }

    /**
     * Reset the iteration to the lower limit.
     *
     * @return <code>false</code> if the range is empty
     */
    abstract boolean start();

    /**
     * The current element; the variable is assigned to it and the iteration moves on by one step.
     */
    abstract IExpr current();

    /** Move the iteration on by one step. */
    abstract void advance();

    @Override
    public ISymbol getVariable() {
      return variable;
    }

    @Override
    public boolean isNumericFunction() {
      return true;
    }

    @Override
    public boolean isSetIterator() {
      return variable != null;
    }

    @Override
    public boolean isValidVariable() {
      return variable != null;
    }

    @Override
    public boolean isUniform() {
      return true;
    }

    @Override
    public IExpr next() {
      // a loop like Table(0, {10^10}) doesn't pass the evaluation loop
      engine.checkTimeLimit();
      final IExpr temp = current();
      if (variable != null) {
        local.assign(temp);
      }
      advance();
      return temp;
    }

    /** Not implemented; throws UnsupportedOperationException */
    @Override
    public void remove() throws UnsupportedOperationException {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean setUp() {
      if (variable != null) {
        local.save();
      }
      if (!start()) {
        return false;
      }
      if (variable != null) {
        local.start(getLowerLimit());
      }
      return true;
    }

    @Override
    public void tearDown() {
      if (variable != null) {
        local.restore();
      }
    }
  }

  /**
   * The relative fuzz of the end test of an iterator with an inexact limit, as a power of two:
   * <code>Range(0, 1.-2.^-51, 1/10)</code> goes up to <code>1</code>,
   * <code>Range(0, 1.-2.^-50, 1/10)</code> does not.
   */
  private static final int END_FUZZ_BITS = -50;

  /** A machine iterator counts its elements exactly up to this number of steps. */
  private static final double MAX_STEPS = 0x1.0p53;

  /** Iterate over machine reals. */
  private static final class DoubleIterator extends RangeIterator {
    double count;

    /** The index of the last element. */
    final long last;

    /**
     * A <code>Range</code> never goes beyond its limit: a last element which the fuzz of the end
     * test lets pass is the limit itself, so that <code>Range(0, 7/10, 0.1)</code> ends in
     * <code>0.7</code> and not in <code>7*0.1 = 0.7000000000000001</code>.
     */
    final boolean range;

    /** The number of steps taken: the elements are <code>lowerLimit + k*step</code>. */
    long k;

    final double lowerLimit;

    final double upperLimit;

    final double step;

    final INum lowerLimitNum;

    final INum upperLimitNum;

    final INum stepNum;

    DoubleIterator(final ISymbol symbol, final double lowerLimit, final double upperLimit,
        final double step, final boolean range) {
      super(symbol);
      this.lowerLimit = lowerLimit;
      this.upperLimit = upperLimit;
      this.step = step;
      this.lowerLimitNum = F.num(lowerLimit);
      this.upperLimitNum = F.num(upperLimit);
      this.stepNum = F.num(step);
      this.range = range;
      final double steps = (upperLimit - lowerLimit) / step;
      if (steps >= MAX_STEPS) {
        // an infinite limit, or more elements than a machine number can count
        ASTElementLimitExceeded.throwIt(Long.MAX_VALUE);
      }
      if (steps >= 0.0) {
        // a number of steps which misses an integer by the fuzz only counts as that integer; the
        // difference is exact, where steps + fuzz would be rounded
        final double next = Math.ceil(steps);
        // the end test of Range is one bit stricter than the one of Table, Sum or Do
        final int fuzzBits = range ? END_FUZZ_BITS - 1 : END_FUZZ_BITS;
        // the fuzz is relative to the size of the limits, not to the width of the range: the
        // difference of the limits of {x, 2.*^-15, 2.04*^-15, 1.*^-17} carries the rounding
        // error of numbers of the size 2.*^-15
        final double magnitude = Math.max(Math.max(Math.abs(lowerLimit), Math.abs(upperLimit)),
            next * Math.abs(step));
        this.last = (long) ((next - steps) * Math.abs(step) < Math.scalb(magnitude, fuzzBits)
            ? next
            : Math.floor(steps));
      } else {
        this.last = -1L;
      }
    }

    /** The element <code>value</code> of the index {@link #k}. */
    private double clamp(double value) {
      if (range && k == last && (step < 0.0 ? value < upperLimit : value > upperLimit)) {
        return upperLimit;
      }
      return value;
    }

    @Override
    public int allocHint() {
      return (int) Math.min(last + 1, Integer.MAX_VALUE);
    }

    @Override
    public INum getLowerLimit() {
      return lowerLimitNum;
    }

    @Override
    public INum getStep() {
      return stepNum;
    }

    @Override
    public INum getUpperLimit() {
      return upperLimitNum;
    }

    @Override
    public boolean hasNext() {
      return k <= last;
    }

    @Override
    IExpr current() {
      return F.num(count);
    }

    @Override
    void advance() {
      // not count += step: the rounding errors of repeated additions add up, so that
      // {x, 0, 1, 0.1} would end in 0.7999999999999999, 0.8999999999999999, 0.9999999999999999
      k++;
      final double offset = k * step;
      count = lowerLimit + offset;
      if (Math.abs(count) < Math.scalb(Math.abs(offset), END_FUZZ_BITS)) {
        // the rounding residue of a cancellation: {x, -0.3, 0, 0.1} ends in 0.0
        count = 0.0;
      }
      count = clamp(count);
    }

    @Override
    boolean start() {
      k = 0;
      count = clamp(lowerLimit);
      return step < 0 ? !(lowerLimit < upperLimit) : !(lowerLimit > upperLimit);
    }
  }

  /** Iterate over machine integers. */
  private static final class IntIterator extends RangeIterator {

    /**
     * The element which will be returned by {@link #next()} and incremented by step afterwards.
     */
    int nextElement;

    final int lowerLimit;

    final int upperLimit;

    final int step;

    final IInteger lowerLimitZZ;

    final IInteger upperLimitZZ;

    final IInteger stepZZ;

    IntIterator(final ISymbol symbol, final int lowerLimit, final int upperLimit, final int step) {
      super(symbol);
      this.lowerLimit = lowerLimit;
      this.upperLimit = upperLimit;
      this.step = step;

      if (step < 0) {
        int limit = Integer.MIN_VALUE - step;
        if (limit > upperLimit) {
          throw new ArithmeticException("IntIterator out of int range (MIN_VALUE)");
        }
      } else {
        int limit = Integer.MAX_VALUE - step;
        if (limit < upperLimit) {
          throw new ArithmeticException("IntIterator out of int range (MAX_VALUE)");
        }
      }
      this.lowerLimitZZ = F.ZZ(lowerLimit);
      this.upperLimitZZ = F.ZZ(upperLimit);
      this.stepZZ = F.ZZ(step);
    }

    @Override
    public int allocHint() {
      if (step < 0) {
        return (lowerLimit - upperLimit) / (-step) + 1;
      }
      return (upperLimit - lowerLimit) / step + 1;
    }

    @Override
    public IInteger getLowerLimit() {
      return lowerLimitZZ;
    }

    @Override
    public IInteger getStep() {
      return stepZZ;
    }

    @Override
    public IInteger getUpperLimit() {
      return upperLimitZZ;
    }

    @Override
    public boolean hasNext() {
      if (step < 0) {
        return nextElement >= upperLimit;
      }
      return nextElement <= upperLimit;
    }

    @Override
    IExpr current() {
      return F.ZZ(nextElement);
    }

    @Override
    void advance() {
      nextElement += step;
    }

    @Override
    boolean start() {
      nextElement = lowerLimit;
      return step < 0 ? lowerLimit >= upperLimit : lowerLimit <= upperLimit;
    }
  }

  /**
   * Iterate over the values <code>lowerLimit + k*step</code> of an ordered kind of number. The
   * limits and the step are compared and added by the hooks {@link #lessEqual(IExpr, IExpr)},
   * {@link #isNegative(IExpr)} and {@link #add(IExpr, IExpr)}.
   */
  private abstract static class ExactRangeIterator extends RangeIterator {
    IExpr count;

    final IExpr lowerLimit;

    final IExpr upperLimit;

    final IExpr step;

    ExactRangeIterator(final ISymbol symbol, final IExpr lowerLimit, final IExpr upperLimit,
        final IExpr step) {
      super(symbol);
      this.lowerLimit = lowerLimit;
      this.upperLimit = upperLimit;
      this.step = step;
    }

    /** <code>true</code> if <code>a &lt;= b</code> can be decided to be true */
    abstract boolean lessEqual(IExpr a, IExpr b);

    /** <code>true</code> if <code>a &lt; b</code> can be decided to be true */
    abstract boolean less(IExpr a, IExpr b);

    abstract boolean isNegative(IExpr step);

    abstract IExpr add(IExpr a, IExpr b);

    @Override
    public IExpr getLowerLimit() {
      return lowerLimit;
    }

    @Override
    public IExpr getStep() {
      return step;
    }

    @Override
    public IExpr getUpperLimit() {
      return upperLimit;
    }

    @Override
    public boolean hasNext() {
      return isNegative(step) ? lessEqual(upperLimit, count) : lessEqual(count, upperLimit);
    }

    @Override
    IExpr current() {
      return count;
    }

    @Override
    void advance() {
      count = add(count, step);
    }

    @Override
    boolean start() {
      count = lowerLimit;
      // an empty range only if lowerLimit is decidably beyond upperLimit
      return isNegative(step) ? !less(lowerLimit, upperLimit) : !less(upperLimit, lowerLimit);
    }

  }

  /** Iterate over rationals. */
  private static final class RationalIterator extends ExactRangeIterator {

    RationalIterator(final ISymbol symbol, final IRational lowerLimit, final IRational upperLimit,
        final IRational step) {
      super(symbol, lowerLimit, upperLimit, step);
    }

    @Override
    public int allocHint() {
      IRational temp =
          ((IRational) lowerLimit).subtract((IRational) upperLimit).divideBy((IRational) step);
      IInteger hint = temp.numerator().div(temp.denominator()).abs();
      if (hint.isGT(F.ZZ(Integer.MAX_VALUE - 16))) {
        // more elements than one list can hold
        ASTElementLimitExceeded.checkMemory(Long.MAX_VALUE);
        return Integer.MAX_VALUE - 16;
      }
      int alloc = hint.toInt();
      if (alloc < 0) {
        return (-alloc) + 1;
      }
      return alloc + 1;
    }

    @Override
    boolean lessEqual(IExpr a, IExpr b) {
      return ((IRational) a).lessEqualThan((IRational) b).isTrue();
    }

    @Override
    boolean less(IExpr a, IExpr b) {
      return ((IRational) a).lessThan((IRational) b).isTrue();
    }

    @Override
    boolean isNegative(IExpr step) {
      return step.isNegative();
    }

    @Override
    IExpr add(IExpr a, IExpr b) {
      return ((IRational) a).add((IRational) b);
    }
  }

  /** Iterate over reals which are not machine numbers or rationals, e.g. arbitrary precision. */
  private static final class RealIterator extends ExactRangeIterator {

    RealIterator(final ISymbol symbol, final IReal lowerLimit, final IReal upperLimit,
        final IReal step) {
      super(symbol, lowerLimit, upperLimit, step);
    }

    @Override
    boolean lessEqual(IExpr a, IExpr b) {
      IReal x = (IReal) a;
      IReal y = (IReal) b;
      if (!x.isGT(y)) {
        return true;
      }
      // an element which overshoots an inexact limit by a few units in the last place counts
      double dx = x.doubleValue();
      double dy = y.doubleValue();
      return (x.isInexactNumber() || y.isInexactNumber())
          && Math.abs(dx - dy) < Math.scalb(Math.max(Math.abs(dx), Math.abs(dy)), END_FUZZ_BITS);
    }

    @Override
    boolean less(IExpr a, IExpr b) {
      return ((IReal) a).isLT((IReal) b);
    }

    @Override
    boolean isNegative(IExpr step) {
      return step.isNegative();
    }

    @Override
    IExpr add(IExpr a, IExpr b) {
      return a.plus(b);
    }
  }

  /** Iterate over quantities; all limits are converted to the unit of the lower limit. */
  private static final class QuantityIterator extends ExactRangeIterator {
    final IExpr unit;

    /** Converts the quantity to this iterator's unit; throws on incompatible units. */
    private static IAST toUnit(IAST quantity, IExpr unit) {
      if (quantity.arg2().equals(unit)) {
        return quantity;
      }
      IExpr magnitude = org.matheclipse.core.units.Units.convertMagnitude(quantity.arg1(),
          quantity.arg2(), unit, EvalEngine.get());
      if (magnitude.isNIL()) {
        // `1` and `2` are incompatible units
        throw new ArgumentTypeException("compat", F.list(quantity.arg2(), unit));
      }
      return F.Quantity(magnitude, unit);
    }

    QuantityIterator(final ISymbol symbol, IAST lowerLimit, IAST upperLimit, final IAST step) {
      super(symbol, lowerLimit, toUnit(upperLimit, lowerLimit.arg2()),
          toUnit(step, lowerLimit.arg2()));
      this.unit = lowerLimit.arg2();
    }

    QuantityIterator(final ISymbol symbol, IAST lowerLimit, IAST upperLimit) {
      this(symbol, lowerLimit, upperLimit, F.Quantity(F.C1, lowerLimit.arg2()));
    }

    QuantityIterator(final ISymbol symbol, IAST upperLimit) {
      this(symbol, F.Quantity(F.C1, upperLimit.arg2()), upperLimit);
    }

    @Override
    boolean lessEqual(IExpr a, IExpr b) {
      return a.first().lessEqualThan(b.first()).isTrue();
    }

    @Override
    boolean less(IExpr a, IExpr b) {
      return a.first().lessThan(b.first()).isTrue();
    }

    @Override
    boolean isNegative(IExpr step) {
      return step.first().isNegative();
    }

    @Override
    IExpr add(IExpr a, IExpr b) {
      return F.Quantity(EvalEngine.get().evaluate(F.Plus(a.first(), b.first())), unit);
    }
  }

  /**
   * Iterator specification for functions like <code>Table()</code> or <code>Sum()</code> or <code>
   * Product()</code>
   *
   * @param list a list representing an iterator specification
   * @param position the position of the list in the argument sequence, for printing an error if
   *        list cannot be converted into an iterator form
   * @param engine the evaluation engine
   * @return the iterator
   */
  public static IIterator<IExpr> create(final IAST list, int position, final EvalEngine engine) {
    return create(list, position, false, engine);
  }

  /**
   * Iterator specification for functions like <code>Table()</code>, <code>Do()</code> or
   * <code>Sum()</code>.
   *
   * @param list a list representing an iterator specification
   * @param position the position of the list in the argument sequence, for printing an error if
   *        list cannot be converted into an iterator form
   * @param unbounded if <code>true</code> an upper limit <code>Infinity</code> (with a positive
   *        step) or <code>-Infinity</code> (with a negative step) gives an iterator which never
   *        ends by itself; the caller has to stop it, for example by <code>Return</code>
   * @param engine the evaluation engine
   * @return the iterator
   */
  private static IIterator<IExpr> create(final IAST list, int position, boolean unbounded,
      final EvalEngine engine) {

    EvalEngine evalEngine = engine;
    IExpr lowerLimit;
    IExpr upperLimit;
    IExpr step;
    ISymbol variable;
    boolean fNumericMode;
    // fNumericMode = evalEngine.isNumericMode() ||
    // list.isMember(Predicates.isNumeric(), false);
    boolean oldNumericMode = evalEngine.isNumericMode();
    try {
      // {x, min, max, step}: an inexact min or step makes the elements machine numbers
      if ((list.size() >= 4 && list.arg2().isInexactNumber())
          || (list.size() == 5 && list.arg4().isInexactNumber())) {
        evalEngine.setNumericMode(true);
      }
      fNumericMode = evalEngine.isNumericMode();
      switch (list.size()) {
        case 2:
          lowerLimit = F.C1;
          upperLimit = levelOneParts(evalEngine.evalWithoutNumericReset(list.arg1()));
          step = F.C1;
          variable = null;
          if (upperLimit.isListOrAssociation()) {
            // {{e1, e2,...}} iterate over the elements of the list without assigning them to a
            // variable; the number of elements determines the number of iterations
            return new ExprListIterator(null, (IAST) upperLimit, evalEngine);
          }
          if (unbounded) {
            IIterator<IExpr> endless = unboundedIterator(variable, lowerLimit, upperLimit, step,
                fNumericMode, evalEngine);
            if (endless != null) {
              return endless;
            }
          }
          IIterator<IExpr> countIterator = rangeIterator(variable, null, upperLimit, null, true, false);
          if (countIterator != null) {
            return countIterator;
          }
          if (!list.arg1().isVariable() && !upperLimit.isRealResult()) {
            // Iterator does not have appropriate bounds.
            // A one element iterator is a count, not a variable, so a `vloc` "cannot be localized"
            // message would name something which was never meant to be a variable.
            throw new ArgumentTypeException(
                Errors.getMessage("iterb", F.list(list), EvalEngine.get()));
          }
          break;
        case 3:
          lowerLimit = F.C1;
          upperLimit = levelOneParts(evalEngine.evalWithoutNumericReset(list.arg2()));
          step = F.C1;

          variable = iteratorSymbol(list.arg1());
          if (upperLimit.isListOrAssociation()) {
            return new ExprListIterator(variable, (IAST) upperLimit, evalEngine);
          }
          break;
        case 4:
          lowerLimit = evalEngine.evalWithoutNumericReset(list.arg2());
          upperLimit = evalEngine.evalWithoutNumericReset(list.arg3());
          step = F.C1;

          variable = iteratorSymbol(list.arg1());
          break;

        case 5:
          lowerLimit = evalEngine.evalWithoutNumericReset(list.arg2());
          upperLimit = evalEngine.evalWithoutNumericReset(list.arg3());
          step = evalEngine.evalWithoutNumericReset(list.arg4());
          step = nonZeroStep(list, lowerLimit, upperLimit, step);
          if ((step.isInfinity() || step.isNegativeInfinity()) && lowerLimit.isReal()
              && upperLimit.isReal()) {
            // there are Floor((upperLimit-lowerLimit)/step)+1 values: only the first one
            upperLimit = lowerLimit;
            step = F.C1;
          }
          variable = iteratorSymbol(list.arg1());
          break;
        default:
          // Argument `1` at position `2` does not have the correct form for an iterator.
          String str = Errors.getMessage("itform", F.list(list, F.ZZ(position)), EvalEngine.get());
          throw new ArgumentTypeException(str);
      }
      if (!evalEngine.isNumericMode() && ((list.size() >= 4 && lowerLimit.isInexactNumber())
          || (list.size() == 5 && step.isInexactNumber()))) {
        // an inexact lower limit or step which was no literal, as in {x, 0, 1, 1/3.}
        fNumericMode = true;
        IExpr[] limits = evalNumerically(evalEngine, lowerLimit, upperLimit, step);
        lowerLimit = limits[0];
        upperLimit = limits[1];
        step = limits[2];
      }
      if (unbounded) {
        IIterator<IExpr> endless =
            unboundedIterator(variable, lowerLimit, upperLimit, step, fNumericMode, evalEngine);
        if (endless != null) {
          return endless;
        }
      }
      if (list.size() > 2) {
        // {max} was tried above; a limit the specification leaves out is not tested
        IIterator<IExpr> rangeIterator = rangeIterator(variable,
            list.size() > 3 ? lowerLimit : null, upperLimit, list.size() > 4 ? step : null, true,
            false);
        if (rangeIterator != null) {
          return rangeIterator;
        }
      }
      checkAppropriateBounds(list, lowerLimit, upperLimit, step);
      return new ExprIterator(variable, lowerLimit, upperLimit, step, fNumericMode, evalEngine);
    } catch (FlowControlException fce) {
      // a limit, or Throw, Abort, Return, Break in a bound leaves the iterating function
      throw fce;
    } catch (ArgumentTypeException atex) {
      throw atex;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // Argument `1` at position `2` does not have the correct form for an iterator.
      String str = Errors.getMessage("itform", F.list(list, F.ZZ(position)), EvalEngine.get());
      throw new ArgumentTypeException(str);
    } finally {
      evalEngine.setNumericMode(oldNumericMode);
    }
  }

  /**
   * Iterator specification for functions like <code>Table()</code> or <code>Sum()</code> or <code>
   * Product()</code>
   *
   * @param list a list representing an iterator specification
   * @param symbol the variable symbol
   * @param engine the evaluation engine
   * @return the iterator
   */
  public static IIterator<IExpr> create(final IAST list, final ISymbol symbol,
      final EvalEngine engine) {
    EvalEngine evalEngine = engine;
    IExpr lowerLimit;
    IExpr upperLimit;
    IExpr step;
    ISymbol variable;
    boolean fNumericMode;

    if (symbol != null && !isIteratorVariable(symbol)) {
      // Cannot assign to raw object `1`.
      throw new ArgumentTypeException(
          Errors.getMessage("setraw", F.list(symbol), EvalEngine.get()));
    }

    boolean localNumericMode = evalEngine.isNumericMode();
    try {

      fNumericMode = evalEngine.isNumericMode();
      switch (list.size()) {
        case 2:
          lowerLimit = F.C1;
          upperLimit = evalEngine.evalWithoutNumericReset(list.arg1());
          step = F.C1;
          variable = symbol;
          break;
        case 3:
          lowerLimit = evalEngine.evalWithoutNumericReset(list.arg1());
          upperLimit = levelOneParts(evalEngine.evalWithoutNumericReset(list.arg2()));
          step = F.C1;
          variable = symbol;
          if (upperLimit.isListOrAssociation()) {
            if (variable != null) {
              if (!isIteratorVariable(variable)) {
                // Cannot assign to raw object `1`.
                throw new ArgumentTypeException(
                    Errors.getMessage("setraw", F.list(variable), EvalEngine.get()));
              }
            } else {
              // Raw object `1` cannot be used as an iterator.
              throw new ArgumentTypeException(
                  Errors.getMessage("itraw", F.list(list.arg1()), EvalEngine.get()));
            }
            return new ExprListIterator(variable, (IAST) upperLimit, evalEngine);
          }
          break;
        case 4:
          // Range(min, max, step): an inexact min or step makes the elements machine numbers
          if (list.arg1().isInexactNumber() || list.arg3().isInexactNumber()) {
            evalEngine.setNumericMode(true);
          }
          lowerLimit = evalEngine.evalWithoutNumericReset(list.arg1());
          upperLimit = evalEngine.evalWithoutNumericReset(list.arg2());
          step = evalEngine.evalWithoutNumericReset(list.arg3());
          step = nonZeroStep(list, lowerLimit, upperLimit, step);
          variable = symbol;
          break;
        default:
          // Range has 1 to 3 arguments
          throw NoEvalException.CONST;
      }
      if (!evalEngine.isNumericMode() && list.size() == 4
          && (lowerLimit.isInexactNumber() || step.isInexactNumber())) {
        // an inexact lower limit or step which was no literal, as in Range(0, 1, 1/3.)
        fNumericMode = true;
        IExpr[] limits = evalNumerically(evalEngine, lowerLimit, upperLimit, step);
        lowerLimit = limits[0];
        upperLimit = limits[1];
        step = limits[2];
      }
      // Range(n) with a machine real n counts in exact integers: Range(3.5) is {1,2,3}
      IIterator<IExpr> rangeIterator = rangeIterator(variable, list.size() > 2 ? lowerLimit : null,
          upperLimit, list.size() > 3 ? step : null, list.size() > 2, true);
      if (rangeIterator != null) {
        return rangeIterator;
      }
      checkAppropriateBounds(list, lowerLimit, upperLimit, step);
      return new ExprIterator(variable, lowerLimit, upperLimit, step, fNumericMode, evalEngine);
    } catch (LimitException le) {
      throw le;
    } catch (ArgumentTypeException atex) {
      throw atex;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      throw new ClassCastException();
    } finally {
      evalEngine.setNumericMode(localNumericMode);
    }
  }

  /**
   * An iterator specification which is turned into an iterator only when the iteration over it
   * starts, i.e. after the iterators in front of it have assigned their variables. Its bounds may
   * therefore depend on those variables in any way, as in
   * <code>Table(x, {i, 3}, {x, 0, list[[i]]})</code> or
   * <code>Table(x, {i, 3}, {x, 0, If(IntegerQ(i), i, 0)})</code>. Creating all iterators up front
   * evaluated such a bound while <code>i</code> had no value - or a global one - and froze the
   * wrong range for every outer step.
   */
  private static final class LazyIterator implements IIterator<IExpr> {
    /** The iterator specification */
    private final IAST spec;

    /** The position of {@link #spec} in the calling function, for messages */
    private final int position;

    private final EvalEngine engine;

    /** An infinite upper limit gives an endless iterator */
    private final boolean unbounded;

    /** The iterator for the current values of the outer iterator variables */
    private IIterator<IExpr> delegate;

    private LazyIterator(IAST spec, int position, boolean unbounded, EvalEngine engine) {
      this.spec = spec;
      this.position = position;
      this.unbounded = unbounded;
      this.engine = engine;
    }

    private IIterator<IExpr> newDelegate() {
      delegate = create(spec, position, unbounded, engine);
      return delegate;
    }

    @Override
    public boolean setUp() {
      return newDelegate().setUp();
    }

    @Override
    public boolean setUpThrow() throws FlowControlException {
      return newDelegate().setUpThrow();
    }

    @Override
    public void tearDown() {
      if (delegate != null) {
        delegate.tearDown();
      }
    }

    @Override
    public boolean hasNext() {
      return delegate.hasNext();
    }

    @Override
    public IExpr next() {
      return delegate.next();
    }

    @Override
    public int allocHint() {
      return delegate.allocHint();
    }

    @Override
    public IExpr getLowerLimit() {
      return delegate.getLowerLimit();
    }

    @Override
    public IExpr getUpperLimit() {
      return delegate.getUpperLimit();
    }

    @Override
    public IExpr getStep() {
      return delegate.getStep();
    }

    @Override
    public ISymbol getVariable() {
      return delegate.getVariable();
    }

    @Override
    public boolean isNumericFunction() {
      return delegate.isNumericFunction();
    }

    @Override
    public boolean isSetIterator() {
      return delegate.isSetIterator();
    }

    @Override
    public boolean isValidVariable() {
      return delegate.isValidVariable();
    }

    @Override
    public boolean isUniform() {
      return delegate.isUniform();
    }

    @Override
    public boolean isInvalidNumeric() {
      return delegate.isInvalidNumeric();
    }
  }

  /**
   * The iterators for the specifications <code>ast.get(2), ast.get(3), ...</code> of a
   * <code>Table</code>, <code>Do</code>, <code>Sum</code> or <code>Product</code> call.
   *
   * <p>
   * Each iterator is created only when the iteration over it starts, so that its bounds are
   * evaluated with the current values of the variables of the iterators in front of it. Only the
   * form of each specification, which does not need any evaluation, is checked here.
   *
   * @param ast <code>head(body, spec1, spec2, ...)</code>
   * @param makeList if <code>true</code> a specification which is not a list is taken as the only
   *        element of a list; otherwise it has to evaluate to a real count
   * @param engine the evaluation engine
   * @return the iterators in the order of the specifications
   * @throws ArgumentTypeException if a specification does not have the form of an iterator
   */
  public static java.util.List<IIterator<IExpr>> createIterators(final IAST ast, boolean makeList,
      final EvalEngine engine) {
    return createIterators(ast, makeList, false, engine);
  }

  /**
   * Like {@link #createIterators(IAST, boolean, EvalEngine)}, but if <code>unbounded</code> is
   * <code>true</code> a list specification with an upper limit <code>Infinity</code> (or
   * <code>-Infinity</code> with a negative step) gives an iterator which never ends by itself, as
   * <code>Do</code> needs it for a loop which is left by <code>Return</code> or
   * <code>Break</code>.
   */
  public static java.util.List<IIterator<IExpr>> createIterators(final IAST ast, boolean makeList,
      boolean unbounded, final EvalEngine engine) {
    java.util.List<IIterator<IExpr>> iterList = new java.util.ArrayList<IIterator<IExpr>>();
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      if (makeList) {
        spec = spec.makeList();
      }
      if (spec.isList()) {
        checkIteratorForm((IAST) spec, i);
        iterList.add(new LazyIterator((IAST) spec, i, unbounded, engine));
      } else {
        // a bare count is evaluated before the iteration starts:
        // Table(x, {i, 2}, i) reports nliter
        IExpr count = engine.evaluate(spec);
        if (unbounded && count.isInfinity()) {
          // Do(expr, Infinity) runs until Return or Break leaves the loop
          iterList.add(new LazyIterator(F.list(count), i, unbounded, engine));
          continue;
        }
        if (!count.isReal() && count.isNumericFunction() && count.isRealResult()) {
          // a numeric constant like Pi or Sqrt(2) counts like its value: Table(x, Pi) has 3
          // elements. The exact Floor decides a count close to an integer, Table(x, 3-Pi/10^16) has
          // 2 elements; a machine value only if Floor stays unevaluated
          IExpr value = engine.evalQuiet(F.Floor(count));
          if (!value.isInteger()) {
            value = engine.evalN(count);
          }
          if (value.isReal()) {
            count = value;
          }
        }
        if (!count.isReal()) {
          // Non-list iterator `1` at position `2` does not evaluate to a real numeric value.
          throw new ArgumentTypeException(
              Errors.getMessage("nliter", F.list(spec, F.ZZ(i)), engine));
        }
        iterList.add(create(F.list(count), i, engine));
      }
    }
    return iterList;
  }

  /**
   * Check the form of the iterator specification <code>list</code> without evaluating any part of
   * it: <code>{max}</code>, <code>{var, max}</code>, <code>{var, min, max}</code> or
   * <code>{var, min, max, step}</code> with a variable <code>var</code> which can be assigned.
   *
   * @param list the iterator specification
   * @param position the position of <code>list</code> in the calling function
   * @throws ArgumentTypeException if <code>list</code> does not have the form of an iterator
   */
  private static void checkIteratorForm(final IAST list, int position)
      throws ArgumentTypeException {
    if (list.size() < 2 || list.size() > 5) {
      // Argument `1` at position `2` does not have the correct form for an iterator.
      throw new ArgumentTypeException(
          Errors.getMessage("itform", F.list(list, F.ZZ(position)), EvalEngine.get()));
    }
    if (list.size() > 2) {
      iteratorSymbol(list.arg1());
    }
  }

  /**
   * Like {@link #create(IAST, int, EvalEngine)}, but the bounds are evaluated while the
   * <code>localVariables</code> have no value. <code>Sum</code> and <code>Product</code> reduce
   * their innermost iterator first; the variables of the outer iterators must stay symbolic in its
   * bounds and not take a global value.
   *
   * @param list the iterator specification
   * @param position the position of <code>list</code> in the calling function
   * @param localVariables the variables of the outer iterators
   * @param engine the evaluation engine
   * @return the iterator
   */
  public static IIterator<IExpr> createLocal(final IAST list, int position,
      final IAST localVariables, final EvalEngine engine) {
    if (localVariables.argSize() == 0) {
      return create(list, position, engine);
    }
    java.util.List<IIterator<IExpr>> result = new java.util.ArrayList<IIterator<IExpr>>(1);
    engine.evalBlock(() -> {
      result.add(create(list, position, engine));
      return S.Null;
    }, localVariables);
    return result.get(0);
  }

  /**
   * The variables of all iterator specifications of <code>ast</code> but the last, except the
   * variable of the last one. The innermost iterator of <code>Sum</code> or <code>Product</code> is
   * reduced on its own; these are the variables which must stay symbolic while that happens.
   *
   * @param ast <code>head(body, spec1, spec2, ..., specN)</code>
   * @return a list of symbols, possibly empty
   */
  public static IAST outerIteratorVariables(final IAST ast) {
    IExpr last = ast.last();
    IExpr innerVariable = last.isList() && last.size() > 2 ? last.first() : F.NIL;
    IAST variables = iteratorVariables(ast, ast.size() - 1);
    IASTAppendable result = F.ListAlloc(variables.size());
    variables.forEach(v -> {
      if (!v.equals(innerVariable)) {
        result.append(v);
      }
    });
    return result;
  }

  /**
   * Test if an iterator <code>{h, {v1, v2, ...}}</code> of <code>ast</code>, behind its first
   * argument, takes a list or an association as a value. A function of such an iterator variable
   * can't be evaluated with a symbol for the variable: <code>{5,7} - h</code> threads over the list
   * <code>{5,7}</code>, and a list value of <code>h</code> substituted afterwards gives a nested
   * list.
   *
   * @param ast a call like <code>Sum(f, iter1, iter2, ...)</code>
   */
  public static boolean hasListValues(final IAST ast) {
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      if (spec.isList2() && spec.second().isList()
          && ((IAST) spec.second()).exists(v -> v.isList() || v.isAssociation())) {
        return true;
      }
    }
    return false;
  }

  /**
   * <code>ast</code> with the evaluated values of its iterators <code>{h, values}</code> whose
   * <code>values</code> isn't written as a list but evaluates to one, like <code>{h, vals}</code>
   * with <code>vals = {{1,0}, {0,1}}</code>, so that {@link #hasListValues(IAST)} sees them. A
   * value which depends on another iterator variable is left alone.
   *
   * @return <code>ast</code> if no value was evaluated to a list
   */
  public static IAST withEvaluatedValueLists(final IAST ast, EvalEngine engine) {
    IASTMutable result = F.NIL;
    IAST variables = null;
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      if (!spec.isList2() || spec.second().isList() || spec.second().isNumber()
          || !spec.first().isVariable()) {
        continue;
      }
      if (variables == null) {
        variables = iteratorVariables(ast, ast.size());
      }
      final IAST iteratorVariables = variables;
      // exists() compares the arguments only, contains() also matches the head List
      if (!spec.second().isFree(x -> iteratorVariables.exists(v -> v.equals(x)), true)) {
        continue;
      }
      IExpr values = engine.evaluate(spec.second());
      if (values.isList()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, F.list(spec.first(), values));
      }
    }
    return result.orElse(ast);
  }

  /**
   * The variables of the iterator specifications <code>ast.get(2), ..., ast.get(end - 1)</code>.
   *
   * @param ast <code>head(body, spec1, spec2, ...)</code>
   * @param end the position after the last specification to look at
   * @return a list of distinct symbols, possibly empty
   */
  public static IAST iteratorVariables(final IAST ast, int end) {
    IASTAppendable result = F.ListAlloc(end);
    for (int i = 2; i < end; i++) {
      IExpr spec = ast.get(i);
      if (spec.isList() && spec.size() > 2 && spec.first().isVariable()
          && !result.contains(spec.first())) {
        result.append(spec.first());
      }
    }
    return result;
  }

  /**
   * Test if one of the <code>variables</code> occurs in <code>before</code> but no longer in
   * <code>after</code>, the result of evaluating <code>before</code> while the variables are
   * symbolic. Then the evaluation did not keep a dependency on the variable, as
   * <code>IntegerQ(i)</code> or <code>Length(Range(i))</code> don't, and its result must not stand
   * in for the values the variable takes during the iteration: for
   * <code>Sum(x, {i, 3}, {x, 0, If(IntegerQ(i), i, 0)})</code> the upper limit would become
   * <code>0</code>.
   *
   * @param before the unevaluated expression
   * @param after the evaluated expression
   * @param variables a list of symbols
   * @return <code>true</code> if the evaluation lost one of the variables
   */
  public static boolean losesVariable(IExpr before, IExpr after, IAST variables) {
    return variables.exists(v -> !before.isFree(v) && after.isFree(v));
  }

  /**
   * Switch the engine to numeric mode and evaluate the limits and the step of an iterator in it.
   *
   * @return <code>{lower, upper, step}</code>
   */
  private static IExpr[] evalNumerically(EvalEngine engine, IExpr lower, IExpr upper,
      IExpr step) {
    engine.setNumericMode(true);
    return new IExpr[] {engine.evalWithoutNumericReset(lower),
        engine.evalWithoutNumericReset(upper), engine.evalWithoutNumericReset(step)};
  }

  /**
   * The specialized iterator for numeric limits: machine reals, machine integers, rationals,
   * quantities or other reals, tried in this order. A limit which the specification leaves out is
   * passed as <code>null</code> and is <code>1</code>.
   * <p>
   * Elements are <code>min + k*step</code>, so their type comes from the lower limit and the step.
   * The upper limit only bounds them: <code>{i, 2.5}</code> gives <code>1, 2</code> and
   * <code>{x, 0, 0.3, 1/10}</code> gives <code>0, 1/10, 1/5, 3/10</code>.
   *
   * @param variable the iterator variable or <code>null</code>
   * @param lower the lower limit or <code>null</code> for <code>1</code>
   * @param upper the upper limit
   * @param step the step or <code>null</code> for <code>1</code>
   * @param allowDouble if <code>false</code> no {@link DoubleIterator} is created
   * @param range the iterator of <code>Range</code>, whose end test is one bit stricter than the
   *        one of <code>Table</code>, <code>Sum</code> or <code>Do</code>, and which never goes
   *        beyond its upper limit
   * @return <code>null</code> if the limits are not all numbers of one kind
   */
  private static IIterator<IExpr> rangeIterator(ISymbol variable, IExpr lower, IExpr upper,
      IExpr step, boolean allowDouble, boolean range) {
    // machine numbers only: an arbitrary precision limit or step keeps its precision
    if (allowDouble && (lower instanceof Num || step instanceof Num)
        && (lower == null || lower instanceof Num) && upper instanceof Num
        && (step == null || step instanceof Num)) {
      return new DoubleIterator(variable, lower == null ? 1.0 : ((Num) lower).doubleValue(),
          ((Num) upper).doubleValue(), step == null ? 1.0 : ((Num) step).doubleValue(),
          range);
    }
    if ((lower == null || lower.isInteger()) && upper.isInteger()
        && (step == null || step.isInteger())) {
      try {
        return new IntIterator(variable, lower == null ? 1 : ((IInteger) lower).toInt(),
            ((IInteger) upper).toInt(), step == null ? 1 : ((IInteger) step).toInt());
      } catch (ArithmeticException ae) {
        // out of int range
      }
    }
    if ((lower == null || lower.isRational()) && upper.isRational()
        && (step == null || step.isRational())) {
      return new RationalIterator(variable, lower == null ? F.C1 : (IRational) lower,
          (IRational) upper, step == null ? F.C1 : (IRational) step);
    }
    if ((lower == null || lower.isQuantity()) && upper.isQuantity()
        && (step == null || step.isQuantity())) {
      if (lower == null) {
        return new QuantityIterator(variable, (IAST) upper);
      }
      if (step == null) {
        return new QuantityIterator(variable, (IAST) lower, (IAST) upper);
      }
      return new QuantityIterator(variable, (IAST) lower, (IAST) upper, (IAST) step);
    }
    if ((lower == null || lower.isReal()) && upper.isReal() && (step == null || step.isReal())) {
      return new RealIterator(variable, lower == null ? F.C1 : (IReal) lower, (IReal) upper,
          step == null ? F.C1 : (IReal) step);
    }
    return null;
  }

  /**
   * An iterator which counts from a real <code>lower</code> limit towards an infinite
   * <code>upper</code> limit in the direction of the real <code>step</code> and never ends by
   * itself.
   *
   * @return <code>null</code> if the limits and step do not describe such an endless range
   */
  private static IIterator<IExpr> unboundedIterator(ISymbol variable, IExpr lower, IExpr upper,
      IExpr step, boolean numericMode, EvalEngine engine) {
    if (lower.isReal() && step.isReal() && ((upper.isInfinity() && step.isPositive())
        || (upper.isNegativeInfinity() && step.isNegative()))) {
      ExprIterator iterator = new ExprIterator(variable, lower, upper, step, numericMode, engine);
      iterator.unbounded = true;
      return iterator;
    }
    return null;
  }

  /**
   * Throws {@link ArgumentTypeException} if the range specification does not have appropriate
   * bounds.
   * 
   * @param list
   * @param lowerLimit
   * @param upperLimit
   * @param step
   */
  public static void checkAppropriateBounds(final IAST list, IExpr lowerLimit, IExpr upperLimit,
      IExpr step) throws ArgumentTypeException {
    if (step.isRealResult() && lowerLimit.isRealResult() && upperLimit.hasComplexNumber()) {
      // Range specification in `1` does not have appropriate bounds.
      String str = Errors.getMessage("range", F.list(list), EvalEngine.get());
      throw new ArgumentTypeException(str);
    }
  }

  /**
   * The variable <code>arg1</code> of an iterator specification.
   *
   * @throws ArgumentTypeException with the "itraw" message if <code>arg1</code> is no symbol, or
   *         the "setraw" message if the symbol cannot be assigned to
   */
  private static ISymbol iteratorSymbol(IExpr arg1) {
    if (!(arg1 instanceof ISymbol)) {
      // Raw object `1` cannot be used as an iterator.
      throw new ArgumentTypeException(Errors.getMessage("itraw", F.list(arg1), EvalEngine.get()));
    }
    ISymbol sym = (ISymbol) arg1;
    if (!isIteratorVariable(sym)) {
      // Cannot assign to raw object `1`.
      throw new ArgumentTypeException(Errors.getMessage("setraw", F.list(sym), EvalEngine.get()));
    }
    return sym;
  }

  /**
   * Test if <code>symbol</code> can be the variable of an iterator. A {@link FormalSymbol} is
   * Protected and still qualifies: the evaluating functions replace it by a fresh symbol first (see
   * {@link #evaluateWithLocalizedVariables(IAST, EvalEngine)}), and <code>TeXForm</code> or
   * <code>MathMLForm</code> only read the iterator of a <code>Sum</code> which contains it.
   */
  private static boolean isIteratorVariable(ISymbol symbol) {
    return symbol.isVariable()
        && (!symbol.hasProtectedAttribute() || symbol instanceof FormalSymbol);
  }

  /**
   * Reject a step of <code>0</code>, which would make the iterator run forever. The range iterators
   * advance by <code>count += step</code> and stop by comparing against the upper limit, so a step
   * of <code>0</code> never terminates.
   *
   * @throws ArgumentTypeException if <code>step</code> is zero
   */
  private static IExpr nonZeroStep(final IAST list, IExpr lowerLimit, IExpr upperLimit, IExpr step)
      throws ArgumentTypeException {
    if (F.isExactZero(step)) {
      if (lowerLimit.isNumber() && lowerLimit.equals(upperLimit)) {
        // {i, 3, 3, 0} has the only element 3
        return F.C1;
      }
      // Iterator does not have appropriate bounds.
      throw new ArgumentTypeException(Errors.getMessage("iterb", F.list(list), EvalEngine.get()));
    }
    return step;
  }

  /**
   * Evaluate a <code>Table</code>, <code>Sum</code>, <code>Product</code> or <code>Do</code> whose
   * iterator variables include a subscript such as <code>Subscript[a, 1]</code> or a
   * {@link FormalSymbol} such as <code>\[FormalK]</code>.
   *
   * <p>
   * An iterator gives its variable a value. A subscript can't hold one, and a formal symbol is
   * shared by every evaluation on every thread and must never hold one. Each such iterator variable
   * is therefore replaced by a fresh symbol throughout the call - in the body and in the bounds of
   * the other iterators - the call is evaluated, and the original variable is put back into
   * whatever of the result still mentions it.
   *
   * @param ast the call, <code>head[body, iterator1, iterator2, ...]</code>, unevaluated
   * @return <code>null</code> when the caller has to evaluate <code>ast</code> itself: no iterator
   *         variable needs a fresh symbol, or only subscripts did and the call does not evaluate;
   *         {@link F#NIL} when a formal symbol was replaced and the call does not evaluate - the
   *         caller must not go on with the formal symbol, which it would have to assign; otherwise
   *         the result
   */
  public static IExpr evaluateWithLocalizedVariables(final IAST ast, EvalEngine engine) {
    boolean formalSymbol = false;
    java.util.Map<IExpr, IExpr> forward = null;
    java.util.List<IExpr> indexed = null;
    for (int i = 2; i < ast.size(); i++) {
      IExpr iterator = ast.get(i);
      // {i, imax}, {i, imin, imax}, ... - in {imax} the first element is a count, not a variable
      if (iterator.isList() && iterator.argSize() >= 2) {
        IExpr variable = iterator.first();
        if (forward != null && forward.containsKey(variable)) {
          continue;
        }
        if (variable.isSubscript()) {
          if (forward == null) {
            forward = new java.util.HashMap<IExpr, IExpr>();
          }
          forward.put(variable, F.Dummy("Subscript" + EvalEngine.uniqueName("$")));
        } else if (variable.isAST() && variable.head().isSymbol()
            && !variable.head().isBuiltInSymbol() && variable.isFreeOfPatterns()) {
          // an indexed variable ll[1] stands for itself in the body, like a symbol
          if (forward == null) {
            forward = new java.util.HashMap<IExpr, IExpr>();
          }
          forward.put(variable,
              F.Dummy(((ISymbol) variable.head()).getSymbolName() + EvalEngine.uniqueName("$")));
          if (indexed == null) {
            indexed = new java.util.ArrayList<IExpr>();
          }
          indexed.add(variable);
        } else if (variable instanceof FormalSymbol) {
          if (forward == null) {
            forward = new java.util.HashMap<IExpr, IExpr>();
          }
          forward.put(variable, localVariable((FormalSymbol) variable));
          formalSymbol = true;
        }
      }
    }
    if (forward == null) {
      return null;
    }
    if (indexed != null && (ast.isAST(S.Do) || ast.isAST(S.Table))) {
      return evaluateWithIndexedVariables(ast, forward, indexed, engine);
    }
    IExpr result = evaluateRenamed(ast, forward, engine);
    return result.isPresent() || formalSymbol ? result : null;
  }

  /**
   * <code>Do</code> or <code>Table</code> with an iterator variable like <code>ll[1]</code>: the
   * variable is renamed in the call, and the body assigns it each value first, so that an
   * expression which refers to it only through another value sees it too. The definitions of the
   * heads of the variables are restored afterwards.
   */
  private static IExpr evaluateWithIndexedVariables(final IAST ast,
      java.util.Map<IExpr, IExpr> forward, java.util.List<IExpr> indexed, EvalEngine engine) {
    IASTMutable renamed = (IASTMutable) F.subst(ast, forward);
    IASTAppendable body = F.ast(S.CompoundExpression, indexed.size() + 1);
    java.util.Map<ISymbol, IExpr> savedDownValues = new java.util.LinkedHashMap<ISymbol, IExpr>();
    for (IExpr variable : indexed) {
      body.append(F.Set(variable, forward.get(variable)));
      ISymbol head = (ISymbol) variable.head();
      if (!savedDownValues.containsKey(head)) {
        savedDownValues.put(head, engine.evaluate(F.DownValues(head)));
      }
    }
    body.append(renamed.arg1());
    renamed.set(1, body);
    IExpr result;
    try {
      for (IExpr variable : indexed) {
        // a value it has already would hide the one of each step
        engine.evalQuiet(F.Unset(variable));
      }
      result = engine.evaluate(renamed);
    } finally {
      for (java.util.Map.Entry<ISymbol, IExpr> entry : savedDownValues.entrySet()) {
        engine.evaluate(F.Set(F.DownValues(entry.getKey()), entry.getValue()));
      }
    }
    return restoreLocalized(result, forward);
  }

  /**
   * A fresh symbol which stands in for the formal symbol <code>variable</code> while a localizing
   * construct is evaluated, named like the local variables of <code>Module</code>.
   *
   * @param variable the formal symbol
   * @return a new {@link Context#DUMMY} symbol
   */
  public static ISymbol localVariable(FormalSymbol variable) {
    return F.Dummy(variable.getSymbolName() + EvalEngine.uniqueName("$"));
  }

  /**
   * Put the variables back into <code>result</code> which were replaced by the fresh symbols of
   * <code>forward</code>.
   *
   * @param result the result evaluated with the fresh symbols
   * @param forward maps each variable to the fresh symbol which replaces it
   * @return <code>result</code> with each fresh symbol replaced by its variable
   */
  public static IExpr restoreLocalized(IExpr result, java.util.Map<IExpr, IExpr> forward) {
    java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
    for (java.util.Map.Entry<IExpr, IExpr> entry : forward.entrySet()) {
      back.put(entry.getValue(), entry.getKey());
    }
    return F.subst(result, back);
  }

  /**
   * Replace the keys of <code>forward</code> by their values throughout <code>ast</code>, evaluate
   * the result, and put the keys back into it.
   *
   * @param ast the unevaluated call
   * @param forward maps each variable to the fresh symbol which replaces it
   * @return {@link F#NIL} if the call does not evaluate
   */
  public static IExpr evaluateRenamed(final IAST ast, java.util.Map<IExpr, IExpr> forward,
      EvalEngine engine) {
    IExpr renamed = F.subst(ast, forward);
    IExpr result = restoreLocalized(engine.evaluate(renamed), forward);
    // an unevaluated call comes back as it went in; answering it would evaluate it again forever
    return result.equals(ast) ? F.NIL : result;
  }

}
