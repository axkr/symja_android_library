package org.matheclipse.core.expression;

import java.util.IdentityHashMap;
import java.util.List;
import org.matheclipse.core.basic.RuleConfig;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.form.output.WolframFormFactory;
import org.matheclipse.core.generic.GenericPair;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.PatternMatcherEquals;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.parser.client.ParserConfig;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;

/**
 * Represents the <b>Options Pattern</b> ({@code OptionsPattern[]} or
 * {@code name:OptionsPattern[]}).
 * <p>
 * This class implements a specialized sequence pattern used to match a sequence of <b>options</b>
 * (expressions with head {@code Rule} or {@code RuleDelayed}) at the end of a function call. It
 * corresponds to the {@code OptionsPattern[]} construct.
 * </p>
 *
 * <h3>1. Functionality</h3>
 * <p>
 * When a function is defined with {@code OptionsPattern[]}, it accepts zero or more optional rules
 * after its required arguments. These rules are typically used to configure the behavior of the
 * function.
 * </p>
 * <ul>
 * <li><b>Matching:</b> Matches a sequence of arguments where each argument is a {@code Rule}
 * ({@code ->}) or {@code RuleDelayed} ({@code :>}).</li>
 * <li><b>Validation:</b> If written as {@code OptionsPattern[Symbol]}, it may check if the passed
 * options are valid for that specific {@code Symbol}.</li>
 * <li><b>Retrieval:</b> The values of these options are typically retrieved inside the function
 * body using {@code OptionValue[...]}.</li>
 * </ul>
 *
 * <h3>2. Variable Binding</h3>
 * <p>
 * Like other patterns, {@code OptionsPattern} can be named (e.g., {@code opt : OptionsPattern[]}).
 * If named, the variable {@code opt} is bound to the list of matched rules. However, it is more
 * common to leave it unnamed and access values via {@code OptionValue}.
 * </p>
 *
 * <h3>3. Usage Examples</h3>
 *
 * <h4>Basic Usage</h4>
 * 
 * <pre>
 * // Define f with required argument 'x' and optional rules
 * // f[x_, OptionsPattern[]] := OptionValue[opt1]
 *
 * // Call: f[10, opt1 -> 5, opt2 -> "A"]
 * // x matches 10
 * // OptionsPattern[] matches the sequence (opt1 -> 5, opt2 -> "A")
 * </pre>
 *
 * <h4>Usage with Defaults</h4>
 * 
 * <pre>
 * // Assume Options[f] = {Method -> "Default"}
 * // f[x_, OptionsPattern[]] := ...
 *
 * // Calling f[x] (no options) matches successfully.
 * // OptionValue[Method] would return "Default".
 * </pre>
 *
 * @see org.matheclipse.core.expression.AbstractPatternSequence
 */
public class OptionsPattern extends AbstractPatternSequence {

  private static final long serialVersionUID = 1086461999754718513L;

  public static void extractRules(IExpr x, IASTAppendable optionsPattern) {
    if (x != null) {
      if (x.isSequence() || x.isList()) {
        ((IAST) x).forEach(arg -> extractRules(arg, optionsPattern));
      } else if (x.isRuleAST()) {
        if (x.first().isSymbol()) {
          String name = ((ISymbol) x.first()).getSymbolName();
          optionsPattern.append(F.binaryAST2(x.topHead(), name, x.second()));
        } else {
          optionsPattern.append(x);
        }
      }
    }
  }

  /**
   * The value of the definition <code>Options(symbol)</code>, without the options which
   * <code>SetOptions</code> gave to a built-in symbol.
   */
  public static IExpr defaultOptions(ISymbol symbol) {
    RulesData rules = symbol.getRulesData();
    PatternMatcherEquals matcher =
        rules == null ? null : rules.getEqualDownRules().get(F.Options(symbol));
    if (matcher == null) {
      return F.CEmptyList;
    }
    IExpr options = matcher.getRHS();
    if (!options.isList() && !options.isRuleAST()) {
      // a delayed definition such as Options(f) := Options(g) stores the unevaluated right-hand
      // side; its value is the option list
      options = EvalEngine.get().evaluate(options);
    }
    return options;
  }

