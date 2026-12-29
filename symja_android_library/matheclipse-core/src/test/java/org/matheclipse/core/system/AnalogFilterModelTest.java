package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The analog filter models of the order or the attenuations. */
public class AnalogFilterModelTest extends ExprEvaluatorTestCase {

  @Test
  public void testLowpassAttenuation() {
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=ButterworthFilterModel({\"Lowpass\",{3.0,4.5},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,0.01,3.0,0.13}))<1.5001, "
        + "Min(Table(att(mm,w),{w,4.5,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev1FilterModel({\"Lowpass\",{3.0,4.5},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,0.01,3.0,0.13}))<1.5001, "
        + "Min(Table(att(mm,w),{w,4.5,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev2FilterModel({\"Lowpass\",{3.0,4.5},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,0.01,3.0,0.13}))<1.5001, "
        + "Min(Table(att(mm,w),{w,4.5,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=EllipticFilterModel({\"Lowpass\",{3.0,4.5},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,0.01,3.0,0.13}))<1.5001, "
        + "Min(Table(att(mm,w),{w,4.5,40.0,0.31}))>31.999}", //
        "{True,True}");
  }

  @Test
  public void testHighpassAttenuation() {
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=ButterworthFilterModel({\"Highpass\",{3.0,4.5},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,4.5,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,0.01,3.0,0.13}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev1FilterModel({\"Highpass\",{3.0,4.5},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,4.5,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,0.01,3.0,0.13}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev2FilterModel({\"Highpass\",{3.0,4.5},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,4.5,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,0.01,3.0,0.13}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=EllipticFilterModel({\"Highpass\",{3.0,4.5},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,4.5,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,0.01,3.0,0.13}))>31.999}", //
        "{True,True}");
  }

  @Test
  public void testBandpassAttenuation() {
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=ButterworthFilterModel({\"Bandpass\",{1.5,2.5,5.0,8.0},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,2.5,5.0,0.1}))<1.5001, "
        + "Min(Table(att(mm,w),{w,8.0,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev1FilterModel({\"Bandpass\",{1.5,2.5,5.0,8.0},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,2.5,5.0,0.1}))<1.5001, "
        + "Min(Table(att(mm,w),{w,8.0,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev2FilterModel({\"Bandpass\",{1.5,2.5,5.0,8.0},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,2.5,5.0,0.1}))<1.5001, "
        + "Min(Table(att(mm,w),{w,8.0,40.0,0.31}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=EllipticFilterModel({\"Bandpass\",{1.5,2.5,5.0,8.0},{32,1.5}},s); "
        + "{Max(Table(att(mm,w),{w,2.5,5.0,0.1}))<1.5001, "
        + "Min(Table(att(mm,w),{w,8.0,40.0,0.31}))>31.999}", //
        "{True,True}");
  }

  @Test
  public void testBandstopAttenuation() {
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=ButterworthFilterModel({\"Bandstop\",{1.5,2.5,5.0,8.0},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,8.0,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,2.5,5.0,0.1}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev1FilterModel({\"Bandstop\",{1.5,2.5,5.0,8.0},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,8.0,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,2.5,5.0,0.1}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=Chebyshev2FilterModel({\"Bandstop\",{1.5,2.5,5.0,8.0},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,8.0,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,2.5,5.0,0.1}))>31.999}", //
        "{True,True}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "mm=EllipticFilterModel({\"Bandstop\",{1.5,2.5,5.0,8.0},{1.5,32}},s); "
        + "{Max(Table(att(mm,w),{w,8.0,40.0,0.31}))<1.5001, "
        + "Min(Table(att(mm,w),{w,2.5,5.0,0.1}))>31.999}", //
        "{True,True}");
  }

  @Test
  public void testHalfPowerAtCutoff() {
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "Table(Round(1000*att(ff(4,s),1.0)),{ff,{ButterworthFilterModel,Chebyshev1Filte"
        + "rModel,Chebyshev2FilterModel,EllipticFilterModel,BesselFilterModel}})", //
        "{3010,3010,3010,3010,3010}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "Table(Round(1000*att(ff({\"Lowpass\",3,7.0},s),7.0)),{ff,{Chebyshev1FilterModel,"
        + "Chebyshev2FilterModel,EllipticFilterModel,BesselFilterModel}})", //
        "{3010,3010,3010,3010}");
    check("att(m_,w_):=-20*Log10(Abs(First(Flatten({m(I*w)})))); "
        + "Table(Round(1000*{att(ff({\"Bandpass\",2,{2.0,5.0}},s),2.0),att(ff({\"Bandpass\",2"
        + ",{2.0,5.0}},s),5.0)}),{ff,{Chebyshev1FilterModel,Chebyshev2FilterModel,Ellipti"
        + "cFilterModel,BesselFilterModel}})", //
        "{{3010,3010},{3010,3010},{3010,3010},{3010,3010}}");
  }

  @Test
  public void testBesselPolynomial() {
    // the ratios of the coefficients of 15+15*x+6*x^2+x^3 do not depend on the scale
    check("mm=BesselFilterModel(3,s); "
        + "poly=Denominator(Together(First(Flatten({mm(s)})))); "
        + "cc=CoefficientList(poly,s); Chop(cc[[2]]^2/(cc[[1]]*cc[[3]])-15/6)", //
        "0");
  }

  @Test
  public void testInvalidSpecification() {
    check("BesselFilterModel(0,s)", //
        "BesselFilterModel(0,s)");
    check("EllipticFilterModel({\"Lowpass\",{5,4},{1,40}},s)", //
        "EllipticFilterModel({Lowpass,{5,4},{1,40}},s)");
    check("Chebyshev1FilterModel({\"Lowpass\",{4,5},{40,1}},s)", //
        "Chebyshev1FilterModel({Lowpass,{4,5},{40,1}},s)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testEllipticHighOrder() {
    check("Table(Abs(First(Flatten({EllipticFilterModel({n,N(1,50)},s)[I]})))^2-1/2,{n,{5"
        + ",16,17,20}})//Abs//Max//(#<10^(-15)&)", //
        "True");
    // the machine numbers next to the cutoff frequency
    check("gain(m_,w_):=Abs(First(Flatten({m[I*w]})))^2; Max(Table(Abs(gain(EllipticFilte"
        + "rModel(n,s),w)-gain(EllipticFilterModel({n,N(1,50)},s),Rationalize(w))),{n,{13"
        + ",20}},{w,{0.5,0.9,1.25}}))<10^(-10)", //
        "True");
    check("FreeQ(EllipticFilterModel(64,s),Indeterminate)&&Head(EllipticFilterModel(64,s)"
        + ")===TransferFunctionModel", //
        "True");
  }

  @Test
  public void testEllipticDigits() {
    // the coefficients for 30 digits agree with those for 45 digits
    check("zz(d_):=First(Flatten({EllipticFilterModel({5,N(1,d)},s)[7/10]})); Abs(zz(30)-"
        + "zz(45))<10^(-27)", //
        "True");
  }

  @Test
  public void testExactBesselModel() {
    check("gain(m_,w_):=Abs(First(Flatten({m[I*w]})))^2; Table(FreeQ(BesselFilterModel({n"
        + ",1},s),_Real),{n,{3,5,8}})", //
        "{True,True,True}");
    check("gain(m_,w_):=Abs(First(Flatten({m[I*w]})))^2; Abs(N(gain(BesselFilterModel({6,"
        + "1},s),1),40)-1/2)<10^(-35)", //
        "True");
  }

  @Test
  public void testDescendingBandEdges() {
    check("Chebyshev1FilterModel({\"Bandpass\",2,{5,2}},s)", //
        "Chebyshev1FilterModel({Bandpass,2,{5,2}},s)");
    check("ButterworthFilterModel({\"Bandstop\",1,{4.0,4}},s)", //
        "ButterworthFilterModel({Bandstop,1,{4.0,4}},s)");
    // symbolic edges
    check("Head(ButterworthFilterModel({\"Bandpass\",1,{a,b}},s))", //
        "TransferFunctionModel");
  }
}
