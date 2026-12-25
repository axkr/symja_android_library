package org.matheclipse.core.eval.interfaces;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Locale;
import org.apache.commons.lang3.NotImplementedException;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.OptionsPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Abstract interface for built-in Symja functions. The <code>numericEval()</code> method delegates
 * to the <code>evaluate()</code>
 */
public abstract class AbstractFunctionEvaluator extends AbstractEvaluator {

  /**
   * The number of arguments which
   * {@link #determineOptions(IExpr[], IAST, int, int[], IBuiltInSymbol[], EvalEngine)} returns
   * after it printed the message for an unknown option: the call stays unevaluated.
   */
  public static final int UNKNOWN_OPTION = -1;

  /**
   * Determine the options only from the last arguments of <code>ast</code>. Possibly additional
   * options are <code>null</code> if no matching option is found in the arguments of the <code>ast
   * </code>.
   *
   * @param options
   * @param ast
   * @param argSize
   * @param expectedArgSize
   * @param optionSymbol
   * @return
   */
  private static int determineArgumentOptions(IExpr[] options, IAST ast, int argSize,
      int[] expectedArgSize, IBuiltInSymbol[] optionSymbol, int emptyOptionListPosition,
      int ruleOptionPosition, EvalEngine engine) {
    int minNumberOfArgs = 1;
    // the number of arguments past which nothing can be positional any more. A function which
    // takes any number of arguments keeps Integer.MAX_VALUE here, which is what stops the scan
    // below from ever deciding that a trailing rule "has to be" an option.
    int maxNumberOfArgs = Integer.MAX_VALUE;
    if (expectedArgSize != null) {
      // the ast function must at least contain the minimum number of arguments
      minNumberOfArgs = expectedArgSize[0];
      if (minNumberOfArgs < 0) {
        minNumberOfArgs = 0;
      }
      if (expectedArgSize.length > 1) {
        maxNumberOfArgs = expectedArgSize[1];
      }
    } else if (optionSymbol.length > 0) {
      throw new NotImplementedException("If default options like " + F.List(optionSymbol).toString()
          + " are used, the expected argument size of a function is expected.");
    }

    // the last position at which a rule may be a positional argument
    final int lastRuleArgument =
        ruleOptionPosition > maxNumberOfArgs ? maxNumberOfArgs : ruleOptionPosition - 1;
    int counter = 0;
    boolean evaled = true;
    // the scan runs from the last argument to the first, so this ends as the first unknown option
    IExpr unknownOption = null;
    IAST listOfRules;
    // an empty list past the last positional argument is read even when every option is set
    // a rule past the last positional argument is read even when every option is set, so that an
    // unknown option in front of the known ones is found
    while (argSize > minNumberOfArgs && evaled && (counter < optionSymbol.length
        || (argSize > lastRuleArgument && ast.get(argSize).isRuleAST())
        || (isEmptyOptionList(ast.get(argSize), argSize, maxNumberOfArgs,
            emptyOptionListPosition)))) {
      IExpr arg = ast.get(argSize);

      // check that arg has the correct options format:
      //
      // RuleDelayed counts too. We have to write exactly the options whose value has to stay
      // unevaluated with `:>` - EvaluationMonitor and StepMonitor are the usual ones - and a list
      // of options already accepted that form, so only the bare rule was left out. An arg whose
      // left hand side is not one of this symbol's option names still stops the scan below, so a
      // RuleDelayed that was meant as an ordinary argument is read as one, as before.
      if (arg.isRule() || arg.isAST(S.RuleDelayed, 3)) {
        evaled = false;
        for (int i = 0; i < optionSymbol.length; i++) {
          if (isOptionName(optionSymbol[i], arg.first())) {
            options[i] = arg.second();
            argSize--;
            counter++;
            evaled = true;
            break;
          }
        }
        if (!evaled && argSize > lastRuleArgument) {
          // This argument sits past the last position where a rule is an argument, so it cannot be anything but an
          // option, and stopping here would leave every option written in front of it unread -
          // the function would then be reported as called with too many arguments because of one
          // misspelled option name. Note the name and carry on instead.
          unknownOption = arg;
          argSize--;
          evaled = true;
        }
      } else if (arg.isList() && !arg.isEmptyList()
          && (listOfRules = optionRules((IAST) arg)).isPresent()) {
        boolean listUsed = false;
        IExpr unknownRule = null;
        for (int j = 1; j < listOfRules.size(); j++) {
          IAST rule = (IAST) listOfRules.get(j);
          if (!rule.isRuleAST()) {
            // an empty list inside of the list of rules
            continue;
          }
          boolean known = false;
          for (int i = 0; i < optionSymbol.length; i++) {
            if (isOptionName(optionSymbol[i], rule.first())) {
              options[i] = rule.second();
              counter++;
              known = true;
              listUsed = true;
              break;
            }
          }
          if (!known && unknownRule == null) {
            unknownRule = rule;
          }
        }
        // a list which sets an option, or which sits past the last positional argument, is a list
        // of options: a name in it which the function doesn't have is an unknown option, and the
        // list is one argument, however many options it sets
        evaled = listUsed || argSize > maxNumberOfArgs;
        if (evaled) {
          if (unknownRule != null) {
            unknownOption = unknownRule;
          }
          argSize--;
        }
      } else if (isEmptyOptionList(arg, argSize, maxNumberOfArgs, emptyOptionListPosition)) {
        // past the last positional argument, or where no argument is an empty list, an empty list
        // can only be an empty list of options
        argSize--;
      } else {
        evaled = false;
        break;
      }
    }
    if (unknownOption != null) {
      // the first unknown option is reported and the call stays unevaluated
      Errors.printUnknownOption(ast.topHead(), unknownOption, ast, engine);
      return UNKNOWN_OPTION;
    }
    return argSize;
  }

