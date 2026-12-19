package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>FunctionExpand</code> of <code>Hypergeometric2F1(p*w+a, q*w+b, r*w, x)</code> into Gamma
 * products for the families of K. Iwasaki, arXiv:1408.5658 (Table 1, section 2.2, section 12) and
 * Bailey's theorem <code>Hypergeometric2F1(a, 1-a, c, 1/2)</code>. Each formula is also compared
 * with the numeric value of <code>Hypergeometric2F1</code> at a real, a larger and a complex
 * <code>w</code>.
 */
public class Hypergeometric2F1GammaProductTest extends ExprEvaluatorTestCase {

  /** <code>lhs/FunctionExpand(lhs)-1</code> vanishes at 30 digits for three values of w. */
  private void checkNumeric(String lhs) {
    for (String w : new String[] {"7/10", "13/4", "2/3+I/5"}) {
      check("Chop(N((" + lhs + ")/FunctionExpand(" + lhs + ")-1 /. w->" + w + ", 30), 10^-25)", //
          "0");
    }
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testTable1() {
    check("FunctionExpand(Hypergeometric2F1(-w/2+3/4, -w/2+5/4, w, -1/3))", //
        "(3^(3-2*w)*Gamma(4/3)*Gamma(w))/(2^(7/2-3*w)*Sqrt(Pi)*Gamma(-1/6+w))");
    checkNumeric("Hypergeometric2F1(-w/2+3/4, -w/2+5/4, w, -1/3)");
    // a and b in the other order
    check("FunctionExpand(Hypergeometric2F1(-w/2+5/4, -w/2+3/4, w, -1/3))", //
        "(3^(3-2*w)*Gamma(4/3)*Gamma(w))/(2^(7/2-3*w)*Sqrt(Pi)*Gamma(-1/6+w))");
    check("FunctionExpand(Hypergeometric2F1(w, 3*w-1, 2*w, E^(I*Pi/3)))", //
        "(((I*4/3)/Sqrt(3))^w*(-I*1/2+Sqrt(3)/2)*Sqrt(Pi)*Gamma(1/2+w))/(Gamma(2/3)*Gamma(\n1/3+w))");
    checkNumeric("Hypergeometric2F1(w, 3*w-1, 2*w, E^(I*Pi/3))");
    check("FunctionExpand(Hypergeometric2F1(w, 3*w-1, 2*w, E^(-I*Pi/3)))", //
        "(((-I*4/3)/Sqrt(3))^w*(I*1/2+Sqrt(3)/2)*Sqrt(Pi)*Gamma(1/2+w))/(Gamma(2/3)*Gamma(\n1/3+w))");
    checkNumeric("Hypergeometric2F1(w, 3*w-1, 2*w, E^(-I*Pi/3))");
    // the same point written in Cartesian form
    check("FunctionExpand(Hypergeometric2F1(w, 3*w-1, 2*w, 1/2+I*Sqrt(3)/2))", //
        "(((I*4/3)/Sqrt(3))^w*(-I*1/2+Sqrt(3)/2)*Sqrt(Pi)*Gamma(1/2+w))/(Gamma(2/3)*Gamma(\n1/3+w))");
    // the printed Gamma product at x = 1/9 is false, the call stays as it is
    check("FunctionExpand(Hypergeometric2F1(3*w-5/6, 3*w-1/3, 3*w, 1/9))", //
        "Hypergeometric2F1(-5/6+3*w,-1/3+3*w,3*w,1/9)");
    // the printed product is 1.17019515097414595784548645357 at w = 7/10
    check("N(Hypergeometric2F1(3*w-5/6, 3*w-1/3, 3*w, 1/9) /. w->7/10, 30)", //
        "1.13337074752342493608396588474");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHalfArgument() {
    check("FunctionExpand(Hypergeometric2F1(w, -w+1/2, 3*w, 1/2))", //
        "(Csc(Pi/8)*Gamma(1/3+w)*Gamma(2/3+w))/(2^(1/2+5*w)*3^(1/2-3*w)*Gamma(3/8+w)*Gamma(\n5/8+w))");
    checkNumeric("Hypergeometric2F1(w, -w+1/2, 3*w, 1/2)");
    check("FunctionExpand(Hypergeometric2F1(w+1/3, -w+7/6, 3*w, 1/2))", //
        "(2^(5/6-5*w)*Gamma(2/3+w)*Gamma(w)*Sec(Pi/8))/(3^(1/2-3*w)*Gamma(5/24+w)*Gamma(\n11/24+w))");
    checkNumeric("Hypergeometric2F1(w+1/3, -w+7/6, 3*w, 1/2)");
    check("FunctionExpand(Hypergeometric2F1(4*w-3, -4*w+7, 2*w, 1/2))", //
        "(2*3^(7/2-3*w)*Cos(Pi*w)*Gamma(-3/2+w)*Gamma(1/2+w))/(Gamma(-2/3+w)*Gamma(-1/3+w))");
    checkNumeric("Hypergeometric2F1(4*w-3, -4*w+7, 2*w, 1/2)");
    check("FunctionExpand(Hypergeometric2F1(6*w+2, -2*w, 2*w, 1/2))", //
        "(-2^(3+2*w)*(1/4+w)*w*Gamma(w)^2*Sin(Pi*w))/(3^(1+3*w)*(1/6+w)*Gamma(1/6+w)*Gamma(\n5/6+w))");
    checkNumeric("Hypergeometric2F1(6*w+2, -2*w, 2*w, 1/2)");
  }

  @Test
  public void testBailey() {
    check("FunctionExpand(Hypergeometric2F1(a, 1-a, c, 1/2))", //
        "(2^(1-c)*Sqrt(Pi)*Gamma(c))/(Gamma(1/2*(1-a+c))*Gamma(1/2*(a+c)))");
    check("FunctionExpand(Hypergeometric2F1(1/3, 2/3, 5/2, 1/2))", //
        "3/8*Pi/(Sqrt(2)*Gamma(17/12)*Gamma(19/12))");
    check("Chop(N(Hypergeometric2F1(1/3, 2/3, 5/2, 1/2)"
        + "-FunctionExpand(Hypergeometric2F1(1/3, 2/3, 5/2, 1/2)), 30), 10^-25)", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testBaileyFamilies() {
    // 2F1((j-k)*w+c, -(j-k)*w+1-c; (j+k)*w; 1/2) equals the product of Gamma functions
    // Sqrt(2)*k^(c/2)/(j^((c-1)/2)*(j+k)^(1/2))*((j+k)^(j+k)/(2^(j+k)*j^j*k^k))^w
    // *Product(Gamma(w+nu/(j+k)),{nu,0,j+k-1})
    // /(Product(Gamma(w+c/(2*j)+nu/j),{nu,0,j-1})*Product(Gamma(w+(1-c)/(2*k)+nu/k),{nu,0,k-1}))
    String product = "Sqrt(2)*k^(c/2)/(j^((c-1)/2)*(j+k)^(1/2))*((j+k)^(j+k)/(2^(j+k)*j^j*k^k))^w"
        + "*Product(Gamma(w+nu/(j+k)),{nu,0,j+k-1})"
        + "/(Product(Gamma(w+c/(2*j)+nu/j),{nu,0,j-1})*Product(Gamma(w+(1-c)/(2*k)+nu/k),{nu,0,k-1}))";
    String lhs = "Hypergeometric2F1((j-k)*w+c, -(j-k)*w+1-c, (j+k)*w, 1/2)";
    int[][] jk = {{2, 1}, {3, 1}, {3, 2}};
    for (int[] pair : jk) {
      String values = " /. {j->" + pair[0] + ", k->" + pair[1] + "}";
      for (String w : new String[] {"7/10", "2/3+I/5"}) {
        String at = " /. {w->" + w + ", c->1/7}";
        check("Chop(N((FunctionExpand(" + lhs + values + ")" + at + ")-((" + product + values
            + ")" + at + "), 30), 10^-25)", //
            "0");
      }
    }
  }

  @Test
  public void testNoMatch() {
    check("FunctionExpand(Hypergeometric2F1(w, 3*w, 2*w, 1/9))", //
        "Hypergeometric2F1(w,3*w,2*w,1/9)");
    check("FunctionExpand(Hypergeometric2F1(w, -w+1/2, 3*w, 1/3))", //
        "Hypergeometric2F1(1/2-w,w,3*w,1/3)");
  }
}
