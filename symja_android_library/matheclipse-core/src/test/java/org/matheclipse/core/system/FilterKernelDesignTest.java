package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The kernels of filters with a finite impulse response, HannPoissonWindow and CepstrumArray. */
public class FilterKernelDesignTest extends ExprEvaluatorTestCase {

  @Test
  public void testLeastSquaresIdealResponse() {
    check("LeastSquaresFilterKernel({\"Lowpass\",Pi/3},5,WorkingPrecision->Infinity)", //
        "{Sqrt(3)/(4*Pi),Sqrt(3)/(2*Pi),1/3,Sqrt(3)/(2*Pi),Sqrt(3)/(4*Pi)}");
    // lowpass and highpass add up to the unit impulse
    check("Chop(LeastSquaresFilterKernel({\"Lowpass\",0.8},9)+LeastSquaresFilterKernel({\"Hi"
        + "ghpass\",0.8},9))", //
        "{0,0,0,0,1.0,0,0,0,0}");
    check("Chop(LeastSquaresFilterKernel({\"Bandpass\",{0.8,1.7}},7)+LeastSquaresFilterKern"
        + "el({\"Bandstop\",{0.8,1.7}},7))", //
        "{0,0,0,1.0,0,0,0}");
    check("Chop(LeastSquaresFilterKernel({\"Multiband\",{0.8,1.7},{0,1,0}},7)-LeastSquaresF"
        + "ilterKernel({\"Bandpass\",{0.8,1.7}},7))", //
        "{0,0,0,0,0,0,0}");
    check("LeastSquaresFilterKernel({\"Differentiator\",Pi},3)", //
        "{1.0,0.0,-1.0}");
    check("LeastSquaresFilterKernel({\"Lowpass\",4},5)", //
        "LeastSquaresFilterKernel({Lowpass,4},5)");
  }

  @Test
  public void testLeastSquaresIsMinimum() {
    check("hh=LeastSquaresFilterKernel({{{0,0.7},{1.2,Pi}},{1,0},{1,4}},7); "
        + "err(k_):=Module({rr},rr(w_):=Sum(k[[j+1]]*Cos((j-3)*w),{j,0,6}); "
        + "NIntegrate((rr(w)-1)^2,{w,0,0.7})+4*NIntegrate(rr(w)^2,{w,1.2,Pi})); "
        + "vv={0,0.001,0,0.002,0,0.001,0}; "
        + "{err(hh+vv)>err(hh),err(hh-vv)>err(hh),Abs(err(hh+vv)-err(hh-vv))<10^(-9)}", //
        "{True,True,True}");
  }

  @Test
  public void testEquirippleErrors() {
    // the weighted errors of both bands are equal
    check("hh=EquirippleFilterKernel({{{0,0.9},{1.3,Pi}},{1,0},{1,5}},31,\"GridDensity\"->3"
        + "2); rr(w_):=Sum(hh[[k+1]]*Cos((k-15)*w),{k,0,30}); "
        + "aa=Max(Table(Abs(rr(w)-1),{w,0.0,0.9,0.005})); "
        + "bb=Max(Table(5*Abs(rr(w)),{w,1.3,3.14,0.005})); {Abs(aa/bb-1)<0.02,aa<0.1}", //
        "{True,True}");
    check("hh=EquirippleFilterKernel({\"Differentiator\",{{0,2.2}},{2*Pi}},10); "
        + "rr(w_):=-Sum(hh[[k+1]]*Sin((k-9/2)*w),{k,0,9}); "
        + "Max(Table(Abs(rr(w)/w-1),{w,0.01,2.2,0.01}))<0.001", //
        "True");
    check("hh=EquirippleFilterKernel({\"Hilbert\",{{0.4,2.7}},{1}},15); "
        + "rr(w_):=-Sum(hh[[k+1]]*Sin((k-7)*w),{k,0,14}); "
        + "{Max(Abs(hh+Reverse(hh)))<10^(-12),Max(Table(Abs(rr(w)-1),{w,0.4,2.7,0.01}))<0.03}", //
        "{True,True}");
  }

