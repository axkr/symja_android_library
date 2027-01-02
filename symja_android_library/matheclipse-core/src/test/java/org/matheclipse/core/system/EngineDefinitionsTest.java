package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The results an engine keeps, as fixed points or as remembered results of a function, and the
 * changes which make them invalid: its own definitions, and those of another engine whose symbols it
 * was given.
 */
public class EngineDefinitionsTest extends ExprEvaluatorTestCase {

  /** An expression of another engine contains its symbols, and follows their definitions. */
  @Test
  public void testSymbolOfAnotherEngine() {
    final EvalEngine engine = evaluator.getEvalEngine();
    final ExprEvaluator owner = new ExprEvaluator(new EvalEngine(true), true, (short) 10);
    try {
      EvalEngine.set(owner.getEvalEngine());
      final IExpr expr = owner.eval("{edg(edx),edx+1}");

      EvalEngine.set(engine);
      assertEquals("{edg(edx),1+edx}", engine.evaluate(expr).toString());
      assertEquals("{edg(edx),1+edx}", engine.evaluate(expr).toString());

      EvalEngine.set(owner.getEvalEngine());
      owner.eval("edx=5");
      owner.eval("edg(5):=found");

      EvalEngine.set(engine);
      assertEquals("{found,6}", engine.evaluate(expr).toString());
    } finally {
      EvalEngine.set(engine);
    }
  }

  /** The symbols of two engines with the same name are different symbols. */
  @Test
  public void testDefinitionsStayInTheirEngine() {
    final EvalEngine engine = evaluator.getEvalEngine();
    check("edlist={edh(1),edy}", //
        "{edh(1),edy}");
    final ExprEvaluator other = new ExprEvaluator(new EvalEngine(true), true, (short) 10);
    try {
      EvalEngine.set(other.getEvalEngine());
      other.eval("edy=7;edh(1):=one");
      assertEquals("{one,7}", other.eval("{edh(1),edy}").toString());
    } finally {
      EvalEngine.set(engine);
    }
    check("edlist", //
        "{edh(1),edy}");
    check("edy=3;edlist", //
        "{edh(1),3}");
    check("edh(1)=4;edlist", //
        "{4,3}");
  }

  /** A remembered result doesn't outlive a definition it depends on. */
  @Test
  public void testRememberedResultFollowsDefinitions() {
    check("D(edf(x)*x,x)", //
        "edf(x)+x*edf'(x)");
    check("edf(x_):=x^2;D(edf(x)*x,x)", //
        "3*x^2");
    check("edf(x_):=x^3;D(edf(x)*x,x)", //
        "4*x^3");
    check("Together(1/edz+1/2)", //
        "(2+edz)/(2*edz)");
    check("edz=2;Together(1/edz+1/2)", //
        "1");
    check("Clear(edz);Together(1/edz+1/2)", //
        "(2+edz)/(2*edz)");
    check("Limit(edk(x),x->0)", //
        "Limit(edk(x),x->0)");
    check("edk(x_):=Sin(x)/x;Limit(edk(x),x->0)", //
        "1");
  }

  /** A remembered result doesn't outlive the assumptions or the value of a local variable. */
  @Test
  public void testRememberedResultFollowsScopes() {
    check("{Block({edv=2},Together(1/edv+1/3)),Together(1/edv+1/3),Block({edv=3},Together(1/edv+1/3))}", //
        "{5/6,(3+edv)/(3*edv),2/3}");
    check("Table(Together(1/k+1/2),{k,3})", //
        "{3/2,1,5/6}");
    check("{Limit(x^eda,x->0,Assumptions->eda>0),Limit(x^eda,x->0,Assumptions->eda<0,Direction->\"FromAbove\")}", //
        "{0,Infinity}");
  }

  /** The value of a helper symbol, which belongs to no engine, changes results of its engine. */
  @Test
  public void testValueOfAHelperSymbol() {
    final EvalEngine engine = evaluator.getEvalEngine();
    final ISymbol helper = F.Dummy("edhelper");
    final IExpr expr = F.List(helper,
        F.Plus(helper, F.C1));
    assertEquals("{edhelper,1+edhelper}", engine.evaluate(expr).toString());
    helper.assignValue(F.C5, false);
    assertEquals("{5,6}", engine.evaluate(expr).toString());
    helper.assignValue(F.C6, false);
    assertEquals("{6,7}", engine.evaluate(expr).toString());
  }

  /** The local variables of a <code>Module</code> get their values in a condition and in a body. */
  @Test
  public void testValuesOfModuleVariables() {
    check("emf(x_):=Module({u,v},u=x+1;v=u^2;v-1)/;Module({w},w=x-1;w>0);{emf(3),emf(1),emf(4)}", //
        "{15,emf(1),24}");
    check("emg(0)=1;emg(n_):=Module({k},k=n-1;n*emg(k));{emg(6),emg(5)}", //
        "{720,120}");
    check("Table(Module({u},{u=j,u=u+1,u}),{j,3})", //
        "{{1,2,2},{2,3,3},{3,4,4}}");
  }
}