  /**
   * Whether <code>name</code> is the option <code>optionSymbol</code>, given as the symbol or as a
   * string with the name of the symbol.
   */
  private static boolean isOptionName(IBuiltInSymbol optionSymbol, IExpr name) {
    return org.matheclipse.core.eval.util.OptionTable.isName(optionSymbol, name);
  }

  /**
   * Replace the options which are <code>null</code> only from the default options of the head
   * symbol.
   *
   * @param options
   * @param ast
   * @param optionSymbol
   * @param engine
   */
  private static void determineDefaultOptions(IExpr[] options, IAST ast,
      IBuiltInSymbol[] optionSymbol, EvalEngine engine) {
    int optionNullStart = -1;
    for (int i = 0; i < options.length; i++) {
      if (options[i] == null) {
        optionNullStart = i;
        break;
      }
    }
    if (optionNullStart >= 0) {
      final IExpr temp = OptionsPattern.optionsList(ast.topHead(), false);
      // final IExpr temp = engine.evaluate(F.Options(ast.topHead()));
      if (temp.isList() && temp.size() > 1) {
        IAST list = (IAST) temp;
        for (int i = optionNullStart; i < options.length; i++) {
          if (options[i] == null) {
            options[i] = S.None;
            for (int j = 1; j < list.size(); j++) {
              IAST rule = (IAST) list.get(j);
              if (optionSymbol[i].equals(rule.first())) {
                options[i] = rule.second();
                break;
              }
            }
          }
        }
      }
    }
  }

  private static boolean isEmptyOptionList(IExpr arg, int position, int maxNumberOfArgs,
      int emptyOptionListPosition) {
    return arg.isEmptyList()
        && (position > maxNumberOfArgs || position >= emptyOptionListPosition);
  }

  /**
   * <code>ast</code> with an empty list or a list of options as its last argument, at position
   * <code>from</code> or later, replaced by the options it holds: in the place of an optional
   * argument like a level specification such a list is a list of options.
   * <code>FreeQ(expr, form, {Heads -&gt; False})</code> is <code>FreeQ(expr, form,
   * Heads -&gt; False)</code>. A symbol as the last argument is evaluated, as a function which holds
   * its arguments would not see the list of options it stands for.
   *
   * @param ast the function call
   * @param from the first position of an optional argument
   * @param engine the evaluation engine
   * @return <code>ast</code> itself if its last argument is no such list
   */
  public static IAST spliceOptionList(IAST ast, int from, EvalEngine engine) {
    final int last = ast.argSize();
    if (last < from) {
      return ast;
    }
    IExpr lastArg = ast.get(last);
    if (lastArg.isSymbol()) {
      lastArg = engine.evaluate(lastArg);
    }
    if (!lastArg.isList()) {
      return ast;
    }
    // the rules of nested lists, without the empty lists among them
    IASTAppendable rules = F.ListAlloc(lastArg.argSize());
    if (!appendOptionRules((IAST) lastArg, rules)) {
      return ast;
    }
    IASTAppendable result = ast.removeAtClone(last);
    result.appendArgs(rules);
    return result;
  }

  /**
   * The rules of a list of options, which may hold lists of options itself:
   * <code>{a -&gt; 1, {b -&gt; 2, {c -&gt; 3}}}</code>.
   *
   * @return the list itself if it holds only rules and empty lists, the rules of a nested list as
   *         one list, or {@link F#NIL} if the list holds anything else or no rule at all
   */
  private static IAST optionRules(IAST list) {
    if (list.isListOfRules(true)) {
      return list;
    }
    IASTAppendable rules = F.ListAlloc(list.argSize());
    return appendOptionRules(list, rules) && rules.argSize() > 0 ? rules : F.NIL;
  }

