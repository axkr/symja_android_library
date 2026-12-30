package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import org.hipparchus.stat.descriptive.DescriptiveStatistics;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.BreakException;
import org.matheclipse.core.eval.exception.ContinueException;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.exception.NoEvalException;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractSymbolEvaluator;
import org.matheclipse.core.eval.interfaces.IFastFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.eval.steps.DialogStepsListener;
import org.matheclipse.core.eval.steps.StepDialog;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.eval.steps.StepsListener;
import org.matheclipse.core.eval.tasks.EventLoop;
import org.matheclipse.core.eval.util.Iterator;
import org.matheclipse.core.expression.B1;
import org.matheclipse.core.expression.B2;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.FormalSymbol;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IArraySymbol;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IIterator;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.FileSandbox;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.visit.ModuleReplaceAll;

public final class Programming {

  private static final AbstractFunctionEvaluator NestWhileListEvaluator = new NestWhileList();

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Abort.setEvaluator(new Abort());
      S.AbsoluteTiming.setEvaluator(new AbsoluteTiming());
      S.Break.setEvaluator(new Break());
      S.Block.setEvaluator(new Block());
      S.Catch.setEvaluator(new Catch());
      S.Check.setEvaluator(new Check());
      S.AbortProtect.setEvaluator(new AbortProtect());
      S.CheckAbort.setEvaluator(new CheckAbort());
      S.CompoundExpression.setEvaluator(new CompoundExpression());
      S.Condition.setEvaluator(new Condition());
      S.Continue.setEvaluator(new Continue());
      S.Defer.setEvaluator(new Defer());
      S.Do.setEvaluator(new Do());
      S.FixedPoint.setEvaluator(new FixedPoint());
      S.FixedPointList.setEvaluator(new FixedPointList());
      S.For.setEvaluator(new For());
      S.If.setEvaluator(new If());
      S.Indexed.setEvaluator(new Indexed());
      S.Interrupt.setEvaluator(new Interrupt());
      S.List.setEvaluator(new ListFunction());
      S.Module.setEvaluator(new Module());
      S.Monitor.setEvaluator(new Monitor());
      S.DynamicModule.setEvaluator(new DynamicModule());
      S.Nest.setEvaluator(new Nest());
      S.Once.setEvaluator(new Once());
      S.NestList.setEvaluator(new NestList());
      S.NestWhile.setEvaluator(new NestWhile());
      S.NestWhileList.setEvaluator(NestWhileListEvaluator);
      S.Pause.setEvaluator(new Pause());
      S.SessionTime.setEvaluator(new SessionTime());
      S.Quiet.setEvaluator(new Quiet());
      S.Reap.setEvaluator(new Reap());
      S.RepeatedTiming.setEvaluator(new RepeatedTiming());
      S.Return.setEvaluator(new Return());
      S.Sow.setEvaluator(new Sow());
      S.Stack.setEvaluator(new Stack());
      S.StackBegin.setEvaluator(new StackBegin());
      S.Switch.setEvaluator(new Switch());
      S.TimeConstrained.setEvaluator(new TimeConstrained());
      S.EvaluationData.setEvaluator(new EvaluationData());
      S.TimeRemaining.setEvaluator(new TimeRemaining());
      S.Timing.setEvaluator(new Timing());
      S.TimeUsed.setEvaluator(new TimeUsed());
      S.$TimeUnit.setEvaluator(new $TimeUnit());
      S.Throw.setEvaluator(new Throw());
      S.Unevaluated.setEvaluator(new Unevaluated());
      S.Which.setEvaluator(new Which());
      S.While.setEvaluator(new While());
      S.Until.setEvaluator(new Until());
      S.With.setEvaluator(new With());