  @Test
  public void testEquirippleTypes() {
    // the relative error of the slope is equal to the error in the stopband
    check("hh=EquirippleFilterKernel({\"Differentiator\",{{0,1.4},{2.1,Pi}},{3,0}},13); "
        + "rr(w_):=-Sum(hh[[k+1]]*Sin((k-6)*w),{k,0,12}); "
        + "aa=Max(Table(Abs(rr(w)*2*Pi/w-3),{w,0.01,1.4,0.005})); "
        + "bb=Max(Table(Abs(rr(w)),{w,2.1,3.14,0.005})); Abs(aa/bb-1)<0.02", //
        "True");
    check("Max(Abs(EquirippleFilterKernel({\"Multiband\",{{0,0.9},{1.3,Pi}},{1,0},{1,5}},9)"
        + "-EquirippleFilterKernel({{{0,0.9},{1.3,Pi}},{1,0},{1,5}},9)))", //
        "0.0");
    check("EquirippleFilterKernel({\"Hilbert\",{0.4,2.7}},15)", //
        "EquirippleFilterKernel({Hilbert,{0.4,2.7}},15)");
    check("EquirippleFilterKernel({},15)", //
        "EquirippleFilterKernel({},15)");
  }

  @Test
  public void testFrequencySampling() {
    // the frequency response has the given values
    check("Chop(Table(Sum(kk[[j+1]]*Cos((j-3)*2*Pi*f/7),{j,0,6}),{f,0,3})/.kk->FrequencyS"
        + "amplingFilterKernel({1,1,1/2,0}))", //
        "{1.0,1.0,0.5,0}");
    check("kk=FrequencySamplingFilterKernel({1,1,1/2,0}); "
        + "Chop(Table(Sum(kk[[j+1]]*Cos((j-3)*2*Pi*f/7.0),{j,0,6}),{f,0,3}))", //
        "{1.0,1.0,0.5,0}");
    check("kk=FrequencySamplingFilterKernel({1,1/2,0},2); "
        + "Chop(Table(Sum(kk[[j+1]]*Cos((j-5/2)*2*Pi*f/6.0),{j,0,5}),{f,0,2}))", //
        "{1.0,0.5,0}");
    check("kk=FrequencySamplingFilterKernel({1,1/2,0,0},\"Shifted\"->True); "
        + "Chop(Table(Sum(kk[[j+1]]*Cos((j-3)*Pi*(2*f+1)/7.0),{j,0,6}),{f,0,2}))", //
        "{1.0,0.5,0}");
    check("Total(FrequencySamplingFilterKernel({1,0,0},WorkingPrecision->Infinity))", //
        "1");
  }

  @Test
  public void testHannPoissonWindow() {
    check("HannPoissonWindow({0,1/4,-1/3,1/2,3})", //
        "{1,1/(2*Sqrt(E)),1/(4*E^(2/3)),0,0}");
    check("HannPoissonWindow(1/4,3)", //
        "1/(2*E^(3/2))");
    check("HannPoissonWindow(0.1,0)-HannWindow(0.1)", //
        "0.0");
  }

  @Test
  public void testCepstrumArray() {
    check("data={2,3,5,9,4}; Max(Abs(CepstrumArray(data,\"Real\")-Re(InverseFourier(Log(Abs"
        + "(Fourier(data,FourierParameters->{1,-1}))),FourierParameters->{1,-1}))))<10^(-"
        + "9)", //
        "True");
    // the machine epsilon is added before the logarithm
    check("{aa,bb}={Log(36.0),Log($MachineEpsilon)}; "
        + "Max(Abs(CepstrumArray({2,2,2})-{(aa+2*bb)^2,(aa-bb)^2,(aa-bb)^2}/9))<10^(-9)", //
        "True");
    check("{aa,bb}={Log(6.0),Log($MachineEpsilon)}; "
        + "Max(Abs(CepstrumArray({2,2,2},\"Real\")-{aa+2*bb,aa-bb,aa-bb}/3))<10^(-9)", //
        "True");
    // a zero in the spectrum keeps the precision
    check("Precision(CepstrumArray(N({2,2,2},30)))>28", //
        "True");
    // small values
    check("data=10.0^(-9)*{3,1,4,1}; ee=$MachineEpsilon; "
        + "pp=Log(Abs(Fourier(data,FourierParameters->{1,-1}))^2+ee); "
        + "Max(Abs(CepstrumArray(data)-Abs(InverseFourier(pp,FourierParameters->{1,-1}))^2))<10^(-9)", //
        "True");
    check("Max(Abs(CepstrumArray(N({2,2,2},30))-CepstrumArray({2,2,2})))<10^(-9)", //
        "True");
  }

  @Test
  public void testEmptySpecification() {
    check("LeastSquaresFilterKernel({},7)", //
        "LeastSquaresFilterKernel({},7)");
    check("LeastSquaresFilterKernel({{},{2}},7)", //
        "LeastSquaresFilterKernel({{},{2}},7)");
  }