  /**
   * Returns a list of the default options of a symbol defined by
   * <code>Option(f)={a-&gt;b,...}</code>.
   *
   * @param symbol
   * @param optionValueRules convert to &quot;string&quot;" rules, suitable for <code>OptionValue
   *     </code>
   * @return
   */
  public static IAST optionsList(ISymbol symbol, boolean optionValueRules) {
    IExpr options = EvalEngine.hasBuiltinOptions() && symbol.isBuiltInSymbol()
        ? EvalEngine.get().getBuiltinOptions(symbol)
        : null;
    if (options == null) {
      options = defaultOptions(symbol);
    }
    if (optionValueRules) {
      IASTAppendable result = F.ListAlloc(10);
      extractRules(options, result);
      return result;
    }
    return options.makeList();
  }

  public static OptionsPattern valueOf(final ISymbol symbol) {
    return valueOf(symbol, F.NIL);
  }

  public static OptionsPattern valueOf(final ISymbol symbol, IExpr defaultOptions) {
    OptionsPattern p = new OptionsPattern();
    p.fSymbol = symbol;
    p.fDefault = false;
    p.fZeroArgsAllowed = true;
    p.fDefaultOptions = defaultOptions;
    p.fOptionsPatternHead = null;
    return p;
  }

  protected IExpr fDefaultOptions = F.NIL;

  private ISymbol fOptionsPatternHead = null;

  protected OptionsPattern() {
    super();
  }

  /**
   * Add the options matched by this pattern to the options of its head on the options stack. The
   * rules of <code>x</code> come first, in their order also when lists of rules are mixed with
   * rules, so that the first rule of an option is its value; the defaults of the pattern follow
   * once after all of them.
   *
   * @param x a rule, a list of rules or a sequence of rules and lists of rules
   * @param engine the evaluation engine
   */
  public void addOptionsPattern(@Nonnull IExpr x, @Nonnull EvalEngine engine) {
    IdentityHashMap<ISymbol, IASTAppendable> optionsPatternMap = engine.peekOptionsStack();
    IASTAppendable list = optionsList(optionsPatternMap);
    appendRules(x, list);
    IExpr defaultOptions = getDefaultOptions();
    if (defaultOptions.isPresent()) {
      extractDefaults(defaultOptions, list);
    }
  }

  /** The list of the options of the head of this pattern in <code>optionsPatternMap</code>. */
  private IASTAppendable optionsList(IdentityHashMap<ISymbol, IASTAppendable> optionsPatternMap) {
    IASTAppendable list = optionsPatternMap.get(getOptionsPatternHead());
    if (list == null) {
      list = F.ListAlloc(10);
      optionsPatternMap.put(getOptionsPatternHead(), list);
    }
    return list;
  }

  /** Append the rules of <code>x</code>, a rule or nested lists and sequences of rules. */
  private static void appendRules(IExpr x, IASTAppendable list) {
    if (x.isSequence() || x.isList()) {
      ((IAST) x).forEach(arg -> appendRules(arg, list));
    } else if (x.isRuleAST()) {
      IAST rule = (IAST) x;
      if (rule.first().isSymbol()) {
        list.append(
            F.binaryAST2(rule.topHead(), ((ISymbol) rule.first()).getSymbolName(), rule.second()));
      } else {
        list.append(rule);
      }
    }
  }

