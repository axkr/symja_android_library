package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * The interactive front end heads: <code>Manipulate</code>, <code>Animate</code>,
 * <code>ListAnimate</code>, <code>Animator</code> and <code>Dynamic</code>, the controller form
 * <code>ControllerManipulate</code>, which becomes a <code>Manipulate</code>, and
 * <code>ControlActive</code>, which has a value outside a front end.
 *
 * <p>
 * These stay unevaluated. They describe a widget, and only a front end can show one; the browser
 * interface parses the unevaluated expression with
 * {@link org.matheclipse.core.manipulate.ManipulateSpec} and evaluates the body again for each set
 * of control values.
 *
 * <p>
 * The previous implementation transpiled the body to JavaScript for the mathcell and JSXGraph
 * libraries, which is why it only accepted a fixed list of body shapes - <code>Plot</code>,
 * <code>Plot3D</code>, <code>ListPlot</code> and a few more - and quietly returned the expression
 * unevaluated for everything else. Evaluating the body on the server instead puts no restriction on
 * it at all.
 *
 * <p>
 * <code>Dynamic</code> stays unevaluated for the same reason, and holds only its first argument:
 * the displayed expression is what a front end re-evaluates, while the setter functions that follow
 * it are ordinary values. What a front end then does with one is
 * {@link org.matheclipse.core.manipulate.Dynamics}.
 */
public class ManipulateFunction {

  private static class Initializer {

    private static void init() {
      S.Manipulate.setEvaluator(new HeldFrontEndObject());
      S.Animate.setEvaluator(new HeldFrontEndObject());
      S.ListAnimate.setEvaluator(new HeldFrontEndObject());
      S.Animator.setEvaluator(new HeldFrontEndObject());
      S.ControllerManipulate.setEvaluator(new ControllerManipulate());
      S.Dynamic.setEvaluator(new DynamicObject());
      S.DynamicWrapper.setEvaluator(new DynamicObject());
      S.Refresh.setEvaluator(new Refresh());
      S.Button.setEvaluator(new ButtonObject());
      S.Setting.setEvaluator(new Setting());
      S.ControlActive.setEvaluator(new ControlActive());
      // inert box and scene heads which hold (some of) their arguments
      S.DynamicModuleBox.setAttributes(Attribute.HOLDALL);
      S.GeometricScene.setAttributes(Attribute.HOLDREST);
    }
  }

  /**
   * A head that holds its arguments and never evaluates: the expression itself is the result, for a
   * front end to render.
   */
  private static class HeldFrontEndObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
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

