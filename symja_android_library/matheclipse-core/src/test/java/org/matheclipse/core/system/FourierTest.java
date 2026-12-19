package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

public class FourierTest extends ExprEvaluatorTestCase {

  @Test
  public void testFourier() {
    // 4d tensor
    check("x = ConstantArray(0, {2, 3, 4}); x[[1, 1, 1]] = 1; x[[2, 2, 2]] = 1;", //
        "");
    check("Fourier(x)", //
        "{{{0.408248,0.204124+I*0.204124,0.0,0.204124+I*(-0.204124)}," //
            + "{0.102062+I*0.176777,0.0273474+I*(-0.102062),0.306186+I*(-0.176777),0.380901+I*0.102062}," //
            + "{0.102062+I*(-0.176777),0.380901+I*(-0.102062),0.306186+I*0.176777,0.0273474+I*0.102062}}," //
            + "{{0.0,0.204124+I*(-0.204124),0.408248,0.204124+I*0.204124}," //
            + "{0.306186+I*(-0.176777),0.380901+I*0.102062,0.102062+I*0.176777,0.0273474+I*(-0.102062)}," //
            + "{0.306186+I*0.176777,0.0273474+I*0.102062,0.102062+I*(-0.176777),0.380901+I*(-0.102062)}}}");


    check("Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {1, 1})", //
        "{4.0,1.11803+I*0.363271,1.5+I*(-0.363271),-1.11803+I*(-1.53884),1.5+I*(-1.53884),I*1.46958*10^-15,1.5+I*1.53884,-1.11803+I*1.53884,1.5+I*0.363271,1.11803+I*(-0.363271)}");
    check("Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {-1, 1})", //
        "{0.4,0.111803+I*0.0363271,0.15+I*(-0.0363271),-0.111803+I*(-0.153884),0.15+I*(-0.153884),I*1.46958*10^-16,0.15+I*0.153884,-0.111803+I*0.153884,0.15+I*0.0363271,0.111803+I*(-0.0363271)}");

    check("Fourier({1, 1, 2, 2, 1, 1, 0, 0})", //
        "{2.82843,-0.5+I*1.20711,0.0,0.5+I*(-0.207107),0.0,0.5+I*0.207107,0.0,-0.5+I*(-1.20711)}");
    check("Fourier({1,0,0,1,0,0,1,0})", //
        "{1.06066,0.103553+I*(-0.103553),-7.85046*10^-17+I*(-0.353553),0.603553+I*0.603553,0.353553,0.603553+I*(-0.603553),7.85046*10^-17+I*0.353553,0.103553+I*0.103553}");

    check("Fourier({1,2-I, -I, -1+2*I})", //
        "{1.0,2.0+I*2.0,I*(-1.0),-1.0+I*(-1.0)}");

    check("Fourier({1 + 2*I, 3 + 11*I})", //
        "{2.82843+I*9.19239,-1.41421+I*(-6.36396)}");
    check("Fourier({1,2,0,0})", //
        "{1.5,0.5+I*1.0,-0.5,0.5+I*(-1.0)}");

    check("Fourier({1,2,0,0,7})", //
        "{4.47214,1.69098+I*(-2.12663),-2.80902+I*(-1.31433),-2.80902+I*1.31433,1.69098+I*2.12663}");
    check(" Abs(Fourier({1, 1, 2, 2, 1, 1, 0, 0}))^2", //
        "{8.0,1.70711,0.0,0.292893,0.0,0.292893,0.0,1.70711}");
    check("Fourier({1, 0, 0, 1, 0, 0, 1})", //
        "{1.13389,0.273087+I*(-0.131512),0.529516+I*(-0.663993),-0.0466748+I*0.204495,-0.0466748+I*(-0.204495),0.529516+I*0.663993,0.273087+I*0.131512}");
  }

  @Test
  public void testFourierAnyLength() {
    // lengths of 32 and more which aren't a power of two use the chirp transform; compare it with
    // the direct sum
    check("v = N(Table(Sin(k^2) + I*Cos(3*k), {k, 37})); n = Length(v); "
        + "Max(Abs(Fourier(v) - (Exp(N(2*Pi*I/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) < 10^-12", //
        "True");
    check("v = N(Table(k^3 - 7*k, {k, 100})); n = Length(v); "
        + "Max(Abs(InverseFourier(v) - (Exp(N(-2*Pi*I/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) / Max(Abs(v)) < 10^-12", //
        "True");
    // an integer and a non-integer frequency factor b
    check("v = N(Table(Cos(k) - I*k/5, {k, 45})); n = Length(v); "
        + "Max(Abs(Fourier(v, FourierParameters -> {1, -2}) - (Exp(N(-4*Pi*I/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v))) < 10^-11", //
        "True");
    check("v = N(Table(Cos(k) - I*k/5, {k, 45})); n = Length(v); "
        + "Max(Abs(Fourier(v, FourierParameters -> {0, 1/3}) - (Exp(N(2/3*Pi*I/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) < 10^-11", //
        "True");
    // an integer frequency factor beyond the integers of machine numbers is reduced exactly
    check("v = N(Range(40)); n = Length(v); "
        + "Max(Abs(Fourier(v, FourierParameters -> {0, 2^62 + 1}) - (Exp(N(2*Pi*I*Mod(2^62 + 1, n)/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) < 10^-10", //
        "True");
    check("v = N(Range(40)); n = Length(v); "
        + "Max(Abs(Fourier(v, FourierParameters -> {0, 2^40}) - (Exp(N(2*Pi*I*Mod(2^40, n)/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) < 10^-10", //
        "True");
    // a power of two length with a frequency factor which isn't 1 or -1
    check("v = N(Table(1/k, {k, 64})); n = Length(v); "
        + "Max(Abs(Fourier(v, FourierParameters -> {0, 3}) - (Exp(N(6*Pi*I/n)*Outer(Times, Range(0, n-1), Range(0, n-1))) . v)/Sqrt(n))) < 10^-12", //
        "True");
    // a prime and a composite length: the round trip and Parseval's identity
    check("v = N(Table(Mod(k^2, 17) - 8 + I*Sin(k), {k, 1009})); "
        + "{Max(Abs(InverseFourier(Fourier(v)) - v)) < 10^-11, Abs(Norm(Fourier(v)) - Norm(v)) < 10^-10}", //
        "{True,True}");
    check("v = N(Table(Mod(7*k, 11) - 5, {k, 1000})); "
        + "{Max(Abs(InverseFourier(Fourier(v)) - v)) < 10^-11, Abs(Norm(Fourier(v)) - Norm(v)) < 10^-10}", //
        "{True,True}");
    // the transform of a real symmetric list is real
    check("f = Chop(Fourier(Table(Cos(2*Pi*3*(k-1)/40), {k, 40}))); "
        + "{Flatten(Position(f, x_ /; x != 0, {1}, Heads -> False)), f[[4]], f[[38]], Head(f[[1]])}", //
        "{{4,38},3.16228,3.16228,Integer}");
  }