  @Override
  public int[] addPattern(List<GenericPair<IExpr, IPatternObject>> patternIndexMap) {
    IPatternMap.addPattern(patternIndexMap, this);
    // the ast contains a pattern sequence (i.e. "x__")
    int[] result = new int[2];
    result[0] = EvalFlags.Mask.CONTAINS_PATTERN_SEQUENCE;
    result[1] = RuleConfig.PRIORITY_OPTIONS_PATTERN;
    return result;
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(final IExpr expr) {
    if (expr instanceof OptionsPattern) {
      OptionsPattern optionsPattern = (OptionsPattern) expr;
      if (fDefaultOptions.isPresent() && optionsPattern.fDefaultOptions.isPresent()) {
        int cp = fDefaultOptions.compareTo(optionsPattern.fDefaultOptions);
        if (cp != 0) {
          return cp;
        }
      } else {
        if (fDefaultOptions != optionsPattern.fDefaultOptions) {
          return fDefaultOptions.isPresent() ? 1 : -1;
        }
      }
    }
    return super.compareTo(expr);
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public boolean equivalent(final IPatternObject patternExpr2, final IPatternMap pm1,
      IPatternMap pm2) {
    return super.equivalent(patternExpr2, pm1, pm2)
        && fDefaultOptions.equals(((OptionsPattern) patternExpr2).fDefaultOptions);
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof OptionsPattern) {
      OptionsPattern pattern = (OptionsPattern) obj;
      if (fSymbol == null) {
        if (pattern.fSymbol == null) {
          if (fDefault == pattern.fDefault && fZeroArgsAllowed == pattern.fZeroArgsAllowed) {
            return fDefaultOptions.equals(pattern.fDefaultOptions);
          }
        }
        return false;
      }
      if (fSymbol.equals(pattern.fSymbol) && fDefault == pattern.fDefault
          && fZeroArgsAllowed == pattern.fZeroArgsAllowed) {
        return fDefaultOptions.equals(pattern.fDefaultOptions);
      }
    }
    return false;
  }

  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder();

    if (fSymbol != null) {
      buf.append("Pattern");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');

      buf.append(fSymbol.fullFormString());
      buf.append(',');
      buf.append(optionsPatternAST().fullFormString());
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
    } else {
      buf.append(optionsPatternAST().fullFormString());
    }
    return buf.toString();
  }

  /** <code>OptionsPattern()</code>, or <code>OptionsPattern(defaults)</code> with its defaults. */
  private IAST optionsPatternAST() {
    return fDefaultOptions.isPresent() ? F.unaryAST1(S.OptionsPattern, fDefaultOptions)
        : F.headAST0(S.OptionsPattern);
  }

  public IExpr getDefaultOptions() {
    return fDefaultOptions;
  }

  @Override
  public IExpr getHeadTest() {
    return null;
  }

  public ISymbol getOptionsPatternHead() {
    return fOptionsPatternHead;
  }

  @Override
  public int hashCode() {
    return (fSymbol == null) ? 213 : 37 + fSymbol.hashCode();
  }

  @Override
  public boolean isConditionMatchedSequence(IAST sequence, IPatternMap patternMap) {
    return patternMap.setValue(this, sequence);
  }

  @Override
  public boolean isOptionsPattern() {
    return true;
  }

  @Override
  public boolean matchPatternSequence(final IAST sequence, IPatternMap patternMap,
      ISymbol optionsPatternHead) {
    // if (!isConditionMatchedSequence(sequence, patternMap)) {
    // return false;
    // }
    // The head is remembered, not required. One OptionsPattern object can serve several symbols:
    // instantiating a Module which defines a rule on a local symbol substitutes the renamed symbol
    // into the held body but hands every instantiation the same pattern objects. Refusing a head
    // other than the one remembered meant the first instantiation claimed the object and the
    // options of every later one were filed under the wrong symbol and never found again.
    if (sequence.size() == 1) {
      this.fOptionsPatternHead = optionsPatternHead;
      return patternMap.setValue(this, sequence);
    }
    for (int i = 1; i < sequence.size(); i++) {
      IExpr ruleAST = ruleASTRecursive(sequence.get(i));
      if (ruleAST.isNIL()) {
        return false;
      }
    }

    IExpr value = patternMap.getValue(this);
    if (value != null) {
      if (value.isList() || value.isSequence()) {
        IAST list = (IAST) value;
        for (int i = 1; i < list.size(); i++) {
          IExpr ruleAST = ruleASTRecursive(list.get(i));
          if (ruleAST.isNIL()) {
            return false;
          }
        }
      } else {
        IExpr ruleAST = ruleASTRecursive(value);
        if (ruleAST.isNIL()) {
          return false;
        }
      }
      this.fOptionsPatternHead = optionsPatternHead;
      return true;
    }
    this.fOptionsPatternHead = optionsPatternHead;
    return patternMap.setValue(this, sequence);
  }

