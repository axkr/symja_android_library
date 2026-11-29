package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The discrete wavelet transforms, their data object and the discrete wavelet families. */
public class WaveletTransformsTest extends ExprEvaluatorTestCase {

  @Test
  public void testDiscreteWaveletTransform() {
    check("DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2)[{0,_}]", //
        "{{0,0}->{12.0,8.0},{0,1}->{-2.0,0.0}}");
    check("DiscreteWaveletTransform({{7,3},{5,9}})[All]", //
        "{{0}->{{12.0}},{1}->{{0.0}},{2}->{{-2.0}},{3}->{{4.0}}}");
    check(
        "Normal(DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),2,WorkingPrecision->Infinity))", //
        "{{0}->{5*Sqrt(2),7*Sqrt(2)},{1}->{2*Sqrt(2),-2*Sqrt(2)},{0,0}->{12},{0,1}->{-2}}");
    check("Normal(DiscreteWaveletTransform({u,v,w,z},HaarWavelet(),1))", //
        "{{0}->{Sqrt(2)*(u/2+v/2),Sqrt(2)*(w/2+z/2)},{1}->{Sqrt(2)*(u/2-v/2),Sqrt(2)*(w/2-z/\n"
            + "2)}}");
    // invalid arguments
    check("DiscreteWaveletTransform({{1,2},{3}})", //
        "DiscreteWaveletTransform({{1,2},{3}})");
    check("DiscreteWaveletTransform({1,2,3,4},HaarWavelet(),0)", //
        "DiscreteWaveletTransform({1,2,3,4},HaarWavelet(),0)");
    check("DiscreteWaveletTransform({1,2,3,4},foo)", //
        "DiscreteWaveletTransform({1,2,3,4},foo)");
    check("Head(DiscreteWaveletTransform({a,b,c,d},SymletWavelet(4)))", //
        "DiscreteWaveletTransform");
    check("Head(StationaryWaveletPacketTransform(Range(1000),HaarWavelet(),25))", //
        "StationaryWaveletPacketTransform");
  }

  @Test
  public void testDiscreteWaveletData() {
    check(
        "dwd=DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2);"
            + "{dwd[\"Refinement\"],dwd[\"BasisIndex\"],dwd[\"DataDimensions\"],dwd[\"Padding\"]}", //
        "{2,{{1},{0,1},{0,0}},{8},Periodic}");
    check("DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2)[\"Dimensions\"]", //
        "{{0}->{4},{1}->{4},{0,0}->{2},{0,1}->{2}}");
    check("DiscreteWaveletTransform({7.,3.,5.,9.},HaarWavelet(),2)[{0,1},\"Inverse\"]", //
        "{-1.0,-1.0,1.0,1.0}");
    check("DiscreteWaveletTransform({1,2,3,4},LiftingFilterData(HaarWavelet()),1)[\"Wavelet\"]", //
        "HaarWavelet()");
    check("DiscreteWaveletData(1,2,3,4)[\"Refinement\"]", //
        "DiscreteWaveletData(1,2,3,4)[Refinement]");
  }

