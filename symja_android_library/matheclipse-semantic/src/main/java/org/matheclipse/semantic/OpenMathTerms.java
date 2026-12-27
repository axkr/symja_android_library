package org.matheclipse.semantic;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.apfloat.Apfloat;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.semantic.OpenMathObject.Application;
import org.matheclipse.semantic.OpenMathObject.Binding;
import org.matheclipse.semantic.OpenMathObject.Int;
import org.matheclipse.semantic.OpenMathObject.Real;
import org.matheclipse.semantic.OpenMathObject.Str;
import org.matheclipse.semantic.OpenMathObject.Symbol;
import org.matheclipse.semantic.OpenMathObject.Variable;

/**
 * The meaning of OpenMath objects as expressions.
 *
 * <p>
 * The graph {@link SymbolOntology} gives the function for a symbol of a content dictionary where
 * both take the same arguments. This class holds the rest: numbers, binders, and the symbols
 * whose arguments differ, such as <code>calculus1.defint</code>.
 */
final class OpenMathTerms {

  /** The most parts of an expression; shared parts of an object count each time. */
  private static final int MAX_NODES = 1_000_000;

  private static final Symbol LAMBDA = Symbol.of("fns1", "lambda");

  private OpenMathTerms() {}

  // ================================================================ objects to expressions

  /** The expression for an object. */
  static IExpr toExpr(OpenMathObject object, EvalEngine engine) {
    return toExpr(object, Map.of(), engine);
  }

  /** The expression for an object, with the given values of its variables. */
  static IExpr toExpr(OpenMathObject object, Map<String, IExpr> values, EvalEngine engine) {
    return new Reader(values, engine).expr(object);
  }

  private static final class Reader {
    private final EvalEngine engine;

    private final SymbolOntology ontology = SymbolOntology.get();

    private int nodes = 0;

    private int depth = 0;

    /** The free variables which stand for something else than a symbol. */
    private final Map<String, IExpr> values;

    Reader(Map<String, IExpr> values, EvalEngine engine) {
      this.values = values;
      this.engine = engine;
    }

    IExpr expr(OpenMathObject object) {
      if (++nodes > MAX_NODES) {
        throw new SemanticException("fmtpars", "the object is too large");
      }
      // an object which is used inside of others adds its depth to theirs
      if (++depth > OpenMathXml.maxDepth()) {
        throw new SemanticException("fmtpars", "the object is nested too deeply");
      }
      IExpr result = convert(object);
      depth--;
      return result;
    }

    private IExpr convert(OpenMathObject object) {
      return switch (object) {
        case Int i -> F.ZZ(i.value());
        case Real r -> r.value() == Double.POSITIVE_INFINITY ? F.CInfinity
            : r.value() == Double.NEGATIVE_INFINITY ? F.CNInfinity
                : Double.isNaN(r.value()) ? S.Indeterminate : F.num(r.value());
        case Str s -> F.stringx(s.value());
        case Variable v -> {
          IExpr value = values.get(v.name());
          yield value == null ? variable(v.name()) : value;
        }
        case Symbol s -> symbol(s);
        case Application a -> application(a);
        case Binding b -> binding(b);
      };
    }

    /** A variable never is a function of the system, whatever its name is. */
    private ISymbol variable(String name) {
      String symbolName = name.replace("`", "");
      if (symbolName.isBlank()) {
        throw new SemanticException("fmtpars", "a variable without a name");
      }
      return F.symbol(symbolName, "Global`", null, engine);
    }

    private IExpr symbol(Symbol symbol) {
      switch (symbol.key()) {
        case "nums1.i":
          return F.CI;
        case "nums1.infinity":
          return F.CInfinity;
        case "set1.emptyset":
          return F.CEmptyList;
        case "list1.list":
        case "set1.set":
          return S.List;
        default:
          ISymbol mapped = ontology.symbol(symbol);
          return mapped != null ? mapped : RdfTerms.url(symbol.address());
      }
    }

