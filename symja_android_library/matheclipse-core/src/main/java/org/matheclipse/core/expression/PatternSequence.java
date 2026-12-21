package org.matheclipse.core.expression;

import java.util.List;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.RuleConfig;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.form.output.WolframFormFactory;
import org.matheclipse.core.generic.GenericPair;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAtomicEvaluate;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.parser.client.ParserConfig;

/**
 * Represents a <b>Standard Sequence Pattern</b> ({@code x__} or {@code x___}) which matches a
 * variable number of expressions.
 * <p>
 * This class corresponds to the constructs {@link S#BlankSequence} and {@link S#BlankNullSequence}.
 * It is the most common form of "variable-length" pattern matching, allowing a single pattern
 * object to consume multiple arguments in a function call or list.
 * </p>
 *
 * <h3>1. Syntax and Forms</h3>
 * <ul>
 * <li><b>{@code x__} (BlankSequence):</b> Matches <b>1 or more</b> expressions. <br>
 * <i>Example:</i> {@code f[a, b]} matches {@code f[x__]} with {@code x} bound to the sequence
 * {@code (a, b)}.</li>
 * <li><b>{@code x___} (BlankNullSequence):</b> Matches <b>0 or more</b> expressions. <br>
 * <i>Example:</i> {@code f[]} matches {@code f[x___]} with {@code x} bound to an empty
 * sequence.</li>
 * <li><b>{@code x__Head}:</b> Matches a sequence where <b>every</b> element has the specified
 * {@code Head}. <br>
 * <i>Example:</i> {@code {1, 2, 3}} matches {@code {x__Integer}}, but {@code {1, 2.5}} does
 * not.</li>
 * </ul>
 *
 * <h3>2. Variable Binding</h3>
 * <p>
 * When a match is found, the sequence of expressions is wrapped in a {@link S#Sequence} AST (or
 * kept as a list range) and stored in the {@link IPatternMap}. When substituted into the Right-Hand
 * Side (RHS), the {@link S#Sequence} wrapper is usually flattened, effectively splicing the
 * arguments into the new expression.
 * </p>
 *
 * <h3>3. Usage Examples</h3>
 *
 * <h4>Splitting a List</h4>
 * 
 * <pre>
 * // Define f[first_, rest___] := {first, {rest}}
 * // 'first_' takes the 1st argument (IPattern)
 * // 'rest___' takes the remaining 0 or more arguments (PatternSequence)
 *
 * ISymbol f = F.Dummy("f");
 * ISymbol first = F.Dummy("first");
 * ISymbol rest = F.Dummy("rest");
 *
 * // Create rule
 * // true -> allow zero args
 * IAST lhs = F.unary(f, F.$p(first, null), F.$ps(rest, null, true));
 *
 * // f[1, 2, 3] -> first=1, rest=(2, 3)
 * // Result: {1, {2, 3}}
 * </pre>
 *
 * <h4>Type Constraints</h4>
 * 
 * <pre>
 * // Sum only if all arguments are Integers
 * // sumInts[x__Integer] := Plus[x]
 * </pre>
 *
 * @see org.matheclipse.core.expression.AbstractPatternSequence
 * @see org.matheclipse.core.expression.RepeatedPattern
 */
public class PatternSequence extends AbstractPatternSequence implements IAtomicEvaluate {

  /** */
  private static final long serialVersionUID = 2773651826316158627L;

  /**
   * Create a new PatternSequence.
   *
   * @param symbol the associated symbol of the pattern sequence. Maybe <code>null</code>.
   * @param check a header check.Maybe <code>null</code>.
   * @param defaultEnabled if <code>true</code> replace with default value, if no matching was
   *        possible
   * @param zeroArgsAllowed if <code>true</code>, 0 arguments are allowed, otherwise the number of
   *        args has to be >= 1.
   * @return a new PatternSequence
   */
  public static PatternSequence valueOf(final ISymbol symbol, final IExpr check,
      final boolean defaultEnabled, boolean zeroArgsAllowed) {
    PatternSequence p = new PatternSequence();
    p.fSymbol = symbol;
    p.fHeadTest = check;
    p.fDefault = defaultEnabled;
    p.fZeroArgsAllowed = zeroArgsAllowed;
    return p;
  }

  /**
   * Create a new PatternSequence.
   *
   * @param symbol the associated symbol of the pattern sequence. Maybe <code>null</code>.
   * @param check a header check.Maybe <code>null</code>.
   * @param zeroArgsAllowed if <code>true</code>, 0 arguments are allowed, otherwise the number of
   *        args has to be >= 1.
   * @return a new PatternSequence
   */
  public static PatternSequence valueOf(final ISymbol symbol, final IExpr check,
      boolean zeroArgsAllowed) {
    PatternSequence p = new PatternSequence();
    p.fSymbol = symbol;
    p.fHeadTest = check;
    p.fZeroArgsAllowed = zeroArgsAllowed;
    return p;
  }

