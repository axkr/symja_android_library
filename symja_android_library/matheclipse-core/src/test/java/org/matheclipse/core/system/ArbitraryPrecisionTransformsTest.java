package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Fourier</code> and the eigensystem of numbers with more than machine precision. */
public class ArbitraryPrecisionTransformsTest extends ExprEvaluatorTestCase {

  @Test
  public void testFourier() {
    check("Fourier({3.0`30,1,4,1},FourierParameters->{1,-1})", //
        "{9,-1,5,-1}");
    check("Precision(Fourier(N({2,7,1,8,2,8},40)))", //
        "40");
    check("Fourier(N({{2,1},{1,2}},25))", //
        "{{3,0.0*10^-24},{0.0*10^-24,1}}");
    check("InverseFourier(Fourier(N({5,3,2,1/2},22)))", //
        "{5,3,2,0.5}");
    // a composite and a prime length, and a fraction as frequency factor
    check("v=N(Table(Mod(k^2,7)+I*Mod(k,3),{k,12}),30); Max(Abs(Fourier(v)-"
        + "Table(Sum(v[[r]]*E^(2*Pi*I*(r-1)*(s-1)/12),{r,12})/Sqrt(12),{s,12})))<10^-26", //
        "True");
    check("v=N(Table(Mod(k^3,11),{k,7}),30); Max(Abs(Fourier(v,FourierParameters->{0,3/2})-"
        + "Table(Sum(v[[r]]*E^(3*Pi*I*(r-1)*(s-1)/7),{r,7})/Sqrt(7),{s,7})))<10^-26", //
        "True");
    // one machine number makes the result a machine one
    check("Precision(Fourier({1.0`30,2.5,1}))", //
        "16");
  }

  @Test
  public void testFourierConjugateSymmetry() {
    check("f=Fourier({0.7,2.3,-1.9,3.1,0.2,5.5,1.25}); Table(f[[k]]===Conjugate(f[[9-k]]),{k,2,7})", //
        "{True,True,True,True,True,True}");
    check("Max(Abs(Fourier({1,4,2,8,5,7,1},FourierParameters->{1,1})-"
        + "Table(Sum({1,4,2,8,5,7,1}[[r]]*E^(2.0*Pi*I*(r-1)*(s-1)/7),{r,7}),{s,7})))<10^-13", //
        "True");
  }

  @Test
  public void testEigensystem() {
    check("Eigenvalues(N({{2,3},{5,4}},25))", //
        "{7,-1}");
    check("Eigensystem({{1.0`20,2},{2,4}})", //
        "{{5,0},{{0.44721359549995793928,0.89442719099991587856},{0.8944271909999158"
            + "7856,-0.44721359549995793928}}}");
    check("Eigensystem({{9.0`22}})", //
        "{{9},{{1}}}");
    check("Eigenvalues(N({{0,2},{-2,0}},20))", //
        "{I*2,I*(-2)}");
  }

  @Test
  public void testEigensystemResidual() {
    check("m=N({{4,1,2},{7,3,-1},{1,1,1}},30);{v,w}=Eigensystem(m);"
        + "Max(Abs(Flatten(Table(m.w[[k]]-v[[k]]*w[[k]],{k,3}))))<10^-26", //
        "True");
  }

  @Test
  public void testComplexEigensystemResidual() {
    check("m=N({{4,1,2*I},{7,3,-1},{1,1-I,1}},30);{v,w}=Eigensystem(m);"
        + "Max(Abs(Flatten(Table(m.w[[k]]-v[[k]]*w[[k]],{k,3}))))<10^-26", //
        "True");
  }

  @Test
  public void testEigensystemOrder() {
    // the order and the signs are the ones of the machine numbers
    check("m={{4,1,2},{7,3,-1},{1,1,1}};{v,w}=Eigensystem(N(m,30));{v1,w1}=Eigensystem(N(m));"
        + "Max(Abs(Flatten({v-v1,w-w1})))<10^-12", //
        "True");
    check("Eigenvectors(N({{2,3},{5,4}},25),1)", //
        "{{0.5144957554275265121359547,0.8574929257125441868932578}}");
    check("Eigenvalues(N({{2,3},{5,4}},25),-1)", //
        "{-1}");
  }

  @Test
  public void testFourierOfLongPrimeLength() {
    check("v=N(Table(k^2,{k,149}),30);" //
        + "Max(Abs(Fourier(v)[[4]]-Sum(k^2*Exp(6*Pi*I*(k-1)/149),{k,149})/Sqrt(149)))<10^-22", //
        "True");
    check("Max(Abs(InverseFourier(Fourier(v))-v))<10^-22", //
        "True");
    check("w=Fourier(v,FourierParameters->{1,2/3});" //
        + "Abs(w[[5]]-Sum(k^2*Exp(16/3*Pi*I*(k-1)/149),{k,149}))<10^-20", //
        "True");
    // the length has a large prime factor
    check("Precision(Fourier(N(Range(2*1511),30)))", //
        "30");
  }

  @Test
  public void testDigitsOfMachineNumbersAreKept() {
    // the digits of the transform don't change how a machine number is displayed
    check("v={1.25`30,2,Pi};", //
        "");
    check("{Length(Fourier(v)),1.0/3.0}", //
        "{3,0.333333}");
  }

  @Test
  public void testMatrixWithTooFewEigenvectors() {
    check("Eigensystem(N({{3,1},{0,3}},25))", //
        "{{3,3},{{1,0},{0,0}}}");
    check("Precision(Eigenvalues(N({{3,1},{0,3}},25)))", //
        "25");
  }

  @Test
  public void testDefectiveEigenvalues() {
    check("s={{1,1,0},{1,2,1},{0,1,2}};"
        + "m=s.{{3,1,0},{0,3,1},{0,0,3}}.Inverse(s);", //
        "");
    // a threefold eigenvalue with one eigenvector
    check("Max(Abs(Eigenvalues(N(m,20))-3))<10^-19", //
        "True");
    check("v=Eigenvalues(N(m,45)); {Precision(v),Max(Abs(v-3))<10^-44}", //
        "{45,True}");
    check("Count(Eigenvectors(N(m,20)),{_?PossibleZeroQ,_?PossibleZeroQ,_?PossibleZeroQ})", //
        "2");
    // the rounded matrix has three eigenvalues next to each other
    check("Max(Abs(Eigenvalues(N(m/7,20))-3/7))<10^-6", //
        "True");
    // a nilpotent matrix
    check("AllTrue(Eigenvalues(N(m-3*IdentityMatrix(3),20)),PossibleZeroQ)", //
        "True");
    // no neighbours: the large condition number costs no digits
    check("Precision(Eigenvalues(N(Table(If(i==j,i,If(j==i+1,30,0)),{i,12},{j,12}),20)))", //
        "20");
  }
}