    private IExpr binding(Binding b) {
      IASTAppendable variables = F.ListAlloc(b.variables().size());
      b.variables().forEach(name -> variables.append(variable(name)));
      IExpr body = expr(b.body());
      IExpr function = F.binaryAST2(S.Function, variables, body);
      if (b.binder() instanceof Symbol) {
        switch (((Symbol) b.binder()).key()) {
          case "fns1.lambda":
            return function;
          case "quant1.forall":
            return F.binaryAST2(S.ForAll, variables, body);
          case "quant1.exists":
            return F.binaryAST2(S.Exists, variables, body);
          default:
            break;
        }
      }
      return F.unaryAST1(expr(b.binder()), function);
    }

    private IAST exprs(List<OpenMathObject> objects, IExpr head) {
      IASTAppendable result = F.ast(head, objects.size());
      objects.forEach(x -> result.append(expr(x)));
      return result;
    }

    private IExpr application(Application a) {
      IExpr special = F.NIL;
      if (a.head() instanceof Symbol) {
        special = special(((Symbol) a.head()).key(), a.args());
      } else if (a.args().size() == 1 && a.head() instanceof Application
          && ((Application) a.head()).head() instanceof Symbol) {
        // calculus1.diff(f)(x)
        Application operator = (Application) a.head();
        special = calculus(((Symbol) operator.head()).key(), operator.args(), a.args().get(0));
      }
      return special.isPresent() ? special : exprs(a.args(), expr(a.head()));
    }

    /** The parts of a function of one variable: the variable and the value. */
    private record Function1(IExpr variable, IExpr body) {
    }

    private Function1 function(OpenMathObject f) {
      if (f instanceof Binding && ((Binding) f).binder().equals(LAMBDA)
          && ((Binding) f).variables().size() == 1) {
        return new Function1(variable(((Binding) f).variables().get(0)),
            expr(((Binding) f).body()));
      }
      IExpr function = expr(f);
      // a name which the function doesn't use
      String name = "x";
      for (int i = 1; usesName(function, name); i++) {
        name = "x" + i;
      }
      ISymbol x = F.Dummy(name);
      return new Function1(x, F.unaryAST1(function, x));
    }

    private static boolean usesName(IExpr expr, String name) {
      return expr.has(x -> x.isSymbol() && ((ISymbol) x).getSymbolName().equals(name), true);
    }

    /** The derivative or integral of a function at <code>point</code>. */
    private @AllowNIL IExpr calculus(String key, List<OpenMathObject> args, OpenMathObject point) {
      boolean isNth = key.equals("calculus1.nthdiff");
      if (args.size() != (isNth ? 2 : 1)
          || !(isNth || key.equals("calculus1.diff") || key.equals("calculus1.int"))) {
        return F.NIL;
      }
      Function1 f = function(args.get(args.size() - 1));
      IExpr result = isNth ? F.D(f.body, F.list(f.variable, expr(args.get(0))))
          : F.binaryAST2(key.equals("calculus1.int") ? S.Integrate : S.D, f.body, f.variable);
      IExpr at = expr(point);
      return at.equals(f.variable) ? result : F.ReplaceAll(result, F.Rule(f.variable, at));
    }

    /**
     * The expression for a symbol whose arguments differ from those of the function, or
     * {@link F#NIL}.
     */
    private @AllowNIL IExpr special(String key, List<OpenMathObject> args) {
      switch (args.size()) {
        case 1:
          return special1(key, args);
        case 2:
          return special2(key, args, args.get(0), args.get(1));
        case 3:
          return special3(key, args);
        default:
          return specialN(key, args);
      }
    }