  @Test
  public void testInverseWaveletTransform() {
    check(
        "InverseWaveletTransform(DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),2,"
            + "WorkingPrecision->Infinity))", //
        "{7,3,5,9}");
    check("Simplify(InverseWaveletTransform(DiscreteWaveletTransform({u,v,w,z,y},"
        + "HaarWavelet(),2)))", //
        "{u,v,w,z,y}");
    check(
        "Simplify(InverseWaveletTransform(DiscreteWaveletTransform({a,b,c,d,e,f},"
            + "DaubechiesWavelet(2),1)))", //
        "{a,b,c,d,e,f}");
    check("InverseWaveletTransform(DiscreteWaveletTransform({7.,3.,5.,9.},HaarWavelet(),2),"
        + "Automatic,{0,0})", //
        "{6.0,6.0,6.0,6.0}");
    check("InverseWaveletTransform(DiscreteWaveletTransform({7.,3.,5.,9.},HaarWavelet(),2),"
        + "Automatic,{{1},{0,1}})", //
        "{1.0,-3.0,-1.0,3.0}");
    check(
        "data={7,3,5,9,2,6,4,4,1,8,2,5};Table(Max(Abs(InverseWaveletTransform("
            + "DiscreteWaveletTransform(N(data),w))-data))<10^(-9),{w,{DaubechiesWavelet(3),"
            + "SymletWavelet(5),CoifletWavelet(2),BiorthogonalSplineWavelet(3,3),"
            + "ReverseBiorthogonalSplineWavelet(5,1),CDFWavelet(),CDFWavelet(\"5/3\")}})", //
        "{True,True,True,True,True,True,True}");
    check(
        "data={7,3,5,9,2,6,4,4,1};Table(Max(Abs(InverseWaveletTransform("
            + "DiscreteWaveletTransform(N(data),DaubechiesWavelet(2),2,Padding->p))-data))<10^(-9),"
            + "{p,{\"Periodic\",\"Reflected\",\"Reversed\",\"Fixed\",0}})", //
        "{True,True,True,True,True}");
    check(
        "m=Table(i*i+3*j,{i,5},{j,6});Table(Max(Abs(Flatten(InverseWaveletTransform("
            + "f(N(m),SymletWavelet(3),2))-m)))<10^(-9),{f,{DiscreteWaveletTransform,"
            + "StationaryWaveletTransform,DiscreteWaveletPacketTransform,"
            + "StationaryWaveletPacketTransform,LiftingWaveletTransform}})", //
        "{True,True,True,True,True}");
    // undo the two deepest levels only
    check(
        "pd=InverseWaveletTransform(DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),3),"
            + "Automatic,2);{pd[\"Refinement\"],pd[\"BasisIndex\"],"
            + "Chop(InverseWaveletTransform(pd)-{7,3,5,9,2,6,4,4})}", //
        "{1,{{1},{0}},{0,0,0,0,0,0,0,0}}");
    check("InverseWaveletTransform(7)", //
        "InverseWaveletTransform(7)");
  }

  @Test
  public void testStationaryPacketAndLifting() {
    check("StationaryWaveletTransform({7,3,5,9},HaarWavelet(),1)[All]", //
        "{{0}->{8.0,5.0,4.0,7.0},{1}->{-1.0,-2.0,1.0,2.0}}");
    check(
        "Normal(StationaryWaveletTransform({u,v,w},HaarWavelet(),1,WorkingPrecision->Infinity))", //
        "{{0}->{u/2+w/2,u/2+v/2,v/2+w/2},{1}->{u/2-w/2,-u/2+v/2,-v/2+w/2}}");
    check("DiscreteWaveletPacketTransform({7,3,5,9},HaarWavelet(),2)[\"WaveletIndex\"]", //
        "{{0},{1},{0,0},{0,1},{1,0},{1,1}}");
    check("StationaryWaveletPacketTransform({7,3,5,9},HaarWavelet(),2)[\"BasisIndex\"]", //
        "{{0,0},{0,1},{1,0},{1,1}}");
    check(
        "Normal(LiftingWaveletTransform({7,3,5,9},HaarWavelet(),1,WorkingPrecision->Infinity))", //
        "{{0}->{5*Sqrt(2),7*Sqrt(2)},{1}->{-2*Sqrt(2),2*Sqrt(2)}}");
    check("LiftingWaveletTransform(N(Range(24)))[\"Refinement\"]", //
        "3");
    check("Simplify(InverseWaveletTransform(LiftingWaveletTransform({{a,b},{c,d}})))", //
        "{{a,b},{c,d}}");
  }

  @Test
  public void testWaveletThreshold() {
    String data = "DiscreteWaveletTransform({7.,3.,5.,9.,2.,8.},HaarWavelet(),1)";
    check("WaveletThreshold(" + data + ",{\"Soft\",2.})[{1},\"Values\"]", //
        "{{0.828427,-0.828427,-2.24264}}");
    check("WaveletThreshold(" + data + ",{\"Hard\",3.})[{1},\"Values\"]", //
        "{{0.0,0.0,-4.24264}}");
    check("WaveletThreshold(" + data + ",{\"LargestCoefficients\",2})[{1},\"Values\"]", //
        "{{2.82843,-2.82843,-4.24264}}");
    check("WaveletThreshold(" + data + ")[\"ThresholdValues\"]", //
        "{{1}->3.96912}");
    check("Head(WaveletThreshold(" + data + ",\"Bogus\"))", //
        "WaveletThreshold");
  }