  @Test
  public void testFourierSparse() {
    // Message: Position specification {5} in Fourier({1,2,0,0},{5}) is not applicable.
    check("Fourier({1, 2, 0, 0}, {5})", //
        "Fourier({1,2,0,0},{5})");

    // Basic extraction from a simple list
    // Full: Fourier({1, 2, 0, 0}) -> {1.5, 0.5+I*1.0, -0.5, 0.5+I*(-1.0)}
    check("Fourier({1, 2, 0, 0}, {1, 3})", //
        "{1.5,-0.5+I*1.22465*10^-16}");
    check("Fourier({1, 2, 0, 0}, {2})", //
        "{0.5+I*1.0}");

    // Unsorted and repeated indices
    check("Fourier({1, 2, 0, 0}, {3, 1, 3})", //
        "{-0.5+I*1.22465*10^-16,1.5,-0.5+I*1.22465*10^-16}");

    // Extraction with Complex input
    // Full: Fourier({1, 2-I, -I, -1+2*I}) -> {1.0, 2.0+I*2.0, I*(-1.0), -1.0+I*(-1.0)}
    check("Fourier({1, 2-I, -I, -1+2*I}, {1, 4})", //
        "{1.0,-1.0+I*(-1.0)}");

    // Extraction with FourierParameters -> {1, 1}
    // Full: Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {1, 1})
    // -> {4.0, 1.11803+I*0.363271, ...}
    check("Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, {1, 2}, FourierParameters -> {1, 1})", //
        "{4.0,1.11803+I*0.363271}");

    // Extraction with FourierParameters -> {-1, 1} (Data Analysis convention)
    // Full: Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {-1, 1})
    // -> {0.4, 0.111803+I*0.0363271, ...}
    check("Fourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, {1, 2}, FourierParameters -> {-1, 1})", //
        "{0.4,0.111803+I*0.0363271}");

    // Full: Fourier({1, 1, 2, 2, 1, 1, 0, 0})
    // -> {2.82843, -0.5+I*1.20711, 0.0, 0.5+I*(-0.207107), 0.0, 0.5+I*0.207107, 0.0,
    // -0.5+I*(-1.20711)}
    // Indices {3, 5, 7} are all 0.0
    check("Fourier({1, 1, 2, 2, 1, 1, 0, 0}, {3, 5, 7})", //
        "{-4.87647*10^-17,I*1.73191*10^-16,-6.38752*10^-16+I*7.85046*10^-17}");
    // Indices {2, 8} check conjugate symmetry parts
    check("Fourier({1, 1, 2, 2, 1, 1, 0, 0}, {2, 8})", //
        "{-0.5+I*1.20711,-0.5+I*(-1.20711)}");
    check("Fourier({1, 2, 3, 4}, {1, 2, 3, 4})", //
        "{5.0,-1.0+I*(-1.0),-1.0+I*4.89859*10^-16,-1.0+I*1.0}");
  }

