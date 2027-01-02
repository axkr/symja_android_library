package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.C3;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Sec;
import static org.matheclipse.core.expression.F.Sin;
import static org.matheclipse.core.expression.F.Sow;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.S.a;
import static org.matheclipse.core.expression.S.b;
import static org.matheclipse.core.expression.S.c;
import static org.matheclipse.core.expression.S.x;
import static org.matheclipse.core.expression.S.y;
import static org.matheclipse.core.expression.S.z;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

@Isolated("changes a size limit of the JVM")
public class ExpandTestCase extends ExprEvaluatorTestCase {
  @Test
  public void testExpand() {
    // the numerator (x+y)^2 has to be expanded and distributed over the denominator
    check("Expand(((x + y)/z)^2)", //
        "x^2/z^2+(2*x*y)/z^2+y^2/z^2");
    check("Expand(((x + y)/z)^3)", //
        "x^3/z^3+(3*x^2*y)/z^3+(3*x*y^2)/z^3+y^3/z^3");
    check("Expand((x+y)^2/(z+w)^2)", //
        "x^2/(w+z)^2+(2*x*y)/(w+z)^2+y^2/(w+z)^2");

    check("Expand((a(1)+a(2))*(x(1)+x(2))^2, x(_))", //
        "(a(1)+a(2))*x(1)^2+2*(a(1)+a(2))*x(1)*x(2)+(a(1)+a(2))*x(2)^2");

    check("Expand((a + b)^2*(1 + x)^2, x)", //
        "(a+b)^2+2*(a+b)^2*x+(a+b)^2*x^2");
    check("Expand((1 + x)^2 + (2 + x)^2, 1 + x)", //
        "1+2*x+x^2+(2+x)^2");
    // two sums free of the pattern stay a product, the remaining factors are still multiplied
    check("Expand((p + q)*(r + s)*(x + y), x)", //
        "(p+q)*(r+s)*x+(p+q)*(r+s)*y");
    check("Expand((p + q)*(r + s)*x, x)", //
        "(p+q)*(r+s)*x");
    // a sum free of the pattern is not distributed over a term which contains it
    check("Expand((u + v)*(w + z)*(y + 1), u)", //
        "u*(1+y)*(w+z)+v*(1+y)*(w+z)");
    check("Expand(u*(w + z), u)", //
        "u*(w+z)");

    check("Expand((x + 3)^(5/2)+(x + 1)^(3/2))", //
        "Sqrt(1+x)+x*Sqrt(1+x)+9*Sqrt(3+x)+6*x*Sqrt(3+x)+x^2*Sqrt(3+x)");
    check("Expand((x + 1)^(5/2))", //
        "Sqrt(1+x)+2*x*Sqrt(1+x)+x^2*Sqrt(1+x)");
    check("Expand((x + 1)^(-5/2))", //
        "1/(1+x)^(5/2)");

    check("Expand((x + y) ^ 3) ", //
        "x^3+3*x^2*y+3*x*y^2+y^3");
    check("Expand((a + b)*(a + c + d))", //
        "a^2+a*b+a*c+b*c+a*d+b*d");
    check("Expand((a + b)*(a + c + d)*(e + f) + e*a*a)", //
        "2*a^2*e+a*b*e+a*c*e+b*c*e+a*d*e+b*d*e+a^2*f+a*b*f+a*c*f+b*c*f+a*d*f+b*d*f");
    check("Expand((a + b) ^ 2 * (c + d))", //
        "a^2*c+2*a*b*c+b^2*c+a^2*d+2*a*b*d+b^2*d");
    check("Expand((x + y) ^ 2 + x*y)", //
        "x^2+3*x*y+y^2");
    check("Expand(((a + b)*(c + d)) ^ 2 + b (1 + a))", //
        "a^2*c^2+2*a*b*c^2+b^2*c^2+2*a^2*c*d+4*a*b*c*d+2*b^2*c*d+a^2*d^2+2*a*b*d^2+b^2*d^\n"
            + "2+b(1+a)");
    check("Expand({4*(x + y), 2*(x + y) -> 4*(x + y)})", //
        "{4*x+4*y,2*x+2*y->4*x+4*y}");
    check("Expand(Sin(x*(1 + y)))", //
        "Sin(x*(1+y))");
    check("a*(b*(c+d)+e) // Expand ", //
        "a*b*c+a*b*d+a*e");
    check("(y^2)^(1/2)/(2*x+2*y)//Expand", //
        "Sqrt(y^2)/(2*x+2*y)");

    check("2*(3+2*x)^2/(5+x^2+3*x)^3 // Expand ", //
        "18/(5+3*x+x^2)^3+(24*x)/(5+3*x+x^2)^3+(8*x^2)/(5+3*x+x^2)^3");

    check("Expand({x*(1+x)})", //
        "{x+x^2}");
    check("Expand((-g^2+4*f*h)*h)", //
        "-g^2*h+4*f*h^2");
    check("expand((1 + x)^10)", //
        "1+10*x+45*x^2+120*x^3+210*x^4+252*x^5+210*x^6+120*x^7+45*x^8+10*x^9+x^10");
    check("expand((1 + x + y)*(2 - x)^3)", //
        "8-4*x-6*x^2+5*x^3-x^4+8*y-12*x*y+6*x^2*y-x^3*y");
    check("expand((x + y)/z)", //
        "x/z+y/z");
    check("expand((x^s + y^s)^4)", //
        "x^(4*s)+4*x^(3*s)*y^s+6*x^(2*s)*y^(2*s)+4*x^s*y^(3*s)+y^(4*s)");

    check("Expand((1 + x)*(2 + x)*(3 + x))", //
        "6+11*x+6*x^2+x^3");
    check("Distribute((1 + x)*(2 + x)*(3 + x))", //
        "6+11*x+6*x^2+x^3");

    check("expand(2*(x + y)^2*Sin(x))", //
        "2*x^2*Sin(x)+4*x*y*Sin(x)+2*y^2*Sin(x)");
    check("expand(4*(a+b)*(c+d)*(f+g)^(-2))", //
        "(4*a*c)/(f+g)^2+(4*b*c)/(f+g)^2+(4*a*d)/(f+g)^2+(4*b*d)/(f+g)^2");
  }