  /**
   * <code>Dynamic[expr]</code> and <code>DynamicWrapper[expr]</code>: held like the widget heads
   * above, but only in the first argument.
   *
   * <p>
   * The difference matters. <code>Dynamic[x]</code> has to keep the symbol <code>x</code> so that a
   * control built from it knows what to write to; holding everything as well would keep the setter
   * of <code>Dynamic[x, f]</code> from being the function <code>f</code> names.
   */
  private static class DynamicObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.PROTECTED, Attribute.READPROTECTED);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>Button[label, action]</code>: the label is shown and so evaluated, the action runs only
   * when the button is pressed. Without the hold a <code>Column[{Button[1, x = 1]}]</code> would
   * assign at once.
   */
  /**
   * <code>Setting(expr)</code> - <code>expr</code> with every control in it replaced by its current
   * value: the first argument of a slider, checkbox, input field and the like, with a
   * <code>Dynamic(x)</code> there evaluated to the value of <code>x</code>. A box such as
   * <code>ColorSetterBox</code> is no control and stays.
   */
  private static class Setting extends AbstractEvaluator {
    private static final java.util.Set<IExpr> CONTROLS = new java.util.HashSet<IExpr>(
        java.util.Arrays.asList(S.Animator, S.Checkbox, S.CheckboxBar, S.ColorSetter,
            S.ColorSlider, S.InputField, S.IntervalSlider, S.Locator, S.LocatorPane,
            S.Manipulator, S.Opener, S.PopupMenu, S.RadioButton, S.RadioButtonBar, S.Setter,
            S.SetterBar, S.Slider, S.Slider2D, S.Toggler, S.TogglerBar, S.Trigger,
            S.VerticalSlider));

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();
      IExpr result = settings(expr);
      if (result == expr) {
        return expr;
      }
      // a Dynamic(x) is replaced by x itself, which is evaluated with the rest - unless it stands
      // in a held expression: Setting(Hold(Dynamic(a))) is Hold(a). A value which is a control
      // again gives its setting in the next round.
      for (int i = 0; i < 16; i++) {
        expr = engine.evaluate(result);
        result = settings(expr);
        if (result == expr) {
          break;
        }
      }
      return expr;
    }

    private static @AllowNIL IExpr settings(IExpr expr) {
      return expr.replaceAll(e -> {
        if (e.isAST() && e.argSize() >= 1 && CONTROLS.contains(e.head())) {
          return settings(e.first());
        }
        if (e.isAST(S.Dynamic) && e.argSize() >= 1) {
          return settings(e.first());
        }
        return F.NIL;
      }).orElse(expr);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class ButtonObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST, Attribute.PROTECTED, Attribute.READPROTECTED);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>Refresh[expr, opts]</code> - the value of <code>expr</code>.
   *
   * <p>
   * <code>Refresh</code> only says <em>when</em> a surrounding <code>Dynamic</code> should look at
   * an expression again; what it stands for is always the expression itself, so outside a front end
   * it is its first argument and nothing more.
   */
  private static class Refresh extends AbstractEvaluator {

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.PROTECTED);
      setOptions(newSymbol, F.List(F.Rule(S.TrackedSymbols, S.Automatic),
          F.Rule(S.UpdateInterval, S.Infinity)));
      newSymbol.putMessage(IPatternMatcher.SET, "arg",
          F.stringx("The value of the second argument `1` is not None."));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int optionStart = ast.argSize() > 1 && ast.arg2() == S.None ? 3 : 2;
      if (ast.argSize() > 1 && optionStart == 2 && !ast.arg2().isRuleAST()
          && !ast.arg2().isList()) {
        // An invalid positional argument leaves the held expression available for formatting.
        return Errors.printMessage(S.Refresh, "arg", F.list(ast.arg2()), engine);
      }
      // OptionArgs takes a direct argument only as Rule; option :> value names the same option
      IASTAppendable rules = ast.copyAppendable();
      for (int i = optionStart; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (option.isRuleDelayed()) {
          rules.set(i, F.Rule(option.first(), option.second()));
        }
      }
      OptionArgs options = new OptionArgs(S.Refresh, rules, optionStart, engine);
      if (options.isInvalidPosition(ast, optionStart - 1)) {
        return F.NIL;
      }
      // A front end evaluating a frame asks for the next one after this interval.
      org.matheclipse.core.manipulate.Dynamics.noteRefresh(
          engine.evaluate(options.getOption(S.UpdateInterval)).evalfNaN());
      return ast.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ControllerManipulate(expr, {u, umin, umax}, ...)</code> - a <code>Manipulate</code> whose
   * controls are driven by an external controller: the <code>Manipulate</code> with the options
   * <code>AppearanceElements -&gt; None</code>, <code>ControllerMethod -&gt; Automatic</code>,
   * <code>ControlType -&gt; None</code>, <code>Paneled -&gt; False</code> and
   * <code>SynchronousUpdating -&gt; True</code>, unless the arguments set them.
   */
  private static class ControllerManipulate extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTAppendable manipulate = ast.apply(S.Manipulate).copyAppendable(5);
      appendDefault(manipulate, S.AppearanceElements, S.None);
      appendDefault(manipulate, S.ControllerMethod, S.Automatic);
      appendDefault(manipulate, S.ControlType, S.None);
      appendDefault(manipulate, S.Paneled, S.False);
      appendDefault(manipulate, S.SynchronousUpdating, S.True);
      return manipulate;
    }

    /** Append <code>option -&gt; value</code> unless one of the arguments sets the option. */
    private static void appendDefault(IASTAppendable manipulate, ISymbol option, IExpr value) {
      for (int i = 2; i < manipulate.size(); i++) {
        IExpr arg = manipulate.get(i);
        if (arg.isRuleAST() && arg.first() == option) {
          return;
        }
      }
      manipulate.append(F.Rule(option, value));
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

  /**
   * <code>ControlActive(act, norm)</code> - <code>act</code> while a control is being dragged,
   * otherwise <code>norm</code>. An evaluation outside a front end happens while no control moves,
   * so it is <code>norm</code>.
   */
  private static class ControlActive extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return ast.arg2();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ManipulateFunction() {}
}
