package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.DateGranularity;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.expression.data.TimeObjectExpr;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcherAndEvaluator;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.core.reflection.system.Share;
import org.matheclipse.core.visit.AbstractVisitor;
import org.junit.jupiter.api.Tag;

public class SerializableTest {

  @BeforeEach
  public void setUp() throws Exception {
    // wait for initializing of Integrate() rules:
    F.await();
  }

  @Test
  public void testAssociation() {
    IAssociation assoc = F.assoc(F.List(F.Rule(F.a, F.b)));
    equalsCopy(assoc);
  }

  @Test
  public void testByteArray() {
    ByteArrayExpr ba = ByteArrayExpr.newInstance(new byte[] {0, 1, 2, 3});
    equalsCopy(ba);
  }

  /**
   * A fitted model survives a round trip and equals its copy. It used to compare its regression
   * object by identity, so no copy was ever equal.
   */
  @Test
  public void testFittedModel() {
    org.matheclipse.core.eval.ExprEvaluator evaluator =
        new org.matheclipse.core.eval.ExprEvaluator();
    equalsCopy(evaluator.eval("LinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, x, x)"));
    equalsCopy(evaluator.eval("LinearModelFit({{{1,1},{1,2},{1,3},{1,4}},{2.1,3.9,6.2,7.8}})"));
    equalsCopy(
        evaluator.eval("NonlinearModelFit({{1,2.1},{2,3.9},{3,6.2},{4,7.8}}, a*x+b, {a,b}, x)"));
  }

