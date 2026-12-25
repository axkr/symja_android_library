package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Nested polynomials, encoded byte arrays, the length of a complete input and tautologies. */
public class HornerFormAndEncodingTest extends ExprEvaluatorTestCase {

  @Test
  public void testHornerForm() {
    check("HornerForm((3+2*x)/(x^2-5*x+7),x)", //
        "(3+2*x)/(7+(-5+x)*x)");
    check("HornerForm(x^2*y+3*x*y^2+4,{y,x})", //
        "4+y*(x^2+3*x*y)");
    check("HornerForm(Sqrt(z)+4*z)", //
        "(1+4*Sqrt(z))*Sqrt(z)");
    check("HornerForm(x^(-2)+5/x+2,x)", //
        "(1+x*(5+2*x))/x^2");
    check("HornerForm(-7/(z^2+4),z)", //
        "-7/(4+z^2)");
    check("{HornerForm(x^n+1,x),HornerForm({1+x})}", //
        "{HornerForm(1+x^n,x),HornerForm({1+x})}");
    // no variable at all
    check("HornerForm(1+x,3)", //
        "1+x");
  }

  @Test
  public void testEncodings() {
    check("BaseEncode(StringToByteArray(\"Horner\"),\"Base16\")", //
        "486F726E6572");
    check("BaseEncode(StringToByteArray(\"Horner\"),\"Base32\")", //
        "JBXXE3TFOI======");
    check("ByteArrayToString(BaseDecode(\"JBXXE3TFOI======\",\"Base32\"))", //
        "Horner");
    check("ByteArrayToString(BaseDecode(BaseEncode(StringToByteArray(\"Horner scheme\"),\"Base85ASCII\"),\"Base85ASCII\"))", //
        "Horner scheme");
    check("{ByteArrayToString(BaseDecode(\"48 6F\",\"Base16\")),ByteArrayToString(BaseDecode(\"486f\",\"Base16\"))}", //
        "{Ho,Ho}");
    check("BaseDecode(\"%%%%\")", //
        "BaseDecode(%%%%)");
  }

  @Test
  public void testSyntaxLength() {
    check("{SyntaxLength(\"2*(x+y)\"),SyntaxLength(\"2*(x+\"),SyntaxLength(\"4*7)+1\"),SyntaxLength(\"\\\"open\")}", //
        "{7,7,3,5}");
    check("{SyntaxLength(\"a+(*b\"),SyntaxLength(\"(*b\")}", //
        "{3,3}");
  }

  /** A formula with other symbols than the variables is neither true nor false. */
  @Test
  public void testUndecidedFormula() {
    check("{TautologyQ(p||!p),TautologyQ(Implies(p&&q,p),{p,q}),SatisfiableQ(p&&!p)}", //
        "{True,True,False}");
    // a comparison and its negation are one atom
    check("{TautologyQ(x>1||x<=1),TautologyQ(y==2||y!=2),TautologyQ(x>1),SatisfiableQ(x>=3&&3>x)}", //
        "{True,True,False,False}");
    check("TautologyQ(p||q,{p})", //
        "TautologyQ(p||q,{p})");
    check("SatisfiableQ(p&&q,{p})", //
        "SatisfiableQ(p&&q,{p})");
  }
}