  @Test
  public void testWaveletMapIndexed() {
    check("WaveletMapIndexed(2*#1&,DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),1),{1})[All]", //
        "{{0}->{7.07107,9.89949},{1}->{5.65685,-5.65685}}");
    check("WaveletMapIndexed(#2&,DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),1))[All]", //
        "{{0}->{0},{1}->{1}}");
  }

  @Test
  public void testWaveletBestBasis() {
    check(
        "b=WaveletBestBasis(DiscreteWaveletPacketTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2));"
            + "{b[\"BasisIndex\"],Chop(InverseWaveletTransform(b)-{7,3,5,9,2,6,4,4})}", //
        "{{{0,0},{0,1},{1,0},{1,1}},{0,0,0,0,0,0,0,0}}");
    check("WaveletBestBasis(DiscreteWaveletPacketTransform(Table(3.,{8})))[\"BasisIndex\"]", //
        "{{0,0,0},{0,0,1},{0,1},{1}}");
    check("Head(WaveletBestBasis(DiscreteWaveletTransform({1,2,3,4})))", //
        "WaveletBestBasis");
  }

  @Test
  public void testFilterCoefficients() {
    // odd orders: the indices of the filters with negative exponents
    check(
        "WaveletFilterCoefficients(BiorthogonalSplineWavelet(3,3),\"PrimalLowpass\","
            + "WorkingPrecision->Infinity)", //
        "{{-3,3/64},{-2,-9/64},{-1,-7/64},{0,45/64},{1,45/64},{2,-7/64},{3,-9/64},{4,3/64}}");
    check(
        "WaveletFilterCoefficients(BiorthogonalSplineWavelet(3,3),\"DualLowpass\","
            + "WorkingPrecision->Infinity)", //
        "{{-1,1/8},{0,3/8},{1,3/8},{2,1/8}}");
    check(
        "WaveletFilterCoefficients(CDFWavelet(\"5/3\"),{\"PrimalHighpass\",\"DualLowpass\"},"
            + "WorkingPrecision->Infinity)", //
        "{{{-1,1/8},{0,1/4},{1,-3/4},{2,1/4},{3,1/8}},{{-2,-1/8},{-1,1/4},{0,3/4},{1,1/4},{\n"
            + "2,-1/8}}}");
    check("WaveletFilterCoefficients(ShannonWavelet(3))", //
        "{{-3,-0.106103},{-2,0.0},{-1,0.31831},{0,0.5},{1,0.31831},{2,0.0},{3,-0.106103}}");
    check("WaveletFilterCoefficients(MeyerWavelet(2,2))", //
        "{{-2,-0.0278821},{-1,0.312786},{0,0.529475},{1,0.312786},{2,-0.0278821}}");
    // Coiflets: sum, norm, vanishing moments of the scaling and the wavelet function
    check(
        "Table(h=WaveletFilterCoefficients(CoifletWavelet(n))[[All,2]];k=Range(-2*n,4*n-1);"
            + "{Chop(Total(h)-1),Chop(Total(h^2)-1/2),Chop(k.h,10^(-8)),Chop(Total((-1)^k*h))},"
            + "{n,1,5})", //
        "{{0,0,0,0},{0,0,0,0},{0,0,0,0},{0,0,0,0},{0,0,0,0}}");
    check("WaveletFilterCoefficients(MeyerWavelet(3),\"Properties\")", //
        "{PrimalLowpass,PrimalHighpass}");
    check("WaveletFilterCoefficients(HaarWavelet(),\"LiftingFilter\")[\"PrimalLowpass\"]", //
        "{{0,0.5},{1,0.5}}");
    check("WaveletFilterCoefficients(SymletWavelet(25))", //
        "WaveletFilterCoefficients(SymletWavelet(25))");
  }

  @Test
  public void testScalingAndWaveletFunctions() {
    check("{WaveletPhi(ShannonWavelet(),x),WaveletPsi(ShannonWavelet(),1/2),"
        + "WaveletPhi(ShannonWavelet(),2)}", //
        "{Sinc(Pi*x),1,0}");
    check("{WaveletPhi(MeyerWavelet(2),0.25),WaveletPsi(MeyerWavelet(2),-0.5)}", //
        "{0.93793,1.17685}");
    check("{WaveletPhi(CoifletWavelet(),1.0),WaveletPhi(CoifletWavelet(),20.0)}", //
        "{0.000750387,0.0}");
  }
}