  @Test
  public void testExpandAll() {
    // the denominators of the new products aren't multiplied out
    check("ExpandAll((1+x)^(-2)*(1/a+y))", //
        "1/(a*(1+2*x+x^2))+y/(1+2*x+x^2)");
    check("ExpandAll(1/(a*(1+x)^2))", //
        "1/(a+2*a*x+a*x^2)");
    // IExpr[] temp=
    // Apart.getFractionalPartsTimes(F.Times(F.Plus(F.c,F.b),F.Power(F.a,F.CN1),F.b),
    // true);
    // issue#122
    // check("ExpandAll(( ( ( X3 - X1$c) * ( ( X1 + ( ( X4$c * X3 ) + X5$c))
    // + X3$b)) * ( ( X3 - X1 ) + ( X3$c + X5 ))))",
    // "");

    check("ExpandAll(a+f(Log((1+x)^3)))", //
        "a+f(Log(1+3*x+3*x^2+x^3))");
    check("ExpandAll(Sum(9*x,{x,x,2*x}))", //
        "27/2*x+27/2*x^2");
    // github #113 - endless recursion
    check("ExpandAll(Sum(9*x,{x,x,x}))", //
        "9*x");
    // github #111 - loss of precision if you expand the expression
    check("t=ExpandAll((Pi*E-9)^13)", //
        "-2541865828329+3671583974253*E*Pi-2447722649502*E^2*Pi^2+997220338686*E^3*Pi^3-\n"
            + "277005649635*E^4*Pi^4+55401129927*E^5*Pi^5-8207574804*E^6*Pi^6+911952756*E^7*Pi^\n"
            + "7-75996063*E^8*Pi^8+4691115*E^9*Pi^9-208494*E^10*Pi^10+6318*E^11*Pi^11-117*E^12*Pi^\n"
            + "12+E^13*Pi^13");
    check("N(t)", //
        "-0.02<<SHORT>>", 5);
    // shorten the result because of failing bitbucket pipeline
    check("N(t, 30)", //
        "-0.0000416<<SHORT>>", 10);

    check("N((Pi*E-9)^13)", //
        "-0.0000416019");
    check(
        "ExpandAll(( ( ( X3 - X1_c) * ( ( X1 + ( ( X4_c * X3 ) + X5_c)) + X3_b)) * ( ( X3 - X1 ) + ( X3_c + X5 ))))", //
        "-x1^2*x3+x1*x3^2+x1*x3*x5+x1^2*x1_c-x1*x3*x1_c-x1*x5*x1_c-x1*x3*x3_b+x3^2*x3_b+x3*x5*x3_b+x1*x1_c*x3_b-x3*x1_c*x3_b-x5*x1_c*x3_b+x1*x3*x3_c-x1*x1_c*x3_c+x3*x3_b*x3_c-x1_c*x3_b*x3_c-x1*x3^\n"
            + "2*x4_c+x3^3*x4_c+x3^2*x5*x4_c+x1*x3*x1_c*x4_c-x3^2*x1_c*x4_c-x3*x5*x1_c*x4_c+x3^\n"
            + "2*x3_c*x4_c-x3*x1_c*x3_c*x4_c-x1*x3*x5_c+x3^2*x5_c+x3*x5*x5_c+x1*x1_c*x5_c-x3*x1_c*x5_c-x5*x1_c*x5_c+x3*x3_c*x5_c-x1_c*x3_c*x5_c");

    check("ExpandAll(1/(1 + x)^3 + Sin((1 + x)^3))", //
        "1/(1+3*x+3*x^2+x^3)+Sin(1+3*x+3*x^2+x^3)");
    check("Expand(1/(1 + x)^3 + Sin((1 + x)^3))", //
        "1/(1+x)^3+Sin((1+x)^3)");

    check("ExpandAll(2*x*(x^2-x+1)^(-1))", //
        "(2*x)/(1-x+x^2)");
    check("ExpandAll((2+x)*(x^2-x+1)^(-1))", //
        "2/(1-x+x^2)+x/(1-x+x^2)");
    check("ExpandAll(2*(2*x^3-4*x+5)*x^3*(3*x^2+2)^(-1))", //
        "(10*x^3)/(2+3*x^2)+(-8*x^4)/(2+3*x^2)+(4*x^6)/(2+3*x^2)");
    check("ExpandAll((b+c)*((b+c)*(a)^(-1)+1))", //
        "b+b^2/a+c+(2*b*c)/a+c^2/a");
    check("ExpandAll((-2*x^3+4*x-5)*((-2*x^3+4*x-5)*(a)^(-1)-2*x))", //
        "25/a+10*x+(-40*x)/a-8*x^2+(16*x^2)/a+(20*x^3)/a+4*x^4+(-16*x^4)/a+(4*x^6)/a");
    check("ExpandAll((-(-2*x^3+4*x-5)*(-(-2*x^3+4*x-5)*(3*x^2+2)^(-1)-2*x)*(3*x^2+2)^(-1)+x^2-2))", //
        "-2+x^2+(-10*x)/(2+3*x^2)+(8*x^2)/(2+3*x^2)+(-4*x^4)/(2+3*x^2)+25/(4+12*x^2+9*x^4)+(-\n"
            + "40*x)/(4+12*x^2+9*x^4)+(16*x^2)/(4+12*x^2+9*x^4)+(20*x^3)/(4+12*x^2+9*x^4)+(-16*x^\n"
            + "4)/(4+12*x^2+9*x^4)+(4*x^6)/(4+12*x^2+9*x^4)");
    check("ExpandAll(Sqrt((1 + x)^2))", //
        "Sqrt(1+2*x+x^2)");

    check("ExpandAll((a + b) ^ 2 / (c + d)^2)", //
        "a^2/(c^2+2*c*d+d^2)+(2*a*b)/(c^2+2*c*d+d^2)+b^2/(c^2+2*c*d+d^2)");
    check("ExpandAll((a + Sin(x*(1 + y)))^2)", //
        "a^2+2*a*Sin(x+x*y)+Sin(x+x*y)^2");
    check("ExpandAll(((1 + x)*(1 + y))[x])", //
        "(1+x+y+x*y)[x]");
  }

  @Test
  public void testExpandAllTrig() {
    check("ExpandAll((a-b)^2/(Sin(2*x)+1),Trig->True)", //
        "a^2/(1+2*Cos(x)*Sin(x))+(-2*a*b)/(1+2*Cos(x)*Sin(x))+b^2/(1+2*Cos(x)*Sin(x))");
    check("ExpandAll((a+b)^2+Sin(x+y),Trig->True)", //
        "a^2+2*a*b+b^2+Cos(y)*Sin(x)+Cos(x)*Sin(y)");
  }

  @Test
  public void testExpandTrig001() {
    check("Expand(Sin(x+y),Trig->True)", //
        "Cos(y)*Sin(x)+Cos(x)*Sin(y)");
    check("ExpandAll(Sin(x+y),Trig->True)", //
        "Cos(y)*Sin(x)+Cos(x)*Sin(y)");
    check("Expand((a+b)^2+Sin(x+y),Trig->True)", //
        "a^2+2*a*b+b^2+Cos(y)*Sin(x)+Cos(x)*Sin(y)");
    // Expand does NOT expand inside Sin's argument algebraically
    check("Expand(Sin((a+b)^2), Trig->True)", //
        "Sin((a+b)^2)");
    // ExpandAll expand inside Sin's argument algebraically: *)
    check("ExpandAll(Sin((a+b)^2), Trig->True)", //
        "Cos(a*b)^2*Cos(b^2)*Sin(a^2)+2*Cos(a^2)*Cos(a*b)*Cos(b^2)*Sin(a*b)-Cos(b^2)*Sin(a^\n" //
            + "2)*Sin(a*b)^2+Cos(a^2)*Cos(a*b)^2*Sin(b^2)-2*Cos(a*b)*Sin(a^2)*Sin(a*b)*Sin(b^2)-Cos(a^\n" //
            + "2)*Sin(a*b)^2*Sin(b^2)");
  }

  @Test
  public void testExpandModulus001() {
    check("Expand((2x + 3y)^2, Modulus->5)", //
        "4*x^2+2*x*y+4*y^2");
    check("Expand((x+1)^5, Modulus->5)", //
        "1+x^5");

    check("Expand((1 + x)^10, Modulus->2)", //
        "1+x^2+x^8+x^10");
    // non prime modulus
    check("Expand((1+x)^10, Modulus->4)", //
        "1+2*x+x^2+2*x^4+2*x^6+x^8+2*x^9+x^10");
  }

  @Test
  public void testExpandAllModulus001() {
    // Same modulus behavior as Expand for flat polynomials
    check("ExpandAll((x+1)^5, Modulus->5)", //
        "1+x^5");
    check("ExpandAll((2*x+3*y)^2, Modulus->5)", //
        "4*x^2+2*x*y+4*y^2");

    // ExpandAll descends into subexpressions — the inner (a+b)^2 is expanded first,
    // then coefficients are reduced mod 2
    check("ExpandAll((a+b)^2 + Sin((a+b)^2), Modulus->2)", //
        "a^2+b^2+Sin(a^2+b^2)"); // a^2+2ab+b^2 reduced mod 2 -> a^2+b^2 for outer part; 2ab=0

    // Vanishing: (x+1)^2 mod 2 = x^2 + 1
    check("ExpandAll((x+1)^2, Modulus->2)", //
        "1+x^2");

    check("ExpandAll((2x + 3y)^2, Modulus->5)", //
        "4*x^2+2*x*y+4*y^2");
    check("ExpandAll((x+1)^5, Modulus->5)", //
        "1+x^5");

    check("ExpandAll((1 + x)^10, Modulus->2)", //
        "1+x^2+x^8+x^10");
    // non prime modulus
    check("ExpandAll((1+x)^10, Modulus->4)", //
        "1+2*x+x^2+2*x^4+2*x^6+x^8+2*x^9+x^10");


    check("ExpandAll(6*z/(2*x+3*y)^6, Modulus -> 4)", //
        "(2*z)/y^6");

    // numerator and denominator are expanded separately, the numerator isn't distributed over the
    // expanded denominator
    check("ExpandAll((1 + a)^6 / (x + y)^3, Modulus -> 3)", //
        "(1+2*a^3+a^6)/(x^3+y^3)");
    check("ExpandAll(z / (x + y)^3, Modulus -> 3)", //
        "z/(x^3+y^3)");
    check("ExpandAll((x + z)^2 / (x + y)^2, Modulus -> 3)", //
        "(x^2+2*x*z+z^2)/(x^2+2*x*y+y^2)");
    // a denominator which isn't a sum doesn't hold the numerator together
    check("ExpandAll((a + b) / c, Modulus -> 3)", //
        "a/c+b/c");
  }

