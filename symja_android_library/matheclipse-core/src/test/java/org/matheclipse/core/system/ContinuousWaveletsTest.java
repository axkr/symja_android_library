package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The continuous wavelets, their transform and data object, and the wavelet plots. */
public class ContinuousWaveletsTest extends ExprEvaluatorTestCase {

  @Test
  public void testContinuousWaveletFamilies() {
    check("WaveletPsi(MexicanHatWavelet(2),t)", //
        "(Sqrt(2/3)*(1-t^2/4))/(E^(t^2/8)*Pi^(1/4))");
    check("WaveletPsi(PaulWavelet(1),t)", //
        "(I*2)/(Sqrt(2*Pi)*(1-I*t)^2)");
    check("WaveletPsi(GaborWavelet(5),t)", //
        "E^(I*5*t-t^2/2)/Pi^(1/4)");
    // the formulas and the machine numbers agree
    check(
        "Table(Chop(N(WaveletPsi(w,13/10))-WaveletPsi(w,1.3)),"
            + "{w,{MexicanHatWavelet(),DGaussianWavelet(5),MorletWavelet(),PaulWavelet(3),"
            + "GaborWavelet(2)}})", //
        "{0,0,0,0,0}");
    // the Mexican hat of width 1 is the second derivative of the Gauss function
    check("Chop(WaveletPsi(MexicanHatWavelet(1),0.7)-WaveletPsi(DGaussianWavelet(2),0.7))", //
        "0");
    check("Head(WaveletPsi(MexicanHatWavelet(-1),0.7))", //
        "WaveletPsi");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testContinuousWaveletNorms() {
    // all wavelets have the norm 1
    check(
        "Table(Chop(NIntegrate(Abs(WaveletPsi(w,t))^2,{t,-12,12})-1,10^(-5)),"
            + "{w,{MexicanHatWavelet(3/2),DGaussianWavelet(3),PaulWavelet(2),GaborWavelet(4)}})", //
        "{0,0,0,0}");
  }

  @Test
  public void testContinuousWaveletTransform() {
    check(
        "c=ContinuousWaveletTransform(N(Range(32)));{c[\"Octaves\"],c[\"Voices\"],c[\"Wavelet\"],"
            + "c[\"DataMean\"],Length(c[All]),Union(Length/@(c[All,\"Values\"]))}", //
        "{4,4,MexicanHatWavelet(1),16.5,16,{32}}");
    check(
        "c=ContinuousWaveletTransform({4.,1,6,2,9,3,5,8},DGaussianWavelet(2),{2,3});"
            + "{c[\"WaveletIndex\"],Chop(({1,1}/.c[\"Scales\"])-N(2^(1/3)*Sqrt(5/2)/(2*Pi)))}", //
        "{{{1,1},{1,2},{1,3},{2,1},{2,2},{2,3}},0}");
    // the transform in the Fourier domain: Sqrt(2*Pi*s) times the transform of the wavelet
    check(
        "x={4.,1,6,2,9,3,5,8};c=ContinuousWaveletTransform(x,DGaussianWavelet(2),{1,2});"
            + "s={1,1}/.c[\"Scales\"];w=2*Pi*Join(Range(0,4),Range(-3,-1))/8;"
            + "Chop(c[{1,1},\"Values\"][[1]]-Re(Fourier(Sqrt(2*Pi*s)*(s*w)^2*Exp(-(s*w)^2/2)/"
            + "Sqrt(Gamma(5/2))*Fourier(x,FourierParameters->{-1,1}),FourierParameters->{1,-1})))", //
        "{0,0,0,0,0,0,0,0}");
    // the Morlet transform is complex
    check("Head(ContinuousWaveletTransform({4.,1,6,2},MorletWavelet(),{1,1})[{1,1},\"Values\"][[1,1]])", //
        "Complex");
    check("Normal(ContinuousWaveletTransform({1,2,3,4},MexicanHatWavelet(),{1,1}))[[All,1]]", //
        "{{1,1}}");
    check("Length(ContinuousWaveletTransform(N(Range(16)))[{_,2}])", //
        "3");
    check("Head(ContinuousWaveletTransform({1}))", //
        "ContinuousWaveletTransform");
    check("Head(ContinuousWaveletTransform({1,2,3,4},HaarWavelet()))", //
        "ContinuousWaveletTransform");
    check("Head(ContinuousWaveletTransform({1,2,3,4},MexicanHatWavelet(),{0,4}))", //
        "ContinuousWaveletTransform");
  }

  @Test
  public void testInverseContinuousWaveletTransform() {
    check(
        "data=Table(N(Sin(2*Pi*k/16)+Cos(2*Pi*k/5)/2),{k,0,63});"
            + "Table(Max(Abs(InverseContinuousWaveletTransform("
            + "ContinuousWaveletTransform(data,w))-data))<0.01,{w,{MexicanHatWavelet(),"
            + "DGaussianWavelet(1),MorletWavelet(),PaulWavelet(4),GaborWavelet(6)}})", //
        "{True,True,True,True,True}");
    check("InverseContinuousWaveletTransform(7)", //
        "InverseContinuousWaveletTransform(7)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLongDataAndHalfSampleRate() {
    // a length which is no power of two
    check(
        "c=ContinuousWaveletTransform(Table(N(Sin(k/9)),{k,20001}));"
            + "{c[\"Octaves\"],Length(c[{1,1},\"Values\"][[1]])}", //
        "{13,20001}");
    check("Head(ContinuousWaveletTransform(N(Range(1001)),Automatic,{20,100}))", //
        "ContinuousWaveletTransform");
    // the highest frequency survives with real coefficients of an odd order wavelet
    check(
        "x={1.,-1,1,-1,1,-1,1,-1};"
            + "Chop(InverseContinuousWaveletTransform("
            + "ContinuousWaveletTransform(x,DGaussianWavelet(1)))-x)", //
        "{0,0,0,0,0,0,0,0}");
    check("Head(ContinuousWaveletTransform({1,2,3,4},Padding->\"Reflected\"))", //
        "ContinuousWaveletTransform");
    check("Head(ContinuousWaveletTransform({1,2,3,4},Padding->\"Periodic\"))", //
        "ContinuousWaveletData");
    // an odd derivative keeps the imaginary weight at half the sample rate of even lengths
    check(
        "v=Last(First(Normal(ContinuousWaveletTransform({2.,7,1,8},DGaussianWavelet(1),{1,1}))));"
            + "{Count(v,_Complex),Chop(Total(Im(v)))}", //
        "{4,0}");
    check("FreeQ(ContinuousWaveletTransform({2.,7,1,8,3},DGaussianWavelet(1),{1,1}),Complex)", //
        "True");
  }

  @Test
  public void testWaveletMapIndexed() {
    check(
        "c=ContinuousWaveletTransform({4.,1,6,2,9,3},MexicanHatWavelet(),{1,2});"
            + "m=WaveletMapIndexed(2*#1&,c,{1,1});"
            + "{Chop(m[{1,1},\"Values\"]-2*c[{1,1},\"Values\"]),"
            + "m[{1,2},\"Values\"]==c[{1,2},\"Values\"]}", //
        "{{{0,0,0,0,0,0}},True}");
  }

  @Test
  public void testWaveletPlots() {
    check(
        "d=DiscreteWaveletTransform(Table(N(Sin(n/3)),{n,32}),HaarWavelet(),3);"
            + "{Head(WaveletScalogram(d)),Head(WaveletListPlot(d)),"
            + "Head(WaveletScalogram(d,{0,_},#1&))}", //
        "{Graphics,Graphics,Graphics}");
    check("Head(WaveletScalogram(ContinuousWaveletTransform(N(Range(32)))))", //
        "Graphics");
    check(
        "m=DiscreteWaveletTransform(Table(N(Sin(i/3)*Cos(j/4)),{i,16},{j,16}),HaarWavelet(),2);"
            + "{Head(WaveletMatrixPlot(m)),Head(WaveletImagePlot(m,1))}", //
        "{Graphics,Graphics}");
    // the pyramid plots need the transform of a matrix
    check("Head(WaveletMatrixPlot(DiscreteWaveletTransform({1,2,3,4})))", //
        "WaveletMatrixPlot");
    // the list plots need the transform of a vector
    check("Head(WaveletScalogram(DiscreteWaveletTransform({{1,2},{3,4}})))", //
        "WaveletScalogram");
    check("WaveletListPlot(7)", //
        "WaveletListPlot(7)");
  }
}