  private static boolean appendOptionRules(IAST list, IASTAppendable rules) {
    for (IExpr item : list) {
      if (item.isRuleAST()) {
        rules.append(item);
      } else if (!item.isList() || !appendOptionRules((IAST) item, rules)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Determine the options from the last arguments of <code>ast</code> or from the default options.
   *
   * @param options the result array of options and their (possibly default) values.
   * @param ast
   * @param argSize
   * @param expectedArgSize
   * @param optionSymbol
   * @param engine
   */
  public static int determineOptions(IExpr[] options, IAST ast, int argSize, int[] expectedArgSize,
      IBuiltInSymbol[] optionSymbol, EvalEngine engine) {
    return determineOptions(options, ast, argSize, expectedArgSize, optionSymbol,
        Integer.MAX_VALUE, engine);
  }

  /**
   * Determine the options from the last arguments of <code>ast</code> or from the default options.
   *
   * @param emptyOptionListPosition the first position at which an empty list as the last argument
   *        is an empty list of options, see {@link IFunctionEvaluator#emptyOptionListPosition()}
   * @see #determineOptions(IExpr[], IAST, int, int[], IBuiltInSymbol[], EvalEngine)
   */
  public static int determineOptions(IExpr[] options, IAST ast, int argSize, int[] expectedArgSize,
      IBuiltInSymbol[] optionSymbol, int emptyOptionListPosition, EvalEngine engine) {
    return determineOptions(options, ast, argSize, expectedArgSize, optionSymbol,
        emptyOptionListPosition, Integer.MAX_VALUE, engine);
  }

  /**
   * Determine the options from the last arguments of <code>ast</code> or from the default options.
   *
   * @param ruleOptionPosition the first position at which a rule is an option and never an
   *        argument, see {@link IFunctionEvaluator#ruleOptionPosition()}
   * @see #determineOptions(IExpr[], IAST, int, int[], IBuiltInSymbol[], int, EvalEngine)
   */
  public static int determineOptions(IExpr[] options, IAST ast, int argSize, int[] expectedArgSize,
      IBuiltInSymbol[] optionSymbol, int emptyOptionListPosition, int ruleOptionPosition,
      EvalEngine engine) {
    argSize = determineArgumentOptions(options, ast, argSize, expectedArgSize, optionSymbol,
        emptyOptionListPosition, ruleOptionPosition, engine);
    if (argSize == UNKNOWN_OPTION) {
      return UNKNOWN_OPTION;
    }

    determineDefaultOptions(options, ast, optionSymbol, engine);
    return argSize;
  }

  /**
   * Check if the expression has a complex number factor I (imaginary unit).
   *
   * @param expression
   * @return the expression without the imaginary unit factor or {@link F#NIL} if a imaginary unit
   *         expression couldn't be extracted.
   */
  public static IExpr extractImaginaryUnit(final IExpr expression) {
    return extractImaginaryUnit(expression, true);
  }

  /**
   * Check if the expression has a complex number factor I (imaginary unit).
   *
   * @param expression
   * @param checkTimes extract factor I (imaginary unit) from <code>Times(...)</code> expressions
   * @return the expression without the imaginary unit factor or {@link F#NIL} if a imaginary unit
   *         expression couldn't be extracted.
   */
  public static IExpr extractImaginaryUnit(final IExpr expression, boolean checkTimes) {
    if (expression.isNumber()) {
      if (expression.isImaginaryUnit()) {
        return F.C1;
      }
      if ((expression.isComplex() || expression.isComplexNumeric())//
          && expression.re().isZero()) {
        return expression.im();
      }
    } else {
      if (expression.isAST()) {
        if (checkTimes && expression.isTimes()) {
          IAST timesAST = ((IAST) expression);
          IExpr arg1 = timesAST.arg1();
          if (arg1.isNumber()) {
            if (arg1.isImaginaryUnit()) {
              return timesAST.rest().oneIdentity1();
            }
            if ((arg1.isComplex() || arg1.isComplexNumeric())//
                && arg1.re().isZero()) {
              return timesAST.setAtCopy(1, arg1.im());
            }
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * Test if the complex number lies on the imaginary axis or in the second or fourth quadrant:
   * <code>-I*z</code> or <code>I*z</code> lies in the first quadrant or on the real axis.
   */
  private static boolean isTurnedQuadrant(IComplex z) {
    return z.re().isZero() || z.re().isNegative() != z.im().isNegative();
  }

  /** Test if the real part of the complex number is zero or negative. */
  private static boolean isLeftHalfPlane(IComplex z) {
    return z.re().isZero() || z.re().isNegative();
  }

  /**
   * The argument <code>factor*expr</code> of the function which a function of <code>expr</code>
   * is written with, if <code>expr</code> is a complex number with a real part which is zero or
   * negative, or a product or sum which starts with such a number.
   *
   * @return {@link F#NIL} if <code>expr</code> is no such expression
   */
  public static IExpr getComplexExpr(final IExpr expr, IExpr factor) {
    if (expr.isComplex() && isLeftHalfPlane((IComplex) expr)) {
      return F.Times(factor, expr);
    }
    return getComplexTermExpr(expr, factor);
  }

  /**
   * The argument <code>factor*expr</code> of the hyperbolic function which a trigonometric function
   * of <code>expr</code> is written with, see {@link #getComplexExpr(IExpr, IExpr)}. A complex
   * number on the imaginary axis or in the second or fourth quadrant is turned into the first
   * quadrant: <code>Sin(6-3*I)</code> is <code>-I*Sinh(3+6*I)</code>; <code>Sin(6+3*I)</code> stays
   * and <code>Sin(-6-3*I)</code> is <code>-Sin(6+3*I)</code>.
   *
   * @return {@link F#NIL} if <code>expr</code> is no such expression
   */
  public static IExpr getTrigComplexExpr(final IExpr expr, IExpr factor) {
    if (expr.isComplex()) {
      return isTurnedQuadrant((IComplex) expr) ? F.Times(factor, expr) : F.NIL;
    }
    return getComplexTermExpr(expr, factor);
  }

  private static IExpr getComplexTermExpr(final IExpr expr, IExpr factor) {
    if (expr.isTimes() && expr.first().isComplex()) {
      if (isLeftHalfPlane((IComplex) expr.first())) {
        return F.Times(factor, expr);
      }
    } else if (expr.isPlus()) {
      IExpr arg1 = expr.first();
      if (arg1.isComplex() && isLeftHalfPlane((IComplex) arg1)) {
        // distribute the factor over the Plus() args
        return F.Distribute(F.Times(factor, expr));
      }
      if (arg1.isTimes() && arg1.first().isComplex()
          && isLeftHalfPlane((IComplex) arg1.first())) {
        // distribute the factor over the Plus() args
        return F.Distribute(F.Times(factor, expr));
      }
    }
    return F.NIL;
  }

  /**
   * Check if the expression is canonical negative.
   *
   * @param expression
   * @return the negated negative expression or <code>F.NIL</code> if a negative expression couldn't
   *         be extracted.
   */
  public static IExpr getNormalizedNegativeExpression(final IExpr expression) {
    return getNormalizedNegativeExpression(expression, true);
  }

  /**
   * Check if the expression is canonical negative.
   *
   * @param expression
   * @param checkTimesPlus check <code>Times(...)</code> and <code>Plus(...)</code> expressions
   * @return the negated negative expression or <code>F.NIL</code> if a negative expression couldn't
   *         be extracted.
   */
  public static IExpr getNormalizedNegativeExpression(final IExpr expression,
      boolean checkTimesPlus) {
    if (expression.isNumber()) {
      if (((INumber) expression).complexSign() < 0) {
        return ((INumber) expression).negate();
      }
      return F.NIL;
    } else if (expression.isAST()) {
      if (checkTimesPlus && expression.isTimes()) {
        IAST timesAST = ((IAST) expression);
        IExpr negated = negateLeadingTimesFactor(timesAST);
        if (negated.isPresent()) {
          return negated;
        }
        int index = timesAST.indexOf(x -> x.isNegativeInfinity(), 2);
        if (index > 1) {
          return timesAST.setAtCopy(index, F.CInfinity);
        }
      } else if (checkTimesPlus && expression.isPlus()) {
        return getNormalizedNegativePlus((IAST) expression, checkTimesPlus);
      } else if (expression.isDirectedInfinity() && expression.isAST1()) {
        IExpr arg1 = expression.first();
        if (arg1.isMinusOne()) {
          return F.CInfinity;
        }
        if (arg1.isNegativeImaginaryUnit()) {
          return F.DirectedInfinity(F.CI);
        }
      }
    }
    // if (expression.isNegativeResult()) {
    // // doesn't work because of recursion calls
    // return F.eval(F.Negate(expression));
    // }
    return F.NIL;
  }

  private static IExpr getNormalizedNegativePlus(final IAST plusAST, boolean checkTimesPlus) {
    IExpr arg1 = plusAST.arg1();
    if (arg1.isNumber()) {
      if (((INumber) arg1).complexSign() < 0) {
        return negateRest(plusAST, arg1.negate());
      }
    } else if (arg1.isTimes()) {
      IExpr arg1Negated = getNormalizedNegativeExpression(arg1, checkTimesPlus);
      if (arg1Negated.isPresent()) {
        return negateRest(plusAST, arg1Negated);
      } else if (arg1.isNegativeInfinity()) {
        return negateRest(plusAST, F.CInfinity);
      }
    }
    return F.NIL;
  }

  /**
   * Copy <code>plusAST</code> with <code>newFirst</code> as first argument and all other arguments
   * negated.
   */
  private static IASTMutable negateRest(final IAST plusAST, IExpr newFirst) {
    IASTMutable result = plusAST.copy();
    result.set(1, newFirst);
    for (int i = 2; i < plusAST.size(); i++) {
      result.set(i, plusAST.get(i).negate());
    }
    return result;
  }

  /**
   * Create a {@link S#Times} form from <code>expr</code> and replace all occurrences of
   * &quot;negative&quot; {@link S#Plus} expressions. Collect the &quot;minus one&quot; factors if
   * necessary and insert the result at index <code>1</code>.
   * 
   * @param expr
   * @return the original expr in {@link S#Times} form, if no &quot;negative&quot; {@link S#Plus}
   *         expression could b found or a new {@link S#Times} form, which contains normalized
   *         {@link S#Plus} expressions
   */
  public static IAST getNegativePlusInTimes(IExpr expr) {
    final IAST timesAST = expr.isASTSizeGE(S.Times, 2) ? (IAST) expr : F.Times(expr);
    IASTAppendable timesAppendable = F.NIL;
    if (EvalEngine.get().isNoSimplifyMode()) {
      return timesAST;
    }
    INumber neg = F.C1;
    for (int i = 1; i < timesAST.size(); i++) {
      IExpr arg = timesAST.get(i);
      if (arg.isPlus()) {
        IExpr negativeExpr = getNormalizedNegativePlus((IAST) arg, true);
        if (negativeExpr.isPresent()) {
          if (timesAppendable.isNIL()) {
            timesAppendable = timesAST.copyAppendable(1);
          }
          timesAppendable.set(i, negativeExpr);
          neg = neg.negate();
        }
      } else if (arg.isPowerInteger() && arg.base().isPlus()) {
        long exponent = arg.exponent().toLongDefault();
        if (F.isPresent(exponent)) {
          IExpr negativeExpr = getNormalizedNegativePlus((IAST) arg.base(), true);
          if (negativeExpr.isPresent()) {
            if (timesAppendable.isNIL()) {
              timesAppendable = timesAST.copyAppendable(1);
            }
            timesAppendable.set(i, F.Power(negativeExpr, arg.exponent()));
            // (-1)^exponent is fixed by parity; powerRational() throws on a negative
            // exponent, which a factor like (1-x)^(-1) reaches
            neg = neg.times((exponent & 1L) == 1L ? F.CN1 : F.C1);
          }
        }
      }
    }
    if (neg.isMinusOne()) {
      if (timesAppendable.arg1().isNumber()) {
        timesAppendable.set(1, timesAppendable.arg1().negate());
      } else {
        timesAppendable.append(1, neg);
      }
    }

    return timesAppendable.orElse(timesAST);
  }

  /**
   * Try to split a periodic part from the expression: <code>
   * expr == part.arg1() + part.arg2() * period</code>
   *
   * @param expr
   * @param period
   * @return <code>F.NIL</code> if no periodicity was found or the rest at argument 1 and the factor
   *         of the period at argument 2
   */
  public static IAST getPeriodicParts(final IExpr expr, final IExpr period) {
    // IExpr[] result = new IExpr[2];
    // result[0] = F.C0;
    // result[1] = F.C1;
    IASTMutable result = F.binaryAST2(S.List, F.C0, F.C1);
    if (expr.equals(period)) {
      return result;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      if (ast.isTimes()) {
        for (int i = 1; i < ast.size(); i++) {
          if (ast.get(i).equals(period)) {
            result.set(2, ast.splice(i).oneIdentity1());
            return result;
          }
        }
        return F.NIL;
      }
      if (ast.isPlus()) {
        for (int i = 1; i < ast.size(); i++) {
          IAST temp = getPeriodicParts(ast.get(i), period);
          if (temp.isPresent() && temp.arg1().isZero()) {
            result.set(1, ast.splice(i).oneIdentity0());
            result.set(2, temp.arg2());
            return result;
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * Negates the first factor of a <code>Times(...)</code> expression if it is a negative number or
   * <code>-Infinity</code>.
   *
   * @param timesAST a <code>Times(...)</code> expression
   * @return <code>F.NIL</code> if the first factor is neither
   */
  private static IExpr negateLeadingTimesFactor(IAST timesAST) {
    IExpr arg1 = timesAST.arg1();
    // see github #110: checking for arg1.isNegative() will trigger infinite recursion!
    if (arg1.isNumber()) {
      if (((INumber) arg1).complexSign() < 0) {
        IExpr negNum = ((INumber) arg1).negate();
        if (negNum.isOne()) {
          return timesAST.rest().oneIdentity1();
        }
        return timesAST.setAtCopy(1, negNum);
      }
    } else if (arg1.isNegativeInfinity()) {
      return timesAST.setAtCopy(1, F.CInfinity);
    }
    return F.NIL;
  }

  /**
   * Check if the expression is canonical negative.
   *
   * @param expression
   * @param checkTimesPlus check <code>Times(...)</code> and <code>Plus(...)</code> expressions
   * @return the negated negative expression or <code>F.NIL</code> if a negative expression couldn't
   *         be extracted.
   */
  public static IExpr getPowerNegativeExpression(final IExpr expression, boolean checkTimesPlus) {
    IASTMutable result = F.NIL;
    if (expression.isNumber()) {
      if (((INumber) expression).complexSign() < 0) {
        return ((INumber) expression).negate();
      }
      return F.NIL;
    }
    if (expression.isAST()) {
      if (checkTimesPlus && expression.isTimes()) {
        return negateLeadingTimesFactor((IAST) expression);
      } else if (checkTimesPlus && expression.isPlus()) {
        IAST plusAST = ((IAST) expression);
        IExpr arg1 = plusAST.arg1();
        if (arg1.isNumber()) {
          if (((INumber) arg1).complexSign() < 0) {
            return negateRest(plusAST, arg1.negate());
          }
        } else if (arg1.isNegativeInfinity()) {
          return negateRest(plusAST, F.CInfinity);
        } else if (arg1.isTimes()) {
          IExpr arg1Negated = getPowerNegativeExpression(arg1, checkTimesPlus);
          if (arg1Negated.isPresent()) {
            int positiveElementsCounter = 0;
            result = plusAST.copy();
            result.set(1, arg1Negated);
            for (int i = 2; i < plusAST.size(); i++) {
              IExpr temp = plusAST.get(i);
              if (!temp.isTimes() && !temp.isPower()) {
                return F.NIL;
              }
              arg1Negated = getPowerNegativeExpression(temp, checkTimesPlus);
              if (arg1Negated.isPresent()) {
                result.set(i, arg1Negated);
              } else {
                positiveElementsCounter++;
                if (positiveElementsCounter * 2 > plusAST.argSize()) {
                  // number of positive elements is greater
                  // than number of negative elements
                  return F.NIL;
                }
                result.set(i, temp.negate());
              }
            }
            return result;
          }
        }
        // } else if (expression.isNegativeInfinity()) {
        // return F.CInfinity;
      } else if (expression.isDirectedInfinity() && expression.isAST1()) {
        IExpr arg1 = expression.first();
        if (arg1.isMinusOne()) {
          return F.CInfinity;
        } else if (arg1.isNegativeImaginaryUnit()) {
          return F.DirectedInfinity(F.CI);
        }
      }
    }
    // if (expression.isNegativeResult()) {
    // return F.eval(F.Negate(expression));
    // }
    return F.NIL;
  }

  /**
   * Check if <code>expr</code> is a pure imaginary number without a real part.
   *
   * @param expr
   * @return <code>F.NIL</code>, if <code>expr</code> is not a pure imaginary number.
   */
  public static IExpr getPureImaginaryPart(final IExpr expr) {
    IExpr temp = pureImaginaryPart(expr);
    if (temp.isPresent()) {
      return temp;
    } else if (expr.isPlus()) {
      IAST plus = ((IAST) expr);
      IExpr arg = pureImaginaryPart(plus.arg1());
      if (arg.isPresent()) {
        IASTMutable result = plus.setAtCopy(1, arg);
        for (int i = 2; i < plus.size(); i++) {
          arg = pureImaginaryPart(plus.get(i));
          if (arg.isNIL()) {
            return F.NIL;
          }
          result.set(i, arg);
        }
        return result;
      }
    }
    return F.NIL;
  }

  public static IExpr imaginaryPart(final IExpr expr, boolean unequalsZero) {
    IExpr imPart = expr.im();
    if (unequalsZero) {
      if (imPart.isZero()) {
        return F.NIL;
      }
    }
    if (imPart.isNumber() || imPart.isFree(S.Im)) {
      return imPart;
    }
    return F.NIL;
  }

  /**
   * Initialize the serialized Rubi integration rules from ressource <code>/ser/integrate.ser</code>
   * .
   *
   * @param symbol
   */
  public static void initSerializedRules(final ISymbol symbol) {
    EvalEngine engine = EvalEngine.get();
    boolean oldPackageMode = engine.isPackageMode();
    boolean oldTraceMode = engine.isTraceMode();

    engine.setPackageMode(true);
    engine.setTraceMode(false);
    try (
        InputStream in = AbstractFunctionEvaluator.class.getResourceAsStream(
            "/ser/" + symbol.getSymbolName().toLowerCase(Locale.ENGLISH) + ".ser");
        ObjectInputStream ois = new ObjectInputStream(in);) {
      // InputStream in = new FileInputStream("c:\\temp\\ser\\" +
      // symbol.getSymbolName() + ".ser");
      // read files with BufferedInputStream to improve performance
      // ObjectInputStream ois = new ObjectInputStream(new
      // BufferedInputStream(in));
      symbol.readRules(ois);
    } catch (IOException | ClassNotFoundException e) {
    } finally {
      engine.setPackageMode(oldPackageMode);
      engine.setTraceMode(oldTraceMode);
    }
  }

  /**
   * Return <code>true</code> if the <code>expression</code> is considered having a <i>negative
   * value</i>
   *
   * @param expression
   * @param checkTimesPlus check <code>Times(...)</code> and <code>Plus(...)</code> expressions
   * @return
   */
  private static boolean isNegativeValued(final IExpr expression, boolean checkTimesPlus) {
    if (expression.isNumber()) {
      return ((INumber) expression).complexSign() < 0;
    } else if (expression.isAST()) {
      if (checkTimesPlus && expression.isTimes()) {
        IExpr arg1 = expression.first();
        // see github #110: checking for arg1.isNegative() will trigger infinite recursion!
        if (arg1.isNumber()) {
          if (((INumber) arg1).complexSign() < 0) {
            return true;
          }
        } else if (arg1.isNegativeInfinity()) {
          return true;
        }
      } else if (checkTimesPlus && expression.isPlus()) {
        IAST plusAST = ((IAST) expression);
        IExpr arg1 = plusAST.arg1();
        if (arg1.isNumber()) {
          if (((INumber) arg1).complexSign() < 0) {
            return true;
          }
        } else if (arg1.isNegativeInfinity()
            || (arg1.isTimes() && isNegativeValued(arg1, checkTimesPlus))) {
          return true;
        }
      } else if (expression.isDirectedInfinity() && expression.isAST1()) {
        IExpr arg1 = expression.first();
        if (arg1.isMinusOne() || arg1.isNegativeImaginaryUnit()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Return <code>true</code> if the number of negative terms of the <code>ast</code> expression
   * <code>countWeight</code> is greater than the half of the number of the arguments of <code>ast
   * </code>. I.e. <code>int halfSize = ast.size() / 2; return countWeight > halfSize;</code>
   *
   * @param ast
   * @param checkTimesPlus check <code>Times(...)</code> and <code>Plus(...)</code> expressions
   */
  public static boolean isNegativeWeighted(final IAST ast, boolean checkTimesPlus) {
    return isNegativeWeighted(ast, checkTimesPlus, ast.size() / 2);
  }

  /**
   * Return the number of negative terms of the <code>ast</code> expression.
   *
   * @param ast
   * @param checkTimesPlus check <code>Times(...)</code> and <code>Plus(...)</code> expressions
   * @param maxNegativeExpr maximum number of negative valued terms which have to be found before
   *        returning <code>true</code>
   */
  public static boolean isNegativeWeighted(final IAST ast, boolean checkTimesPlus,
      int maxNegativeExpr) {
    int count = maxNegativeExpr - 1;
    for (int i = 1; i < ast.size(); i++) {
      if (isNegativeValued(ast.get(i), checkTimesPlus)) {
        if (--count < 0) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Split plusAST into two parts, a "rest" and a multiple of Pi/2. This assumes plusAST to be an
   * Plus() expression. The multiple of Pi/2 returned in the second position is always a IRational
   * number.
   *
   * @param plusAST
   * @param engine
   * @return <code>F.NIL</code> if no multiple is found.
   */
  public static IAST peelOff(final IAST plusAST, final EvalEngine engine) {
    IRational k = null;
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr temp = plusAST.get(i);
      if (temp == S.Pi) {
        k = F.C1;
        break;
      }
      if (temp.isTimes2()) {
        if (temp.first().isRational() && temp.second() == S.Pi) {
          k = (IRational) temp.first();
          break;
        }
      }
    }
    if (k != null) {
      IASTMutable result = F.binaryAST2(S.List, plusAST, F.C0);
      IExpr m1 = F.Times(k.mod(F.C1D2), S.Pi);
      IExpr m2 = S.Subtract.of(engine, F.Times(k, S.Pi), m1);
      result.set(1, S.Subtract.of(engine, plusAST, m2));
      result.set(2, m2);
      return result;
    }
    return F.NIL;
  }

  /**
   * This assumes plusAST to be an Plus() expression. The multiple of Pi returned is a IRational
   * number or assumed to be an expression with Integer result.
   *
   * @param plusAST
   * @param engine
   * @return <code>F.NIL</code> if no multiple is found, otherwise return <code>
   *     List(rational-number, argument)</code>
   */
  public static IAST peelOffPlusI(final IAST plusAST, final EvalEngine engine) {
    for (int i = 1; i < plusAST.size(); i++) {
      final IExpr arg = plusAST.get(i);
      if (arg.isTimes()) {
        IExpr peeled = peelOfTimes((IAST) arg, S.Pi);
        if (peeled.isPresent()) {
          IExpr x = S.Times.of(engine, F.CNI, peeled);
          if (x.isRational() || x.isIntegerResult()) {
            return F.list(x, arg);
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * This method assumes plusAST to be a Plus() expression. The multiple of Pi returned is a
   * IRational number or assumed to be an expression with Integer result.
   *
   * @param plusAST
   * @param engine
   * @return <code>F.NIL</code> if no multiple is found.
   */
  public static IExpr peelOffPlusRational(final IAST plusAST, final EvalEngine engine) {
    IExpr k = null;
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr temp = plusAST.get(i);
      if (temp == S.Pi) {
        k = F.C1;
        return k;
      }
      if (temp.isTimes()) {
        IExpr peeled = peelOfTimes((IAST) temp, S.Pi);
        if (peeled.isPresent()) {
          if (peeled.isRational() || peeled.isIntegerResult()) {
            // k = temp.first();
            return peeled;
          }
        }
      }
    }
    return null;
  }

  /**
   * Try to split a periodic part from the Times() expression: <code>result == timesAST / period
   * </code>
   *
   * @param astTimes
   * @param period
   * @return <code>F.NIL</code> if no periodicity was found
   */
  public static IExpr peelOfTimes(final IAST astTimes, final IExpr period) {
    for (int i = 1; i < astTimes.size(); i++) {
      if (astTimes.get(i).equals(period)) {
        return astTimes.splice(i).oneIdentity1();
      }
    }
    return F.NIL;
  }

  /**
   * Try to split a periodic part from the Times() expression: <code>result == timesAST / period
   * </code>
   *
   * @param astTimes
   * @param period1
   * @param period2
   * @return <code>F.NIL</code> if no periodicity was found
   */
  public static IExpr peelOfTimes(final IAST astTimes, final IExpr period1, final IExpr period2) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < astTimes.size(); i++) {
      if (astTimes.get(i).equals(period1)) {
        result = astTimes.copyAppendable();
        result.remove(i);
        for (int j = 1; j < result.size(); j++) {
          if (result.get(j).equals(period2)) {
            result.remove(j);
            return result;
          }
        }
        return F.NIL;
      }
    }
    return F.NIL;
  }

  private static IExpr pureImaginaryPart(final IExpr expr) {
    if (expr.isComplex() && ((IComplex) expr).re().isZero()) {
      IComplex compl = (IComplex) expr;
      return compl.im();
    }
    if (expr.isTimes()) {
      IAST times = ((IAST) expr);
      IExpr arg1 = times.arg1();
      if (arg1.isComplex() && ((IComplex) arg1).re().isZero()) {
        return times.setAtCopy(1, ((IComplex) arg1).im());
      }
    }
    return F.NIL;
  }

  public static IExpr realPart(final IExpr expr, boolean unequalsZero) {
    IExpr rePart = expr.re();
    if (unequalsZero) {
      if (rePart.isZero()) {
        return F.NIL;
      }
    }
    if (rePart.isNumber() || rePart.isFree(S.Re)) {
      return rePart;
    }
    return F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public abstract IExpr evaluate(final IAST ast, final EvalEngine engine);

  /** {@inheritDoc} */
  @Override
  public void setUp(final ISymbol newSymbol) {

    if (Config.SERIALIZE_SYMBOLS && newSymbol.containsRules()) {
      try (
          FileOutputStream out =
              new FileOutputStream("c:\\temp\\ser\\" + newSymbol.getSymbolName() + ".ser");
          ObjectOutputStream oos = new ObjectOutputStream(out);) {
        newSymbol.writeRules(oos);
      } catch (IOException e) {
      }
    }
  }
}
