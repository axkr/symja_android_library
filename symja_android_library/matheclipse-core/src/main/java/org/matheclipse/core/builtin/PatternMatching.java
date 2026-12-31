package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ConditionException;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.eval.exception.RuleCreationError;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.eval.interfaces.ISetValueEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.BuiltinUsage;
import org.matheclipse.core.expression.ConditionalOwnValues;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.PatternNested;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ITrainedFunction;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.EvalFlags.Group;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IDataExpr;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcherEquals;
import org.matheclipse.core.patternmatching.RulesData;

public final class PatternMatching {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Default.setEvaluator(new Default());
      S.Evaluate.setEvaluator(new Evaluate());
      S.FilterRules.setEvaluator(new FilterRules());
      S.Hold.setEvaluator(new Hold());
      S.HoldComplete.setEvaluator(new HoldComplete());
      S.HoldPattern.setEvaluator(new HoldPattern());
      S.Identity.setEvaluator(new Identity());
      S.Information.setEvaluator(new Information());
      S.Literal.setEvaluator(new Literal());
      S.MessageName.setEvaluator(new MessageName());
      S.Nothing.setEvaluator(new Nothing());
      S.Optional.setEvaluator(Optional.CONST);
      S.Options.setEvaluator(new Options());
      S.SetOptions.setEvaluator(new SetOptions());
      S.OptionValue.setEvaluator(new OptionValue());
      S.ReleaseHold.setEvaluator(new ReleaseHold());
      S.Rule.setEvaluator(new Rule());
      S.RuleDelayed.setEvaluator(new RuleDelayed());
      S.Sequence.setEvaluator(new Sequence());
      // if (!Config.FUZZY_PARSER) {
      S.Set.setEvaluator(new Set());
      S.SetDelayed.setEvaluator(new SetDelayed());
      // }
      S.SetSystemOptions.setEvaluator(new SetSystemOptions());
      S.Splice.setEvaluator(new Splice());
      S.SystemOptions.setEvaluator(new SystemOptions());
      S.Unique.setEvaluator(new Unique());
      if (!Config.FUZZY_PARSER) {
        S.Blank.setEvaluator(Blank.CONST);
        S.BlankSequence.setEvaluator(BlankSequence.CONST);
        S.BlankNullSequence.setEvaluator(BlankNullSequence.CONST);
        S.DefaultValues.setEvaluator(new DefaultValues());
        S.DownValues.setEvaluator(new DownValues());
        S.Pattern.setEvaluator(Pattern.CONST);
        S.PatternTest.setEvaluator(new PatternTest());
        S.Verbatim.setEvaluator(new Verbatim());
        S.Clear.setEvaluator(new Clear());
        S.ClearAll.setEvaluator(new ClearAll());
        S.Remove.setEvaluator(new Remove());
        S.Context.setEvaluator(new Context());
        S.Contexts.setEvaluator(new Contexts());
        S.Definition.setEvaluator(new Definition());
        S.FullDefinition.setEvaluator(new FullDefinition());
        S.OptionsPattern.setEvaluator(OptionsPattern.CONST);
        S.OwnValues.setEvaluator(new OwnValues());
        S.Repeated.setEvaluator(Repeated.CONST);
        S.RepeatedNull.setEvaluator(RepeatedNull.CONST);
        S.TagSet.setEvaluator(new TagSet());
        S.TagSetDelayed.setEvaluator(new TagSetDelayed());
        S.TagUnset.setEvaluator(new TagUnset());
        S.Unset.setEvaluator(new Unset());
        S.UpSet.setEvaluator(new UpSet());
        S.UpSetDelayed.setEvaluator(new UpSetDelayed());
        S.UpValues.setEvaluator(new UpValues());
      }
    }
  }

  public static final class Blank extends AbstractCoreFunctionEvaluator {
    public static final Blank CONST = new Blank();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Blank) {
        if (ast.isAST0()) {
          return F.$b();
        }
        if (ast.isAST1()) {
          return F.$b(ast.arg1());
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // no hold attribute: the parser turns the call into a pattern object, whose head test is
      // evaluated like an argument
    }
  }

  public static final class BlankSequence extends AbstractCoreFunctionEvaluator {
    public static final BlankSequence CONST = new BlankSequence();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.BlankSequence) {
        if (ast.isAST0()) {
          return F.$ps((ISymbol) null);
        }
        if (ast.isAST1()) {
          // BlankSequence(h): the head the arguments must have, not a name
          return F.$ps(null, ast.arg1(), false, false);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // no hold attribute: the parser turns the call into a pattern object, whose head test is
      // evaluated like an argument
    }
  }

  public static final class BlankNullSequence extends AbstractCoreFunctionEvaluator {
    public static final BlankNullSequence CONST = new BlankNullSequence();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.BlankNullSequence) {
        if (ast.isAST0()) {
          return F.$ps((ISymbol) null, true);
        }
        if (ast.isAST1()) {
          // BlankNullSequence(h): the head the arguments must have, not a name
          return F.$ps(null, ast.arg1(), false, true);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // no hold attribute: the parser turns the call into a pattern object, whose head test is
      // evaluated like an argument
    }
  }

  /**
   * The symbols and string patterns of <code>Clear(...)</code> or <code>ClearAll(...)</code>: all of
   * them are validated first, and <code>action</code> runs only if none is protected.
   *
   * @return <code>Null</code>, or {@link F#NIL} for an argument that is no symbol or string
   */
  private static @AllowNIL IExpr clearSymbols(final IAST ast, EvalEngine engine,
      java.util.function.Consumer<ISymbol> action) {
    java.util.List<ISymbol> toClear = new java.util.ArrayList<>();

    // Pass 1: Validate and collect all symbols
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg instanceof IStringX) {
        List<ISymbol> matchedSymbols = getMatchedSymbols(arg.toString(), engine);
        for (int j = 0; j < matchedSymbols.size(); j++) {
          ISymbol sym = matchedSymbols.get(j);
          if (sym.hasProtectedValue()) {
            // Symbol `1` is Protected. Interrupt and return.
            Errors.printMessage(ast.topHead(), "wrsym", F.list(sym), engine);
            return S.Null;
          }
        }
        toClear.addAll(matchedSymbols);
      } else {
        IExpr x = Validate.checkIdentifierHoldPattern(arg, ast, engine);
        if (x.isNIL()) {
          return F.NIL;
        }
        if (((ISymbol) x).hasProtectedValue()) {
          // Symbol `1` is Protected. Interrupt and return.
          Errors.printMessage(ast.topHead(), "wrsym", F.list(x), engine);
          return S.Null;
        }
        toClear.add((ISymbol) x);
      }
    }

    // Pass 2: Execute the action
    for (ISymbol x : toClear) {
      if (!x.hasProtectedValue()) {
        action.accept(x);
      }
    }
    return S.Null;
  }

  /**
   *
   *
   * <pre>
   * Clear(symbol1, symbol2,...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * clears all values of the given symbols.
   *
   * </blockquote>
   *
   * <p>
   * <code>Clear</code> does not remove attributes, options, and default values associated with the
   * symbols. Use <code>ClearAll</code> to do so.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a=2
   * 2
   *
   * &gt;&gt; Definition(a)
   * {a=2}
   *
   * &gt;&gt; Clear(a)
   * &gt;&gt; a
   * a
   * </pre>
   */
  private static final class Clear extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return clearSymbols(ast, engine, x -> {
        if (x == S.$MaxExtraPrecision) {
          // Special symbol `1` cannot be cleared.
          Errors.printMessage(S.Clear, "spsym", F.list(x), engine);
          return;
        }
        if (Config.SHARED_JVM && x.isDollarSymbol() && x.isBuiltInSymbol()) {
          // the value of this engine; the rules belong to all engines
          x.clearValue(null);
          return;
        }
        x.clear(engine);
        if (x == S.Derivative) {
          org.matheclipse.core.reflection.system.Derivative.restoreBuiltinRules();
        }
      });
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * The form of an assignment with one value at <code>position</code>. Without a value, or with
   * several ones, the value is the sequence of them: this is what <code>x = o</code> comes to for a
   * pattern variable <code>o___</code> which matched no element or several ones, because the
   * sequence is spliced into the assignment when <code>o</code> is substituted.
   */
  private static IAST withOneValue(IAST assignment, int position) {
    if (assignment.size() == position + 1) {
      return assignment;
    }
    IASTAppendable values = F.ast(S.Sequence, assignment.size());
    values.appendAll(assignment, position, assignment.size());
    IASTAppendable result = assignment.copyUntil(position);
    result.append(values);
    return result;
  }

  /**
   * <code>obj[Sequence["k"]] = v</code> assigns <code>obj["k"]</code>. A pattern variable bound to
   * a sequence - the WLJS up-value
   * <code>nb /: Set[nb[keys__], value_] := object[keys] = value</code> - leaves a
   * <code>Sequence</code> in the held left side; Mathematica splices it when it evaluates the
   * arguments of the left side, and the up-values of <code>object</code> then take the assignment.
   * With the wrapper kept no up-value matched, and a stray sub-value was stored instead.
   */
  private static @AllowNIL IExpr spliceSequences(IBuiltInSymbol assignment, IExpr leftHandSide,
      IExpr rightHandSide, EvalEngine engine) {
    if (leftHandSide.isAST() && !leftHandSide.isAST(S.HoldPattern)) {
      IExpr flat = F.flattenSequence((IAST) leftHandSide);
      if (flat.isPresent() && !flat.equals(leftHandSide)) {
        return engine.evaluate(F.binaryAST2(assignment, flat, rightHandSide));
      }
    }
    return F.NIL;
  }

  /**
   * <code>obj["k"] = v</code> where <code>obj</code> evaluates to a compound head such as
   * <code>Wrap[s]</code>: the assignment is to <code>Wrap[s]["k"]</code>, and it goes through the
   * evaluator again so the up-values of <code>Wrap</code> decide what it does, as in Mathematica.
   *
   * <p>
   * Building the rule from the unevaluated <code>obj["k"]</code> instead stored a sub-value of
   * <code>Wrap</code> that the object never saw. The WLJS object system assigns every property this
   * way (<code>notebook["Cells"] = ...</code>), so the notebook server kept two diverging copies of
   * its cell list: outputs landed above their inputs and the wrong cells were evaluated.
   *
   * @return the result of the assignment, or {@link F#NIL} when the head needs no second look
   */
  private static @AllowNIL IExpr assignToEvaluatedHead(IBuiltInSymbol assignment, IExpr leftHandSide,
      IExpr rawHead, IExpr evaluatedHead, IExpr rightHandSide, EvalEngine engine) {
    if (leftHandSide.isAST(S.Condition, 3) && leftHandSide.first().isAST()) {
      // g(x_) /; test := v with g = f defines the conditional rule of f
      IAST pattern = (IAST) leftHandSide.first();
      IExpr head = engine.evaluate(pattern.head());
      if (!head.equals(pattern.head())
          && (head.isSymbol() || (head.isAST() && !head.isAssociation()))) {
        IAST rewritten = ((IAST) leftHandSide).setAtCopy(1, pattern.setAtCopy(0, head));
        return engine.evaluate(F.binaryAST2(assignment, rewritten, rightHandSide));
      }
    }
    if (leftHandSide.isAST() && evaluatedHead.isAST() && !evaluatedHead.isAssociation()
        && !evaluatedHead.equals(rawHead)) {
      IAST rewritten = ((IAST) leftHandSide).setAtCopy(0, evaluatedHead);
      return engine.evaluate(F.binaryAST2(assignment, rewritten, rightHandSide));
    }
    return F.NIL;
  }

  /**
   * <code>Remove(symbol1, symbol2, ...)</code> - clear everything the symbols carry and take them
   * out of their contexts, so that a later reference to the name creates a new symbol.
   *
   * <p>
   * The WLJS notebook deletes its objects with <code>Remove</code>; without an evaluator the call
   * did nothing, and a deleted cell or transaction kept answering every property it had.
   */
  private static final class Remove extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      java.util.List<ISymbol> toRemove = new java.util.ArrayList<>();
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg instanceof IStringX) {
          toRemove.addAll(getMatchedSymbols(arg.toString(), engine));
        } else {
          IExpr x = Validate.checkIdentifierHoldPattern(arg, ast, engine);
          if (x.isNIL()) {
            return F.NIL;
          }
          toRemove.add((ISymbol) x);
        }
      }
      for (ISymbol x : toRemove) {
        if (x.isBuiltInSymbol() || x.hasProtectedAttribute()) {
          // Symbol `1` is Protected.
          Errors.printMessage(ast.topHead(), "wrsym", F.list(x), engine);
          continue;
        }
        x.clearAll(engine);
        org.matheclipse.core.expression.Context context = x.getContext();
        if (context != null) {
          context.remove(x);
        }
      }
      return S.Null;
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
   * ClearAll(symbol1, symbol2,...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * clears all values and attributes associated with the given symbols.
   *
   * </blockquote>
   */
  private static final class ClearAll extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return clearSymbols(ast, engine, x -> x.clearAll(engine));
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
   * <code>Context(symbol)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the context of the given symbol.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Context()
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the current context.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; $ContextPath
   * {System`,Global`}
   *
   * &gt;&gt; Context(a)
   * Global`
   *
   * &gt;&gt; Context(Sin)
   * System`
   * </code>
   * </pre>
   */
  private static final class Context extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr x = Validate.checkIdentifierHoldPattern(ast.arg1(), ast, engine);
        if (x.isNIL()) {
          return F.NIL;
        }
        // the complete name, as Context[] answers for the current one: a context begun inside a
        // package stores only its own segment ("`Private`"), and a caller that builds a symbol name
        // out of this - as Unique[Context[f] <> "x"] does - would then miss the package
        return F.stringx(((ISymbol) x).getContext().completeContextName());
      }
      if (ast.isAST0()) {
        return F.stringx(EvalEngine.get().getContext().completeContextName());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  private static final class Contexts extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      ContextPath contextPath = engine.getContextPath();
      if (ast.isAST0()) {
        return contextPath.getContexts();
      }
      if (!ast.arg1().isString()) {
        // a number or a symbol matches no context name
        return ast.arg1().isAtom() ? F.CEmptyList : F.NIL;
      }
      if (ast.isAST2() && !ast.arg2().isRuleAST()) {
        return F.NIL;
      }
      String pattern = ast.arg1().toString();
      boolean resolveAliases = true;
      if (ast.isAST2()) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine, true);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        resolveAliases = !options.getOption(S.ResolveContextAliases).isFalse();
      }
      if (resolveAliases) {
        pattern = contextPath.expandAlias(pattern);
      }
      java.util.regex.Pattern regex = IStringX.toRegexPattern(F.$str(pattern), true, false, ast,
          new java.util.IdentityHashMap<ISymbol, String>(), engine);
      if (regex == null) {
        return F.NIL;
      }
      java.util.TreeSet<String> names =
          new java.util.TreeSet<String>(contextPath.getContextMap().keySet());
      contextPath.getContexts().forEach(x -> names.add(x.toString()));
      IASTAppendable result = F.ListAlloc(names.size());
      for (String name : names) {
        if (regex.matcher(name).matches()) {
          result.append(F.$str(name));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.ResolveContextAliases, S.True)));
    }
  }

  /**
   * Get the default value for a symbol (i.e. <code>1</code> is the default value for <code>Times
   * </code>, <code>0</code> is the default value for <code>Plus</code>).
   */
  /**
   *
   *
   * <pre>
   * <code>Default(symbol)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>Default</code> returns the default value associated with the <code>symbol</code> for a
   * pattern default <code>_.</code> expression.
   *
   * </blockquote>
   *
   * <pre>
   * <code class="language-ition)"></code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>Default</code> returns the default value associated with the <code>symbol</code> for a
   * pattern default <code>_.</code> expression at position <code>pos</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Default(test) = 1
   * 1
   *
   * &gt;&gt; test(x_., y_.) = {x, y}
   * {x,y}
   *
   * &gt;&gt; test(a)
   * {a,1}
   *
   * &gt;&gt; test( )
   * {1,1}
   * </code>
   * </pre>
   */
  private static final class Default extends AbstractFunctionEvaluator implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        ISymbol symbol = (ISymbol) arg1;
        if (ast.size() > 2) {
          int pos = ast.arg2().toMachineInt();
          if (pos > 0) {
            return symbol.getDefaultValue(pos);
          }
        } else {
          return symbol.getDefaultValue();
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (leftHandSide.isAST(S.Default) && leftHandSide.size() > 1) {
        if (!leftHandSide.first().isSymbol()) {
          Errors.printMessage(builtinSymbol, "setps", F.list(leftHandSide.first()), engine);
          return rightHandSide;
        }
        ISymbol symbol = (ISymbol) leftHandSide.first();
        if (symbol.hasProtectedAttribute()) {
          return protectedTag(symbol, leftHandSide, rightHandSide, builtinSymbol, engine);
        }
        if (leftHandSide.size() == 2 && leftHandSide.first().isSymbol()) {
          symbol.setDefaultValue(rightHandSide);
          return rightHandSide;
        } else if (leftHandSide.size() == 3 && leftHandSide.first().isSymbol()) {
          int pos = leftHandSide.second().toMachineInt();
          if (pos > 0) {
            symbol.setDefaultValue(pos, rightHandSide);
            return rightHandSide;
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <pre>
   * <code>Definition(symbol)
   * </code>
   * </pre>
   * 
   * <p>
   * prints values and rules associated with <code>symbol</code>.
   * </p>
   * 
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Definition(ArcSinh)
   * Attributes(ArcSinh)={Listable,NumericFunction,Protected}
   * 
   * ArcSinh(I/Sqrt(2))=I*1/4*Pi
   * 
   * ArcSinh(Undefined)=Undefined
   * 
   * ArcSinh(Infinity)=Infinity
   * 
   * ArcSinh(I*Infinity)=Infinity
   * 
   * ArcSinh(I)=I*1/2*Pi
   * 
   * ArcSinh(0)=0
   * 
   * ArcSinh(I*1/2)=I*1/6*Pi
   * 
   * ArcSinh(I*1/2*Sqrt(3))=I*1/3*Pi
   * 
   * ArcSinh(ComplexInfinity)=ComplexInfinity
   * </code>
   * </pre>
   * 
   * <pre>
   * <code>&gt;&gt; a=2
   * 2
   * 
   * &gt;&gt; Definition(a)
   * {a=2}
   * </code>
   * </pre>
   */
  private static final class Definition extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        ISymbol symbol = (ISymbol) arg1;
        try {
          String definitionString = symbol.definitionToString();
          return F.stringx(definitionString);
        } catch (IOException ioe) {
          return Errors.printMessage(S.Definition, ioe, engine);
        }
      }
      return S.Null;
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

  private static final class DefaultValues extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      ISymbol symbol = null;
      if (arg1.isString()) {
        symbol = F.symbol(arg1.toString());
      } else {
        arg1 = Validate.checkSymbolType(ast, 1, engine);
        if (arg1.isPresent()) {
          symbol = (ISymbol) arg1;
        }
      }
      if (symbol != null) {
        RulesData rulesData = symbol.getRulesData();
        if (rulesData == null) {
          return F.CEmptyList;
        }
        return rulesData.defaultValues(symbol);
      }

      return F.NIL;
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


  /**
   *
   *
   * <pre>
   * <code>DownValues(symbol)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints the down-value rules associated with <code>symbol</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; f(1)=3
   * 3
   *
   * &gt;&gt; f(x_):=x^3
   *
   * &gt;&gt; DownValues(f)
   * {HoldPattern(f(1)):&gt;3,HoldPattern(f(x_)):&gt;x^3}
   * </code>
   * </pre>
   */
  private static final class DownValues extends AbstractCoreFunctionEvaluator
      implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (builtinSymbol == S.Set && leftHandSide.isAST1() && leftHandSide.first().isSymbol()
          && !((ISymbol) leftHandSide.first()).hasProtectedAttribute()) {
        IExpr rules = engine.evaluate(rightHandSide);
        if (rules.isListOfRules(false)) {
          // the list replaces all the down-values; its order is the order of the rules
          RulesData rulesData = ((ISymbol) leftHandSide.first()).getRulesData();
          if (rulesData != null) {
            rulesData.clearDownRules();
            EvalEngine.incEpoch();
          }
        }
        return DefinitionFunctions.assignValues(leftHandSide, rules, S.SetDelayed, engine, false)
            .isPresent() ? rules : F.NIL;
      }
      return DefinitionFunctions.assignValues(leftHandSide, rightHandSide, builtinSymbol, engine,
          false);
    }


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        // the only option is Sort -> True or False; the rules are listed in the order in which
        // they are tried
        IExpr sort = ast.arg2().isRuleAST() && ast.arg2().first() == S.Sort
            ? engine.evaluate(ast.arg2().second())
            : F.NIL;
        if (!sort.isTrue() && !sort.isFalse()) {
          if (sort.isPresent()) {
            // Value of option `1` -> `2` should be True or False.
            return Errors.printOptionValue(S.DownValues, "opttf", S.Sort, sort, engine);
          }
          return F.NIL;
        }
      }
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        ISymbol symbol = (ISymbol) arg1;
        RulesData rulesData = symbol.getRulesData();
        if (rulesData == null) {
          return F.CEmptyList;
        }
        return rulesData.downValues();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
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
   * <code>Evaluate(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the <code>Evaluate</code> function will be executed even if the function attributes <code>
   * HoldFirst, HoldRest, HoldAll</code> are set for the function head.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * This also releases the local variable specification of a scoping construct, so that the list of
   * local variables can be computed:
   *
   * <pre>
   * <code>&gt;&gt; vars = {a, b}; Module(Evaluate(vars), a = 1; b = 2; a + b)
   * 3
   * </code>
   * </pre>
   *
   * <p>
   * An <code>Evaluate</code> nested inside the list is not released - only a whole argument of the
   * held function is:
   *
   * <pre>
   * <code>&gt;&gt; Module({Evaluate(a)}, a)
   * Module({Evaluate(a)},a)
   * </code>
   * </pre>
   */
  private static final class Evaluate extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() == 2) {
        return ast.arg1().eval(engine);
      }
      IASTMutable sequence = ast.copy();
      sequence.set(0, S.Sequence);
      return engine.evaluate(sequence);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>FilterRules(list-of-option-rules, list-of-rules)
   * </code>
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * <code>FilterRules(list-of-option-rules, list-of-symbols)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * filter the <code>list-of-option-rules</code> by <code>list-of-rules</code>or <code>
   * list-of-symbols</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Options(f) = {a -&gt; 1, b -&gt; 2}
   * {a-&gt;1,b-&gt;2}
   *
   * &gt;&gt; FilterRules({b -&gt; 3, MaxIterations -&gt; 5}, Options(f))
   * {b-&gt;3}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Options.md">Options</a>
   */
  private static final class FilterRules extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rules = ast.arg1();
      if (rules.isRuleAST()) {
        rules = F.list(rules);
      }
      if (rules.isList() && ((IAST) rules).exists(x -> x.isList())) {
        // a nested list of options, like {{}} or {a -> 1, {b -> 2}}
        rules = engine.evaluate(F.Flatten(rules));
      }
      if (!rules.isList() || !((IAST) rules).forAll(x -> x.isRuleAST())) {
        return F.NIL;
      }
      // FilterRules[opts, Options[f]], FilterRules[opts, {a, b}] and
      // FilterRules[opts, Except[{a -> 1}]] - a list names the options to keep (or, under Except,
      // to drop); anything else is a pattern for the left-hand side
      IExpr spec = ast.arg2();
      // Except[...] keeps the rules the names inside it don't match
      final boolean except = spec.isAST(S.Except, 2);
      final IPatternMatcher matcher =
          engine.evalPatternMatcher(filterPattern(except ? spec.first() : spec));
      return F.mapList((IAST) rules, rule -> matchesName(matcher, rule.first()) != except ? rule
          : F.NIL);
    }

    /** An option name may be a symbol or the string of its name. */
    private static boolean matchesName(IPatternMatcher matcher, IExpr name) {
      return matcher.test(name) || (name.isSymbol()
          && matcher.test(F.stringx(((ISymbol) name).getSymbolName())));
    }

    /**
     * A list of names or rules becomes the alternatives of the names, also inside Except. A
     * symbol also stands for the string of its name.
     */
    private static IExpr filterPattern(IExpr spec) {
      if (spec.isList()) {
        org.matheclipse.core.interfaces.IASTAppendable alternatives =
            F.ast(S.Alternatives, spec.argSize());
        for (int i = 1; i < spec.size(); i++) {
          IExpr element = ((IAST) spec).get(i);
          appendName(alternatives, element.isRuleAST() ? element.first() : element);
        }
        return alternatives;
      }
      if (spec.isAlternatives()) {
        org.matheclipse.core.interfaces.IASTAppendable alternatives =
            F.ast(S.Alternatives, spec.argSize());
        for (int i = 1; i < spec.size(); i++) {
          appendName(alternatives, ((IAST) spec).get(i));
        }
        return alternatives;
      }
      if (spec.isSymbol()) {
        org.matheclipse.core.interfaces.IASTAppendable alternatives = F.ast(S.Alternatives, 2);
        appendName(alternatives, spec);
        return alternatives;
      }
      return spec;
    }

    private static void appendName(org.matheclipse.core.interfaces.IASTAppendable alternatives,
        IExpr name) {
      alternatives.append(name);
      if (name.isSymbol()) {
        alternatives.append(F.stringx(((ISymbol) name).getSymbolName()));
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <pre>
   * <code>FullDefinition(symbol)
   * </code>
   * </pre>
   * 
   * <p>
   * prints value and rule definitions associated with <code>symbol</code> and dependent symbols
   * without attribute <code>Protected</code> recursively.
   * </p>
   * 
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; FullDefinition(ArcSinh)
   * Attributes(ArcSinh)={Listable,NumericFunction,Protected}
   * 
   * ArcSinh(I/Sqrt(2))=I*1/4*Pi
   * 
   * ArcSinh(Undefined)=Undefined
   * 
   * ArcSinh(Infinity)=Infinity
   * 
   * ArcSinh(I*Infinity)=Infinity
   * 
   * ArcSinh(I)=I*1/2*Pi
   * 
   * ArcSinh(0)=0
   * 
   * ArcSinh(I*1/2)=I*1/6*Pi
   * 
   * ArcSinh(I*1/2*Sqrt(3))=I*1/3*Pi
   * 
   * ArcSinh(ComplexInfinity)=ComplexInfinity
   * </code>
   * </pre>
   * 
   * <pre>
   * <code>&gt;&gt; a(x_):=b(x,y);b[u_,v_]:={{u,v},a} 
   * 
   * &gt;&gt; FullDefinition(a) 
   * a(x_):=b(x,y)
   * 
   * b(u_,v_):={{u,v},a}
   * </code>
   * </pre>
   */
  private static final class FullDefinition extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        ISymbol symbol = (ISymbol) arg1;
        String definitionString = symbol.fullDefinitionToString();
        return F.stringx(definitionString);
      }
      return S.Null;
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


  /**
   *
   *
   * <pre>
   * Hold(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>Hold</code> doesn't evaluate <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Hold(3*2)
   * Hold(3*2)
   * </pre>
   */
  private static final class Hold extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // UpValues can be evaluated in Hold() but not in HoldComplete()
      return engine.evalUpRules(ast);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  /**
   * <pre>
   * <code>HoldComplete(expr)
   * </code>
   * </pre>
   * 
   * <p>
   * <code>HoldComplete</code> doesn't evaluate <code>expr</code>. <code>Hold</code> evaluates
   * <code>UpValues</code>for its arguments. <code>HoldComplete</code> doesn't evaluate
   * <code>UpValues</code>.
   * </p>
   * 
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; HoldComplete(3*2)
   * HoldComplete(3*2) 
   * 
   * &gt;&gt; Attributes(HoldComplete)
   * {HoldAllComplete,Protected,SequenceHold}
   * </code>
   * </pre>
   * 
   * <h3>Related terms</h3>
   * <p>
   * <a href="Hold.md">Hold</a>, <a href="HoldForm.md">HoldForm</a>,
   * <a href="HoldPattern.md">HoldPattern</a>, <a href="ReleaseHold.md">ReleaseHold</a>,
   * <a href="Unevaluated.md">Unevaluated</a>
   * </p>
   */
  private static final class HoldComplete extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }


  /**
   *
   *
   * <pre>
   * HoldPattern(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>HoldPattern</code> doesn't evaluate <code>expr</code> for pattern-matching.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * One might be very surprised that the following line evaluates to <code>True</code>!
   *
   * <pre>
   * &gt;&gt; MatchQ(And(x, y, z), Times(p__))
   * True
   * </pre>
   *
   * <p>
   * When the line above is evaluated <code>Times(p__)</code> evaluates to <code>(p__)</code> before
   * the kernel checks to see if the pattern matches. <code>MatchQ</code> then determines if
   * <code>And(x,y,z)</code> matches the pattern <code>(p__)</code> and it does because <code>
   * And(x,y,z)</code> is itself a sequence of one.
   *
   * <p>
   * Now the next line also evaluates to <code>True</code> because both <code>( And(p__) )</code>
   * and <code>( Times(p__) )</code> evaluate to <code>( p__ )</code>.
   *
   * <pre>
   * &gt;&gt; Times(p__)===And(p__)
   * True
   * </pre>
   *
   * <p>
   * In the examples above prevent the patterns from evaluating, by wrapping them with <code>
   * HoldPattern</code> as in the following lines.
   *
   * <pre>
   * &gt;&gt; MatchQ(And(x, y, z), HoldPattern(Times(p__)))
   * False
   *
   * &gt;&gt; HoldPattern(Times(p__))===HoldPattern(And(p__))
   * False
   * </pre>
   *
   * <p>
   * In the next lines <code>HoldPattern</code> is used to ensure the head <code>(And)</code> is
   * changed to <code>(List)</code>.<br>
   * The two examples that follow have the same effect, but the use of <code>HoldPattern</code>
   * isn't needed.
   *
   * <pre>
   * &gt;&gt; And(x, y, z)/.HoldPattern(And(a__)) -&gt;List(a)
   * {x,y,z}
   *
   * &gt;&gt; And(x, y, z)/.And-&gt;List
   * {x,y,z}
   *
   * &gt;&gt; And(x, y, z)/.And(a_,b___)-&gt;List(a,b)
   * {x,y,z}
   * </pre>
   */
  private static class HoldPattern extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() == 2) {
        IExpr arg1 = ast.arg1();
        if (arg1.isAST()) {
          IExpr temp = engine.evalHoldPattern((IAST) arg1, true, false);
          // NIL is the other way of saying that nothing changed, and it has to be read as such
          // rather than wrapped: for a pattern head like Optional the recursive walk delegates
          // straight to that head's evaluator, which answers NIL when it leaves the pattern alone,
          // so HoldPattern(x_:1) came back as HoldPattern(NIL) - a sentinel leaking into a result.
          if (temp.isNIL() || temp == arg1) {
            return F.NIL;
          }
          return wrap(temp);
        }
      }
      return F.NIL;
    }

    /**
     * Wrap the evaluated pattern with the head of this function.
     *
     * @param pattern the evaluated pattern
     * @return <code>HoldPattern(pattern)</code>
     */
    protected IExpr wrap(IExpr pattern) {
      return F.HoldPattern(pattern);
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
   * <code>Verbatim(expr)</code> is matched literally by the pattern matcher. Evaluating it changes
   * nothing; the evaluator is there for the argument count.
   */
  private static final class Verbatim extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** @deprecated use {@link HoldPattern} */
  @Deprecated
  private static final class Literal extends HoldPattern {
    @Deprecated
    @Override
    protected IExpr wrap(IExpr pattern) {
      return F.Literal(pattern);
    }
  }


  /**
   *
   *
   * <pre>
   * <code>Identity(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>expr</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Identity_function">Wikipedia - Identity function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Identity(5)
   * 5
   * </code>
   * </pre>
   */
  private static final class Identity extends AbstractFunctionEvaluator {

    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.forAll(x -> {
        if (x.isRealResult()) {
          return true;
        }
        return false;
      });
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        return ast.arg1();
      }
      // `1` called with `2` arguments; 1 argument is expected.
      Errors.printMessage(S.Identity, "argx", F.List(S.Identity, F.ZZ(ast.argSize())), engine);
      return F.NIL;
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }


  }


  private static final class Information extends AbstractCoreFunctionEvaluator {

    /**
     * The information about a data object which answers properties itself: an image, or a trained
     * classifier (whose <code>c["Property"]</code> would take the name for an example).
     *
     * @param object the evaluated first argument
     * @param property the property name, or <code>null</code> for <code>Information[object]</code>
     * @return {@link F#NIL} if <code>object</code> is no such data object
     */
    private static @AllowNIL IExpr dataObjectInformation(IExpr object, String property, EvalEngine engine) {
      if (object.isAST(S.LearnedDistribution, 2) && property != null) {
        IExpr value = org.matheclipse.core.reflection.system.LearnedDistribution
            .information((IAST) object, property);
        return value.isPresent() ? value
            : F.Missing(F.stringx("UnknownProperty"), F.stringx(property));
      }
      if (!(object instanceof org.matheclipse.core.interfaces.IDataExpr)) {
        return F.NIL;
      }
      if (object.head() == S.Image) {
        // an image's properties, as Information[image] and Information[image, "Property"]
        // answer them; the WLJS notebook reads them before it shows an image
        return imageInformation(object, property, engine);
      }
      if (object instanceof ITrainedFunction && property != null) {
        IExpr value = ((ITrainedFunction) object).information(property);
        return value.isPresent() ? value
            : F.Missing(F.stringx("UnknownProperty"), F.stringx(property));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() == 2 || ast.size() == 3) {
        try {
          boolean longForm = true;
          if (ast.size() == 3) {
            final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
            if (options.isUnknownOption()) {
              return F.NIL;
            }
            if (options.isFalse(S.LongForm)) {
              longForm = false;
            }
          }

          ISymbol symbol = null;
          if (!ast.arg1().isSymbol()) {
            IExpr arg1 = engine.evaluate(ast.arg1());
            if (arg1.isEmptyList()) {
              return arg1;
            }
            if (arg1.isString()) {
              // a name says which symbol is meant, which is how a program asks about one it has
              // only the name of - Names[…] answers with names, and asking after each of them is
              // how a front end collects what it shows beside a completion
              arg1 = F.symbol(arg1.toString(), engine);
            }
            // any expression giving a data object, for example cs[[1]] or First[cs]
            IExpr information = dataObjectInformation(arg1,
                ast.size() == 3 && ast.arg2().isString() ? ast.arg2().toString() : null, engine);
            if (information.isPresent()) {
              return information;
            }
            if (!arg1.isSymbol()) {
              // "sym", "Argument `1` at position `2` is expected to be a symbol.", //
              return Errors.printMessage(S.Information, "sym", F.List(arg1, F.C1), engine);
            }
            symbol = (ISymbol) arg1;
          } else {
            symbol = (ISymbol) ast.arg1();
            if (ast.size() == 3 && ast.arg2().isString() && symbol.hasAssignedSymbolValue()) {
              // a property of the data object which is the value of the symbol;
              // Information[symbol] without a property still describes the symbol
              IExpr information =
                  dataObjectInformation(symbol.assignedValue(), ast.arg2().toString(), engine);
              if (information.isPresent()) {
                return information;
              }
            }
          }
          if (ast.size() == 3 && ast.arg2().isString()) {
            // Information[expr, "Property"] answers with the property rather than printing
            return property(symbol, ast.arg2().toString(), engine);
          }
          final PrintStream stream = engine.getOutPrintStream();

          // Set[MessageName(f,"usage"),"text")
          IExpr temp = symbol.evalMessage("usage");
          if (temp.isPresent()) {
            stream.println(temp.toString());
          } else {
            if (symbol.isBuiltInSymbol()) {
              String summaryText = BuiltinUsage.summaryText(((IBuiltInSymbol) symbol));
              if (summaryText.length() > 0) {
                stream.println(symbol.toString() + " - " + summaryText);
              }
            }
          }
          if (longForm) {
            try {
              Documentation.printDocumentation(stream, symbol.getSymbolName());

              IAST function = F.Attributes(symbol);
              temp = engine.evaluate(F.Attributes(symbol));
              if (temp.isPresent()) {
                stream.println(function.toString() + " = " + temp.toString());
              }

              stream.println(symbol.definitionToString());
            } catch (IOException ioe) {
              return Errors.printMessage(S.Information, ioe, engine);
            }
          }
          return S.Null;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.Information, rex, engine);
        }
      }
      return F.NIL;
    }

    /**
     * One property of a symbol, as <code>Information[symbol, "Property"]</code> answers it.
     *
     * @return the property's value, or <code>Missing["NotAvailable"]</code> where the symbol has
     *         none and <code>Missing["UnknownProperty", name]</code> where there is no such
     *         property
     */
    /**
     * <code>Information[image]</code>: an association of the image's properties, or with
     * <code>property</code> given just that one - <code>Missing["UnknownProperty", name]</code>
     * where there is no such property.
     */
    private static IExpr imageInformation(IExpr image, String property, EvalEngine engine) {
      org.matheclipse.core.interfaces.IASTAppendable rules = F.ListAlloc(5);
      rules.append(F.Rule(F.stringx("ObjectType"), F.stringx("Image")));
      rules.append(
          F.Rule(F.stringx("ColorSpace"), engine.evaluate(F.unaryAST1(S.ImageColorSpace, image))));
      rules.append(
          F.Rule(F.stringx("Channels"), engine.evaluate(F.unaryAST1(S.ImageChannels, image))));
      rules.append(F.Rule(F.stringx("DataType"), engine.evaluate(F.unaryAST1(S.ImageType, image))));
      rules.append(
          F.Rule(F.stringx("Dimensions"), engine.evaluate(F.unaryAST1(S.ImageDimensions, image))));
      if (property != null) {
        for (IExpr rule : rules) {
          if (rule.first().toString().equals(property)) {
            return rule.second();
          }
        }
        return F.Missing(F.stringx("UnknownProperty"), F.stringx(property));
      }
      return F.assoc(rules);
    }

    private static IExpr property(ISymbol symbol, String name, EvalEngine engine) {
      switch (name) {
        case "Usage":
          IExpr usage = symbol.evalMessage("usage");
          if (usage.isPresent()) {
            return usage;
          }
          if (symbol.isBuiltInSymbol()) {
            String summaryText = BuiltinUsage.summaryText((IBuiltInSymbol) symbol);
            if (summaryText.length() > 0) {
              return F.stringx(symbol.toString() + " - " + summaryText);
            }
          }
          return F.Missing(F.stringx("NotAvailable"));
        case "Attributes":
          return engine.evaluate(F.Attributes(symbol));
        case "Options":
          return engine.evaluate(F.unaryAST1(S.Options, symbol));
        case "OwnValues":
          return engine.evaluate(F.unaryAST1(S.OwnValues, symbol));
        case "DownValues":
          return engine.evaluate(F.unaryAST1(S.DownValues, symbol));
        case "UpValues":
          return engine.evaluate(F.unaryAST1(S.UpValues, symbol));
        case "SubValues":
          return engine.evaluate(F.unaryAST1(S.SubValues, symbol));
        case "Definition":
        case "Definitions":
          try {
            return F.stringx(symbol.definitionToString());
          } catch (IOException ioe) {
            return Errors.printMessage(S.Information, ioe, engine);
          }
        case "Name":
          return F.stringx(symbol.toString());
        case "Context":
          return F.stringx(symbol.getContext().completeContextName());
        case "Symbol":
          return symbol;
        default:
          return F.Missing(F.stringx("UnknownProperty"), F.stringx(name));
      }
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol,
          F.list(F.Rule(S.LongForm, S.True), F.Rule(S.ResolveContextAliases, S.True)));
    }
  }


  /** MessageName[{&lt;file name&gt;}} */
  private static final class MessageName extends AbstractFunctionEvaluator
      implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Here we only validate the arguments
      // The assignment of the message is handled in the Set() function
      if (!ast.arg1().isSymbol()) {
        // "sym", "Argument `1` at position `2` is expected to be a symbol.", //
        return Errors.printMessage(S.MessageName, "sym", F.List(ast.arg1(), F.C1), engine);
      }
      if (ast.arg2().isString()) {
        // a message which has been given a text evaluates to it: after f::tag = "text" the
        // expression f::tag is that string, so StringTemplate[f::tag][x] fills the text in
        return ((ISymbol) ast.arg1()).evalMessage(ast.arg2().toString());
      }
      if (ast.arg2().isSymbol()) {
        // the tag as the expression parser reads it: f::tag with the name still a symbol
        IExpr text = ((ISymbol) ast.arg1()).evalMessage(((ISymbol) ast.arg2()).getSymbolName());
        if (text.isPresent()) {
          return text;
        }
      }
      IExpr arg2 = engine.evaluateNIL(ast.arg2());
      if (arg2.isString()) {
        return F.MessageName(ast.arg1(), arg2);
      }
      if (arg2.isPresent()) {
        String str = Validate.checkMessageNameTag(arg2, ast, engine);
        if (str != null) {
          return F.MessageName(ast.arg1(), F.$str(str));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (leftHandSide.isAST(S.MessageName, 3, 4) && leftHandSide.first().isSymbol()) {
        ISymbol symbol = (ISymbol) leftHandSide.first();
        if (!symbol.hasProtectedAttribute()) {
          String messageName = leftHandSide.second().toString();
          rightHandSide = engine.evaluate(rightHandSide);
          IStringX message;
          if (rightHandSide instanceof IStringX) {
            message = (IStringX) rightHandSide;
          } else {
            message = F.stringx(rightHandSide.toString());
          }
          symbol.putMessage(IPatternMatcher.SET, messageName, message);
          if (builtinSymbol == S.Set) {
            return message;
          }
          return S.Null;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluateUnset(final IExpr leftHandSide, EvalEngine engine) {
      if (leftHandSide.isAST(S.MessageName, 3, 4) && leftHandSide.first().isSymbol()) {
        ISymbol symbol = (ISymbol) leftHandSide.first();
        String tag = leftHandSide.second().toString();
        if (!symbol.evalMessage(tag).isPresent()) {
          // Assignment on `2` for `1` not found.
          Errors.printMessage(S.Unset, "norep", F.list(leftHandSide, symbol), engine);
          return S.$Failed;
        }
        if (symbol.hasProtectedAttribute()) {
          // Symbol `1` is Protected.
          Errors.printMessage(S.Unset, "wrsym", F.list(symbol), engine);
          return S.$Failed;
        }
        symbol.removeMessage(tag);
        return S.Null;
      }
      return F.NIL;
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


  private static final class Nothing extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return S.Nothing;
    }
  }


  /**
   *
   *
   * <pre>
   * Optional(patt, default)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * patt : default
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is a pattern which matches <code>patt</code>, which if omitted should be replaced by <code>
   * default</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; f(x_, y_:1) := {x, y}
   * &gt;&gt; f(1, 2)
   * {1,2}
   *
   * &gt;&gt; f(a)
   * {a,1}
   * </pre>
   */
  public static class Optional extends AbstractCoreFunctionEvaluator {
    public static final Optional CONST = new Optional();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Optional) {
        // convert only special forms of _. or x_.
        if (ast.size() == 2) {
          IExpr arg1 = engine.evaluate(ast.arg1());
          if (arg1.isBlank()) {
            IPattern patt = (IPattern) arg1;
            if (patt.getHeadTest() == null) {
              return F.$b(patt.getHeadTest(), true);
            }
          }
          if (arg1.isPattern()) {
            IPattern patt = (IPattern) arg1;
            if (patt.getHeadTest() == null) {
              return F.$p(patt.getSymbol(), patt.getHeadTest(), true);
            }
          }
        }
        // if (ast.size() == 3) {
        // // convert only special forms of _:v or x_:v.
        // IExpr arg1 = engine.evaluate(ast.arg1());
        // IExpr arg2 = engine.evaluate(ast.arg2());
        // if (arg1.isBlank()) {
        // IPattern patt = (IPattern) arg1;
        // if (patt.getCondition() == null) {
        // return F.$b(patt.getCondition(), arg2);
        // }
        // }
        // if (arg1.isPattern()) {
        // IPattern patt = (IPattern) arg1;
        // if (patt.getCondition() == null) {
        // return F.$p(patt.getSymbol(), patt.getCondition(), arg2);
        // }
        // }
        // }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }


  /**
   * <code>SetOptions(f, name -&gt; value, ...)</code> changes the default values of options of
   * <code>f</code> (or of each symbol of a list) and gives the new list of options.
   */
  private static final class SetOptions extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        return ((IAST) arg1).mapThread(ast, 1);
      }
      if (!arg1.isSymbol()) {
        return F.NIL;
      }
      ISymbol symbol = (ISymbol) arg1;
      org.matheclipse.core.interfaces.IASTAppendable newRules = F.ListAlloc(ast.argSize());
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        IExpr rules = arg.isList() ? engine.evaluate(F.Flatten(arg)) : F.list(arg);
        for (IExpr rule : (IAST) rules) {
          if (!rule.isRuleAST()) {
            return F.NIL;
          }
          newRules.append(rule);
        }
      }
      IAST options =
          org.matheclipse.core.expression.OptionsPattern.optionsList(symbol, false);
      org.matheclipse.core.interfaces.IASTAppendable result = F.ListAlloc(options.argSize());
      result.appendArgs(options);
      for (IExpr rule : newRules) {
        IExpr name = rule.first();
        int position = result.indexOf(x -> x.isRuleAST() && x.first().equals(name));
        if (position < 0) {
          // Option name `2` not found in defaults for `1`.
          Errors.printMessage(S.SetOptions, "optnf", F.list(symbol, name), engine);
          continue;
        }
        result.set(position, F.binaryAST2(result.get(position).head(), name, rule.second()));
      }
      if (symbol.isBuiltInSymbol()) {
        // the default options stay with the symbol, for the calls of the library functions
        engine.setBuiltinOptions(symbol, result);
        return result;
      }
      try {
        symbol.putDownRule(IPatternMatcher.SET, true, F.Options(symbol), result, true);
      } catch (RuntimeException rex) {
        return Errors.printMessage(S.SetOptions, rex, engine);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static final class Options extends AbstractFunctionEvaluator implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a symbol with a value stands for an expression, like the graphics of a plot
      IExpr arg1 = engine.evaluate(ast.arg1());
      IAST options;
      if (arg1.isSymbol()) {
        // the options of a user symbol stay in the order they were set in, for Take(Options(f), n)
        options = org.matheclipse.core.expression.OptionsPattern.optionsList((ISymbol) arg1, false);
        if (arg1.isBuiltInSymbol()) {
          options = sortedByName(options);
        }
      } else if (arg1.isString()) {
        // the name of a symbol stands for the symbol; a name which is no symbol has no options
        ISymbol symbol = Validate.symbolOfIdentifier(arg1.toString(), false, engine);
        options = symbol == null ? F.CEmptyList
            : org.matheclipse.core.expression.OptionsPattern.optionsList(symbol, false);
        if (symbol != null && symbol.isBuiltInSymbol()) {
          options = sortedByName(options);
        }
      } else if (arg1 instanceof IDataExpr) {
        // an image carries its options inside; a name is looked up among all of them, so that
        // one left at its default is reported too
        options = ((IDataExpr<?>) arg1).options(ast.isAST2());
        if (options.isNIL()) {
          return F.NIL;
        }
      } else if (arg1.isList() && isOptionList((IAST) arg1)) {
        // a list of option rules, as a function collects them, is its own options:
        // Options({a -> 1, {b :> 2}}) gives {a -> 1, b :> 2}
        options = flattenOptionList((IAST) arg1);
      } else if (arg1.isAST()) {
        // the rules at the end of an expression, as the options of Graphics(prims, opts); a list
        // with other elements is an expression like any other: Options({a -> 1, 7}) gives {}
        IAST expr = (IAST) arg1;
        options = takesOptions(expr.head()) ? trailingOptionRun(expr) : lastArgumentOptions(expr);
      } else {
        // a number or a string has no options
        options = F.CEmptyList;
      }
      if (ast.isAST2()) {
        // Options(expr, name) or Options(expr, {name1, name2, ...})
        IExpr names = engine.evaluate(ast.arg2());
        IAST nameList = names.isList() ? (IAST) names : F.list(names);
        if (nameList.exists(name -> !name.isSymbol() && !name.isString())) {
          // Second argument in `1` should be a symbol or a list of symbols.
          return Errors.printMessage(S.Options, "opsym", F.list(ast), engine);
        }
        // the rules in the order of the names asked for; a repeated name repeats its rules
        IASTAppendable result = F.ListAlloc(nameList.argSize());
        for (IExpr name : nameList) {
          for (IExpr rule : options) {
            if (rule.isRuleAST() && rule.first().equals(name)) {
              result.append(rule);
            }
          }
        }
        return result;
      }
      return options;
    }

    /** The rules in the order of the option names, <code>-&gt;</code> and <code>:&gt;</code> alike. */
    private static IAST sortedByName(IAST options) {
      List<IExpr> rules = new ArrayList<>(options.argSize());
      for (IExpr rule : options) {
        rules.add(rule);
      }
      rules.sort((x, y) -> x.isRuleAST() && y.isRuleAST() && !x.first().equals(y.first())
          ? x.first().compareTo(y.first())
          : x.compareTo(y));
      return F.ListAlloc(rules);
    }

    /** Whether every element of a list is a rule or a (possibly empty) list of such elements. */
    private static boolean isOptionList(IAST list) {
      for (IExpr arg : list) {
        if (arg.isList()) {
          if (!isOptionList((IAST) arg)) {
            return false;
          }
        } else if (!arg.isRuleAST()) {
          return false;
        }
      }
      return true;
    }

    /** The rules of a list of option rules, with nested lists spliced in. */
    private static IAST flattenOptionList(IAST list) {
      IASTAppendable result = F.ListAlloc(list.argSize());
      appendOptionRules(list, result);
      return result;
    }

    private static void appendOptionRules(IAST list, IASTAppendable result) {
      for (IExpr arg : list) {
        if (arg.isList()) {
          appendOptionRules((IAST) arg, result);
        } else {
          result.append(arg);
        }
      }
    }

    /**
     * Whether a head is a function with options of its own: <code>Graphics</code>,
     * <code>Graphics3D</code> or a built-in function with declared default options, such as
     * <code>Grid</code>.
     */
    private static boolean takesOptions(IExpr head) {
      if (head == S.Graphics || head == S.Graphics3D) {
        return true;
      }
      if (!head.isBuiltInSymbol()) {
        return false;
      }
      return org.matheclipse.core.expression.OptionsPattern.optionsList((ISymbol) head, false)
          .argSize() > 0;
    }

    /**
     * The options of an expression whose head takes options: the run of rules and lists of rules
     * at its end, after the first argument, as in <code>Grid(data, opt1, {opt2, opt3})</code>.
     */
    private static IAST trailingOptionRun(IAST expr) {
      int start = expr.size();
      while (start > 2 && expr.get(start - 1).isRuleOrNonEmptyListOfRules()) {
        start--;
      }
      IASTAppendable options = F.ListAlloc(expr.size());
      for (int i = start; i < expr.size(); i++) {
        IExpr arg = expr.get(i);
        if (arg.isList()) {
          options.appendArgs((IAST) arg);
        } else {
          options.append(arg);
        }
      }
      return options;
    }

    /**
     * The options of an expression of another head: its last argument, a rule or a list of rules,
     * provided no other argument is one. With several of them, such as in
     * <code>f(1, a -&gt; 2, b :&gt; 3)</code>, the expression has no options.
     */
    private static IAST lastArgumentOptions(IAST expr) {
      if (expr.argSize() == 0 || !expr.last().isRuleOrNonEmptyListOfRules()) {
        return F.CEmptyList;
      }
      for (int i = 1; i < expr.argSize(); i++) {
        if (expr.get(i).isRuleOrNonEmptyListOfRules()) {
          return F.CEmptyList;
        }
      }
      return expr.last().isList() ? (IAST) expr.last() : F.list(expr.last());
    }

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (leftHandSide.isAST(S.Options, 2) && leftHandSide.first().isSymbol()) {
        ISymbol symbol = (ISymbol) leftHandSide.first();
        if (!symbol.hasProtectedAttribute()) {
          try {
            if (builtinSymbol != S.SetDelayed) {
              rightHandSide = engine.evaluate(rightHandSide);
            }
          } catch (final ReturnException e) {
            rightHandSide = e.getValue();
          }
          engine.removeBuiltinOptions(symbol);
          symbol.putDownRule(IPatternMatcher.SET, true, (IAST) leftHandSide, rightHandSide,
              engine.isPackageMode());
          if (builtinSymbol == S.Set) {
            return rightHandSide;
          }
          return S.Null;
        }
        return protectedTag(symbol, leftHandSide, rightHandSide, builtinSymbol, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.addAttributes(Attribute.HOLDALL);
    }
  }


  public static class OptionValue extends AbstractCoreFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      if (ast.head() == S.OptionValue) {
        IAST call = ast;
        IExpr wrapper = F.NIL;
        if (call.argSize() == 4) {
          // OptionValue[f, opts, name, h] gives the value wrapped in h, before it is evaluated:
          // with Unevaluated, a delayed option such as "Garbage" :> garbage names the symbol
          // itself rather than its value, which is what WLJS's LeakyModule appends to
          wrapper = call.arg4();
          call = call.removeAtCopy(4);
        }
        if (call.argSize() == 3 && call.arg1() == S.Automatic && call.arg2() == S.Automatic) {
          // OptionValue[Automatic, Automatic, name] means the options of the function being
          // evaluated - which is what OptionValue[name] looks up. Read as options of the symbol
          // Automatic, it found none and answered the option's name
          call = F.unaryAST1(S.OptionValue, call.arg3());
        }
        IExpr value = IPatternMap.optionValueReplace(call, false, engine);
        if (wrapper.isPresent()) {
          return value.isPresent() ? F.unaryAST1(wrapper, value) : F.NIL;
        }
        return value;
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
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
   * <code>OwnValues(symbol)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints the own-value rule associated with <code>symbol</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; a=42
   * 42
   *
   * &gt;&gt; OwnValues(a)
   * {HoldPattern(a):&gt;42}
   * </code>
   * </pre>
   */
  private static final class OwnValues extends AbstractCoreFunctionEvaluator
      implements ISetEvaluator {

    @Override
    public IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      return DefinitionFunctions.assignValues(leftHandSide, rightHandSide, builtinSymbol, engine,
          false);
    }


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        return ConditionalOwnValues.ownValues((ISymbol) arg1);
      }
      return F.NIL;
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


  public static final class OptionsPattern extends AbstractCoreFunctionEvaluator {
    public static final OptionsPattern CONST = new OptionsPattern();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.OptionsPattern) {
        if (ast.isAST0()) {
          return F.$OptionsPattern();
        }
        if (ast.isAST1()) {
          return F.$OptionsPattern(null, ast.arg1());
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }


  public static final class Pattern extends AbstractCoreFunctionEvaluator {
    public static final Pattern CONST = new Pattern();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Pattern) {
        if (ast.size() == 3) {
          if (ast.arg1().isSymbol()) {
            final ISymbol symbol = (ISymbol) ast.arg1();

            IExpr arg2 = ast.arg2();
            if (arg2.isBlank()) {
              return F.$p(symbol, ((IPattern) arg2).getHeadTest());
            }
            if (arg2 instanceof org.matheclipse.core.expression.PatternSequence
                && ((IPatternObject) arg2).getSymbol() == null) {
              // Pattern(r, BlankNullSequence()) whose blank was already read as a pattern object
              org.matheclipse.core.expression.PatternSequence blank =
                  (org.matheclipse.core.expression.PatternSequence) arg2;
              IPatternSequence named = F.$ps(symbol, blank.getHeadTest(),
                  blank.isPatternDefault(), blank.isNullSequence());
              return blank.isLongest() ? named.withLongest(true) : named;
            }
            if (arg2 instanceof org.matheclipse.core.expression.RepeatedPattern
                && ((IPatternObject) arg2).getSymbol() == null) {
              // b:p.. names the whole repeated sequence
              return ((org.matheclipse.core.expression.RepeatedPattern) arg2).named(symbol);
            }
            if (arg2 instanceof org.matheclipse.core.expression.OptionsPattern
                && ((IPatternObject) arg2).getSymbol() == null) {
              // OptionsPattern[] was already read as a pattern object
              IExpr defaultOptions =
                  ((org.matheclipse.core.expression.OptionsPattern) arg2).getDefaultOptions();
              return defaultOptions.isPresent() ? F.$OptionsPattern(symbol, defaultOptions)
                  : F.$OptionsPattern(symbol);
            }
            if (arg2.isAST()) {

              if (arg2.size() == 1) {
                if (arg2.isAST(S.Blank)) {
                  return F.$p(symbol);
                }
                if (arg2.isAST(S.BlankSequence)) {
                  return F.$ps(symbol, null, false, false);
                }
                if (arg2.isAST(S.BlankNullSequence)) {
                  return F.$ps(symbol, null, false, true);
                }
                if (arg2.isAST(S.OptionsPattern)) {
                  return F.$OptionsPattern(symbol);
                }
              } else if (arg2.size() == 2) {
                IExpr first = arg2.first();
                if (first.isAST()) {
                  first = engine.evalHoldPattern((IAST) first);
                }
                if (arg2.isAST(S.Blank)) {
                  return F.$p(symbol, first);
                }
                if (arg2.isAST(S.BlankSequence)) {
                  return F.$ps(symbol, first, false, false);
                }
                if (arg2.isAST(S.BlankNullSequence)) {
                  return F.$ps(symbol, first, false, true);
                }
                if (arg2.isAST(S.OptionsPattern)) {
                  return F.$OptionsPattern(symbol, first);
                }
              }

              // only the name is held: a pattern-free second argument like Alternatives @@ heads in
              // (h:Alternatives @@ heads)[x__] is evaluated
              if (arg2.isFreeOfPatterns()) {
                final boolean evalLHSMode = engine.suspendEvalLHSMode();
                try {
                  arg2 = engine.evaluate(arg2);
                } finally {
                  engine.restoreEvalLHSMode(evalLHSMode);
                }
              } else {
                arg2 = engine.evalHoldPattern((IAST) arg2);
              }
            }
            if (arg2 instanceof org.matheclipse.core.expression.RepeatedPattern
                && ((IPatternObject) arg2).getSymbol() == null) {
              // y:p... read as RepeatedNull(p) - a sequence, which may also be empty
              return ((org.matheclipse.core.expression.RepeatedPattern) arg2).named(symbol);
            }
            return PatternNested.valueOf(symbol, null, arg2);
          } else {
            if (ast.arg1().isSlot()) {
              // Pattern[#, _] in the body of a pure function: the name is there once it is applied
              return F.NIL;
            }
            // First element in `1` is not a valid pattern name.
            return Errors.printMessage(ast.topHead(), "patvar", F.list(ast), engine);
          }
        }
      }
      return F.NIL;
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


  private static final class PatternTest extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof IPatternObject) {
        IPatternObject po = (IPatternObject) arg1;
        if (po.isPatternDefault()) {
          // Pattern `1` contains inappropriate optional object.
          return Errors.printMessage(S.PatternTest, "patop", F.list(ast), engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

  }


  private static final class ReleaseHold extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // ReleaseHold holds nothing of its own: what is handed to it is evaluated first, so that
      // `held = Hold[expr]; ReleaseHold[held]` releases what the variable stands for. Reading the
      // argument unevaluated made it answer the variable itself.
      final IExpr arg1 = engine.evaluate(ast.arg1());
      return F.subst(arg1, ReleaseHold::releaseHold);
    }

    private static @AllowNIL IExpr releaseHold(IExpr expr) {
      if (expr.isAST()) {
        IAST holdAST = (IAST) expr;
        if (holdAST.isFunctionID(ID.Hold, ID.HoldForm, ID.HoldComplete,
            ID.HoldCompleteForm, ID.HoldPattern)) {
          if (holdAST.isAST1()) {
            return holdAST.arg1();
          }
          return holdAST.apply(S.Sequence);
        }

        IASTMutable result = F.NIL;
        IAST list = holdAST;
        // the head is released too: ReleaseHold(Hold(f)(x)) is f(x)
        for (int i = 0; i < list.size(); i++) {
          IExpr arg = list.get(i);
          if (arg.isAST()) {
            IExpr temp = arg.replaceAll(ReleaseHold::releaseHold);
            if (temp.isPresent()) {
              result = result.setIfPresent(list, i, temp);
            }
          }
        }
        return result;

      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  public static class Repeated extends AbstractCoreFunctionEvaluator {
    public static final Repeated CONST = new Repeated();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Repeated && (ast.isAST1() || ast.isAST2())) {
        // what is repeated is worked out first: `Repeated[newLine[1]]` is a repetition of
        // whatever newLine[1] came to, not of the call itself
        return ofArguments(evaluateArguments(ast, engine), engine);
      }
      return F.NIL;
    }

    protected static IAST evaluateArguments(final IAST ast, EvalEngine engine) {
      final IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (IExpr arg : ast) {
        result.append(engine.evaluate(arg));
      }
      return result;
    }

    /**
     * The pattern object of <code>Repeated(...)</code> or <code>RepeatedNull(...)</code> with one or
     * two arguments, which are taken as they are and not evaluated.
     */
    public static @AllowNIL IExpr ofArguments(final IAST ast, EvalEngine engine) {
      final int min = ast.head() == S.RepeatedNull ? 0 : 1;
      if (ast.isAST1()) {
        return F.$Repeated(ast.arg1(), min, Integer.MAX_VALUE, engine);
      }
      return ast.isAST2() ? repeatedLimit(ast.arg1(), ast.arg2(), min, engine) : F.NIL;
    }

    protected static @AllowNIL IExpr repeatedLimit(IExpr arg1, IExpr arg2, int defaultMin,
        EvalEngine engine) {
      if (arg2.isList1()) {
        IExpr first = arg2.first();
        int min;
        if (first.isNegativeInfinity()) {
          min = Integer.MIN_VALUE + 1;
        } else if (first.isInfinity()) {
          min = Integer.MAX_VALUE;
        } else {
          min = first.toIntDefault();
        }
        return F.$Repeated(arg1, min, min, engine);
      } else if (arg2.isList2()) {
        IExpr first = arg2.first();
        IExpr second = arg2.second();
        int min;
        if (first.isNegativeInfinity()) {
          min = Integer.MIN_VALUE + 1;
        } else if (first.isInfinity()) {
          min = Integer.MAX_VALUE;
        } else {
          min = first.toIntDefault();
        }
        int max;
        if (second.isNegativeInfinity()) {
          max = Integer.MIN_VALUE + 1;
        } else if (second.isInfinity()) {
          max = Integer.MAX_VALUE;
        } else {
          max = second.toIntDefault();
        }
        if (F.isNotPresent(min) || F.isNotPresent(max)) {
          return F.NIL;
        }
        return F.$Repeated(arg1, min, max, engine);
      } else {
        int max;
        if (arg2.isNegativeInfinity()) {
          max = Integer.MIN_VALUE + 1;
        } else if (arg2.isInfinity()) {
          max = Integer.MAX_VALUE;
        } else {
          max = arg2.toMachineInt();
        }
        if (F.isNotPresent(max)) {
          return F.NIL;
        }
        return F.$Repeated(arg1, defaultMin, max, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }


  public static final class RepeatedNull extends Repeated {
    public static final RepeatedNull CONST = new RepeatedNull();

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.RepeatedNull && (ast.isAST1() || ast.isAST2())) {
        return ofArguments(evaluateArguments(ast, engine), engine);
      }
      return F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * Rule(x, y)
   *
   * x -&gt; y
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents a rule replacing <code>x</code> with <code>y</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a+b+c /. c-&gt;d
   * a+b+d
   *
   * &gt;&gt; {x,x^2,y} /. x-&gt;3
   * {3,9,y}
   * </pre>
   *
   * <p>
   * Rule called with 3 arguments; 2 arguments are expected.
   *
   * <pre>
   * &gt;&gt; a /. Rule(1, 2, 3) -&gt; t
   * a
   * </pre>
   */
  private static final class Rule extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr leftHandSide = ast.arg1();
      // if (leftHandSide.isAST()) {
      // leftHandSide = engine.evalHoldPattern((IAST) leftHandSide);
      // } else {
      leftHandSide = engine.evaluate(leftHandSide);
      // }
      IExpr arg2 = engine.evaluateNIL(ast.arg2());
      if (arg2.isNIL()) {
        if (leftHandSide.equals(ast.arg1())) {
          return F.NIL;
        }
        return F.Rule(leftHandSide, ast.arg2());
      }
      return F.Rule(leftHandSide, arg2);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.SEQUENCEHOLD);
    }
  }


  /**
   *
   *
   * <pre>
   * RuleDelayed(x, y)
   *
   * x :&gt; y
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents a rule replacing <code>x</code> with <code>y</code>, with <code>y</code> held
   * unevaluated.
   *
   * </blockquote>
   */
  private static final class RuleDelayed extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr leftHandSide = ast.arg1();
      // if (leftHandSide.isAST()) {
      // leftHandSide = engine.evalHoldPattern((IAST) leftHandSide);
      // } else {
      leftHandSide = engine.evaluate(leftHandSide);
      // }
      if (!leftHandSide.equals(ast.arg1())) {
        return F.RuleDelayed(leftHandSide, ast.arg2());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST, Attribute.SEQUENCEHOLD);
    }
  }


  private static final class Sequence extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a sequence of one expression at the top level is this expression
      return ast.isAST1() && engine.getStack().size() == 1 && ast.head() == S.Sequence
          ? ast.arg1()
          : F.NIL;
    }
  }


  /**
   *
   *
   * <pre>
   * Set(expr, value)
   *
   * expr = value
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * evaluates <code>value</code> and assigns it to <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * {s1, s2, s3} = {v1, v2, v3}
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sets multiple symbols <code>(s1, s2, ...)</code> to the corresponding values <code>
   * (v1, v2, ...)</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>Set</code> can be used to give a symbol a value:<br>
   *
   * <pre>
   * &gt;&gt; a = 3
   * 3
   *
   * &gt;&gt; a
   * 3
   * </pre>
   *
   * <p>
   * You can set multiple values at once using lists:<br>
   *
   * <pre>
   * &gt;&gt; {a, b, c} = {10, 2, 3}
   * {10,2,3}
   *
   * &gt;&gt; {a, b, {c, {d}}} = {1, 2, {{c1, c2}, {a}}}
   * {1,2,{{c1,c2},{10}}}
   *
   * &gt;&gt; d
   * 10
   * </pre>
   *
   * <p>
   * <code>Set</code> evaluates its right-hand side immediately and assigns it to the left-hand
   * side:<br>
   *
   * <pre>
   * &gt;&gt; a
   * 1
   *
   * &gt;&gt; x = a
   * 1
   *
   * &gt;&gt; a = 2
   * 2
   *
   * &gt;&gt; x
   * 1
   * </pre>
   *
   * <p>
   * 'Set' always returns the right-hand side, which you can again use in an assignment:<br>
   *
   * <pre>
   * &gt;&gt; a = b = c = 2
   * &gt;&gt; a == b == c == 2
   * True
   * </pre>
   *
   * <p>
   * 'Set' supports assignments to parts:<br>
   *
   * <pre>
   * &gt;&gt; A = {{1, 2}, {3, 4}}
   * &gt;&gt; A[[1, 2]] = 5
   * 5
   *
   * &gt;&gt; A
   * {{1,5}, {3,4}}
   *
   * &gt;&gt; A[[;;, 2]] = {6, 7}
   * {6,7}
   *
   * &gt;&gt; A
   * {{1,6},{3,7}}
   * </pre>
   *
   * <p>
   * Set a submatrix:
   *
   * <pre>
   * &gt;&gt; B = {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}
   * &gt;&gt; B[[1;;2, 2;;-1]] = {{t, u}, {y, z}}
   * &gt;&gt; B
   * {{1, t, u}, {4, y, z}, {7, 8, 9}}
   * </pre>
   */
  private static final class Set extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST assignment, EvalEngine engine) {
      final IAST ast = withOneValue(assignment, 2);
      try {
        final IExpr leftHandSide = ast.arg1();
        IExpr spliced =
            spliceSequences(S.Set, leftHandSide, F.unaryAST1(S.Unevaluated, ast.arg2()), engine);
        if (spliced.isPresent()) {
          return spliced;
        }
        if (isConditionalSymbol(leftHandSide)) {
          // h /; test = v: the value of h is v (evaluated now) where the test holds
          IExpr value = engine.evaluate(ast.arg2());
          engine.evaluate(F.SetDelayed(leftHandSide.first(),
              conditionalValue((ISymbol) leftHandSide.first(), value, leftHandSide.second())));
          return value;
        }

        IExpr head = leftHandSide.head();
        // a built-in which takes the assignment itself keeps it, even where the symbol has a value
        // of its own: $ContextAliases["a`"] = "A`" adds an alias, although $ContextAliases
        // evaluates to an association
        if (!(head.isBuiltInSymbol()
            && ((IBuiltInSymbol) head).getEvaluator() instanceof ISetEvaluator)) {
          IExpr rawHead = head;
          head = engine.evaluate(head);
          IExpr redispatched = assignToEvaluatedHead(S.Set, leftHandSide, rawHead, head,
              F.unaryAST1(S.Unevaluated, ast.arg2()), engine);
          if (redispatched.isPresent()) {
            return redispatched;
          }
          if (head.topHead() == S.Association) {
            head = S.Association;
          }
          if (isProtectedAtomHead(leftHandSide, head)) {
            // Tag `1` in `2` is Protected.
            Errors.printMessage(S.Set, "write",
                F.list(head.head(), ((IAST) leftHandSide).setAtCopy(0, head)), engine);
            return ast.arg2();
          }
        }
        IExpr rightHandSide = ast.arg2();
        // try {
        // rightHandSide = engine.evaluate(rightHandSide);
        // } catch (final ConditionException e) {
        // } catch (final ReturnException e) {
        // rightHandSide = e.getValue();
        // }
        if (!leftHandSide.isAST() && !leftHandSide.isSymbolOrPattern()) {
          // Cannot assign to raw object `1`.
          Errors.printMessage(S.Set, "setraw", F.list(leftHandSide), engine);
          return rightHandSide;
        }

        try {
          if (leftHandSide.isAST()) {
            if (head.isBuiltInSymbol()) {
              IBuiltInSymbol symbol = (IBuiltInSymbol) head;
              IEvaluator eval = symbol.getEvaluator();
              if (eval instanceof ISetEvaluator) {
                return ((ISetEvaluator) eval).evaluateSet(leftHandSide, rightHandSide, S.Set, engine);
              }
            }
          } else if (leftHandSide.isBuiltInSymbol()) {
            IBuiltInSymbol symbol = (IBuiltInSymbol) leftHandSide;
            IEvaluator eval = symbol.getEvaluator();
            if (eval instanceof ISetValueEvaluator) {
              return ((ISetValueEvaluator) eval).evaluateSet(rightHandSide, false, engine);
            }
          }
          return createPatternMatcher(leftHandSide, rightHandSide, engine.isPackageMode(), engine);
        } catch (RuleCreationError rce) {
          // Cannot unset object `1`.
          Errors.printMessage(ast.topHead(), "usraw", F.list(leftHandSide), engine);
          return rightHandSide;
        }
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    private static IExpr createPatternMatcher(IExpr leftHandSide, IExpr rightHandSide,
        boolean packageMode, final EvalEngine engine) throws RuleCreationError {
      int[] flags = new int[] {IPatternMatcher.NOFLAG};
      IExpr temp = evalLHS(leftHandSide, flags, engine);
      return setDownRule(temp, leftHandSide, flags[0], rightHandSide, packageMode);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.SEQUENCEHOLD);
    }
  }


  /**
   * Whether the head of <code>lhs</code> evaluates to a number or a string: <code>n[p][1] = v</code>
   * where <code>n[p]</code> is <code>1</code> assigns to <code>1[1]</code>, and the tag
   * <code>Integer</code> of that is protected.
   */
  private static boolean isProtectedAtomHead(IExpr lhs, IExpr evaluatedHead) {
    return lhs.isAST() && (evaluatedHead.isNumber() || evaluatedHead.isString());
  }

  /** Whether <code>lhs</code> is <code>h /; test</code> with a symbol <code>h</code>. */
  private static boolean isConditionalSymbol(IExpr lhs) {
    return lhs.isCondition() && lhs.first().isSymbol() && !lhs.first().isBuiltInSymbol();
  }

  /**
   * The value of <code>h</code> for a definition <code>h /; test := value</code>: the value where
   * the test holds, and otherwise the value <code>h</code> had before, which a conditional
   * definition does not take away. A previous definition with the same test is replaced.
   */
  private static IExpr conditionalValue(ISymbol symbol, IExpr value, IExpr test) {
    IExpr previous = symbol.hasAssignedSymbolValue() ? symbol.assignedValue() : null;
    if (previous == null || previous.isNIL()
        || (previous.isCondition() && previous.second().equals(test))) {
      return F.Condition(value, test);
    }
    if (previous.isCondition()) {
      // two conditional values: the new one where its test holds, then the previous one
      return F.Condition(F.If(F.TrueQ(test), value, previous.first()),
          F.Or(test, previous.second()));
    }
    // a value without a condition is what remains where the test does not hold
    return F.If(F.TrueQ(test), value, previous);
  }

  /**
   *
   *
   * <pre>
   * SetDelayed(expr, value)
   *
   * expr := value
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * assigns <code>value</code> to <code>expr</code>, without evaluating <code>value</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>SetDelayed</code> is like <code>Set</code>, except it has attribute <code>HoldAll
   * </code>, thus it does not evaluate the right-hand side immediately, but evaluates it when
   * needed.<br>
   *
   * <pre>
   * &gt;&gt; Attributes(SetDelayed)
   * {HoldAll}
   *
   * &gt;&gt; a = 1
   * 1
   *
   * &gt;&gt; x := a
   * &gt;&gt; x
   * 1
   * </pre>
   *
   * <p>
   * Changing the value of <code>a</code> affects <code>x</code>:<br>
   *
   * <pre>
   * &gt;&gt; a = 2
   * 2
   *
   * &gt;&gt; x
   * 2
   * </pre>
   *
   * <p>
   * <code>Condition</code> (<code>/;</code>) can be used with <code>SetDelayed</code> to make an
   * assignment that only holds if a condition is satisfied:<br>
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
  private static final class SetDelayed extends AbstractFunctionEvaluator {

    // public final static SetDelayed CONST = new SetDelayed();

    @Override
    public IExpr evaluate(final IAST assignment, EvalEngine engine) {
      final IAST ast = withOneValue(assignment, 2);
      try {
        final IExpr leftHandSide = ast.arg1();
        IExpr spliced = spliceSequences(S.SetDelayed, leftHandSide, ast.arg2(), engine);
        if (spliced.isPresent()) {
          return spliced;
        }
        if (isConditionalSymbol(leftHandSide)) {
          // h /; test := v is h := v /; test, a value of h where the test holds
          return engine.evaluate(F.SetDelayed(leftHandSide.first(),
              conditionalValue((ISymbol) leftHandSide.first(), ast.arg2(), leftHandSide.second())));
        }
        IExpr head = engine.evaluate(leftHandSide.head());
        IExpr redispatched = assignToEvaluatedHead(S.SetDelayed, leftHandSide, leftHandSide.head(),
            head, ast.arg2(), engine);
        if (redispatched.isPresent()) {
          return redispatched;
        }
        if (head.isAssociation()) {
          head = S.Association;
        }
        if (isProtectedAtomHead(leftHandSide, head)) {
          // Tag `1` in `2` is Protected.
          Errors.printMessage(S.SetDelayed, "write",
              F.list(head.head(), ((IAST) leftHandSide).setAtCopy(0, head)), engine);
          return S.$Failed;
        }
        try {
          final IExpr rightHandSide = ast.arg2();
          if (!leftHandSide.isAST() && !leftHandSide.isSymbolOrPattern()) {
            // Cannot assign to raw object `1`.
            Errors.printMessage(S.SetDelayed, "setraw", F.list(leftHandSide), engine);
            return S.$Failed;
          }

          if (leftHandSide.isAST()) {
            if (head.isBuiltInSymbol()) {
              IBuiltInSymbol symbol = (IBuiltInSymbol) head;
              IEvaluator eval = symbol.getEvaluator();
              if (eval instanceof ISetEvaluator) {
                IExpr temp = ((ISetEvaluator) eval).evaluateSet(leftHandSide, rightHandSide,
                    S.SetDelayed, engine);
                if (temp.isPresent()) {
                  return temp;
                }
              }
            }
          } else if (leftHandSide.isBuiltInSymbol()) {
            IBuiltInSymbol symbol = (IBuiltInSymbol) leftHandSide;
            IEvaluator eval = symbol.getEvaluator();
            if (eval instanceof ISetValueEvaluator) {
              ((ISetValueEvaluator) eval).evaluateSet(rightHandSide, true, engine);
              return S.Null;
            }
          }
          // CPD-OFF Set and SetDelayed keep their own rule flags and messages
          createPatternMatcher(leftHandSide, rightHandSide, engine.isPackageMode(), engine);

          return S.Null;
        } catch (RuleCreationError rce) {
          // Cannot unset object `1`.
          Errors.printMessage(ast.topHead(), "usraw", F.list(leftHandSide), engine);
          return S.$Failed;
        }
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
      // CPD-ON
    }

    private static void createPatternMatcher(IExpr leftHandSide, IExpr rightHandSide,
        boolean packageMode, final EvalEngine engine) throws RuleCreationError {
      int[] flags = new int[] {IPatternMatcher.NOFLAG};
      IExpr temp = evalLHS(leftHandSide, flags, engine);
      setDelayedDownRule(temp, leftHandSide, flags[0], rightHandSide, packageMode);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }


  /**
   * <code>SetSystemOptions(name -> value)</code> - resets an internal system option.
   *
   * <p>
   * The only system options here are the ones {@link SystemOptions} reports, and none of them is
   * stored, so a known name is accepted and given back as it was written - the form a notebook
   * uses as a statement whose result is discarded. A name that is not a system option is
   * <code>SetSystemOptions::sysname</code> and the call stays unevaluated, which is what the
   * reference implementation does; it does not quietly answer <code>Null</code>.
   */
  private static final class SetSystemOptions extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        IAST rules = arg.isList() ? (IAST) arg : F.List(arg);
        for (int j = 1; j < rules.size(); j++) {
          IExpr rule = rules.get(j);
          if (!rule.isRuleAST()) {
            return F.NIL;
          }
          IExpr name = rule.first();
          if (!SystemOptions.isKnown(name)) {
            return Errors.printMessage(S.SetSystemOptions, "sysname", F.list(name), engine);
          }
        }
      }
      return ast.isAST1() ? ast.arg1() : ast.setAtCopy(0, S.List);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * <pre>
   * <code>Splice(list-of-elements)
   * </code>
   * </pre>
   * 
   * <p>
   * the <code>list-of-elements</code> will automatically be converted into a <code>Sequence</code>
   * of elements.
   * </p>
   * 
   * <pre>
   * <code>Splice(list-of-elements, head-pattern)
   * </code>
   * </pre>
   * 
   * <p>
   * the <code>list-of-elements</code> will automatically be converted into a <code>Sequence</code>
   * of elements, if the calling expression matches the <code>head-pattern</code>.
   * </p>
   * 
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; h(a, b, c, Splice({{1,1},{2,2}}, h), d, e) 
   * h(a,b,c,{1,1},{2,2},d,e)
   * </code>
   * </pre>
   */
  private static final class Splice extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST()) {
        IAST list = (IAST) arg1;
        IExpr headPattern = S.List;
        if (ast.isAST2()) {
          headPattern = ast.arg2();
        }
        IExpr peek = engine.getStackFrame(1);
        if (peek.isPresent() && peek.isAST()) {
          IExpr topHead = peek.head();
          if (headPattern.isFreeOfPatterns()) {
            if (topHead.equals(headPattern)) {
              if (list.size() == 1) {
                return S.Nothing;
              }
              return list.apply(S.Sequence);
            }
            return F.NIL;
          }

          IPatternMatcher matcher = engine.evalPatternMatcher(headPattern);
          if (matcher.test(topHead)) {
            if (topHead.size() == 1) {
              return S.Nothing;
            }
            return ((IAST) arg1).apply(S.Sequence);
          }
          return F.NIL;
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

  }

  private static final class SystemOptions extends AbstractFunctionEvaluator {

    /** The names this table answers for, which are the only ones that can be set. */
    private static final String[] KNOWN = {"DifferentiationOptions"};

    static boolean isKnown(IExpr name) {
      if (!name.isString() && !name.isSymbol()) {
        return false;
      }
      String str = name.toString();
      for (String known : KNOWN) {
        if (known.equals(str)) {
          return true;
        }
      }
      return false;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // stub implementation returning empty list
      if (ast.isAST1() && ast.arg1().isString()) {
        String str = ast.arg1().toString();
        if (str.equals("DifferentiationOptions")) {
          IAST list = F.List(S.Hold, S.HoldComplete, S.Less, S.LessEqual, S.Greater, S.GreaterEqual,
              S.Inequality, S.Unequal, S.Nand, S.Nor, S.Xor, S.Not, S.Element, S.Exists, S.ForAll,
              S.Implies, S.Positive, S.Negative, S.NonPositive, S.NonNegative, S.Replace,
              S.ReplaceAll, S.ReplaceRepeated);
          IAST excludedFunctions = F.Rule("ExcludedFunctions", list);
          return F.list(F.Rule("DifferentiationOptions", F.list(excludedFunctions)));
        }
      }
      return F.CEmptyList;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

  }

  /**
   * Heads which only stand for a notation. They are shared built-in symbols, so a definition for
   * one of them is never stored on the head: it becomes an up-value of the variable in the first
   * argument, which belongs to the context of the engine that makes the assignment.
   */
  private static final java.util.Set<ISymbol> NOTATION_HEADS =
      java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

  static {
    java.util.Collections.addAll(NOTATION_HEADS, S.Subscript, S.Superscript, S.Subsuperscript,
        S.Underscript, S.Overscript, S.Underoverscript, S.SuperDagger, S.CirclePlus, S.CircleTimes,
        S.CircleDot, S.CenterDot, S.Wedge, S.Vee, S.Star, S.Diamond, S.PlusMinus, S.MinusPlus,
        S.Tilde, S.Del, S.Square, S.SmallCircle, S.Cap, S.Cup, S.Colon, S.Backslash, S.VerticalBar,
        S.DoubleVerticalBar, S.Therefore, S.Because, S.Congruent, S.OverBar, S.OverHat,
        S.OverTilde, S.OverDot, S.OverVector, S.UnderBar, S.SubPlus, S.SubMinus, S.SubStar,
        S.SuperPlus, S.SuperMinus, S.AngleBracket, S.Bra, S.Ket);
  }

  /**
   * Test if <code>symbol</code> is a built-in head which only stands for a notation, like
   * <code>PlusMinus</code>.
   */
  public static boolean isNotationHead(ISymbol symbol) {
    return NOTATION_HEADS.contains(symbol);
  }

  /**
   * The symbol which carries the definitions of a notation: for <code>Subscript(x, 1)</code> and
   * for <code>Subscript(x, 1)[args]</code> the variable <code>x</code>.
   *
   * @param expr a call or the left-hand-side of a definition
   * @return <code>null</code> if <code>expr</code> is not built on a notation head, or if its
   *         first argument names no symbol a rule can be attached to
   */
  public static ISymbol notationTag(IExpr expr) {
    while (expr.isCondition() || expr.isAST(S.HoldPattern, 2)) {
      expr = expr.first();
    }
    while (expr.isAST() && expr.head().isAST()) {
      expr = expr.head();
    }
    if (!expr.isAST() || expr.argSize() < 1 || !NOTATION_HEADS.contains(expr.head())) {
      return null;
    }
    IExpr base = expr.first();
    if (base instanceof IPatternObject) {
      return null;
    }
    ISymbol tag = base.isSymbol() ? (ISymbol) base : base.isAST() ? base.topHead() : null;
    return tag == null || tag.hasProtectedAttribute() ? null : tag;
  }

  /**
   * The symbol which carries an N-value: for <code>N(x)</code> and <code>N(x, precision)</code> the
   * symbol <code>x</code>, for <code>N(f(...))</code> the head <code>f</code>.
   *
   * @param expr the left-hand-side of a definition
   * @return <code>null</code> if <code>expr</code> is no N-value, or if its argument names no
   *         symbol a rule can be attached to
   */
  private static ISymbol nValueTag(IExpr expr) {
    if (!expr.isAST(S.N, 2) && !expr.isAST(S.N, 3)) {
      return null;
    }
    IExpr base = expr.first();
    if (base instanceof IPatternObject) {
      return null;
    }
    return base.isSymbol() ? (ISymbol) base : base.isAST() ? base.topHead() : null;
  }

  /**
   * Store <code>N(x) = value</code> as an N-value of <code>tag</code>, which is kept with its
   * up-values.
   *
   * @return <code>false</code> if the tag is Protected
   */
  private static boolean putNValue(ISymbol tag, int flags, IExpr evaledLHS, IExpr originalLHS,
      IExpr rightHandSide, ISymbol setSymbol) {
    if (tag.hasProtectedAttribute()) {
      // Tag `1` in `2` is Protected.
      Errors.printMessage(setSymbol, "write", F.list(tag, originalLHS), EvalEngine.get());
      return false;
    }
    tag.putUpRule(flags, false, RulesData.storedNValue((IAST) evaledLHS), rightHandSide);
    return true;
  }

  /**
   * The symbol which carries a <code>Format[f[...]] := ...</code> or
   * <code>MakeBoxes[f[...], form] := ...</code> definition: <code>f</code>, or for an argument whose
   * own head is protected, such as <code>pref_. * f[...]</code>, the first head inside it which is
   * not. Both heads are protected, and a package that defines how its objects look - FeynCalc does
   * it for hundreds of them - lost every one of those statements, each with an exception.
   *
   * @return <code>null</code> if <code>lhs</code> is not such a definition
   */
  private static ISymbol formatTag(IExpr lhs) {
    while (lhs.isCondition() || lhs.isAST(S.HoldPattern, 2)) {
      lhs = lhs.first();
    }
    if (!lhs.isAST() || lhs.argSize() < 1 || (!lhs.isAST(S.Format) && !lhs.isAST(S.MakeBoxes))) {
      return null;
    }
    return firstUnprotectedHead(lhs.first());
  }

  /**
   * <code>f'</code> or <code>f'[x_]</code> for a function <code>f</code> of the user? Its rule can
   * only match the <code>f</code> of the engine which made it, and leaves the built-in functions
   * alone.
   */
  private static boolean isUserDerivative(IExpr lhs) {
    while (lhs.isCondition() || lhs.isAST(S.HoldPattern, 2) || lhs.isAST(S.Verbatim, 2)) {
      lhs = lhs.first();
    }
    while (lhs.isAST() && lhs.head().isAST() && !lhs.head().isAST(S.Derivative)) {
      // f'[x_]: go on with the operator f'
      lhs = lhs.head();
    }
    if (lhs.isAST1() && lhs.head().isAST(S.Derivative) && lhs.first().isSymbol()) {
      ISymbol function = (ISymbol) lhs.first();
      return !function.isBuiltInSymbol() && !function.hasProtectedAttribute();
    }
    return false;
  }

  /** <code>D</code> has to leave a definition like <code>Sin' = Tan</code> out. */
  private static void noteDerivativeDefinition(ISymbol lhsSymbol, IExpr lhs) {
    if (lhsSymbol == S.Derivative && !isUserDerivative(lhs)) {
      org.matheclipse.core.reflection.system.Derivative.setBuiltinRulesChanged();
    }
  }

  /**
   * Would a value assigned to <code>symbol</code> reach all engines of the JVM? A <code>$</code>
   * symbol keeps its value in the engine.
   */
  private static boolean isLockedValue(ISymbol symbol, boolean packageMode) {
    return symbol.isLocked(packageMode) && !symbol.isDollarSymbol();
  }

  /**
   * An assignment to <code>Options(f)</code> or <code>Default(f)</code> of a protected symbol
   * <code>f</code>: the message <code>Set::write</code> (or <code>SetDelayed::write</code>), and
   * like every refused assignment the right-hand side for <code>Set</code> and
   * <code>$Failed</code> for <code>SetDelayed</code>.
   */
  private static IExpr protectedTag(ISymbol symbol, IExpr leftHandSide, IExpr rightHandSide,
      IBuiltInSymbol builtinSymbol, EvalEngine engine) {
    // Tag `1` in `2` is Protected.
    Errors.printMessage(builtinSymbol, "write", F.list(symbol, leftHandSide), engine);
    if (builtinSymbol == S.SetDelayed) {
      return S.$Failed;
    }
    return engine.evaluate(rightHandSide);
  }

  /**
   * The message for a definition which {@link #isProtectedDefinition(ISymbol, IExpr, boolean)}
   * refuses: a value of a symbol names the symbol, a rule names its tag and left-hand side.
   */
  private static void protectedDefinitionMessage(ISymbol setSymbol, ISymbol lhsSymbol,
      IExpr evaledLHS) {
    if (evaledLHS.isSymbol()) {
      // Symbol `1` is Protected.
      Errors.printMessage(setSymbol, "wrsym", F.list(lhsSymbol), EvalEngine.get());
    } else {
      // Tag `1` in `2` is Protected.
      Errors.printMessage(setSymbol, "write", F.list(lhsSymbol, evaledLHS), EvalEngine.get());
    }
  }

  /**
   * Test if <code>Set</code> or <code>SetDelayed</code> may not give <code>lhsSymbol</code> the
   * definition for <code>evaledLHS</code>: a value if <code>evaledLHS</code> is the symbol itself,
   * else a rule.
   */
  private static boolean isProtectedDefinition(ISymbol lhsSymbol, IExpr evaledLHS,
      boolean packageMode) {
    if (evaledLHS.isSymbol()) {
      return lhsSymbol.hasProtectedValue() || isLockedValue(lhsSymbol, packageMode);
    }
    return lhsSymbol.hasProtectedAttribute();
  }

  /**
   * The first head of <code>expr</code> which may carry a definition: a symbol of the user (or a
   * package) before a built-in one, so <code>pref_. * f[...]</code> is kept with <code>f</code>,
   * not with <code>Times</code>. Pattern names are no heads.
   *
   * @return <code>null</code> if there is no such head
   */
  public static ISymbol firstUnprotectedHead(IExpr expr) {
    ISymbol tag = firstHead(expr, true);
    return tag != null ? tag : firstHead(expr, false);
  }

  private static boolean isTagCandidate(IExpr expr, boolean userOnly) {
    return expr.isSymbol() && !((ISymbol) expr).hasProtectedAttribute()
        && !(userOnly && expr.isBuiltInSymbol());
  }

  private static ISymbol firstHead(IExpr expr, boolean userOnly) {
    while (expr.isCondition() || expr.isAST(S.HoldPattern, 2) || expr.isAST(S.Verbatim, 2)
        || expr.isAST(S.Optional) || expr.isAST(S.PatternTest, 3)) {
      expr = expr.first();
    }
    if (expr.isAST(S.Pattern, 3)) {
      // the name of a pattern is no head: x : f[...] is looked up by f
      expr = expr.second();
      while (expr.isCondition() || expr.isAST(S.HoldPattern, 2)) {
        expr = expr.first();
      }
    }
    if (expr instanceof org.matheclipse.core.expression.PatternNested) {
      // y : f[...] is looked up by f
      return firstHead(((org.matheclipse.core.expression.PatternNested) expr).getPatternExpr(),
          userOnly);
    }
    if (expr instanceof IPatternObject) {
      // x_f stands for an f[...] expression
      IExpr headTest = ((IPatternObject) expr).getHeadTest();
      return headTest != null && isTagCandidate(headTest, userOnly) ? (ISymbol) headTest : null;
    }
    if (expr.isAST(S.Blank) || expr.isAST(S.BlankSequence) || expr.isAST(S.BlankNullSequence)) {
      return expr.isAST1() && isTagCandidate(expr.first(), userOnly) ? (ISymbol) expr.first()
          : null;
    }
    if (expr.isSymbol()) {
      return isTagCandidate(expr, userOnly) ? (ISymbol) expr : null;
    }
    if (!expr.isAST()) {
      return null;
    }
    ISymbol head = expr.topHead();
    if (head != null && isTagCandidate(head, userOnly)) {
      return head;
    }
    for (IExpr arg : (IAST) expr) {
      ISymbol tag = firstHead(arg, userOnly);
      if (tag != null) {
        return tag;
      }
    }
    return null;
  }

  private static IExpr setDownRule(IExpr evaledLHS, IExpr originalLHS, int flags,
      IExpr rightHandSide, boolean packageMode) {
    ISymbol nValueTag = nValueTag(evaledLHS);
    if (nValueTag != null) {
      putNValue(nValueTag, flags | IPatternMatcher.TAGSET, evaledLHS, originalLHS, rightHandSide,
          S.Set);
      return rightHandSide;
    }
    ISymbol formatTag = formatTag(evaledLHS);
    if (formatTag != null) {
      formatTag.putUpRule(flags | IPatternMatcher.TAGSET, false, (IAST) evaledLHS, rightHandSide);
      return rightHandSide;
    }
    ISymbol notationTag = notationTag(evaledLHS);
    if (notationTag != null) {
      notationTag.putUpRule(flags | IPatternMatcher.TAGSET, false, (IAST) evaledLHS, rightHandSide);
      return rightHandSide;
    }
    ISymbol lhsSymbol = getLookupReferenceName(evaledLHS);
    if (lhsSymbol == null) {
      // `1` does not contain a symbol to attach a rule to.
      Errors.printMessage(S.Set, "nosym", F.list(originalLHS), EvalEngine.get());
      return rightHandSide;
    }
    if (isProtectedDefinition(lhsSymbol, evaledLHS, packageMode)) {
      protectedDefinitionMessage(S.Set, lhsSymbol, evaledLHS);
      return rightHandSide;
    }
    noteDerivativeDefinition(lhsSymbol, evaledLHS);
    if (originalLHS.isAST()) {
      if (evaledLHS instanceof IPatternObject) {
        // CPD-OFF Set and SetDelayed keep their own rule flags and messages
        lhsSymbol.putDownRule(flags | IPatternMatcher.SET, false, (IPatternObject) evaledLHS,
            rightHandSide, packageMode);
      } else {
        if (evaledLHS.isAST()) {
          originalLHS = evaledLHS;
        } else if (!originalLHS.isAST()) {
          originalLHS = F.HoldPattern(originalLHS);
        }

        if (evaledLHS.isSymbol()) {
          ((ISymbol) evaledLHS).assignValue(rightHandSide, true);
        } else {
          lhsSymbol.putDownRule(IPatternMatcher.SET, false, (IAST) originalLHS, rightHandSide,
          // CPD-ON
              packageMode);
        }


      }
      return rightHandSide;
    }

    if (evaledLHS.isSymbol()) {
      lhsSymbol = (ISymbol) evaledLHS;
      if (lhsSymbol.hasProtectedValue()) {
        // Symbol `1` is Protected.
        Errors.printMessage(S.Set, "wrsym", F.list(lhsSymbol), EvalEngine.get());
        return rightHandSide;
      }
      lhsSymbol.assignValue(rightHandSide, false);
      return rightHandSide;
    }

    throw new RuleCreationError(originalLHS);
  }

  // private static ISymbol determineRuleTag(IExpr leftHandSide) {
  // while (leftHandSide.isCondition()) {
  // if (leftHandSide.first().isAST()) {
  // leftHandSide = leftHandSide.first();
  // continue;
  // }
  // break;
  // }
  // if (leftHandSide.isSymbol()) {
  // return (ISymbol) leftHandSide;
  // }
  // return leftHandSide.topHead();
  // }

  private static void setDelayedDownRule(IExpr evaledLHS, IExpr originalLHS, int flags,
      IExpr rightHandSide, boolean packageMode) {
    ISymbol nValueTag = nValueTag(evaledLHS);
    if (nValueTag != null) {
      if (!putNValue(nValueTag, flags | IPatternMatcher.TAGSET_DELAYED, evaledLHS, originalLHS,
          rightHandSide, S.SetDelayed)) {
        throw new FailedException();
      }
      return;
    }
    ISymbol formatTag = formatTag(evaledLHS);
    if (formatTag != null) {
      formatTag.putUpRule(flags | IPatternMatcher.TAGSET_DELAYED, false, (IAST) evaledLHS,
          rightHandSide);
      return;
    }
    ISymbol notationTag = notationTag(evaledLHS);
    if (notationTag != null) {
      notationTag.putUpRule(flags | IPatternMatcher.TAGSET_DELAYED, false, (IAST) evaledLHS,
          rightHandSide);
      return;
    }
    ISymbol lhsSymbol = getLookupReferenceName(evaledLHS);
    if (lhsSymbol == null) {
      // `1` does not contain a symbol to attach a rule to.
      Errors.printMessage(S.SetDelayed, "nosym", F.list(originalLHS), EvalEngine.get());
      throw new FailedException();
    }
    if (isProtectedDefinition(lhsSymbol, evaledLHS, packageMode)) {
      protectedDefinitionMessage(S.SetDelayed, lhsSymbol, evaledLHS);
      throw new FailedException();
    }
    noteDerivativeDefinition(lhsSymbol, evaledLHS);
    // if (evaledLHS.isAST()) {
    if (evaledLHS instanceof IPatternObject) {
      // CPD-OFF Set and SetDelayed keep their own rule flags and messages
      lhsSymbol.putDownRule(flags | IPatternMatcher.SET_DELAYED, false, (IPatternObject) evaledLHS,
          rightHandSide, packageMode);
    } else {
      if (evaledLHS.isAST()) {
        originalLHS = evaledLHS;
      } else if (!originalLHS.isAST()) {
        originalLHS = F.HoldPattern(originalLHS);
      }

      if (evaledLHS.isSymbol()) {
        ISymbol symbol = (ISymbol) evaledLHS;
        symbol.assignValue(ConditionalOwnValues.merge(symbol, rightHandSide), true);
      } else {
        lhsSymbol.putDownRule(flags | IPatternMatcher.SET_DELAYED, false, (IAST) originalLHS,
        // CPD-ON
            rightHandSide, packageMode);
      }
    }
    return;
    // }
    // if (evaledLHS.isSymbol()) {
    // lhsSymbol = (ISymbol) evaledLHS;
    // if (lhsSymbol.hasProtectedAttribute()) {
    // // Symbol `1` is Protected.
    // Errors.printMessage(S.SetDelayed, "wrsym", F.list(lhsSymbol), EvalEngine.get());
    // throw new FailedException();
    // }
    // ((ISymbol) evaledLHS).assignValue(rightHandSide, true);
    // return;
    // }
    // throw new RuleCreationError(evaledLHS);
  }

  private static class TagSet extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST assignment, EvalEngine engine) {
      try {
        IExpr arg1 = assignment.arg1();
        // the parser creates TagSet(tag, Unset(lhs)) for the input `tag /: lhs =.`
        if (assignment.isAST2() && arg1.isSymbol() && assignment.arg2().isAST(S.Unset, 2)) {
          return TagUnset.tagUnset((ISymbol) arg1, assignment.arg2().first(), engine);
        }
        final IAST ast = withOneValue(assignment, 3);
        if (arg1.isSymbol()) {
          final ISymbol symbol = (ISymbol) arg1;
          final IExpr leftHandSide = ast.arg2();
          IExpr rightHandSide = ast.arg3();
          if (isDefinitionOfTag(symbol, leftHandSide)) {
            // f /: f(x_) = rhs and x /: x = rhs are the definitions without the tag; the
            // right-hand-side is evaluated there, once
            return engine.evaluate(F.Set(leftHandSide, rightHandSide));
          }
          try {
            rightHandSide = engine.evaluate(rightHandSide);
          } catch (final ConditionException e) {
          } catch (final ReturnException e) {
            rightHandSide = e.getValue();
          }
          final boolean notationUpValue = isNotationUpValue(symbol, leftHandSide);
          if (!notationUpValue && symbol.hasProtectedAttribute()) {
            // Tag `1` in `2` is Protected.
            Errors.printMessage(S.TagSet, "write", F.list(symbol, leftHandSide), EvalEngine.get());
            throw new FailedException();
          }

          if (leftHandSide.isList()) {
            // thread over lists
            try {
              rightHandSide = engine.evaluate(rightHandSide);
            } catch (final ReturnException e) {
              rightHandSide = e.getValue();
            }
            IExpr temp = engine.threadASTListArgs(F.TagSet(symbol, leftHandSide, rightHandSide),
                S.TagSet, "tdlen");
            if (temp.isPresent()) {
              return engine.evaluate(temp);
            }
          }
          try {
            Object[] result = createPatternMatcher(symbol,
                notationUpValue ? engine.notationRulesSymbol(symbol) : symbol, leftHandSide,
                rightHandSide, false, S.TagSet, engine);
            return (IExpr) result[1];
          } catch (final ValidateException ve) {
            Errors.printMessage(ast.topHead(), ve, engine);
            return rightHandSide;
          }
        } else {
          // Argument `1` at position `2` is expected to be a symbol.
          Errors.printMessage(S.TagSet, "sym", F.list(arg1, F.C1), EvalEngine.get());
        }
        return F.NIL;
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    /**
     * Define an <code>UpValues</code> rule for <code>
     * TagSet(tagSetSymbol, leftHandSide, rightHandSide)</code> or <code>
     * TagSetDelayed(tagSetSymbol, leftHandSide, rightHandSide)</code>.
     *
     * @param tagSetSymbol
     * @param leftHandSide
     * @param rightHandSide
     * @param packageMode
     * @param engine
     * @return
     * @throws RuleCreationError
     */
    protected static Object[] createPatternMatcher(ISymbol tagSetSymbol, IExpr leftHandSide,
        IExpr rightHandSide, boolean packageMode, IBuiltInSymbol tagSymbol, EvalEngine engine)
        throws RuleCreationError {
      return createPatternMatcher(tagSetSymbol, tagSetSymbol, leftHandSide, rightHandSide,
          packageMode, tagSymbol, engine);
    }

    /**
     * Test if <code>tag /: lhs = rhs</code> defines an up-value for a protected notation head
     * <code>tag</code>, which is kept by {@link EvalEngine#notationRulesSymbol(ISymbol)}.
     */
    protected static boolean isNotationUpValue(ISymbol tag, IExpr leftHandSide) {
      return isNotationHead(tag) && tag.hasProtectedAttribute()
          && !isDefinitionOfTag(tag, leftHandSide);
    }

    /**
     * @param ruleSymbol the symbol which stores an up-value rule for <code>tagSetSymbol</code>
     */
    protected static Object[] createPatternMatcher(ISymbol tagSetSymbol, ISymbol ruleSymbol,
        IExpr leftHandSide, IExpr rightHandSide, boolean packageMode, IBuiltInSymbol tagSymbol,
        EvalEngine engine) throws RuleCreationError {
      final Object[] result = new Object[2];

      int[] flags = new int[] {IPatternMatcher.NOFLAG};
      leftHandSide = evalLHS(leftHandSide, flags, engine);

      result[0] = null; // IPatternMatcher
      result[1] = rightHandSide;

      IAST lhsAST = Validate.checkASTTagRuleType(leftHandSide, S.TagSet);
      boolean found = false;
      boolean putDownRule = false;
      if (lhsAST.head().equals(tagSetSymbol)) {
        found = true;
      } else {
        if (lhsAST.isCondition() && lhsAST.first().isAST()) {
          if (lhsAST.first().head().equals(tagSetSymbol)) {
            putDownRule = true;
          } else {
            found = isTagAvailable(tagSetSymbol, (IAST) lhsAST.first());
          }
        } else {
          if (lhsAST.head().equals(tagSetSymbol)) {
            putDownRule = true;
          } else {
            found = isTagAvailable(tagSetSymbol, lhsAST);
          }
        }
      }
      if (putDownRule) {
        boolean pMode = packageMode;
        if (!packageMode && tagSetSymbol.hasProtectedAttribute()) {
          // Tag `1` in `2` is Protected.
          Errors.printMessage(tagSymbol.topHead(), "write", F.list(tagSetSymbol, leftHandSide),
              EvalEngine.get());
          throw new FailedException();
        }
        pMode = true;
        result[0] = tagSetSymbol.putDownRule(flags[0] | IPatternMatcher.SET, false, lhsAST,
            rightHandSide, pMode);
        return result;
      }
      if (found) {
        result[0] =
            ruleSymbol.putUpRule(flags[0] | (tagSymbol == S.TagSetDelayed //
                ? IPatternMatcher.TAGSET_DELAYED
                : IPatternMatcher.TAGSET), false, lhsAST, rightHandSide);
        return result;
      }
      if (!lhsAST.isFree(tagSetSymbol)) {
        // Cannot assign to raw object `1`.
        String str = Errors.getMessage("tagpos", F.list(tagSetSymbol, lhsAST), engine);
        throw new ArgumentTypeException(str);
      }
      // Tag `1` not found in `2`
      Errors.printMessage(tagSymbol, "tagnf", F.list(tagSetSymbol, lhsAST), engine);
      if (tagSymbol == S.TagSet) {
        // nothing is stored; the value of the assignment is its right-hand-side
        return result;
      }
      throw new FailedException();

    }

    /**
     * Whether the left-hand-side is the tag itself or has the tag as its head, possibly under a
     * condition: the rule is an own-value or a down-value of the tag then, no up-value.
     */
    protected static boolean isDefinitionOfTag(ISymbol tag, IExpr leftHandSide) {
      IExpr lhs = leftHandSide;
      while (lhs.isCondition() || lhs.isAST(S.HoldPattern, 2)) {
        lhs = lhs.first();
      }
      return lhs.equals(tag) || (lhs.isAST() && lhs.head().equals(tag));
    }

    private static boolean isTagAvailable(ISymbol tagSetSymbol, IAST lhsAST) {
      for (int i = 1; i < lhsAST.size(); i++) {
        if (argumentHasTag(lhsAST.get(i), tagSetSymbol, 0)) {
          return true;
        }
      }
      return false;
    }

    /**
     * Does this argument of the left hand side mention the tag at its head?
     *
     * <p>
     * A pattern may be written around what it matches, and the tag is then inside it:
     * <code>UObject /: MakeBoxes[object : UObject[…], form : StandardForm | TraditionalForm] :=
     * …</code> tags <code>UObject</code>, which stands under a <code>Pattern</code>. The wrappers
     * looked through are the ones that leave what is matched in place - a name, a test, a
     * condition, <code>HoldPattern</code>, <code>Verbatim</code>, an optional value, and the two
     * length preferences.
     *
     * @param depth guards against a pattern that wraps itself
     */
    private static boolean argumentHasTag(IExpr arg, ISymbol tagSetSymbol, int depth) {
      if (depth > 16) {
        return false;
      }
      if (arg.equals(tagSetSymbol) || arg.topHead().equals(tagSetSymbol)) {
        return true;
      }
      if (arg instanceof IPatternObject) {
        IPatternObject pObject = (IPatternObject) arg;
        if (tagSetSymbol.equals(pObject.getHeadTest())) {
          return true;
        }
        if (arg instanceof PatternNested) {
          // x : expr - the tag may be the head of what x has to match
          IExpr patternExpr = ((PatternNested) arg).getPatternExpr();
          return patternExpr != null && argumentHasTag(patternExpr, tagSetSymbol, depth + 1);
        }
        return false;
      }
      if (arg.isAST()) {
        IAST ast = (IAST) arg;
        if (ast.isAST(S.Pattern, 3) || ast.isAST(S.PatternTest, 3) || ast.isAST(S.Condition, 3)
            || ast.isAST(S.Optional, 3)) {
          return argumentHasTag(ast.arg2(), tagSetSymbol, depth + 1)
              || argumentHasTag(ast.arg1(), tagSetSymbol, depth + 1);
        }
        if (ast.isAST(S.HoldPattern, 2) || ast.isAST(S.Literal, 2) || ast.isAST(S.Verbatim, 2)
            || ast.isAST(S.Longest, 2) || ast.isAST(S.Shortest, 2) || ast.isAST(S.Optional, 2)
            || ast.isAST(S.Repeated, 2) || ast.isAST(S.RepeatedNull, 2)) {
          return argumentHasTag(ast.arg1(), tagSetSymbol, depth + 1);
        }
      }
      return false;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }

  /**
   * <pre>
   * <code>TagUnset(f, lhs)
   *
   * f /: lhs =.
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * removes the rule for <code>lhs</code> which is associated with the tag symbol <code>f</code>.
   * </p>
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; f /: g(f, x_) = x^2
   * &gt;&gt; f /: g(f, x_) =.
   * &gt;&gt; UpValues(f)
   * {}
   * </code>
   * </pre>
   */
  private static final class TagUnset extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        if (arg1.isSymbol()) {
          return tagUnset((ISymbol) arg1, ast.arg2(), engine);
        }
        // Argument `1` at position `2` is expected to be a symbol.
        Errors.printMessage(S.TagUnset, "sym", F.list(arg1, F.C1), engine);
        return F.NIL;
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    /**
     * Remove the rule for <code>leftHandSide</code> from the down-values or up-values of
     * <code>tagSymbol</code>, depending on where the tag occurs in the left-hand-side.
     *
     * @return {@link S#Null} if a rule was removed, {@link S#$Failed} otherwise
     */
    static IExpr tagUnset(ISymbol tagSymbol, IExpr leftHandSide, EvalEngine engine) {
      final boolean packageMode = engine.isPackageMode();
      if (!packageMode && tagSymbol.hasProtectedAttribute()) {
        // Tag `1` in `2` is Protected.
        Errors.printMessage(S.TagUnset, "write", F.list(tagSymbol, leftHandSide), engine);
        return S.$Failed;
      }
      try {
        IExpr lhs = leftHandSide;
        if (lhs.isAST()) {
          lhs = engine.evalHoldPattern((IAST) lhs);
        }
        IAST lhsAST = Validate.checkASTTagRuleType(lhs, S.TagUnset);
        // classify the left-hand-side exactly like TagSet.createPatternMatcher() does, so that
        // the rule is searched where TagSet stored it
        boolean removed;
        if (lhsAST.head().equals(tagSymbol)) {
          // the tag as head: a down-value
          removed = tagSymbol.removeRule(IPatternMatcher.SET, false, lhsAST, packageMode);
        } else if (lhsAST.isCondition() && lhsAST.first().isAST()
            && lhsAST.first().head().equals(tagSymbol)) {
          removed = tagSymbol.removeRule(IPatternMatcher.SET, false, lhsAST, packageMode);
        } else if (TagSet.isTagAvailable(tagSymbol,
            (lhsAST.isCondition() && lhsAST.first().isAST()) ? (IAST) lhsAST.first() : lhsAST)) {
          removed = tagSymbol.removeRule(IPatternMatcher.TAGSET, false, lhsAST, packageMode);
        } else {
          // Tag `1` not found in `2`
          Errors.printMessage(S.TagUnset, "tagnf", F.list(tagSymbol, lhsAST), engine);
          return S.$Failed;
        }
        if (!removed) {
          // Assignment on `2` for `1` not found.
          Errors.printMessage(S.TagUnset, "norep", F.list(lhsAST, tagSymbol), engine);
          return S.$Failed;
        }
        return S.Null;
      } catch (final RuleCreationError rce) {
        // Cannot unset object `1`.
        Errors.printMessage(S.TagUnset, "usraw", F.list(leftHandSide), engine);
        return S.$Failed;
      } catch (final ValidateException ve) {
        Errors.printMessage(S.TagUnset, ve, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }

  private static final class TagSetDelayed extends TagSet {

    @Override
    public @AllowNIL IExpr evaluate(final IAST assignment, EvalEngine engine) {
      final IAST ast = withOneValue(assignment, 3);
      try {
        IExpr arg1 = ast.arg1();
        if (arg1.isSymbol()) {
          final ISymbol symbol = (ISymbol) arg1;
          final IExpr leftHandSide = ast.arg2();
          final IExpr rightHandSide = ast.arg3();
          final boolean notationUpValue = isNotationUpValue(symbol, leftHandSide);
          if (!notationUpValue && symbol.hasProtectedAttribute()) {
            // Tag `1` in `2` is Protected.
            Errors.printMessage(ast.topHead(), "write", F.list(symbol, leftHandSide),
                EvalEngine.get());
            throw new FailedException();
          }
          if (isDefinitionOfTag(symbol, leftHandSide)) {
            return engine.evaluate(F.SetDelayed(leftHandSide, rightHandSide));
          }
          try {
            createPatternMatcher(symbol,
                notationUpValue ? engine.notationRulesSymbol(symbol) : symbol, leftHandSide,
                rightHandSide, false, S.TagSetDelayed, engine);
            return S.Null;
          } catch (final ValidateException ve) {
            Errors.printMessage(ast.topHead(), ve, engine);
            throw new FailedException();
          }
        } else {
          // Argument `1` at position `2` is expected to be a symbol.
          Errors.printMessage(S.TagSetDelayed, "sym", F.list(arg1, F.C1), EvalEngine.get());
        }
        return F.NIL;
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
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
   * <code>Unique(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a unique symbol of the form <code>expr$...</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Unique(&quot;expr&quot;)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a unique symbol of the form <code>expr...</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Unique(xy)
   * xy$1
   *
   * &gt;&gt; Unique(&quot;a&quot;)
   * a1
   * </code>
   * </pre>
   */
  private static final class Unique extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.symbol(EvalEngine.uniqueName("$"), engine);
      }
      IExpr attributes = F.NIL;
      if (ast.isAST2()) {
        // the attributes are checked before any symbol is made
        attributes = engine.evaluate(ast.arg2());
        for (IExpr attribute : attributes.makeList()) {
          if (!attribute.isSymbol() || Attribute.of((ISymbol) attribute) == null) {
            // `1` is not a known attribute.
            return Errors.printMessage(S.Unique, "attnf", F.list(attribute), engine);
          }
        }
      }
      IExpr result = uniqueSymbols(ast.arg1(), engine);
      if (result.isNIL()) {
        return F.NIL;
      }
      if (ast.isAST2()) {
        for (IExpr symbol : result.makeList()) {
          engine.evaluate(F.SetAttributes(symbol, attributes));
        }
      }
      return result;
    }

    /**
     * A new symbol for a symbol or a string and, element by element, a list of new symbols for a
     * list of them.
     */
    private static @AllowNIL IExpr uniqueSymbols(IExpr expr, EvalEngine engine) {
      if (expr.isList()) {
        IAST list = (IAST) expr;
        IASTAppendable symbols = F.ListAlloc(list.size());
        // the symbols of a list share one number; a name which occurs again takes the next one
        final String number = EvalEngine.uniqueName("$");
        java.util.Set<String> names = new java.util.HashSet<String>();
        for (int i = 1; i < list.size(); i++) {
          IExpr arg = list.get(i);
          IExpr symbol = arg.isSymbol() && names.add(arg.toString())
              ? F.symbol(arg.toString() + number, engine)
              : uniqueSymbols(arg, engine);
          if (symbol.isNIL()) {
            return F.NIL;
          }
          symbols.append(symbol);
        }
        return symbols;
      }
      if (expr.isSymbol()) {
        final String varAppend = expr.toString() + EvalEngine.uniqueName("$");
        return F.symbol(varAppend, engine);
      }
      if (expr instanceof IStringX) {
        // TODO start counter by 1....
        final String varAppend = EvalEngine.uniqueName(expr.toString());
        return F.symbol(varAppend, engine);
      }
      if (expr.isAST()) {
        // Unique holds a symbol, but a name computed as Context(s) <> SymbolName(s) <> "$" is
        // evaluated first
        IExpr evaluated = engine.evaluate(expr);
        if (!evaluated.equals(expr)) {
          return uniqueSymbols(evaluated, engine);
        }
      }
      // `1` is not a symbol or a valid symbol name.
      return Errors.printMessage(S.Unique, "usym", F.list(expr), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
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
   * Unset(expr)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * expr =.
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * removes any definitions belonging to the left-hand-side <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 2
   * 2
   *
   * &gt;&gt; a =.
   *
   * &gt;&gt; a
   * a
   * </pre>
   *
   * <p>
   * Unsetting an already unset or never defined variable will not change anything:
   *
   * <pre>
   * &gt;&gt; a =.
   *
   * &gt;&gt; b =.
   * </pre>
   *
   * <p>
   * <code>Unset</code> can unset particular function values. It will print a message if no
   * corresponding rule is found.
   *
   * <pre>
   * &gt;&gt; f[x_) =.
   * Assignment not found for: f(x_)
   *
   * &gt;&gt; f(x_) := x ^ 2
   *
   * &gt;&gt; f(3)
   * 9
   *
   * &gt;&gt; f(x_) =.
   *
   * &gt;&gt; f(3)
   * f(3)
   * </pre>
   */
  private static final class Unset extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        final IExpr leftHandSide = ast.arg1();
        try {
          if (leftHandSide.isList()) {
            // thread over lists
            IExpr temp = engine.threadASTListArgs(F.Unset(leftHandSide), S.Unset, "tdlen");
            if (temp.isPresent()) {
              return engine.evaluate(temp);
            }
            return F.NIL;
          }

          final ISymbol nValueTag = nValueTag(leftHandSide);
          if (nValueTag != null) {
            // an N-value is stored with the up-values of its tag
            IExpr lhs = engine.evalHoldPattern((IAST) leftHandSide);
            lhs = lhs.isAST() ? RulesData.storedNValue((IAST) lhs) : lhs;
            if (!nValueTag.removeRule(IPatternMatcher.TAGSET, false, lhs, engine.isPackageMode())) {
              printAssignmentNotFound(nValueTag, leftHandSide);
            }
            return S.Null;
          }
          final ISymbol notationTag = notationTag(leftHandSide);
          if (notationTag != null) {
            // the rule was stored as an up-value of the variable the notation is written for
            IExpr lhs = engine.evalHoldPattern((IAST) leftHandSide);
            if (!notationTag.removeRule(IPatternMatcher.TAGSET, false, lhs, engine.isPackageMode())) {
              printAssignmentNotFound(notationTag, leftHandSide);
            }
            return S.Null;
          }
          if (leftHandSide.isAST() && leftHandSide.head().isBuiltInSymbol()
              && ((IBuiltInSymbol) leftHandSide.head()).getEvaluator() instanceof ISetEvaluator) {
            // a built-in which took the assignment itself removes it, like ValueFunction[x] =.
            IExpr unset = ((ISetEvaluator) ((IBuiltInSymbol) leftHandSide.head()).getEvaluator())
                .evaluateUnset(leftHandSide, engine);
            if (unset.isPresent()) {
              return unset;
            }
          }
          if (leftHandSide.isAST()) {
            final ISymbol lhsSymbol = getLookupReferenceName(leftHandSide);
            if (lhsSymbol == null) {
              // `1` does not contain a symbol to attach a rule to.
              Errors.printMessage(S.Unset, "nosym", F.list(leftHandSide), EvalEngine.get());
              throw new FailedException();
            }
            if (lhsSymbol.hasProtectedAttribute()) {
              // Symbol `1` is Protected.
              Errors.printMessage(S.Unset, "wrsym", F.list(lhsSymbol), EvalEngine.get());
              throw new FailedException();
            }
          }
          if (leftHandSide.isBuiltInSymbol()
              && ((IBuiltInSymbol) leftHandSide).getEvaluator() instanceof ISetValueEvaluator
              && ((IBuiltInSymbol) leftHandSide).isDollarSymbol()) {
            // An assignable $ symbol such as $GeoLocation keeps its value in the engine, where Set
            // put it through ISetValueEvaluator; dropping it there brings back the symbol's default.
            engine.setDollarValue((IBuiltInSymbol) leftHandSide, null);
            return S.Null;
          }
          if (leftHandSide.isSymbol()) {
            final ISymbol lhsSymbol = (ISymbol) leftHandSide;
            if (lhsSymbol.hasProtectedValue()) {
              // Symbol `1` is Protected.
              Errors.printMessage(ast.topHead(), "wrsym", F.list(lhsSymbol), EvalEngine.get());
              throw new FailedException();
            }
          }

          if (unsetAssociationKey(leftHandSide, engine)) {
            return S.Null;
          }
          // CPD-OFF Set and SetDelayed keep their own rule flags and messages
          removePatternMatcher(leftHandSide, engine.isPackageMode(), engine);
          return S.Null;
        } catch (RuleCreationError rce) {
          // Cannot unset object `1`.
          Errors.printMessage(ast.topHead(), "usraw", F.list(leftHandSide), engine);
          return S.$Failed;
        }
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
    // CPD-ON

    /**
     * <code>a[key] =.</code> where <code>a</code> holds an association removes <code>key</code>
     * from it.
     *
     * <p>
     * Left to the general path, the head was evaluated first and the rule was looked for on
     * <code>Association</code> itself, so every such Unset said "Assignment ... not found" and kept
     * the key. The WLJS notebook drops cells, notifications and event handlers this way after
     * nearly every evaluation, and the associations only ever grew.
     *
     * @return <code>true</code> when a key was removed
     */
    private static boolean unsetAssociationKey(IExpr leftHandSide, EvalEngine engine) {
      if (!leftHandSide.isAST1() || !leftHandSide.head().isSymbol()) {
        return false;
      }
      ISymbol symbol = (ISymbol) leftHandSide.head();
      IExpr value = symbol.assignedValue();
      if (value == null || !value.isAssociation()) {
        return false;
      }
      IExpr key = engine.evaluate(((IAST) leftHandSide).arg1());
      IAssociation association = (IAssociation) value;
      if (!association.isKey(key)) {
        return false;
      }
      IAssociation smaller = association.copy();
      smaller.removeRule(key);
      symbol.assignValue(smaller, false);
      return true;
    }

    private static void removePatternMatcher(IExpr leftHandSide, boolean packageMode,
        EvalEngine engine) throws RuleCreationError {

      if (leftHandSide.isAST()) {
        leftHandSide = engine.evalHoldPattern((IAST) leftHandSide);
      }
      removeRule(leftHandSide, packageMode);
    }

    private static void removeRule(IExpr leftHandSide, boolean packageMode) {
      if (leftHandSide.isAST()) {
        final ISymbol lhsSymbol = ((IAST) leftHandSide).topHead();
        if (lhsSymbol == S.Derivative
            && org.matheclipse.core.reflection.system.Derivative.restoreBuiltinRule(leftHandSide)) {
          return;
        }
        if (!lhsSymbol.removeRule(IPatternMatcher.SET, false, leftHandSide, packageMode)) {
          printAssignmentNotFound(lhsSymbol, leftHandSide);
        }
        return;
      }
      if (leftHandSide.isSymbol()) {
        final ISymbol lhsSymbol = (ISymbol) leftHandSide;

        if (!lhsSymbol.removeRule(IPatternMatcher.SET, true, leftHandSide, packageMode)) {
          printAssignmentNotFound(lhsSymbol, leftHandSide);
        }
        return;
      }

      throw new RuleCreationError(leftHandSide);
    }

    private static void printAssignmentNotFound(final ISymbol lhsSymbol, final IExpr leftHandSide) {
      // Assignment on `2` for `1` not found.
      Errors.printMessage(S.Unset, "norep", F.List(leftHandSide, lhsSymbol));
      if (leftHandSide.isAST()) {
        // a rule which isn't there can't be removed: Unset gives $Failed
        throw new FailedException();
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * Attach an up rule to the symbol of each argument of <code>leftHandSide</code>, for
   * <code>UpSet</code> or <code>UpSetDelayed</code>.
   *
   * @param head <code>UpSet</code> or <code>UpSetDelayed</code>, which reports the messages
   * @param flag the flags of the rule
   * @param failOnProtected whether a protected symbol fails the assignment with
   *        <code>$Failed</code>; otherwise the remaining arguments are skipped after the message.
   *        The rules attached to the arguments before the protected one stay in place
   * @throws FailedException after a message, if no argument has a symbol to attach the rule to, or
   *         if an argument's symbol is protected and <code>failOnProtected</code> is set
   */
  private static void putUpRules(IBuiltInSymbol head, IExpr leftHandSide, IExpr rightHandSide,
      int flag, boolean failOnProtected, EvalEngine engine) {
    IAST lhsAST = Validate.checkASTUpRuleType(leftHandSide, head);
    // the arguments of lhs in lhs /; test get the rule
    IAST arguments = lhsAST;
    while (arguments.isCondition() && arguments.first().isAST()) {
      arguments = (IAST) arguments.first();
    }
    IPatternMatcher lastRule = null;
    for (int i = 1; i < arguments.size(); i++) {
      ISymbol lhsSymbol = getLookupReferenceName(arguments.get(i));
      if (lhsSymbol == null) {
        continue;
      }
      if (lhsSymbol.hasProtectedAttribute()) {
        // Tag `1` in `2` is Protected.
        Errors.printMessage(head, "write", F.list(lhsSymbol, leftHandSide), engine);
        if (failOnProtected) {
          throw new FailedException();
        }
        return;
      }
      lastRule = lhsSymbol.putUpRule(flag, false, lhsAST, rightHandSide);
    }
    if (lastRule == null) {
      // `1` does not contain a symbol to attach a rule to.
      Errors.printMessage(head, "nosym", F.list(lhsAST), engine);
      throw new FailedException();
    }
  }

  private static final class UpSet extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST assignment, EvalEngine engine) {
      final IAST ast = withOneValue(assignment, 2);
      try {
        final IExpr leftHandSide = ast.arg1();
        IExpr rightHandSide = ast.arg2();
        try {
          // a list on the left-hand side is no list of assignments: the rule {p, q} ^= {1, 2} is
          // attached to p and q
          if (!leftHandSide.isAST()) {
            if (leftHandSide.isSymbolOrPattern()) {
              // `1` does not contain a symbol to attach a rule to.
              Errors.printMessage(S.UpSet, "nosym", F.list(leftHandSide), engine);
            } else {
              // Cannot assign to raw object `1`.
              Errors.printMessage(S.UpSet, "setraw", F.list(leftHandSide), engine);
            }
            return evaluateRightHandSide(rightHandSide, engine);
          }
          return upSet(leftHandSide, rightHandSide, engine);
        } catch (final ValidateException ve) {
          Errors.printMessage(ast.topHead(), ve, engine);
          return F.NIL;
        }
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    /**
     * Attach the rule <code>leftHandSide ^= rightHandSide</code> to the symbols of the arguments
     * of <code>leftHandSide</code>, with the evaluated right-hand side.
     *
     * @return the evaluated right-hand side
     */
    private static IExpr upSet(IExpr leftHandSide, IExpr rightHandSide, EvalEngine engine)
        throws RuleCreationError {
      int[] flags = new int[] {IPatternMatcher.NOFLAG};
      leftHandSide = evalLHS(leftHandSide, flags, engine);
      rightHandSide = evaluateRightHandSide(rightHandSide, engine);
      // the assignment gives the right-hand side, also when a tag is protected or there is no
      // symbol to attach the rule to
      try {
        putUpRules(S.UpSet, leftHandSide, rightHandSide, flags[0] | IPatternMatcher.UPSET, false,
            engine);
      } catch (FailedException fe) {
        // the message is printed
      }
      return rightHandSide;
    }

    /**
     * The value of the right-hand side of an assignment: the value of a <code>Return(v)</code> is
     * <code>v</code>, and a failed condition leaves the right-hand side as it is.
     */
    private static IExpr evaluateRightHandSide(IExpr rightHandSide, EvalEngine engine) {
      try {
        return engine.evaluate(rightHandSide);
      } catch (final ConditionException e) {
        return rightHandSide;
      } catch (final ReturnException e) {
        return e.getValue();
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.SEQUENCEHOLD);
    }
  }

  private static final class UpSetDelayed extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST assignment, EvalEngine engine) {
      final IAST ast = withOneValue(assignment, 2);
      try {
        final IExpr leftHandSide = ast.arg1();
        final IExpr rightHandSide = ast.arg2();
        try {
          if (!leftHandSide.isAST()) {
            if (leftHandSide.isSymbolOrPattern()) {
              // `1` does not contain a symbol to attach a rule to.
              Errors.printMessage(S.UpSetDelayed, "nosym", F.list(leftHandSide), engine);
              return S.$Failed;
            }
            // Nonatomic expression expected at position `1` in `2`.
            return Errors.printPositionMessage(S.UpSetDelayed, "normal", ast, 1, engine);
          }

          upSetDelayed(leftHandSide, rightHandSide, engine);
          return S.Null;
        } catch (final ValidateException ve) {
          Errors.printMessage(ast.topHead(), ve, engine);
          return F.NIL;
        }
      } catch (FailedException fe) {
        // the assignment failed with a message; the rest of the input goes on
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    /**
     * Attach the rule <code>leftHandSide ^:= rightHandSide</code> to the symbols of the arguments
     * of <code>leftHandSide</code>.
     */
    private static void upSetDelayed(IExpr leftHandSide, IExpr rightHandSide, EvalEngine engine)
        throws RuleCreationError {
      int[] flags = new int[] {IPatternMatcher.NOFLAG};
      leftHandSide = evalLHS(leftHandSide, flags, engine);
      putUpRules(S.UpSetDelayed, leftHandSide, rightHandSide,
          flags[0] | IPatternMatcher.UPSET_DELAYED, true, engine);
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
   * <code>UpValues(symbol)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints the up-value rules associated with <code>symbol</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; u /: v(x_u) := {x}
   *
   * &gt;&gt; UpValues(u)
   * {HoldPattern(v(x_u)):&gt;{x}}
   * </code>
   * </pre>
   */
  private static final class UpValues extends AbstractCoreFunctionEvaluator
      implements ISetEvaluator {

    @Override
    public IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      return DefinitionFunctions.assignValues(leftHandSide, rightHandSide, builtinSymbol, engine,
          true);
    }


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // the name of a symbol; other text is no name and gets the message of a wrong argument
      IExpr named = DefinitionFunctions.symbolOfName(ast.arg1(), engine);
      if (named.isPresent()) {
        return engine.evaluate(F.unaryAST1(S.UpValues, named));
      }
      IExpr arg1 = Validate.checkSymbolType(ast, 1, engine);
      if (arg1.isPresent()) {
        ISymbol symbol = (ISymbol) arg1;
        RulesData rulesData = symbol.getRulesData();
        if (rulesData == null) {
          return F.CEmptyList;
        }
        return rulesData.upValues();
      }
      return F.NIL;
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

  private static IExpr evalLHS(IExpr leftHandSide, int[] flags, EvalEngine engine) {
    if (leftHandSide.isAST() && ((IAST) leftHandSide).hasNoFlag(Group.FLATTENED_OR_SORTED)) {
      if (leftHandSide.isHoldPatternOrLiteral()) {
        flags[0] = leftHandSide.isAST(S.HoldPattern, 2) ? IPatternMatcher.HOLDPATTERN
            : IPatternMatcher.LITERAL;
        return leftHandSide.first();
      }
      return engine.evalHoldPattern((IAST) leftHandSide);
    }
    return leftHandSide;
  }

  /**
   * Find the lookup name of the reference expression associated to <code>expr</code>, or
   * {@link F#NIL} if there is no such a reference.
   * <p>
   * In general, the lookup reference name coincides with the lookup name of the expression.
   * However, there are some exceptions:
   * <ul>
   * <li>Expressions with heads {@link S#Condition}, {@link S#HoldPattern} or {@link S#PatternTest}
   * are not considered reference expressions. The reference expression is the reference expression
   * of its first element.
   * <li>(named) {@link IPatternObject} expressions takes its lookup reference name from the pattern
   * they hold.
   * <li>{@link S#Verbatim} expressions pick the lookup reference name from the lookup name of the
   * expression they hold.
   * </ul>
   * 
   * @param expr
   * @return
   */
  private static ISymbol getLookupReferenceName(IExpr expr) {
    IExpr leftHandSide = getReferenceExpression(expr);
    if (leftHandSide == null) {
      leftHandSide = expr;
    }
    if (leftHandSide.isSymbol()) {
      return (ISymbol) leftHandSide;
    } else if (leftHandSide instanceof IPatternObject) {
      IPatternObject temp = (IPatternObject) leftHandSide;
      if (leftHandSide instanceof PatternNested) {
        return getLookupName(((PatternNested) leftHandSide).getPatternExpr());
      }
      return getLookupName(temp);
    } else if (leftHandSide.isAST(S.Verbatim, 2)) {
      return getLookupName(leftHandSide.first());
    } else if (leftHandSide.isFunctionID(ID.Condition, ID.HoldPattern, ID.PatternTest)
        && leftHandSide.argSize() >= 1) {
      // u_h?test takes the name from the pattern object, which is no reference expression
      return getLookupReferenceName(leftHandSide.first());
    }
    return leftHandSide.topHead();
  }

  private static ISymbol getLookupName(IExpr expr) {
    IExpr leftHandSide = getReferenceExpression(expr);
    if (leftHandSide == null) {
      leftHandSide = expr;
    }
    if (leftHandSide.isSymbol()) {
      return (ISymbol) leftHandSide;
    }
    if (leftHandSide instanceof IPatternObject) {
      IExpr headTest = ((IPatternObject) leftHandSide).getHeadTest();
      if (headTest != null && headTest.isSymbol()) {
        return (ISymbol) headTest;
      }
    }
    return null;
  }

  /**
   * The symbols of the current or the named context whose names match the string pattern
   * <code>patternStr</code>, like <code>"a*"</code> or <code>"Global`x@"</code>.
   */
  static java.util.List<ISymbol> getMatchedSymbols(String patternStr, EvalEngine engine) {
    java.util.List<ISymbol> result = new java.util.ArrayList<>();
    int lastTick = patternStr.lastIndexOf('`');
    org.matheclipse.core.expression.Context context;
    String symbolPattern;

    // Determine the context and the symbol pattern
    if (lastTick >= 0) {
      String contextName = patternStr.substring(0, lastTick + 1);
      symbolPattern = patternStr.substring(lastTick + 1);
      if (contextName.equals("`")) {
        context = engine.getContext();
      } else {
        context = engine.getContextPath().getContextMap().get(contextName);
      }
      if (context == null) {
        return result; // Context not found, matches nothing
      }
    } else {
      context = engine.getContext();
      symbolPattern = patternStr;
    }

    if (context == org.matheclipse.core.expression.Context.DUMMY //
        || context == org.matheclipse.core.expression.Context.SYSTEM//
        || context == org.matheclipse.core.expression.Context.RUBI) {
      // Predefined contexts do not contain user-defined symbols
      return result;
    }

    // Convert MMA pattern string to Java Regex
    StringBuilder regex = new StringBuilder("^");
    for (int i = 0; i < symbolPattern.length(); i++) {
      char c = symbolPattern.charAt(i);
      if (c == '*') {
        regex.append(".*"); // zero or more characters
      } else if (c == '@') {
        regex.append("[^A-Z]+"); // one or more characters, excluding uppercase letters
      } else if ("[](){}.+?$^|\\".indexOf(c) != -1) {
        regex.append("\\").append(c); // escape regex meta-characters
      } else {
        regex.append(c);
      }
    }
    regex.append("$");
    java.util.regex.Pattern p = java.util.regex.Pattern.compile(regex.toString());

    // Iterate context symbols and collect matches
    for (Map.Entry<String, ISymbol> entry : context.entrySet()) {
      if (p.matcher(entry.getKey()).matches()) {
        result.add(entry.getValue());
      }
    }
    return result;
  }

  private static ISymbol getReferenceExpression(IExpr leftHandSide) {
    if (leftHandSide.isSymbol()) {
      return (ISymbol) leftHandSide;
    }
    if (leftHandSide instanceof PatternNested) {
      // a : f(x_) under a condition: the rule belongs to f
      return getReferenceExpression(((PatternNested) leftHandSide).getPatternExpr());
    }
    if (leftHandSide.isAST() && leftHandSide.argSize() > 0) {
      IExpr lhsHead = leftHandSide.head();
      while (leftHandSide.isFunctionID(ID.Condition, ID.HoldPattern, ID.PatternTest)) {
        if (leftHandSide.isAST() && leftHandSide.argSize() > 0) {
          leftHandSide = getReferenceExpression(leftHandSide.first());
          if (leftHandSide == null) {
            return null;
          }
          if (leftHandSide.isSymbol()) {
            return (ISymbol) leftHandSide;
          }
          lhsHead = leftHandSide.head();
        } else {
          break;
        }
      }
      return getLookupReferenceName(lhsHead);
    }
    return null;
  }

  public static @AllowNIL IExpr messageName(ISymbol symbol, IExpr expr) {
    RulesData rules = symbol.getRulesData();
    if (rules != null) {
      Map<IExpr, PatternMatcherEquals> map = rules.getEqualDownRules();
      PatternMatcherEquals matcher = map.get(F.MessageName(symbol, expr));
      if (matcher != null) {
        return matcher.getRHS();
      }
    }
    return F.NIL;
  }

  public static void initialize() {
    Initializer.init();
  }

  private PatternMatching() {}
}