  /**
   * A Bezier function still evaluates after a round trip: only its control point list is written,
   * and the points it computes with are rebuilt from that list.
   */
  @Test
  public void testBezierFunction() throws IOException, ClassNotFoundException {
    org.matheclipse.core.eval.ExprEvaluator evaluator =
        new org.matheclipse.core.eval.ExprEvaluator();
    IExpr bezier = evaluator.eval("BezierFunction({{0,0},{1,1},{2,0}})");
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
      oos.writeObject(bezier);
    }
    IExpr copy;
    try (ObjectInputStream ois =
        new ObjectInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
      copy = (IExpr) ois.readObject();
    }
    assertEquals(bezier, copy);
    assertEquals("{1.0,0.5}", evaluator.eval(F.unaryAST1(copy, F.num(0.5))).toString());
  }

  @Test
  public void testSparseArray() {
    ISparseArray sparse =
        F.sparseArray(F.List(F.Rule(F.List(1, 2, 3), F.b), F.Rule(F.List(1, 4, 5), F.a)));
    equalsCopy(sparse);
  }

  @Test
  public void testDateObject() {
    DateObjectExpr ldt = DateObjectExpr.newInstance(LocalDateTime.now());
    equalsCopy(ldt);
  }

  @Test
  public void testDateObjectGranularity() {
    // the granularity, the calendar and the time zone are part of the serialized state
    equalsCopy(
        DateObjectExpr.newInstance(LocalDateTime.of(2024, 2, 29, 0, 0), DateGranularity.DAY));
    equalsCopy(
        DateObjectExpr.newInstance(LocalDateTime.of(2024, 1, 1, 0, 0), DateGranularity.YEAR));
    equalsCopy(DateObjectExpr.newInstance(LocalDateTime.of(2024, 2, 29, 13, 5, 7),
        DateGranularity.INSTANT, DateObjectExpr.JULIAN, F.num(5.5), true));
  }

  @Test
  public void testTimeObject() {
    LocalTime now = LocalTime.now();
    TimeObjectExpr ldt =
        TimeObjectExpr.newInstance(LocalTime.of(now.getHour(), now.getMinute(), now.getSecond()));
    equalsCopy(ldt);
  }

  @Test
  public void testTimeObjectGranularity() {
    equalsCopy(TimeObjectExpr.newInstance(LocalTime.of(14, 30), DateGranularity.MINUTE));
    equalsCopy(TimeObjectExpr.newInstance(LocalTime.of(14, 0), DateGranularity.HOUR, F.CD0, false));
  }

  @Test
  public void testNum() {
    equalsCopy(F.num(0.5));
    equalsCopy(F.num(Integer.MAX_VALUE));
  }

  @Test
  public void testComplexNum() {
    equalsCopy(F.complexNum(0.5));
    equalsCopy(F.complexNum(Integer.MAX_VALUE));
    equalsCopy(F.complexNum(0.5, 0.5));
    equalsCopy(F.complexNum(Integer.MAX_VALUE, Integer.MAX_VALUE));
  }

  @Test
  public void testInteger() {
    equalsCopy(F.ZZ(Integer.MAX_VALUE));
    equalsCopy(F.ZZ(Integer.MIN_VALUE));
    equalsCopy(F.ZZ((Integer.MAX_VALUE) * 2L));
    equalsCopy(F.ZZ((Integer.MIN_VALUE) * 2L));
  }

  @Test
  public void testFraction() {
    equalsCopy(F.QQ(1L, Integer.MAX_VALUE));
    equalsCopy(F.QQ(1L, Integer.MIN_VALUE));
    equalsCopy(F.QQ(1L, Integer.MAX_VALUE * 2L));
    equalsCopy(F.QQ(1L, Integer.MIN_VALUE * 2L));
    equalsCopy(F.QQ(Integer.MAX_VALUE, 7L));
    equalsCopy(F.QQ(Integer.MIN_VALUE, 3L));
    equalsCopy(F.QQ(Integer.MAX_VALUE * 2L, 5L));
    equalsCopy(F.QQ(Integer.MIN_VALUE * 2L, 11L));
  }

  @Test
  public void testComplex() {
    equalsCopy(F.CC(F.QQ(1L, Integer.MAX_VALUE)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MIN_VALUE)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MAX_VALUE * 2L)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MIN_VALUE * 2L)));
    equalsCopy(F.CC(F.QQ(Integer.MAX_VALUE, 7L)));
    equalsCopy(F.CC(F.QQ(Integer.MIN_VALUE, 3L)));
    equalsCopy(F.CC(F.QQ(Integer.MAX_VALUE * 2L, 5L)));
    equalsCopy(F.CC(F.QQ(Integer.MIN_VALUE * 2L, 11L)));

    equalsCopy(F.CC(F.QQ(1L, Integer.MAX_VALUE), F.QQ(1L, Integer.MAX_VALUE)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MIN_VALUE), F.QQ(1L, Integer.MIN_VALUE)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MAX_VALUE * 2L), F.QQ(1L, Integer.MAX_VALUE * 2L)));
    equalsCopy(F.CC(F.QQ(1L, Integer.MIN_VALUE * 2L), F.QQ(1L, Integer.MAX_VALUE * 2L)));
    equalsCopy(F.CC(F.QQ(Integer.MAX_VALUE, 7L), F.QQ(Integer.MAX_VALUE, 7L)));
    equalsCopy(F.CC(F.QQ(Integer.MIN_VALUE, 3L), F.QQ(Integer.MIN_VALUE, 3L)));
    equalsCopy(F.CC(F.QQ(Integer.MAX_VALUE * 2L, 5L), F.QQ(Integer.MAX_VALUE * 2L, 5L)));
    equalsCopy(F.CC(F.QQ(Integer.MIN_VALUE * 2L, 11L), F.QQ(Integer.MIN_VALUE * 2L, 11L)));
  }

  @Test
  public void testSymbol() {
    // equalsCopy(F.Pi);
    equalsCopy(F.symbol("testme"));
  }

  @Test
  public void testStringX() {
    equalsCopy(F.$str("test"));
  }

  @Test
  public void testFunction() {
    equalsCopy(F.ast(F.symbol("fun1")));

    equalsCopy(F.Sin(F.Times(F.C1D2, S.Pi)));
    equalsCopy(F.Continue());
    equalsCopy(F.If(S.True, F.Plus(F.Infinity, S.Pi), S.False));
    equalsCopy(F.Log(F.x, F.y));
    equalsCopy(F.ast(F.symbol("fun1")));
    equalsCopy(F.ast(new IExpr[] {F.x, F.y}, F.symbol("fun2")));
  }

  @Test
  public void testBlank() {
    equalsCopy(F.$b(null));
    equalsCopy(F.$b(F.IntegerQ));
  }

  @Test
  public void testPattern() {
    equalsCopy(F.$p(F.symbol("test"), true));
    equalsCopy(F.$p(F.symbol("test"), false));
    equalsCopy(F.$p(F.x));
  }

  @Test
  public void testPatternSequence() {
    equalsCopy(F.$ps(F.symbol("test")));
    equalsCopy(F.$ps(F.x, F.IntegerQ));
    equalsCopy(F.$ps(F.x, F.IntegerQ, true, true));
    equalsCopy(F.$ps(F.x, F.IntegerQ, true, false));
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateDefinition() {
    // do a dummy evaluation to load integration rules
    F.Integrate.of(F.x, F.x);
    RulesData rulesData = F.Integrate.getRulesData();
    AbstractVisitor visitor = Share.createVisitor();
    rulesData.accept(visitor);
    equalsStringCopy(rulesData);
  }

  @Test
  public void testSinDefinition() {
    // try to share common sub-IASTs first:
    RulesData rulesData = F.Sin.getRulesData();
    AbstractVisitor visitor = Share.createVisitor();
    rulesData.accept(visitor);
    equalsCopy(rulesData);
  }

  @Test
  public void testASTRealMatrix() {
    equalsCopy(new ASTRealMatrix(new double[][] {{1.0, 2.0, 3.0}, {3.3, 4.4, 5.5}}, false));

    // PseudoInverse({{1,2,3},{3,4,5}})
    EvalEngine engine = EvalEngine.get();
    IExpr result = engine
        .evaluate(F.PseudoInverse(F.List(F.List(F.C1, F.C2, F.C3), F.List(F.C4, F.C5, F.C6))));
    equalsCopy(result);
  }

  @Test
  public void testASTRealVector() {
    equalsCopy(new ASTRealVector(new double[] {1.0, 1.2, 3.4}, false));
  }

  @Test
  public void testPowerSeries() {
    equalsCopy(new ASTSeriesData(F.x, F.a, F.List(F.C0, F.C1, F.C3), 0, 10, 1));

    // Series(Log(x),{x,a,4})
    EvalEngine engine = EvalEngine.get();
    IExpr result = engine.evaluate(F.Series(F.Log(F.x), F.List(F.x, F.a, F.C4)));
    equalsCopy(result);
  }

  @Test
  public void testNIL() {
    equalsCopy(F.NIL);
  }

  @Test
  public void testPatternMatcherAndEvaluatorTransientState() {
    // the priority, the flags and the pattern hash are transient state derived from the
    // left-hand-side; they must survive a serialization round trip.
    // fserialtest(gserialtest(x_)) is a "not complicated" rule, so RulesData#putDownRule() would
    // assign it a pattern hash for pre-filtering
    IExpr lhs =
        F.unaryAST1(F.symbol("fserialtest"), F.unaryAST1(F.symbol("gserialtest"), F.$p(F.x)));
    PatternMatcherAndEvaluator original =
        new PatternMatcherAndEvaluator(IPatternMatcher.SET_DELAYED, lhs, F.C0, true,
            ((org.matheclipse.core.interfaces.IAST) lhs).patternHashCode());
    try {
      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);
      oos.writeObject(original);
      byte[] bArray = baos.toByteArray();
      baos.close();
      oos.close();
      ByteArrayInputStream bais = new ByteArrayInputStream(bArray);
      ObjectInputStream ois = new ObjectInputStream(bais);
      PatternMatcherAndEvaluator copy = (PatternMatcherAndEvaluator) ois.readObject();
      bais.close();
      ois.close();
      assertEquals(original, copy);
      assertEquals(original.getLHSPriority(), copy.getLHSPriority());
      assertEquals(original.getFlags(), copy.getFlags());
      assertEquals(original.getPatternHash(), copy.getPatternHash());
    } catch (ClassNotFoundException | IOException e) {
      e.printStackTrace();
      assertEquals("", e.toString());
    }
  }

  @Test
  public void testEvalEngine() {
    try {
      EvalEngine engine = EvalEngine.get();
      engine.evaluate("x=10");
      Context context = engine.getContextPath().getGlobalContext();
      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);
      oos.writeObject(context);
      byte[] bArray = baos.toByteArray();
      baos.close();
      oos.close();
      ByteArrayInputStream bais = new ByteArrayInputStream(bArray);
      ObjectInputStream ois = new ObjectInputStream(bais);
      Context copy = (Context) ois.readObject();
      bais.close();
      ois.close();
      engine.getContextPath().setGlobalContext(copy);
      IExpr result = engine.evaluate("x");
      assertEquals("10", result.toString());

    } catch (ClassNotFoundException cnfe) {
      cnfe.printStackTrace();
      assertEquals("", cnfe.toString());
    } catch (IOException ioe) {
      ioe.printStackTrace();
      assertEquals("", ioe.toString());
    }
  }

  @Test
  public void testDeserializedEngine() throws IOException, ClassNotFoundException {
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
      oos.writeObject(new EvalEngine(true));
    }
    try (ObjectInputStream ois =
        new ObjectInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
      EvalEngine copy = (EvalEngine) ois.readObject();
      assertNull(copy.getBuiltinOptions(S.Sum));
    }
  }

  @Test
  public void testContextOutsideThePath() {
    try {
      EvalEngine engine = EvalEngine.get();
      engine.evaluate("SerialTestPkg`v = 7");
      Context context = engine.getContextPath().getContext("SerialTestPkg`");
      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);
      oos.writeObject(context);
      oos.close();
      // a receiving engine knows another context of this name
      engine.getContextPath().getContextMap().put("SerialTestPkg`",
          new Context("SerialTestPkg`"));
      ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(baos.toByteArray()));
      Context copy = (Context) ois.readObject();
      ois.close();
      // the context which isn't in the path is registered by its name, and its symbols are in it
      assertSame(copy, engine.getContextPath().getContext("SerialTestPkg`"));
      assertSame(copy, copy.get("v").getContext());
      assertEquals("7", engine.evaluate("SerialTestPkg`v").toString());
    } catch (ClassNotFoundException | IOException e) {
      e.printStackTrace();
      assertEquals("", e.toString());
    }
  }

  private void equalsCopy(Object original) {
    try {

      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);
      oos.writeObject(original);
      byte[] bArray = baos.toByteArray();
      baos.close();
      oos.close();
      ByteArrayInputStream bais = new ByteArrayInputStream(bArray);
      ObjectInputStream ois = new ObjectInputStream(bais);
      Object copy = ois.readObject();
      bais.close();
      ois.close();
      assertEquals(original, copy);

      // if (!original.toString().equals(copy.toString())) {
      // System.out.println(copy.toString());
      // }
      // assertEquals(original.toString(), copy.toString());
    } catch (ClassNotFoundException cnfe) {
      cnfe.printStackTrace();
      assertEquals("", cnfe.toString());
    } catch (IOException ioe) {
      ioe.printStackTrace();
      assertEquals("", ioe.toString());
    }
  }

  private void equalsStringCopy(Object original) {
    try {

      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);

      long start0 = System.currentTimeMillis();
      oos.writeObject(original);
      byte[] bArray = baos.toByteArray();
      baos.close();
      oos.close();

      long start1 = System.currentTimeMillis();
      ByteArrayInputStream bais = new ByteArrayInputStream(bArray);
      ObjectInputStream ois = new ObjectInputStream(bais);
      Object copy = ois.readObject();
      bais.close();
      ois.close();
      long end = System.currentTimeMillis();
      long temp = start1 - start0;
      System.out.println("Starting (write) in milliseconds: " + Long.valueOf(temp).toString());
      temp = end - start1;
      System.out.println("Reading in milliseconds: " + Long.valueOf(temp).toString());
      assertEquals(original.toString(), copy.toString());

    } catch (ClassNotFoundException cnfe) {
      cnfe.printStackTrace();
      assertEquals("", cnfe.toString());
    } catch (IOException ioe) {
      ioe.printStackTrace();
      assertEquals("", ioe.toString());
    }
  }
}