  @Test
  public void testExpand001() {
    IAST ast = Times(x, x);
    IExpr temp = AlgebraUtil.expandAll(ast, null, false, false, false, EvalEngine.get());
    assertEquals(temp.toString(), "x^2");
  }

  @Test
  public void testExpand002() {
    IAST ast = Times(C1D2, x, x);
    IExpr temp = AlgebraUtil.expand(ast, null, false, false, true);
    assertEquals(temp.toString(), "x^2/2");
  }

  @Test
  public void testExpand003() {
    IAST ast = F.Power(Plus(x, y), C3);
    IExpr temp = AlgebraUtil.expandAll(ast, null, false, false, false, EvalEngine.get());
    assertEquals(temp.toString(), "x^3+y^3+3*x^2*y+3*x*y^2");
  }

  @Test
  public void testExpand004() {
    IAST ast = Plus(Sow(Power(a, 2)), C1);
    IExpr temp = AlgebraUtil.expandAll(ast, null, false, false, false, EvalEngine.get());
    if (temp.isNIL()) {
      temp = ast;
    }
    assertEquals(temp.toString(), "1+Sow(a^2)");
  }

  @Test
  public void testExpand005() {
    // x / y
    IAST ast = Times(x, Power(y, -1));
    IExpr temp = AlgebraUtil.expandAll(ast, null, true, false, false, EvalEngine.get());
    // because of sorting and flattening flags:
    assertEquals(temp, F.NIL);

    // temp = ExpandAll.expandAll((IAST)temp, null, true, false);
    // assertNull(temp);
  }

  @Test
  public void testExpand006() {
    // (3*x^2+2)^2
    IAST ast = F.Power(Plus(C2, Times(C3, Power(x, 2))), C2);
    IExpr temp = AlgebraUtil.expand(ast, null, true, false, true);
    if (temp == null) {
      temp = ast;
    }
    assertEquals(temp.toString(), "4+12*x^2+9*x^4");
  }

  @Test
  public void testExpand007() {
    // Sec(x)^2*Sin(x)^2
    IAST ast = Times(Power(Sec(x), C2), Power(Sin(x), 2));
    IExpr temp = AlgebraUtil.expand(ast, null, true, false, true);
    if (temp.isNIL()) {
      assertEquals(ast.toString(), "Sec(x)^2*Sin(x)^2");
      return;
    }
    assertEquals(temp.toString(), "Tan[x]^2");
  }

  @Test
  public void testExpandPerformance001() {
    // ExpandAll((a+b+2*c+x+y+3*z)^6)
    IAST ast = F.Power(Plus(a, b, F.Times(C2, c), x, y, F.Times(F.C3, z)), F.ZZ(6));
    IAST temp = (IAST) AlgebraUtil.expand(ast, null, false, false, false);
    EvalEngine engine = EvalEngine.get();
    temp = (IAST) engine.evaluate(temp);
    // number of terms
    assertEquals(temp.argSize(), 462);
    assertEquals(temp.get(462).toString(), "729*z^6");
  }

  @Test
  public void testExpandPerformance002() {
    // Expand((a+b+2*c+x+y+3*z)^12)
    IAST ast = F.Power(Plus(a, b, F.Times(C2, c), x, y, F.Times(F.C3, z)), F.ZZ(12));
    IAST temp = (IAST) AlgebraUtil.expand(ast, null, false, false, false);
    EvalEngine engine = EvalEngine.get();
    temp = (IAST) engine.evaluate(temp);
    // number of terms
    assertEquals(temp.argSize(), 6188);
    assertEquals(temp.get(6188).toString(), "531441*z^12");
    assertEquals(temp.get(462).toString(), "5544*a^5*b^6*y");
  }