  /**
   * Create a new PatternSequence.
   *
   * @param symbol the associated symbol of the pattern sequence. Maybe <code>null</code>.
   * @param zeroArgsAllowed if <code>true</code>, 0 arguments are allowed, otherwise the number of
   *        args has to be >= 1.
   * @return a new PatternSequence
   */
  public static PatternSequence valueOf(final ISymbol symbol, boolean zeroArgsAllowed) {
    return valueOf(symbol, null, zeroArgsAllowed);
  }

  /** The expression which should check this pattern sequence */
  protected IExpr fHeadTest;

  /**
   * A head test which is an expression is evaluated: <code>BlankSequence(Head(x))</code> is the
   * sequence of the head of <code>x</code>. Inside of <code>Hold</code> the pattern stays as it is.
   */
  @Override
  public @AllowNIL IExpr evaluate(EvalEngine engine) {
    if (fHeadTest != null && fHeadTest.isAST() && getClass() == PatternSequence.class) {
      IExpr headTest = engine.evaluateNIL(fHeadTest);
      if (headTest.isPresent()) {
        return valueOf(fSymbol, headTest, fDefault, fZeroArgsAllowed);
      }
    }
    return F.NIL;
  }

  protected PatternSequence() {
    super();
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof PatternSequence) {
      PatternSequence pattern = (PatternSequence) obj;
      if (fSymbol == null) {
        if (pattern.fSymbol == null) {
          if (fDefault == pattern.fDefault && fZeroArgsAllowed == pattern.fZeroArgsAllowed) {
            if ((fHeadTest != null) && (pattern.fHeadTest != null)) {
              return fHeadTest.equals(pattern.fHeadTest);
            }
            return fHeadTest == pattern.fHeadTest;
          }
        }
        return false;
      }
      if (fSymbol.equals(pattern.fSymbol) && fDefault == pattern.fDefault
          && fZeroArgsAllowed == pattern.fZeroArgsAllowed) {
        if ((fHeadTest != null) && (pattern.fHeadTest != null)) {
          return fHeadTest.equals(pattern.fHeadTest);
        }
        return fHeadTest == pattern.fHeadTest;
      }
    }
    return false;
  }

  @Override
  public IExpr getHeadTest() {
    return fHeadTest;
  }

  @Override
  public int hashCode() {
    return (fSymbol == null) ? 203 : 17 + fSymbol.hashCode();
  }

  @Override
  public CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    if (properties.symbolsAsFactoryMethod) {
      String prefix = SourceCodeProperties.getPrefixF(properties);
      final StringBuilder buffer = new StringBuilder();
      buffer.append(prefix).append("$ps(");
      if (fSymbol == null) {
        buffer.append("(ISymbol)null");
        if (fHeadTest != null) {
          buffer.append(",").append(fHeadTest.internalJavaString(properties, 0, variables));
        }
        if (fDefault) {
          if (fHeadTest == null) {
            buffer.append(",null");
          }
          buffer.append(",true");
        }
      } else {
        buffer.append("\"" + fSymbol.toString() + "\"");
        if (fHeadTest != null) {
          buffer.append(",").append(fHeadTest.internalJavaString(properties, 0, variables));
        }
        if (fDefault) {
          buffer.append(",true");
        }
      }
      return buffer.append(')');
    }
    return toCharSequence();
  }

  @Override
  public ISymbol head() {
    // "__" is BlankSequence(), but "x__" is Pattern(x, BlankSequence())
    return fSymbol == null ? (fZeroArgsAllowed ? S.BlankNullSequence : S.BlankSequence) : S.Pattern;
  }

  /** {@inheritDoc} */
  @Override
  public IAST toFullFormAST() {
    final ISymbol blankHead = fZeroArgsAllowed ? S.BlankNullSequence : S.BlankSequence;
    if (fSymbol == null) {
      // "__" is BlankSequence(), "___" is BlankNullSequence()
      return fHeadTest == null ? F.headAST0(blankHead) : F.unaryAST1(blankHead, fHeadTest);
    }
    // "x__" is Pattern(x, BlankSequence())
    return F.binaryAST2(S.Pattern, fSymbol,
        PatternSequence.valueOf(null, fHeadTest, fZeroArgsAllowed));
  }

  @Override
  public String toString() {
    return toCharSequence().toString();
  }

  @Override
  public String toWolframString() {
    final StringBuilder buffer = new StringBuilder();
    if (fSymbol != null) {
      buffer.append(WolframFormFactory.get().toString(fSymbol));
    }
    buffer.append("__");
    if (fZeroArgsAllowed) {
      buffer.append('_');
    }
    if (fDefault) {
      buffer.append('.');
    }
    if (fHeadTest != null) {
      buffer.append(WolframFormFactory.get().toString(fHeadTest));
    }
    return buffer.toString();
  }

  private CharSequence toCharSequence() {
    final StringBuilder buffer = new StringBuilder();
    if (fSymbol != null) {
      buffer.append(fSymbol.toString());
    }
    buffer.append("__");
    if (fZeroArgsAllowed) {
      buffer.append('_');
    }
    if (fDefault) {
      buffer.append('.');
    }
    if (fHeadTest != null) {
      buffer.append(fHeadTest.toString());
    }
    return buffer;
  }

  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder();
    if (fSymbol == null) {
      buf.append(fZeroArgsAllowed ? "BlankNullSequence" : "BlankSequence");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
      if (fHeadTest != null) {
        buf.append(fHeadTest.fullFormString());
      }
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
    } else {
      // x__ is the pattern x named around a blank sequence
      buf.append("Pattern");
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
      buf.append(fSymbol.toString());
      buf.append(", ");
      buf.append(fZeroArgsAllowed ? "BlankNullSequence" : "BlankSequence");
      if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
        buf.append('(');
      } else {
        buf.append('[');
      }
      if (fHeadTest != null) {
        buf.append(fHeadTest.fullFormString());
      }
      buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? "))" : "]]");
    }

    return buf.toString();
  }

  @Override
  public int[] addPattern(List<GenericPair<IExpr, IPatternObject>> patternIndexMap) {
    IPatternMap.addPattern(patternIndexMap, this);
    // the ast contains a pattern sequence (i.e. "x__")
    int[] result = new int[2];
    result[0] = EvalFlags.Mask.CONTAINS_PATTERN_SEQUENCE;
    result[1] = RuleConfig.PRIORITY_PATTERN_SEQUENCE;
    if (fHeadTest != null) {
      result[1] += RuleConfig.PRIORITY_PATTERN_SEQUENCE_HEADTEST;
    }
    return result;
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(final IExpr expr) {
    if (expr instanceof PatternSequence) {
      if (fSymbol == null) {
        if (((PatternSequence) expr).fSymbol != null) {
          return -1;
        }
      } else if (((PatternSequence) expr).fSymbol == null) {
        return 1;
      } else {
        int cp = fSymbol.compareTo(((PatternSequence) expr).fSymbol);
        if (cp != 0) {
          return cp;
        }
      }

      if (fHeadTest == null) {
        if (((PatternSequence) expr).fHeadTest != null) {
          return -1;
        }
      } else {
        if (((PatternSequence) expr).fHeadTest == null) {
          return 1;
        }
        int cp = fHeadTest.compareTo(((PatternSequence) expr).fHeadTest);
        if (cp != 0) {
          return cp;
        }
      }
      // BlankNullSequence before BlankSequence
      if (fZeroArgsAllowed != ((PatternSequence) expr).fZeroArgsAllowed) {
        return fZeroArgsAllowed ? -1 : 1;
      }
      return 0;
    }
    return PatternSequence.super.compareTo(expr);
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public IPatternSequence withLongest(boolean longest) {
    if (fLongest == longest) {
      return this;
    }
    PatternSequence p = valueOf(fSymbol, fHeadTest, fDefault, fZeroArgsAllowed);
    p.fLongest = longest;
    return p;
  }

  @Override
  public boolean isBlank() {
    return false;
  }

  @Override
  public boolean isConditionMatchedSequence(final IAST sequence, IPatternMap patternMap) {
    if (fHeadTest == null) {
      return patternMap.setValue(this, sequence);
    }
    if (sequence.size() > 1) {
      if (!sequence.arg1().head().equals(fHeadTest)) {
        return false;
      }
      if (fHeadTest instanceof BuiltInSymbol) {
        int requiredMask = UniformFlags.uniformMask((IBuiltInSymbol) fHeadTest);
        if (requiredMask != UniformFlags.NONE && sequence.isUniform(requiredMask)) {
          return patternMap.setValue(this, sequence);
        }
      }

      for (int i = 2; i < sequence.size(); i++) {
        if (!sequence.get(i).head().equals(fHeadTest)) {
          return false;
        }
      }
    }
    return patternMap.setValue(this, sequence);
    // return true;
  }

  /** SymjaMMA operator overloading */
  public boolean isCase(IExpr that) {
    final IPatternMatcher matcher = new PatternMatcher(this);
    if (matcher.test(that)) {
      return true;
    }
    return false;
  }
}