  @Test
  public void testInterpolatedWorkingPrecision() {
    check("Length(FrequencySamplingFilterKernel({{0,2,Pi},{1,1/2,0}},5))", //
        "5");
    // only machine numbers are possible
    check("FrequencySamplingFilterKernel({{0,2,Pi},{1,1/2,0}},5,WorkingPrecision->25)", //
        "FrequencySamplingFilterKernel({{0,2,Pi},{1,1/2,0}},5,WorkingPrecision->25)");
  }

  @Test
  public void testCepstrumArrayPrecision() {
    check("Min(Map(Precision,CepstrumArray(N({2,3,5,9},30))))>25", //
        "True");
    check("Max(Abs(CepstrumArray(N({2,3,5,9},30))-CepstrumArray(N({2,3,5,9},45))))<10^(-2"
        + "6)", //
        "True");
  }

  @Test
  public void testLeastSquaresTimeLimit() {
    check("TimeConstrained(LeastSquaresFilterKernel({{{0,1},{1.3,Pi}},{1,0}},2047),1/10,l"
        + "imited)", //
        "limited");
  }

  @Test
  public void testFrequencySamplingAntisymmetric() {
    // the samples begin at the first frequency above 0
    check("kk=FrequencySamplingFilterKernel({1,1/2,1/5},3); {Length(kk),"
        + "Chop(Table(Sum(kk[[j+1]]*Sin((j-3)*2*Pi*f/7.0),{j,0,6}),{f,0,3}))}", //
        "{7,{0,-1.0,-0.5,-0.2}}");
    // the last one is the frequency Pi
    check("kk=FrequencySamplingFilterKernel({1,1/2,1/4},4); {Length(kk),"
        + "Chop(Table(Sum(kk[[j+1]]*Sin((j-5/2)*2*Pi*f/6.0),{j,0,5}),{f,0,3}))}", //
        "{6,{0,-1.0,-0.5,-0.25}}");
    check("kk=FrequencySamplingFilterKernel({1,1/2},3,\"Shifted\"->True); {Length(kk),"
        + "Chop(Table(Sum(kk[[j+1]]*Sin((j-2)*Pi*(2*f+1)/5.0),{j,0,4}),{f,0,1}))}", //
        "{5,{-1.0,-0.5}}");
    check("kk=FrequencySamplingFilterKernel({1,1/2},4,\"Shifted\"->True); {Length(kk),"
        + "Chop(Table(Sum(kk[[j+1]]*Sin((j-3/2)*Pi*(2*f+1)/4.0),{j,0,3}),{f,0,1}))}", //
        "{4,{-1.0,-0.5}}");
    check("FrequencySamplingFilterKernel({1,2},4,WorkingPrecision->Infinity)", //
        "{1/4*(-2+Sqrt(2)),1/4*(2+Sqrt(2)),1/4*(-2-Sqrt(2)),1/4*(2-Sqrt(2))}");
  }

  @Test
  public void testFrequencySamplingDigits() {
    check("FrequencySamplingFilterKernel({2,2,2},WorkingPrecision->30)", "{0,0,2,0,0}");
    check("FrequencySamplingFilterKernel({0,0},WorkingPrecision->30)", "{0,0,0}");
    check("a={1,2/3,Sqrt(2),-1/5};"
        + "Max(Abs(Flatten(Table(N(FrequencySamplingFilterKernel(a,m,\"Shifted\"->s,"
        + "WorkingPrecision->Infinity),40)-FrequencySamplingFilterKernel(a,m,\"Shifted\"->s,"
        + "WorkingPrecision->40),{m,4},{s,{False,True}}))))<10^-37", "True");
    check("a=Table(1/(k+2),{k,300});k=TimeConstrained("
        + "FrequencySamplingFilterKernel(a,WorkingPrecision->30),20,limited);"
        + "{Length(k),Max(Abs(k-FrequencySamplingFilterKernel(a)))<10^-15,Precision(k[[7]])}",
        "{599,True,30}");
    // the amplitudes don't have more digits
    check("MachineNumberQ(First(FrequencySamplingFilterKernel({1.5,2},WorkingPrecision->30)))",
        "True");
    check("TimeConstrained(FrequencySamplingFilterKernel(ConstantArray(1,3000),"
        + "WorkingPrecision->Infinity),0.5,limited)", "limited");
  }

  @Test
  public void testLeastSquaresBandsAutomaticPrecision() {
    check("s={{{0,1},{2,Pi}},{1,0}};LeastSquaresFilterKernel(s,7,WorkingPrecision->Automatic)=="
        + "LeastSquaresFilterKernel(s,7)", "True");
  }
}
