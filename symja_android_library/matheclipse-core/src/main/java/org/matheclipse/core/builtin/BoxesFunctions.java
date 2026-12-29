package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.PatternNested;
import org.matheclipse.core.expression.RepeatedPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.NumberFormatter;
import org.matheclipse.core.form.OperatorFormLayout;
import org.matheclipse.core.form.TraditionalSumOrder;
import org.matheclipse.core.form.output.NumberFormPrinter;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.interfaces.IDataExpr;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.parser.BoxNotation;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.parser.client.operator.ASTNodeFactory;
import org.matheclipse.parser.client.operator.InfixOperator;
import org.matheclipse.parser.client.operator.Operator;
import org.matheclipse.parser.client.operator.Precedence;
import org.matheclipse.parser.client.operator.PrefixOperator;

public class BoxesFunctions {
  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.MakeBoxes.setEvaluator(new MakeBoxes());
      S.ToBoxes.setEvaluator(new ToBoxes());
      S.MakeExpression.setEvaluator(new MakeExpression());
    }
  }

  /**
   * <code>MakeExpression(boxes, form)</code> - the expression the boxes stand for, wrapped in
   * <code>HoldComplete</code>; the inverse of <code>MakeBoxes</code>.
   */
  private static class MakeExpression extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr form = ast.isAST2() ? ast.arg2() : S.StandardForm;
      if (form != S.StandardForm && form != S.TraditionalForm) {
        return F.NIL;
      }
      return engine.evaluate(F.ternaryAST3(S.ToExpression, ast.arg1(), form, S.HoldComplete));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class MakeBoxes extends AbstractEvaluator {
    // written as they are typed, as the outputs a WLJS notebook saves show them: the front end
    // draws
    // the arrow itself
    private static final StandardFormOperator RULE =
        new StandardFormOperator(Precedence.RULE, "->", InfixOperator.RIGHT_ASSOCIATIVE);
    private static final StandardFormOperator RULE_DELAYED =
        new StandardFormOperator(Precedence.RULEDELAYED, ":>", InfixOperator.RIGHT_ASSOCIATIVE);
    private static final StandardFormOperator APPLY =
        new StandardFormOperator(Precedence.APPLY, "@@", InfixOperator.RIGHT_ASSOCIATIVE);
    private static final StandardFormOperator MAP_APPLY =
        new StandardFormOperator(Precedence.MAPAPPLY, "@@@", InfixOperator.RIGHT_ASSOCIATIVE);

    private static final Map<ISymbol, StandardFormOperator> OPERATOR_MAP =
        new IdentityHashMap<ISymbol, StandardFormOperator>();

    /**
     * The prefix readings of the heads in {@link #OPERATOR_MAP} which are prefix operators too, for
     * a call with one argument.
     */
    private static final Map<ISymbol, StandardFormOperator> PREFIX_OPERATOR_MAP =
        new IdentityHashMap<ISymbol, StandardFormOperator>();

    /** The operators written behind their only argument: <code>a++</code>, <code>a..</code>. */
    private static final Map<ISymbol, StandardFormOperator> POSTFIX_OPERATOR_MAP =
        new IdentityHashMap<ISymbol, StandardFormOperator>();

    static {
      PREFIX_OPERATOR_MAP.put(S.PreIncrement,
          new StandardFormOperator(Precedence.PREINCREMENT, "++"));
      PREFIX_OPERATOR_MAP.put(S.PreDecrement,
          new StandardFormOperator(Precedence.PREDECREMENT, "--"));
      POSTFIX_OPERATOR_MAP.put(S.Increment, new StandardFormOperator(Precedence.INCREMENT, "++"));
      POSTFIX_OPERATOR_MAP.put(S.Decrement, new StandardFormOperator(Precedence.DECREMENT, "--"));
      POSTFIX_OPERATOR_MAP.put(S.Unset, new StandardFormOperator(Precedence.UNSET, "=."));
      POSTFIX_OPERATOR_MAP.put(S.Function, new StandardFormOperator(Precedence.FUNCTION, "&"));
      POSTFIX_OPERATOR_MAP.put(S.Repeated, new StandardFormOperator(Precedence.REPEATED, ".."));
      POSTFIX_OPERATOR_MAP.put(S.RepeatedNull,
          new StandardFormOperator(Precedence.REPEATEDNULL, "..."));
    }

    private static class StandardFormOperator {
      protected final int fPrecedence;
      protected final String fOperator;
      /** One of the grouping constants of {@link InfixOperator}. */
      protected final int fGrouping;

      public StandardFormOperator(final int precedence, final String oper) {
        this(precedence, oper, InfixOperator.NONE);
      }

      public StandardFormOperator(final int precedence, final String oper, final int grouping) {
        fPrecedence = precedence;
        fOperator = oper;
        fGrouping = grouping;
      }

      /**
       * Whether the operator writes a call with this number of arguments. An operator which groups
       * to one side takes two of them: <code>Map(f, x, {2})</code> is not <code>f/@x/@{2}</code>.
       */
      boolean isWritten(final IAST f) {
        final int argSize = f.argSize();
        return argSize == 2 || (argSize > 2 && (fGrouping == InfixOperator.NONE
            || f.isAST(S.PlusMinus) || f.isAST(S.MinusPlus)));
      }

      /**
       * The precedence the argument <code>i</code> is written with: an operand which binds as
       * tightly as the operator needs parentheses, except on the side the operator groups to.
       * <code>(a -&gt; b) -&gt; c</code> is not <code>a -&gt; b -&gt; c</code>, and
       * <code>(a &lt; b) &lt; c</code> is no chain of comparisons.
       */
      int operandPrecedence(final IAST f, final int i) {
        if (f.argSize() == 2 && i == (fGrouping == InfixOperator.RIGHT_ASSOCIATIVE ? 2
            : fGrouping == InfixOperator.LEFT_ASSOCIATIVE ? 1 : 0)) {
          return fPrecedence;
        }
        return fPrecedence + 1;
      }

      /**
       * Converts a given function
       *
       * @param list
       * @param f The math function which should be converted
       * @param precedence the precedence of the currently used operator
       */
      public boolean convert(final IASTAppendable list, final IAST f, final int precedence,
          final IExpr form, final EvalEngine engine) {
        // the operator row is put in brackets as a whole: RowBox({"(", RowBox({a, "||", b}),
        // ")"})
        IASTAppendable row = precedence > fPrecedence ? F.ListAlloc(f.size() * 2) : list;
        for (int i = 1; i < f.size(); i++) {
          IExpr arg = f.get(i);
          if (f.isOr() && arg.isAnd()) {
            // a && b || c is written (a && b) || c
            row.append(F.RowBox(F.list(F.$str("("),
                standardFormRecursive(arg, 0, form, engine), F.$str(")"))));
          } else if (arg.isPlus() && fPrecedence == Precedence.PLUS) {
            // an operator as tight as a sum, like a +- b, writes a sum operand in parentheses:
            // (a + b) +- c
            row.append(standardFormRecursive(arg, fPrecedence + 1, form, engine));
          } else if (i > 1 && i == f.argSize() && arg == S.Null
              && f.isAST(S.CompoundExpression)) {
            // a;b; ends with its operator
          } else {
            row.append(standardFormRecursive(arg, operandPrecedence(f, i), form, engine));
          }
          if (i < f.argSize()) {
            if (fOperator.compareTo("") != 0) {
              row.append(fOperator);
            }
          }
        }
        if (row != list) {
          list.append("(");
          list.append(F.RowBox(row));
          list.append(")");
        }
        return true;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr form = S.StandardForm;
      if (ast.isAST2()) {
        form = ast.arg2();
        if (!isBoxForm(form, engine)) {
          // a definition for the form counts, whatever the form is
          IExpr boxes = upValueBoxes(ast.arg1(), 0, form, engine);
          // `1` in `2` is not a box formatting type. A box formatting type is any member of
          // $BoxForms.
          return boxes.isPresent() ? boxes
              : Errors.printMessage(ast.topHead(), "boxfmt", F.list(form, ast), engine);
        }
      }
      return standardFormRecursive(ast.arg1(), 0, form, engine);
    }

    /**
     * Whether boxes can be made in the form: a member of <code>$BoxForms</code>, or a form of a
     * package, which is no built-in symbol.
     */
    private static boolean isBoxForm(IExpr form, EvalEngine engine) {
      if (form == S.StandardForm || form == S.TraditionalForm) {
        return true;
      }
      if (form.isSymbol() && !form.isBuiltInSymbol()) {
        return true;
      }
      IExpr boxForms = engine.evaluate(S.$BoxForms);
      return boxForms.isList() && ((IAST) boxForms).exists(x -> x.equals(form));
    }

    /**
     * The boxes a definition of the shape <code>head /: MakeBoxes[expr_head, form] := …</code>
     * gives for this expression, or {@link F#NIL} if there is none.
     *
     * <p>
     * Writing such an up-value is how a package says how its own objects are shown -
     * <code>Graphics /: MakeBoxes[g_Graphics, StandardForm] := ViewBox[…]</code> is how the WLJS
     * notebook hands a picture to the browser instead of printing its primitives. The rule has to
     * be looked for here rather than by the evaluator's own up-value probe, because
     * <code>MakeBoxes</code> is HoldAllComplete and that probe is skipped for such a head.
     */
    private static @AllowNIL IExpr upValueBoxes(IExpr expr, int precedence, IExpr form,
        EvalEngine engine) {
      // an object held as an atom (a Graph, a ByteArray, ...) carries its head like an expression
      if (engine == null || !(expr.isASTOrAssociation() || expr instanceof IDataExpr)
          || !RulesData.isUpRulesDefined()) {
        return F.NIL;
      }
      ISymbol head = expr.topHead();
      IExpr boxes = head.evalUpRules(F.binaryAST2(S.MakeBoxes, expr, form), engine);
      if (boxes.isNIL() && head.isBuiltInSymbol() && expr.isAST()) {
        // a definition for pref_. * f[...] is kept with f, the first head which is not protected
        ISymbol tag = PatternMatching.firstUnprotectedHead(expr);
        if (tag != null && tag != head) {
          boxes = tag.evalUpRules(F.binaryAST2(S.MakeBoxes, expr, form), engine);
        }
      }
      if (boxes.isNIL() && expr instanceof IDataExpr) {
        // a rule written for the form of the object - Image[data, type, ...] -
        // is tried on that form: an image object has no parts for Image[_, type_, ___] to match
        IAST normal = ((IDataExpr<?>) expr).normal(true);
        if (normal.isPresent() && normal.head() == head) {
          boxes = head.evalUpRules(F.binaryAST2(S.MakeBoxes, normal, form), engine);
        }
      }
      if (boxes.isNIL() && expr.isASTOrAssociation()) {
        return formatBoxes((IAST) expr, head, precedence, form, engine);
      }
      return boxes;
    }

    /**
     * The boxes of what a definition <code>Format[expr_head, form] := …</code>, or one for every
     * form, shows the expression as, in parentheses if its operator binds less tightly than
     * <code>precedence</code>. They read back as the expression.
     */
    private static @AllowNIL IExpr formatBoxes(IAST expr, ISymbol head, int precedence,
        IExpr form, EvalEngine engine) {
      IExpr formatted = head.evalUpRules(F.binaryAST2(S.Format, expr, form), engine);
      if (formatted.isNIL()) {
        formatted = head.evalUpRules(F.unaryAST1(S.Format, expr), engine);
      }
      if (formatted.isNIL() || formatted.equals(expr)) {
        return F.NIL;
      }
      final int limit = engine.getRecursionLimit();
      final int[] depth = FORMAT_DEPTH.get();
      if (limit > 0 && depth[0] >= limit) {
        return F.NIL;
      }
      depth[0]++;
      try {
        return F.ternaryAST3(S.InterpretationBox,
            standardFormRecursive(formatted, precedence, form, engine), expr,
            F.Rule(S.Editable, S.False));
      } finally {
        depth[0]--;
      }
    }

    /** The number of <code>Format</code> definitions the boxes are being made inside. */
    private static final ThreadLocal<int[]> FORMAT_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Boxes which a definition gave for an expression carry no operator precedence. In a product,
     * a <code>Dot</code> or a power they are put in parentheses when they are a row of several
     * boxes, and as the base of a power also when they are a superscript.
     */
    private static IExpr parenthesizeDefinedBoxes(IExpr boxes, int precedence) {
      IExpr core = boxes;
      while ((core.isAST(S.FormBox) || core.isAST(S.TagBox) || core.isAST(S.StyleBox)
          || core.isAST(S.InterpretationBox))
          && core.argSize() >= 1) {
        core = core.first();
      }
      boolean row = core.isAST(S.RowBox, 2) && core.first().isList()
          && ((IAST) core.first()).argSize() > 1;
      if (row && core.first().argSize() == 3 && ((IAST) core.first()).arg1().equals(F.$str("("))
          && ((IAST) core.first()).arg3().equals(F.$str(")"))) {
        // in parentheses already
        return boxes;
      }
      boolean superscript = core.isAST(S.SuperscriptBox) || core.isAST(S.SubsuperscriptBox);
      if ((row && precedence >= Precedence.TIMES)
          || (superscript && precedence >= Precedence.POWER)) {
        return F.RowBox(F.list(F.$str("("), boxes, F.$str(")")));
      }
      return boxes;
    }

    /**
     * The number of held expressions the boxes are being made inside: a sum in a held expression
     * keeps the order it was written in.
     */
    private static final ThreadLocal<int[]> HELD_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** The boxes of the content of <code>HoldForm</code> or <code>Defer</code>. */
    private static IExpr heldBoxes(final IExpr expr, final int precedence, final IExpr form,
        final EvalEngine engine) {
      int[] depth = HELD_DEPTH.get();
      depth[0]++;
      try {
        return standardFormRecursive(expr, precedence, form, engine);
      } finally {
        depth[0]--;
      }
    }

    /**
     * The boxes of the scripts <code>ast.arg2(), ast.arg3(), ...</code>: one script, or a row of
     * the scripts separated by commas.
     */
    private static IExpr scriptRow(final IAST ast, final IExpr form, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        return standardFormRecursive(ast.arg2(), 0, form, engine);
      }
      IASTAppendable scripts = F.ListAlloc(2 * ast.argSize());
      for (int i = 2; i < ast.size(); i++) {
        if (i > 2) {
          scripts.append(F.$str(","));
        }
        scripts.append(standardFormRecursive(ast.get(i), 0, form, engine));
      }
      return F.RowBox(scripts);
    }

    /**
     * The box of a mark around a base: <code>OverBar</code>, <code>OverHat</code>,
     * <code>OverTilde</code>, <code>OverDot</code>, <code>OverVector</code>, <code>UnderBar</code>,
     * <code>SubPlus</code>, <code>SubMinus</code>, <code>SubStar</code>, <code>SuperPlus</code> or
     * <code>SuperMinus</code>; <code>null</code> for any other head.
     */
    private static IAST markBox(IBuiltInSymbol head, IExpr base, IExpr form, EvalEngine engine) {
      IBuiltInSymbol box;
      String mark;
      switch (head.ordinal()) {
        case ID.OverBar:
          box = S.OverscriptBox;
          mark = "_";
          break;
        case ID.OverHat:
          box = S.OverscriptBox;
          mark = "^";
          break;
        case ID.OverTilde:
          box = S.OverscriptBox;
          mark = "~";
          break;
        case ID.OverDot:
          box = S.OverscriptBox;
          mark = ".";
          break;
        case ID.OverVector:
          box = S.OverscriptBox;
          mark = "\u21C0";
          break;
        case ID.UnderBar:
          box = S.UnderscriptBox;
          mark = "_";
          break;
        case ID.SubPlus:
          box = S.SubscriptBox;
          mark = "+";
          break;
        case ID.SubMinus:
          box = S.SubscriptBox;
          mark = "-";
          break;
        case ID.SubStar:
          box = S.SubscriptBox;
          mark = "*";
          break;
        case ID.SuperPlus:
          box = S.SuperscriptBox;
          mark = "+";
          break;
        case ID.SuperMinus:
          box = S.SuperscriptBox;
          mark = "-";
          break;
        default:
          return null;
      }
      // a script beside the base binds like a power; one above or below needs no parentheses
      int precedence = box == S.SubscriptBox || box == S.SuperscriptBox ? Precedence.POWER : 0;
      return F.binaryAST2(box, standardFormRecursive(base, precedence, form, engine), F.$str(mark));
    }

    /**
     * The boxes of the argument of <code>DisplayForm</code>: a box like <code>SqrtBox(...)</code>
     * stays as it is, with the expressions among its arguments written in boxes.
     */
    private static IExpr displayBoxes(IExpr expr, IExpr form, EvalEngine engine) {
      if (expr.isString()) {
        return expr;
      }
      if (expr.isAST() && isBoxHead(expr.head())) {
        return ((IAST) expr).map(x -> boxArgument(x, form, engine), 1);
      }
      return standardFormRecursive(expr, 0, form, engine);
    }

    /**
     * An argument of a box: options stay, and the lists of rows and cells, like the ones of
     * <code>GridBox</code>, stay lists.
     */
    private static IExpr boxArgument(IExpr arg, IExpr form, EvalEngine engine) {
      if (arg.isRuleAST()) {
        return arg;
      }
      if (arg.isList()) {
        return ((IAST) arg).map(x -> boxArgument(x, form, engine), 1);
      }
      return displayBoxes(arg, form, engine);
    }

    /**
     * A head like <code>SqrtBox</code>. <code>Checkbox</code> is a control and
     * <code>UnitBox</code> is a function.
     */
    private static boolean isBoxHead(IExpr head) {
      if (head instanceof IBuiltInSymbol) {
        // the names of built-in symbols may be stored in lower case
        return head != S.Checkbox && head != S.UnitBox
            && ((ISymbol) head).getSymbolName().toLowerCase(Locale.US).endsWith("box");
      }
      return head.isSymbol() && ((ISymbol) head).getSymbolName().endsWith("Box");
    }

    private static IExpr standardFormRecursive(final IExpr expr, final int precedence,
        final IExpr form, final EvalEngine engine) {
      IExpr boxes = upValueBoxes(expr, precedence, form, engine);
      if (boxes.isPresent()) {
        return parenthesizeDefinedBoxes(boxes, precedence);
      }
      if (expr.isAST(S.Texture, 2)) {
        // a texture is shown as its image.
        return standardFormRecursive(expr.first(), precedence, form, engine);
      }
      if (expr.isAST(S.Short, 2) || expr.isAST(S.Short, 3)) {
        // a notebook shows Short the way a front end does: what fits, and <<k>> for the rest
        IExpr shown = org.matheclipse.core.form.output.OutputFormFactory.shortForm((IAST) expr,
            engine != null && engine.isRelaxedSyntax());
        if (shown.isPresent()) {
          return standardFormRecursive(shown, precedence, form, engine);
        }
      }
      if (expr.isAST(S.Skeleton, 2)) {
        return F.$str("<<" + expr.first().toString() + ">>");
      }
      OperatorFormLayout operatorForm = OperatorFormLayout.of(expr);
      if (operatorForm != null) {
        return operatorFormBox(operatorForm, expr, precedence, form, engine);
      }
      if (expr.isAST(S.RawBoxes, 2)) {
        // already boxes: inserted as they are, in every form
        return expr.first();
      }
      if (expr.isAST(S.HoldForm, 2)) {
        // an invisible wrapper: TagBox keeps it for the way back, the front end shows the content;
        // the parentheses the surrounding operator needs go outside the TagBox
        IExpr held = heldBoxes(expr.first(), precedence, form, engine);
        if (precedence > 0 && held.isAST(S.RowBox, 2) && held.first().isList()) {
          IAST row = (IAST) held.first();
          if (row.argSize() == 3 && row.arg1().equals(F.$str("("))
              && row.arg3().equals(F.$str(")"))) {
            IExpr bare = heldBoxes(expr.first(), 0, form, engine);
            if (bare.equals(row.arg2())) {
              return F.RowBox(
                  F.list(F.$str("("), F.binaryAST2(S.TagBox, bare, S.HoldForm), F.$str(")")));
            }
          }
        }
        return F.binaryAST2(S.TagBox, held, S.HoldForm);
      }
      if (expr.isAST(S.Defer, 2)) {
        return heldBoxes(expr.first(), precedence, form, engine);
      }
      if (expr.isAST(S.DisplayForm, 2)) {
        // the argument of DisplayForm is written in boxes already
        return F.binaryAST2(S.TagBox, displayBoxes(expr.first(), form, engine), S.DisplayForm);
      }
      if (expr.isAST(S.TraditionalForm, 2)) {
        return F.ternaryAST3(S.TagBox,
            F.binaryAST2(S.FormBox,
                standardFormRecursive(expr.first(), 0, S.TraditionalForm, engine),
                S.TraditionalForm),
            S.TraditionalForm, F.Rule(S.Editable, S.True));
      }
      if (expr.isString()) {
        return F.$str(quotedString(expr.toString()));
      }
      if (expr.isAST() && NumberFormatter.formKind(expr.head()) != null) {
        IExpr formatted = numberFormBox((IAST) expr, engine);
        if (formatted.isPresent()) {
          return formatted;
        }
        formatted = threadedNumberFormBox((IAST) expr, form, engine);
        if (formatted.isPresent()) {
          return formatted;
        }
      }
      if (form == S.TraditionalForm && expr.isImaginaryUnit()) {
        return F.$str(TRADITIONAL_IMAGINARY_I);
      }
      if (form == S.TraditionalForm && expr == S.E) {
        // \[ExponentialE]
        return F.$str("\uF74D");
      }
      IExpr special = specialSymbolBox(expr);
      if (special.isPresent()) {
        return special;
      }
      // MakeBoxes holds its argument, so <|a -> b|> may still be the unevaluated Association[a ->
      // b]
      if (expr.isAssociation()
          || (expr.isAST(S.Association) && ((IAST) expr).forAll(x -> x.isRuleAST()))) {
        IAST association = (IAST) expr;
        IASTAppendable list = F.ListAlloc(3);
        list.append("<|");
        appendArgumentRow(list, association, form, engine);
        list.append("|>");
        return F.RowBox(list);
      }
      IExpr shaped = shapedBox(expr, precedence, form, engine);
      if (shaped.isPresent()) {
        return shaped;
      }
      if (expr.isASTOrAssociation()) {
        IAST function = (IAST) expr;
        if (function.size() > 0) {
          if (function.isList()) {
            if (form == S.TraditionalForm && isMatrixOfEntries(function)) {
              return matrixBox(function, form, engine);
            }
            IASTAppendable list = F.ListAlloc(3);
            list.append("{");
            // {} is RowBox({"{","}"}), with no empty row in between
            appendArgumentRow(list, function, form, engine);
            list.append("}");
            return F.RowBox(list);
          }
          if (function.isPower()) {
            return powerBox(function, precedence, form, engine);
          }
          if (function.isTimes()) {
            return timesBox(function, precedence, form, engine);
          }
          if (function.isPlus()) {
            return plusBox(function, precedence, form, engine);
          }
          if (function.isAST1() && (function.isAST(S.Transpose)
              || function.isAST(S.ConjugateTranspose)
              || (form == S.TraditionalForm && function.isAST(S.Conjugate)))) {
            // a postfix mark: the template of the superscript m^T, which is put in parentheses
            // like a superscript; a sum, a product or another superscript in it is put in
            // parentheses like the base of a power. Conjugate(z) is z^* in TraditionalForm only.
            return F.ternaryAST3(S.TemplateBox,
                F.list(powerBaseBox(function.arg1(), form, engine)),
                F.$str(function.isAST(S.Transpose) ? "Transpose"
                    : function.isAST(S.ConjugateTranspose) ? "ConjugateTranspose" : "Conjugate"),
                F.Rule(S.SyntaxForm, S.SuperscriptBox));
          }
          if (function.isAST1() && function.head().isAST(S.Derivative)
              && function.head().argSize() >= 1) {
            return derivativeBox((IAST) function.head(), function.arg1(), form, engine);
          }
          if (form == S.TraditionalForm) {
            IExpr traditional = traditionalLogicBox(function, precedence, form, engine);
            if (traditional.isPresent()) {
              return traditional;
            }
            if (function.isAST(S.Mod, 3)) {
              // the template of the notation m mod n, with a sum or a product as operand in
              // parentheses
              return F.binaryAST2(S.TemplateBox,
                  F.list(
                      standardFormRecursive(function.arg1(), Precedence.TIMES + 1, form, engine),
                      standardFormRecursive(function.arg2(), Precedence.TIMES + 1, form, engine)),
                  F.$str("Mod"));
            }
            if (function.isAST(S.Function, 3)) {
              // x |-> body and {x, y} |-> body, with the character \[Function]
              return parenthesizeRow(F.RowBox(F.list(
                  standardFormRecursive(function.arg1(), 0, form, engine), F.$str("\uF4A1"),
                  standardFormRecursive(function.arg2(), Precedence.FUNCTION, form,
                      engine))),
                  Precedence.FUNCTION, precedence);
            }
          }
          if (function.isNot() && function.argSize() == 1) {
            return parenthesizeRow(
                F.RowBox(F.list(F.$str("!"),
                    standardFormRecursive(function.arg1(), Precedence.NOT, form, engine))),
                Precedence.NOT, precedence);
          }
          if (function.isAST(S.Factorial, 2) || function.isAST(S.Factorial2, 2)) {
            // n! and n!!: an operand which is no atom or function call is put in parentheses
            return parenthesizeRow(
                F.RowBox(F.list(
                    standardFormRecursive(function.arg1(), Precedence.FACTORIAL + 1, form, engine),
                    F.$str(function.isAST(S.Factorial) ? "!" : "!!"))),
                Precedence.FACTORIAL, precedence);
          }
          if (function.isAST(S.Part) && function.argSize() >= 2) {
            return partBox(function, form, engine);
          }
          IExpr operatorBox = operatorBox(function, precedence, form, engine);
          if (operatorBox.isPresent()) {
            return operatorBox;
          }
          if (function.head().isSymbol()) {
            StandardFormOperator operator = operatorFor((ISymbol) function.head());
            StandardFormOperator prefix = PREFIX_OPERATOR_MAP.get(function.head());
            if (prefix != null && function.argSize() == 1) {
              // ±a: the operand of a lower precedence in parentheses
              return parenthesizeRow(
                  F.RowBox(F.list(F.$str(prefix.fOperator), standardFormRecursive(function.arg1(),
                      prefix.fPrecedence + 1, form, engine))),
                  prefix.fPrecedence, precedence);
            }
            if (operator != null && operator.isWritten(function)) {
              IASTAppendable argsList = F.ListAlloc(function.size());
              if (operator.convert(argsList, function, precedence, form, engine)) {
                return F.RowBox(argsList);
              }
            }
          }
          if (form == S.TraditionalForm) {
            IExpr notation = traditionalNotationBox(function, precedence, form, engine);
            if (notation.isPresent()) {
              return notation;
            }
            IExpr head = function.head();
            if (head.isSymbol() && INVERSE_NAMES.containsKey(head) && function.argSize() == 1) {
              // arcsin(x) is sin^-1(x)
              return traditionalCallBox(function,
                  F.binaryAST2(S.SuperscriptBox, F.$str(INVERSE_NAMES.get(head)),
                      F.RowBox(F.list(F.$str("-"), F.$str("1")))),
                  form, engine);
            }
            if (!isBracketedBuiltin(head)) {
              return traditionalCallBox(function,
                  head.isSymbol() && head != S.E ? F.$str(traditionalName((ISymbol) head))
                      : standardFormRecursive(head, Precedence.POWER, form, engine),
                  form, engine);
            }
          }
          IASTAppendable list = F.ListAlloc(4);
          // a head which is an operator expression needs parentheses: (a+b)[c] isn't a+b[c]
          list.append(
              standardFormRecursive(function.head(), PART_PRECEDENCE, form, engine));
          list.append("[");
          appendArgumentRow(list, function, form, engine);
          list.append("]");
          return F.RowBox(list);
        }
      } else if (expr instanceof IPatternObject) {
        IExpr pattern = patternBox((IPatternObject) expr, precedence, form, engine);
        if (pattern.isPresent()) {
          return pattern;
        }
      } else if (expr.isSymbol()) {
        return F.$str(expr.toString());
      } else if (expr.isNumber()) {
        return numberBox((INumber) expr, precedence, form);
      }
      return F.$str(expr.toString());
    }

    /**
     * The pattern objects which are written with an operator: <code>a:p</code>, <code>p..</code>
     * and <code>p...</code>.
     *
     * @return {@link F#NIL} for a pattern which is one word, like <code>x_</code>
     */
    private static @AllowNIL IExpr patternBox(IPatternObject pattern, int precedence, IExpr form,
        EvalEngine engine) {
      if (pattern instanceof RepeatedPattern || pattern instanceof PatternNested) {
        IAST fullForm = pattern.toFullFormAST();
        if (fullForm != null && fullForm.isPresent()) {
          return standardFormRecursive(fullForm, precedence, form, engine);
        }
      }
      return F.NIL;
    }

    /**
     * The operators which aren't plain infix operators between their arguments: the ones written
     * behind their argument, slots, definitions with a tag, <code>x_:0</code>, a message name and
     * a chain of different comparisons.
     *
     * @return {@link F#NIL} for any other function
     */
    private static @AllowNIL IExpr operatorBox(IAST function, int precedence, IExpr form,
        EvalEngine engine) {
      final IExpr head = function.head();
      if (!head.isBuiltInSymbol()) {
        return F.NIL;
      }
      final int argSize = function.argSize();
      if (argSize == 1) {
        IExpr arg1 = function.arg1();
        if (head == S.Slot || head == S.SlotSequence) {
          if ((arg1.isInteger() && !arg1.isNegative())
              || (head == S.Slot && arg1.isString() && isName(arg1.toString()))) {
            return F.$str((head == S.Slot ? "#" : "##") + arg1.toString());
          }
          return F.NIL;
        }
        StandardFormOperator postfix = POSTFIX_OPERATOR_MAP.get(head);
        if (postfix != null) {
          return parenthesizeRow(
              F.RowBox(F.list(
                  standardFormRecursive(arg1, postfix.fPrecedence + 1, form, engine),
                  F.$str(postfix.fOperator))),
              postfix.fPrecedence, precedence);
        }
        return F.NIL;
      }
      if (function.isAST(S.Apply, 4) && function.arg3().isList1()
          && function.arg3().first().isOne()) {
        // Apply(f, x, {1}) is what f@@@x is read as
        IASTAppendable row = F.ListAlloc(3);
        MAP_APPLY.convert(row, F.Apply(function.arg1(), function.arg2()), precedence, form, engine);
        return F.RowBox(row);
      }
      if (argSize == 2 && head == S.Pattern && function.arg1().isSymbol()) {
        return parenthesizeRow(F.RowBox(F.list(F.$str(function.arg1().toString()), F.$str(":"),
            standardFormRecursive(function.arg2(), Precedence.PATTERN + 1, form, engine))),
            Precedence.PATTERN, precedence);
      }
      if (argSize == 2 && head == S.Optional && function.arg1() instanceof IPatternObject) {
        return parenthesizeRow(F.RowBox(F.list(
            standardFormRecursive(function.arg1(), Precedence.PATTERN + 1, form, engine),
            F.$str(":"),
            standardFormRecursive(function.arg2(), Precedence.PATTERN + 1, form, engine))),
            Precedence.PATTERN, precedence);
      }
      if (argSize == 2 && head == S.MessageName && function.arg2().isString()
          && isName(function.arg2().toString())) {
        return F.binaryAST2(S.StyleBox, F.RowBox(F.list(
            standardFormRecursive(function.arg1(), PART_PRECEDENCE, form, engine), F.$str("::"),
            F.$str(function.arg2().toString()))), F.$str("MessageName"));
      }
      if (argSize == 2 && head == S.Divide) {
        return F.FractionBox(standardFormRecursive(function.arg1(), 0, form, engine),
            standardFormRecursive(function.arg2(), 0, form, engine));
      }
      if (argSize == 2 && head == S.TagSet && function.arg2().isAST(S.Unset, 2)) {
        // h /: p[h] =. is read as the assignment with the Unset as its left-hand side
        return operatorBox(F.binaryAST2(S.TagUnset, function.arg1(), function.arg2().first()),
            precedence, form, engine);
      }
      if ((argSize == 3 && (head == S.TagSet || head == S.TagSetDelayed))
          || (argSize == 2 && head == S.TagUnset)) {
        IASTAppendable row = F.ListAlloc(5);
        row.append(standardFormRecursive(function.arg1(), Precedence.TAGSET + 1, form, engine));
        row.append(F.$str("/:"));
        row.append(standardFormRecursive(function.arg2(), Precedence.TAGSET + 1, form, engine));
        row.append(F.$str(head == S.TagSet ? "=" : head == S.TagSetDelayed ? ":=" : "=."));
        if (argSize == 3) {
          row.append(standardFormRecursive(function.arg3(), Precedence.TAGSET, form, engine));
        }
        return parenthesizeRow(F.RowBox(row), Precedence.TAGSET, precedence);
      }
      if (head == S.Inequality && argSize >= 3 && (argSize & 1) == 1) {
        IASTAppendable row = F.ListAlloc(argSize);
        for (int i = 1; i <= argSize; i++) {
          IExpr arg = function.get(i);
          if ((i & 1) == 0) {
            StandardFormOperator comparison =
                traditionalComparison(arg) == null ? null : operatorFor((ISymbol) arg);
            if (comparison == null) {
              return F.NIL;
            }
            row.append(comparison.fOperator);
          } else {
            row.append(standardFormRecursive(arg, Precedence.LESS + 1, form, engine));
          }
        }
        return parenthesizeRow(F.RowBox(row), Precedence.LESS, precedence);
      }
      return F.NIL;
    }

    /** Whether the text is a name: a letter, then letters and digits. */
    private static boolean isName(String text) {
      if (text.isEmpty() || !Character.isLetter(text.charAt(0))) {
        return false;
      }
      return text.chars().allMatch(Character::isLetterOrDigit);
    }

    /**
     * Append the comma-separated <code>RowBox</code> of the arguments of <code>function</code> to
     * <code>list</code>. The arguments are separated by commas, so each one is boxed at precedence
     * <code>0</code>. Nothing is appended for a function without arguments.
     *
     * @param list the boxes of the enclosing bracket construct
     * @param function the function whose arguments are boxed
     * @param form the box form
     * @param engine the evaluation engine
     */
    private static void appendArgumentRow(IASTAppendable list, IAST function, IExpr form,
        EvalEngine engine) {
      if (function.argSize() == 1) {
        // a single argument is no row of its own: RowBox({"f", "[", "x", "]"})
        list.append(standardFormRecursive(function.getRule(1), 0, form, engine));
      } else if (function.argSize() > 0) {
        IASTAppendable argsList = F.ListAlloc(function.size());
        for (int i = 1; i < function.size(); i++) {
          argsList.append(standardFormRecursive(function.getRule(i), 0, form, engine));
          if (i < function.argSize()) {
            argsList.append(",");
          }
        }
        list.append(F.RowBox(argsList));
      }
    }

    /**
     * <code>Piecewise({{v1, c1}, ...}, default)</code> as a brace in front of a grid with one row
     * <code>{v, c}</code> per case and the default in a last row with the condition
     * <code>True</code>.
     *
     * @return {@link F#NIL} if the cases are not a list of pairs
     */
    private static @AllowNIL IExpr piecewiseBox(IAST piecewise, IExpr form, EvalEngine engine) {
      if (!piecewise.arg1().isList()) {
        return F.NIL;
      }
      IAST cases = (IAST) piecewise.arg1();
      IASTAppendable rows = F.ListAlloc(cases.size() + 1);
      for (IExpr pair : cases) {
        if (!pair.isList2()) {
          return F.NIL;
        }
        rows.append(F.list(standardFormRecursive(pair.first(), 0, form, engine),
            standardFormRecursive(pair.second(), 0, form, engine)));
      }
      if (piecewise.isAST2()) {
        rows.append(F.list(standardFormRecursive(piecewise.arg2(), 0, form, engine),
            F.ternaryAST3(S.TagBox, F.$str("True"), F.$str("PiecewiseDefault"),
                F.Rule(S.AutoDelete, S.True))));
      }
      IAST grid = F.ast(new IExpr[] {rows, //
          F.Rule(S.ColumnAlignments, F.list(S.Left)), //
          F.Rule(S.ColumnSpacings, F.num(1.2)), //
          F.Rule(S.ColumnWidths, S.Automatic), //
          F.Rule(S.AllowedDimensions, F.list(F.C2, S.Automatic)), //
          F.Rule(S.Selectable, S.True), //
          F.Rule(S.Editable, S.True)}, S.GridBox);
      IAST brace = F.ast(new IExpr[] {F.list(F.list(F.$str(""), grid)), //
          F.Rule(S.ColumnAlignments, F.list(S.Left)), //
          F.Rule(S.ColumnSpacings, F.num(0.5)), //
          F.Rule(S.ColumnWidths, S.Automatic)}, S.GridBox);
      return F.ast(new IExpr[] {brace, F.$str("Piecewise"), //
          F.Rule(S.SyntaxForm, S.Equal), //
          F.Rule(S.SelectWithContents, S.True), //
          F.Rule(S.StripWrapperBoxes, S.True), //
          F.Rule(S.Selectable, S.False), //
          F.Rule(S.Editable, S.False), //
          F.Rule(S.DeleteWithContents, S.True)}, S.TagBox);
    }

    /** The names of the item size and frame options of a <code>GridBox</code>, no functions. */
    private static final ISymbol GRID_BOX_ITEM_SIZE = S.initFinalHiddenSymbol("GridBoxItemSize");

    private static final ISymbol GRID_BOX_ITEM_STYLE =
        S.initFinalHiddenSymbol("GridBoxItemStyle");

    private static final ISymbol GRID_BOX_FRAME = S.initFinalHiddenSymbol("GridBoxFrame");

    private static final ISymbol GRID_BOX_ALIGNMENT = S.initFinalHiddenSymbol("GridBoxAlignment");

    private static final ISymbol GRID_BOX_SPACINGS = S.initFinalHiddenSymbol("GridBoxSpacings");

    /** The name of the option of a <code>GridBox</code> which draws lines between its cells. */
    private static final ISymbol GRID_BOX_DIVIDERS = S.initFinalHiddenSymbol("GridBoxDividers");

    /** <code>{"Columns" -> {{value}}, "Rows" -> {{value}}}</code> */
    private static IAST columnsAndRows(IExpr value) {
      return F.list(F.Rule(F.$str("Columns"), F.list(F.list(value))),
          F.Rule(F.$str("Rows"), F.list(F.list(value))));
    }

    /**
     * Whether an option name is <code>symbol</code>, written as the symbol or as its name. The
     * name is compared ignoring case, because a built-in symbol may be stored under its lower case
     * name.
     */
    private static boolean isOptionName(IExpr name, ISymbol symbol) {
      return name == symbol
          || (name.isString() && name.toString().equalsIgnoreCase(symbol.getSymbolName()));
    }

    /**
     * Append an option of a <code>Grid</code> or <code>Column</code> to its grid box: a frame around
     * every cell is the grid box's own option, any other option is kept as it is and read back with
     * the grid.
     */
    private static void appendGridOption(IASTAppendable gridBox, IExpr option) {
      if (isOptionName(option.first(), S.Frame) && option.second() == S.All) {
        gridBox.append(F.Rule(GRID_BOX_FRAME, columnsAndRows(S.True)));
      } else {
        gridBox.append(option);
      }
    }

    /**
     * The styles of the cells of a grid box for the <code>ItemStyle</code> of a <code>Grid</code>
     * or <code>Column</code>: one style is the style of all columns and rows, a list of styles
     * belongs to the rows of a column.
     *
     * @return {@link F#NIL} if the option is another one or stays an option of the grid
     */
    private static @AllowNIL IExpr itemStyle(IExpr option, boolean column) {
      if (!isOptionName(option.first(), S.ItemStyle)) {
        return F.NIL;
      }
      final IExpr style = option.second();
      if (!style.isList()) {
        return F.Rule(GRID_BOX_ITEM_STYLE, columnsAndRows(style));
      }
      return column && ((IAST) style).forAll(x -> !x.isList())
          ? F.Rule(GRID_BOX_ITEM_STYLE,
              F.list(F.Rule(F.$str("Columns"), F.list(F.list(S.Automatic))),
                  F.Rule(F.$str("Rows"), style)))
          : F.NIL;
    }

    /** The elementary functions <code>TraditionalForm</code> writes in lower case. */
    private static final Map<ISymbol, String> TRADITIONAL_NAMES = new IdentityHashMap<>();

    static {
      ISymbol[] lowerCase = {S.Sin, S.Cos, S.Tan, S.Cot, S.Sec, S.Csc, S.Sinh, S.Cosh, S.Tanh,
          S.Coth, S.Sech, S.Csch, S.Log};
      for (ISymbol symbol : lowerCase) {
        TRADITIONAL_NAMES.put(symbol, symbol.toString().toLowerCase(java.util.Locale.ROOT));
      }
    }

    /** Further functions <code>TraditionalForm</code> writes in lower case, without exponents. */
    private static final Map<ISymbol, String> LOWER_CASE_NAMES = new IdentityHashMap<>();

    /** The inverse functions written as <code>sin^-1</code>, by the name of the function. */
    private static final Map<ISymbol, String> INVERSE_NAMES = new IdentityHashMap<>();

    static {
      for (ISymbol symbol : new ISymbol[] {S.Max, S.Min, S.GCD, S.LCM, S.Erf, S.Erfc, S.Exp}) {
        LOWER_CASE_NAMES.put(symbol, symbol.toString().toLowerCase(java.util.Locale.ROOT));
      }
      ISymbol[] inverse = {S.ArcSin, S.ArcCos, S.ArcTan, S.ArcCot, S.ArcSec, S.ArcCsc, S.ArcSinh,
          S.ArcCosh, S.ArcTanh, S.ArcCoth, S.ArcSech, S.ArcCsch};
      for (ISymbol symbol : inverse) {
        INVERSE_NAMES.put(symbol, symbol.toString().substring(3).toLowerCase(java.util.Locale.ROOT));
      }
    }

    static {
      for (Map.Entry<ISymbol, String> entry : TRADITIONAL_NAMES.entrySet()) {
        BoxNotation.addTraditionalName(entry.getValue(), entry.getKey().toString());
      }
      for (Map.Entry<ISymbol, String> entry : LOWER_CASE_NAMES.entrySet()) {
        BoxNotation.addTraditionalName(entry.getValue(), entry.getKey().toString());
      }
      for (Map.Entry<ISymbol, String> entry : INVERSE_NAMES.entrySet()) {
        BoxNotation.addInverseName(entry.getValue(), entry.getKey().toString());
      }
    }

    /** The name of a function in <code>TraditionalForm</code>: <code>sin</code> for <code>Sin</code>. */
    private static String traditionalName(ISymbol head) {
      String name = TRADITIONAL_NAMES.get(head);
      if (name == null) {
        name = LOWER_CASE_NAMES.get(head);
      }
      return name != null ? name : head.toString();
    }

    /**
     * A built-in function which is no mathematical function, such as <code>Length</code>, keeps
     * its brackets in <code>TraditionalForm</code>; mathematical and user-defined functions take
     * parentheses.
     */
    private static boolean isBracketedBuiltin(IExpr head) {
      return head.isBuiltInSymbol() && head != S.E && !TRADITIONAL_NAMES.containsKey(head)
          && !LOWER_CASE_NAMES.containsKey(head) && !((ISymbol) head).hasNumericFunctionAttribute();
    }

    /**
     * A function call in <code>TraditionalForm</code>: the name followed by the arguments in
     * parentheses, <code>RowBox({"sin", "(", "x", ")"})</code>.
     *
     * @param name the box of the function name, which may carry an exponent
     */
    private static IExpr traditionalCallBox(IAST function, IExpr name, IExpr form,
        EvalEngine engine) {
      IASTAppendable list = F.ListAlloc(4);
      list.append(name);
      list.append("(");
      appendArgumentRow(list, function, form, engine);
      list.append(")");
      return F.RowBox(list);
    }

    /**
     * The textbook notation of a function in <code>TraditionalForm</code>: a derivative as a
     * quotient of differentials, integrals, sums and products with their signs, a template for an
     * absolute value, a binomial coefficient and <code>₂F₁</code>, a generalized hypergeometric
     * function as <code>ₚF_q(a…; b…; z)</code> and the vector operators as <code>∇</code> with the
     * coordinates below.
     *
     * @return {@link F#NIL} for any other function
     */
    private static @AllowNIL IExpr traditionalNotationBox(IAST function, int precedence, IExpr form,
        EvalEngine engine) {
      if ((function.isAST(S.D) || function.isAST(S.Dt)) && function.argSize() >= 2) {
        return derivativeBox(function, form, engine);
      }
      if (function.isAST(S.Dt, 2)) {
        return parenthesizeRow(
            F.RowBox(F.list(F.binaryAST2(S.TagBox, F.$str(DIFFERENTIAL_D), S.Dt),
                standardFormRecursive(function.arg1(), Precedence.POWER, form, engine))),
            Precedence.TIMES, precedence);
      }
      if ((function.isAST(S.ForAll) || function.isAST(S.Exists))
          && (function.argSize() == 2 || function.argSize() == 3)) {
        return quantifierBox(function, precedence, form, engine);
      }
      if (function.argSize() == 3 && !function.arg2().isList() && !function.arg3().isList()) {
        final IExpr transform = transformBox(function, form, engine);
        if (transform.isPresent()) {
          return transform;
        }
      }
      if (function.isAST(S.Log, 3)) {
        return F.RowBox(F.List(
            F.binaryAST2(S.SubscriptBox, F.$str("log"),
                standardFormRecursive(function.arg1(), 0, form, engine)),
            F.$str("("), standardFormRecursive(function.arg2(), 0, form, engine), F.$str(")")));
      }
      if (function.isAST(S.Integrate) && function.argSize() >= 2) {
        return integralBox(function, precedence, form, engine);
      }
      if (function.isAST(S.Sum, 3) || function.isAST(S.Product, 3)) {
        return bigOperatorBox(function, precedence, form, engine);
      }
      if (function.isAST(S.Surd, 3)) {
        return F.ast(new IExpr[] {standardFormRecursive(function.arg1(), 0, form, engine),
            standardFormRecursive(function.arg2(), 0, form, engine), F.Rule(SURD_FORM, S.True),
            F.Rule(S.MultilineFunction, S.None)}, S.RadicalBox);
      }
      if (function.isAST(S.Abs, 2) || function.isAST(S.Binomial, 3)
          || function.isAST(S.Hypergeometric0F1, 3) || function.isAST(S.Hypergeometric1F1, 4)
          || function.isAST(S.Hypergeometric2F1, 5)) {
        // a template with the name of the function, which is drawn as |x|, as a stacked pair and
        // with the numbers of the parameters beside the F
        return F.binaryAST2(S.TemplateBox,
            boxes(function, 0, form, engine),
            F.$str(function.head().toString()));
      }
      if (function.isAST(S.SphericalHarmonicY, 5)) {
        // Y_l^m(theta, phi): the degree and the order as subscript and superscript of the name
        IASTAppendable angles = F.ListAlloc(3);
        angles.append(standardFormRecursive(function.arg3(), 0, form, engine));
        angles.append(F.$str(","));
        angles.append(standardFormRecursive(function.arg4(), 0, form, engine));
        IExpr name = F.ternaryAST3(S.SubsuperscriptBox, F.$str("Y"),
            standardFormRecursive(function.arg1(), 0, form, engine),
            standardFormRecursive(function.arg2(), 0, form, engine));
        return F.RowBox(F.List(name, F.$str("("), F.RowBox(angles), F.$str(")")));
      }
      if (function.isAST(S.HypergeometricPFQ, 4) && function.arg1().isList()
          && function.arg2().isList()) {
        return hypergeometricBox((IAST) function.arg1(), (IAST) function.arg2(), function.arg3(),
            form, engine);
      }
      if ((function.isAST(S.Div, 3) || function.isAST(S.Laplacian, 3))
          && function.arg2().isList()) {
        IExpr coordinates = standardFormRecursive(function.arg2(), 0, form, engine);
        IExpr operand = standardFormRecursive(function.arg1(), Precedence.TIMES + 1, form, engine);
        if (function.isAST(S.Div)) {
          return F.RowBox(F.list(F.binaryAST2(S.SubscriptBox, F.$str("∇"), coordinates),
              F.$str("⋅"), operand));
        }
        return F.RowBox(F.list(
            F.ternaryAST3(S.SubsuperscriptBox, F.$str("∇"), coordinates, F.$str("2")),
            operand));
      }
      return F.NIL;
    }

    /** The character <code>\\[DifferentialD]</code>. */
    private static final String DIFFERENTIAL_D = "\uF74C";

    /** <code>ForAll(x, c, p)</code> as <code>∀</code> with <code>x, c</code> below, and p. */
    private static IExpr quantifierBox(IAST quantifier, int precedence, IExpr form,
        EvalEngine engine) {
      final IExpr variables = standardFormRecursive(quantifier.arg1(), 0, form, engine);
      final IExpr below = quantifier.argSize() == 2 ? variables
          : F.RowBox(F.list(variables, F.$str(","),
              standardFormRecursive(quantifier.arg2(), 0, form, engine)));
      return parenthesizeRow(
          F.RowBox(F.list(
              F.binaryAST2(S.SubscriptBox, F.$str(quantifier.isAST(S.ForAll) ? "∀" : "∃"), below),
              standardFormRecursive(quantifier.last(), Precedence.NOT, form, engine))),
          Precedence.IMPLIES, precedence);
    }

    /**
     * <code>LaplaceTransform(f, t, s)</code> as <code>ℒ_t[f](s)</code>, an inverse transform with
     * the superscript <code>-1</code>.
     *
     * @return {@link F#NIL} for another function
     */
    private static @AllowNIL IExpr transformBox(IAST transform, IExpr form, EvalEngine engine) {
      final boolean inverse =
          transform.isAST(S.InverseLaplaceTransform) || transform.isAST(S.InverseFourierTransform);
      final boolean laplace =
          transform.isAST(S.InverseLaplaceTransform) || transform.isAST(S.LaplaceTransform);
      if (!inverse && !laplace && !transform.isAST(S.FourierTransform)) {
        return F.NIL;
      }
      final IExpr letter = F.$str(laplace ? "ℒ" : "ℱ");
      final IExpr variable = standardFormRecursive(transform.arg2(), 0, form, engine);
      final IExpr sign = inverse
          ? F.ternaryAST3(S.SubsuperscriptBox, letter, variable,
              F.RowBox(F.list(F.$str("-"), F.$str("1"))))
          : F.binaryAST2(S.SubscriptBox, letter, variable);
      return F.RowBox(F.list(
          F.RowBox(F.List(sign, F.$str("["),
              standardFormRecursive(transform.arg1(), 0, form, engine), F.$str("]"))),
          F.RowBox(F.list(F.$str("("), standardFormRecursive(transform.arg3(), 0, form, engine),
              F.$str(")")))));
    }

    /**
     * <code>D(f, x, {y, 2})</code> as <code>∂³f/(∂x ∂y²)</code>, <code>Dt</code> with
     * <code>ⅆ</code> and <code>D(f, {{x,y}})</code> with the list below. A quotient is
     * differentiated by the operator <code>∂/∂x</code> written in front of it instead.
     *
     * @return {@link F#NIL} if an order is no positive integer
     */
    private static @AllowNIL IExpr derivativeBox(IAST d, IExpr form, EvalEngine engine) {
      final IExpr sign = F.$str(d.isAST(S.D) ? "∂" : DIFFERENTIAL_D);
      IASTAppendable differentials = F.ListAlloc(d.size() * 2);
      int order = 0;
      for (int i = 2; i < d.size(); i++) {
        IExpr variable = d.get(i);
        if (variable.isRuleAST()) {
          return F.NIL;
        }
        int n = 1;
        if (variable.isList1() && variable.first().isList()) {
          order++;
          if (differentials.argSize() > 0) {
            differentials.append(F.$str("\u2009"));
          }
          // the row of the elements begins behind the first argument
          final IASTAppendable elements = F.ListAlloc(variable.first().size());
          elements.append(sign);
          elements.appendArgs((IAST) variable.first());
          differentials.append(F.RowBox(F.list(sign, F.RowBox(
              F.list(F.$str("{"), scriptRow(elements, form, engine), F.$str("}"))))));
          continue;
        }
        if (variable.isList()) {
          if (!variable.isList2() || !variable.second().isInteger()) {
            return F.NIL;
          }
          n = variable.second().toIntDefault();
          if (n <= 0) {
            return F.NIL;
          }
          variable = variable.first();
        }
        order += n;
        IExpr variableBox = standardFormRecursive(variable, Precedence.POWER, form, engine);
        if (differentials.argSize() > 0) {
          // a thin space between the differentials
          differentials.append(F.$str(" "));
        }
        differentials.append(F.RowBox(F.list(sign, n == 1 ? variableBox
            : F.binaryAST2(S.SuperscriptBox, variableBox, F.$str(Integer.toString(n))))));
      }
      IExpr partial = order == 1 ? sign
          : F.binaryAST2(S.SuperscriptBox, sign, F.$str(Integer.toString(order)));
      IExpr below = differentials.argSize() == 1 ? differentials.arg1() : F.RowBox(differentials);
      IExpr derivand = d.arg1();
      IExpr derivandBox = standardFormRecursive(derivand, Precedence.TIMES + 1, form, engine);
      if (isQuotient(derivand)) {
        return F.binaryAST2(S.TagBox,
            F.RowBox(F.list(F.FractionBox(partial, below), derivandBox)), d.head());
      }
      return F.ternaryAST3(S.FractionBox, F.RowBox(F.list(partial, derivandBox)), below,
          F.Rule(S.MultilineFunction, S.None));
    }

    /** The name of the option of a <code>RadicalBox</code> which marks a real-valued root. */
    private static final ISymbol SURD_FORM = S.initFinalHiddenSymbol("SurdForm");

    /** Sums, products and integrals bind more tightly than a sum and less than a product. */
    private static final int BIG_OPERATOR_PRECEDENCE = Precedence.PLUS + 5;

    /**
     * <code>Integrate(f, {x, a, b})</code> as <code>∫</code> with its limits, the integrand and
     * <code>ⅆx</code>. The integral over the last variable is the innermost one; the differentials
     * stand in one row behind the integrand, that of the innermost integral first.
     *
     * @return {@link F#NIL} if the function has options or an iterator is no variable or
     *         <code>{variable, lower, upper}</code>
     */
    private static @AllowNIL IExpr integralBox(IAST integrate, int precedence, IExpr form,
        EvalEngine engine) {
      for (int i = 2; i < integrate.size(); i++) {
        IExpr iterator = integrate.get(i);
        IExpr variable = iterator.isList3() ? iterator.first() : iterator;
        if (!variable.isVariable()) {
          return F.NIL;
        }
      }
      IASTAppendable row = F.ListAlloc(integrate.argSize());
      row.append(standardFormRecursive(integrate.arg1(), BIG_OPERATOR_PRECEDENCE, form, engine));
      IASTAppendable signs = F.ListAlloc(integrate.argSize());
      for (int i = integrate.argSize(); i >= 2; i--) {
        IExpr iterator = integrate.get(i);
        IExpr sign = F.$str("\u222B");
        IExpr variable = iterator;
        if (iterator.isList3()) {
          variable = iterator.first();
          sign = F.ternaryAST3(S.SubsuperscriptBox, sign,
              standardFormRecursive(((IAST) iterator).arg2(), 0, form, engine),
              standardFormRecursive(((IAST) iterator).arg3(), 0, form, engine));
        }
        // the character \[DifferentialD]
        row.append(F.RowBox(F.list(F.$str("\uF74C"),
            standardFormRecursive(variable, Precedence.POWER, form, engine))));
        signs.append(sign);
      }
      IExpr boxes = F.RowBox(row);
      for (IExpr sign : signs) {
        boxes = F.RowBox(F.list(sign, boxes));
      }
      return parenthesize(boxes, BIG_OPERATOR_PRECEDENCE, precedence);
    }

    /**
     * <code>Sum(f, {k, a, b})</code> and <code>Product(f, {k, a, b})</code> as their sign with
     * <code>k=a</code> below and <code>b</code> above it, in front of <code>f</code>.
     *
     * @return {@link F#NIL} for an iterator with a step or a list of values
     */
    private static @AllowNIL IExpr bigOperatorBox(IAST function, int precedence, IExpr form,
        EvalEngine engine) {
      IExpr iterator = function.arg2();
      IExpr sign = F.$str(function.isAST(S.Sum) ? "\u2211" : "\u220F");
      if (iterator.isVariable()) {
        sign = F.binaryAST2(S.UnderscriptBox, sign, F.$str(iterator.toString()));
      } else if (iterator.isList3() && iterator.first().isVariable()) {
        sign = F.ternaryAST3(S.UnderoverscriptBox, sign,
            F.RowBox(F.list(F.$str(iterator.first().toString()), F.$str("="),
                standardFormRecursive(((IAST) iterator).arg2(), 0, form, engine))),
            standardFormRecursive(((IAST) iterator).arg3(), 0, form, engine));
      } else {
        return F.NIL;
      }
      return parenthesize(
          F.RowBox(F.list(sign,
              standardFormRecursive(function.arg1(), BIG_OPERATOR_PRECEDENCE, form, engine))),
          BIG_OPERATOR_PRECEDENCE, precedence);
    }

    /** The name of an option of a <code>GridBox</code>, no function. */
    private static final ISymbol ROW_ALIGNMENTS = S.initFinalHiddenSymbol("RowAlignments");

    /** The rows of a matrix as a grid in parentheses. */
    private static IExpr matrixBox(IAST matrix, IExpr form, EvalEngine engine) {
      IAST grid = F.ast(new IExpr[] {gridRows(matrix, true, form, engine), //
          F.Rule(S.RowSpacings, F.C1), //
          F.Rule(S.ColumnSpacings, F.C1), //
          F.Rule(ROW_ALIGNMENTS, S.Baseline), //
          F.Rule(S.ColumnAlignments, S.Center)}, S.GridBox);
      // the character \[NoBreak] keeps the parentheses on the line of the grid
      IExpr noBreak = F.$str("\u2060");
      return F.RowBox(F.List(F.$str("("), noBreak, grid, noBreak, F.$str(")")));
    }

    /** Whether the expression is written as a fraction. */
    private static boolean isQuotient(IExpr expr) {
      if (expr.isRational() && !expr.isInteger()) {
        return true;
      }
      if (expr.isPower()) {
        return expr.isNegativeNumberPower();
      }
      return expr.isTimes() && ((IAST) expr).exists(x -> isQuotient(x));
    }

    /** <code>ₚF_q(a1, …; b1, …; z)</code>, with the counts of the parameters as subscripts. */
    private static IExpr hypergeometricBox(IAST upper, IAST lower, IExpr z, IExpr form,
        EvalEngine engine) {
      IExpr name = F.RowBox(F.list(
          F.binaryAST2(S.SubscriptBox, F.$str(""), F.$str(Integer.toString(upper.argSize()))),
          F.binaryAST2(S.SubscriptBox, F.$str("F"), F.$str(Integer.toString(lower.argSize())))));
      IASTAppendable row = F.ListAlloc(2 * (upper.size() + lower.size()) + 2);
      for (IAST parameters : new IAST[] {upper, lower}) {
        for (int i = 1; i < parameters.size(); i++) {
          if (i > 1) {
            row.append(F.$str(","));
          }
          row.append(standardFormRecursive(parameters.get(i), 0, form, engine));
        }
        row.append(F.$str(";"));
      }
      row.append(standardFormRecursive(z, 0, form, engine));
      return F.RowBox(F.List(name, F.$str("("), F.RowBox(row), F.$str(")")));
    }

    /**
     * <code>sin^n(x)</code>: in <code>TraditionalForm</code> an integer or symbolic power of a
     * function written in lower case goes on the function name.
     *
     * @return {@link F#NIL} for any other power or form
     */
    private static @AllowNIL IExpr traditionalPowerBox(IExpr base, IExpr exponent, IExpr form,
        EvalEngine engine) {
      if (form != S.TraditionalForm || !base.isAST()
          || !(exponent.isInteger() || exponent.isSymbol())) {
        return F.NIL;
      }
      String name = TRADITIONAL_NAMES.get(base.head());
      if (name == null) {
        return F.NIL;
      }
      if (base.isAST(S.Log, 3)) {
        // the base of the logarithm below the exponent
        return F.RowBox(F.List(
            F.ternaryAST3(S.SubsuperscriptBox, F.$str(name),
                standardFormRecursive(base.first(), 0, form, engine),
                standardFormRecursive(exponent, 0, form, engine)),
            F.$str("("), standardFormRecursive(base.second(), 0, form, engine), F.$str(")")));
      }
      return traditionalCallBox((IAST) base, F.binaryAST2(S.SuperscriptBox, F.$str(name),
          standardFormRecursive(exponent, 0, form, engine)), form, engine);
    }

    /**
     * The sign of a comparison in <code>TraditionalForm</code>: <code>≤</code> for
     * <code>LessEqual</code>, <code>≥</code> for <code>GreaterEqual</code> and
     * <code>≠</code> for <code>Unequal</code>.
     *
     * @return <code>null</code> for a head which isn't a comparison
     */
    private static String traditionalComparison(IExpr head) {
      if (head == S.Less) {
        return "<";
      }
      if (head == S.LessEqual) {
        return "≤";
      }
      if (head == S.Greater) {
        return ">";
      }
      if (head == S.GreaterEqual) {
        return "≥";
      }
      if (head == S.Equal) {
        return "==";
      }
      if (head == S.Unequal) {
        return "≠";
      }
      return null;
    }

    /**
     * The boxes of a comparison chain, a conjunction, a disjunction or a negation in
     * <code>TraditionalForm</code>: <code>Inequality(x, LessEqual, y, Less, z)</code> is the row
     * <code>x ≤ y &lt; z</code>; <code>And</code>, <code>Or</code> and <code>Not</code> are
     * written with <code>∧</code>, <code>∨</code> and <code>¬</code>. A
     * logical connective inside a conjunction or a disjunction is put in parentheses.
     *
     * @return {@link F#NIL} if the expression is none of these
     */
    private static @AllowNIL IExpr traditionalLogicBox(IAST function, int precedence, IExpr form,
        EvalEngine engine) {
      final IExpr head = function.head();
      if (function.isAST(S.Inequality) && function.argSize() >= 3
          && (function.argSize() & 1) == 1) {
        IASTAppendable row = F.ListAlloc(function.size());
        for (int i = 1; i < function.size(); i++) {
          if ((i & 1) == 0) {
            String operator = traditionalComparison(function.get(i));
            if (operator == null) {
              return F.NIL;
            }
            row.append(operator);
          } else {
            row.append(standardFormRecursive(function.get(i), Precedence.LESS + 1, form, engine));
          }
        }
        return parenthesizeRow(F.RowBox(row), Precedence.LESS, precedence);
      }
      if (function.argSize() >= 2
          && (head == S.LessEqual || head == S.GreaterEqual || head == S.Unequal)) {
        return infixRow(function, traditionalComparison(head), Precedence.LESS, precedence, form,
            engine);
      }
      if (function.isNot()) {
        return parenthesizeRow(
            F.RowBox(F.list(F.$str("¬"),
                standardFormRecursive(function.arg1(), Precedence.NOT, form, engine))),
            Precedence.NOT, precedence);
      }
      if ((function.isAnd() || function.isOr()) && function.argSize() >= 2) {
        return function.isAnd()
            ? infixRow(function, "∧", Precedence.AND, precedence, form, engine)
            : infixRow(function, "∨", Precedence.OR, precedence, form, engine);
      }
      return F.NIL;
    }

    /**
     * The arguments of <code>function</code> with <code>operator</code> in between. A logical
     * connective among them is put in parentheses.
     */
    private static IExpr infixRow(IAST function, String operator, int operatorPrecedence,
        int precedence, IExpr form, EvalEngine engine) {
      IASTAppendable row = F.ListAlloc(2 * function.size());
      for (int i = 1; i < function.size(); i++) {
        if (i > 1) {
          row.append(operator);
        }
        IExpr arg = function.get(i);
        if (arg.isAnd() || arg.isOr() || arg.isAST(S.Xor) || arg.isAST(S.Nand) || arg.isAST(S.Nor)
            || arg.isAST(S.Implies) || arg.isAST(S.Equivalent)) {
          row.append(F.RowBox(
              F.list(F.$str("("), standardFormRecursive(arg, 0, form, engine), F.$str(")"))));
        } else {
          row.append(standardFormRecursive(arg, operatorPrecedence + 1, form, engine));
        }
      }
      return parenthesizeRow(F.RowBox(row), operatorPrecedence, precedence);
    }

    /**
     * The boxes of the display wrapper <code>Infix</code>, <code>Prefix</code> or
     * <code>Postfix</code>: <code>InterpretationBox(RowBox({a, "+", b}), Infix({a, b}, "+"),
     * Editable -&gt; False)</code> for <code>Infix({a, b}, "+")</code>, which reads back as the
     * wrapper. A string operator is its characters, a single operand its own boxes.
     */
    private static IExpr operatorFormBox(OperatorFormLayout layout, IExpr wrapper, int precedence,
        IExpr form, EvalEngine engine) {
      IASTAppendable row = F.ListAlloc(layout.pieces.size() + 2);
      // the operator a ~f~ b has a space only on the outside of its two signs
      boolean opening = true;
      for (OperatorFormLayout.Piece piece : layout.pieces) {
        switch (piece.kind) {
          case SIGN:
            if (layout.defaultSign.equals("~")) {
              if (opening) {
                row.append(F.$str(" "));
                row.append(F.$str("~"));
              } else {
                row.append(F.$str("~"));
                row.append(F.$str(" "));
              }
              opening = !opening;
            } else {
              row.append(F.$str(layout.defaultSign));
            }
            break;
          case OPERATOR:
            row.append(piece.isText() ? F.$str(piece.expr.toString())
                : standardFormRecursive(piece.expr, 0, form, engine));
            break;
          default:
            row.append(standardFormRecursive(piece.expr,
                piece.precedence == Integer.MIN_VALUE ? 0 : piece.precedence, form, engine));
            break;
        }
      }
      IExpr boxes = F.ternaryAST3(S.InterpretationBox,
          row.argSize() == 1 ? row.arg1() : F.RowBox(row), wrapper, F.Rule(S.Editable, S.False));
      if (layout.isParenthesized(precedence)) {
        return F.RowBox(F.list(F.$str("("), boxes, F.$str(")")));
      }
      return boxes;
    }

    /**
     * The precedence of the part brackets <code>x[[i]]</code>: they bind more tightly than any
     * operator.
     */
    private static final int PART_PRECEDENCE = 1210;

    /**
     * The boxes of <code>x[[i, j, ...]]</code>: <code>RowBox({x, "\\[LeftDoubleBracket]", i,
     * "\\[RightDoubleBracket]"})</code>, several indices as a row separated by commas. An operator
     * expression <code>x</code> is put in parentheses.
     */
    private static IExpr partBox(IAST part, IExpr form, EvalEngine engine) {
      IExpr indices;
      if (part.argSize() == 2) {
        indices = standardFormRecursive(part.arg2(), 0, form, engine);
      } else {
        IASTAppendable row = F.ListAlloc(2 * part.argSize());
        for (int i = 2; i < part.size(); i++) {
          if (i > 2) {
            row.append(F.$str(","));
          }
          row.append(standardFormRecursive(part.get(i), 0, form, engine));
        }
        indices = F.RowBox(row);
      }
      IASTAppendable row = F.ListAlloc(4);
      row.append(standardFormRecursive(part.arg1(), PART_PRECEDENCE, form, engine));
      row.append(F.$str("\\[LeftDoubleBracket]"));
      row.append(indices);
      row.append(F.$str("\\[RightDoubleBracket]"));
      return F.RowBox(row);
    }

    /** The row in parentheses if its operator binds less tightly than the surrounding one. */
    private static IExpr parenthesizeRow(IExpr row, int rowPrecedence, int precedence) {
      if (precedence > rowPrecedence) {
        return F.RowBox(F.list(F.$str("("), row, F.$str(")")));
      }
      return row;
    }

    /**
     * A number in a number form wrapper as the number it is shown as: <code>NumberForm(2.71828, {4,
     * 2})</code> is <code>TagBox(InterpretationBox(StyleBox("\"2.72\"", ShowStringCharacters -&gt;
     * False), 2.71828, AutoDelete -&gt; True), NumberForm(#1, {4, 2})&amp;)</code>, a number in
     * scientific notation the row <code>7.08×10^7</code>. Without a specification the tag is the
     * bare form, <code>AccountingForm</code>. The <code>InterpretationBox</code> reads back as the
     * number and the tag as the wrapper.
     *
     * @return {@link F#NIL} if the wrapper does not format an integer or a real number
     */
    private static @AllowNIL IExpr numberFormBox(IAST formAST, EvalEngine engine) {
      NumberFormatter.FormattedNumber formatted =
          NumberFormPrinter.formatArgument(formAST, engine == null ? EvalEngine.get() : engine);
      if (formatted == null) {
        return F.NIL;
      }
      // the digits are a string box, drawn without its quotation marks
      IExpr shown = F.$str(quotedString(formatted.mantissa));
      if (formatted.scientific) {
        shown = F.RowBox(F.list(shown, F.$str(formatted.multiplier),
            F.binaryAST2(S.SuperscriptBox, F.$str("10"),
                F.$str(quotedString(Integer.toString(formatted.exponent))))));
      }
      IExpr value = formAST.arg1();
      // an integer can't be edited into another number; the digits of a real number are deleted
      // as a whole
      IExpr editing = value.isInteger() ? F.Rule(S.Editable, S.False)
          : F.Rule(S.AutoDelete, S.True);
      // the tag rebuilds the wrapper with its specification, or is the bare form without one
      IExpr tag = formAST.argSize() >= 2 ? F.Function(formAST.setAtCopy(1, F.Slot1))
          : formAST.head();
      return F.binaryAST2(S.TagBox, F.ternaryAST3(S.InterpretationBox,
          F.binaryAST2(S.StyleBox, shown, F.Rule(S.ShowStringCharacters, S.False)), value,
          editing), tag);
    }

    /**
     * A number form wrapper around an expression which is no single number, like
     * <code>NumberForm({2.71828, 0.0}, {4, 1})</code>: the expression is boxed with each of its
     * numbers, integers included, shown as the wrapper shows it alone, and the whole is tagged with
     * the wrapper, like a single number: <code>TagBox(RowBox({"{", RowBox({InterpretationBox(...),
     * ",", InterpretationBox(...)}), "}"}), NumberForm(#1, {4, 1})&amp;)</code>.
     *
     * @return {@link F#NIL} if the expression holds no number which the wrapper formats
     */
    private static @AllowNIL IExpr threadedNumberFormBox(IAST formAST, IExpr form,
        EvalEngine engine) {
      if (formAST.argSize() < 1) {
        return F.NIL;
      }
      final IExpr arg = formAST.arg1();
      if (!arg.isAST() && !arg.isFraction()) {
        return F.NIL;
      }
      final boolean[] found = new boolean[1];
      final IExpr wrapped = wrapRealNumbers(arg, formAST, found,
          engine == null ? EvalEngine.get() : engine);
      if (!found[0]) {
        return F.NIL;
      }
      final IExpr tag = formAST.argSize() >= 2 ? F.Function(formAST.setAtCopy(1, F.Slot1))
          : formAST.head();
      IExpr boxes = standardFormRecursive(wrapped, 0, form, engine);
      // the numbers are tagged once, for the whole expression
      boxes = boxes.replaceAll(
          box -> box.isAST(S.TagBox, 3) && box.second().equals(tag) ? box.first() : F.NIL)
          .orElse(boxes);
      return F.binaryAST2(S.TagBox, boxes, tag);
    }

    /**
     * Wrap every real number of <code>expr</code> which <code>formAST</code> formats in the form: a
     * fraction as the quotient of its wrapped numerator and denominator, an exponent not at all. A
     * negative coefficient of a product in a sum is wrapped as <code>-1</code> times its absolute
     * value, so that the sum shows its sign as the operator: <code>u - 1.41 v</code>; elsewhere the
     * number keeps its sign: <code>-1.41 v</code>.
     *
     * @param found set to <code>true</code> if a number was wrapped
     */
    private static IExpr wrapRealNumbers(IExpr expr, IAST formAST, boolean[] found,
        EvalEngine engine) {
      return wrapRealNumbers(expr, formAST, found, false, engine);
    }

    /**
     * @param summand <code>true</code> if <code>expr</code> is a term of a sum
     */
    private static IExpr wrapRealNumbers(IExpr expr, IAST formAST, boolean[] found,
        boolean summand, EvalEngine engine) {
      if (expr.isFraction()) {
        // the numerator and the denominator of a fraction are integers shown on their own
        IFraction fraction = (IFraction) expr;
        IExpr quotient = F.Times(wrapRealNumbers(fraction.numerator().abs(), formAST, found,
            engine), F.Power(wrapRealNumbers(fraction.denominator(), formAST, found, engine),
                F.CN1));
        return fraction.isNegative() ? F.Times(F.CN1, quotient) : quotient;
      }
      if (expr.isReal()) {
        if (NumberFormPrinter.formatArgument(formAST.setAtCopy(1, expr), engine) != null) {
          found[0] = true;
          return formAST.setAtCopy(1, expr);
        }
        return expr;
      }
      if (!expr.isAST()) {
        return expr;
      }
      IAST ast = (IAST) expr;
      if (ast.isPower()) {
        // the exponent keeps its form
        return F.Power(wrapRealNumbers(ast.base(), formAST, found, engine), ast.exponent());
      }
      if (summand && ast.isTimes() && ast.arg1().isReal() && ((IReal) ast.arg1()).isNegative()) {
        IASTAppendable times = F.TimesAlloc(ast.size() + 1);
        times.append(F.CN1);
        // an exact -1 is the sign alone, -1.0 is a coefficient which is shown
        if (!ast.arg1().isMinusOne() || ast.arg1().isInexactNumber()) {
          times.append(wrapRealNumbers(((IReal) ast.arg1()).negate(), formAST, found, engine));
        }
        for (int i = 2; i < ast.size(); i++) {
          times.append(wrapRealNumbers(ast.get(i), formAST, found, engine));
        }
        return times;
      }
      final boolean sum = ast.isPlus();
      IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (int i = 1; i < ast.size(); i++) {
        result.append(wrapRealNumbers(ast.get(i), formAST, found, sum, engine));
      }
      return result;
    }

    /**
     * A string as a string box: in quotation marks, with the characters which would end or break it
     * escaped - <code>ToBoxes["a\"b"]</code> is the box <code>"a\"b"</code>, marks included. The
     * marks are part of the box, which is how a notebook tells <code>{"123"}</code> from
     * <code>{123}</code>.
     */
    private static String quotedString(String text) {
      StringBuilder buf = new StringBuilder(text.length() + 2);
      buf.append('"');
      for (int i = 0; i < text.length(); i++) {
        char ch = text.charAt(i);
        switch (ch) {
          case '"':
            buf.append("\\\"");
            break;
          case '\\':
            buf.append("\\\\");
            break;
          case '\n':
            buf.append("\\n");
            break;
          case '\t':
            buf.append("\\t");
            break;
          default:
            buf.append(ch);
        }
      }
      return buf.append('"').toString();
    }

    /**
     * The constants a notebook draws as a glyph rather than spells out - <code>\[Pi]</code> for
     * <code>Pi</code>, <code>\[Infinity]</code> for <code>Infinity</code> - or {@link F#NIL} for
     * any other expression. <code>E</code> and <code>I</code> stay letters: that is how the outputs
     * a WLJS notebook saves spell them.
     */
    private static @AllowNIL IExpr specialSymbolBox(IExpr expr) {
      if (expr == S.Pi) {
        return F.$str("\\[Pi]");
      }
      if (expr.isAST(S.DirectedInfinity, 2)) {
        if (expr.first().isOne()) {
          return F.$str("\\[Infinity]");
        }
        if (expr.first().isMinusOne()) {
          return F.RowBox(F.list(F.$str("-"), F.$str("\\[Infinity]")));
        }
      }
      if (expr.isAST(S.DirectedInfinity, 1)) {
        return F.$str("ComplexInfinity");
      }
      return F.NIL;
    }

    /** The spelling of the imaginary unit in a box, as a saved notebook output spells it. */
    private static final String IMAGINARY_I = "I";

    /** The imaginary unit in a box of the traditional form: <code>\[ImaginaryI]</code>. */
    private static final String TRADITIONAL_IMAGINARY_I = "\uF74E";

    /**
     * A number as it's written in a box: a negative one with its sign in front, a rational as a
     * fraction, an imaginary part followed by <code>I</code> and a machine real with all of its
     * digits and the <code>`</code> which marks its precision - <code>0.8459659909775918`</code>,
     * as the notebook's saved outputs show it. In the traditional form the imaginary unit is
     * <code>\[ImaginaryI]</code>.
     */
    private static IExpr numberBox(INumber number, int precedence, IExpr form) {
      if (number.isComplex() || number.isComplexNumeric()) {
        INumber re = number.re();
        INumber im = number.im();
        if (re.isZero()) {
          if (im.isNegative()) {
            // -I and -I/3 have the sign in front, -2 I is the product of -2 and I
            boolean product = !im.isMinusOne() && (im.isInteger() || !im.isRational());
            return parenthesize(product
                ? F.RowBox(F.list(numberBox(im, 0, form), F.$str(" "), imaginaryUnitBox(form)))
                : F.RowBox(F.list(F.$str("-"), imaginaryBox(im.negate(), form))),
                Precedence.TIMES, precedence);
          }
          return imaginaryBox(im, form);
        }
        IExpr sum = F.RowBox(F.list(numberBox(re, Precedence.PLUS, form),
            F.$str(im.isNegative() ? "-" : "+"),
            imaginaryBox(im.isNegative() ? im.negate() : im, form)));
        return parenthesize(sum, Precedence.PLUS, precedence);
      }
      if (number.isNegative()) {
        // -2 is the row RowBox({"-", "2"}), as the minus is written in front of any other factor
        IExpr positive = numberBox(number.negate(), Precedence.TIMES, form);
        return parenthesize(F.RowBox(F.list(F.$str("-"), positive)), Precedence.TIMES, precedence);
      }
      if (number.isRational() && !number.isInteger()) {
        IRational rational = (IRational) number;
        return F.FractionBox(F.$str(rational.numerator().toString()),
            F.$str(rational.denominator().toString()));
      }
      if (number instanceof org.matheclipse.core.expression.Num) {
        return F.$str(machineReal(number.reDoubleValue()));
      }
      if (number instanceof org.matheclipse.core.expression.ApfloatNum) {
        return F.$str(arbitraryPrecisionReal((org.matheclipse.core.expression.ApfloatNum) number));
      }
      return F.$str(number.toString());
    }

    /**
     * The digits of an arbitrary-precision real followed by the precision mark with its number of
     * digits: <code>0.5`6.</code>, <code>3.25`20.</code>, <code>1.5`30.*^-12</code>. A zero of a
     * given accuracy is written with its accuracy, <code>0``10.</code>; a value without a limit of
     * its precision, like a zero left by a cancellation, with the mark alone.
     */
    static String arbitraryPrecisionReal(org.matheclipse.core.expression.ApfloatNum number) {
      final org.apfloat.Apfloat value = number.apfloatValue();
      if (value.signum() == 0) {
        final double accuracy = number.significanceAccuracy();
        if (number.isSignificanceTracked() && Double.isFinite(accuracy)) {
          return "0``" + precisionDigits(accuracy);
        }
        return "0.`";
      }
      final double precision = number.precision10();
      final String mark =
          Double.isFinite(precision) ? "`" + precisionDigits(precision) : "`";
      java.math.BigDecimal decimal =
          new java.math.BigDecimal(value.toString(false)).stripTrailingZeros();
      return decimalDigits(decimal, mark);
    }

    /**
     * A number of digits as it's written after the precision mark: <code>6.</code>,
     * <code>5.19597</code>.
     */
    private static String precisionDigits(double digits) {
      final double rounded = Math.rint(digits);
      if (Math.abs(digits - rounded) < 1.0e-9) {
        return Long.toString((long) rounded) + ".";
      }
      return new java.math.BigDecimal(digits)
          .round(new java.math.MathContext(6, java.math.RoundingMode.HALF_EVEN))
          .stripTrailingZeros().toPlainString();
    }

    /**
     * <code>I</code>, <code>2 I</code> or the fraction <code>(2 I)/3</code> for a positive imaginary
     * part.
     */
    private static IExpr imaginaryBox(INumber im, IExpr form) {
      if (im.isOne()) {
        return imaginaryUnitBox(form);
      }
      if (im.isRational() && !im.isInteger()) {
        IRational rational = (IRational) im;
        return F.FractionBox(imaginaryBox(rational.numerator(), form),
            F.$str(rational.denominator().toString()));
      }
      return F.RowBox(F.list(numberBox(im, Precedence.TIMES, form), F.$str(" "),
          imaginaryUnitBox(form)));
    }

    private static IExpr imaginaryUnitBox(IExpr form) {
      return F.$str(form == S.TraditionalForm ? TRADITIONAL_IMAGINARY_I : IMAGINARY_I);
    }

    /**
     * The InputForm digits of a machine real - the shortest ones which read back as the same double
     * - followed by the precision mark: <code>1.`</code>, <code>0.25`</code>,
     * <code>1.5`*^-7</code>.
     */
    static String machineReal(double value) {
      if (Double.isNaN(value) || Double.isInfinite(value)) {
        return Double.toString(value);
      }
      java.math.BigDecimal decimal =
          new java.math.BigDecimal(Double.toString(value)).stripTrailingZeros();
      if (decimal.signum() == 0) {
        return "0.`";
      }
      return decimalDigits(decimal, "`");
    }

    /**
     * The digits of a nonzero decimal number followed by its precision <code>mark</code>, with a
     * <code>*^</code> exponent for a number of 10^6 or more or of less than 10^-5.
     */
    private static String decimalDigits(java.math.BigDecimal decimal, String mark) {
      String digits = decimal.unscaledValue().abs().toString();
      // the position of the decimal point relative to the first digit
      int exponent = digits.length() - decimal.scale() - 1;
      StringBuilder buf = new StringBuilder();
      if (decimal.signum() < 0) {
        buf.append('-');
      }
      if (exponent >= 6 || exponent <= -6) {
        buf.append(digits.charAt(0)).append('.').append(digits, 1, digits.length()).append(mark)
            .append("*^").append(exponent);
        return buf.toString();
      }
      if (exponent < 0) {
        buf.append("0.");
        for (int i = -1; i > exponent; i--) {
          buf.append('0');
        }
        buf.append(digits);
      } else if (digits.length() <= exponent + 1) {
        buf.append(digits);
        for (int i = digits.length(); i <= exponent; i++) {
          buf.append('0');
        }
        buf.append('.');
      } else {
        buf.append(digits, 0, exponent + 1).append('.').append(digits, exponent + 1,
            digits.length());
      }
      return buf.append(mark).toString();
    }

    /**
     * The boxes of the expressions a notebook shows as something other than their text: a colour as
     * a swatch, a table as a grid and a power series as its terms followed by <code>O[x]^n</code>.
     * The notebook turns a
     * <code>TemplateBox[&lt;|"color" -> c|&gt;, "RGBColorSwatchTemplate"]</code> or a
     * <code>GridBox</code> into its widget. {@link F#NIL} for any other expression.
     */
    private static @AllowNIL IExpr shapedBox(IExpr expr, int precedence, IExpr form, EvalEngine engine) {
      if (expr instanceof ASTSeriesData) {
        return seriesBox((ASTSeriesData) expr, form, engine);
      }
      if (!expr.isAST() || expr.size() < 2) {
        return F.NIL;
      }
      IAST ast = (IAST) expr;
      if (ast.argSize() == 1 && ast.arg1().isList()
          && (ast.head() == S.RGBColor || ast.head() == S.GrayLevel || ast.head() == S.Hue)) {
        // the channels packed into one list are the same colour as the channels spread out
        ast = ((IAST) ast.arg1()).apply(ast.head());
      }
      String template = null;
      if (ast.isAST(S.RGBColor, 4, 5)) {
        template = "RGBColorSwatchTemplate";
      } else if (ast.isAST(S.GrayLevel, 2, 3)) {
        template = "GrayLevelColorSwatchTemplate";
      } else if (ast.isAST(S.Hue, 2, 5)) {
        template = "HueColorSwatchTemplate";
      }
      if (template != null) {
        if (ast.forAll(x -> x.isReal())) {
          return F.binaryAST2(S.TemplateBox, F.assoc(F.list(F.Rule(F.$str("color"), ast))),
              F.$str(template));
        }
        return F.NIL;
      }
      if (ast.isAST(S.Piecewise, 2, 3)) {
        IExpr piecewise = piecewiseBox(ast, form, engine);
        if (piecewise.isPresent()) {
          // an operand of a sum or a relation is put in parentheses
          return form == S.TraditionalForm && precedence > 0
              ? F.RowBox(F.list(F.$str("("), piecewise, F.$str(")")))
              : piecewise;
        }
      }
      if (ast.isAST(S.MatrixForm, 2) && ast.arg1().isList()
          && isMatrixOfEntries((IAST) ast.arg1())) {
        // the tag wraps the matrix which is read back in MatrixForm
        ISymbol variable = F.symbol("e$", "BoxForm`", null, engine);
        return F.binaryAST2(S.TagBox, matrixBox((IAST) ast.arg1(), form, engine),
            F.Function(variable, F.unaryAST1(S.MatrixForm, variable)));
      }
      if (ast.isAST(S.Style) && ast.argSize() >= 2) {
        // Style(expr, styles...): the boxes of expr with the styles
        IASTAppendable styleBox = F.ast(S.StyleBox, ast.size() + 1);
        styleBox.append(standardFormRecursive(ast.arg1(), 0, form, engine));
        for (int i = 2; i < ast.size(); i++) {
          styleBox.append(ast.get(i));
        }
        styleBox.append(F.Rule(S.StripOnInput, S.False));
        return styleBox;
      }
      if (ast.isAST(S.Subscript) && ast.argSize() >= 2) {
        // Subscript(x, i, j, ...): the indices as a row with commas below the base
        return F.binaryAST2(S.SubscriptBox,
            standardFormRecursive(ast.arg1(), Precedence.POWER, form, engine),
            scriptRow(ast, form, engine));
      }
      if (ast.isAST1() && ast.head().isBuiltInSymbol()) {
        // OverBar(x), SubPlus(x), ...: the mark is set above, below or beside the base
        IAST markBox = markBox((IBuiltInSymbol) ast.head(), ast.arg1(), form, engine);
        if (markBox != null) {
          return markBox;
        }
      }
      if (ast.isAST(S.AngleBracket)) {
        // the arguments as a comma separated row between angle brackets
        IASTAppendable arguments = F.ListAlloc(2 * ast.argSize());
        for (int i = 1; i < ast.size(); i++) {
          if (i > 1) {
            arguments.append(F.$str(","));
          }
          arguments.append(standardFormRecursive(ast.get(i), 0, form, engine));
        }
        IExpr inner =
            arguments.argSize() == 1 ? arguments.arg1() : F.unaryAST1(S.RowBox, arguments);
        return F.unaryAST1(S.RowBox, F.list(F.$str("\u2329"), inner, F.$str("\u232A")));
      }
      if (ast.isAST(S.SuperStar, 2) || ast.isAST(S.SuperDagger, 2)) {
        // x^* and x^†: the mark is the superscript
        return F.binaryAST2(S.SuperscriptBox,
            standardFormRecursive(ast.arg1(), Precedence.POWER, form, engine),
            F.$str(ast.isAST(S.SuperStar) ? "*" : "†"));
      }
      if (ast.isAST(S.Superscript, 3)) {
        return F.binaryAST2(S.SuperscriptBox,
            standardFormRecursive(ast.arg1(), Precedence.POWER, form, engine),
            standardFormRecursive(ast.arg2(), 0, form, engine));
      }
      if ((ast.isAST(S.Overscript) || ast.isAST(S.Underscript)) && ast.argSize() >= 2) {
        // the script is set above or below the base, so the base needs no parentheses; more than
        // one script is a row with commas
        return F.binaryAST2(ast.isAST(S.Overscript) ? S.OverscriptBox : S.UnderscriptBox,
            standardFormRecursive(ast.arg1(), 0, form, engine), scriptRow(ast, form, engine));
      }
      if (ast.isAST(S.Underoverscript, 4)) {
        // the first script below, the second above the base
        return F.ternaryAST3(S.UnderoverscriptBox,
            standardFormRecursive(ast.arg1(), 0, form, engine),
            standardFormRecursive(ast.arg2(), 0, form, engine),
            standardFormRecursive(ast.arg3(), 0, form, engine));
      }
      if (ast.isAST(S.Subsuperscript, 4)) {
        IExpr base = standardFormRecursive(ast.arg1(), Precedence.POWER, form, engine);
        IExpr subscript = standardFormRecursive(ast.arg2(), 0, form, engine);
        IExpr superscript = standardFormRecursive(ast.arg3(), 0, form, engine);
        // the template which is written as a SubsuperscriptBox
        return F.ternaryAST3(S.TemplateBox, F.list(base, subscript, superscript),
            F.$str("Subsuperscript"), F.Rule(S.SyntaxForm, S.SubsuperscriptBox));
      }
      if (ast.isAST(S.Spacer, 2)) {
        // Spacer(w) and Spacer({w, h}): the templates of an empty space
        IExpr size = ast.arg1();
        if (size.isList2() && size.first().isReal() && size.second().isReal()) {
          return F.binaryAST2(S.TemplateBox, F.list(size.first(), size.second()),
              F.$str("Spacer2"));
        }
        if (size.isReal()) {
          return F.binaryAST2(S.TemplateBox, F.list(size), F.$str("Spacer1"));
        }
      }
      if (ast.isAST(S.Column) && ast.argSize() >= 1 && ast.arg1().isList()) {
        return columnBox(ast, form, engine);
      }
      if (ast.isAST(S.Row, 2) && ast.arg1().isList()) {
        // Row({e1, e2, ...}): the boxes of the elements side by side
        IAST elements = (IAST) ast.arg1();
        IASTAppendable boxes = F.ListAlloc(elements.argSize());
        for (int i = 1; i < elements.size(); i++) {
          boxes.append(standardFormRecursive(elements.get(i), 0, form, engine));
        }
        return F.binaryAST2(S.TemplateBox, boxes, F.$str("RowDefault"));
      }
      if (ast.isAST(S.Row, 3) && ast.arg1().isList()) {
        // Row({e1, e2, ...}, s): a string separator as it is drawn and as it was written, any other
        // separator as its box, then the boxes of the elements
        IAST elements = (IAST) ast.arg1();
        IExpr separator = ast.arg2();
        IASTAppendable boxes = F.ListAlloc(elements.argSize() + 2);
        if (separator.isString()) {
          boxes.append(F.$str(separator.toString()));
          boxes.append(F.$str(quotedString(separator.toString())));
        } else {
          boxes.append(standardFormRecursive(separator, 0, form, engine));
        }
        for (int i = 1; i < elements.size(); i++) {
          boxes.append(standardFormRecursive(elements.get(i), 0, form, engine));
        }
        return F.binaryAST2(S.TemplateBox, boxes,
            F.$str(separator.isString() ? "RowWithSeparators" : "RowWithSeparator"));
      }
      if (ast.isAST(S.TransformationFunction, 2) && ast.arg1().isMatrix() != null) {
        // the matrix in parentheses, with a line before the last column and the last row which
        // separates the translation from the linear part
        IAST dividers = F.List(F.Rule(F.$str("Columns"), F.list(F.list(S.False))),
            F.Rule(F.$str("ColumnsIndexed"), F.list(F.Rule(F.CN2, S.True))),
            F.Rule(F.$str("Rows"), F.list(F.list(S.False))),
            F.Rule(F.$str("RowsIndexed"), F.list(F.Rule(F.CN2, S.True))));
        IAST grid = F.quaternary(S.GridBox, gridRows((IAST) ast.arg1(), true, form, engine),
            F.Rule(S.AutoDelete, S.False), F.Rule(GRID_BOX_DIVIDERS, dividers),
            F.Rule(GRID_BOX_ITEM_SIZE, columnsAndRows(S.Automatic)));
        // the grid is tagged with the identity, as a matrix in MatrixForm
        IAST tagged = F.binaryAST2(S.TagBox, grid, F.Function(F.Slot1));
        return F.RowBox(F.List(standardFormRecursive(ast.head(), precedence, form, engine),
            F.$str("["), F.RowBox(F.list(F.$str("("), tagged, F.$str(")"))), F.$str("]")));
      }
      // a Grid with options: the options go into the grid box
      final boolean gridWithOptions =
          ast.isAST(S.Grid) && ast.argSize() >= 2 && ast.forAll(x -> x.isRuleAST(), 2);
      if (ast.isAST(S.TableForm, 2) || ast.isAST(S.Grid, 2) || gridWithOptions) {
        IExpr table = ast.arg1();
        if (table.isList() && (table.argSize() > 0 || ast.isAST(S.Grid))) {
          IAST rows = (IAST) table;
          boolean matrix = rows.forAll(x -> x.isList());
          if (!matrix && ast.isAST(S.Grid)) {
            return F.NIL;
          }
          IAST gridRows = gridRows(rows, matrix, form, engine);
          if (ast.isAST(S.Grid)) {
            // the tag keeps the Grid for the way back from the boxes
            IASTAppendable gridBox = F.ast(S.GridBox, ast.argSize() + 3);
            gridBox.append(gridRows);
            gridBox.append(F.Rule(S.AutoDelete, S.False));
            IExpr itemStyle = F.NIL;
            for (int i = 2; i < ast.size(); i++) {
              final IExpr styles = itemStyle(ast.get(i), false);
              if (styles.isPresent()) {
                itemStyle = styles;
              } else {
                appendGridOption(gridBox, ast.get(i));
              }
            }
            gridBox.append(F.Rule(GRID_BOX_ITEM_SIZE, columnsAndRows(S.Automatic)));
            if (itemStyle.isPresent()) {
              gridBox.append(itemStyle);
            }
            return F.binaryAST2(S.TagBox, gridBox, F.$str("Grid"));
          }
          return F.unaryAST1(S.GridBox, gridRows);
        }
      }
      return F.NIL;
    }

    /** Whether the list is a rectangular matrix, with entries which are no lists themselves. */
    private static boolean isMatrixOfEntries(IAST list) {
      if (list.argSize() == 0 || !list.arg1().isList() || list.arg1().argSize() == 0) {
        return false;
      }
      final int columns = list.arg1().argSize();
      return list.forAll(row -> row.isList() && row.argSize() == columns
          && ((IAST) row).forAll(x -> !x.isList()));
    }

    /** A column has one cell per element, including elements which are themselves lists. */
    private static @AllowNIL IExpr columnBox(IAST ast, IExpr form, EvalEngine engine) {
      IExpr alignment = S.Left;
      IExpr spacing = S.Automatic;
      int optionStart = 2;
      if (optionStart < ast.size() && !ast.get(optionStart).isRuleAST()) {
        alignment = ast.get(optionStart++);
      }
      if (optionStart < ast.size() && !ast.get(optionStart).isRuleAST()) {
        spacing = ast.get(optionStart++);
      }
      boolean baseStyle = false;
      for (int i = optionStart; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return F.NIL;
        }
        if (isOptionName(option.first(), S.Alignment)) {
          alignment = option.second();
        } else if (isOptionName(option.first(), S.Spacings)) {
          spacing = option.second();
        } else if (isOptionName(option.first(), S.DefaultBaseStyle)) {
          baseStyle = true;
        }
      }
      IASTAppendable grid = F.ast(S.GridBox, ast.argSize() + 5);
      grid.append(gridRows((IAST) ast.arg1(), false, form, engine));
      grid.append(F.Rule(GRID_BOX_ALIGNMENT,
          F.list(F.Rule(F.$str("Columns"), F.list(F.list(alignment))))));
      if (!baseStyle) {
        // the style of a column, unless the column names its own
        grid.append(F.Rule(S.DefaultBaseStyle, F.$str("Column")));
      }
      IExpr itemStyle = F.NIL;
      for (int i = optionStart; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        final IExpr styles = itemStyle(option, true);
        if (styles.isPresent()) {
          itemStyle = styles;
        } else if (!isOptionName(option.first(), S.Alignment)
            && !isOptionName(option.first(), S.Spacings)) {
          appendGridOption(grid, option);
        }
      }
      grid.append(F.Rule(GRID_BOX_ITEM_SIZE, columnsAndRows(S.Automatic)));
      if (itemStyle.isPresent()) {
        grid.append(itemStyle);
      }
      if (spacing != S.Automatic) {
        grid.append(F.Rule(GRID_BOX_SPACINGS,
            F.list(F.Rule(F.$str("Columns"), F.list(F.list(S.Automatic))),
                F.Rule(F.$str("Rows"), F.list(F.list(spacing))))));
      }
      return F.binaryAST2(S.TagBox, grid, F.$str("Column"));
    }

    /**
     * The rows of the boxes of the entries of a table, the first argument of a
     * <code>GridBox</code>.
     *
     * @param matrix <code>true</code> if the rows are lists of entries, <code>false</code> for a
     *        flat list, which is a table of one column
     */
    private static IAST gridRows(IAST rows, boolean matrix, IExpr form, EvalEngine engine) {
      IASTAppendable gridRows = F.ListAlloc(rows.size());
      for (int i = 1; i < rows.size(); i++) {
        IExpr row = rows.get(i);
        IASTAppendable gridRow = F.ListAlloc(row.size());
        if (matrix) {
          for (int j = 1; j < row.size(); j++) {
            gridRow.append(standardFormRecursive(((IAST) row).get(j), 0, form, engine));
          }
        } else {
          gridRow.append(standardFormRecursive(row, 0, form, engine));
        }
        gridRows.append(gridRow);
      }
      return gridRows;
    }

    /**
     * A power series as the notebook shows it: its terms, then <code>O[x]^n</code>, the whole held
     * in an <code>InterpretationBox</code> so the output still reads back as the series.
     */
    private static IExpr seriesBox(ASTSeriesData series, IExpr form, EvalEngine engine) {
      IExpr normal = engine.evaluate(F.Normal(series));
      IExpr variable = series.expansionVariable();
      IExpr point = series.expansionPoint();
      IExpr order = F.Divide(F.ZZ(series.truncateOrder()), F.ZZ(series.puiseuxDenominator()));
      IExpr bigO =
          F.Power(F.unaryAST1(S.O, point.isZero() ? variable : F.Subtract(variable, point)),
              engine.evaluate(order));
      IASTAppendable row = F.ListAlloc(3);
      if (!normal.isZero()) {
        row.append(standardFormRecursive(normal, Precedence.PLUS, form, engine));
        row.append(F.$str("+"));
      }
      row.append(standardFormRecursive(bigO, Precedence.PLUS, form, engine));
      return F.binaryAST2(S.InterpretationBox, F.RowBox(row), series.toSeriesData());
    }

    /**
     * Fills {@link #OPERATOR_MAP} from the parser's operator table when it is first used; the class
     * initialization of the JVM does it once, for all threads.
     */
    private static final class ImportedOperators {
      static {
        importOperators();
      }

      static void ensure() {
        // initializes the class
      }
    }

    /**
     * The infix operator a head is written with, or <code>null</code> if it is written
     * <code>Head[…]</code>.
     *
     * <p>
     * The precedences and spellings are the parser's own, read out of its operator table rather
     * than repeated here, so that every operator the language can read - the comparisons, the
     * logic, the assignments, <code>Alternatives</code>, <code>StringJoin</code> and the rest - is
     * also one it writes. Mathics3 builds its <code>MakeBoxes</code> the same way, from the table
     * that gives each operator its precedence and grouping.
     *
     * <p>
     * Only the few whose printed form is not their input form are named here: a product is written
     * with a space rather than a star, and a rule with an arrow rather than with a minus and a
     * greater-than.
     */
    private static StandardFormOperator operatorFor(ISymbol head) {
      ImportedOperators.ensure();
      return OPERATOR_MAP.get(head);
    }

    private static void importOperators() {
      for (Map.Entry<String, Operator> entry : ASTNodeFactory.MMA_STYLE_FACTORY
          .getIdentifier2OperatorMap().entrySet()) {
        Operator operator = entry.getValue();
        if (operator instanceof PrefixOperator) {
          // an operator which is prefix and infix with the same spelling, like PlusMinus, is
          // written as a prefix with one argument and as an infix with more, as in the output form
          Operator infix = sameSpellingInfix(entry.getKey(), operator);
          ISymbol head = infix == null ? null : systemSymbol(operator.getFunctionName());
          if (head != null && !OPERATOR_MAP.containsKey(head)) {
            OPERATOR_MAP.put(head,
                new StandardFormOperator(infix.getPrecedence(), infix.getOperatorString(),
                    ((InfixOperator) infix).getGrouping()));
            PREFIX_OPERATOR_MAP.put(head,
                new StandardFormOperator(operator.getPrecedence(), operator.getOperatorString()));
          }
          continue;
        }
        if (!(operator instanceof InfixOperator)) {
          continue;
        }
        ISymbol head = systemSymbol(operator.getFunctionName());
        // Plus, Times and Power are written as sums, fractions and superscripts rather than as
        // plain infix, and are answered before this map is asked
        if (head == null || head == S.Plus || head == S.Times || head == S.Power
            || OPERATOR_MAP.containsKey(head)) {
          continue;
        }
        OPERATOR_MAP.put(head,
            new StandardFormOperator(operator.getPrecedence(), operator.getOperatorString(),
                ((InfixOperator) operator).getGrouping()));
      }
    }

    /**
     * The built-in symbol of an operator's function name. The System` context is keyed by the name
     * as the parser spells it, which is lower case in relaxed mode; the symbol the two names find
     * is one and the same object.
     */
    private static ISymbol systemSymbol(String name) {
      ISymbol head = Context.SYSTEM.get(name);
      if (head == null) {
        head = Context.SYSTEM.get(name.toLowerCase(java.util.Locale.ENGLISH));
      }
      return head;
    }

    /** The infix reading of a head which is spelled like its prefix reading, or null. */
    private static Operator sameSpellingInfix(String headName, Operator prefix) {
      java.util.List<Operator> readings =
          ASTNodeFactory.MMA_STYLE_FACTORY.getOperatorsByHead(headName);
      if (readings != null) {
        for (Operator reading : readings) {
          if (reading instanceof InfixOperator
              && reading.getOperatorString().equals(prefix.getOperatorString())) {
            return reading;
          }
        }
      }
      return null;
    }

    /**
     * <code>Plus</code>, <code>Times</code> and <code>Power</code> are the three heads a printed
     * expression is mostly made of, and writing them the way every other head is written -
     * <code>Plus[Times[…], Power[…]]</code> - is what a notebook cell showed instead of
     * <code>x&#178; + &#8730;2/3</code>. A power becomes a superscript, a square root a radical,
     * and a factor of negative power moves under the line into a fraction.
     */
    private static IExpr powerBox(IAST power, int precedence, IExpr form, EvalEngine engine) {
      IExpr base = power.base();
      IExpr exponent = power.exponent();
      if (exponent.equals(F.C1D2)) {
        return F.unaryAST1(S.SqrtBox, standardFormRecursive(base, 0, form, engine));
      }
      if (exponent.isNumber() && exponent.isNegative()) {
        return F.FractionBox(F.$str("1"), reciprocalBox(power, form, engine));
      }
      IExpr traditional = traditionalPowerBox(base, exponent, form, engine);
      if (traditional.isPresent()) {
        return traditional;
      }
      if (base.isAST(S.Subscript, 3)) {
        // p_x^n: the exponent stands over the index
        return F.ternaryAST3(S.SubsuperscriptBox,
            standardFormRecursive(base.first(), Precedence.POWER, form, engine),
            standardFormRecursive(base.second(), 0, form, engine),
            exponentBox(exponent, form, engine));
      }
      return F.binaryAST2(S.SuperscriptBox, //
          powerBaseBox(base, form, engine), exponentBox(exponent, form, engine));
    }

    /**
     * The box of an exponent. A rational number is written on one line, <code>x^(3/2)</code> with
     * the exponent <code>3/2</code>, not as a second fraction stacked in the superscript; a symbolic
     * quotient keeps its fraction box.
     */
    private static IExpr exponentBox(IExpr exponent, IExpr form, EvalEngine engine) {
      if (exponent instanceof IFraction fraction) {
        IInteger numerator = fraction.numerator();
        IExpr quotient = F.RowBox(F.list(F.$str(numerator.abs().toString()), F.$str("/"),
            F.$str(fraction.denominator().toString())));
        return numerator.isNegative() ? F.RowBox(F.list(F.$str("-"), quotient)) : quotient;
      }
      return standardFormRecursive(exponent, 0, form, engine);
    }

    /**
     * The base of a superscript. A base which is itself a superscript is put in parentheses, since
     * <code>(a^b)^c</code> would otherwise read as <code>a^(b^c)</code>, and so are a fraction and an
     * operand with a postfix operator such as <code>n!</code> or <code>k++</code>, which would
     * otherwise carry the exponent.
     */
    private static IExpr powerBaseBox(IExpr base, IExpr form, EvalEngine engine) {
      return powerBaseBox(base, Precedence.POWER, form, engine);
    }

    private static IExpr powerBaseBox(IExpr base, int precedence, IExpr form, EvalEngine engine) {
      IExpr box = standardFormRecursive(base, precedence, form, engine);
      if (box.isAST(S.SuperscriptBox) || box.isAST(S.FractionBox) || isSuperscriptTemplate(box)
          || base.isAST(S.Factorial, 2) || base.isAST(S.Factorial2, 2)
          || base.isAST(S.Increment, 2) || base.isAST(S.Decrement, 2)) {
        return F.RowBox(F.list(F.$str("("), box, F.$str(")")));
      }
      return box;
    }

    /**
     * <code>Derivative(n)(f)</code> as <code>f</code> with <code>n</code> prime marks up to the
     * order <code>3</code>, any other order and the orders of a function of several arguments in
     * parentheses: <code>f^(1,2)</code>.
     */
    private static IExpr derivativeBox(IAST orders, IExpr f, IExpr form, EvalEngine engine) {
      int n = orders.argSize() == 1 && orders.arg1().isInteger() ? orders.arg1().toIntDefault() : -1;
      IExpr mark;
      if (n >= 1 && n <= 3) {
        mark = F.$str("′".repeat(n));
      } else {
        IASTAppendable row = F.ListAlloc(3);
        row.append("(");
        appendArgumentRow(row, orders, form, engine);
        row.append(")");
        mark = F.binaryAST2(S.TagBox, F.RowBox(row), S.Derivative);
      }
      return F.ternaryAST3(S.SuperscriptBox,
          powerBaseBox(f, Precedence.DERIVATIVE + 1, form, engine), mark,
          F.Rule(S.MultilineFunction, S.None));
    }

    /** A template like the one of <code>Transpose(m)</code> which is set as a superscript. */
    private static boolean isSuperscriptTemplate(IExpr box) {
      return box.isAST(S.TemplateBox, 4) && box.last().isRuleAST()
          && box.last().first() == S.SyntaxForm && box.last().second() == S.SuperscriptBox;
    }

    /** What <code>a^-n</code> reads as once it stands under the line of a fraction. */
    private static IExpr reciprocalBox(IAST power, IExpr form, EvalEngine engine) {
      IExpr base = power.base();
      IExpr positive = ((INumber) power.exponent()).negate();
      if (positive.isOne()) {
        return standardFormRecursive(base, Precedence.POWER, form, engine);
      }
      if (positive.equals(F.C1D2)) {
        return F.unaryAST1(S.SqrtBox, standardFormRecursive(base, 0, form, engine));
      }
      IExpr traditional = traditionalPowerBox(base, positive, form, engine);
      if (traditional.isPresent()) {
        return traditional;
      }
      return F.binaryAST2(S.SuperscriptBox, //
          powerBaseBox(base, form, engine), exponentBox(positive, form, engine));
    }

    private static @AllowNIL IExpr timesBox(IAST times, int precedence, IExpr form, EvalEngine engine) {
      if (form == S.TraditionalForm && HELD_DEPTH.get()[0] == 0) {
        times = TraditionalSumOrder.orderFactors(times);
      }
      times = splitImaginaryCoefficient(times);
      if (times.exists(x -> x.isTimes())) {
        IExpr merged = mergedFractionBox(times, form, engine);
        if (merged.isPresent()) {
          return parenthesize(merged, Precedence.TIMES, precedence);
        }
      }
      if ((form == S.TraditionalForm && hasFractionInFrontOfSum(times))
          || hasHeavyRationalCoefficient(times, times.arg1().isNegative())) {
        return parenthesize(coefficientInFrontBox(times, form, engine), Precedence.TIMES,
            precedence);
      }
      IExpr positive = withoutMinus(times);
      if (positive.isPresent() && isProductWithoutFraction(times)) {
        // -x y is the product of -x and y: the minus goes with the first factor, and -2 x is
        // the product of -2 and x
        IExpr coefficient = times.arg1();
        IASTAppendable factors = F.ListAlloc(times.size());
        int start = 2;
        if (coefficient.isMinusOne()) {
          factors.append(F.RowBox(F.list(F.$str("-"),
              standardFormRecursive(times.arg2(), minusOperandPrecedence(times.arg2()), form,
                  engine))));
          start = 3;
        } else {
          factors.append(numberBox((INumber) coefficient, Precedence.TIMES, form));
        }
        for (int i = start; i < times.size(); i++) {
          factors.append(standardFormRecursive(times.get(i),
              factorPrecedence(times.get(i), Precedence.TIMES, true), form, engine));
        }
        return parenthesize(riffle(factors, " "), Precedence.TIMES, precedence);
      }
      if (positive.isPresent()) {
        // -x and -(b/2) carry their sign in front, as a sum writes it between its terms
        IExpr negated = F.RowBox(
            F.list(F.$str("-"), standardFormRecursive(positive,
                times.argSize() == 2 ? minusOperandPrecedence(positive) : Precedence.TIMES, form,
                engine)));
        return parenthesize(negated, Precedence.TIMES, precedence);
      }
      IASTAppendable numerator = F.ListAlloc(times.size());
      IASTAppendable denominator = F.ListAlloc(times.size());
      IExpr coefficientDenominator = F.NIL;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isNegativeNumberPower()) {
          denominator.append(factor);
        } else if (i == 1 && factor.isRational() && !factor.isInteger()) {
          // a rational coefficient is split over the line: b/2 rather than (1/2) b
          IRational rational = (IRational) factor;
          if (!rational.numerator().isOne()) {
            numerator.append(rational.numerator());
          }
          coefficientDenominator = F.$str(rational.denominator().toString());
        } else {
          numerator.append(factor);
        }
      }
      if (coefficientDenominator.isPresent() && denominator.isEmpty()) {
        IExpr above = numerator.isEmpty() //
            ? F.$str("1")
            : riffle(
                boxes(numerator, numerator.argSize() == 1 ? 0 : Precedence.TIMES, form, engine),
                " ");
        return F.FractionBox(above, coefficientDenominator);
      }
      if (denominator.isEmpty()) {
        return parenthesize(riffle(boxes(numerator, Precedence.TIMES, form, engine), " "),
            Precedence.TIMES, precedence);
      }
      // a lone factor above or below the line needs no brackets of its own: the bar groups it
      IExpr above = numerator.isEmpty() //
          ? F.$str("1")
          : riffle(boxes(numerator, numerator.argSize() == 1 ? 0 : Precedence.TIMES, form, engine),
              " ");
      IASTAppendable belowBoxes = F.ListAlloc(denominator.size() + 1);
      if (coefficientDenominator.isPresent()) {
        belowBoxes.append(coefficientDenominator);
      }
      for (int i = 1; i < denominator.size(); i++) {
        belowBoxes.append(reciprocalBox((IAST) denominator.get(i), form, engine));
      }
      return F.FractionBox(above, riffle(belowBoxes, " "));
    }

    /**
     * A product with an imaginary number as its first factor has the imaginary part and
     * <code>I</code> as factors: <code>-2 I x</code>, <code>(I x)/3</code>.
     */
    private static IAST splitImaginaryCoefficient(IAST times) {
      final IExpr first = times.arg1();
      if (!(first.isComplex() || first.isComplexNumeric()) || first.isImaginaryUnit()) {
        return times;
      }
      final INumber number = (INumber) first;
      if (!number.re().isZero()) {
        return times;
      }
      final IASTAppendable factors = F.TimesAlloc(times.size() + 1);
      factors.append(number.im());
      factors.append(F.CI);
      factors.appendArgs(times.rest());
      return factors;
    }

    /**
     * Whether the rational coefficient of the product is written as a fraction in front of the
     * other factors because they box too heavily to go over the bar:
     * <code>-1/7 Sin(4 x)</code> and <code>-3/4 x Cosh(x)</code>, but <code>-Log(x)/2</code> and
     * <code>x/5</code>. The factors weigh more than 2, a minus sign counts as one more.
     *
     * @param negative whether the coefficient is written with a minus sign, which a sum writes
     *        between its terms for a term with a negative coefficient
     */
    private static boolean hasHeavyRationalCoefficient(IAST times, boolean negative) {
      if (!times.isTimes() || times.argSize() < 2 || !times.arg1().isFraction()) {
        return false;
      }
      int weight = 0;
      for (int i = 2; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isNegativeNumberPower() || factor.isPlus()
            || (factor.isPower() && factor.base().isPlus())) {
          // a sum factor follows the rule of hasFractionInFrontOfSum()
          return false;
        }
        weight += boxWeight(factor);
      }
      if (times.argSize() > 2) {
        // several factors form one more row
        weight++;
      }
      return weight + (negative ? 1 : 0) > 2;
    }

    /**
     * The number of nested boxes an expression is written with, roughly: an atom weighs 0, a call
     * of one argument 1 more than its argument, a call of several arguments 3 more than they.
     */
    private static int boxWeight(IExpr expr) {
      if (expr.isFraction()) {
        return 2;
      }
      if (expr.isComplex() || expr.isComplexNumeric()) {
        return 1;
      }
      if (!expr.isAST()) {
        return 0;
      }
      IAST ast = (IAST) expr;
      if (ast.isPower()) {
        int base = boxWeight(ast.base());
        IExpr exponent = ast.exponent();
        if (exponent.isRational()) {
          return (exponent.isNegative() ? 2 : 1) + base;
        }
        return 1 + base + boxWeight(exponent);
      }
      int sum = 0;
      for (int i = 1; i < ast.size(); i++) {
        sum += boxWeight(ast.get(i));
      }
      if (ast.isPlus() || ast.isTimes() || ast.isList() || ast.isAST(S.Abs)) {
        return 1 + sum;
      }
      if (ast.isFunctionID(ID.ArcSin, ID.ArcCos, ID.ArcTan, ID.ArcCot, ID.ArcSec, ID.ArcCsc,
          ID.ArcSinh, ID.ArcCosh, ID.ArcTanh, ID.ArcCoth, ID.ArcSech, ID.ArcCsch)) {
        // the inverse function has a script on its name
        return 2 + sum;
      }
      return (ast.argSize() >= 2 ? 3 : 1) + sum;
    }

    /**
     * The product with its rational coefficient as a fraction of its own in front of the other
     * factors, a negative coefficient with its minus sign.
     */
    private static IExpr coefficientInFrontBox(IAST times, IExpr form, EvalEngine engine) {
      IRational rational = (IRational) times.arg1();
      IExpr fraction = F.FractionBox(F.$str(rational.numerator().abs().toString()),
          F.$str(rational.denominator().toString()));
      IASTAppendable factors = F.ListAlloc(times.size());
      factors.append(rational.isNegative() ? F.RowBox(F.list(F.$str("-"), fraction)) : fraction);
      for (int i = 2; i < times.size(); i++) {
        factors.append(standardFormRecursive(times.get(i),
            factorPrecedence(times.get(i), Precedence.TIMES, true), form, engine));
      }
      return riffle(factors, " ");
    }

    /**
     * The boxes of a term of a sum after the minus sign the sum writes for it: a term with a
     * negative rational coefficient keeps that coefficient in front where the minus sign makes the
     * factors too heavy, <code>x/5 - 1/7 Sin(4 x)</code>.
     */
    private static IExpr positiveTermBox(IExpr term, IExpr positive, IExpr form,
        EvalEngine engine) {
      if (term.isTimes() && positive.isTimes() && hasHeavyRationalCoefficient((IAST) term, true)) {
        return parenthesize(coefficientInFrontBox((IAST) positive, form, engine), Precedence.TIMES,
            Precedence.PLUS);
      }
      // a - (b + c) and a - (-b): what is subtracted is no sum and has no sign of its own
      return standardFormRecursive(positive,
          withoutMinus(positive).isPresent() ? Precedence.TIMES + 1 : Precedence.PLUS + 1, form,
          engine);
    }

    /**
     * Whether the fraction in front of the product is written as a fraction of its own: the product
     * is a fraction times factors among which is a sum or a power of a sum, with nothing in the
     * denominator, and the fraction is negative or a sum factor shows a fraction itself.
     * <code>6/5 (x^2 - 7/4 x)</code> and <code>-4/5 (y^2 - y)</code> have the fraction in front,
     * while <code>3/7 (y + 2)</code> and <code>6/5 x^2</code> are one fraction - which avoids a
     * fraction within the numerator of a fraction.
     */
    private static boolean hasFractionInFrontOfSum(IAST times) {
      if (!times.arg1().isFraction()) {
        return false;
      }
      boolean sum = false;
      boolean fractionInSum = false;
      for (int i = 2; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isNegativeNumberPower()) {
          return false;
        }
        if (factor.isPlus() || (factor.isPower() && factor.base().isPlus())) {
          sum = true;
          if (!fractionInSum) {
            fractionInSum = factor.has(x -> x.isFraction() || x.isNegativeNumberPower(), false);
          }
        }
      }
      return sum && (fractionInSum || times.arg1().isNegative());
    }

    /**
     * A product of quotients as one fraction, as a held
     * <code>(a/b) (c/d)</code>: <code>(a c)/(b d)</code>. Each factor is a group above or below
     * the line, and a group of several factors is put in parentheses when it shares its side with
     * other groups. A minus sign of the factors goes in front of the fraction.
     *
     * @return {@link F#NIL} if no factor stands under the line
     */
    private static @AllowNIL IExpr mergedFractionBox(IAST times, IExpr form, EvalEngine engine) {
      IASTAppendable above = F.ListAlloc(times.size());
      IASTAppendable below = F.ListAlloc(times.size());
      boolean negative = false;
      for (IExpr factor : times) {
        // a quotient inside the factor, G/c^4 in 8 Pi G/c^4, belongs to the same group
        IAST factors = factor.isTimes() ? flattenTimes((IAST) factor) : F.list(factor);
        IASTAppendable groupAbove = F.ListAlloc(factors.size());
        IASTAppendable groupBelow = F.ListAlloc(factors.size());
        for (IExpr part : factors) {
          if (part.isMinusOne()) {
            negative = !negative;
          } else if ((part.isInteger() || part.isReal()) && part.isNegative()) {
            // -2 a/b is -((2 a)/b): the sign goes in front of the fraction
            negative = !negative;
            groupAbove.append(((INumber) part).negate());
          } else if (part.isPower() && part.exponent().isNumber()
              && part.exponent().isNegative()) {
            IExpr positive = ((INumber) part.exponent()).negate();
            IExpr reciprocal = positive.isOne() ? part.base() : F.Power(part.base(), positive);
            groupBelow.appendArgs(reciprocal.isTimes() ? (IAST) reciprocal : F.list(reciprocal));
          } else if (part.isRational() && !part.isInteger()) {
            IRational rational = (IRational) part;
            if (rational.isNegative()) {
              negative = !negative;
              rational = rational.negate();
            }
            if (!rational.numerator().isOne()) {
              groupAbove.append(rational.numerator());
            }
            groupBelow.append(rational.denominator());
          } else if (!part.isOne()) {
            groupAbove.append(part);
          }
        }
        if (groupAbove.argSize() > 0) {
          above.append(groupAbove);
        }
        if (groupBelow.argSize() > 0) {
          below.append(groupBelow);
        }
      }
      if (below.isEmpty()) {
        return F.NIL;
      }
      IExpr fraction = F.FractionBox(groupsBox(above, form, engine), groupsBox(below, form, engine));
      return negative ? F.RowBox(F.list(F.$str("-"), fraction)) : fraction;
    }

    /** The factors of a held product with the products nested in it spliced in. */
    private static IAST flattenTimes(IAST times) {
      IASTAppendable factors = F.ListAlloc(times.size());
      for (IExpr factor : times) {
        if (factor.isTimes()) {
          factors.appendArgs(flattenTimes((IAST) factor));
        } else {
          factors.append(factor);
        }
      }
      return factors;
    }

    /** The groups of one side of a fraction, side by side; <code>1</code> for no group. */
    private static IExpr groupsBox(IAST groups, IExpr form, EvalEngine engine) {
      if (groups.isEmpty()) {
        return F.$str("1");
      }
      IASTAppendable row = F.ListAlloc(groups.size());
      for (IExpr group : groups) {
        IAST factors = (IAST) group;
        if (factors.argSize() == 1) {
          row.append(standardFormRecursive(factors.arg1(),
              groups.argSize() == 1 ? 0 : Precedence.TIMES, form, engine));
        } else {
          IExpr product = riffle(boxes(factors, Precedence.TIMES, form, engine), " ");
          row.append(groups.argSize() == 1 ? product
              : F.RowBox(F.list(F.$str("("), product, F.$str(")"))));
        }
      }
      return riffle(row, " ");
    }

    /**
     * Whether the product has a negative integer or real coefficient and no factor which stands
     * under the line of a fraction.
     */
    private static boolean isProductWithoutFraction(IAST times) {
      IExpr coefficient = times.arg1();
      if (!(coefficient.isInteger() || coefficient.isReal() && !coefficient.isRational())) {
        return false;
      }
      for (int i = 2; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isNegativeNumberPower()) {
          return false;
        }
      }
      return true;
    }

    /**
     * Each of the expressions as boxes, read at the given precedence. A held product among the
     * factors of a product keeps its parentheses: <code>a (b c)</code>.
     */
    private static IAST boxes(IAST expressions, int precedence, IExpr form, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(expressions.size());
      for (int i = 1; i < expressions.size(); i++) {
        IExpr expression = expressions.get(i);
        int factorPrecedence = factorPrecedence(expression, precedence, i > 1);
        if (i == 1 && precedence == Precedence.TIMES && expression.isTimes()
            && expression.first().isMinusOne()) {
          // a held -a x is the product of -a and x, written without brackets
          factorPrecedence = Precedence.TIMES;
        }
        result.append(standardFormRecursive(expression, factorPrecedence, form, engine));
      }
      return result;
    }

    /**
     * The precedence a factor is read at: one more than a product for a product, and for a
     * negative number behind another factor or a minus sign, <code>a (-3)</code>.
     */
    private static int factorPrecedence(IExpr factor, int precedence, boolean behind) {
      return precedence == Precedence.TIMES
          && (factor.isTimes() || (behind && isNegativeNumber(factor))) ? Precedence.TIMES + 1
              : precedence;
    }

    /**
     * The precedence of the operand of a minus sign, which binds more tightly than a product and
     * operators like <code>⊗</code>: <code>-(a b)</code>, <code>-(-a)</code>, <code>-(a⊗b)</code>.
     */
    private static int minusOperandPrecedence(IExpr operand) {
      return operand.isTimes() || operand.isNumber() ? Precedence.TIMES + 1 : Precedence.PREMINUS;
    }

    private static @AllowNIL IExpr plusBox(IAST plus, int precedence, IExpr form, EvalEngine engine) {
      if (form == S.TraditionalForm && HELD_DEPTH.get()[0] == 0) {
        return parenthesize(traditionalSumBox(plus, form, engine), Precedence.PLUS, precedence);
      }
      plus = flattenDifference(plus);
      IASTAppendable row = F.ListAlloc(plus.size() * 2);
      for (int i = 1; i < plus.size(); i++) {
        IExpr term = plus.get(i);
        // the first term carries its own sign: -a b - c d starts with the product of -a and b
        IExpr positive = i > 1 ? withoutMinus(term) : F.NIL;
        boolean negative = positive.isPresent();
        if (negative) {
          row.append(F.$str("-"));
        } else if (i > 1) {
          row.append(F.$str("+"));
        }
        row.append(negative ? positiveTermBox(term, positive, form, engine)
            : standardFormRecursive(term,
                i > 1 || term.isPlus() ? Precedence.PLUS + 1 : Precedence.PLUS, form, engine));
      }
      return parenthesize(F.RowBox(row), Precedence.PLUS, precedence);
    }

    /**
     * A held <code>a+b-c+d</code> is read as nested sums, which are written as one row again. A sum
     * as first term without a minus sign beside it, <code>(a+b)+c</code>, stays nested.
     */
    private static IAST flattenDifference(IAST plus) {
      if (plus.argSize() < 2 || !plus.arg1().isPlus() || plus.arg1().argSize() < 2) {
        return plus;
      }
      final IAST first = flattenDifference((IAST) plus.arg1());
      if (withoutMinus(plus.arg2()).isNIL() && withoutMinus(first.last()).isNIL()) {
        return plus;
      }
      final IASTAppendable flat = F.PlusAlloc(first.size() + plus.size());
      flat.appendArgs(first);
      flat.appendArgs(plus.rest());
      return flat;
    }

    /**
     * A sum in <code>TraditionalForm</code>: the terms in the order of
     * {@link TraditionalSumOrder}, except that a sum of two terms does not begin with its negative
     * term (<code>1 - x</code>). A negative first term is the minus sign in front of the boxes of
     * the term without their own sign, and every further negative term is written after a minus
     * sign between the terms.
     */
    private static @AllowNIL IExpr traditionalSumBox(IAST plus, IExpr form, EvalEngine engine) {
      IAST terms = TraditionalSumOrder.order(plus);
      if (terms.argSize() == 2 && withoutMinus(terms.arg1()).isPresent()
          && withoutMinus(terms.arg2()).isNIL()) {
        terms = F.list(terms.arg2(), terms.arg1());
      }
      IASTAppendable row = F.ListAlloc(terms.size() * 2);
      for (int i = 1; i < terms.size(); i++) {
        IExpr term = terms.get(i);
        IExpr positive = withoutMinus(term);
        if (i == 1) {
          IExpr box = standardFormRecursive(term, Precedence.PLUS, form, engine);
          IExpr unsigned = positive.isPresent() ? withoutLeadingMinusBox(box) : F.NIL;
          row.append(unsigned.isPresent() ? F.RowBox(F.list(F.$str("-"), unsigned)) : box);
          continue;
        }
        row.append(F.$str(positive.isPresent() ? "-" : "+"));
        row.append(positive.isPresent() ? positiveTermBox(term, positive, form, engine)
            : standardFormRecursive(term, Precedence.PLUS, form, engine));
      }
      return F.RowBox(row);
    }

    /**
     * The boxes with the minus sign at their start taken away: the row of a negative term without
     * the sign of its first factor, <code>RowBox({RowBox({"2"}), " ", "x"})</code> for the boxes of
     * <code>-2 x</code>.
     *
     * @return {@link F#NIL} if the boxes don't begin with a minus sign
     */
    private static @AllowNIL IExpr withoutLeadingMinusBox(IExpr box) {
      if (!box.isAST(S.RowBox, 2) || !box.first().isList() || box.first().argSize() < 1) {
        return F.NIL;
      }
      IAST row = (IAST) box.first();
      IExpr first = row.arg1();
      if (first.isString() && first.toString().equals("-") && row.argSize() > 1) {
        return F.RowBox(row.rest());
      }
      IExpr unsigned = withoutLeadingMinusBox(first);
      if (unsigned.isPresent()) {
        return F.RowBox(row.setAtCopy(1, unsigned));
      }
      return F.NIL;
    }

    /**
     * The term without the minus sign a sum should write in front of it, or {@link F#NIL} when it
     * carries none. Structural on purpose: MakeBoxes is HoldAllComplete, so what it is shown is
     * what it must show.
     */
    private static @AllowNIL IExpr withoutMinus(IExpr term) {
      if (isNegativeNumber(term)) {
        return ((INumber) term).negate();
      }
      if (term.isTimes()) {
        IAST times = (IAST) term;
        IExpr first = times.arg1();
        // a + (-2 + I) x is written a - (2 - I) x
        if (isNegativeNumber(first) || (first.isComplex() || first.isComplexNumeric())
            && ((INumber) first).re().isNegative()) {
          IExpr positive = ((INumber) first).negate();
          return positive.isOne() //
              ? (times.size() == 3 ? times.arg2() : times.rest())
              : times.setAtCopy(1, positive);
        }
      }
      return F.NIL;
    }

    /** A negative real number, or an imaginary one with a negative imaginary part. */
    private static boolean isNegativeNumber(IExpr expr) {
      if (!expr.isNumber()) {
        return false;
      }
      if (expr.isComplex() || expr.isComplexNumeric()) {
        INumber number = (INumber) expr;
        return number.re().isZero() && number.im().isNegative();
      }
      return expr.isNegative();
    }

    /** The boxes with a separator between them, as one RowBox, or the single box itself. */
    private static IExpr riffle(IAST boxes, String separator) {
      if (boxes.argSize() == 1) {
        return boxes.arg1();
      }
      IASTAppendable row = F.ListAlloc(boxes.size() * 2);
      for (int i = 1; i < boxes.size(); i++) {
        if (i > 1) {
          row.append(F.$str(separator));
        }
        row.append(boxes.get(i));
      }
      return F.RowBox(row);
    }

    /** The boxes in brackets when what stands around them binds more tightly. */
    private static IExpr parenthesize(IExpr boxes, int own, int outer) {
      if (outer > own) {
        return F.RowBox(F.list(F.$str("("), boxes, F.$str(")")));
      }
      return boxes;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
      OPERATOR_MAP.put(S.Apply, APPLY);
      OPERATOR_MAP.put(S.Rule, RULE);
      OPERATOR_MAP.put(S.RuleDelayed, RULE_DELAYED);
      super.setUp(newSymbol);
    }
  }

  private static class ToBoxes extends MakeBoxes {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg2() != S.StandardForm && ast.arg2() != S.TraditionalForm) {
        // `1` in `2` is not a box formatting type. A box formatting type is any member of $BoxForms.
        return Errors.printMessage(S.ToBoxes, "boxfmt", F.list(ast.arg2(), ast), engine);
      }
      // the arguments are first evaluated in ToBoxes
      IExpr boxes = super.evaluate(ast, engine);
      if (ast.isAST2() && ast.arg2() == S.TraditionalForm && boxes.isPresent()) {
        // the boxes of a form other than StandardForm say which form they are written in
        return F.binaryAST2(S.FormBox, boxes, S.TraditionalForm);
      }
      return boxes;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't call super.setUp() here!
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private BoxesFunctions() {}
}
