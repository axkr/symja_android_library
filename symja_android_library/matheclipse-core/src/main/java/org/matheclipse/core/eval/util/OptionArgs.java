package org.matheclipse.core.eval.util;

import static org.matheclipse.core.expression.F.ReplaceAll;
import java.util.function.Supplier;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.OptionsPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Managing <i>Options</i> used in evaluation of function symbols (i.e. <code>Modulus-&gt;n</code>
 * is an option which could be used for an integer <code>n</code> in a function like <code>
 * Factor(polynomial, Modulus-&gt;2)</code>.
 */
public class OptionArgs {
  public static final OptionArgs DUMMY_OPTIONS_ARGS = new OptionArgs();

  /** The names which the function declares, <code>null</code> if it isn't a built-in function. */
  private OptionTable fOptionTable;

  /** The owner of the message for an unknown option, <code>null</code> if none is printed. */
  private ISymbol fReportHead;

  /** The call in which an unknown option is reported. */
  private IAST fReportAST;

  /** Whether the invalid position is an unknown option whose message was printed. */
  private boolean fUnknownOptionReported;

  public static OptionArgs createOptionArgs(IAST ast, EvalEngine engine) {
    final OptionArgs options = new OptionArgs(ast.topHead(), ast, ast.size() - 1, engine, false);
    return options.fInvalidPosition == ast.argSize() ? null : options;
  }

  /**
   * The assumptions of a call: the argument at <code>position</code> together with the value of the
   * option <code>Assumptions</code>, which is <code>$Assumptions</code> by default.
   *
   * @param position the position of the argument with assumptions, <code>0</code> if there is none
   * @param options the options of the call, <code>null</code> if it has none
   * @return {@link F#NIL} if there are none
   */
  public static IExpr determineAssumptions(final IAST ast, int position, OptionArgs options) {
    IExpr option = S.$Assumptions;
    if (options != null) {
      option = options.getOption(S.Assumptions).orElse(S.$Assumptions);
      if (option == S.$Assumptions) {
        // the options object may have been created for the last argument only
        for (int i = position > 0 ? position : 2; i < ast.size(); i++) {
          if (ast.get(i).isRuleAST() && ast.get(i).first() == S.Assumptions) {
            option = ast.get(i).second();
            break;
          }
        }
      }
    }
    final IExpr assumptions = determineAssumptions(option);
    if (position > 0 && ast.size() > position && !ast.get(position).isRuleAST()) {
      final IExpr positional = ast.get(position);
      return assumptions.isPresent() && !positional.equals(assumptions)
          ? conjunction(positional, assumptions)
          : positional;
    }
    return assumptions;
  }

  /**
   * The conjunction of two assumptions, which may be lists of assumptions, as one flat
   * <code>And</code>.
   */
  public static IExpr conjunction(IExpr assumptions1, IExpr assumptions2) {
    IASTAppendable result = F.ast(S.And);
    for (IExpr assumptions : new IExpr[] {assumptions1, assumptions2}) {
      if (assumptions.isList() || assumptions.isAnd()) {
        for (IExpr assumption : (IAST) assumptions) {
          result.append(assumption);
        }
      } else if (!assumptions.isTrue()) {
        result.append(assumptions);
      }
    }
    return result.isEmpty() ? S.True : result.oneIdentity1();
  }

  /**
   * The value of the option <code>Assumptions</code>.
   *
   * @return {@link F#NIL} for the default <code>$Assumptions</code> without a value
   */
  public static IExpr determineAssumptions(IExpr assumptionOption) {
    if (assumptionOption == S.$Assumptions || assumptionOption.isAutomatic()) {
      final IExpr global = S.$Assumptions.assignedValue();
      return global == null ? F.NIL : global;
    }
    return assumptionOption;
  }

  /**
   * Run <code>body</code> for a function in which the option <code>Assumptions</code> replaces
   * <code>$Assumptions</code>. The functions which <code>body</code> evaluates see the value of the
   * option as <code>$Assumptions</code>, too.
   */
  public static <T> T withOptionAsGlobal(IExpr assumptionOption, Supplier<T> body) {
    final IExpr global = S.$Assumptions.assignedValue();
    if (global == null || assumptionOption == S.$Assumptions || !assumptionOption.isPresent()
        || assumptionOption.isAutomatic() || assumptionOption.equals(global)) {
      return body.get();
    }
    try {
      S.$Assumptions.assignValue(assumptionOption);
      return body.get();
    } finally {
      S.$Assumptions.assignValue(global);
    }
  }

  /**
   * The value of the option <code>Assumptions</code> together with <code>$Assumptions</code>, for
   * the functions in which the option adds to the assumptions of an enclosing
   * <code>Assuming</code>.
   *
   * @return {@link F#NIL} or <code>True</code> if nothing is assumed
   */
  public static IExpr assumptionsInForce(IExpr assumptionOption) {
    final IExpr global = determineAssumptions(S.$Assumptions);
    if (assumptionOption != S.$Assumptions && assumptionOption.isPresent()
        && !assumptionOption.isAutomatic()) {
      if (!assumptionOption.isAST()) {
        return assumptionOption;
      }
      return conjunction(assumptionOption,
          global.isAST() && !global.equals(assumptionOption) ? global : S.True);
    }
    return global.isAST() ? conjunction(global, S.True) : global;
  }

  /**
   * The result of <code>body</code> under the value of the option <code>Assumptions</code> and
   * <code>$Assumptions</code>.
   *
   * @return {@link F#NIL} if <code>body</code> has no result
   */
  public static @AllowNIL IExpr underAssumptions(IExpr assumptionOption, EvalEngine engine,
      Supplier<IExpr> body) {
    return refined(
        IAssumptions.withExtended(assumptionsInForce(assumptionOption), engine, body),
        assumptionOption, engine);
  }

  /**
   * The <code>result</code> refined by the value of the option <code>Assumptions</code> and
   * <code>$Assumptions</code>.
   */
  public static @AllowNIL IExpr refined(IExpr result, IExpr assumptionOption,
      EvalEngine engine) {
    final IExpr assumptions = assumptionsInForce(assumptionOption);
    return result.isPresent() && assumptions.isAST()
        ? engine.evaluate(F.Refine(result, assumptions))
        : result;
  }

  /** The default options list determined by evaluating {@link F#Options(symbol)} */
  private IAST fDefaultOptionsList = F.NIL;

  /** The current options list appended to a function call. */
  private IASTAppendable fCurrentOptionsList = F.NIL;

  private EvalEngine fEngine = null;

  private int fLastPosition = -1;

  private int fInvalidPosition = -1;

  private OptionArgs() {
    //
  }

  public OptionArgs(final EvalEngine engine) {
    fEngine = engine;
    evalDefaultOptions(S.None);
    this.fCurrentOptionsList = F.NIL;
  }

  /**
   * Construct special <i>Options</i> used in evaluation of function symbols (i.e. <code>
   * Modulus-&gt;n</code> is an option which could be used for an integer <code>n</code> in a
   * function like <code>Factor(polynomial, Modulus-&gt;2)</code>.
   *
   * @param symbol the options symbol for determining &quot;default option values&quot;
   * @param currentOptionsList the AST where the option could be defined starting at position <code>
   *     startIndex</code>
   * @param startIndex the index from which to look for options defined in <code>currentOptionsList
   *     </code>
   * @param engine the evaluation engine
   */
  public OptionArgs(final ISymbol symbol, final IAST currentOptionsList, final int startIndex,
      final EvalEngine engine) {
    this(symbol, currentOptionsList, startIndex, engine, false);
  }

  /**
   * Construct special <i>Options</i> used in evaluation of function symbols (i.e. <code>
   * Modulus-&gt;n</code> is an option which could be used for an integer <code>n</code> in a
   * function like <code>Factor(polynomial, Modulus-&gt;2)</code>.
   *
   * @param symbol the options symbol for determining &quot;default option values&quot;
   * @param currentOptionsList the AST where the option could be defined starting at position <code>
   *     startIndex</code>
   * @param startIndex the index from which to look for options defined in <code>currentOptionsList
   *     </code>
   * @param engine the evaluation engine
   * @param evaluate do an extra evaluation step for each potential option argument
   */
  public OptionArgs(final ISymbol symbol, final IAST currentOptionsList, final int startIndex,
      final EvalEngine engine, boolean evaluate) {
    this(symbol, currentOptionsList, startIndex, engine, evaluate, true);
  }

  /**
   * Construct the <i>Options</i> of a function call.
   *
   * @param symbol the options symbol for determining &quot;default option values&quot;
   * @param currentOptionsList the AST where the option could be defined starting at position <code>
   *     startIndex</code>
   * @param startIndex the index from which to look for options defined in <code>currentOptionsList
   *     </code>
   * @param engine the evaluation engine
   * @param evaluate do an extra evaluation step for each potential option argument
   * @param reportUnknownOption print the message <code>optx</code> for a rule whose name is none of
   *        the options which <code>symbol</code> declares; <code>false</code> where the call was
   *        checked before, as in the formatting of an evaluated number form
   */
  public OptionArgs(final ISymbol symbol, final IAST currentOptionsList, final int startIndex,
      final EvalEngine engine, boolean evaluate, boolean reportUnknownOption) {
    fEngine = engine;
    evalDefaultOptions(symbol);
    this.fCurrentOptionsList = F.NIL;
    fOptionTable = OptionTable.of(symbol);
    if (reportUnknownOption) {
      fReportHead = symbol;
      fReportAST = currentOptionsList;
    }

    if (currentOptionsList.isPresent() && startIndex < currentOptionsList.size()) {
      int size = currentOptionsList.size();
      int allocSize = 1;

      // check the correct option format:
      for (int i = startIndex; i < size; i++) {
        IExpr arg = currentOptionsList.get(i);
        if (arg.isRuleAST()) {
          if (fLastPosition < 0) {
            fLastPosition = i;
          }
          if (checkOptionRule(i, (IAST) arg)) {
            allocSize += 1;
          } else {
            return;
          }
        } else if (arg.isListOfRules(false)) {
          IAST listOfRules = (IAST) arg;
          for (int j = 1; j < listOfRules.size(); j++) {
            IAST rule = (IAST) listOfRules.get(j);
            if (checkOptionRule(i, rule)) {
              allocSize += 1;
            } else {
              return;
            }
          }
        } else {
          fInvalidPosition = i;
          if (fDefaultOptionsList.isPresent()) {
            return;
          }
        }
      }

      // create the individual option list
      this.fCurrentOptionsList = F.ListAlloc(F.allocMin16(allocSize));
      for (int i = startIndex; i < size; i++) {
        IExpr arg = currentOptionsList.get(i);
        arg = evaluate ? engine.evaluate(arg) : arg;
        if (arg.isRuleAST()) {
          this.fCurrentOptionsList.append(declaredName((IAST) arg));
        } else if (arg.isListOfRules(false)) {
          IAST listOfRules = (IAST) arg;
          for (int j = 1; j < listOfRules.size(); j++) {
            this.fCurrentOptionsList.append(declaredName((IAST) listOfRules.get(j)));
          }
        }
      }
    }
  }

  /**
   * Construct special <i>Options</i> used in evaluation of function symbols (i.e. <code>
   * Modulus-&gt;n</code> is an option which could be used for an integer <code>n</code> in a
   * function like <code>Factor(polynomial, Modulus-&gt;2)</code>.
   *
   * @param symbol the options symbol for determining &quot;default option values&quot;
   * @param currentOptionsList the AST where the option could be defined starting at position <code>
   *     startIndex</code>
   * @param startIndex the index from which to look for options defined in <code>currentOptionsList
   *     </code>
   * @param endIndex the index up to which (exclusive) to look for options defined in <code>
   *     currentOptionsList
   *     </code>
   */
  public OptionArgs(final ISymbol symbol, final IAST currentOptionsList, final int startIndex,
      final int endIndex, final EvalEngine engine) {
    fEngine = engine;
    evalDefaultOptions(symbol);
    this.fCurrentOptionsList = F.NIL;

    if (currentOptionsList.isPresent() && startIndex < currentOptionsList.size()) {
      int size = currentOptionsList.size();
      this.fCurrentOptionsList = F.ListAlloc(size);
      for (int i = endIndex - 1; i >= startIndex; i--) {
        IExpr opt = currentOptionsList.get(i);
        if (opt.isRuleAST()) {
          fLastPosition = i;
          this.fCurrentOptionsList.append(1, opt);
        } else {
          break;
        }
      }
    }
  }

  /**
   * Construct <i>Options</i> used in evaluation of function symbols (i.e. <code>Modulus-&gt;n
   * </code> is an option which could be used for an integer <code>n</code> in a function like
   * <code>Factor(polynomial, Modulus-&gt;2)</code>.
   *
   * @param symbol the options symbol for determining &quot;default option values&quot;
   * @param optionExpr the value which should be defined for the option
   */
  public OptionArgs(final ISymbol symbol, final IExpr optionExpr, final EvalEngine engine) {
    fEngine = engine;
    evalDefaultOptions(symbol);
    this.fCurrentOptionsList = F.ListAlloc();
    this.fCurrentOptionsList.append(optionExpr);
  }

  private boolean appendOptionRule(int i, IAST rule) {
    if (fDefaultOptionsList.isPresent()) {
      if (fDefaultOptionsList.exists(x -> x.first().equals(rule.first()))) {
        this.fCurrentOptionsList.append(rule);
        return true;
      }
      fInvalidPosition = i;
      return false;
    }
    int indx = fCurrentOptionsList.indexOf(x -> x.first().equals(rule.first()));
    if (indx > 0) {
      this.fCurrentOptionsList.set(indx, rule);
    } else {
      this.fCurrentOptionsList.append(rule);
    }
    return true;
  }

  public void appendOptionRules(IAST listOfRules) {
    if (fCurrentOptionsList.isNIL()) {
      fCurrentOptionsList = F.ListAlloc();
    }
    for (int j = 1; j < listOfRules.size(); j++) {
      appendOptionRule(-1, (IAST) listOfRules.get(j));
    }
  }

  /**
   * The rule with the declared symbol as its name, if the option is named by a string:
   * <code>"Modulus" -&gt; 3</code> is read as <code>Modulus -&gt; 3</code>.
   */
  private IExpr declaredName(IAST rule) {
    if (fOptionTable != null && rule.first().isString()) {
      int position = fOptionTable.indexOf(rule.first());
      if (position >= 0) {
        return rule.setAtCopy(1, fOptionTable.name(position));
      }
    }
    return rule;
  }

  private boolean checkOptionRule(int i, IAST rule) {
    if (fDefaultOptionsList.isPresent()) {
      // the table holds the names declared at start-up, the list the ones set since
      if ((fOptionTable != null && fOptionTable.contains(rule.first()))
          || fDefaultOptionsList.exists(x -> x.first().equals(rule.first()))) {
        return true;
      }
      fInvalidPosition = i;
      if (fReportHead != null) {
        // Unknown option `1` in `2`.
        Errors.printUnknownOption(fReportHead, rule, fReportAST, fEngine);
        fUnknownOptionReported = true;
      }
      return false;
    }
    return true;
  }

  /**
   * Read the list of default options which is stored for <code>symbol</code> as
   * <code>Options(symbol)</code>. The stored list is read directly, without an evaluation of
   * <code>Options(symbol)</code>.
   *
   * @param symbol
   */
  private void evalDefaultOptions(final ISymbol symbol) {
    final IAST temp = OptionsPattern.optionsList(symbol, false);
    fDefaultOptionsList = temp.isList() && temp.size() > 1 ? temp : F.NIL;
  }

  /**
   * Whether the message for an unknown option was printed while the options were read. The call
   * stays unevaluated then.
   */
  public boolean isUnknownOption() {
    return fUnknownOptionReported;
  }

  public IASTAppendable getCurrentOptionsList() {
    return fCurrentOptionsList;
  }

  /**
   * Get the value of the &quot;invalid Options position&quot;
   *
   * @return <code>-1</code> if there is no &quot;invalid Options position&quot;
   */
  public int getInvalidPosition() {
    return fInvalidPosition;
  }

  /**
   * Get the last position which is not an option rule.
   *
   * @return <code>-1</code> if no options is found
   */
  public int getLastPosition() {
    return fLastPosition;
  }

  public IAST getListOfRules() {
    if (fCurrentOptionsList.isPresent()) {
      return fCurrentOptionsList;
    }
    return F.CEmptyList;
  }

  /**
   * Get the option which ist set in the options argument <code>option -&gt; ...</code>.
   *
   * @param option
   * @return the found option value or <code>F.NIL</code> if the option is not available.
   */
  public IExpr getOption(final ISymbol option) {
    IAST[] rule = new IAST[1];
    if (fCurrentOptionsList.isPresent()) {
      try {
        if (fCurrentOptionsList.exists(x -> {
          if (x.isAST()) {
            IAST temp = (IAST) x;
            if (temp.isRuleAST() && temp.arg1().equals(option)) {
              rule[0] = temp;
              return true;
            }
          }
          return false;
        })) {
          return rule[0].arg2();
        }
      } catch (Exception e) {
        Errors.rethrowsInterruptException(e);
      }
    }
    if (fDefaultOptionsList.isPresent()) {
      try {
        if (fDefaultOptionsList.exists(x -> {
          if (x.isAST()) {
            IAST temp = (IAST) x;
            if (temp.isRuleAST() && temp.arg1().equals(option)) {
              rule[0] = temp;
              return true;
            }
          }
          return false;
        }, 1)) {
          return rule[0].arg2();
        }
      } catch (Exception e) {
        Errors.rethrowsInterruptException(e);
      }
    }
    return F.NIL;
  }

  /**
   * If option 'Automatic' is set, return 'F.NIL'.
   *
   * @param option
   * @return
   */
  public IExpr getOptionAutomatic(final ISymbol option) {
    IExpr temp = getOption(option);
    if (temp == S.Automatic) {
      return F.NIL;
    }
    return temp;
  }

  public int getOptionMaxIterations(final ISymbol option) {
    IExpr optionMaxIterations = getOption(S.MaxIterations);
    if (optionMaxIterations.isPresent()) {
      if (optionMaxIterations.isInfinity()) {
        return -1;
      }
      int maxIterations = optionMaxIterations.toIntDefault();
      if (maxIterations <= 0) {
        // Value of option `1` should be a non-negative integer or Infinity.
        Errors.printOptionValue(fCurrentOptionsList.topHead(), "iopnf", S.MaxIterations,
            optionMaxIterations, fEngine);
        return Integer.MIN_VALUE;
      }
      return maxIterations;
    }
    return -1;
  }

  /**
   * Get the option from the internal options list and check if it's set to <code>S.False</code>.
   *
   * @param option the option
   * @return <code>true</code> if the option is set to <code>False</code> or <code>false</code>
   *         otherwise.
   */
  public boolean isFalse(final ISymbol option) {
    return getOption(option).isFalse();
  }

  /**
   * Return <code>true</code> if the &quot;invalid Options position&quot; is &gt; <code>-1</code>
   *
   * @return
   */
  public boolean isInvalidPosition() {
    return fInvalidPosition > -1;
  }

  public boolean isInvalidPosition(IAST ast, int greaterThanPositon) {
    int invalidPosition = getInvalidPosition();
    if (invalidPosition > greaterThanPositon) {
      if (fUnknownOptionReported) {
        // the unknown option at this position was reported already
        return true;
      }
      // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a
      // rule or a list of rules.
      Errors.printNonOption(ast.topHead(), ast, invalidPosition, greaterThanPositon,
          EvalEngine.get());
      return true;
    }
    return false;
  }

  /**
   * If the &quot;invalid Options position&quot; is &gt; <code>greaterThanPositon</code> return
   * <code>true</code>.
   *
   * @param greaterThanPositon
   * @return
   */
  public boolean isInvalidPosition(int greaterThanPositon) {
    return fInvalidPosition > greaterThanPositon;
  }

  /**
   * Get the option from the internal options list and check if it's set to <code>S.True</code>.
   *
   * @param option the option
   * @return <code>true</code> if the option is set to <code>True</code> or <code>false</code>
   *         otherwise.
   */
  public boolean isTrue(final ISymbol option) {
    return getOption(option).isTrue();
  }

  /**
   * Print message &quot;nonopt&quot; and return {@link F#NIL}.
   *
   * <p>
   * <code>
   * Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule or a list of rules.
   * </code>
   *
   * @param ast
   * @param optionPosition
   * @param engine
   * @return
   */
  public IAST printNonopt(IAST ast, int optionPosition, EvalEngine engine) {
    if (fUnknownOptionReported) {
      // the unknown option at this position was reported already
      return F.NIL;
    }
    // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule or
    // a list of rules.
    return Errors.printNonOption(ast.topHead(), ast, fInvalidPosition, optionPosition, engine);
  }

  public IAST replaceAll(final IAST options) {
    if (fCurrentOptionsList.isPresent()) {
      return (IAST) fEngine.evaluate(ReplaceAll(options, fCurrentOptionsList));
    }
    if (fDefaultOptionsList.isPresent()) {
      return (IAST) fEngine.evaluate(ReplaceAll(options, fDefaultOptionsList));
    }
    return options;
  }

  public int size() {
    return fCurrentOptionsList.argSize();
  }

  @Override
  public String toString() {
    return fCurrentOptionsList.toString();
  }
}