  @Test
  public void testExpandPerformance003() {
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // about 1.1 s
      // ExpandAll((a+b+2*c+x+y+3*z)^24)
      IAST ast =
          F.Power(Plus(a, b, F.Times(C2, c), x, y, F.Times(F.C3, z)), F.ZZ(24));
      IAST temp = (IAST) AlgebraUtil.expandAll(ast, null, false, false, false, EvalEngine.get());
      EvalEngine engine = EvalEngine.get();
      temp = (IAST) engine.evaluate(temp);
      // number of terms
      assertEquals(temp.argSize(), 118755);
      assertEquals(temp.get(118755).toString(), "282429536481*z^24");
    }
  }

  @Test
  public void testExpandPerformance004() {
    // https://stackoverflow.com/q/70373472/24819
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // about 1.0 s
      String str =
          "k1 = -2*u2*u3*(2*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - 2*(-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)))*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(sqrt(3)*u2^2*(u1 - u2) + u2*u3*(2*u1 - 3*u2) + u3^3 - sqrt(3)*u3^2*(u1 - 3*u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2^2*(u1 - u2) - sqrt(3)*u2*u3*(2*u1 - 3*u2) - sqrt(3)*u3^3 - u3^2*(u1 - 3*u2))) - (-2*u2*u3*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2^2*(u1 - u2) - sqrt(3)*u2*u3*(2*u1 - 3*u2) - sqrt(3)*u3^3 - u3^2*(u1 - 3*u2)) - (u2^2 - u3^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(sqrt(3)*u2^2*(u1 - u2) + u2*u3*(2*u1 - 3*u2) + u3^3 - sqrt(3)*u3^2*(u1 - 3*u2)))*(-u1*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) + u3*(2*u1 - 2*u2)*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2))) + u3*(u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - (-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2))));\n"
              + "k2 = -(u2^2 - u3^2)*(2*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - 2*(-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)))*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(sqrt(3)*u2^2*(u1 - u2) + u2*u3*(2*u1 - 3*u2) + u3^3 - sqrt(3)*u3^2*(u1 - 3*u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2^2*(u1 - u2) - sqrt(3)*u2*u3*(2*u1 - 3*u2) - sqrt(3)*u3^3 - u3^2*(u1 - 3*u2))) - (-2*u2*u3*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2^2*(u1 - u2) - sqrt(3)*u2*u3*(2*u1 - 3*u2) - sqrt(3)*u3^3 - u3^2*(u1 - 3*u2)) - (u2^2 - u3^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(sqrt(3)*u2^2*(u1 - u2) + u2*u3*(2*u1 - 3*u2) + u3^3 - sqrt(3)*u3^2*(u1 - 3*u2)))*(u1*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) + u2*(u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - (-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2))) - (-u3^2 + (u1 - u2)^2)*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2))));\n"
              + "k3 = -u1*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) + u3*(2*u1 - 2*u2)*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2))) - u3*(u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - (-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)));\n"
              + "k4 = u1*u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - u2*(u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)) - (-u3^2 + (u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2))) - (-u3^2 + (u1 - u2)^2)*(-u1*u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2)*(u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) + u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(-sqrt(3)*u2*(u1 - u2)^2 - u3^3 - sqrt(3)*u3^2*(2*u1 - 3*u2) + u3*(u1 - 3*u2)*(u1 - u2)) - u1*u3^2*(-3*u2^2 + u3^2)*(u3^2 - 3*(u1 - u2)^2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))*(u2*(u1 - u2)^2 - sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2) + sqrt(3)*u3*(u1 - 3*u2)*(u1 - u2)));";
      check(str, //
          "");
      check("xp=Expand(k1*k3+k2*k4)", //
          "0");
    }
  }

  @Test
  public void testExpandPerformance005() {
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // about 0.2 s
      String str =
          "k1 = -2*u2*u3*(2*u3*(2*u1 - 2*u2)* ((-u2)*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) -  u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2* (u2*(u1 - u2)^2 - Sqrt(3)*u3^3));\n"
              + "k2 = -(u2^2 - u3^2)*(2* u3*(2*u1 - 2*u2)*(-u2*u3*(-u2^2 + 3*u3^2)*(u3^2 - 3*(u1 - u2)^2) - u3*(u1 - u2)*(-3*u2^2 + u3^2)*(3*u3^2 - (u1 - u2)^2))^2*(u2*(u1 - u2)^2 - Sqrt(3)*u3^3 + u3^2*(2*u1 - 3*u2)));";
      check(str, //
          "");
      check("xp=Expand(k1*k2)", //
          "2592*u1^18*u2^13*u3^7-36288*u1^17*u2^14*u3^7+235872*u1^16*u2^15*u3^7-943488*u1^\n"//
              + "15*u2^16*u3^7+2594592*u1^14*u2^17*u3^7-5189184*u1^13*u2^18*u3^7+7783776*u1^12*u2^\n"
              + "19*u3^7-8895744*u1^11*u2^20*u3^7+7783776*u1^10*u2^21*u3^7-5189184*u1^9*u2^22*u3^\n"
              + "7+2594592*u1^8*u2^23*u3^7-943488*u1^7*u2^24*u3^7+235872*u1^6*u2^25*u3^7-36288*u1^\n"
              + "5*u2^26*u3^7+2592*u1^4*u2^27*u3^7-6048*u1^18*u2^11*u3^9+62208*u1^17*u2^12*u3^9-\n"
              + "264384*u1^16*u2^13*u3^9+521856*u1^15*u2^14*u3^9-28512*u1^14*u2^15*u3^9-2623104*u1^\n"
              + "13*u2^16*u3^9+7755264*u1^12*u2^17*u3^9-13001472*u1^11*u2^18*u3^9+14797728*u1^10*u2^\n"
              + "19*u3^9-12013056*u1^9*u2^20*u3^9+7013952*u1^8*u2^21*u3^9-2892672*u1^7*u2^22*u3^9+\n"
              + "802656*u1^6*u2^23*u3^9-134784*u1^5*u2^24*u3^9+10368*u1^4*u2^25*u3^9-5184*Sqrt(3)*u1^\n"
              + "16*u2^12*u3^10+62208*Sqrt(3)*u1^15*u2^13*u3^10-342144*Sqrt(3)*u1^14*u2^14*u3^10+\n"
              + "1140480*Sqrt(3)*u1^13*u2^15*u3^10-2566080*Sqrt(3)*u1^12*u2^16*u3^10+4105728*Sqrt(\n"
              + "3)*u1^11*u2^17*u3^10-4790016*Sqrt(3)*u1^10*u2^18*u3^10+4105728*Sqrt(3)*u1^9*u2^\n"
              + "19*u3^10-2566080*Sqrt(3)*u1^8*u2^20*u3^10+1140480*Sqrt(3)*u1^7*u2^21*u3^10-\n"
              + "342144*Sqrt(3)*u1^6*u2^22*u3^10+62208*Sqrt(3)*u1^5*u2^23*u3^10-5184*Sqrt(3)*u1^4*u2^\n"
              + "24*u3^10+5184*u1^18*u2^9*u3^11-29376*u1^17*u2^10*u3^11-11232*u1^16*u2^11*u3^11+\n"
              + "587520*u1^15*u2^12*u3^11-2503872*u1^14*u2^13*u3^11+5821632*u1^13*u2^14*u3^11-\n"
              + "8862048*u1^12*u2^15*u3^11+9414144*u1^11*u2^16*u3^11-7179840*u1^10*u2^17*u3^11+\n"
              + "3996864*u1^9*u2^18*u3^11-1658016*u1^8*u2^19*u3^11+532224*u1^7*u2^20*u3^11-136512*u1^\n"
              + "6*u2^21*u3^11+25920*u1^5*u2^22*u3^11-2592*u1^4*u2^23*u3^11+12096*Sqrt(3)*u1^16*u2^\n"
              + "10*u3^12-95040*Sqrt(3)*u1^15*u2^11*u3^12+256608*Sqrt(3)*u1^14*u2^12*u3^12-\n"
              + "1853280*Sqrt(3)*u1^12*u2^14*u3^12+5816448*Sqrt(3)*u1^11*u2^15*u3^12-9979200*Sqrt(\n"
              + "3)*u1^10*u2^16*u3^12+11176704*Sqrt(3)*u1^9*u2^17*u3^12-8553600*Sqrt(3)*u1^8*u2^\n"
              + "18*u3^12+4466880*Sqrt(3)*u1^7*u2^19*u3^12-1530144*Sqrt(3)*u1^6*u2^20*u3^12+\n"
              + "311040*Sqrt(3)*u1^5*u2^21*u3^12-28512*Sqrt(3)*u1^4*u2^22*u3^12-2112*u1^18*u2^7*u3^\n"
              + "13+3072*u1^17*u2^8*u3^13+48000*u1^16*u2^9*u3^13-172032*u1^15*u2^10*u3^13-191904*u1^\n"
              + "14*u2^11*u3^13+2819136*u1^13*u2^12*u3^13-9724704*u1^12*u2^13*u3^13+20068608*u1^\n"
              + "11*u2^14*u3^13-28498560*u1^10*u2^15*u3^13+29020032*u1^9*u2^16*u3^13-21276864*u1^\n"
              + "8*u2^17*u3^13+10996992*u1^7*u2^18*u3^13-3807648*u1^6*u2^19*u3^13+793152*u1^5*u2^\n"
              + "20*u3^13-75168*u1^4*u2^21*u3^13-10368*Sqrt(3)*u1^16*u2^8*u3^14+25920*Sqrt(3)*u1^\n"
              + "15*u2^9*u3^14+192672*Sqrt(3)*u1^14*u2^10*u3^14-1147392*Sqrt(3)*u1^13*u2^11*u3^14+\n"
              + "2504736*Sqrt(3)*u1^12*u2^12*u3^14-2194560*Sqrt(3)*u1^11*u2^13*u3^14-1245888*Sqrt(\n"
              + "3)*u1^10*u2^14*u3^14+5550336*Sqrt(3)*u1^9*u2^15*u3^14-6896448*Sqrt(3)*u1^8*u2^16*u3^\n"
              + "14+4809024*Sqrt(3)*u1^7*u2^17*u3^14-2015712*Sqrt(3)*u1^6*u2^18*u3^14+476928*Sqrt(\n"
              + "3)*u1^5*u2^19*u3^14-49248*Sqrt(3)*u1^4*u2^20*u3^14+416*u1^18*u2^5*u3^15+192*u1^\n"
              + "17*u2^6*u3^15-10848*u1^16*u2^7*u3^15+3200*u1^15*u2^8*u3^15+234432*u1^14*u2^9*u3^\n"
              + "15-902016*u1^13*u2^10*u3^15+988544*u1^12*u2^11*u3^15+2220288*u1^11*u2^12*u3^15-\n"
              + "9715776*u1^10*u2^13*u3^15+16920576*u1^9*u2^14*u3^15-17591040*u1^8*u2^15*u3^15+\n"
              + "11695104*u1^7*u2^16*u3^15-4903200*u1^6*u2^17*u3^15+1187136*u1^5*u2^18*u3^15-\n"
              + "127008*u1^4*u2^19*u3^15+4224*Sqrt(3)*u1^16*u2^6*u3^16+12672*Sqrt(3)*u1^15*u2^7*u3^\n"
              + "16-104256*Sqrt(3)*u1^14*u2^8*u3^16-132864*Sqrt(3)*u1^13*u2^9*u3^16+1952064*Sqrt(\n"
              + "3)*u1^12*u2^10*u3^16-5807232*Sqrt(3)*u1^11*u2^11*u3^16+9292224*Sqrt(3)*u1^10*u2^\n"
              + "12*u3^16-9303552*Sqrt(3)*u1^9*u2^13*u3^16+6105024*Sqrt(3)*u1^8*u2^14*u3^16-\n"
              + "2640384*Sqrt(3)*u1^7*u2^15*u3^16+736128*Sqrt(3)*u1^6*u2^16*u3^16-124416*Sqrt(3)*u1^\n"
              + "5*u2^17*u3^16+10368*Sqrt(3)*u1^4*u2^18*u3^16-32*u1^18*u2^3*u3^17+256*u1^17*u2^4*u3^\n"
              + "17+3392*u1^16*u2^5*u3^17+9856*u1^15*u2^6*u3^17-100000*u1^14*u2^7*u3^17-115712*u1^\n"
              + "13*u2^8*u3^17+2066752*u1^12*u2^9*u3^17-6664704*u1^11*u2^10*u3^17+11463360*u1^10*u2^\n"
              + "11*u3^17-12286080*u1^9*u2^12*u3^17+8569152*u1^8*u2^13*u3^17-3870720*u1^7*u2^14*u3^\n"
              + "17+1080000*u1^6*u2^15*u3^17-165888*u1^5*u2^16*u3^17+10368*u1^4*u2^17*u3^17-832*Sqrt(\n"
              + "3)*u1^16*u2^4*u3^18-6272*Sqrt(3)*u1^15*u2^5*u3^18-6720*Sqrt(3)*u1^14*u2^6*u3^18+\n"
              + "133888*Sqrt(3)*u1^13*u2^7*u3^18+16256*Sqrt(3)*u1^12*u2^8*u3^18-1832832*Sqrt(3)*u1^\n"
              + "11*u2^9*u3^18+6104640*Sqrt(3)*u1^10*u2^10*u3^18-10679040*Sqrt(3)*u1^9*u2^11*u3^\n"
              + "18+11859264*Sqrt(3)*u1^8*u2^12*u3^18-8722944*Sqrt(3)*u1^7*u2^13*u3^18+4150656*Sqrt(\n"
              + "3)*u1^6*u2^14*u3^18-1161216*Sqrt(3)*u1^5*u2^15*u3^18+145152*Sqrt(3)*u1^4*u2^16*u3^\n"
              + "18-64*u1^17*u2^2*u3^19-800*u1^16*u2^3*u3^19-7680*u1^15*u2^4*u3^19-13760*u1^14*u2^\n"
              + "5*u3^19+160448*u1^13*u2^6*u3^19+142368*u1^12*u2^7*u3^19-2706432*u1^11*u2^8*u3^19+\n"
              + "8589696*u1^10*u2^9*u3^19-15178752*u1^9*u2^10*u3^19+17456256*u1^8*u2^11*u3^19-\n"
              + "13443840*u1^7*u2^12*u3^19+6708096*u1^6*u2^13*u3^19-1959552*u1^5*u2^14*u3^19+\n"
              + "254016*u1^4*u2^15*u3^19+64*Sqrt(3)*u1^16*u2^2*u3^20+448*Sqrt(3)*u1^15*u2^3*u3^20+\n"
              + "3296*Sqrt(3)*u1^14*u2^4*u3^20+2560*Sqrt(3)*u1^13*u2^5*u3^20-50144*Sqrt(3)*u1^12*u2^\n"
              + "6*u3^20+11136*Sqrt(3)*u1^11*u2^7*u3^20+573504*Sqrt(3)*u1^10*u2^8*u3^20-2156544*Sqrt(\n"
              + "3)*u1^9*u2^9*u3^20+4121280*Sqrt(3)*u1^8*u2^10*u3^20-4669056*Sqrt(3)*u1^7*u2^11*u3^\n"
              + "20+3143232*Sqrt(3)*u1^6*u2^12*u3^20-1161216*Sqrt(3)*u1^5*u2^13*u3^20+181440*Sqrt(\n"
              + "3)*u1^4*u2^14*u3^20+768*u1^15*u2^2*u3^21+9120*u1^14*u2^3*u3^21+34368*u1^13*u2^4*u3^\n"
              + "21-106656*u1^12*u2^5*u3^21-427776*u1^11*u2^6*u3^21+2136960*u1^10*u2^7*u3^21-\n"
              + "4482432*u1^9*u2^8*u3^21+6343488*u1^8*u2^9*u3^21-6448896*u1^7*u2^10*u3^21+4335552*u1^\n"
              + "6*u2^11*u3^21-1669248*u1^5*u2^12*u3^21+274752*u1^4*u2^13*u3^21+64*Sqrt(3)*u1^15*u2*u3^\n"
              + "22+544*Sqrt(3)*u1^14*u2^2*u3^22+4096*Sqrt(3)*u1^13*u2^3*u3^22+4128*Sqrt(3)*u1^12*u2^\n"
              + "4*u3^22-81792*Sqrt(3)*u1^11*u2^5*u3^22-91200*Sqrt(3)*u1^10*u2^6*u3^22+1057536*Sqrt(\n"
              + "3)*u1^9*u2^7*u3^22-2082240*Sqrt(3)*u1^8*u2^8*u3^22+1779840*Sqrt(3)*u1^7*u2^9*u3^\n"
              + "22-627264*Sqrt(3)*u1^6*u2^10*u3^22+36288*Sqrt(3)*u1^4*u2^12*u3^22-96*u1^14*u2*u3^\n"
              + "23-5568*u1^13*u2^2*u3^23-44448*u1^12*u2^3*u3^23-32256*u1^11*u2^4*u3^23+527328*u1^\n"
              + "10*u2^5*u3^23-492480*u1^9*u2^6*u3^23-783648*u1^8*u2^7*u3^23+1579392*u1^7*u2^8*u3^\n"
              + "23-895968*u1^6*u2^9*u3^23+119232*u1^5*u2^10*u3^23+28512*u1^4*u2^11*u3^23-768*Sqrt(\n"
              + "3)*u1^13*u2*u3^24-7680*Sqrt(3)*u1^12*u2^2*u3^24-20352*Sqrt(3)*u1^11*u2^3*u3^24+\n"
              + "113472*Sqrt(3)*u1^10*u2^4*u3^24+290304*Sqrt(3)*u1^9*u2^5*u3^24-1660608*Sqrt(3)*u1^\n"
              + "8*u2^6*u3^24+2709504*Sqrt(3)*u1^7*u2^7*u3^24-2097792*Sqrt(3)*u1^6*u2^8*u3^24+\n"
              + "787968*Sqrt(3)*u1^5*u2^9*u3^24-114048*Sqrt(3)*u1^4*u2^10*u3^24+1152*u1^12*u2*u3^\n"
              + "25+25344*u1^11*u2^2*u3^25+100512*u1^10*u2^3*u3^25-238464*u1^9*u2^4*u3^25-660096*u1^\n"
              + "8*u2^5*u3^25+2173824*u1^7*u2^6*u3^25-2242080*u1^6*u2^7*u3^25+1005696*u1^5*u2^8*u3^\n"
              + "25-165888*u1^4*u2^9*u3^25+3456*Sqrt(3)*u1^11*u2*u3^26+22464*Sqrt(3)*u1^10*u2^2*u3^\n"
              + "26-34560*Sqrt(3)*u1^9*u2^3*u3^26-314496*Sqrt(3)*u1^8*u2^4*u3^26+988416*Sqrt(3)*u1^\n"
              + "7*u2^5*u3^26-1147392*Sqrt(3)*u1^6*u2^6*u3^26+601344*Sqrt(3)*u1^5*u2^7*u3^26-\n"
              + "119232*Sqrt(3)*u1^4*u2^8*u3^26-5184*u1^10*u2*u3^27-57024*u1^9*u2^2*u3^27-18144*u1^\n"
              + "8*u2^3*u3^27+580608*u1^7*u2^4*u3^27-1000512*u1^6*u2^5*u3^27+648000*u1^5*u2^6*u3^\n"
              + "27-147744*u1^4*u2^7*u3^27-6912*Sqrt(3)*u1^9*u2*u3^28-12096*Sqrt(3)*u1^8*u2^2*u3^\n"
              + "28+133056*Sqrt(3)*u1^7*u2^3*u3^28-251424*Sqrt(3)*u1^6*u2^4*u3^28+186624*Sqrt(3)*u1^\n"
              + "5*u2^5*u3^28-49248*Sqrt(3)*u1^4*u2^6*u3^28+10368*u1^8*u2*u3^29+41472*u1^7*u2^2*u3^\n"
              + "29-168480*u1^6*u2^3*u3^29+171072*u1^5*u2^4*u3^29-54432*u1^4*u2^5*u3^29+5184*Sqrt(\n"
              + "3)*u1^7*u2*u3^30-18144*Sqrt(3)*u1^6*u2^2*u3^30+20736*Sqrt(3)*u1^5*u2^3*u3^30-\n"
              + "7776*Sqrt(3)*u1^4*u2^4*u3^30-7776*u1^6*u2*u3^31+15552*u1^5*u2^2*u3^31-7776*u1^4*u2^\n"
              + "3*u3^31");
    }
  }

  @Test
  public void testExpandPerformance006() {
    String str = "k1 = (3*u3^2 - (u1 - u2)^2)^2 ;";
    check(str, //
        "");
    check("xp=Expand(k1 )", //
        "u1^4-4*u1^3*u2+6*u1^2*u2^2-4*u1*u2^3+u2^4-6*u1^2*u3^2+12*u1*u2*u3^2-6*u2^2*u3^2+\n"
            + "9*u3^4");
  }

  /**
   * Squaring a polynomial of 816 terms. Only the number of terms of the result is checked - writing
   * out all 6272 of them would say no more than their count does.
   */
  @Test
  public void testExpandPerformance007() {
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // about 0.6 s
      check("test = (x + y + z + w)^15;Length(Expand(test*(test+w)))", //
          "6272");
    }
  }

  @Test
  public void testExpandPattern() {
    check("FullForm(Hold((a(1) + a(2))(x(1) + x(2))^2))", //
        "Hold(Times(Plus(a(1), a(2)), Power(Plus(x(1), x(2)), 2)))");
    check("FullForm(Hold((a(1) + a(2))*(x(1) + x(2))^2))", //
        "Hold(Times(Plus(a(1), a(2)), Power(Plus(x(1), x(2)), 2)))");
    check("Expand((a(1) + a(2))*(x(1) + x(2))^2, x(_))", //
        "(a(1)+a(2))*x(1)^2+2*(a(1)+a(2))*x(1)*x(2)+(a(1)+a(2))*x(2)^2");
  }

  // @Test
  // public void testExpandDenominator() {
  // check("ExpandDenominator((x+y)*(x-y)/((x+1)*y))", //
  // "((x-y)*(x+y))/(y+x*y)");
  // check("ExpandDenominator((x - 1) (x - 2)/((x - 3) (x - 4)))", //
  // "((-2+x)*(-1+x))/(12-7*x+x^2)");
  // check("ExpandDenominator(1/(x + 1) + 2/(x + 1)^2 + 3/(x + 1)^3)", //
  // "1/(1+x)+2/(1+2*x+x^2)+3/(1+3*x+3*x^2+x^3)");
  // check("ExpandDenominator(x == c/(a + b)^2 && y >= c/(a - b)^2)", //
  // "x==c/(a^2+2*a*b+b^2)&&y>=c/(a^2-2*a*b+b^2)");
  // }
  //
  // @Test
  // public void testExpandNumerator() {
  // check("ExpandNumerator((x+y)*(x-y)/((x+1)*y))", //
  // "(x^2-y^2)/((1+x)*y)");
  // check("ExpandNumerator((x - 1) (x - 2)/((x - 3) (x - 4)))", //
  // "(2-3*x+x^2)/((-4+x)*(-3+x))");
  // check("ExpandNumerator((a + b)^2/x + (c + d) (c - d)/y)", //
  // "(a^2+2*a*b+b^2)/x+(c^2-d^2)/y");
  // check("ExpandNumerator(x == (a + b)^2/c && y >= (a - b)^2/c)", //
  // "x==(a^2+2*a*b+b^2)/c&&y>=(a^2-2*a*b+b^2)/c");
  // }

  @Test
  public void testRationalFunction001() {
    check("PolynomialQ(x^2*(a+b*x^3)^16,x)", //
        "True");
  }


  /**
   * A product of two polynomials of degree 2 and 2456 which collapses to three terms. Slow enough
   * that it only runs when {@link Config#EXPENSIVE_JUNIT_TESTS} is switched on - about 3.3 s.
   */
  @Test
  public void testExpandPerformance008() {
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      // the nested Plus of the second factor is deeper than the default recursion limit of the
      // test engine
      evaluator.getEvalEngine().setRecursionLimit(4096);
      check(
          "Expand((1+x+x^2)*(1-x+x^3-x^4+x^6-x^7+x^9-x^10+x^12-x^13+x^15-x^16+x^18-x^19+x^21-x^22+x^24-" //
              + "x^25+x^27-x^28+x^30-x^31+x^33-x^34+x^36-x^37+x^39-x^40+x^42-x^43+x^45-x^46+x^48-x^49+x^51-x^" //
              + "52+x^54-x^55+x^57-x^58+x^60-x^61+x^63-x^64+x^66-x^67+x^69-x^70+x^72-x^73+x^75-x^76+x^78-x^79" //
              + "+x^81-x^82+x^84-x^85+x^87-x^88+x^90-x^91+x^93-x^94+x^96-x^97+x^99-x^100+x^102-x^103+x^105-x^" //
              + "106+x^108-x^109+x^111-x^112+x^114-x^115+x^117-x^118+x^120-x^121+x^123-x^124+x^126-x^127+x^12" //
              + "9-x^130+x^132-x^133+x^135-x^136+x^138-x^139+x^141-x^142+x^144-x^145+x^147-x^148+x^150-x^151+" //
              + "x^153-x^154+x^156-x^157+x^159-x^160+x^162-x^163+x^165-x^166+x^168-x^169+x^171-x^172+x^174-x^" //
              + "175+x^177-x^178+x^180-x^181+x^183-x^184+x^186-x^187+x^189-x^190+x^192-x^193+x^195-x^196+x^19" //
              + "8-x^199+x^201-x^202+x^204-x^205+x^207-x^208+x^210-x^211+x^213-x^214+x^216-x^217+x^219-x^220+" //
              + "x^222-x^223+x^225-x^226+x^228-x^229+x^231-x^232+x^234-x^235+x^237-x^238+x^240-x^241+x^243-x^" //
              + "244+x^246-x^247+x^249-x^250+x^252-x^253+x^255-x^256+x^258-x^259+x^261-x^262+x^264-x^265+x^26" //
              + "7-x^268+x^270-x^271+x^273-x^274+x^276-x^277+x^279-x^280+x^282-x^283+x^285-x^286+x^288-x^289+" //
              + "x^291-x^292+x^294-x^295+x^297-x^298+x^300-x^301+x^303-x^304+x^306-x^307+x^309-x^310+x^312-x^" //
              + "313+x^315-x^316+x^318-x^319+x^321-x^322+x^324-x^325+x^327-x^328+x^330-x^331+x^333-x^334+x^33" //
              + "6-x^337+x^339-x^340+x^342-x^343+x^345-x^346+x^348-x^349+x^351-x^352+x^354-x^355+x^357-x^358+" //
              + "x^360-x^361+x^363-x^364+x^366-x^367+x^369-x^370+x^372-x^373+x^375-x^376+x^378-x^379+x^381-x^" //
              + "382+x^384-x^385+x^387-x^388+x^390-x^391+x^393-x^394+x^396-x^397+x^399-x^400+x^402-x^403+x^40" //
              + "5-x^406+x^408-x^409+x^411-x^412+x^414-x^415+x^417-x^418+x^420-x^421+x^423-x^424+x^426-x^427+" //
              + "x^429-x^430+x^432-x^433+x^435-x^436+x^438-x^439+x^441-x^442+x^444-x^445+x^447-x^448+x^450-x^" //
              + "451+x^453-x^454+x^456-x^457+x^459-x^460+x^462-x^463+x^465-x^466+x^468-x^469+x^471-x^472+x^47" //
              + "4-x^475+x^477-x^478+x^480-x^481+x^483-x^484+x^486-x^487+x^489-x^490+x^492-x^493+x^495-x^496+" //
              + "x^498-x^499+x^501-x^502+x^504-x^505+x^507-x^508+x^510-x^511+x^513-x^514+x^516-x^517+x^519-x^" //
              + "520+x^522-x^523+x^525-x^526+x^528-x^529+x^531-x^532+x^534-x^535+x^537-x^538+x^540-x^541+x^54" //
              + "3-x^544+x^546-x^547+x^549-x^550+x^552-x^553+x^555-x^556+x^558-x^559+x^561-x^562+x^564-x^565+" //
              + "x^567-x^568+x^570-x^571+x^573-x^574+x^576-x^577+x^579-x^580+x^582-x^583+x^585-x^586+x^588-x^" //
              + "589+x^591-x^592+x^594-x^595+x^597-x^598+x^600-x^601+x^603-x^604+x^606-x^607+x^609-x^610+x^61" //
              + "2-x^613+x^615-x^616+x^618-x^619+x^621-x^622+x^624-x^625+x^627-x^628+x^630-x^631+x^633-x^634+" //
              + "x^636-x^637+x^639-x^640+x^642-x^643+x^645-x^646+x^648-x^649+x^651-x^652+x^654-x^655+x^657-x^" //
              + "658+x^660-x^661+x^663-x^664+x^666-x^667+x^669-x^670+x^672-x^673+x^675-x^676+x^678-x^679+x^68" //
              + "1-x^682+x^684-x^685+x^687-x^688+x^690-x^691+x^693-x^694+x^696-x^697+x^699-x^700+x^702-x^703+" //
              + "x^705-x^706+x^708-x^709+x^711-x^712+x^714-x^715+x^717-x^718+x^720-x^721+x^723-x^724+x^726-x^" //
              + "727+x^729-x^730+x^732-x^733+x^735-x^736+x^738-x^739+x^741-x^742+x^744-x^745+x^747-x^748+x^75" //
              + "0-x^751+x^753-x^754+x^756-x^757+x^759-x^760+x^762-x^763+x^765-x^766+x^768-x^769+x^771-x^772+" //
              + "x^774-x^775+x^777-x^778+x^780-x^781+x^783-x^784+x^786-x^787+x^789-x^790+x^792-x^793+x^795-x^" //
              + "796+x^798-x^799+x^801-x^802+x^804-x^805+x^807-x^808+x^810-x^811+x^813-x^814+x^816-x^817+x^81" //
              + "9-x^820+x^822-x^823+x^825-x^826+x^828-x^829+x^831-x^832+x^834-x^835+x^837-x^838+x^840-x^841+" //
              + "x^843-x^844+x^846-x^847+x^849-x^850+x^852-x^853+x^855-x^856+x^858-x^859+x^861-x^862+x^864-x^" //
              + "865+x^867-x^868+x^870-x^871+x^873-x^874+x^876-x^877+x^879-x^880+x^882-x^883+x^885-x^886+x^88" //
              + "8-x^889+x^891-x^892+x^894-x^895+x^897-x^898+x^900-x^901+x^903-x^904+x^906-x^907+x^909-x^910+" //
              + "x^912-x^913+x^915-x^916+x^918-x^919+x^921-x^922+x^924-x^925+x^927-x^928+x^930-x^931+x^933-x^" //
              + "934+x^936-x^937+x^939-x^940+x^942-x^943+x^945-x^946+x^948-x^949+x^951-x^952+x^954-x^955+x^95" //
              + "7-x^958+x^960-x^961+x^963-x^964+x^966-x^967+x^969-x^970+x^972-x^973+x^975-x^976+x^978-x^979+" //
              + "x^981-x^982+x^984-x^985+x^987-x^988+x^990-x^991+x^993-x^994+x^996-x^997+x^999-x^1000+x^1002-" //
              + "x^1003+x^1005-x^1006+x^1008-x^1009+x^1011-x^1012+x^1014-x^1015+x^1017-x^1018+x^1020-x^1021+x" //
              + "^1023-x^1024+x^1026-x^1027+x^1029-x^1030+x^1032-x^1033+x^1035-x^1036+x^1038-x^1039+x^1041-x^" //
              + "1042+x^1044-x^1045+x^1047-x^1048+x^1050-x^1051+x^1053-x^1054+x^1056-x^1057+x^1059-x^1060+x^1" //
              + "062-x^1063+x^1065-x^1066+x^1068-x^1069+x^1071-x^1072+x^1074-x^1075+x^1077-x^1078+x^1080-x^10" //
              + "81+x^1083-x^1084+x^1086-x^1087+x^1089-x^1090+x^1092-x^1093+x^1095-x^1096+x^1098-x^1099+x^110" //
              + "1-x^1102+x^1104-x^1105+x^1107-x^1108+x^1110-x^1111+x^1113-x^1114+x^1116-x^1117+x^1119-x^1120" //
              + "+x^1122-x^1123+x^1125-x^1126+x^1128-x^1129+x^1131-x^1132+x^1134-x^1135+x^1137-x^1138+x^1140-" //
              + "x^1141+x^1143-x^1144+x^1146-x^1147+x^1149-x^1150+x^1152-x^1153+x^1155-x^1156+x^1158-x^1159+x" //
              + "^1161-x^1162+x^1164-x^1165+x^1167-x^1168+x^1170-x^1171+x^1173-x^1174+x^1176-x^1177+x^1179-x^" //
              + "1180+x^1182-x^1183+x^1185-x^1186+x^1188-x^1189+x^1191-x^1192+x^1194-x^1195+x^1197-x^1198+x^1" //
              + "200-x^1201+x^1203-x^1204+x^1206-x^1207+x^1209-x^1210+x^1212-x^1213+x^1215-x^1216+x^1218-x^12" //
              + "19+x^1221-x^1222+x^1224-x^1225+x^1227-x^1228+x^1229-x^1231+x^1232-x^1234+x^1235-x^1237+x^123" //
              + "8-x^1240+x^1241-x^1243+x^1244-x^1246+x^1247-x^1249+x^1250-x^1252+x^1253-x^1255+x^1256-x^1258" //
              + "+x^1259-x^1261+x^1262-x^1264+x^1265-x^1267+x^1268-x^1270+x^1271-x^1273+x^1274-x^1276+x^1277-" //
              + "x^1279+x^1280-x^1282+x^1283-x^1285+x^1286-x^1288+x^1289-x^1291+x^1292-x^1294+x^1295-x^1297+x" //
              + "^1298-x^1300+x^1301-x^1303+x^1304-x^1306+x^1307-x^1309+x^1310-x^1312+x^1313-x^1315+x^1316-x^" //
              + "1318+x^1319-x^1321+x^1322-x^1324+x^1325-x^1327+x^1328-x^1330+x^1331-x^1333+x^1334-x^1336+x^1" //
              + "337-x^1339+x^1340-x^1342+x^1343-x^1345+x^1346-x^1348+x^1349-x^1351+x^1352-x^1354+x^1355-x^13" //
              + "57+x^1358-x^1360+x^1361-x^1363+x^1364-x^1366+x^1367-x^1369+x^1370-x^1372+x^1373-x^1375+x^137" //
              + "6-x^1378+x^1379-x^1381+x^1382-x^1384+x^1385-x^1387+x^1388-x^1390+x^1391-x^1393+x^1394-x^1396" //
              + "+x^1397-x^1399+x^1400-x^1402+x^1403-x^1405+x^1406-x^1408+x^1409-x^1411+x^1412-x^1414+x^1415-" //
              + "x^1417+x^1418-x^1420+x^1421-x^1423+x^1424-x^1426+x^1427-x^1429+x^1430-x^1432+x^1433-x^1435+x" //
              + "^1436-x^1438+x^1439-x^1441+x^1442-x^1444+x^1445-x^1447+x^1448-x^1450+x^1451-x^1453+x^1454-x^" //
              + "1456+x^1457-x^1459+x^1460-x^1462+x^1463-x^1465+x^1466-x^1468+x^1469-x^1471+x^1472-x^1474+x^1" //
              + "475-x^1477+x^1478-x^1480+x^1481-x^1483+x^1484-x^1486+x^1487-x^1489+x^1490-x^1492+x^1493-x^14" //
              + "95+x^1496-x^1498+x^1499-x^1501+x^1502-x^1504+x^1505-x^1507+x^1508-x^1510+x^1511-x^1513+x^151" //
              + "4-x^1516+x^1517-x^1519+x^1520-x^1522+x^1523-x^1525+x^1526-x^1528+x^1529-x^1531+x^1532-x^1534" //
              + "+x^1535-x^1537+x^1538-x^1540+x^1541-x^1543+x^1544-x^1546+x^1547-x^1549+x^1550-x^1552+x^1553-" //
              + "x^1555+x^1556-x^1558+x^1559-x^1561+x^1562-x^1564+x^1565-x^1567+x^1568-x^1570+x^1571-x^1573+x" //
              + "^1574-x^1576+x^1577-x^1579+x^1580-x^1582+x^1583-x^1585+x^1586-x^1588+x^1589-x^1591+x^1592-x^" //
              + "1594+x^1595-x^1597+x^1598-x^1600+x^1601-x^1603+x^1604-x^1606+x^1607-x^1609+x^1610-x^1612+x^1" //
              + "613-x^1615+x^1616-x^1618+x^1619-x^1621+x^1622-x^1624+x^1625-x^1627+x^1628-x^1630+x^1631-x^16" //
              + "33+x^1634-x^1636+x^1637-x^1639+x^1640-x^1642+x^1643-x^1645+x^1646-x^1648+x^1649-x^1651+x^165" //
              + "2-x^1654+x^1655-x^1657+x^1658-x^1660+x^1661-x^1663+x^1664-x^1666+x^1667-x^1669+x^1670-x^1672" //
              + "+x^1673-x^1675+x^1676-x^1678+x^1679-x^1681+x^1682-x^1684+x^1685-x^1687+x^1688-x^1690+x^1691-" //
              + "x^1693+x^1694-x^1696+x^1697-x^1699+x^1700-x^1702+x^1703-x^1705+x^1706-x^1708+x^1709-x^1711+x" //
              + "^1712-x^1714+x^1715-x^1717+x^1718-x^1720+x^1721-x^1723+x^1724-x^1726+x^1727-x^1729+x^1730-x^" //
              + "1732+x^1733-x^1735+x^1736-x^1738+x^1739-x^1741+x^1742-x^1744+x^1745-x^1747+x^1748-x^1750+x^1" //
              + "751-x^1753+x^1754-x^1756+x^1757-x^1759+x^1760-x^1762+x^1763-x^1765+x^1766-x^1768+x^1769-x^17" //
              + "71+x^1772-x^1774+x^1775-x^1777+x^1778-x^1780+x^1781-x^1783+x^1784-x^1786+x^1787-x^1789+x^179" //
              + "0-x^1792+x^1793-x^1795+x^1796-x^1798+x^1799-x^1801+x^1802-x^1804+x^1805-x^1807+x^1808-x^1810" //
              + "+x^1811-x^1813+x^1814-x^1816+x^1817-x^1819+x^1820-x^1822+x^1823-x^1825+x^1826-x^1828+x^1829-" //
              + "x^1831+x^1832-x^1834+x^1835-x^1837+x^1838-x^1840+x^1841-x^1843+x^1844-x^1846+x^1847-x^1849+x" //
              + "^1850-x^1852+x^1853-x^1855+x^1856-x^1858+x^1859-x^1861+x^1862-x^1864+x^1865-x^1867+x^1868-x^" //
              + "1870+x^1871-x^1873+x^1874-x^1876+x^1877-x^1879+x^1880-x^1882+x^1883-x^1885+x^1886-x^1888+x^1" //
              + "889-x^1891+x^1892-x^1894+x^1895-x^1897+x^1898-x^1900+x^1901-x^1903+x^1904-x^1906+x^1907-x^19" //
              + "09+x^1910-x^1912+x^1913-x^1915+x^1916-x^1918+x^1919-x^1921+x^1922-x^1924+x^1925-x^1927+x^192" //
              + "8-x^1930+x^1931-x^1933+x^1934-x^1936+x^1937-x^1939+x^1940-x^1942+x^1943-x^1945+x^1946-x^1948" //
              + "+x^1949-x^1951+x^1952-x^1954+x^1955-x^1957+x^1958-x^1960+x^1961-x^1963+x^1964-x^1966+x^1967-" //
              + "x^1969+x^1970-x^1972+x^1973-x^1975+x^1976-x^1978+x^1979-x^1981+x^1982-x^1984+x^1985-x^1987+x" //
              + "^1988-x^1990+x^1991-x^1993+x^1994-x^1996+x^1997-x^1999+x^2000-x^2002+x^2003-x^2005+x^2006-x^" //
              + "2008+x^2009-x^2011+x^2012-x^2014+x^2015-x^2017+x^2018-x^2020+x^2021-x^2023+x^2024-x^2026+x^2" //
              + "027-x^2029+x^2030-x^2032+x^2033-x^2035+x^2036-x^2038+x^2039-x^2041+x^2042-x^2044+x^2045-x^20" //
              + "47+x^2048-x^2050+x^2051-x^2053+x^2054-x^2056+x^2057-x^2059+x^2060-x^2062+x^2063-x^2065+x^206" //
              + "6-x^2068+x^2069-x^2071+x^2072-x^2074+x^2075-x^2077+x^2078-x^2080+x^2081-x^2083+x^2084-x^2086" //
              + "+x^2087-x^2089+x^2090-x^2092+x^2093-x^2095+x^2096-x^2098+x^2099-x^2101+x^2102-x^2104+x^2105-" //
              + "x^2107+x^2108-x^2110+x^2111-x^2113+x^2114-x^2116+x^2117-x^2119+x^2120-x^2122+x^2123-x^2125+x" //
              + "^2126-x^2128+x^2129-x^2131+x^2132-x^2134+x^2135-x^2137+x^2138-x^2140+x^2141-x^2143+x^2144-x^" //
              + "2146+x^2147-x^2149+x^2150-x^2152+x^2153-x^2155+x^2156-x^2158+x^2159-x^2161+x^2162-x^2164+x^2" //
              + "165-x^2167+x^2168-x^2170+x^2171-x^2173+x^2174-x^2176+x^2177-x^2179+x^2180-x^2182+x^2183-x^21" //
              + "85+x^2186-x^2188+x^2189-x^2191+x^2192-x^2194+x^2195-x^2197+x^2198-x^2200+x^2201-x^2203+x^220" //
              + "4-x^2206+x^2207-x^2209+x^2210-x^2212+x^2213-x^2215+x^2216-x^2218+x^2219-x^2221+x^2222-x^2224" //
              + "+x^2225-x^2227+x^2228-x^2230+x^2231-x^2233+x^2234-x^2236+x^2237-x^2239+x^2240-x^2242+x^2243-" //
              + "x^2245+x^2246-x^2248+x^2249-x^2251+x^2252-x^2254+x^2255-x^2257+x^2258-x^2260+x^2261-x^2263+x" //
              + "^2264-x^2266+x^2267-x^2269+x^2270-x^2272+x^2273-x^2275+x^2276-x^2278+x^2279-x^2281+x^2282-x^" //
              + "2284+x^2285-x^2287+x^2288-x^2290+x^2291-x^2293+x^2294-x^2296+x^2297-x^2299+x^2300-x^2302+x^2" //
              + "303-x^2305+x^2306-x^2308+x^2309-x^2311+x^2312-x^2314+x^2315-x^2317+x^2318-x^2320+x^2321-x^23" //
              + "23+x^2324-x^2326+x^2327-x^2329+x^2330-x^2332+x^2333-x^2335+x^2336-x^2338+x^2339-x^2341+x^234" //
              + "2-x^2344+x^2345-x^2347+x^2348-x^2350+x^2351-x^2353+x^2354-x^2356+x^2357-x^2359+x^2360-x^2362" //
              + "+x^2363-x^2365+x^2366-x^2368+x^2369-x^2371+x^2372-x^2374+x^2375-x^2377+x^2378-x^2380+x^2381-" //
              + "x^2383+x^2384-x^2386+x^2387-x^2389+x^2390-x^2392+x^2393-x^2395+x^2396-x^2398+x^2399-x^2401+x" //
              + "^2402-x^2404+x^2405-x^2407+x^2408-x^2410+x^2411-x^2413+x^2414-x^2416+x^2417-x^2419+x^2420-x^" //
              + "2422+x^2423-x^2425+x^2426-x^2428+x^2429-x^2431+x^2432-x^2434+x^2435-x^2437+x^2438-x^2440+x^2" //
              + "441-x^2443+x^2444-x^2446+x^2447-x^2449+x^2450-x^2452+x^2453-x^2455+x^2456))" //
          , "1+x^1229+x^2458");
    }
  }

  /** The value of {@link Config#MAX_AST_SIZE} before {@link #setUp()} raised it. */
  private int maxASTSizeBefore;

  @Override
  public void setUp() {
    super.setUp();
    maxASTSizeBefore = Config.MAX_AST_SIZE;
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    }
  }

  /**
   * Restore {@link Config#MAX_AST_SIZE}. It is a global setting, so a test class which raises it
   * has to put it back - otherwise the limit stays lifted for every test class which runs after
   * this one in the same JVM and doesn't set it itself.
   */
  @AfterEach
  public void tearDown() {
    Config.MAX_AST_SIZE = maxASTSizeBefore;
  }
}
