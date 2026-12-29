package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Jumps and kinks of an integrand of <code>NIntegrate</code> which are no small rationals. */
public class NIntegrateJumpPrecisionTest extends ExprEvaluatorTestCase {

  /** The integral has the value to the given number of digits. */
  private void checkValue(String integral, String value, int digits) {
    check("With({v=" + integral + ",w=N(" + value + ",40)}, {NumberQ(v),Abs(v-w)<Abs(w)*10^(-" //
        + digits + ")})", //
        "{True,True}");
  }

  @Test
  public void testJumpNextToAnEnd() {
    checkValue("NIntegrate(If(t<=3*10^(-14),1,0), {t,0,1})", "3*10^(-14)", 14);
    checkValue("NIntegrate(If(t<=3*10^(-14),1,0), {t,0,1}, WorkingPrecision->22)", //
        "3*10^(-14)", 5);
    checkValue("NIntegrate(If(t>=1-10^(-13),2+t,0), {t,0,1})", "3*10^(-13)", 3);
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIrrationalKink() {
    checkValue("NIntegrate(Abs(t^3-5), {t,0,2}, WorkingPrecision->25)", //
        "Integrate(5-t^3,{t,0,5^(1/3)})+Integrate(t^3-5,{t,5^(1/3),2})", 23);
    checkValue("NIntegrate(Abs(Cos(t)-2*t), {t,0,1}, WorkingPrecision->25)", //
        "With({r=t/.FindRoot(Cos(t)==2*t,{t,1/2},WorkingPrecision->45)}, 2*Sin(r)-2*r^2-Sin(1)+1)",
        23);
    checkValue("NIntegrate(1/Sqrt(Abs(t-Sqrt(3))), {t,0,3}, WorkingPrecision->20)", //
        "2*Sqrt(Sqrt(3))+2*Sqrt(3-Sqrt(3))", 18);
    checkValue("NIntegrate(Floor(t^2), {t,0,3/2}, WorkingPrecision->25)", //
        "2-Sqrt(2)", 23);
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testJumpOfInnerIntegral() {
    checkValue("NIntegrate(If(s+2*t<=2,s*t,0), {s,0,1}, {t,0,1}, WorkingPrecision->20)", //
        "11/96", 18);
    checkValue("NIntegrate(Min(s,2*t), {s,0,1}, {t,0,1}, WorkingPrecision->20)", //
        "5/12", 18);
  }

  @Test
  public void testZero() {
    check("Precision(NIntegrate(t^3, {t,-1,1}, WorkingPrecision->25))==Infinity", //
        "False");
    check("NIntegrate(t^3, {t,-1,1}, WorkingPrecision->25)==0", //
        "True");
  }

  @Test
  public void testPrecisionNextToZeroPiece() {
    // the piece on which the integrand is 0 costs no digits
    check("Precision(NIntegrate(If(t<=3*10^(-14),1,0), {t,0,1}, WorkingPrecision->22))", //
        "22");
    checkValue("NIntegrate(If(t<=3*10^(-14),1,0), {t,0,1}, WorkingPrecision->22)", //
        "3*10^(-14)", 20);
    check("Precision(NIntegrate(If(t<=1/7,1,0), {t,0,1}, WorkingPrecision->25))", //
        "25");
  }
}