      if (!Config.FUZZY_PARSER) {
        S.On.setEvaluator(new On());
        S.Off.setEvaluator(new Off());
        S.MaxMemoryUsed.setEvaluator(new MaxMemoryUsed());
        S.MemoryAvailable.setEvaluator(new MemoryAvailable());
        S.MemoryInUse.setEvaluator(new MemoryInUse());
        S.Trace.setEvaluator(new Trace());
        S.TraceDialog.setEvaluator(new TraceDialog());
        S.TraceForm.setEvaluator(new TraceForm());
      }
    }
  }

  /**
   * Register {@link S#TraceForm} where the free form parser is in use and the tracing functions are
   * therefore left out.
   *
   * <p>
   * They are left out because they are unbounded: {@link S#Trace} writes down every turn of the
   * evaluation loop, {@link S#On} prints for the rest of the session, and {@link S#TraceDialog}
   * holds an evaluation open waiting for a reader who, on a request which answers once and is
   * finished, is not there. <code>TraceForm</code> is none of those things - it stops at three
   * levels of nesting and five thousand steps unless it is asked for more - so a caller which wants
   * to show a derivation can ask for this one back.
   *
   * @see org.matheclipse.core.basic.Config#FUZZY_PARSER
   */
  public static void initTraceForm() {
    S.TraceForm.setEvaluator(new TraceForm());
  }

  /**
   *
   *
   * <pre>
   * Abort()
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * aborts an evaluation completely and returns <code>$Aborted</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Print("a"); Abort(); Print("b")
   * $Aborted
   * </pre>
   */
  private static final class Abort extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // inside AbortProtect the abort waits for the end of the protected region
        engine.abort();
        return S.Null;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class AbsoluteTiming extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        final long begin = System.currentTimeMillis();
        final IExpr result = engine.evaluate(ast.arg1());
        double value = (System.currentTimeMillis() - begin) / 1000.0;
        return F.list(F.num(value), result);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }

  /**
   *
   *
   * <pre>
   * Break()
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * exits a <code>For</code>, <code>While</code>, or <code>Do</code> loop.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; n = 0
   * &gt;&gt; While(True, If(n&gt;10, Break()); n=n+1)
   * &gt;&gt; n
   * 11
   * </pre>
   */
  private static final class Break extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        throw BreakException.CONST;
      }
      if (ast.isAST1()) {
        // Break(value) leaves the innermost loop with value
        throw new BreakException(engine.evaluate(ast.arg1()), null);
      }
      if (ast.isAST2()) {
        // Break(value, head) leaves the innermost loop with that head
        throw new BreakException(engine.evaluate(ast.arg1()), ast.arg2());
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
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
   * Block({list_of_local_variables}, expr )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> for the <code>list_of_local_variables</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; $blck=Block({$i=10}, $i=$i+1; Return($i))
   * 11
   * </pre>
   */
  private static final class Block extends AbstractCoreFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IAST blockVariablesList = Validate.checkLocalVariableList(ast, 1, engine);
      if (blockVariablesList.isPresent()) {
        final java.util.Set<IExpr> locals = new java.util.HashSet<IExpr>();
        for (int i = 1; i < blockVariablesList.size(); i++) {
          IExpr variable = blockVariablesList.get(i);
          IExpr symbol = variable.isSymbol() ? variable : variable.first();
          if (!locals.add(symbol)) {
            // a second local with the same name would be saved twice and the outer value lost on
            // the way out
            // Duplicate local variable `1` found in local variable specification `2`.
            return Errors.printMessage(S.Block, "dup", F.list(symbol, blockVariablesList), engine);
          }
        }
        IExpr localized = evaluateWithLocalizedFormalSymbols(ast, blockVariablesList, engine);
        if (localized.isPresent()) {
          return localized;
        }
        final IExpr result = engine.evalBlock(ast.arg2(), blockVariablesList);
        if (locals.contains(S.$Assumptions)) {
          // as for Assuming(): a series which diverges for x>1 has a value for a general x
          engine.markEvaluated(result);
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * <code>Block({\[FormalK] = 3}, \[FormalK])</code>: a formal symbol can never hold a value, so
     * it is replaced by a fresh symbol in the local variable list and in the body. The initializers
     * are evaluated outside the block and keep the formal symbol.
     *
     * @return {@link F#NIL} if no local variable is a formal symbol
     */
    private static @AllowNIL IExpr evaluateWithLocalizedFormalSymbols(final IAST ast,
        final IAST blockVariablesList, EvalEngine engine) {
      java.util.Map<IExpr, IExpr> forward = null;
      IASTMutable variables = F.NIL;
      for (int i = 1; i < blockVariablesList.size(); i++) {
        IExpr variable = blockVariablesList.get(i);
        IExpr symbol = variable.isSymbol() ? variable : variable.first();
        if (symbol instanceof FormalSymbol) {
          if (forward == null) {
            forward = new java.util.HashMap<IExpr, IExpr>();
            variables = blockVariablesList.copy();
          }
          IExpr localSymbol = forward.get(symbol);
          if (localSymbol == null) {
            localSymbol = Iterator.localVariable((FormalSymbol) symbol);
            forward.put(symbol, localSymbol);
          }
          variables.set(i,
              variable.isSymbol() ? localSymbol : ((IAST) variable).setAtCopy(1, localSymbol));
        }
      }
      if (forward == null) {
        return F.NIL;
      }
      IAST block = F.Block(variables, F.subst(ast.arg2(), forward));
      return Iterator.restoreLocalized(engine.evaluate(block), forward);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Catch extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize >= 1 && argSize <= 3) {
        try {
          return engine.evaluate(ast.arg1());
        } catch (final ThrowException e) {
          final int size = ast.size();
          switch (size) {
            case 2:
              return e.getValue();
            case 3: {
              final IPatternMatcher matcher = engine.evalPatternMatcher(ast.arg2());
              IExpr tag = engine.evaluate(e.getTag());
              if (matcher.test(tag)) {
                return e.getValue();
              }
              throw e;
            }
            case 4: {
              final IPatternMatcher matcher = engine.evalPatternMatcher(ast.arg2());
              IExpr tag = engine.evaluate(e.getTag());
              if (matcher.test(tag)) {
                IExpr head = engine.evaluate(ast.arg3());
                return F.binaryAST2(head, e.getValue(), tag);
              }
              throw e;
            }
            default:
              return e.getValue();
          }
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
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
   * <code>Check(expr, failure)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code>, and returns the result, unless messages were generated, in which
   * case <code>failure</code> will be returned.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Check(2^(3), err)
   * 8
   * </code>
   * </pre>
   *
   * <p>
   * <code>0^(-42)</code> prints message: &quot;Power: Infinite expression 1/0^42 encountered.&quot;
   *
   * <pre>
   * <code>&gt;&gt; Check(0^(-42), failure)
   * failure
   * </code>
   * </pre>
   */
  private static final class Check extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize >= 2) {
        // Check(expr, failexpr, s1::t1, s2::t2, ...) and Check(expr, failexpr, {s1::t1, ...})
        Set<String> messageNames = null;
        if (argSize >= 3) {
          messageNames = new HashSet<String>();
          for (int i = 3; i <= argSize; i++) {
            messageNames.addAll(messageNames(ast.get(i)));
          }
        }
        // inside Quiet the messages of expr are still seen by this Check, only not printed; the
        // quiet mode of an internal speculative evaluation below it still hides them
        final boolean quiet = engine.isQuietMode();
        final Errors.CheckScope scope = Errors.enterCheck(quiet, messageNames);
        IExpr arg1;
        try {
          engine.setQuietMode(false);
          arg1 = engine.evaluate(ast.arg1());
        } catch (RecursionLimitExceeded | IterationLimitExceeded lex) {
          // the limit issues a message: $RecursionLimit::reclim or $IterationLimit::itlim
          if (!limitMessageChecked(lex, messageNames)) {
            throw lex;
          }
          if (!quiet) {
            Errors.printMessage(
                lex instanceof RecursionLimitExceeded ? S.$RecursionLimit : S.$IterationLimit, lex,
                engine);
          }
          return engine.evaluate(ast.arg2());
        } finally {
          engine.setQuietMode(quiet);
          Errors.exitCheck(scope);
        }
        if (scope.isFired()) {
          return engine.evaluate(ast.arg2());
        }
        return arg1;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    /**
     * Does a <code>Check</code> with these message names (<code>null</code> for all messages) see
     * the message of the exceeded limit?
     */
    private static boolean limitMessageChecked(RuntimeException lex, Set<String> messageNames) {
      if (lex instanceof RecursionLimitExceeded) {
        // exceeding the recursion limit terminates the whole evaluation, unless the message is
        // named explicitly
        return messageNames != null && (messageNames.contains("$RecursionLimit::reclim")
            || messageNames.contains("$RecursionLimit::reclim2"));
      }
      return messageNames == null || messageNames.contains("$IterationLimit::itlim");
    }

    /**
     * The <code>symbol::tag</code> names of one argument of
     * <code>Check(expr, failexpr, {s1::t1, s2::t2, ...})</code>.
     * An entry which isn't a message name (a message group name) matches no message.
     */
    private static Set<String> messageNames(IExpr messages) {
      Set<String> names = new HashSet<String>();
      IAST list = messages.makeList();
      for (int i = 1; i < list.size(); i++) {
        IExpr entry = list.get(i);
        if (entry.isAST(S.MessageName, 3) && entry.first().isSymbol()) {
          names.add(entry.first().toString() + "::" + entry.second().toString());
        }
      }
      return names;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>AbortProtect(expr)
   * </code>
   * </pre>
   *
   * <p>
   * evaluates <code>expr</code> without interruption by an abort. An abort which happens meanwhile
   * takes effect when the evaluation of <code>expr</code> is finished.
   * </p>
   */
  private static final class AbortProtect extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        return engine.evalAbortProtected(ast.arg1());
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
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
   * <code>CheckAbort(expr, failure-expr)
   * </code>
   * </pre>
   *
   * <p>
   * evaluates <code>expr</code>, and returns the result, unless <code>Abort</code> was called
   * during the evaluation, in which case <code>failure-expr</code> will be returned.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; CheckAbort(Abort(); -1, 41) + 1
   * 42
   *
   * &gt;&gt; CheckAbort(abc; -1, 41) + 1
   * 0
   * </code>
   * </pre>
   */
  private static final class CheckAbort extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        return engine.evalCheckAbort(ast.arg1(), ast.arg2());
      }
      if (ast.isAST3()) {
        IExpr option = engine.evaluate(ast.arg3());
        if (!option.isRuleAST() || option.first() != S.PropagateAborts) {
          return F.NIL;
        }
        IExpr propagate = option.second();
        if (propagate.isTrue()) {
          // the fail expression runs and the abort goes on past CheckAbort
          IExpr aborted = F.headAST0(S.Abort);
          IExpr result = engine.evalCheckAbort(ast.arg1(), aborted);
          if (result == aborted) {
            engine.evaluate(ast.arg2());
            throw AbortException.REQUESTED;
          }
          return result;
        }
        if (propagate.isFalse()) {
          try {
            IExpr result = engine.evalCheckAbort(ast.arg1(), ast.arg2());
            if (TimeLimits.spendInterrupt(engine)) {
              // cut short by the interrupt of the time limit, and returned anyway
              return engine.evaluate(ast.arg2());
            }
            return result;
          } catch (RuntimeException rex) {
            // the end of a TimeConstrained is caught too; its limit is spent and the evaluation
            // goes on
            if (TimeLimits.spend(rex, engine)) {
              return engine.evaluate(ast.arg2());
            }
            throw rex;
          }
        }
        if (propagate.isAutomatic()) {
          return engine.evalCheckAbort(ast.arg1(), ast.arg2());
        }
        return F.NIL;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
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
   * CompoundExpression(expr1, expr2, ...)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * expr1; expr2; ...
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates its arguments in turn, returning the last result.
   *
   * </blockquote>
   */
  private static final class CompoundExpression extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (EvaluationControlFunctions.hasLabel(ast)) {
        // Goto(tag) continues after Label(tag)
        return EvaluationControlFunctions.evaluateWithLabels(ast, engine);
      }
      IExpr result = S.Null;
      for (int i = 1; i <= argSize; i++) {
        if (i == argSize && i > 1 && ast.get(i) == S.Null) {
          // "expr;" - the input history keeps the value of expr
          engine.setSuppressedOutput(result);
          return S.Null;
        }
        result = engine.evaluate(ast.get(i));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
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
   * Condition(pattern, expr)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * pattern /; expr
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * places an additional constraint on <code>pattern</code> that only allows it to match if
   * <code>expr</code> evaluates to <code>True</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The controlling expression of a <code>Condition</code> can use variables from the pattern:
   *
   * <pre>
   * &gt; f(3) /. f(x_) /; x&gt;0 -&gt; t
   * t
   *
   * &gt;&gt; f(-3) /. f(x_) /; x&gt;0 -&gt; t
   * f(-3)
   * </pre>
   *
   * <p>
   * <code>Condition</code> can be used in an assignment:
   *
   * <pre>
   * &gt;&gt; f(x_) := p(x) /; x&gt;0
   * &gt;&gt; f(3)
   * p(3)
   *
   * &gt;&gt; f(-3)
   * f(-3)
   * </pre>
   */
  private static final class Condition extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public final IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST2()) {
        // the engine doesn't check the number of arguments of an IFastFunctionEvaluator
        return engine.checkBuiltinArgsSize(ast, this);
      }
      if (engine.isEvalRHSMode()) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        return B2.conditionEval(arg1, arg2, engine);
      }
      return B2.conditionPattern(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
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
   * Continue()
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * continues with the next iteration in a <code>For</code>, <code>While</code>, or <code>Do
   * </code> loop.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; For(i=1, i&lt;=8, i=i+1, If(Mod(i,2) == 0, Continue()); Print(i))
   *  | 1
   *  | 3
   *  | 5
   *  | 7
   * </pre>
   */
  private static final class Continue extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        throw ContinueException.CONST;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>Defer(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>Defer</code> doesn't evaluate <code>expr</code> and didn't appear in the output
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Defer(3*2)
   * 3*2
   * </code>
   * </pre>
   */
  private static class Defer extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // if (!ToggleFeature.DEFER) {
      // return F.NIL;
      // }
      // IExpr arg1=ast.arg1();
      // return arg1;
      // if (arg1.isAST()){
      // IAST copy=(IAST)arg1.copy();
      // copy.addEvalFlags(IAST.DEFER_AST);
      // return copy;
      // }
      if (ast.isAST1()) {
        return F.NIL;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * Do(expr, {max})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> <code>max</code> times.
   *
   * </blockquote>
   *
   * <pre>
   * Do(expr, {i, max})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> <code>max</code> times, substituting <code>i</code> in <code>
   * expr</code> with values from <code>1</code> to <code>max</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Do(expr, {i, min, max})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * starts with <code>i = min</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Do(expr, {i, min, max, step})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * uses a step size of <code>step</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Do(expr, {i, {i1, i2, ...}})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * uses values <code>i1, i2, ... for i</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Do(expr, {i, imin, imax}, {j, jmin, jmax}, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates expr for each j from jmin to jmax, for each i from imin to imax, etc.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Do(Print(i), {i, 2, 4})
   *  | 2
   *  | 3
   *  | 4
   *
   * &gt;&gt; Do(Print({i, j}), {i,1,2}, {j,3,5})
   *  | {1, 3}
   *  | {1, 4}
   *  | {1, 5}
   *  | {2, 3}
   *  | {2, 4}
   *  | {2, 5}
   * </pre>
   *
   * <p>
   * You can use 'Break()' and 'Continue()' inside 'Do':
   *
   * <pre>
   * &gt;&gt; Do(If(i &gt; 10, Break(), If(Mod(i, 2) == 0, Continue()); Print(i)), {i, 5, 20})
   *  | 5
   *  | 7
   *  | 9
   *
   * &gt;&gt; Do(Print("hi"),{1+1})
   *  | hi
   *  | hi
   * </pre>
   */
  private static final class Do extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2) {
        // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
        // declared `expectedArgSize` has to be enforced here before the arguments are read
        return engine.checkBuiltinArgsSize(ast, this);
      }
      // Do[..., {Subscript[i, 1], 4}]: a subscript as the iterator variable, or a formal symbol
      IExpr localized =
          org.matheclipse.core.eval.util.Iterator.evaluateWithLocalizedVariables(ast, engine);
      if (localized != null) {
        return localized;
      }
      try {
        // a bare count is a valid specification, as it is for Table: Do(expr, 3) runs three
        // times. Anything else is reported (nliter) instead of silently doing nothing.
        // An upper limit Infinity runs until Return or Break leaves the loop.
        final DoIterator generator =
            new DoIterator(Iterator.createIterators(ast, false, true, engine), engine);
        try {
          return generator.doIt(ast.arg1());
        } catch (final NoEvalException e) {
          // Iterator `1` does not have appropriate bounds.
          return Errors.printMessage(ast.topHead(), "iterb",
              F.list(ast.get(generator.fInvalidIterator + 2)), engine);
        }
      } catch (final ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  public static class DoIterator {

    final java.util.List<? extends IIterator<IExpr>> fIterList;
    final EvalEngine fEngine;
    int fIndex;
    /** The position of the iterator which didn't determine its values, or <code>-1</code>. */
    int fInvalidIterator = -1;

    public DoIterator(final java.util.List<? extends IIterator<IExpr>> iterList,
        EvalEngine engine) {
      fIterList = iterList;
      fEngine = engine;
      fIndex = 0;
    }

    public @AllowNIL IExpr doIt(IExpr input) {
      if (fIndex < fIterList.size()) {
        final int position = fIndex;
        final IIterator<IExpr> iter = fIterList.get(position);
        try {
          // setUp() may have given the variable its first value when it fails, so tearDown() has
          // to run then as well; it leaves an iteration alone which never started
          final boolean started = iter.setUp();
          final IExpr lowerLimit = iter.getLowerLimit();
          if (lowerLimit != null && lowerLimit.isDirectedInfinity()) {
            // a loop can't start at an infinite value
            throw NoEvalException.CONST;
          }
          if (started) {
            // $IterationLimit bounds one evaluation chain, not the number of loop passes
            long iterationCounter = 0;
            fIndex++;
            try {
              while (iter.hasNext()) {
                try {
                  iter.next();
                  doIt(input);
                  fEngine.checkTimeLimit();
                  if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
                    IterationLimitExceeded.throwIt(iterationCounter, input);
                  }
                } catch (final ReturnException e) {
                  if (position > 0 || !e.isFor(S.Do)) {
                    // Return leaves all iterators of one Do, as Break does
                    throw e;
                  }
                  return e.getValue();
                } catch (final BreakException e) {
                  if (position > 0 || !e.isFor(S.Do)) {
                    // the iterators of one Do are one loop: Break leaves all of them
                    throw e;
                  }
                  return e.getValue();
                } catch (final ContinueException e) {
                }
              }
            } finally {
              --fIndex;
            }
          }
        } catch (final NoEvalException nee) {
          if (fInvalidIterator < 0) {
            fInvalidIterator = position;
          }
          throw nee;
        } finally {
          iter.tearDown();
        }
        return S.Null;
      }
      fEngine.evaluateNIL(input);

      return F.NIL;
    }
  }
  /**
   *
   *
   * <pre>
   * FixedPoint(f, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * starting with <code>expr</code>, iteratively applies <code>f</code> until the result no longer
   * changes.
   *
   * </blockquote>
   *
   * <pre>
   * FixedPoint(f, expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * performs at most <code>n</code> iterations.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FixedPoint(Cos, 1.0)
   * 0.7390851332151607
   *
   * &gt;&gt; FixedPoint(#+1 &amp;, 1, 20)
   * 21
   *
   * &gt;&gt; FixedPoint(f, x, 0)
   * x
   * </pre>
   *
   * <p>
   * Non-negative integer expected.
   *
   * <pre>
   * &gt;&gt; FixedPoint(f, x, -1)
   * FixedPoint(f, x, -1)
   *
   * &gt;&gt; FixedPoint(Cos, 1.0, Infinity)
   * 0.739085
   * </pre>
   */
  private static final class FixedPoint extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      boolean numericMode = engine.isNumericMode();
      try {
        IExpr f = ast.arg1();
        // if (f.isAtom() && !f.isSymbol()) {
        // // Nonatomic expression expected at position `1` in `2`.
        // return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
        // }
        int maxIterations = Integer.MAX_VALUE;
        if (argSize == 3) {
          IExpr arg3 = ast.arg3();
          if (arg3.isInfinity()) {
            maxIterations = Integer.MAX_VALUE;
          } else if (arg3.isNegativeInfinity()) {
            maxIterations = Integer.MIN_VALUE;
          } else {
            maxIterations = Validate.checkNonNegativeIntType(ast, 3);
          }
        }
        if (maxIterations < 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intnm", ast, 3, EvalEngine.get());
        }
        if (maxIterations == 0) {
          return ast.arg2();
        } else {
          final BiPredicate<IExpr, IExpr> sameTest =
              fixedPointTest(option[0], maxIterations, engine);
          IExpr current = ast.arg2();
          long iterationCounter = 0;
          IExpr last;
          // the test is given the previous and the new value, in that order
          do {
            last = current;
            current = engine.evaluate(F.Apply(f, F.list(current)));
            engine.checkTimeLimit();
            if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
              IterationLimitExceeded.throwIt(iterationCounter, ast);
            }
          } while ((!sameTest.test(last, current)) && (--maxIterations > 0));
          return current;
        }
      } finally {
        engine.setNumericMode(numericMode);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }

  }

  /**
   * The test with which <code>FixedPoint</code> and <code>FixedPointList</code> compare the last
   * and the new element.
   * <p>
   * With a finite number of steps two expressions with different hash codes are not the same
   * without a closer look: <code>f(f(...f(x)...))</code> and <code>f(...f(x)...)</code> are told
   * apart at once, where the comparison walks down the whole chain and stops at the recursion
   * limit. Without such a number the walk stays: its limit ends an iteration whose elements only
   * grow.
   *
   * @param sameTestOption the value of the <code>SameTest</code> option
   * @param maxIterations the number of steps, <code>Integer.MAX_VALUE</code> for no limit
   */
  private static BiPredicate<IExpr, IExpr> fixedPointTest(final IExpr sameTestOption,
      final int maxIterations, final EvalEngine engine) {
    final BiPredicate<IExpr, IExpr> sameTest = Predicates.sameTest(sameTestOption, engine);
    if (sameTestOption != S.Automatic || maxIterations == Integer.MAX_VALUE) {
      return sameTest;
    }
    // only numbers compare with a tolerance; for an expression isSame() is equals()
    return (x, y) -> !(x.isAST() && y.isAST() && x.hashCode() != y.hashCode())
        && sameTest.test(x, y);
  }

  /**
   *
   *
   * <pre>
   * FixedPointList(f, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * starting with <code>expr</code>, iteratively applies <code>f</code> until the result no longer
   * changes, and returns a list of all intermediate results.
   *
   * </blockquote>
   *
   * <pre>
   * FixedPointList(f, expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * performs at most <code>n</code> iterations.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FixedPointList(Cos, 1.0, 4)
   * {1.0,0.5403023058681398,0.8575532158463934,0.6542897904977791,0.7934803587425656}
   * </pre>
   *
   * <p>
   * Observe the convergence of Newton's method for approximating square roots:<br>
   *
   * <pre>
   * &gt;&gt; newton(n_) := FixedPointList(.5(# + n/#) &amp;, 1.);
   * &gt;&gt; newton(9)
   * {1.0,5.0,3.4,3.023529411764706,3.00009155413138,3.000000001396984,3.0,3.0}
   * </pre>
   *
   * <p>
   * Get the &ldquo;hailstone&rdquo; sequence of a number:<br>
   *
   * <pre>
   * &gt;&gt; collatz(1) := 1;
   * &gt;&gt; collatz(x_ ? EvenQ) := x / 2;
   * &gt;&gt; collatz(x_) := 3*x + 1;
   * &gt;&gt; FixedPointList(collatz, 14)
   * {14,7,22,11,34,17,52,26,13,40,20,10,5,16,8,4,2,1,1}
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt; FixedPointList(f, x, 0)
   * {x}
   * </pre>
   *
   * <p>
   * Non-negative integer expected.
   *
   * <pre>
   * &gt;&gt; FixedPointList(f, x, -1)
   * FixedPointList(f,x,-1)
   *
   * &gt;&gt; Last(FixedPointList(Cos, 1.0, Infinity))
   * 0.7390851332151607
   * </pre>
   */
  private static final class FixedPointList extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      boolean numericMode = engine.isNumericMode();
      try {
        IExpr f = ast.arg1();
        // if (f.isNumber()) {
        // // Nonatomic expression expected at position `1` in `2`.
        // return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
        // }
        IExpr current = ast.arg2();
        int iterations = Integer.MAX_VALUE;
        if (argSize == 3) {
          if (ast.arg3().isInfinity()) {
            iterations = Integer.MAX_VALUE;
          } else if (ast.arg3().isNegativeInfinity()) {
            iterations = Integer.MIN_VALUE;
          } else {
            iterations = Validate.checkNonNegativeIntType(ast, 3);
          }
        }
        if (iterations < 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intnm", ast, 3, EvalEngine.get());
        }
        if (iterations == 0) {
          return F.list(ast.arg2());
        }
        final BiPredicate<IExpr, IExpr> sameTest = fixedPointTest(option[0], iterations, engine);
        IASTAppendable list = F.ListAlloc(iterations < 100 ? iterations : 32);
        list.append(current);

        long iterationCounter = 0;
        IExpr last;
        // the test is given the previous and the new value, in that order
        do {
          last = current;
          current = engine.evaluate(F.Apply(f, F.list(current)));
          list.append(current);

          engine.checkTimeLimit();
          if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
            IterationLimitExceeded.throwIt(iterationCounter, ast);
          }
        } while ((!sameTest.test(last, current)) && (--iterations > 0));
        return list;
      } finally {
        engine.setNumericMode(numericMode);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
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
   * For(start, test, incr, body)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>start</code>, and then iteratively <code>body</code> and <code>incr</code> as
   * long as test evaluates to <code>True</code>.
   *
   * </blockquote>
   *
   * <pre>
   * For(start, test, incr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates only <code>incr</code> and no <code>body</code>.
   *
   * </blockquote>
   *
   * <pre>
   * For(start, test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * runs the loop without any body.<br>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Compute the factorial of 10 using 'For':
   *
   * <pre>
   * &gt;&gt; n := 1
   * &gt;&gt; For(i=1, i&lt;=10, i=i+1, n = n * i)
   * &gt;&gt; n
   * 3628800
   *
   * &gt;&gt; n == 10!
   * True
   *
   * &gt;&gt; n := 1
   * &gt;&gt; For(i=1, i&lt;=10, i=i+1, If(i &gt; 5, Return(i)); n = n * i)
   * 6
   *
   * &gt;&gt; n
   * 120
   * </pre>
   */
  private static final class For extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 3 || ast.argSize() > 4) {
        // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
        // declared `expectedArgSize` has to be enforced here before the arguments are read
        return engine.checkBuiltinArgsSize(ast, this);
      }
      // $IterationLimit bounds one evaluation chain, not the number of loop passes
      long iterationCounter = 0;

      // For(start, test, incr, body)
      engine.evaluateNIL(ast.arg1()); // start
      IExpr test = ast.arg2();
      IExpr incr = ast.arg3();
      IExpr body = S.Null;
      if (ast.size() == 5) {
        body = ast.arg4();
      }
      while (true) {
        try {
          if (!loopTest(test, S.For, engine)) {
            return S.Null;
          }
          if (ast.size() == 5) {
            engine.evaluateNIL(body);
          }
        } catch (final BreakException e) {
          if (!e.isFor(S.For)) {
            throw e;
          }
          return e.getValue();
        } catch (final ContinueException e) {
          engine.checkTimeLimit();
          if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
            IterationLimitExceeded.throwIt(iterationCounter, ast);
          }
          // as in While: a Return leaves the loop and the function around it
        }
        engine.checkTimeLimit();
        if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
          IterationLimitExceeded.throwIt(iterationCounter, ast);
        }
        engine.evaluateNIL(incr);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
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
   * If(cond, pos, neg)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>pos</code> if <code>cond</code> evaluates to <code>True</code>, and <code>neg
   * </code> if it evaluates to <code>False</code>.
   *
   * </blockquote>
   *
   * <pre>
   * If(cond, pos, neg, other)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>other</code> if <code>cond</code> evaluates to neither <code>True</code> nor
   * <code>False</code>.
   *
   * </blockquote>
   *
   * <pre>
   * If(cond, pos)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>Null</code> if <code>cond</code> evaluates to <code>False</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; If(1&lt;2, a, b)
   * a
   * </pre>
   *
   * <p>
   * If the second branch is not specified, <code>Null</code> is taken:
   *
   * <blockquote>
   *
   * <blockquote>
   *
   * <p>
   * If(1&lt;2, a) a
   *
   * <p>
   * If(False, a) //FullForm Null
   *
   * </blockquote>
   *
   * </blockquote>
   *
   * <p>
   * You might use comments (inside <code>(*</code> and <code>*)</code>) to make the branches of
   * <code>If</code> more readable:
   *
   * <pre>
   * &gt;&gt; If(a, (*then*) b, (*else*) c);
   * </pre>
   */
  private static final class If extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2 || ast.argSize() > 4) {
        // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
        // declared `expectedArgSize` has to be enforced here before the arguments are read
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final IExpr temp = engine.evaluate(ast.arg1());
      if (temp.isUndefined()) {
        return F.NIL;
      }
      if (temp.isFalse()) {
        if (ast.size() >= 4) {
          return engine.evaluate(ast.arg3());
        }

        return S.Null;
      }

      if (temp.isTrue()) {
        return engine.evaluate(ast.arg2());
      }

      if (ast.size() == 5) {
        return engine.evaluate(ast.arg4());
      }
      if (!temp.equals(ast.arg1())) {
        // the undecided condition stays in its evaluated form, the branches stay held
        return ast.setAtCopy(1, temp);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Indexed extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg2 = ast.arg2();
      if (!arg2.isList()) {
        return ast.setAtCopy(2, F.List(arg2));
      }
      IExpr arg1 = ast.arg1();
      if (SymbolicArrayUtil.isSymbolicArrayHead(arg1)) {
        return SymbolicArrayFunctions.indexedSymbolicArray((IAST) arg1, (IAST) arg2);
      }
      if (arg1 instanceof IArraySymbol) {
        // Indexed(a, {i,j}) is the component representation of a symbolic array and stays as it is
        return F.NIL;
      }
      if (arg1.isList()) {
        // the integer indices are applied one at a time while the expression is a list:
        // Indexed({{a, b}, c}, {1, All}) is Indexed({a, b}, {All}); the arguments of another
        // expression or the values of an association aren't components
        IExpr part = arg1;
        int used = 0;
        while (part.isList() && used < arg2.argSize()) {
          IExpr index = arg2.getAt(used + 1);
          if (index.isNumber() && !index.isInteger() || index.isZero()) {
            // The index `1` is not a nonzero integer.
            return Errors.printMessage(S.Indexed, "ind", F.list(index), engine);
          }
          if (!index.isInteger()) {
            break;
          }
          int i = index.toIntDefault();
          if (F.isNotPresent(i) || Math.abs(i) > part.argSize()) {
            // Part `1` of `2` does not exist.
            return Errors.printMessage(S.Indexed, "partw", F.list(index, part), engine);
          }
          part = ((IAST) part).get(i > 0 ? i : part.size() + i);
          used++;
        }
        if (used == arg2.argSize()) {
          return part;
        }
        if (used > 0) {
          return F.binaryAST2(S.Indexed, part, ((IAST) arg2).subList(used + 1));
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>Interrupt( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Interrupt an evaluation and returns <code>$Aborted</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>Print(test1)</code> prints string: &quot;test1&quot;
   *
   * <pre>
   * <code>&gt;&gt; Print(test1); Interrupt(); Print(test2)
   * $Aborted
   * </code>
   * </pre>
   */
  private static final class Interrupt extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        throw AbortException.REQUESTED;
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>List(e1, e2, ..., ei)
   * </code>
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * <code>{e1, e2, ..., ei}
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents a list containing the elements <code>e1...ei</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * 'List' is the head of lists:
   *
   * <pre>
   * <code>&gt;&gt; Head({1, 2, 3})
   * List
   * </code>
   * </pre>
   *
   * <p>
   * Lists can be nested:
   *
   * <pre>
   * <code>&gt;&gt; {{a, b, {c, d}}}
   * {{a, b, {c, d}}}
   * </code>
   * </pre>
   */
  private static final class ListFunction extends AbstractFunctionEvaluator
      implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (leftHandSide.isList()) {
        if (builtinSymbol == S.SetDelayed) {
          return threadSetDelayed((IAST) leftHandSide, rightHandSide, engine);
        }
        if (!rightHandSide.isList()
            || ((IAST) rightHandSide).size() != ((IAST) leftHandSide).size()) {
          // Lists `1` and `2` are not the same shape.
          Errors.printMessage(S.Set, "shape", F.list(leftHandSide, rightHandSide), engine);
          return rightHandSide;
        }
        // thread over lists; a sublist which does not fit its value is reported on its own
        IExpr temp =
            engine.threadASTListArgs(F.Set(leftHandSide, rightHandSide), S.Thread, "tdlen");
        if (temp.isPresent()) {
          return engine.evaluate(temp);
        }
      }
      return F.NIL;
    }

    /**
     * <code>{a, b} := {1, 2}</code> defines each element with the unevaluated element of the
     * right-hand side. The right-hand side stays held, so it has to be a written list.
     */
    private static IExpr threadSetDelayed(IAST leftHandSide, IExpr rightHandSide,
        EvalEngine engine) {
      if (!rightHandSide.isList() || ((IAST) rightHandSide).size() != leftHandSide.size()) {
        // Lists `1` and `2` are not the same shape.
        Errors.printMessage(S.SetDelayed, "shape", F.list(leftHandSide, rightHandSide), engine);
        return S.$Failed;
      }
      IAST values = (IAST) rightHandSide;
      return leftHandSide.mapThread(values, (x, y) -> engine.evaluate(F.SetDelayed(x, y)));
    }
  }

  private static class MaxMemoryUsed extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        if (!FileSandbox.isHostVisible(engine)) {
          // the memory of the process is shared by every session of a server
          return F.NIL;
        }
        long freeMemory = Runtime.getRuntime().totalMemory();
        return F.ZZ(freeMemory);
      }
      if (ast.isAST1()) {
        // MaxMemoryUsed(expr) evaluates expr; the memory is estimated as the larger of the heap
        // growth during the evaluation and the bytes of the result
        boolean hostVisible = FileSandbox.isHostVisible(engine);
        Runtime runtime = Runtime.getRuntime();
        long before = runtime.totalMemory() - runtime.freeMemory();
        IExpr result = engine.evaluate(ast.arg1());
        long used = hostVisible ? runtime.totalMemory() - runtime.freeMemory() - before : 0L;
        IExpr byteCount = S.ByteCount.of(engine, result);
        long bytes = byteCount.isInteger() ? byteCount.toLongDefault() : 0L;
        return F.ZZ(Math.max(Math.max(used, bytes), 1L));
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static class MemoryAvailable extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        if (!FileSandbox.isHostVisible(engine)) {
          // the memory of the process is shared by every session of a server
          return F.NIL;
        }
        long freeMemory = Runtime.getRuntime().freeMemory();
        return F.ZZ(freeMemory);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class MemoryInUse extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        if (!FileSandbox.isHostVisible(engine)) {
          // the memory of the process is shared by every session of a server
          return F.NIL;
        }
        long freeMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        return F.ZZ(freeMemory);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   *
   * <pre>
   * Module({list_of_local_variables}, expr )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> for the <code>list_of_local_variables</code> by renaming local
   * variables.
   *
   * </blockquote>
   */
  /**
   * <code>Once[expr]</code> - evaluate <code>expr</code> the first time it is met and answer the
   * same result ever after, without evaluating it again.
   *
   * <p>
   * The point is usually not the saved work but the second evaluation not happening at all: a
   * notebook writes <code>Once[ImportComponent["…"]]</code> for a component every page shares, and
   * <code>Once[attachListeners[#]] &amp;</code> so that a listener is attached to a thing once and
   * not once per event.
   *
   * <p>
   * What is remembered belongs to this kernel session. A second argument naming a persistence
   * location is accepted and treated the same way - nothing here outlives the session.
   */
  private static final class Once extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr held = ast.arg1();
      IExpr remembered = engine.getOnce(held);
      if (remembered != null) {
        return remembered;
      }
      IExpr result = engine.evaluate(held);
      engine.putOnce(held, result);
      return result;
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
      newSymbol.setAttributes(ISymbol.HOLDFIRST);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Monitor(expr, mon)
   * </code>
   * </pre>
   *
   * <p>
   * evaluates <code>expr</code> and returns its value. An interactive front end shows the current
   * value of <code>mon</code> during the evaluation; without one <code>mon</code> isn't evaluated.
   */
  private static final class Monitor extends AbstractCoreFunctionEvaluator {

    @Override
    public int status() {
      // the monitored expression is not displayed
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        return engine.evaluate(ast.arg1());
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Module extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {
    /** */
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST2()) {
        // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
        // declared `expectedArgSize` has to be enforced here before the arguments are read
        return engine.checkBuiltinArgsSize(ast, this);
      }
      return evaluateModule(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * DynamicModule({list_of_local_variables}, expr )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> for the <code>list_of_local_variables</code> by renaming local
   * variables, the way <code>Module</code> does.
   *
   * </blockquote>
   *
   * <p>
   * What <code>DynamicModule</code> adds in a notebook is how long the localization lasts: its
   * variables belong to the interactive object it produced and survive for as long as that object
   * is on screen, rather than only for the one evaluation. That is a property of the displayed
   * object, so where there is nothing displaying it the two are the same thing - which is what
   * makes <code>DynamicModule[{x = 0}, x^2]</code> answer <code>0</code> here.
   *
   * <p>
   * Options such as <code>Initialization</code> may follow the body and are ignored.
   */
  private static final class DynamicModule extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evaluateModule(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   *
   * <pre>
   * Nest(f, expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * starting with <code>expr</code>, iteratively applies <code>f</code> <code>n</code> times and
   * returns the final result.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Nest(f, x, 3)
   * f(f(f(x)))
   *
   * &gt;&gt; Nest((1+#) ^ 2 &amp;, x, 2)
   * (1+(1+x)^2)^2
   * </pre>
   */
  private static final class Nest extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg3 = ast.arg3();
      if (arg3.isInteger()) {
        int n = arg3.toIntDefault();
        if (n < 0) {
          // Positive integer (less equal 2147483647) expected at position `2` in `1`.
          return Errors.printPositionMessage(S.Nest, "intpm", ast, 3, engine);
        }
        if (Config.MAX_LOOP_COUNT < n) {
          IterationLimitExceeded.throwIt(n, ast);
        }
        return nest(ast.arg2(), ast.arg1(), n, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * NestList(f, expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * starting with <code>expr</code>, iteratively applies <code>f</code> <code>n</code> times and
   * returns a list of all intermediate results.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; NestList(f, x, 3)
   * {x,f(x),f(f(x)),f(f(f(x)))}
   *
   * &gt;&gt; NestList(2 # &amp;, 1, 8)
   * {1,2,4,8,16,32,64,128,256}
   * </pre>
   */
  private static final class NestList extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = ast.arg3().toMachineInt();
      if (n < 0) {
        // Positive integer (less equal 2147483647) expected at position `2` in `1`.
        return Errors.printPositionMessage(S.Nest, "intpm", ast, 3, engine);
      }
      if (Config.MAX_LOOP_COUNT < n) {
        IterationLimitExceeded.throwIt(n, ast);
      }
      if (Config.MAX_AST_SIZE <= n) {
        ASTElementLimitExceeded.throwIt(n + 1L);
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      return nestList(arg2, n, x -> F.unaryAST1(arg1, x), S.List, engine);
    }

    public static IAST nestList(final IExpr expr, final int n, final Function<IExpr, IExpr> fn,
        final IExpr resultHead, EvalEngine engine) {
      IASTAppendable resultList = F.ast(resultHead, n + 1);
      IExpr temp = expr;
      resultList.append(temp);
      for (int i = 0; i < n; i++) {
        temp = engine.evaluate(fn.apply(temp));
        resultList.append(temp);
      }
      return resultList;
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
   * NestWhile(f, expr, test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies a function <code>f</code> repeatedly on an expression <code>expr</code>, until applying
   * <code>test</code> on the result no longer yields <code>True</code>.
   *
   * </blockquote>
   *
   * <pre>
   * NestWhile(f, expr, test, m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * supplies the last <code>m</code> results to <code>test</code> (default value: <code>1</code> ).
   *
   * </blockquote>
   *
   * <pre>
   * NestWhile(f, expr, test, All)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * supplies all results gained so far to <code>test</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Divide by 2 until the result is no longer an integer:
   *
   * <pre>
   * &gt;&gt; NestWhile(#/2&amp;, 10000, IntegerQ)
   * 625/2
   * </pre>
   */
  private static final class NestWhile extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = F.C1;
      if (ast.argSize() > 4) {
        // only the last values are kept, not the list of all of them
        return NestWhileList.nestWhileList(ast, true, engine);
      }
      if (ast.argSize() >= 4) {
        n = ast.arg4();
      }
      return nestWhile(ast.arg2(), ast.arg3(), x -> F.unaryAST1(ast.arg1(), x), n, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_6;
    }

    public static @AllowNIL IExpr nestWhile(final IExpr expr, final IExpr test,
        final Function<IExpr, IExpr> fn, final IExpr n, EvalEngine engine) {
      if (n == S.All) {
        IExpr temp = expr;
        IASTAppendable testFunction = F.ast(test);
        testFunction.append(temp);
        while (engine.evalTrue(testFunction)) {
          temp = engine.evaluate(fn.apply(temp));
          testFunction.append(temp);
        }
        return temp;
      }
      int extraTimes = n.toIntDefault();
      if (extraTimes <= 0) {
        return F.NIL;
      }
      IExpr temp = expr;
      if (Config.MAX_AST_SIZE < extraTimes) {
        // Maximum AST limit `1` exceeded.
        return Errors.printMessage(S.NestWhile, "zzmaxast", F.List(extraTimes), engine);
      }
      IExpr[] args = new IExpr[extraTimes];
      args[0] = temp;
      for (int i = 1; i < extraTimes; i++) {
        temp = engine.evaluate(fn.apply(temp));
        args[i] = temp;
      }
      while (engine.evalTrue(F.ast(args, test))) {
        temp = engine.evaluate(fn.apply(temp));

        IExpr[] argsTemp = new IExpr[extraTimes];
        System.arraycopy(args, 1, argsTemp, 0, extraTimes - 1);
        argsTemp[extraTimes - 1] = temp;
        args = argsTemp;
      }
      return temp;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>NestWhileList(f, expr, test)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies a function <code>f</code> repeatedly on an expression <code>expr</code>, until applying
   * <code>test</code> on the result no longer yields <code>True</code>. It returns a list of all
   * intermediate results.
   *
   * </blockquote>
   *
   * <pre>
   * <code>NestWhileList(f, expr, test, m)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * supplies the last <code>m</code> results to <code>test</code> (default value: <code>1</code> ).
   * It returns a list of all intermediate results.
   *
   * </blockquote>
   *
   * <pre>
   * <code>NestWhileList(f, expr, test, All)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * supplies all results gained so far to <code>test</code>. It returns a list of all intermediate
   * results.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   */
  private static class NestWhileList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return nestWhileList(ast, false, engine);
    }

    /**
     * <code>NestWhileList(f, expr, test, m, max, n)</code>, or with <code>lastOnly</code> the value
     * <code>NestWhile</code> gives: the last element of that list, without building it.
     */
    static @AllowNIL IExpr nestWhileList(final IAST ast, boolean lastOnly, EvalEngine engine) {
      IExpr f = ast.arg1();
      IExpr expr = ast.arg2();
      IExpr test = ast.arg3();
      int m = 1;
      if (ast.argSize() >= 4) {
        if (ast.arg4() == S.All) {
          m = -1;
        } else {
          int tmpInt = ast.arg4().toMachineInt();
          if (tmpInt < 0) {
            // Argument `2` in `1` is not of the form i, {i,j}, {i,Infinity}, or All, where i and j
            // are non-negative machine-sized integer
            return Errors.printMessage(ast.topHead(), "nwargs", F.List(ast, F.C4), engine);
          }
          m = tmpInt;
        }
      }
      int max = -1;
      if (ast.argSize() >= 5) {
        if (ast.arg5().isInfinity()) {
          max = -1;
        } else {
          int tmpInt = ast.arg5().toMachineInt();
          if (tmpInt < 0) {
            // Machine-sized integer expected at position `2` in `1`.
            return Errors.printPositionMessage(ast.topHead(), "intm", ast, 5, engine);
          }
          max = tmpInt;
        }
      }
      int n = 0;
      if (ast.argSize() == 6) {
        int tmpInt = ast.get(6).toMachineInt();
        if (F.isNotPresent(tmpInt)) {
          return F.NIL;
        }
        n = tmpInt;
      }
      return nestWhileList(ast, expr, engine.evaluate(test), x -> F.unaryAST1(f, x), m, max, n,
          lastOnly, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_6;
    }

    /**
     * 
     * @param ast the call, for the message on too few values
     * @param expr
     * @param test
     * @param function
     * @param m
     * @param n apply <code>function</code> n extra times. If n is negative drop last n values.
     * @param lastOnly return only the last element of the list, which keeps only the last values
     * @param engine
     * @return
     */
    private static @AllowNIL IExpr nestWhileList(final IAST ast, final IExpr expr,
        final IExpr test,
        final Function<IExpr, IExpr> function, int m, int max, int n, boolean lastOnly,
        EvalEngine engine) {
      IExpr temp = expr;
      IExpr[] args;
      int arrSize;
      if (max != -1 && m > max) {
        m = max + 1;
      }
      if (m <= 0) {
        arrSize = 1;
      } else {
        arrSize = m;
      }
      if (Config.MAX_AST_SIZE < arrSize) {
        // Maximum AST limit `1` exceeded.
        return Errors.printMessage(S.NestWhileList, "zzmaxast", F.List(m), engine);
      }

      args = new IExpr[arrSize];
      final Results resultList = new Results(lastOnly ? (n < 0 ? 1 - n : 1) : -1);
      args[0] = temp;

      int count = 1;
      for (int i = 1; i < m; i++) {
        if (count++ > max && max != -1) {
          break;
        }
        resultList.append(temp);
        temp = engine.evaluate(function.apply(temp));
        args[i] = temp;
      }


      while (engine.evalTrue(m == 1 ? F.unaryAST1(test, args[0]) : F.ast(args, test))) {
        if (count++ > max && max != -1) {
          break;
        }
        resultList.append(temp);
        temp = engine.evaluate(function.apply(temp));

        IExpr[] argsTemp;
        if (m == (-1)) {
          arrSize++;
        }
        if (Config.MAX_AST_SIZE < arrSize) {
          // Maximum AST limit `1` exceeded.
          return Errors.printMessage(S.NestWhileList, "zzmaxast", F.List(m), engine);
        }
        if (m == (-1)) {
          argsTemp = new IExpr[arrSize];
          System.arraycopy(args, 0, argsTemp, 0, arrSize - 1);
          argsTemp[arrSize - 1] = temp;
          args = argsTemp;
        } else {
          if (m > 0) {
            argsTemp = new IExpr[m];
            System.arraycopy(args, 1, argsTemp, 0, m - 1);
            argsTemp[m - 1] = temp;
            args = argsTemp;
          }
        }

      }
      resultList.append(temp);
      if (n > 0) {
        // append n values
        for (int i = 0; i < n; i++) {
          temp = engine.evaluate(function.apply(temp));
          resultList.append(temp);
        }
      }

      if (n < 0 && resultList.count <= -n) {
        // Insufficient results generated to return the `1` term in `2`.
        Errors.printMessage(ast.topHead(), "nres", F.List(F.ZZ(n), ast), engine);
        return lastOnly ? expr : F.CEmptyList;
      }
      return resultList.result(n);
    }

    /**
     * The values of a nest: all of them in a list, or only the last <code>window</code> of them.
     */
    private static final class Results {
      private final IASTAppendable list;
      private final java.util.ArrayDeque<IExpr> last;
      private final int window;
      private long count = 0;

      /** @param window the number of last values kept, or <code>-1</code> to keep all of them */
      Results(int window) {
        this.window = window;
        this.list = window < 0 ? F.ListAlloc(15) : null;
        this.last = window < 0 ? null : new java.util.ArrayDeque<IExpr>(window + 1);
      }

      void append(IExpr value) {
        count++;
        if (list != null) {
          list.append(value);
        } else {
          last.addLast(value);
          if (last.size() > window) {
            last.removeFirst();
          }
        }
      }

      /**
       * The list with the last <code>-n</code> values dropped for a negative <code>n</code>, or
       * its last element if only the last values were kept.
       */
      @AllowNIL
      IExpr result(int n) {
        if (list != null) {
          if (n < 0) {
            // drop last n values
            if (list.argSize() < -n) {
              return F.CEmptyList;
            }
            return list.copyUntil(list.size() + n);
          }
          return list;
        }
        if (n < 0) {
          // the last element of the list without the last -n values
          return last.peekFirst();
        }
        return last.peekLast();
      }
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Off( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * switch off the interactive trace.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>On()</code> enables the trace of the evaluation steps.
   *
   * <pre>
   * <code>&gt;&gt; On()
   *   On() --&gt; Null
   *
   * &gt;&gt; D(Sin(x)+Cos(x), x)
   *
   *   NotListQ(x) --&gt; True
   *
   *   D(x,x) --&gt; 1
   *
   *   D(x,x)*(-1)*Sin(x) --&gt; (-1)*1*Sin(x)
   *
   *   (-1)*1*Sin(x) --&gt; -Sin(x)
   *
   *   D(Cos(x),x) --&gt; -Sin(x)
   *
   *   NotListQ(x) --&gt; True
   *
   *   D(x,x) --&gt; 1
   *
   *   Cos(x)*D(x,x) --&gt; 1*Cos(x)
   *
   *   1*Cos(x) --&gt; Cos(x)
   *
   *   D(Sin(x),x) --&gt; Cos(x)
   *
   *   D(Cos(x)+Sin(x),x) --&gt; -Sin(x)+Cos(x)
   *
   * Cos(x)-Sin(x)
   * </code>
   * </pre>
   *
   * <p>
   * <code>Off()</code> disables the trace of the evaluation steps.
   *
   * <pre>
   * <code>&gt;&gt; Off()
   *
   * &gt;&gt; D(Sin(x)+Cos(x), x)
   * Cos(x)-Sin(x)
   *
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="On.md">On</a>
   */
  /**
   * <code>Off[Symbol::tag, …]</code> and <code>On[Symbol::tag, …]</code>: stop a message being
   * printed, or let it be printed again.
   *
   * <p>
   * A package switches off the messages it knows its own definitions will cause -
   * <code>Off[General::shdw]</code> before declaring symbols that shadow others - and reads oddly
   * if they appear anyway.
   *
   * @param disable <code>true</code> for <code>Off</code>
   * @return {@link S#Null} when every argument was a message name, {@link F#NIL} otherwise, so that
   *         the caller can go on to treat the arguments as symbols to trace
   */
  private static @AllowNIL IExpr switchMessages(final IAST ast, EvalEngine engine, boolean disable) {
    if (ast.isAST0()) {
      return F.NIL;
    }
    boolean allMessageNames = true;
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      IAST names = argument.isList() ? (IAST) argument : F.list(argument);
      for (int j = 1; j < names.size(); j++) {
        IExpr name = names.get(j);
        if (name.isAST(S.MessageName, 3) && name.first().isSymbol()) {
          engine.setMessageDisabled(name.first().toString(), name.second().toString(), disable);
        } else {
          allMessageNames = false;
        }
      }
    }
    return allMessageNames ? S.Null : F.NIL;
  }

  private static final class Off extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        engine.setOnOffMode(false, null, false);
        return S.Null;
      }
      if (EvaluationControlFunctions.switchAssertions(ast, false, engine)) {
        return S.Null;
      }

      return switchMessages(ast, engine, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>On( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * switch on the interactive trace. The output is printed in the defined <code>out</code> stream.
   *
   * </blockquote>
   *
   * <pre>
   * <code>On({head1, head2,... })
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * switch on the interactive trace only for the <code>head</code>s defined in the list. The output
   * is printed in the defined <code>out</code> stream.
   *
   * </blockquote>
   *
   * <pre>
   * <code>On({head1, head2,... }, Unique)
   * </code>
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * <code>On(All, Unique)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * switch on the interactive trace only for the defined <code>head</code> s. The output is printed
   * only once for a combination of <em>unevaluated</em> input expression and <em>evaluated</em>
   * output expression.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>On()</code> enables the trace of the evaluation steps.
   *
   * <pre>
   * <code>&gt;&gt; On()
   *   On() --&gt; Null
   *
   * &gt;&gt; D(Sin(x)+Cos(x), x)
   *
   *   NotListQ(x) --&gt; True
   *
   *   D(x,x) --&gt; 1
   *
   *   D(x,x)*(-1)*Sin(x) --&gt; (-1)*1*Sin(x)
   *
   *   (-1)*1*Sin(x) --&gt; -Sin(x)
   *
   *   D(Cos(x),x) --&gt; -Sin(x)
   *
   *   NotListQ(x) --&gt; True
   *
   *   D(x,x) --&gt; 1
   *
   *   Cos(x)*D(x,x) --&gt; 1*Cos(x)
   *
   *   1*Cos(x) --&gt; Cos(x)
   *
   *   D(Sin(x),x) --&gt; Cos(x)
   *
   *   D(Cos(x)+Sin(x),x) --&gt; -Sin(x)+Cos(x)
   *
   * Cos(x)-Sin(x)
   * </code>
   * </pre>
   *
   * <p>
   * <code>Off()</code> disables the trace of the evaluation steps.
   *
   * <pre>
   * <code>&gt;&gt; Off()
   *
   * &gt;&gt; D(Sin(x)+Cos(x), x)
   * Cos(x)-Sin(x)
   *
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Off.md">Off</a>
   */
  private static final class On extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        engine.setOnOffMode(true, null, false);
        return S.Null;
      }
      if (EvaluationControlFunctions.switchAssertions(ast, true, engine)) {
        return S.Null;
      }

      IExpr switched = switchMessages(ast, engine, false);
      if (switched.isPresent()) {
        return switched;
      }

      IExpr arg1 = ast.first();
      if (ast.isAST2() && ast.second() == S.Unique) {
        IdentityHashMap<ISymbol, ISymbol> map = null;
        enableOnOffTrace(arg1, map, engine);
        engine.setOnOffMode(true, map, true);
        return S.Null;
      }
      IdentityHashMap<ISymbol, ISymbol> map = null;
      ast.forEach(x -> enableOnOffTrace(x, map, engine));
      engine.setOnOffMode(true, map, false);
      return F.NIL;
    }

    private void enableOnOffTrace(IExpr arg1, IdentityHashMap<ISymbol, ISymbol> map,
        EvalEngine engine) {

      if (arg1 != S.All) {
        IAST list = F.list(arg1);
        if (arg1.isList()) {
          list = (IAST) arg1;
        }
        // map = new IdentityHashMap<ISymbol, ISymbol>();
        if (map != null) {
          for (int i = 1; i < list.size(); i++) {
            if (list.get(i).isSymbol()) {
              map.put((ISymbol) list.get(i), S.Null);
            } else {
              map.put(list.get(i).topHead(), S.Null);
            }
          }
        }
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class Pause extends AbstractFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr seconds1 = ast.arg1().isReal() ? ast.arg1() : engine.evalN(ast.arg1());
        if (seconds1.isReal()) {
          double seconds = seconds1.evalf();
          if (seconds >= 0.0) {
            // a pause is where a script language program yields, so it is where the handlers of a
            // socket and the tasks that are due get to run
            if (engine.getFileSandboxRoot() != null) {
              // a confined session has no tasks, and must not run those of the kernels it shares
              // the process with
              EventLoop.pause(seconds, engine);
            } else {
              EventLoop.INSTANCE.pauseAndPump(seconds, engine);
            }
            return S.Null;
          }
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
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
   * <code>Quiet(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> in &quot;quiet&quot; mode (i.e. no warning messages are shown
   * during evaluation).
   *
   * </blockquote>
   */
  private static class Quiet extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr arg1 = ast.arg1();
        IExpr evalQuiet = engine.evalQuietNIL(arg1);
        return evalQuiet.orElse(arg1);
      }
      if (ast.argSize() == 2 || ast.argSize() == 3) {
        // Quiet[expr, moff] and Quiet[expr, moff, mon]: only the messages named in moff are
        // suppressed. mon only matters inside a Quiet that suppresses everything, and this
        // evaluation already prints every message moff does not name.
        // held: an evaluated s::tag would be the text of the message
        IExpr off = ast.arg2();
        if (off.isSymbol() && off != S.All && off != S.None) {
          off = engine.evaluate(off);
        }
        if (off == S.All) {
          IExpr evalQuiet = engine.evalQuietNIL(ast.arg1());
          return evalQuiet.orElse(ast.arg1());
        }
        java.util.List<IAST> names = messageNames(off);
        if (names == null) {
          // `1` is not a list of message names.
          return engine.checkBuiltinArgsSize(ast, this);
        }
        // the named messages are not printed, but unlike Off(s::tag) a Check inside sees them
        java.util.Set<String> quietNames = new java.util.HashSet<>();
        for (IAST name : names) {
          quietNames.add(name.first().toString() + "::" + name.second().toString());
        }
        final Errors.CheckScope scope = Errors.enterQuiet(quietNames);
        try {
          return engine.evaluate(ast.arg1());
        } finally {
          Errors.exitCheck(scope);
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    /**
     * The message names in <code>spec</code>: <code>None</code>, <code>s::tag</code> or a list of
     * those, or <code>null</code> for anything else.
     */
    private static java.util.List<IAST> messageNames(IExpr spec) {
      java.util.List<IAST> names = new ArrayList<>();
      if (spec == S.None) {
        return names;
      }
      IAST list = spec.isList() ? (IAST) spec : F.list(spec);
      for (int i = 1; i < list.size(); i++) {
        IExpr name = list.get(i);
        if (!name.isAST(S.MessageName, 3) || !name.first().isSymbol()) {
          return null;
        }
        names.add((IAST) name);
      }
      return names;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * Reap(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the result of evaluating <code>expr</code>, together with all values sown during this
   * evaluation. Values sown with different tags are given in different lists.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Reap(Sow(3); Sow(1))
   * {1,{{3,1}}}
   * </pre>
   */
  private static final class Reap extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize >= 1 && argSize <= 3) {
        java.util.List<IExpr> oldList = engine.getReapList();
        try {
          java.util.List<IExpr> reapList = new ArrayList<IExpr>();
          engine.setReapList(reapList);
          IExpr expr = engine.evaluate(ast.arg1());
          if (ast.isAST1()) {
            if (reapList.isEmpty()) {
              return F.list(expr, F.CEmptyList);
            }
            IASTAppendable result = F.ListAlloc(reapList.size() / 2);
            for (int i = 1; i < reapList.size(); i += 2) {
              result.append(reapList.get(i));
            }
            return F.list(expr, result);
          }
          // AST2 / AST3: second arg is a tag pattern (or list of patterns)
          IExpr arg2 = ast.arg2();
          IExpr head = ast.isAST3() ? engine.evaluate(ast.arg3()) : null;
          if (arg2.isList()) {
            IAST patternList = (IAST) arg2;
            IASTAppendable outer = F.ListAlloc(patternList.argSize());
            for (int p = 1; p < patternList.size(); p++) {
              IPatternMatcher matcher = engine.evalPatternMatcher(patternList.get(p));
              outer.append(reapGroup(matcher, head, reapList));
            }
            return F.list(expr, outer);
          }
          IPatternMatcher matcher = engine.evalPatternMatcher(arg2);
          return F.list(expr, reapGroup(matcher, head, reapList));
        } finally {
          engine.setReapList(oldList);
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    /** Value-lists of all reaped tags matching {@code matcher}, in sow order. */
    private static IASTAppendable reapGroup(IPatternMatcher matcher, IExpr head,
        java.util.List<IExpr> reapList) {
      IASTAppendable group = F.ListAlloc(reapList.size() / 2);
      for (int i = 0; i < reapList.size(); i += 2) {
        IExpr tag = reapList.get(i);
        IExpr values = reapList.get(i + 1);
        if (matcher.test(tag)) {
          group.append(head == null ? values : F.binaryAST2(head, tag, values));
        }
      }
      return group;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  private static class RepeatedTiming extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        int n = 10;
        IExpr result = F.Null;
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
          final long begin = System.currentTimeMillis();
          result = engine.evaluate(ast.arg1());
          r[i] = (System.currentTimeMillis() - begin) / 1000.0;
        }
        DescriptiveStatistics descriptiveStatistics = new DescriptiveStatistics(r);
        return F.list(F.num(descriptiveStatistics.getMean()), result);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }
  /**
   *
   *
   * <pre>
   * Return(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * aborts a function call and returns <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; f(x_) := (If(x &lt; 0, Return(0)); x)
   * &gt;&gt; f(-1)
   * 0
   *
   * &gt;&gt; Do(If(i &gt; 3, Return()); Print(i), {i, 10})
   *  | 1
   *  | 2
   *  | 3
   * </pre>
   *
   * <p>
   * <code>Return</code> only exits from the innermost control flow construct.
   *
   * <pre>
   * &gt;&gt; g(x_) := (Do(If(x &lt; 0, Return(0)), {i, {2, 1, 0, -1}}); x)
   * &gt;&gt; g(-1)
   * -1
   *
   * &gt;&gt; h(x_) := (If(x &lt; 0, Return()); x)
   * &gt;&gt; h(1)
   * 1
   *
   * &gt;&gt; h(-1) // FullForm
   * "Null"
   *
   * &gt;&gt; f(x_) := Return(x)
   * &gt;&gt; g(y_) := Module({}, z = f(y); 2)
   * &gt;&gt; g(1)
   * 2
   * </pre>
   */
  private static final class Return extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      B1.returnEval(ast, engine);
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // Return[], Return[expr] and Return[expr, form]
      return ARGS_0_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * Sow(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sends the value <code>expr</code> to the innermost <code>Reap</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Reap(Sow(3); Sow(1))
   * {1,{{3,1}}}
   * </pre>
   */
  private static final class Sow extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      java.util.List<IExpr> reapList = engine.getReapList();
      if (reapList != null) {
        if (ast.isAST1()) {
          IExpr arg1 = engine.evaluate(ast.arg1());
          appendReapList(arg1, S.None, reapList);
          return arg1;
        } else if (ast.isAST2()) {
          IExpr arg1 = engine.evaluate(ast.arg1());
          IExpr tags = engine.evaluate(ast.arg2());
          if (tags.isList()) {
            ((IAST) tags).forEach(x -> appendReapList(arg1, x, reapList));
          } else {
            appendReapList(arg1, tags, reapList);
            return arg1;
          }
        }
      } else {
        if (ast.isAST(S.Sow, 2, 3)) {
          return engine.evaluate(ast.arg1());
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    private static void appendReapList(final IExpr expr, final IExpr tag,
        java.util.List<IExpr> reapList) {
      for (int i = 0; i < reapList.size(); i += 2) {
        IExpr currentTag = reapList.get(i);
        if (tag.equals(currentTag)) {
          IASTAppendable temp = (IASTAppendable) reapList.get(i + 1);
          temp.append(expr);
          return;
        }
      }
      IASTAppendable temp = F.ListAlloc(10);
      temp.append(expr);
      reapList.add(tag);
      reapList.add(temp);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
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
   * <code>Stack( )
   * </code>
   * </pre>
   *
   * <p>
   * return a list of the heads of the current stack wrapped by {@link F#HoldForm(IExpr)}
   *
   * <pre>
   * <code>Stack(_)
   * </code>
   * </pre>
   *
   * <p>
   * return a list of the expressions of the current stack wrapped by {@link F#HoldForm(IExpr)}.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>
   * </code>
   * </pre>
   */
  private static final class Stack extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Deque<IExpr> stack = engine.getStack();
      // Iterate a snapshot rather than the engine's own stack. Testing a pattern against an entry
      // evaluates, and evaluating pushes onto that very stack, so the walk below invalidated its
      // own iterator, and Stack({{{1,0},{2,3}},{{4,a},{1}}}) answered a
      // ConcurrentModificationException instead of the entries. toArray gives them oldest first,
      // the reverse of what descendingIterator walks.
      IExpr[] entries = stack.toArray(new IExpr[stack.size()]);
      java.util.Iterator<IExpr> iter = new java.util.Iterator<IExpr>() {
        private int index = entries.length;

        @Override
        public boolean hasNext() {
          return index > 0;
        }

        @Override
        public IExpr next() {
          return entries[--index];
        }
      };
      IASTAppendable result = F.ListAlloc(entries.length);
      if (ast.isAST1()) {
        IExpr pattern = ast.arg1();
        if (pattern.isBlank()) {
          while (iter.hasNext()) {
            IExpr expr = iter.next();
            if (expr != ast) {
              result.append(F.HoldForm(expr));
            }
          }
        } else {
          IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
          while (iter.hasNext()) {
            IExpr expr = iter.next();
            if (expr != ast && //
                matcher.test(expr, engine)) {
              result.append(F.HoldForm(expr));
            }
          }
        }
      } else {
        // AST0
        while (iter.hasNext()) {
          IExpr expr = iter.next();
          if (expr != ast) {
            result.append(F.HoldForm(expr.head()));
          }
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class StackBegin extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Deque<IExpr> stack = engine.getStack();
      try {
        engine.stackBegin();
        return engine.evaluate(ast.arg1());
      } finally {
        engine.setStack(stack);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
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
   * Switch(expr, pattern1, value1, pattern2, value2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * yields the first <code>value</code> for which <code>expr</code> matches the corresponding
   * pattern.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Switch(2, 1, x, 2, y, 3, z)
   * y
   *
   * &gt;&gt; Switch(5, 1, x, 2, y)
   * Switch(5, 1, x, 2, y)
   *
   * &gt;&gt; Switch(5, 1, x, 2, y, _, z)
   * z
   * </pre>
   *
   * <p>
   * Switch called with 2 arguments. Switch must be called with an odd number of arguments.
   *
   * <pre>
   * &gt;&gt; Switch(2, 1)
   * Switch(2, 1)
   * </pre>
   *
   * <p>
   * Switch called with 2 arguments. Switch must be called with an odd number of arguments.
   *
   * <pre>
   * &gt;&gt; a; Switch(b, b)
   * Switch(b, b)
   * </pre>
   *
   * <p>
   * Switch called with 2 arguments. Switch must be called with an odd number of arguments.
   *
   * <pre>
   * &gt;&gt; z = Switch(b, b);
   * &gt;&gt; z
   *
   * Switch(b, b)
   * </pre>
   */
  private static final class Switch extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if ((ast.size() & 0x0001) != 0x0000) {
        // `1` called with `2` arguments. `3`
        return Errors.printMessage(S.Switch, "argct", F.List(S.Switch, F.ZZ(ast.argSize()),
            F.stringx("Switch must be called with an odd number of arguments.")), engine);
      }
      if (ast.size() > 3) {
        final IExpr arg1 = engine.evaluate(ast.arg1());
        IPatternMatcher matcher;
        for (int i = 2; i < ast.size(); i += 2) {
          matcher = engine.evalPatternMatcher(ast.get(i));
          if (matcher.test(arg1, engine) && (i + 1 < ast.size())) {
            return engine.evaluate(ast.get(i + 1));
          }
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
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static class TimeConstrained extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize >= 2 && argSize <= 3) {
        IExpr arg2 = engine.evaluate(ast.arg2());
        if (arg2.isInfinity()) {
          // no time limit
          return engine.evaluate(ast.arg1());
        }
        double seconds = Double.NaN;
        if (arg2.isReal()) {
          try {
            seconds = arg2.evalf();
          } catch (ArithmeticException ae) {
            // not a machine number
          }
        }
        if (Double.isNaN(seconds)) {
          // `1` is not a valid time specification.
          return Errors.printMessage(ast.topHead(), "timspc", F.list(arg2), engine);
        }
        if (seconds <= 0.0) {
          // the time is up before the evaluation begins: expr is not evaluated
          return ast.argSize() >= 3 ? ast.arg3() : S.$Aborted;
        }
        // fractions of a second count: TimeConstrained(expr, 0.3) stops after 0.3 s. Capped far
        // below Long.MAX_VALUE, the engine still adds to it
        final long millis =
            Math.min(Math.max(1L, Math.round(seconds * 1000.0)), Long.MAX_VALUE / 4L);
        return TimeLimits.evaluateSpendable(ast.arg1(), millis,
            ast.argSize() >= 3 ? ast.arg3() : F.NIL, engine);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * <code>EvaluationData(expr)</code>: the result of evaluating <code>expr</code> together with
   * what the evaluation printed and the messages it generated, as an association with the keys
   * <code>"Result"</code>, <code>"Success"</code>, <code>"FailureType"</code>,
   * <code>"OutputLog"</code>, <code>"Messages"</code>, <code>"MessagesText"</code>,
   * <code>"Timing"</code> and <code>"AbsoluteTiming"</code>. The printed output and the messages
   * are collected instead of printed, so a kernel driven over a link only sends the answer.
   */
  private static final class EvaluationData extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final PrintStream outStream = engine.getOutPrintStream();
      final PrintStream errorStream = engine.getErrorPrintStream();
      final IExpr messageList = engine.getDollarValue(S.$MessageList);
      final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
      final ByteArrayOutputStream errorBytes = new ByteArrayOutputStream();
      engine.setOutPrintStream(new PrintStream(outBytes, true, StandardCharsets.UTF_8));
      engine.setErrorPrintStream(new PrintStream(errorBytes, true, StandardCharsets.UTF_8));
      engine.setDollarValue(S.$MessageList, F.CEmptyList);
      EvalEngine.incEpoch();
      // no java.lang.management on Android or with Config.DISABLE_JMX: Timing is then wall time
      final ThreadMXBean threads = Config.DISABLE_JMX ? null : ManagementFactory.getThreadMXBean();
      final boolean cpuTime = threads != null && threads.isCurrentThreadCpuTimeSupported();
      final long cpuStart = cpuTime ? threads.getCurrentThreadCpuTime() : 0L;
      final long start = System.nanoTime();
      IExpr result;
      IExpr failureType = S.None;
      IExpr messages;
      try {
        result = engine.evaluate(ast.arg1());
      } catch (AbortException ae) {
        result = S.$Aborted;
        failureType = F.stringx("Abort");
      } catch (LimitException le) {
        // a recursion or iteration limit ends the evaluation with a message, as at the top level;
        // the answer must still come back, a notebook waits for it
        Errors.printMessage(S.General, le, engine);
        result = S.$Aborted;
        failureType = F.stringx("Message");
      } catch (FailedException fe) {
        result = S.$Failed;
        failureType = F.stringx("Message");
      } catch (StackOverflowError soe) {
        // a recursion deeper than the stack of the thread, before the recursion limit is reached
        Errors.printMessage(S.$RecursionLimit, "reclim2",
            F.list(F.ZZ(engine.getRecursionLimit()), ast.arg1()), engine);
        result = S.$Aborted;
        failureType = F.stringx("Message");
      } finally {
        engine.setOutPrintStream(outStream);
        engine.setErrorPrintStream(errorStream);
        messages = engine.getDollarValue(S.$MessageList);
        engine.setDollarValue(S.$MessageList, messageList);
        EvalEngine.incEpoch();
      }
      final double absoluteTiming = (System.nanoTime() - start) / 1.0e9;
      final double timing =
          cpuTime ? (threads.getCurrentThreadCpuTime() - cpuStart) / 1.0e9 : absoluteTiming;
      if (!messages.isList()) {
        messages = F.CEmptyList;
      }
      if (failureType == S.None && messages.argSize() > 0) {
        failureType = F.stringx("Message");
      }
      final IASTAppendable rules = F.ListAlloc(8);
      rules.append(F.Rule(F.stringx("Result"), result));
      rules.append(F.Rule(F.stringx("Success"), F.booleSymbol(failureType == S.None)));
      rules.append(F.Rule(F.stringx("FailureType"), failureType));
      rules.append(F.Rule(F.stringx("OutputLog"), lines(outBytes)));
      rules.append(F.Rule(F.stringx("Messages"), messages));
      rules.append(F.Rule(F.stringx("MessagesText"), messagesText((IAST) messages, errorBytes)));
      rules.append(F.Rule(F.stringx("Timing"), F.num(timing)));
      rules.append(F.Rule(F.stringx("AbsoluteTiming"), F.num(absoluteTiming)));
      return F.assoc(rules);
    }

    /** The lines written to a captured stream, as strings. */
    private static IAST lines(ByteArrayOutputStream bytes) {
      final String text = bytes.toString(StandardCharsets.UTF_8);
      final IASTAppendable list = F.ListAlloc();
      for (String line : text.split("\\r?\\n")) {
        if (!line.isEmpty()) {
          list.append(F.stringx(line));
        }
      }
      return list;
    }

    /**
     * The printed messages, each as <code>"symbol::tag: text"</code>. A message is printed as
     * <code>"symbol: text"</code>; the tag comes from the message list, when the two agree.
     */
    private static IAST messagesText(IAST messages, ByteArrayOutputStream errorBytes) {
      final IAST printed = lines(errorBytes);
      if (printed.argSize() != messages.argSize()) {
        return printed;
      }
      final IASTAppendable list = F.ListAlloc(printed.argSize());
      for (int i = 1; i < printed.size(); i++) {
        String line = printed.get(i).toString();
        IExpr name = messages.get(i).isAST(S.HoldForm, 2) ? messages.get(i).first() : F.NIL;
        if (name.isAST(S.MessageName, 3)) {
          String symbol = name.first().toString();
          if (line.startsWith(symbol + ": ")) {
            line = symbol + "::" + name.second().toString() + line.substring(symbol.length());
          }
        }
        list.append(F.stringx(line));
      }
      return list;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class TimeRemaining extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        double timeRemaining = engine.getRemainingSeconds();
        if (timeRemaining < 0.0) {
          return F.CInfinity;
        }
        return F.num(timeRemaining);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /** When the process's session started, for a kernel which is the user's own. */
  private static final long PROCESS_START_NANOS = System.nanoTime();

  /**
   * Seconds since the session started. A sandboxed kernel counts from the creation of its own
   * engine: how long a server has been running is not the business of one of its sessions.
   */
  private static double sessionSeconds(EvalEngine engine) {
    long start =
        FileSandbox.isHostVisible(engine) ? PROCESS_START_NANOS : engine.getSessionStartNanos();
    return (System.nanoTime() - start) / 1.0e9;
  }

  /** <code>SessionTime()</code> - the wall-clock seconds since the session started. */
  private static final class SessionTime extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.num(sessionSeconds(engine));
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  /**
   * <code>TimeUsed()</code> - the CPU seconds the process has used. Where that can't be known - on
   * Android, with {@link Config#DISABLE_JMX}, or in a sandbox, where the process is shared by every
   * session of a server - the session's own wall-clock time, as <code>Timing</code> falls back on
   * <code>AbsoluteTiming</code>.
   */
  private static final class TimeUsed extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        if (FileSandbox.isHostVisible(engine) && !Config.DISABLE_JMX) {
          double seconds = processCpuSeconds();
          if (seconds >= 0.0) {
            return F.num(seconds);
          }
        }
        return F.num(sessionSeconds(engine));
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    /** The CPU seconds of the process, or <code>-1.0</code> if the platform can't tell. */
    private static double processCpuSeconds() {
      try {
        java.lang.management.OperatingSystemMXBean system =
            ManagementFactory.getOperatingSystemMXBean();
        if (system instanceof com.sun.management.OperatingSystemMXBean) {
          long nanos = ((com.sun.management.OperatingSystemMXBean) system).getProcessCpuTime();
          if (nanos >= 0L) {
            return nanos / 1.0e9;
          }
        }
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean.isCurrentThreadCpuTimeSupported()) {
          return bean.getCurrentThreadCpuTime() / 1.0e9;
        }
      } catch (LinkageError | RuntimeException ex) {
        // a platform without java.lang.management or com.sun.management
      }
      return -1.0;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  /** <code>$TimeUnit</code> - the smallest time interval in seconds recorded, WMA's value. */
  private static final class $TimeUnit extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.QQ(1, 100);
    }
  }

  /** Calculate the time needed for evaluating an expression */
  private static class Timing extends AbsoluteTiming implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        if (!Config.DISABLE_JMX) {
          ThreadMXBean bean = ManagementFactory.getThreadMXBean();
          if (bean.isCurrentThreadCpuTimeSupported()) {
            final long begin = bean.getCurrentThreadCpuTime();
            final IExpr result = engine.evaluate(ast.arg1());
            final long end = bean.getCurrentThreadCpuTime();
            double value = (end - begin) / 1000000000.0;
            return F.list(F.num(value), result);
          }
        }
        // fall back to AbsoluteTiming
        return super.evaluate(ast, engine);
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class Throw extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      B1.throwEval(ast, engine);
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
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
   * Trace(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the evaluation steps which are used to get the result.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Trace(D(Sin(x),x))
   * {{Cos(#1)&amp;[x],Cos(x)},D(x,x)*Cos(x),{D(x,x),1},1*Cos(x),Cos(x)}
   * </pre>
   */
  private static class Trace extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {
    /**
     * Trace the evaluation steps for a given expression. The resulting trace expression list is
     * wrapped by Hold (i.e. <code>Hold[{...}]</code>.
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // TraceDepth -> n options at the end
      final int argSize = EvaluationControlFunctions.traceArgSize(ast);
      if (argSize >= 1 && argSize <= 2) {
        try {
          final int maxDepth = EvaluationControlFunctions.traceDepth(ast, argSize, engine);
          if (maxDepth < 0) {
            return F.NIL;
          }
          final IExpr temp = ast.arg1();
          IPatternMatcher matcher = null;
          if (argSize == 2) {
            matcher = engine.evalPatternMatcher(ast.arg2());
          }

          return EvaluationControlFunctions.pruneTrace(engine.evalTrace(temp, matcher), maxDepth);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.Trace, rex, EvalEngine.get());
        }
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, F.list(F.Rule(S.TraceDepth, F.CInfinity)));
    }
  }

  /**
   *
   *
   * <pre>
   * <code>TraceForm(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluate <code>expr</code> and return the steps which lead to the result, as a hierarchy: a
   * step which was caused by another step is shown below it.
   *
   * </blockquote>
   *
   * <pre>
   * <code>TraceForm(expr, maxDepth)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * show the steps nested at most <code>maxDepth</code> deep, counting the steps a reader is shown.
   * The default is <code>5</code>; <code>Infinity</code> shows every level.
   *
   * </blockquote>
   *
   * <pre>
   * <code>TraceForm(expr, maxDepth, level)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * show steps down to the given level of detail: <code>"Rule"</code> (the default) for the rules
   * which were applied, <code>"Algebra"</code> to add the algebraic reshaping below them, and
   * <code>"Arithmetic"</code> to add the single arithmetic operations.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; TraceForm(D(Sin(x^2), x))
   * </code>
   * </pre>
   *
   * <p>
   * The result is the expression <code>TraceForm(HoldForm(result), {step, ...})</code>, which stays
   * as it is in the expression tree, so it can be printed by <code>TeXForm</code>,
   * <code>MathMLForm</code> or <code>OutputForm</code> and taken apart with <code>Part</code> or
   * <code>Cases</code>.
   *
   * @see S#Trace
   */
  private static class TraceForm extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    /**
     * How deep the steps are nested by default. An integration derivation runs to four levels, so
     * this leaves a little room over the deepest one measured.
     */
    private static final int DEFAULT_MAX_DEPTH = 5;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() != S.TraceForm) {
        return F.NIL;
      }
      if (isBuiltForm(ast)) {
        // already the result of a TraceForm evaluation: a display wrapper, like TableForm
        return F.NIL;
      }
      if (!ToggleFeature.SHOW_STEPS) {
        // Evaluation steps are disabled in this build of Symja.
        Errors.printMessage(S.TraceForm, "steps", F.CEmptyList, engine);
        return F.TraceForm(F.HoldForm(engine.evaluate(ast.arg1())), F.CEmptyList);
      }
      IExpr[] arguments = stepArguments(ast, engine);
      if (arguments == null) {
        return F.NIL;
      }
      try {
        StepsListener listener =
            new StepsListener(arguments[0].toIntDefault(), arguments[1].toIntDefault());
        IExpr result = engine.evalWithStepListener(ast.arg1(), listener);
        return F.TraceForm(F.HoldForm(result), listener.toExpr());
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.TraceForm, rex, EvalEngine.get());
      }
      return F.NIL;
    }

    /**
     * Is this the expression a <code>TraceForm</code> evaluation produced, rather than a call the
     * user wrote?
     */
    private static boolean isBuiltForm(IAST ast) {
      return ast.isAST2() && ast.arg2().isList();
    }

    /**
     * The <code>maxDepth</code> and <code>level</code> a <code>TraceForm</code> or
     * <code>TraceDialog</code> call asks for, shared by both.
     *
     * @return <code>null</code> if an argument is not a depth or a level, after saying so
     */
    static IExpr[] stepArguments(final IAST ast, EvalEngine engine) {
      int maxDepth = DEFAULT_MAX_DEPTH;
      if (ast.size() > 2) {
        maxDepth = maxDepth(engine.evaluate(ast.arg2()));
        if (maxDepth < 0) {
          Errors.printPositionMessage(ast.topHead(), "intnm", ast, 2, engine);
          return null;
        }
      }
      int stepLevel = StepLevel.RULE;
      if (ast.size() > 3) {
        stepLevel = StepLevel.parse(engine.evaluate(ast.arg3()));
        if (stepLevel < 0) {
          Errors.printPositionMessage(ast.topHead(), "intnm", ast, 3, engine);
          return null;
        }
      }
      return new IExpr[] {F.ZZ(maxDepth), F.ZZ(stepLevel)};
    }

    /**
     * @return <code>-1</code> if <code>expr</code> is no depth, {@link Integer#MAX_VALUE} for
     *         <code>Infinity</code>
     */
    private static int maxDepth(IExpr expr) {
      if (expr.isInfinity() || expr.isDirectedInfinity(F.C1)) {
        return Integer.MAX_VALUE;
      }
      if (expr.isInteger()) {
        int depth = expr.toIntDefault(-1);
        return depth >= 0 ? depth : -1;
      }
      return -1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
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
   * <code>TraceDialog(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluate <code>expr</code> one step at a time, stopping at each step so that it can be looked
   * at before the evaluation goes on.
   *
   * </blockquote>
   *
   * <p>
   * The stepping itself belongs to whatever is showing the evaluation: the notebook stops at each
   * step and waits for the reader. Evaluated anywhere else - a script, a test, a
   * <code>TraceDialog</code> inside another expression - there is nobody to stop for, so it runs
   * straight through and returns the same derivation as
   * {@link org.matheclipse.core.expression.S#TraceForm}.
   *
   * <pre>
   * <code>TraceDialog(expr, maxDepth, level)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * as for <code>TraceForm</code>: how deep the steps may nest, and how fine grained they are.
   *
   * </blockquote>
   *
   * @see S#TraceForm
   */
  private static class TraceDialog extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() != S.TraceDialog) {
        return F.NIL;
      }
      if (!ToggleFeature.SHOW_STEPS) {
        // Evaluation steps are switched off in this build.
        Errors.printMessage(S.TraceDialog, "steps", F.CEmptyList, engine);
        return F.TraceForm(F.HoldForm(engine.evaluate(ast.arg1())), F.CEmptyList);
      }
      IExpr[] arguments = TraceForm.stepArguments(ast, engine);
      if (arguments == null) {
        return F.NIL;
      }
      try {
        return DialogStepsListener.evaluate(engine, ast.arg1(), StepDialog.CONTINUE_THROUGH,
            arguments[0].toIntDefault(), arguments[1].toIntDefault());
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.TraceDialog, rex, EvalEngine.get());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static class Unevaluated extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        return ast.arg1();
      }
      return engine.checkBuiltinArgsSize(ast, this);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
    }
  }

  /**
   *
   *
   * <pre>
   * Which(cond1, expr1, cond2, expr2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * yields <code>expr1</code> if <code>cond1</code> evaluates to <code>True</code>, <code>expr2
   * </code> if <code>cond2</code> evaluates to <code>True</code>, etc.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; n=5;
   * &gt;&gt; Which(n == 3, x, n == 5, y)
   * y
   *
   * &gt;&gt; f(x_) := Which(x &lt; 0, -x, x == 0, 0, x &gt; 0, x)
   * &gt;&gt; f(-3)
   * 3
   * </pre>
   *
   * <p>
   * If no test yields <code>True</code>, <code>Which</code> returns <code>Null</code>:
   *
   * <pre>
   * &gt;&gt; Which(False, a)
   * </pre>
   *
   * <p>
   * If a test does not evaluate to <code>True</code> or <code>False</code>, evaluation stops and a
   * <code>Which</code> expression containing the remaining cases is returned:
   *
   * <pre>
   * &gt;&gt; Which(False, a, x, b, True, c)
   * Which(x,b,True,c)
   * </pre>
   *
   * <p>
   * <code>Which</code> must be called with an even number of arguments:
   *
   * <pre>
   * &gt;&gt; Which(a, b, c)
   * Which(a, b, c)
   * </pre>
   */
  private static final class Which extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (((ast.argSize()) & 0x0001) == 0x0001) {
        // `1`.
        return Errors.printMessage(S.Which, "error", F.List("Number of arguments must be even."),
            engine);
      }
      for (int i = 1; i < ast.size(); i += 2) {
        IExpr temp = engine.evaluate(ast.get(i));
        if (temp.isFalse()) {
          continue;
        }
        if (temp.isTrue()) {
          if ((i + 1 < ast.size())) {
            return engine.evaluate(ast.get(i + 1));
          }
          continue;
        }
        if (i == 1) {
          return F.NIL;
        }
        return F.ast(ast, ast.head(), true, i, ast.size());
      }
      return S.Null;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * The test of a loop. A <code>Break()</code> or <code>Continue()</code> evaluated by the test
   * is no <code>True</code>, so that the loop ends.
   */
  private static boolean loopTest(IExpr test, IExpr loop, EvalEngine engine) {
    try {
      return engine.evalTrue(test);
    } catch (final BreakException e) {
      if (!e.isFor(loop)) {
        throw e;
      }
      return false;
    } catch (final ContinueException e) {
      return false;
    }
  }

  /**
   * The loop of <code>While(test, body)</code> and <code>Until(test, body)</code>.
   *
   * @param testAfterBody <code>true</code> for <code>Until</code>: the body is evaluated first and
   *        the loop ends when the test gives <code>True</code>; else it runs while the test gives
   *        <code>True</code>
   */
  private static @AllowNIL IExpr conditionalLoop(final IAST ast, boolean testAfterBody,
      AbstractCoreFunctionEvaluator evaluator, EvalEngine engine) {
    if (ast.argSize() < 1 || ast.argSize() > 2) {
      // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
      // declared `expectedArgSize` has to be enforced here before the arguments are read
      return engine.checkBuiltinArgsSize(ast, evaluator);
    }
    final IExpr test = ast.arg1();
    final IExpr body = ast.isAST2() ? ast.arg2() : F.NIL;
    long iterationCounter = 0;
    while (true) {
      try {
        if (!testAfterBody && !loopTest(test, ast.head(), engine)) {
          return S.Null;
        }
        engine.evaluateNIL(body);
      } catch (final BreakException e) {
        if (!e.isFor(ast.head())) {
          throw e;
        }
        return e.getValue();
      } catch (final ContinueException e) {
        // Return is deliberately not caught here: it leaves the loop *and* the function the
        // loop is written in, which is what it is for - `f[] := (While[…, Return[x]]; $Failed)`
        // answers x. Catching it here made the loop answer x and the next statement run anyway.
      }
      if (testAfterBody && engine.evalTrue(test)) {
        return S.Null;
      }
      engine.checkTimeLimit();
      if (Config.MAX_LOOP_COUNT <= ++iterationCounter) {
        IterationLimitExceeded.throwIt(iterationCounter, ast);
      }
    }
  }

  /**
   *
   *
   * <pre>
   * While(test, body)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>body</code> as long as test evaluates to <code>True</code>.
   *
   * </blockquote>
   *
   * <pre>
   * While(test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * runs the loop without any body.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Compute the GCD of two numbers:
   *
   * <pre>
   * &gt;&gt; {a, b} = {27, 6};
   * &gt;&gt; While(b != 0, {a, b} = {b, Mod(a, b)});
   * &gt;&gt; a
   * 3
   *
   * &gt;&gt; i = 1; While(True, If(i^2 &gt; 100, Return(i + 1), i++))
   * 12
   * </pre>
   */
  private static final class While extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // While(test, body)
      return conditionalLoop(ast, false, this, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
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
   * Until(test, body)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>body</code> and then <code>test</code>, repeatedly, until <code>test</code>
   * gives <code>True</code>: <code>body</code> is evaluated at least once.
   *
   * </blockquote>
   *
   * <pre>
   * Until(test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>test</code> until it gives <code>True</code>.
   *
   * </blockquote>
   */
  private static final class Until extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Until(test, body)
      return conditionalLoop(ast, true, this, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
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
   * With({list_of_local_variables}, expr )
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>expr</code> for the <code>list_of_local_variables</code> by replacing the local
   * variables in <code>expr</code>.
   *
   * </blockquote>
   */
  private static final class With extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2) {
        // the fast path of EvalEngine#evalLoop() doesn't run checkBuiltinArguments(), so the
        // declared `expectedArgSize` has to be enforced here before the arguments are read
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final IAST moduleVariablesList = Validate.checkLocalVariableList(ast, 1, engine);
      if (moduleVariablesList.isPresent()) {
        IExpr lastArg;
        if (ast.argSize() > 2) {
          lastArg = ast.rest();
        } else {
          lastArg = ast.arg2();
        }
        IExpr temp = withSubstVariables(moduleVariablesList, lastArg, engine);
        if (temp.isPresent()) {
          return engine.evaluate(temp);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // in contrast to `Module` (which only allows 2 arguments), `With` allows multiple initializer
      // blocks
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * The symbol which stands for a local variable of <code>Module</code>. It lives in the context of
   * <code>original</code>, or in a context of this engine if that one is shared by all engines.
   */
  private static ISymbol moduleSymbol(ISymbol original, String suffix, EvalEngine engine) {
    org.matheclipse.core.expression.Context context = original.getContext();
    if (context == org.matheclipse.core.expression.Context.DUMMY || isSharedContext(context)) {
      context = engine.getContext();
      if (isSharedContext(context)) {
        context = engine.getContextPath().getGlobalContext();
      }
    }
    String name = original.getSymbolName() + suffix;
    while (context.get(name) != null) {
      name = original.getSymbolName() + EvalEngine.uniqueName("$");
    }
    ISymbol symbol = org.matheclipse.core.expression.Symbol.temporary(name, context);
    context.putTemporary(symbol);
    return symbol;
  }

  /** <code>System`</code> and <code>Rubi`</code> are one instance for all engines of a JVM. */
  private static boolean isSharedContext(org.matheclipse.core.expression.Context context) {
    return context.isSystem() || org.matheclipse.core.expression.Context.RUBI_STR
        .equals(context.getContextName());
  }

  /**
   * Remember which local variable names (appended with the module counter) we use in the given
   * <code>variablesMap</code>.
   *
   * @param variablesList initializer variables list from the <code>Module</code> function
   * @param variablesMap the resulting module variables map
   * @return
   */
  private static boolean rememberWithVariables(IAST variablesList,
      final java.util.Map<ISymbol, IExpr> variablesMap, EvalEngine engine) {
    final java.util.Set<ISymbol> localVarsMap = new java.util.HashSet<>();
    for (int i = 1; i < variablesList.size(); i++) {
      IExpr varExpr = variablesList.get(i);
      if (varExpr.isAST(S.Set, 3) || varExpr.isAST(S.SetDelayed, 3)) {
        if (getSingleWithVariable((IAST) varExpr, variablesList, localVarsMap, variablesMap,
            engine)) {
          continue;
        }
      } else {
        // Variable `1` in local variable specification `2` requires assigning a value
        Errors.printMessage(S.With, "lvws", F.list(varExpr, variablesList), engine);
      }
      return false;
    }
    return true;
  }

  private static boolean getSingleWithVariable(final IAST setFunction, IAST variablesList,
      final java.util.Set<ISymbol> localVarsMap, final java.util.Map<ISymbol, IExpr> variablesMap,
      EvalEngine engine) {
    ISymbol oldSymbol;
    if (!setFunction.arg1().isSymbol()) {
      // Local variable specification `1` contains `2`, which is an assignment to `3`; only
      // assignments to symbols are allowed.
      Errors.printMessage(S.With, "lvset", F.list(variablesList, setFunction, setFunction.arg1()),
          engine);
      return false;
    }
    oldSymbol = (ISymbol) setFunction.arg1();
    if (localVarsMap.contains(oldSymbol)) {
      // Duplicate local variable `1` found in local variable specification `2`.
      Errors.printMessage(S.With, "dup", F.list(oldSymbol, variablesList), engine);
      return false;
    }
    localVarsMap.add(oldSymbol);
    IExpr rightHandSide = setFunction.arg2();
    if (setFunction.isAST(S.Set)) {
      rightHandSide = engine.evaluate(rightHandSide);
    }
    final VariablesSet set = new VariablesSet(rightHandSide);
    set.initSymbols(variablesMap);
    variablesMap.put(oldSymbol, rightHandSide);
    return true;
  }

  /**
   * Remember which local variable names (appended with the module counter) we use in the given
   * <code>variablesMap</code>.
   *
   * @param variablesList initializer variables list from the <code>Module</code> function
   * @param varAppend the module counter string which aer appended to the variable names.
   * @param variablesMap the resulting module variables map
   * @param engine the evaluation engine
   */
  public static boolean rememberModuleVariables(IAST variablesList, final String varAppend,
      final java.util.Map<ISymbol, IExpr> variablesMap, final EvalEngine engine) {
    ISymbol oldSymbol;
    ISymbol newSymbol;
    final java.util.Set<ISymbol> localVarsMap = new java.util.HashSet<>();
    for (int i = 1; i < variablesList.size(); i++) {
      IExpr varExpr = variablesList.get(i);
      if (varExpr.isSymbol()) {
        oldSymbol = (ISymbol) varExpr;
        if (localVarsMap.contains(oldSymbol)) {
          // Duplicate local variable `1` found in local variable specification `2`.
          Errors.printMessage(S.Module, "dup", F.list(oldSymbol, variablesList), engine);
          return false;
        }
        localVarsMap.add(oldSymbol);
        newSymbol = moduleSymbol(oldSymbol, varAppend, engine);
        variablesMap.put(oldSymbol, newSymbol);
      } else {
        if (varExpr.isAST(S.Set, 3) || varExpr.isAST(S.SetDelayed, 3)) {
          final IAST setFun = (IAST) varExpr;
          if (!setFun.arg1().isSymbol()) {
            // Local variable specification `1` contains `2`, which is an assignment to `3`; only
            // assignments to symbols are allowed.
            Errors.printMessage(S.Module, "lvset",
                F.List(variablesList, variablesList.get(i), setFun.arg1()), engine);
            return false;
          }
          oldSymbol = (ISymbol) setFun.arg1();
          if (localVarsMap.contains(oldSymbol)) {
            // Duplicate local variable `1` found in local variable specification `2`.
            Errors.printMessage(S.Module, "dup", F.list(oldSymbol, variablesList), engine);
            return false;
          }
          localVarsMap.add(oldSymbol);
          newSymbol = moduleSymbol(oldSymbol, varAppend, engine);
          variablesMap.put(oldSymbol, newSymbol);
          if (setFun.isAST(S.SetDelayed)) {
            // {x := value}: the value is evaluated each time the variable is read
            newSymbol.assignValue(setFun.arg2(), true);
          } else {
            newSymbol.assignValue(engine.evaluate(setFun.arg2()));
          }
        } else {
          // Local variable specification `1` contains `2` which is not a symbol or an assignment to
          // a symbol.
          Errors.printMessage(S.Module, "lvsym", F.List(variablesList, varExpr), engine);
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Evaluate <code>Module({list_of_local_variables}, expr)</code> (or a <code>DynamicModule</code>
   * with the same first two arguments) by renaming the local variables.
   *
   * @param ast the module expression
   * @param engine the evaluation engine
   * @return the evaluated body or {@link F#NIL} if the variable list is invalid
   */
  private static @AllowNIL IExpr evaluateModule(final IAST ast, EvalEngine engine) {
    final IAST moduleVariablesList = Validate.checkLocalVariableList(ast, 1, engine);
    if (moduleVariablesList.isPresent()) {
      IExpr temp = moduleSubstVariables(moduleVariablesList, ast.arg2(), engine);
      if (temp.isPresent()) {
        return engine.evaluate(temp);
      }
    }
    return F.NIL;
  }

  /**
   * Substitute the variable names from the list with temporary dummy variable names in the
   * &quot;module-block&quot;..
   *
   * @param intializerList list of variables which should be substituted by appending <code>
   *     $<number></code> to the variable names
   * @param moduleBlock the module block where the variables should be replaced with temporary
   *        variables
   * @param engine
   * @return
   */
  private static @AllowNIL IExpr moduleSubstVariables(IAST intializerList, IExpr moduleBlock,
      final EvalEngine engine) {
    // final long moduleCounter = engine.incModuleCounter();
    final String varAppend = EvalEngine.uniqueName("$");
    final java.util.IdentityHashMap<ISymbol, IExpr> moduleVariables =
        new IdentityHashMap<ISymbol, IExpr>();
    if (rememberModuleVariables(intializerList, varAppend, moduleVariables, engine)) {
      IExpr result =
          moduleBlock.accept(ModuleReplaceAll.scopingConstruct(moduleVariables, engine, varAppend));
      return result.orElse(moduleBlock);
    }
    return F.NIL;
  }

  /**
   * Nest <code>this</code> expression with <code>head</code> applied <code>n</code> times to <code>
   * this</code>.
   *
   * <pre>
   * this.nest(h, 4)
   * </pre>
   *
   * gives
   *
   * <pre>
   * h(h(h(h(this))))
   * </pre>
   *
   * @param head the head which should be applied to this n times
   * @param n a value > 0, otherwise <code>this</code> will be returned as default value
   * @return
   */
  public static IExpr nest(final IExpr expr, final IExpr head, final int n, EvalEngine engine) {
    IExpr temp = expr;
    final Function<IExpr, IExpr> function = x -> F.unaryAST1(head, x);
    for (int i = 0; i < n; i++) {
      temp = engine.evaluate(function.apply(temp));
    }
    return temp;
  }

  /**
   * Substitute the variable names from the list with temporary dummy variable names in the
   * &quot;with-block&quot;..
   *
   * @param intializerList list of variables which should be substituted by appending <code>
   *     $<number></code> to the variable names
   * @param withBlock the with block where the variables should be replaced with temporary variables
   * @param engine
   * @return
   */
  private static @AllowNIL IExpr withSubstVariables(IAST intializerList, IExpr withBlock,
      final EvalEngine engine) {
    // final long moduleCounter = engine.incModuleCounter();
    // final String varAppend = "$" + moduleCounter;
    final java.util.IdentityHashMap<ISymbol, IExpr> moduleVariables =
        new IdentityHashMap<ISymbol, IExpr>();
    if (rememberWithVariables(intializerList, moduleVariables, engine)) {
      IExpr result = withBlock.accept(
          ModuleReplaceAll.scopingConstruct(moduleVariables, engine, EvalEngine.uniqueName("$")));
      return result.orElse(withBlock);
    }
    return F.NIL;
  }


  public static void initialize() {
    Initializer.init();
  }

  private Programming() {}
}
