package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Conditions on the integer constant of a periodic family of solutions. */
public class ReduceFamilyConditionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testParameterInCondition() {
    check("Reduce(E^(2*z)==1&&Im(z)>p, z)", //
        "C(1)∈Integers&&C(1)>p/Pi&&z==I*Pi*C(1)");
    // the direction turns with the sign of the coefficient
    check("Reduce(E^(-z)==1&&Im(z)>p, z)", //
        "C(1)∈Integers&&C(1)<-p/(2*Pi)&&z==-I*2*Pi*C(1)");
    check("Reduce(E^z==6&&Re(z)<p, z)", //
        "C(1)∈Integers&&p>Log(6)&&z==I*2*Pi*C(1)+Log(6)");
  }

  @Test
  public void testPeriodicCondition() {
    check("Reduce(E^z==1&&E^(z/2)<0, z)", //
        "C(1)∈Integers&&z==I*2*Pi*(1+2*C(1))");
    check("Reduce(E^z==1&&E^(z/4)==1, z)", //
        "C(1)∈Integers&&z==I*8*Pi*C(1)");
    check("Reduce(E^z==1&&E^(z/2)>0&&Im(z)>15, z)", //
        "C(1)∈Integers&&C(1)>=2&&z==I*4*Pi*C(1)");
  }

  @Test
  public void testBoundedConstant() {
    check("Reduce(E^z==5&&Abs(Im(z))<3, z)", //
        "z==Log(5)");
    check("Reduce(E^z==1&&E^w==1&&Im(z)+Im(w)==0&&Abs(z)<8, {z,w})", //
        "(z==-I*2*Pi&&w==I*2*Pi)||(z==0&&w==0)||(z==I*2*Pi&&w==-I*2*Pi)");
    check("Reduce(E^z==1&&E^w==1&&Im(z)+Im(w)==0, {z,w})", //
        "C(1)∈Integers&&z==I*2*Pi*C(1)&&w==-I*2*Pi*C(1)");
  }

  @Test
  public void testContradictions() {
    check("Reduce(z^2==-9&&Im(z)<p&&p<1, {z,p})", //
        "z==-I*3&&p<1&&p>-3");
    check("Reduce(Arg(z)>7/2, z)", //
        "False");
    check("Reduce(Arg(z)==-Pi, z)", //
        "False");
  }

  @Test
  public void testConstantOfTheStatement() {
    check("Reduce(Element(C(1),Integers)&&C(1)>2&&C(1)<5&&z==3*C(1), z)", //
        "C(1)∈Integers&&C(1)>2&&C(1)<5&&z==3*C(1)");
  }

  @Test
  public void testEquationOfParameter() {
    check("Reduce(E^z==1&&p*z==3, z)", //
        "C(1)∈Integers&&Pi*C(1)!=0&&z==I*2*Pi*C(1)&&p==(-I*3/2)/(Pi*C(1))");
    check("Reduce(E^z==1&&(z-p)^2==0, z)", //
        "C(1)∈Integers&&z==I*2*Pi*C(1)&&p==I*2*Pi*C(1)");
    check("Reduce(E^z==1&&p==z^2&&Im(z)>q, z)", //
        "C(1)∈Integers&&z==I*2*Pi*C(1)&&p==-4*Pi^2*C(1)^2&&2*Pi*C(1)>q");
  }

  @Test
  public void testAbsoluteValueOfFamily() {
    check("Reduce(E^z==1&&Abs(z)<q, z)", //
        "C(1)∈Integers&&2*Pi*Abs(C(1))<q&&z==I*2*Pi*C(1)");
    check("Reduce(E^z==3&&Abs(z)<=q, z)", //
        "C(1)∈Integers&&Sqrt(4*Pi^2*C(1)^2+Log(3)^2)<=q&&z==I*2*Pi*C(1)+Log(3)");
  }

  @Test
  public void testArgumentOnAxis() {
    check("Reduce(Arg(z)>=Pi, z)", //
        "z<0");
    check("Reduce(Arg(z)==0, z)", //
        "z>=0");
    check("Reduce(Arg(z)==Pi&&Abs(z)<2, z)", //
        "z>-2&&z<0");
    // the other alternative isn't real
    check("Reduce(Arg(z)==0||Im(z)>1, z)", //
        "Arg(z)==0||Im(z)>1");
    check("Reduce(Abs(z)>-2, z)", //
        "True");
  }

  @Test
  public void testLastVariableOfEquation() {
    check("Reduce(z==w+3&&Im(z)>1, {z,w})", //
        "Im(z)>1&&w==-3+z");
    check("Reduce(z==2*w+I&&Im(w)<0, {z,w})", //
        "Im(z)<1&&w==-I*1/2+z/2");
    check("Reduce(z==w+1&&z^2==9&&Im(z)>=0, {z,w})", //
        "(z==-3&&w==-4)||(z==3&&w==2)");
  }
}