  @Test
  public void testFourierCosTransform() {
    check("FourierCosTransform(Exp(-t^2),t,w)", //
        "1/(Sqrt(2)*E^(w^2/4))");
    // linear in the function
    check("FourierCosTransform(3*Exp(-t^2)-5*Exp(-2*t^2),t,w)", //
        "3/(Sqrt(2)*E^(w^2/4))-5/(2*E^(w^2/8))");
    check("FourierSinTransform(2*t*Exp(-3*t^2)+5*Exp(-t),t,w)", //
        "w/(3*Sqrt(6)*E^(w^2/12))+(5*Sqrt(2/Pi)*w)/(1+w^2)");
    check("FourierCosTransform(1/Sqrt(t),t,w)", //
        "1/Sqrt(w)");
    check("FourierCosTransform(Sin(t)/t,t,w)", //
        "1/2*Sqrt(Pi/2)*(1+Sign(1-w))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testFourierSinTransform() {
    check("FourierSinTransform(Exp(-t),t,w)", //
        "(Sqrt(2/Pi)*w)/(1+w^2)");
    check("FourierSinTransform(Cos(t)/t,t,w)", //
        "1/2*Sqrt(Pi/2)*(1-Sign(1-w))");
    check("FourierSinTransform(t/(t^2+1),t,w)", //
        "(Sqrt(2/Pi)*Pi)/(2*E^w)");
  }

  @Test
  public void testFourierMatrix() {
    // Maximum AST dimension 1018081 exceeded
    check("FourierMatrix(1009)", //
        "FourierMatrix(1009)");
    check("FourierMatrix(4)", //
        "{{1/2,1/2,1/2,1/2},\n" + " {1/2,I*1/2,-1/2,-I*1/2},\n" + " {1/2,-1/2,1/2,-1/2},\n"
            + " {1/2,-I*1/2,-1/2,I*1/2}}");
    check("FourierMatrix(8)", //
        "{{1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(\n"
            + "2)),1/(2*Sqrt(2)),1/(2*Sqrt(2))},\n"
            + " {1/(2*Sqrt(2)),1/4+I*1/4,(I*1/2)/Sqrt(2),-1/4+I*1/4,-1/(2*Sqrt(2)),-1/4-I*1/4,(-\n"
            + "I*1/2)/Sqrt(2),1/4-I*1/4},\n"
            + " {1/(2*Sqrt(2)),(I*1/2)/Sqrt(2),-1/(2*Sqrt(2)),(-I*1/2)/Sqrt(2),1/(2*Sqrt(2)),(\n"
            + "I*1/2)/Sqrt(2),-1/(2*Sqrt(2)),(-I*1/2)/Sqrt(2)},\n"
            + " {1/(2*Sqrt(2)),-1/4+I*1/4,(-I*1/2)/Sqrt(2),1/4+I*1/4,-1/(2*Sqrt(2)),1/4-I*1/4,(\n"
            + "I*1/2)/Sqrt(2),-1/4-I*1/4},\n"
            + " {1/(2*Sqrt(2)),-1/(2*Sqrt(2)),1/(2*Sqrt(2)),-1/(2*Sqrt(2)),1/(2*Sqrt(2)),-1/(2*Sqrt(\n"
            + "2)),1/(2*Sqrt(2)),-1/(2*Sqrt(2))},\n"
            + " {1/(2*Sqrt(2)),-1/4-I*1/4,(I*1/2)/Sqrt(2),1/4-I*1/4,-1/(2*Sqrt(2)),1/4+I*1/4,(-\n"
            + "I*1/2)/Sqrt(2),-1/4+I*1/4},\n"
            + " {1/(2*Sqrt(2)),(-I*1/2)/Sqrt(2),-1/(2*Sqrt(2)),(I*1/2)/Sqrt(2),1/(2*Sqrt(2)),(-\n"
            + "I*1/2)/Sqrt(2),-1/(2*Sqrt(2)),(I*1/2)/Sqrt(2)},\n"
            + " {1/(2*Sqrt(2)),1/4-I*1/4,(-I*1/2)/Sqrt(2),-1/4-I*1/4,-1/(2*Sqrt(2)),-1/4+I*1/4,(\n"
            + "I*1/2)/Sqrt(2),1/4+I*1/4}}");
  }

  @Test
  public void testFourierDCTMatrix() {
    check("FourierDCTMatrix(1, 1)", //
        "{{1}}");
    check("FourierDCTMatrix(2, 1)", //
        "{{1/Sqrt(2),1/Sqrt(2)},\n" //
            + " {1/Sqrt(2),-1/Sqrt(2)}}");
    check("FourierDCTMatrix(3, 1)", //
        "{{1/2,1/2,1/2},\n"//
            + " {1,0,-1},\n"//
            + " {1/2,-1/2,1/2}}");
    check("FourierDCTMatrix(7, 1)", //
        "{{1/(2*Sqrt(3)),1/(2*Sqrt(3)),1/(2*Sqrt(3)),1/(2*Sqrt(3)),1/(2*Sqrt(3)),1/(2*Sqrt(\n" //
            + "3)),1/(2*Sqrt(3))},\n" //
            + " {1/Sqrt(3),1/2,1/(2*Sqrt(3)),0,-1/(2*Sqrt(3)),-1/2,-1/Sqrt(3)},\n" //
            + " {1/Sqrt(3),1/(2*Sqrt(3)),-1/(2*Sqrt(3)),-1/Sqrt(3),-1/(2*Sqrt(3)),1/(2*Sqrt(3)),1/Sqrt(\n" //
            + "3)},\n" //
            + " {1/Sqrt(3),0,-1/Sqrt(3),0,1/Sqrt(3),0,-1/Sqrt(3)},\n" //
            + " {1/Sqrt(3),-1/(2*Sqrt(3)),-1/(2*Sqrt(3)),1/Sqrt(3),-1/(2*Sqrt(3)),-1/(2*Sqrt(3)),1/Sqrt(\n" //
            + "3)},\n" //
            + " {1/Sqrt(3),-1/2,1/(2*Sqrt(3)),0,-1/(2*Sqrt(3)),1/2,-1/Sqrt(3)},\n" //
            + " {1/(2*Sqrt(3)),-1/(2*Sqrt(3)),1/(2*Sqrt(3)),-1/(2*Sqrt(3)),1/(2*Sqrt(3)),-1/(2*Sqrt(\n" //
            + "3)),1/(2*Sqrt(3))}}");
    check("FourierDCTMatrix(7, 3)", //
        "{{1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),1/Sqrt(7)},\n" //
            + " {(2*Cos(Pi/14))/Sqrt(7),(2*Cos(3/14*Pi))/Sqrt(7),(2*Cos(5/14*Pi))/Sqrt(7),0,(-2*Cos(\n" //
            + "5/14*Pi))/Sqrt(7),(-2*Cos(3/14*Pi))/Sqrt(7),(-2*Cos(Pi/14))/Sqrt(7)},\n" //
            + " {(2*Cos(Pi/7))/Sqrt(7),(2*Cos(3/7*Pi))/Sqrt(7),(-2*Cos(2/7*Pi))/Sqrt(7),-2/Sqrt(\n" //
            + "7),(-2*Cos(2/7*Pi))/Sqrt(7),(2*Cos(3/7*Pi))/Sqrt(7),(2*Cos(Pi/7))/Sqrt(7)},\n" //
            + " {(2*Cos(3/14*Pi))/Sqrt(7),(-2*Cos(5/14*Pi))/Sqrt(7),(-2*Cos(Pi/14))/Sqrt(7),0,(\n" //
            + "2*Cos(Pi/14))/Sqrt(7),(2*Cos(5/14*Pi))/Sqrt(7),(-2*Cos(3/14*Pi))/Sqrt(7)},\n" //
            + " {(2*Cos(2/7*Pi))/Sqrt(7),(-2*Cos(Pi/7))/Sqrt(7),(-2*Cos(3/7*Pi))/Sqrt(7),2/Sqrt(\n" //
            + "7),(-2*Cos(3/7*Pi))/Sqrt(7),(-2*Cos(Pi/7))/Sqrt(7),(2*Cos(2/7*Pi))/Sqrt(7)},\n" //
            + " {(2*Cos(5/14*Pi))/Sqrt(7),(-2*Cos(Pi/14))/Sqrt(7),(2*Cos(3/14*Pi))/Sqrt(7),0,(-\n" //
            + "2*Cos(3/14*Pi))/Sqrt(7),(2*Cos(Pi/14))/Sqrt(7),(-2*Cos(5/14*Pi))/Sqrt(7)},\n" //
            + " {(2*Cos(3/7*Pi))/Sqrt(7),(-2*Cos(2/7*Pi))/Sqrt(7),(2*Cos(Pi/7))/Sqrt(7),-2/Sqrt(\n" //
            + "7),(2*Cos(Pi/7))/Sqrt(7),(-2*Cos(2/7*Pi))/Sqrt(7),(2*Cos(3/7*Pi))/Sqrt(7)}}");

    check("FourierDCTMatrix(7, 4)", //
        "{{Sqrt(2/7)*Cos(Pi/28),Sqrt(2/7)*Cos(3/28*Pi),Sqrt(2/7)*Cos(5/28*Pi),1/Sqrt(7),Sqrt(\n" //
            + "2/7)*Cos(9/28*Pi),Sqrt(2/7)*Cos(11/28*Pi),Sqrt(2/7)*Cos(13/28*Pi)},\n" //
            + " {Sqrt(2/7)*Cos(3/28*Pi),Sqrt(2/7)*Cos(9/28*Pi),-Sqrt(2/7)*Cos(13/28*Pi),-1/Sqrt(\n" //
            + "7),-Sqrt(2/7)*Cos(Pi/28),-Sqrt(2/7)*Cos(5/28*Pi),-Sqrt(2/7)*Cos(11/28*Pi)},\n" //
            + " {Sqrt(2/7)*Cos(5/28*Pi),-Sqrt(2/7)*Cos(13/28*Pi),-Sqrt(2/7)*Cos(3/28*Pi),-1/Sqrt(\n" //
            + "7),Sqrt(2/7)*Cos(11/28*Pi),Sqrt(2/7)*Cos(Pi/28),Sqrt(2/7)*Cos(9/28*Pi)},\n" //
            + " {1/Sqrt(7),-1/Sqrt(7),-1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),-1/Sqrt(7),-1/Sqrt(7)},\n" //
            + " {Sqrt(2/7)*Cos(9/28*Pi),-Sqrt(2/7)*Cos(Pi/28),Sqrt(2/7)*Cos(11/28*Pi),1/Sqrt(7),-Sqrt(\n" //
            + "2/7)*Cos(3/28*Pi),Sqrt(2/7)*Cos(13/28*Pi),Sqrt(2/7)*Cos(5/28*Pi)},\n" //
            + " {Sqrt(2/7)*Cos(11/28*Pi),-Sqrt(2/7)*Cos(5/28*Pi),Sqrt(2/7)*Cos(Pi/28),-1/Sqrt(7),Sqrt(\n" //
            + "2/7)*Cos(13/28*Pi),Sqrt(2/7)*Cos(9/28*Pi),-Sqrt(2/7)*Cos(3/28*Pi)},\n" //
            + " {Sqrt(2/7)*Cos(13/28*Pi),-Sqrt(2/7)*Cos(11/28*Pi),Sqrt(2/7)*Cos(9/28*Pi),-1/Sqrt(\n" //
            + "7),Sqrt(2/7)*Cos(5/28*Pi),-Sqrt(2/7)*Cos(3/28*Pi),Sqrt(2/7)*Cos(Pi/28)}}");
    check("FourierDCTMatrix(7, 2)", //
        "{{1/Sqrt(7),Cos(Pi/14)/Sqrt(7),Cos(Pi/7)/Sqrt(7),Cos(3/14*Pi)/Sqrt(7),Cos(2/7*Pi)/Sqrt(\n" //
            + "7),Cos(5/14*Pi)/Sqrt(7),Cos(3/7*Pi)/Sqrt(7)},\n" //
            + " {1/Sqrt(7),Cos(3/14*Pi)/Sqrt(7),Cos(3/7*Pi)/Sqrt(7),-Cos(5/14*Pi)/Sqrt(7),-Cos(Pi/\n" //
            + "7)/Sqrt(7),-Cos(Pi/14)/Sqrt(7),-Cos(2/7*Pi)/Sqrt(7)},\n" //
            + " {1/Sqrt(7),Cos(5/14*Pi)/Sqrt(7),-Cos(2/7*Pi)/Sqrt(7),-Cos(Pi/14)/Sqrt(7),-Cos(3/\n" //
            + "7*Pi)/Sqrt(7),Cos(3/14*Pi)/Sqrt(7),Cos(Pi/7)/Sqrt(7)},\n" //
            + " {1/Sqrt(7),0,-1/Sqrt(7),0,1/Sqrt(7),0,-1/Sqrt(7)},\n" //
            + " {1/Sqrt(7),-Cos(5/14*Pi)/Sqrt(7),-Cos(2/7*Pi)/Sqrt(7),Cos(Pi/14)/Sqrt(7),-Cos(3/\n" //
            + "7*Pi)/Sqrt(7),-Cos(3/14*Pi)/Sqrt(7),Cos(Pi/7)/Sqrt(7)},\n" //
            + " {1/Sqrt(7),-Cos(3/14*Pi)/Sqrt(7),Cos(3/7*Pi)/Sqrt(7),Cos(5/14*Pi)/Sqrt(7),-Cos(Pi/\n" //
            + "7)/Sqrt(7),Cos(Pi/14)/Sqrt(7),-Cos(2/7*Pi)/Sqrt(7)},\n" //
            + " {1/Sqrt(7),-Cos(Pi/14)/Sqrt(7),Cos(Pi/7)/Sqrt(7),-Cos(3/14*Pi)/Sqrt(7),Cos(2/7*Pi)/Sqrt(\n" //
            + "7),-Cos(5/14*Pi)/Sqrt(7),Cos(3/7*Pi)/Sqrt(7)}}");
  }

  @Test
  public void testFourierDSTMatrix() {
    check("FourierDSTMatrix(1, 1)", //
        "{{1}}");
    check("FourierDSTMatrix(2, 1)", //
        "{{1/Sqrt(2),1/Sqrt(2)},\n" //
            + " {1/Sqrt(2),-1/Sqrt(2)}}");
    check("FourierDSTMatrix(3, 1)", //
        "{{1/2,1/Sqrt(2),1/2},\n"//
            + " {1/Sqrt(2),0,-1/Sqrt(2)},\n"//
            + " {1/2,-1/Sqrt(2),1/2}}");
    check("FourierDSTMatrix(7, 1)", //
        "{{Sin(Pi/8)/2,1/(2*Sqrt(2)),Cos(Pi/8)/2,1/2,Cos(Pi/8)/2,1/(2*Sqrt(2)),Sin(Pi/8)/\n" //
            + "2},\n" //
            + " {1/(2*Sqrt(2)),1/2,1/(2*Sqrt(2)),0,-1/(2*Sqrt(2)),-1/2,-1/(2*Sqrt(2))},\n" //
            + " {Cos(Pi/8)/2,1/(2*Sqrt(2)),-Sin(Pi/8)/2,-1/2,-Sin(Pi/8)/2,1/(2*Sqrt(2)),Cos(Pi/\n" //
            + "8)/2},\n" //
            + " {1/2,0,-1/2,0,1/2,0,-1/2},\n" //
            + " {Cos(Pi/8)/2,-1/(2*Sqrt(2)),-Sin(Pi/8)/2,1/2,-Sin(Pi/8)/2,-1/(2*Sqrt(2)),Cos(Pi/\n" //
            + "8)/2},\n" //
            + " {1/(2*Sqrt(2)),-1/2,1/(2*Sqrt(2)),0,-1/(2*Sqrt(2)),1/2,-1/(2*Sqrt(2))},\n" //
            + " {Sin(Pi/8)/2,-1/(2*Sqrt(2)),Cos(Pi/8)/2,-1/2,Cos(Pi/8)/2,-1/(2*Sqrt(2)),Sin(Pi/\n" //
            + "8)/2}}");
    check("FourierDSTMatrix(7, 3)", //
        "{{(2*Sin(Pi/14))/Sqrt(7),(2*Sin(3/14*Pi))/Sqrt(7),(2*Sin(5/14*Pi))/Sqrt(7),2/Sqrt(\n" //
            + "7),(2*Sin(5/14*Pi))/Sqrt(7),(2*Sin(3/14*Pi))/Sqrt(7),(2*Sin(Pi/14))/Sqrt(7)},\n" //
            + " {(2*Sin(Pi/7))/Sqrt(7),(2*Sin(3/7*Pi))/Sqrt(7),(2*Sin(2/7*Pi))/Sqrt(7),0,(-2*Sin(\n" //
            + "2/7*Pi))/Sqrt(7),(-2*Sin(3/7*Pi))/Sqrt(7),(-2*Sin(Pi/7))/Sqrt(7)},\n" //
            + " {(2*Sin(3/14*Pi))/Sqrt(7),(2*Sin(5/14*Pi))/Sqrt(7),(-2*Sin(Pi/14))/Sqrt(7),-2/Sqrt(\n" //
            + "7),(-2*Sin(Pi/14))/Sqrt(7),(2*Sin(5/14*Pi))/Sqrt(7),(2*Sin(3/14*Pi))/Sqrt(7)},\n" //
            + " {(2*Sin(2/7*Pi))/Sqrt(7),(2*Sin(Pi/7))/Sqrt(7),(-2*Sin(3/7*Pi))/Sqrt(7),0,(2*Sin(\n" //
            + "3/7*Pi))/Sqrt(7),(-2*Sin(Pi/7))/Sqrt(7),(-2*Sin(2/7*Pi))/Sqrt(7)},\n" //
            + " {(2*Sin(5/14*Pi))/Sqrt(7),(-2*Sin(Pi/14))/Sqrt(7),(-2*Sin(3/14*Pi))/Sqrt(7),2/Sqrt(\n" //
            + "7),(-2*Sin(3/14*Pi))/Sqrt(7),(-2*Sin(Pi/14))/Sqrt(7),(2*Sin(5/14*Pi))/Sqrt(7)},\n" //
            + " {(2*Sin(3/7*Pi))/Sqrt(7),(-2*Sin(2/7*Pi))/Sqrt(7),(2*Sin(Pi/7))/Sqrt(7),0,(-2*Sin(Pi/\n" //
            + "7))/Sqrt(7),(2*Sin(2/7*Pi))/Sqrt(7),(-2*Sin(3/7*Pi))/Sqrt(7)},\n" //
            + " {1/Sqrt(7),-1/Sqrt(7),1/Sqrt(7),-1/Sqrt(7),1/Sqrt(7),-1/Sqrt(7),1/Sqrt(7)}}");

    check("FourierDSTMatrix(7, 4)", //
        "{{Sqrt(2/7)*Sin(Pi/28),Sqrt(2/7)*Sin(3/28*Pi),Sqrt(2/7)*Sin(5/28*Pi),1/Sqrt(7),Sqrt(\n" //
            + "2/7)*Sin(9/28*Pi),Sqrt(2/7)*Sin(11/28*Pi),Sqrt(2/7)*Sin(13/28*Pi)},\n" //
            + " {Sqrt(2/7)*Sin(3/28*Pi),Sqrt(2/7)*Sin(9/28*Pi),Sqrt(2/7)*Sin(13/28*Pi),1/Sqrt(7),Sqrt(\n" //
            + "2/7)*Sin(Pi/28),-Sqrt(2/7)*Sin(5/28*Pi),-Sqrt(2/7)*Sin(11/28*Pi)},\n" //
            + " {Sqrt(2/7)*Sin(5/28*Pi),Sqrt(2/7)*Sin(13/28*Pi),Sqrt(2/7)*Sin(3/28*Pi),-1/Sqrt(\n" //
            + "7),-Sqrt(2/7)*Sin(11/28*Pi),-Sqrt(2/7)*Sin(Pi/28),Sqrt(2/7)*Sin(9/28*Pi)},\n" //
            + " {1/Sqrt(7),1/Sqrt(7),-1/Sqrt(7),-1/Sqrt(7),1/Sqrt(7),1/Sqrt(7),-1/Sqrt(7)},\n" //
            + " {Sqrt(2/7)*Sin(9/28*Pi),Sqrt(2/7)*Sin(Pi/28),-Sqrt(2/7)*Sin(11/28*Pi),1/Sqrt(7),Sqrt(\n" //
            + "2/7)*Sin(3/28*Pi),-Sqrt(2/7)*Sin(13/28*Pi),Sqrt(2/7)*Sin(5/28*Pi)},\n" //
            + " {Sqrt(2/7)*Sin(11/28*Pi),-Sqrt(2/7)*Sin(5/28*Pi),-Sqrt(2/7)*Sin(Pi/28),1/Sqrt(7),-Sqrt(\n" //
            + "2/7)*Sin(13/28*Pi),Sqrt(2/7)*Sin(9/28*Pi),-Sqrt(2/7)*Sin(3/28*Pi)},\n" //
            + " {Sqrt(2/7)*Sin(13/28*Pi),-Sqrt(2/7)*Sin(11/28*Pi),Sqrt(2/7)*Sin(9/28*Pi),-1/Sqrt(\n" //
            + "7),Sqrt(2/7)*Sin(5/28*Pi),-Sqrt(2/7)*Sin(3/28*Pi),Sqrt(2/7)*Sin(Pi/28)}}");
    check("FourierDSTMatrix(7, 2)", //
        "{{Sin(Pi/14)/Sqrt(7),Sin(Pi/7)/Sqrt(7),Sin(3/14*Pi)/Sqrt(7),Sin(2/7*Pi)/Sqrt(7),Sin(\n" //
            + "5/14*Pi)/Sqrt(7),Sin(3/7*Pi)/Sqrt(7),1/Sqrt(7)},\n" //
            + " {Sin(3/14*Pi)/Sqrt(7),Sin(3/7*Pi)/Sqrt(7),Sin(5/14*Pi)/Sqrt(7),Sin(Pi/7)/Sqrt(7),-Sin(Pi/\n" //
            + "14)/Sqrt(7),-Sin(2/7*Pi)/Sqrt(7),-1/Sqrt(7)},\n" //
            + " {Sin(5/14*Pi)/Sqrt(7),Sin(2/7*Pi)/Sqrt(7),-Sin(Pi/14)/Sqrt(7),-Sin(3/7*Pi)/Sqrt(\n" //
            + "7),-Sin(3/14*Pi)/Sqrt(7),Sin(Pi/7)/Sqrt(7),1/Sqrt(7)},\n" //
            + " {1/Sqrt(7),0,-1/Sqrt(7),0,1/Sqrt(7),0,-1/Sqrt(7)},\n" //
            + " {Sin(5/14*Pi)/Sqrt(7),-Sin(2/7*Pi)/Sqrt(7),-Sin(Pi/14)/Sqrt(7),Sin(3/7*Pi)/Sqrt(\n" //
            + "7),-Sin(3/14*Pi)/Sqrt(7),-Sin(Pi/7)/Sqrt(7),1/Sqrt(7)},\n" //
            + " {Sin(3/14*Pi)/Sqrt(7),-Sin(3/7*Pi)/Sqrt(7),Sin(5/14*Pi)/Sqrt(7),-Sin(Pi/7)/Sqrt(\n" //
            + "7),-Sin(Pi/14)/Sqrt(7),Sin(2/7*Pi)/Sqrt(7),-1/Sqrt(7)},\n" //
            + " {Sin(Pi/14)/Sqrt(7),-Sin(Pi/7)/Sqrt(7),Sin(3/14*Pi)/Sqrt(7),-Sin(2/7*Pi)/Sqrt(7),Sin(\n" //
            + "5/14*Pi)/Sqrt(7),-Sin(3/7*Pi)/Sqrt(7),1/Sqrt(7)}}");
  }

  @Test
  public void testInverseFourier() {
    // 4d tensor
    check("x = ConstantArray(0, {2, 3, 3, 2}); x[[1, 1, 1, 1]] = 1;", //
        "");
    check("InverseFourier(x)", //
        "{{{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}},{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}},{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}}},{{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}},{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}},{{0.166667,0.166667},{0.166667,0.166667},{0.166667,0.166667}}}}");

    check("InverseFourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {1, 1})", //
        "{0.4,0.111803+I*(-0.0363271),0.15+I*0.0363271,-0.111803+I*0.153884," //
            + "0.15+I*0.153884,I*(-1.46958*10^-16),0.15+I*(-0.153884),-0.111803+I*(-0.153884)," //
            + "0.15+I*(-0.0363271),0.111803+I*0.0363271}");
    check("InverseFourier({1, 0, 1, 0, 0, 1, 0, 0, 0, 1}, FourierParameters -> {-1, 1})", //
        "{4.0,1.11803+I*(-0.363271),1.5+I*0.363271,-1.11803+I*1.53884,1.5+I*1.53884," //
            + "I*(-1.46958*10^-15),1.5+I*(-1.53884),-1.11803+I*(-1.53884),1.5+I*(-0.363271)," //
            + "1.11803+I*0.363271}");

    check("InverseFourier({1, 0, 1, 1, 0, 1, 1, 1, 0, 1, 1, 1, 1})", //
        "{2.7735,0.0603679+I*0.204301,0.0166159+I*0.319665," //
            + "-0.436565+I*(-0.0818178),0.33421+I*0.601029," //
            + "0.231309+I*0.246434,0.210088+I*(-0.421207)," //
            + "0.210088+I*0.421207,0.231309+I*(-0.246434),0.33421+I*(-0.601029)," //
            + "-0.436565+I*0.0818178,0.0166159+I*(-0.319665),0.0603679+I*(-0.204301)}");
    check("InverseFourier({1 + 2*I, 3 + 4*I})", //
        "{2.82843+I*4.24264,-1.41421+I*(-1.41421)}");
    check("InverseFourier({2.82843+I*9.19239,-1.41421+I*(-6.36396)})", //
        "{1.0+I*2.0,3.0+I*11.0}");
    check("InverseFourier({1.5,0.5+I*1.0,-0.5,0.5+I*(-1.0)})", //
        "{1.0,2.0,0.0,0.0}");

    check("InverseFourier({1,2,0,0,7})", //
        "{4.47214,1.69098+I*2.12663,-2.80902+I*1.31433,-2.80902+I*(-1.31433),1.69098+I*(-2.12663)}");
  }

  @Test
  public void testInverseFourierSparse() {
    // Message: Position specification {5} in InverseFourier({1,2,0,0},{5}) is not applicable.
    check("InverseFourier({1, 2, 0, 0}, {5})", //
        "InverseFourier({1,2,0,0},{5})");

    // Basic extraction from a simple list
    // Full: InverseFourier({1, 0, 0, 0}) (n=4) -> {0.5, 0.5, 0.5, 0.5} (Default Scale 1/sqrt(n))
    check("InverseFourier({1, 0, 0, 0}, {1, 3})", //
        "{0.5,0.5}");

    // Selected positions use the exponent e^(+2pi*i*r*s/4), unlike the full InverseFourier
    // s=1 (idx 2): 0.5 * i = 0.5I
    check("InverseFourier({0, 1, 0, 0}, {2})", //
        "{3.06162*10^-17+I*0.5}");

    // Unsorted and repeated indices
    check("InverseFourier({0, 1, 0, 0}, {4, 2, 4})", //
        "{-9.18485*10^-17+I*(-0.5),3.06162*10^-17+I*0.5,-9.18485*10^-17+I*(-0.5)}");

    // Extraction with Complex input
    // Reversing the Fourier test logic:
    // Fourier({1, 2, 0, 0}) -> {1.5, 0.5+I, -0.5, 0.5-I}
    // Therefore InverseFourier({1.5, 0.5+I, -0.5, 0.5-I}) -> {1.0, 2.0, 0.0, 0.0}
    check("InverseFourier({1.5, 0.5+I, -0.5, 0.5-I}, {1, 2})", //
        "{1.0,I*8.32667*10^-17}");

    // Extraction with FourierParameters -> {1, 1}
    // Formula: 1/n^((1+a)/2) * Sum[...] = 1/n * Sum[...]
    // Input {1, 0, 0, 0}, n=4. Scale 1/4 = 0.25.
    check("InverseFourier({1, 0, 0, 0}, {1, 2}, FourierParameters -> {1, 1})", //
        "{0.25,0.25}");

    // Extraction with FourierParameters -> {-1, 1} (Data Analysis convention)
    // Formula: 1/n^((1+a)/2) * Sum[...] = 1/n^0 * Sum[...] = 1 * Sum[...]
    // Input {1, 0, 0, 0}, n=4. Scale 1.
    check("InverseFourier({1, 0, 0, 0}, {1, 2}, FourierParameters -> {-1, 1})", //
        "{1.0,1.0}");

    // Larger list specific positions
    // InverseFourier of {1, 2, 3, 4} (n=4)
    // Scale 0.5. Sum = 10 -> DC = 5.0.
    // Index 2 (k=1): 0.5 * (1 + 2i - 3 - 4i) = -1 - I
    // Index 3 (k=2): 0.5 * (1 - 2 + 3 - 4) = -1
    // Index 4 (k=3): 0.5 * (1 - 2i - 3 + 4i) = -1 + I
    check("InverseFourier({1, 2, 3, 4}, {1, 2, 3, 4})", //
        "{5.0,-1.0+I*(-1.0),-1.0+I*4.89859*10^-16,-1.0+I*1.0}");

    // a length which is no power of 2, and FourierParameters
    check("InverseFourier({1, 2, 3, 4, 5}, {2, 5})", //
        "{-1.11803+I*(-1.53884),-1.11803+I*1.53884}");
    check("InverseFourier({1, 2, 3}, {2}, FourierParameters -> {1, -1})", //
        "{-0.5+I*0.288675}");

    // a negative position counts from the end
    check("InverseFourier({1, 2, 3, 4}, {-1})", //
        "{-1.0+I*1.0}");
    check("Fourier({1, 2, 3, 4}, {-1})", //
        "{-1.0+I*1.0}");
  }

  @Test
  public void testSpectrogramArray() {
    check("d1 = Table(Sin(Pi/4*3*n), {n, 0, 7})", //
        "{0,1/Sqrt(2),-1,1/Sqrt(2),0,-1/Sqrt(2),1,-1/Sqrt(2)}");
    check("SpectrogramArray(d1, 4) // MatrixForm ", //
        "{{0.414214,1.0,-2.41421,1.0},\n"//
            + " {0.414214,I*1.0,2.41421,I*(-1.0)},\n"//
            + " {-1.0,-1.0+I*(-1.41421),-1.0,-1.0+I*1.41421},\n"//
            + " {1.0,1.41421+I*1.0,-1.0,1.41421+I*(-1.0)},\n"//
            + " {-0.414214,-1.0,2.41421,-1.0},\n"//
            + " {-1.12132,I*(-1.70711),-1.70711,I*1.70711},\n"//
            + " {-1.12132,1.70711,1.70711,1.70711},\n"//
            + " {-2.82843,0.0,0.0,0.0}}");
    // without a length the partitions of ShortTimeFourier
    check("Map(Dimensions(SpectrogramArray(N(Range(#)))) &, {16, 100, 300})", //
        "{{6,8},{20,16},{28,32}}");
    // with a given length the partitions also start at every third of it, rounded
    check("{Dimensions(SpectrogramArray(N(Range(20)), 9)), "
        + "Dimensions(SpectrogramArray(N(Range(20)), 5)), Dimensions(SpectrogramArray(N(Range(9)), 2))}", //
        "{{7,9},{10,5},{9,2}}");
    check("Chop(SpectrogramArray({1., 0., -1., 2., 0., 1.}, 3))", //
        "{{0,1.5+I*(-0.866025),1.5+I*0.866025},{1.0,-0.5+I*2.59808,-0.5+I*(-2.59808)},"
            + "{1.0,-2.0+I*(-1.73205),-2.0+I*1.73205},{3.0,1.5+I*0.866025,1.5+I*(-0.866025)},"
            + "{2.0,-1.0,-1.0},{3.0,\n0,0}}");
    // a partition longer than the data
    check("SpectrogramArray({1., 2., 3.}, 4)", //
        "SpectrogramArray({1.0,2.0,3.0},4)");
    check("SpectrogramArray(d1, 4,2) // MatrixForm ", //
        "{{0.414214,1.0,-2.41421,1.0},\n"//
            + " {-1.0,-1.0+I*(-1.41421),-1.0,-1.0+I*1.41421},\n"//
            + " {-0.414214,-1.0,2.41421,-1.0},\n"//
            + " {-1.12132,1.70711,1.70711,1.70711}}");
  }

  @Test
  public void testPeriodogramArray() {
    check("PeriodogramArray({0, 1, 0, -1, 0, 1, 1, -1}, 4)", //
        "{0.125,1.125,0.125,1.125}");
    check("PeriodogramArray({0, 1, 0, -1, 0, 1, 1, -1}, 4, 2)", //
        "{0.0833333,1.08333,0.0833333,1.08333}");
    check("PeriodogramArray({0, 1, 0, -1, 0, 1, 1, -1}, 4, 2, {.5, 1, 1, .2})", //
        "{0.657933,0.774381,0.19214,0.774381}");
    check("PeriodogramArray({0, 1, 0, -1, 0, 1, 1, -1}, 4, 2, HammingWindow)", //
        "{0.84538,0.775841,0.261247,0.775841}");
  }

  /** The windows with machine numbers, inside and outside of their support. */
  @Test
  public void testWindowFunctionsNumeric() {
    check("{LanczosWindow(0), LanczosWindow(0.0), LanczosWindow(1/4)}", //
        "{1,1.0,2/Pi}");
    check("Map(#(0.25)&, {BartlettWindow, BlackmanWindow, HammingWindow, ParzenWindow})", //
        "{0.5,0.34,0.543478,0.25}");
    check("Map(#(-0.25)&, {BartlettWindow, BlackmanWindow, HammingWindow, ParzenWindow})", //
        "{0.5,0.34,0.543478,0.25}");
    check("Map(#(0.75) == 0&, {BartlettWindow, BlackmanHarrisWindow, BlackmanNuttallWindow, "
        + "BlackmanWindow, DirichletWindow, FlatTopWindow, GaussianWindow, HammingWindow, "
        + "NuttallWindow, ParzenWindow, TukeyWindow})//Union", //
        "{True}");
    check("{DirichletWindow(0.25), HammingWindow(0.75), CosineWindow(0.75)}", //
        "{1.0,0.0,0.0}");
  }
}