  /**
   * Return the argument if it can stand for options: a {@link S#Rule} or {@link S#RuleDelayed},
   * or a possibly empty or nested list of them, like the <code>{}</code> which
   * <code>FilterRules(...)</code> gives when no option is left.
   *
   * @param arg
   * @return the argument or {@link F#NIL} if it is not an option
   */
  private static IExpr ruleASTRecursive(IExpr arg) {
    if (arg.isRuleAST()) {
      return arg;
    }
    if (arg.isList()) {
      IAST list = (IAST) arg;
      for (int i = 1; i < list.size(); i++) {
        if (ruleASTRecursive(list.get(i)).isNIL()) {
          return F.NIL;
        }
      }
      return arg;
    }
    return F.NIL;
  }

  /**
   * @param rule may be <code>null</code>
   */
  public void optionsPattern(@Nullable IAST rule,
      IdentityHashMap<ISymbol, IASTAppendable> optionsPatternMap) {
    IASTAppendable list = optionsList(optionsPatternMap);
    if (rule != null) {
      appendRules(rule, list);
    }
    IExpr defaultOptions = getDefaultOptions();
    if (defaultOptions.isPresent()) {
      extractDefaults(defaultOptions, list);
    }
  }

  /**
   * Append the defaults of <code>OptionsPattern(spec)</code>. A symbol in <code>spec</code> stands
   * for its current <code>Options</code>, read when the rule applies.
   */
  private static void extractDefaults(IExpr spec, IASTAppendable list) {
    if (spec.isSymbol()) {
      extractRules(optionsList((ISymbol) spec, true), list);
    } else if (spec.isList()) {
      ((IAST) spec).forEach(arg -> extractDefaults(arg, list));
    } else if (spec.isRuleAST()) {
      extractRules(spec, list);
    }
  }

  @Override
  public ISymbol head() {
    // "OptionsPattern()", but "opts:OptionsPattern()" is Pattern(opts, OptionsPattern())
    return fSymbol == null ? S.OptionsPattern : S.Pattern;
  }

  /** {@inheritDoc} */
  @Override
  public IAST toFullFormAST() {
    if (fSymbol == null) {
      return optionsPatternAST();
    }
    // "opts:OptionsPattern()" is Pattern(opts, OptionsPattern())
    return F.binaryAST2(S.Pattern, fSymbol, optionsPatternAST());
  }

  @Override
  public String toString() {
    final StringBuilder buffer = new StringBuilder();
    if (fSymbol != null) {
      buffer.append(fSymbol.toString());
      buffer.append(':');
    }
    buffer.append("OptionsPattern(");
    if (fDefaultOptions.isPresent()) {
      buffer.append(fDefaultOptions.toString());
    }
    buffer.append(')');
    return buffer.toString();
  }

  @Override
  public String toWolframString() {
    final StringBuilder buffer = new StringBuilder();
    if (fSymbol != null) {
      buffer.append(WolframFormFactory.get().toString(fSymbol));
      buffer.append(':');
    }
    buffer.append("OptionsPattern[");
    if (fDefaultOptions.isPresent()) {
      buffer.append(WolframFormFactory.get().toString(fDefaultOptions));
    }
    buffer.append(']');
    return buffer.toString();
  }
}