    private @AllowNIL IExpr special1(String key, List<OpenMathObject> args) {
      OpenMathObject arg = args.get(0);
      switch (key) {
        case "calculus1.diff":
          return F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), expr(arg));
        case "calculus1.int": {
          Function1 f = function(arg);
          return F.binaryAST2(S.Function, F.list(f.variable),
              F.binaryAST2(S.Integrate, f.body, f.variable));
        }
        case "minmax1.max":
          return extremum(S.Max, expr(arg));
        case "minmax1.min":
          return extremum(S.Min, expr(arg));
        default:
          return specialN(key, args);
      }
    }

    private static IExpr extremum(IBuiltInSymbol function, IExpr set) {
      return set.isList() ? ((IAST) set).setAtCopy(0, function) : F.unaryAST1(function, set);
    }

    private @AllowNIL IExpr special2(String key, List<OpenMathObject> args, OpenMathObject a,
        OpenMathObject b) {
      switch (key) {
        case "nums1.rational":
          if (a instanceof Int && b instanceof Int && ((Int) b).value().signum() != 0) {
            return F.QQ(((Int) a).value(), ((Int) b).value());
          }
          return F.Times(expr(a), F.Power(expr(b), F.CN1));
        case "nums1.based_integer":
          if (a instanceof Int && b instanceof Str) {
            int base = F.ZZ(((Int) a).value()).toIntDefault();
            try {
              return F.ZZ(new BigInteger(((Str) b).value().trim(), base));
            } catch (NumberFormatException ex) {
              return F.NIL;
            }
          }
          return F.NIL;
        case "complex1.complex_cartesian":
          return a instanceof Int && b instanceof Int
              ? F.CC(F.QQ(((Int) a).value(), BigInteger.ONE),
                  F.QQ(((Int) b).value(), BigInteger.ONE))
              : F.Plus(expr(a), F.Times(F.CI, expr(b)));
        case "complex1.complex_polar":
          return F.Times(expr(a), F.Exp(F.Times(F.CI, expr(b))));
        case "arith1.root":
          return F.Power(expr(a), F.Power(expr(b), F.CN1));
        case "integer1.quotient":
          // rounded towards zero
          return F.IntegerPart(F.Divide(expr(a), expr(b)));
        case "integer1.remainder": {
          IExpr n = expr(a);
          IExpr m = expr(b);
          return F.Subtract(n, F.Times(m, F.IntegerPart(F.Divide(n, m))));
        }
        case "integer1.factorof":
        case "integer2.divides":
          return F.binaryAST2(S.Divisible, expr(b), expr(a));
        case "set1.in":
          return element(expr(a), expr(b));
        case "set1.notin":
          return F.Not(element(expr(a), expr(b)));
        case "set1.subset":
          return F.binaryAST2(S.SubsetQ, expr(b), expr(a));
        case "set1.suchthat":
        case "list1.suchthat":
          return F.binaryAST2(S.Select, expr(a), expr(b));
        case "fns2.apply_to_list":
          return F.Apply(expr(a), expr(b));
        case "linalg1.scalarproduct":
          return F.Dot(expr(a), expr(b));
        case "linalg1.vector_selector":
          return F.Part(expr(b), expr(a));
        case "interval1.interval":
        case "interval1.interval_cc":
          return F.unaryAST1(S.Interval, F.list(expr(a), expr(b)));
        case "calculus1.nthdiff":
          return F.unaryAST1(F.unaryAST1(S.Derivative, expr(a)), expr(b));
        case "calculus1.partialdiff":
          return partialDerivative(expr(a), b);
        case "calculus1.defint":
          return overRange(S.Integrate, a, b);
        case "arith1.sum":
          return overRange(S.Sum, a, b);
        case "arith1.product":
          return overRange(S.Product, a, b);
        default:
          return specialN(key, args);
      }
    }

    private static IExpr element(IExpr x, IExpr set) {
      return set.isSymbol() ? F.Element(x, set) : F.binaryAST2(S.MemberQ, set, x);
    }

    /** The derivative by the variables with the given numbers. */
    private @AllowNIL IExpr partialDerivative(IExpr indices, OpenMathObject f) {
      int arity = f instanceof Binding ? ((Binding) f).variables().size() : 0;
      if (!indices.isList()) {
        return F.NIL;
      }
      List<Integer> positions = new ArrayList<>();
      for (IExpr index : (IAST) indices) {
        int i = index.toIntDefault();
        if (i < 1 || i > 100 || (arity > 0 && i > arity)) {
          return F.NIL;
        }
        positions.add(i);
      }
      if (positions.isEmpty()) {
        return F.NIL;
      }
      int size = arity > 0 ? arity : Collections.max(positions);
      IASTAppendable orders = F.ast(S.Derivative, size);
      for (int i = 1; i <= size; i++) {
        orders.append(Collections.frequency(positions, i));
      }
      return F.unaryAST1(orders, expr(f));
    }

    /** <code>function(f(x), {x, a, b})</code> */
    private @AllowNIL IExpr overRange(IBuiltInSymbol function, OpenMathObject range,
        OpenMathObject f) {
      IExpr from = F.NIL;
      IExpr to = F.NIL;
      boolean isIntegral = function == S.Integrate;
      if (range instanceof Application && ((Application) range).args().size() == 2
          && ((Application) range).head() instanceof Symbol) {
        String key = ((Symbol) ((Application) range).head()).key();
        if (isIntegral ? key.startsWith("interval1.") && !key.equals("interval1.integer_interval")
            : key.equals("interval1.integer_interval")) {
          from = expr(((Application) range).args().get(0));
          to = expr(((Application) range).args().get(1));
        }
      } else if (range.equals(Symbol.of("setname1", isIntegral ? "R" : "Z"))) {
        from = F.CNInfinity;
        to = F.CInfinity;
      } else if (!isIntegral && range.equals(Symbol.of("setname1", "N"))) {
        from = F.C0;
        to = F.CInfinity;
      }
      IExpr set = from.isNIL() && !isIntegral ? expr(range) : F.NIL;
      if (from.isNIL() && !set.isList()) {
        return F.NIL;
      }
      Function1 body = function(f);
      return F.binaryAST2(function, body.body,
          from.isPresent() ? F.list(body.variable, from, to) : F.list(body.variable, set));
    }

    private @AllowNIL IExpr special3(String key, List<OpenMathObject> args) {
      switch (key) {
        case "limit1.limit": {
          Function1 f = function(args.get(2));
          IAST limit = F.Limit(f.body, F.Rule(f.variable, expr(args.get(0))));
          String side = args.get(1) instanceof Symbol ? ((Symbol) args.get(1)).key() : "";
          return side.equals("limit1.above") || side.equals("limit1.below")
              ? F.ternaryAST3(S.Limit, limit.arg1(), limit.arg2(),
                  F.Rule(S.Direction,
                      F.stringx(side.equals("limit1.above") ? "FromAbove" : "FromBelow")))
              : limit;
        }
        case "linalg1.matrix_selector":
          return F.ternaryAST3(S.Part, expr(args.get(2)), expr(args.get(0)), expr(args.get(1)));
        case "calculus1.partialdiffdegree": {
          IExpr orders = expr(args.get(0));
          return orders.isList()
              ? F.unaryAST1(((IAST) orders).setAtCopy(0, S.Derivative), expr(args.get(2)))
              : F.NIL;
        }
        case "bigfloat1.bigfloat":
          if (args.get(0) instanceof Int && args.get(1).equals(new Int(BigInteger.TEN))
              && args.get(2) instanceof Int) {
            BigInteger digits = ((Int) args.get(0)).value();
            int exponent = F.ZZ(((Int) args.get(2)).value()).toIntDefault();
            if (exponent != Integer.MIN_VALUE) {
              return F.num(new Apfloat(new BigDecimal(digits, -exponent),
                  Math.max(1, digits.abs().toString().length())));
            }
          }
          return F.Times(expr(args.get(0)), F.Power(expr(args.get(1)), expr(args.get(2))));
        default:
          return specialN(key, args);
      }
    }

    private @AllowNIL IExpr specialN(String key, List<OpenMathObject> args) {
      switch (key) {
        case "set1.set":
        case "list1.list":
        case "linalg2.vector":
        case "linalg2.matrix":
        case "linalg2.matrixrow":
          return exprs(args, S.List);
        case "piece1.piecewise":
          return piecewise(args);
        case "combinat1.multinomial":
          return args.size() > 1 ? exprs(args.subList(1, args.size()), S.Multinomial) : F.NIL;
        case "s_data1.mean":
          return F.unaryAST1(S.Mean, exprs(args, S.List));
        case "s_data1.median":
          return F.unaryAST1(S.Median, exprs(args, S.List));
        case "s_data1.variance":
          // divided by the number of the data
          return F.binaryAST2(S.CentralMoment, exprs(args, S.List), F.C2);
        case "s_data1.sdev":
          return F.Sqrt(F.binaryAST2(S.CentralMoment, exprs(args, S.List), F.C2));
        case "s_data1.moment":
          return args.size() < 3 ? F.NIL
              : F.unaryAST1(S.Mean, F.Power(
                  F.Subtract(exprs(args.subList(2, args.size()), S.List), expr(args.get(1))),
                  expr(args.get(0))));
        default:
          return F.NIL;
      }
    }

    private @AllowNIL IExpr piecewise(List<OpenMathObject> args) {
      IASTAppendable pieces = F.ListAlloc(args.size());
      IExpr otherwise = S.Undefined;
      for (OpenMathObject arg : args) {
        if (!(arg instanceof Application)) {
          return F.NIL;
        }
        Application piece = (Application) arg;
        if (piece.head().equals(Symbol.of("piece1", "piece")) && piece.args().size() == 2) {
          pieces.append(F.list(expr(piece.args().get(0)), expr(piece.args().get(1))));
        } else if (piece.head().equals(Symbol.of("piece1", "otherwise"))
            && piece.args().size() == 1) {
          otherwise = expr(piece.args().get(0));
        } else {
          return F.NIL;
        }
      }
      return F.binaryAST2(S.Piecewise, pieces, otherwise);
    }
  }

  // ================================================================ expressions to objects

  /** The object for an expression. */
  static OpenMathObject toObject(IExpr expr) {
    if (expr.isInteger()) {
      return new Int(((IInteger) expr).toBigNumerator());
    }
    if (expr instanceof IFraction) {
      return OpenMathObject.apply("nums1", "rational",
          new Int(((IFraction) expr).toBigNumerator()),
          new Int(((IFraction) expr).toBigDenominator()));
    }
    if (expr instanceof ApfloatNum) {
      BigDecimal value = RdfTerms.decimal((ApfloatNum) expr);
      return OpenMathObject.apply("bigfloat1", "bigfloat", new Int(value.unscaledValue()),
          new Int(BigInteger.TEN), new Int(BigInteger.valueOf(-value.scale())));
    }
    if (expr.isReal()) {
      return new Real(((IReal) expr).doubleValue());
    }
    if (expr.isNumber()) {
      IReal re = ((INumber) expr).re();
      IReal im = ((INumber) expr).im();
      return expr instanceof IComplex && re.isZero() && im.isOne() ? Symbol.of("nums1", "i")
          : OpenMathObject.apply("complex1", "complex_cartesian", toObject(re), toObject(im));
    }
    if (expr.isString()) {
      return new Str(expr.toString());
    }
    if (expr.isSymbol()) {
      return symbolObject((ISymbol) expr);
    }
    if (RdfTerms.isURL(expr)) {
      Symbol symbol = Symbol.ofAddress(expr.first().toString());
      if (symbol != null) {
        return symbol;
      }
    }
    if (expr instanceof IAssociation) {
      return application(((IAssociation) expr).normal(false).setAtCopy(0, S.Association));
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      OpenMathObject special = special(ast);
      return special != null ? special : application(ast);
    }
    throw new SemanticException("omform", expr);
  }

  private static OpenMathObject symbolObject(ISymbol symbol) {
    if (symbol == S.Infinity) {
      return Symbol.of("nums1", "infinity");
    }
    if (symbol == S.I) {
      return Symbol.of("nums1", "i");
    }
    return symbol instanceof IBuiltInSymbol && symbol.getContext().isSystem()
        ? SymbolOntology.get().openMath((IBuiltInSymbol) symbol)
        : new Variable(variableName(symbol));
  }

  /** The name of a variable, which says nothing about the context of the symbol. */
  private static String variableName(IExpr expr) {
    ISymbol symbol = (ISymbol) expr;
    Context context = symbol.getContext();
    if (!context.isGlobal() && context != Context.DUMMY) {
      throw new SemanticException("omform",
          F.stringx(context.completeContextName() + symbol.getSymbolName()));
    }
    return symbol.getSymbolName();
  }

  private static OpenMathObject application(IAST ast) {
    return new Application(toObject(ast.head()), objects(ast, 1));
  }

  private static List<OpenMathObject> objects(IAST ast, int from) {
    List<OpenMathObject> objects = new ArrayList<>(ast.argSize());
    for (int i = from; i < ast.size(); i++) {
      objects.add(toObject(ast.get(i)));
    }
    return objects;
  }

  private static OpenMathObject of(String cd, String name, List<OpenMathObject> args) {
    return new Application(Symbol.of(cd, name), args);
  }

  private static OpenMathObject lambda(IExpr variable, IExpr body) {
    return new Binding(LAMBDA, List.of(variableName(variable)), toObject(body));
  }

  private static final Int ONE = new Int(BigInteger.ONE);

  /** The object of a function whose arguments differ from those of a symbol, or null. */
  private static OpenMathObject special(IAST ast) {
    if (!(ast.head() instanceof IBuiltInSymbol)) {
      return derivative(ast);
    }
    IBuiltInSymbol head = (IBuiltInSymbol) ast.head();
    int argSize = ast.argSize();
    if (ast.isList()) {
      if (ast.isMatrix() != null && ast.isListOfLists()) {
        List<OpenMathObject> rows = new ArrayList<>();
        ast.forEach((IExpr row) -> rows.add(of("linalg2", "matrixrow", objects((IAST) row, 1))));
        return of("linalg2", "matrix", rows);
      }
      return of("list1", "list", objects(ast, 1));
    }
    if (ast.isInfinity()) {
      return Symbol.of("nums1", "infinity");
    }
    if (ast.isNegativeInfinity()) {
      return OpenMathObject.apply("arith1", "unary_minus", Symbol.of("nums1", "infinity"));
    }
    if (ast.isTimes()) {
      return times(ast);
    }
    if (ast.isPower()) {
      return power(ast.base(), ast.exponent());
    }
    if (head == S.Log && argSize == 2) {
      return of("transc1", "log", objects(ast, 1));
    }
    if (head == S.ArcTan && argSize == 2) {
      return of("transc2", "arctan", objects(ast, 1));
    }
    if ((head == S.Max || head == S.Min) && argSize > 0) {
      return OpenMathObject.apply("minmax1", head == S.Max ? "max" : "min",
          of("set1", "set", objects(ast, 1)));
    }
    if ((head == S.Mean || head == S.Median) && argSize == 1 && ast.arg1().isList()
        && ast.arg1().argSize() > 0) {
      return of("s_data1", head == S.Mean ? "mean" : "median", objects((IAST) ast.arg1(), 1));
    }
    if (head == S.Divisible && argSize == 2) {
      return OpenMathObject.apply("integer1", "factorof", toObject(ast.arg2()),
          toObject(ast.arg1()));
    }
    if (head == S.Element && argSize == 2 && ast.arg2().isSymbol()) {
      return of("set1", "in", objects(ast, 1));
    }
    if (head == S.SubsetQ && argSize == 2) {
      return OpenMathObject.apply("set1", "subset", toObject(ast.arg2()), toObject(ast.arg1()));
    }
    if (head == S.Interval && argSize == 1 && ast.arg1().isList2()) {
      return of("interval1", "interval_cc", objects((IAST) ast.arg1(), 1));
    }
    if (argSize > 2 && (head == S.Equal || head == S.Less || head == S.LessEqual
        || head == S.Greater || head == S.GreaterEqual)) {
      List<OpenMathObject> parts = new ArrayList<>();
      for (int i = 1; i < argSize; i++) {
        parts.add(toObject(F.binaryAST2(head, ast.get(i), ast.get(i + 1))));
      }
      return of("logic1", "and", parts);
    }
    if (argSize == 2 && ast.arg1().makeList().forAll(x -> x.isVariable())
        && ast.arg1().makeList().argSize() > 0) {
      Symbol binder = head == S.Function ? LAMBDA
          : head == S.ForAll ? Symbol.of("quant1", "forall")
              : head == S.Exists ? Symbol.of("quant1", "exists") : null;
      if (binder != null) {
        List<String> names = new ArrayList<>();
        ast.arg1().makeList().forEach((IExpr x) -> names.add(variableName(x)));
        return new Binding(binder, names, toObject(ast.arg2()));
      }
    }
    if (head == S.Piecewise && argSize >= 1 && argSize <= 2 && ast.arg1().isListOfLists()) {
      return piecewise(ast);
    }
    if (head == S.Integrate || head == S.D || head == S.Sum || head == S.Product) {
      return iterated(head, ast);
    }
    if (head == S.Limit && argSize >= 2) {
      return limit(ast);
    }
    return null;
  }

  private static OpenMathObject times(IAST times) {
    if (times.argSize() >= 2 && times.arg1().isMinusOne()) {
      IAST rest = times.rest();
      return OpenMathObject.apply("arith1", "unary_minus",
          toObject(rest.argSize() == 1 ? rest.arg1() : rest));
    }
    IASTAppendable numerator = F.TimesAlloc(times.argSize());
    IASTAppendable denominator = F.TimesAlloc(times.argSize());
    for (IExpr factor : times) {
      if (factor.isPower() && factor.exponent().isMinusOne()) {
        denominator.append(factor.base());
      } else {
        numerator.append(factor);
      }
    }
    if (denominator.argSize() == 0 || numerator.argSize() == 0) {
      return null;
    }
    return OpenMathObject.apply("arith1", "divide",
        toObject(numerator.argSize() == 1 ? numerator.arg1() : numerator),
        toObject(denominator.argSize() == 1 ? denominator.arg1() : denominator));
  }

  private static OpenMathObject power(IExpr base, IExpr exponent) {
    if (exponent.isMinusOne()) {
      return OpenMathObject.apply("arith1", "divide", ONE, toObject(base));
    }
    if (exponent instanceof IFraction && ((IFraction) exponent).numerator().isOne()) {
      return OpenMathObject.apply("arith1", "root", toObject(base),
          toObject(((IFraction) exponent).denominator()));
    }
    if (base == S.E) {
      return OpenMathObject.apply("transc1", "exp", toObject(exponent));
    }
    return null;
  }

  private static OpenMathObject piecewise(IAST ast) {
    List<OpenMathObject> pieces = new ArrayList<>();
    for (IExpr piece : (IAST) ast.arg1()) {
      if (!piece.isList2()) {
        return null;
      }
      pieces.add(of("piece1", "piece", objects((IAST) piece, 1)));
    }
    IExpr otherwise = ast.isAST2() ? ast.arg2() : F.C0;
    if (otherwise != S.Undefined) {
      pieces.add(OpenMathObject.apply("piece1", "otherwise", toObject(otherwise)));
    }
    return of("piece1", "piecewise", pieces);
  }

  /** <code>Derivative(n, ...)[f]</code> and its value at a point. */
  private static OpenMathObject derivative(IAST ast) {
    if (!ast.isAST1() || !ast.head().isAST(S.Derivative)) {
      return null;
    }
    IAST orders = (IAST) ast.head();
    OpenMathObject f = toObject(ast.arg1());
    if (orders.isAST1()) {
      return orders.arg1().isOne() ? OpenMathObject.apply("calculus1", "diff", f)
          : OpenMathObject.apply("calculus1", "nthdiff", toObject(orders.arg1()), f);
    }
    return OpenMathObject.apply("calculus1", "partialdiffdegree",
        of("list1", "list", objects(orders, 1)), toObject(orders.setAtCopy(0, S.Plus)), f);
  }

  /** An integral, sum, product or derivative, for one variable after the other. */
  private static OpenMathObject iterated(IBuiltInSymbol head, IAST ast) {
    if (ast.argSize() < 2) {
      return null;
    }
    // the last variable of an integral or a sum is the inner one, that of a derivative the outer
    boolean innerLast = head != S.D;
    IExpr iterator = innerLast ? ast.arg2() : ast.last();
    IExpr variable = iterator.isList() ? iterator.first() : iterator;
    if (!variable.isVariable() || (iterator.isList() && iterator.argSize() < 2)) {
      return null;
    }
    IExpr body = ast.arg1();
    if (ast.argSize() > 2) {
      IASTAppendable inner = F.ast(head, ast.argSize());
      inner.append(body);
      for (int i = innerLast ? 3 : 2; i < (innerLast ? ast.size() : ast.size() - 1); i++) {
        inner.append(ast.get(i));
      }
      if (inner.exists(x -> x.isRuleAST())) {
        return null;
      }
      body = inner;
    }
    if (iterator.isRuleAST()) {
      return null;
    }
    OpenMathObject f = lambda(variable, body);
    OpenMathObject x = toObject(variable);
    IAST range = iterator.isList() ? (IAST) iterator : F.NIL;
    if (head == S.D) {
      return range.isNIL()
          ? OpenMathObject.apply(OpenMathObject.apply("calculus1", "diff", f), x)
          : range.isAST2() && !range.arg2().isList()
              ? OpenMathObject.apply(
                  OpenMathObject.apply("calculus1", "nthdiff", toObject(range.arg2()), f), x)
              : null;
    }
    if (head == S.Integrate) {
      return range.isNIL()
          ? OpenMathObject.apply(OpenMathObject.apply("calculus1", "int", f), x)
          : range.isAST3() ? OpenMathObject.apply("calculus1", "defint",
              of("interval1", "interval", objects(range, 2)), f) : null;
    }
    if (range.isNIL() || range.argSize() > 3) {
      return null;
    }
    OpenMathObject set = range.isAST3() ? of("interval1", "integer_interval", objects(range, 2))
        : range.arg2().isList() ? toObject(range.arg2())
            : OpenMathObject.apply("interval1", "integer_interval", ONE, toObject(range.arg2()));
    return OpenMathObject.apply("arith1", head == S.Sum ? "sum" : "product", set, f);
  }

  private static OpenMathObject limit(IAST limit) {
    IExpr rule = limit.arg2();
    if (!rule.isRuleAST() || !rule.first().isVariable() || limit.argSize() > 3) {
      return null;
    }
    String side = "null";
    if (limit.isAST3()) {
      IExpr option = limit.arg3();
      if (!option.isRuleAST() || option.first() != S.Direction) {
        return null;
      }
      IExpr direction = option.second();
      if (direction.isString("FromAbove") || direction.isMinusOne()) {
        side = "above";
      } else if (direction.isString("FromBelow") || direction.isOne()) {
        side = "below";
      } else if (direction != S.Automatic && direction != S.Reals) {
        return null;
      }
    }
    return OpenMathObject.apply("limit1", "limit", toObject(rule.second()),
        Symbol.of("limit1", side), lambda(rule.first(), limit.arg1()));
  }
}
