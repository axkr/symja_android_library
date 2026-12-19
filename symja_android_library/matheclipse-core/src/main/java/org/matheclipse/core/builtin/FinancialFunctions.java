package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

public class FinancialFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.EffectiveInterest.setEvaluator(new EffectiveInterest());
      S.TimeValue.setEvaluator(new TimeValue());
      S.Annuity.setEvaluator(new Annuity());
      S.AnnuityDue.setEvaluator(new AnnuityDue());
      S.FinancialBond.setEvaluator(new FinancialBond());
      S.FinancialDerivative.setEvaluator(new FinancialDerivative());
    }
  }

  private static class Annuity extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private static class AnnuityDue extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private static class EffectiveInterest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr a = ast.arg1();
      if (ast.size() == 2) {
        int dim = a.isVector();
        if (dim >= 0) {
          IExpr normal = a.normal(false);
          if (normal.isList()) {
            IAST l = ((IAST) normal).map(x -> x.inc(), 1);
            return
            // [$ -1 + GeometricMean(l) $]
            F.Plus(F.CN1, F.GeometricMean(l)); // $$;
          }
        }
        return F.NIL;
      }
      if (ast.size() == 3) {
        final IExpr b = ast.arg2();
        int length = a.isVector();
        if (length >= 0) {
          IExpr normal = a.normal(false);
          if (normal.isList()) {
            return ((IAST) normal).map(x -> effectiveInterestFormula(x, b));
          }
          return F.NIL;
        }
        int[] dim = a.isMatrix(false);
        if (dim != null) {
          if (dim[1] == 2) {
            IExpr normal = a.normal(false);
          }
          return F.NIL;
        }
        if (!a.isList()) {
          return effectiveInterestFormula(a, b);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    private IExpr effectiveInterestFormula(IExpr a, IExpr b) {
      if (b.isZero()) {
        return
        // [$ -1 + E^a $]
        F.Plus(F.CN1, F.Exp(a)); // $$;
      }
      return //
      // [$ -1 + (1 + a*b)^(1/b) $]
      F.Plus(F.CN1, F.Power(F.Plus(F.C1, F.Times(a, b)), F.Power(b, F.CN1))); // $$;
    }
  }

  private static class TimeValue extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.argSize() >= 3 ? ast.arg3() : F.C0;
      if (a.isAST(S.Annuity, 3, 4) || a.isAST(S.AnnuityDue, 3, 4)) {
        IAST annuity = (IAST) a;
        IExpr payment = annuity.arg1();
        if (payment.isList()) {
          return payment.isList2() ? annuityWithEndPayments(annuity, b, c) : F.NIL;
        }
        if (b.isZero()) {
          // without interest the value is the sum of the payments at any time
          IExpr interval = annuity.argSize() == 3 ? annuity.arg3() : F.C1;
          return F.Times(payment, annuity.arg2(), F.Power(interval, F.CN1));
        }
      }
      // CPD-OFF generated annuity formulas
      if (a.isAST(S.Annuity, 3, 4)) {
        // https://en.wikipedia.org/wiki/Annuity
        IAST annuity = (IAST) a;
        try {
          IExpr q = F.C1;
          if (annuity.size() == 4) {
            q = annuity.arg3();
          }
          IExpr p = annuity.arg1();
          IExpr t = annuity.arg2();

          if (c.isZero()) {
            return //
            // [$ -((p - p/((1 + b)^q)^(t/q))/(1 - (1 + b)^q)) $]
            F.Times(F.CN1, F.Power(F.Subtract(F.C1, F.Power(F.Plus(F.C1, b), q)), F.CN1),
            // CPD-ON
                F.Plus(p,
                    F.Times(F.CN1,
                        F.Power(F.Power(F.Power(F.Plus(F.C1, b), q), F.Times(F.Power(q, F.CN1), t)),
                            F.CN1),
                        p))); // $$;
          }

          return //
          // [$ (p*((1 + b)^q)^(-(t/q) + c/q)*(-1 + ((1 + b)^q)^(t/q)))/(-1 + (1 +
          // b)^q) $]
          F.Times(F.Power(F.Plus(F.CN1, F.Power(F.Plus(F.C1, b), q)), F.CN1),
              F.Power(F.Power(F.Plus(F.C1, b), q),
                  // CPD-OFF generated annuity formulas
                  F.Plus(F.Times(F.CN1, F.Power(q, F.CN1), t), F.Times(c, F.Power(q, F.CN1)))),
              F.Plus(F.CN1, F.Power(F.Power(F.Plus(F.C1, b), q), F.Times(F.Power(q, F.CN1), t))),
              p); // $$;

        } catch (RuntimeException rex) {
        // CPD-ON
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.TimeValue, rex, engine);
        }
      }
      // CPD-OFF generated annuity formulas
      if (a.isAST(S.AnnuityDue, 3, 4)) {
        // https://en.wikipedia.org/wiki/Annuity
        IAST annuity = (IAST) a;
        try {
          IExpr q = F.C1;
          if (annuity.size() == 4) {
            q = annuity.arg3();
          }
          IExpr p = annuity.arg1();
          IExpr t = annuity.arg2();

          if (c.isZero()) {
            return //
            // [$ (p*((1 + b)^q)^(1 - t/q)*(-1 + ((1 + b)^q)^(t/q)))/(-1 + (1 + b)^q) $]
            F.Times(F.Power(F.Plus(F.CN1, F.Power(F.Plus(F.C1, b), q)), F.CN1),
            // CPD-ON
                F.Plus(F.CN1, F.Power(F.Power(F.Plus(F.C1, b), q), F.Times(F.Power(q, F.CN1), t))),
                F.Power(F.Power(F.Plus(F.C1, b), q),
                    F.Plus(F.C1, F.Times(F.CN1, F.Power(q, F.CN1), t))),
                p); // $$;
          } else {
            return //
            // [$ (p*((1 + b)^q)^(1 - t/q + c/q)*(-1 + ((1 + b)^q)^(t/q)))/(-1 + (1 +
            // b)^q) $]
            F.Times(F.Power(F.Plus(F.CN1, F.Power(F.Plus(F.C1, b), q)), F.CN1),
                F.Power(F.Power(F.Plus(F.C1, b), q),
                    // CPD-OFF generated annuity formulas
                    F.Plus(F.C1, F.Times(F.CN1, F.Power(q, F.CN1), t),
                        F.Times(c, F.Power(q, F.CN1)))),
                F.Plus(F.CN1, F.Power(F.Power(F.Plus(F.C1, b), q), F.Times(F.Power(q, F.CN1), t))),
                p); // $$;
          }
          // CPD-ON

        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.TimeValue, rex, engine);
        }
      }
      if (a.isAST(S.Cashflow, 2, 3) && !b.isList() && !c.isList()) {
        return cashflowValue((IAST) a, b, c);
      }
      if (!a.isAST() && !b.isAST() && !c.isAST()) {
        int cInt = c.toIntDefault();
        if (cInt >= 0) {
          if (a.isNumber() && b.isNumber()) {
            return (b.plus(F.C1)).pow(cInt).times(a);
          }
        }
        return //
        // [$ a*(1 + b)^c $]
        F.Times(a, F.Power(F.Plus(F.C1, b), c)); // $$;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * The value at the time <code>c</code> of an annuity <code>Annuity({p, {first, last}}, t, q)</code>
   * with the additional payments <code>first</code> at the time <code>0</code> and
   * <code>last</code> at the time <code>t</code>, or of <code>Annuity({p, first}, t, q)</code>
   * without a last payment.
   *
   * @param rate the interest rate
   */
  private static @AllowNIL IExpr annuityWithEndPayments(IAST annuity, IExpr rate, IExpr c) {
    IExpr ends = annuity.arg1().second();
    if (!ends.isList()) {
      ends = F.list(ends, F.C0);
    } else if (!ends.isList2()) {
      return F.NIL;
    }
    IExpr growth = F.Plus(F.C1, rate);
    IAST payments = annuity.setAtCopy(1, annuity.arg1().first());
    return F.Plus(F.ternaryAST3(S.TimeValue, payments, rate, c),
        F.Times(ends.first(), F.Power(growth, c)),
        F.Times(ends.second(), F.Power(growth, F.Subtract(c, annuity.arg2()))));
  }

  /**
   * The value at the time <code>t</code> of a <code>Cashflow({c0, c1, ...})</code> with the
   * amount <code>c_k</code> at the time <code>k</code>, of <code>Cashflow({c0, c1, ...}, q)</code>
   * at the times <code>k*q</code> or of <code>Cashflow({{t0, c0}, {t1, c1}, ...})</code>, at the
   * interest rate <code>i</code>: <code>Sum(c_k*(1+i)^(t-t_k))</code>.
   */
  private static @AllowNIL IExpr cashflowValue(IAST cashflow, IExpr i, IExpr t) {
    if (!cashflow.arg1().isList()) {
      return F.NIL;
    }
    IAST flows = (IAST) cashflow.arg1();
    IExpr interval = cashflow.argSize() == 2 ? cashflow.arg2() : F.C1;
    boolean pairs = flows.argSize() > 0 && flows.forAll(x -> x.isList2());
    if (!pairs && flows.exists(x -> x.isList())) {
      return F.NIL;
    }
    if (pairs && cashflow.argSize() == 2) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(flows.argSize());
    for (int k = 1; k <= flows.argSize(); k++) {
      IExpr flow = flows.get(k);
      IExpr time = pairs ? flow.first() : F.Times(F.ZZ(k - 1), interval);
      IExpr amount = pairs ? flow.second() : flow;
      sum.append(F.Times(amount, F.Power(F.Plus(F.C1, i), F.Subtract(t, time))));
    }
    return sum.oneIdentity0();
  }

  /** The left hand sides of a list of rules. */
  static IAST keys(IExpr rules) {
    if (!rules.isList()) {
      return F.CEmptyList;
    }
    IASTAppendable result = F.ListAlloc(rules.argSize());
    for (IExpr rule : (IAST) rules) {
      if (rule.isRuleAST()) {
        result.append(rule.first());
      }
    }
    return result;
  }

  /** The value of the rule <code>key -&gt; value</code> in a list of rules, or <code>null</code>. */
  static IExpr lookup(IExpr rules, String key) {
    if (!rules.isList()) {
      return null;
    }
    for (IExpr rule : (IAST) rules) {
      if (rule.isRuleAST() && rule.first().isString(key)) {
        return rule.second();
      }
    }
    return null;
  }

  /** The names of the Greeks in the order <code>"Greeks"</code> gives them. */
  private static final String[] GREEKS = {"Delta", "Gamma", "Rho", "Theta", "Vega"};

  /**
   * <code>FinancialDerivative({"European", "Call"|"Put"}, {"StrikePrice" -&gt; k, "Expiration"
   * -&gt; t}, {"InterestRate" -&gt; r, "Volatility" -&gt; v, "CurrentPrice" -&gt; s, "Dividend"
   * -&gt; q}, prop)</code> - the Black-Scholes-Merton value (<code>"Value"</code>, the default) or a
   * Greek (<code>"Delta"</code>, <code>"Gamma"</code>, <code>"Rho"</code>, <code>"Theta"</code>,
   * <code>"Vega"</code>) of a European option; <code>"Greeks"</code> gives all Greeks as rules and a
   * list of properties a list. <code>"Theta"</code> is the change of the value per unit of calendar
   * time, the negative derivative by the time to expiration. The parameters must be numeric; the
   * result is a machine number.
   */
  private static class FinancialDerivative extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr instrument = ast.arg1();
      if (!instrument.isList2() || !instrument.first().isString("European")
          || !instrument.second().isString()) {
        return F.NIL;
      }
      boolean call;
      if (instrument.second().isString("Call")) {
        call = true;
      } else if (instrument.second().isString("Put")) {
        call = false;
      } else {
        return F.NIL;
      }
      IExpr k = lookup(ast.arg2(), "StrikePrice");
      IExpr t = lookup(ast.arg2(), "Expiration");
      if (k == null || t == null) {
        // Contract parameter specification `1` does not match that of the contract `2`.
        return Errors.printMessage(S.FinancialDerivative, "checkcp",
            F.list(keys(ast.arg2()), F.List(F.stringx("StrikePrice"), F.stringx("Expiration"))),
            engine);
      }
      IExpr r = lookup(ast.arg3(), "InterestRate");
      IExpr v = lookup(ast.arg3(), "Volatility");
      IExpr s = lookup(ast.arg3(), "CurrentPrice");
      IExpr q = lookup(ast.arg3(), "Dividend");
      if (r == null || v == null || s == null) {
        return F.NIL;
      }
      if (q == null) {
        q = F.C0;
      }
      IASTAppendable nonNumeric = F.ListAlloc();
      for (IExpr rules : new IExpr[] {ast.arg2(), ast.arg3()}) {
        for (IExpr rule : (IAST) rules) {
          if (rule.isRuleAST() && !rule.second().isNumericFunction(true)) {
            nonNumeric.append(rule);
          }
        }
      }
      if (nonNumeric.argSize() > 0) {
        // Parameters `1` cannot have non-numeric values.
        return Errors.printMessage(S.FinancialDerivative, "checknumeric", F.list(nonNumeric),
            engine);
      }
      IExpr property = ast.argSize() == 4 ? ast.arg4() : F.stringx("Value");
      IAST names = property.isList() ? (IAST) property : F.list(property);
      IASTAppendable unknown = F.ListAlloc();
      for (IExpr name : names) {
        if (!name.isString() || (!name.isString("Greeks") && !isProperty(name.toString()))) {
          unknown.append(name);
        }
      }
      if (unknown.argSize() > 0) {
        // Check return parameters: `1`.
        return Errors.printMessage(S.FinancialDerivative, "checkretparam", F.list(unknown),
            engine);
      }
      BlackScholes model = new BlackScholes(call, s, k, t, r, v, q);
      IASTAppendable values = F.ListAlloc(names.argSize());
      for (IExpr name : names) {
        if (name.isString("Greeks")) {
          IASTAppendable rules = F.ListAlloc(GREEKS.length);
          for (String greek : GREEKS) {
            rules.append(F.Rule(F.stringx(greek), model.property(greek)));
          }
          values.append(rules);
        } else {
          values.append(model.property(name.toString()));
        }
      }
      return engine.evalN(property.isList() ? values : values.arg1());
    }

    private static boolean isProperty(String name) {
      return name.equals("Value") || java.util.Arrays.asList(GREEKS).contains(name);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }
  }

  /** The closed forms of the Black-Scholes-Merton model for a European option. */
  private static final class BlackScholes {
    final boolean call;
    final IExpr s;
    final IExpr k;
    final IExpr t;
    final IExpr r;
    final IExpr v;
    final IExpr q;
    final IExpr d1;
    final IExpr d2;

    BlackScholes(boolean call, IExpr s, IExpr k, IExpr t, IExpr r, IExpr v, IExpr q) {
      this.call = call;
      this.s = s;
      this.k = k;
      this.t = t;
      this.r = r;
      this.v = v;
      this.q = q;
      // d1 = (Log(s/k) + (r - q + v^2/2)*t)/(v*Sqrt(t)), d2 = d1 - v*Sqrt(t)
      IExpr volatility = F.Times(v, F.Sqrt(t));
      this.d1 = F.Divide(F.Plus(F.Log(F.Divide(s, k)),
          F.Times(F.Plus(r, F.Negate(q), F.Times(F.C1D2, F.Sqr(v))), t)), volatility);
      this.d2 = F.Subtract(d1, volatility);
    }

    /** The standard normal distribution function. */
    private static IExpr cdf(IExpr x) {
      return F.Times(F.C1D2, F.Erfc(F.Times(F.CN1, x, F.C1DSqrt2)));
    }

    /** The standard normal density. */
    private static IExpr pdf(IExpr x) {
      return F.Divide(F.Exp(F.Times(F.CN1D2, F.Sqr(x))), F.Sqrt(F.Times(F.C2, S.Pi)));
    }

    private IExpr discountedSpot() {
      return F.Times(s, F.Exp(F.Times(F.CN1, q, t)));
    }

    private IExpr discountedStrike() {
      return F.Times(k, F.Exp(F.Times(F.CN1, r, t)));
    }

    /** A property, or <code>null</code> for an unknown name. */
    IExpr property(String name) {
      IExpr sign = call ? F.C1 : F.CN1;
      IExpr n1 = cdf(F.Times(sign, d1));
      IExpr n2 = cdf(F.Times(sign, d2));
      switch (name) {
        case "Value":
          return F.Times(sign,
              F.Subtract(F.Times(discountedSpot(), n1), F.Times(discountedStrike(), n2)));
        case "Delta":
          return F.Times(sign, F.Exp(F.Times(F.CN1, q, t)), n1);
        case "Gamma":
          return F.Divide(F.Times(F.Exp(F.Times(F.CN1, q, t)), pdf(d1)),
              F.Times(s, v, F.Sqrt(t)));
        case "Vega":
          return F.Times(discountedSpot(), pdf(d1), F.Sqrt(t));
        case "Theta":
          return F.Plus(
              F.Negate(F.Divide(F.Times(discountedSpot(), pdf(d1), v), F.Times(F.C2, F.Sqrt(t)))),
              F.Times(sign, F.CN1, r, discountedStrike(), n2),
              F.Times(sign, q, discountedSpot(), n1));
        case "Rho":
          return F.Times(sign, k, t, F.Exp(F.Times(F.CN1, r, t)), n2);
        default:
          return null;
      }
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private FinancialFunctions() {}
}
