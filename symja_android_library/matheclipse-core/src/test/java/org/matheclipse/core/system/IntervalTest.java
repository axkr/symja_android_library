package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

public class IntervalTest extends ExprEvaluatorTestCase {

  @Test
  public void testIntersection() {
    check("Intersection({a,a,b,c})", //
        "{a,b,c}");
    check("Intersection({a,a,b,c},{b,a})", //
        "{a,b}");
    check(" Intersection({a, b, c}, {a}, {b})", //
        "{}");
    check(" Intersection({}, {a, b, c}, {a,b}, {b,c})", //
        "{}");

    check("Intersection(Quantity(1.2,\"m\"))", //
        "{1.2,Meters}");
  }

  @Test
  public void testInterval() {
    check("Interval({1,2})*Interval({3,4})", //
        "Interval({3,8})");

    check("Sqrt(Interval({1.0,2.0}))", //
        "Interval({1.0,1.41421})");
    check("Sqrt(Interval({-1,1}))", //
        "Sqrt(Interval({-1,1}))");
    check("Interval({1,2})+Interval({3,4})", //
        "Interval({4,6})");

    check("Interval({1,2})/Interval({3,4})", //
        "Interval({1/4,2/3})");
    check("Interval({1.0,2.0})^2", //
        "Interval({1.0,4.0})");
    check("Interval({0.1,10.0})^(3/4)", //
        "Interval({0.177828,5.62341})");
    check("Interval({0.1,10.0})^(4/3)", //
        "Interval({0.0464159,21.54435})");
    check("Interval({0.1,10.0})^0.75", //
        "Interval({0.177828,5.62341})");
    check("Interval({0.1,10.0})^1.33333", //
        "Interval({0.0464162,21.54418})");

    check("Interval({-2,5})", //
        "Interval({-2,5})");
    check("Interval({-2,5})^2", //
        "Interval({0,25})");
    check("1/Interval({-2,5})", //
        "Interval({-Infinity,-1/2},{1/5,Infinity})");
    check("Abs(Interval({-Infinity,-1/2},{1/5,Infinity}))", //
        "Interval({1/5,Infinity})");
    check("Solve(3*x+2==Interval({-2,5}),x)", //
        "{{x->Interval({-4/3,1})}}");
    check("Interval(0.0``40)", //
        "Interval({0,0})");
    check("Interval(N(Pi,60))+Pi", //
        "Interval({6.28318530717958647692528676655900576839433879875021164194988,6.2831853071795864769252867665590057683943387987502116419499})");
    check("Interval(1.0``40)", //
        "Interval({0.999999999999999999999999999999999999999,1.000000000000000000000000000000000000001})");

    check("1/Interval({-Infinity,Infinity})", //
        "Interval({-Infinity,Infinity})");
    check("1/Interval(-Infinity,Infinity)", //
        "Interval({0,0})");
    check("1/Interval(-Infinity,-1/2)", //
        "Interval({-2,-2},{0,0})");
    check("1/Interval(-Infinity,-2)", //
        "Interval({-1/2,-1/2},{0,0})");
    check("1/Interval(1/3,Infinity)", //
        "Interval({0,0},{3,3})");
    check("1/Interval(2,Infinity)", //
        "Interval({0,0},{1/2,1/2})");

    check("1/Interval({-Infinity,Infinity})", //
        "Interval({-Infinity,Infinity})");
    check("1/Interval({-Infinity,-1/2})", //
        "Interval({-2,0})");
    check("1/Interval({-Infinity,-2})", //
        "Interval({-1/2,0})");
    check("1/Interval({1/3,Infinity})", //
        "Interval({0,3})");
    check("1/Interval({2,Infinity})", //
        "Interval({0,1/2})");
    check("1/Interval({3/7,Infinity})", //
        "Interval({0,7/3})");

    // TODO return Interval({-1,1}) for -Infinity, Infinity
    check("Limit(Sin(1/x), x -> 0)", //
        "Indeterminate");

    check("Max(Interval({3, 5},{11, 37/2}))", //
        "37/2");
    check("Min(Interval({3, 5},{11, 37/2}))", //
        "3");
    check("1/Interval({-2, 5})", //
        "Interval({-Infinity,-1/2},{1/5,Infinity})");
    check("Abs(1/Interval({-2, 5}))", //
        "Interval({1/5,Infinity})");
    check("Solve(3*x + 2 == Interval({-2, 5}), x)", //
        "{{x->Interval({-4/3,1})}}");

    check("Interval({-1,1})", //
        "Interval({-1,1})");
    check("Cos(Interval({0, Pi}))", //
        "Interval({-1,1})");

    // a machine number is widened by one unit in the last place on each side
    check("Interval(0.)", //
        "Interval({-4.9*10^-324,4.9*10^-324})");
    check("Interval(0.1)-0.1", //
        "Interval({-1.38778*10^-17,1.38778*10^-17})");
    check("Interval(100.)-100.0", //
        "Interval({-1.42109*10^-14,1.42109*10^-14})");
    check("Sin(Interval(N(Pi)))", //
        "Interval({-3.21625*10^-16,5.66554*10^-16})");

    check("Sign(Interval({-Infinity, Infinity}))", //
        "Interval({-1,1})");
    check("Sign(Interval({-43, -42}))", //
        "-1");
    check("Sign(Interval({0,0}))", //
        "0");
    check("Sign(Interval({17,2^12}))", //
        "1");
    check("Sign(Interval({0,-14}))", //
        "Interval({-1,0})");

    check("Conjugate(Interval({-Infinity, Infinity}))", //
        "Interval({-Infinity,Infinity})");

    check("Re(Interval({-43, -42}))", //
        "Interval({-43,-42})");
    check("Re(Interval({3/4, 13/3}))", //
        "Interval({3/4,13/3})");
    check("Re(Interval({-2, Infinity}))", //
        "Interval({-2,Infinity})");
    check("Re(Interval({1, Infinity}))", //
        "Interval({1,Infinity})");
    check("Re(Interval({-Infinity, Infinity}))", //
        "Interval({-Infinity,Infinity})");

    check("Im(Interval({-43, -42}))", //
        "0");
    check("Im(Interval({-Infinity, Infinity}))", //
        "0");

    check("IntegerPart(Interval({-Infinity,Infinity}))", //
        "Interval({-Infinity,Infinity})");

    check("Floor(Interval({-1/3, 3/4}))", //
        "Interval({-1,0})");
    check("Floor(Interval({-Infinity, 3/4}))", //
        "Interval({-Infinity,0})");

    check("Abs(Interval({-43, -42}))", //
        "Interval({42,43})");
    check("Abs(Interval({3/4, 13/3}))", //
        "Interval({3/4,13/3})");
    check("Abs(Interval({-2, Infinity}))", //
        "Interval({0,Infinity})");
    check("Abs(Interval({1, Infinity}))", //
        "Interval({1,Infinity})");
    check("Abs(Interval({-Infinity, Infinity}))", //
        "Interval({0,Infinity})");

    check("Cosh(Interval({-1, 1}))", //
        "Interval({1,Cosh(1)})");
    check("Cosh(Interval({0, Log(3)}))", //
        "Interval({1,5/3})");

    check("Coth(Interval({-1, 1}))", //
        "Interval({-Infinity,-Coth(1)},{Coth(1),Infinity})");
    check("Coth(Interval({1.0, 2.0}))", //
        "Interval({1.03731,1.31304})");
    check("Coth(Interval({-1.0, 2.0}))", //
        "Interval({-Infinity,-1.31304},{1.03731,Infinity})");

    check("Csch(Interval({-1, 1}))", //
        "Interval({-Infinity,-Csch(1)},{Csch(1),Infinity})");
    check("Csch(Interval({1.0, 2.0}))", //
        "Interval({0.275721,0.850918})");
    check("Csch(Interval({-1.0, 2.0}))", //
        "Interval({-Infinity,-0.850918},{0.275721,Infinity})");

    check("Sech(Interval({-1, 1}))", //
        "Interval({Sech(1),1})");
    check("Sech(Interval({1.0, 2.0}))", //
        "Interval({0.265802,0.648054})");
    check("Sech(Interval({-1.0, 2.0}))", //
        "Interval({0.265802,1})");

    check("Sinh(Interval({-1, 1}))", //
        "Interval({-Sinh(1),Sinh(1)})");
    check("Sinh(Interval({0, Log(3)}))", //
        "Interval({0,4/3})");

    check("Tanh(Interval({-1, 1}))", //
        "Interval({-Tanh(1),Tanh(1)})");
    check("Tanh(Interval({-1.0, 2.0}))", //
        "Interval({-0.761594,0.964028})");

    check("ArcCot(Interval({-1, Infinity}))", //
        "Interval({-Pi/2,-Pi/4},{0,Pi/2})");
    check("ArcCot(Interval({1-Sqrt(2), 1+Sqrt(2)}))", //
        "Interval({-Pi/2,-3/8*Pi},{Pi/8,Pi/2})");
    check("ArcCot(Interval({1, Infinity}))", //
        "Interval({0,Pi/4})");
    check("ArcCot(Interval({-Pi,-1}))", //
        "Interval({-Pi/4,-ArcCot(Pi)})");

    check("ArcTan(Interval({-1, 1-Sqrt(2)}))", //
        "Interval({-Pi/4,-Pi/8})");

    check("ArcSin(Interval({-1/2,1/2}))", //
        "Interval({-Pi/6,Pi/6})");
    check("ArcSin(Interval({-1,1}))", //
        "Interval({-Pi/2,Pi/2})");

    check("ArcCos(Interval({-1/2,1/2}))", //
        "Interval({Pi/3,2/3*Pi})");
    check("ArcCos(Interval({-1,1}))", //
        "Interval({0,Pi})");

    check("ArcCosh(Interval({-1/2,1/2}))", //
        "ArcCosh(Interval({-1/2,1/2}))");
    check("ArcCosh(Interval({2,42}))", //
        "Interval({ArcCosh(2),ArcCosh(42)})");

    check("ArcSinh(Interval({-1, Infinity}))", //
        "Interval({-ArcSinh(1),Infinity})");
    check("ArcSinh(Interval({1-Sqrt(2), 1+Sqrt(2)}))", //
        "Interval({ArcSinh(1-Sqrt(2)),ArcSinh(1+Sqrt(2))})");
    check("ArcSinh(Interval({1, Infinity}))", //
        "Interval({ArcSinh(1),Infinity})");
    check("ArcSinh(Interval({-Pi,-1}))", //
        "Interval({-ArcSinh(Pi),-ArcSinh(1)})");

    check("ArcTanh(Interval({-1/2,1/2}))", //
        "Interval({-ArcTanh(1/2),ArcTanh(1/2)})");
    check("ArcTanh(Interval({-1,1}))", //
        "Interval({-Infinity,Infinity})");
    check("Csc(Interval({Pi/4,3*Pi/5}))", //
        "Interval({1,Sqrt(2)})");
    check("Csc(Interval({-Pi/4,2*Pi/3}))", //
        "Interval({-Infinity,-Sqrt(2)},{1,Infinity})");
    check("Csc(Interval({4,7}))", //
        "Interval({-Infinity,-1},{Csc(7),Infinity})");
    check("Csc(Interval({4,8}))", //
        "Interval({-Infinity,-1},{1,Infinity})");
    check("Csc(Interval({2,3}))", //
        "Interval({Csc(2),Csc(3)})");
    check("Csc(Interval({Pi/4,5*Pi/4}))", //
        "Interval({-Infinity,-Sqrt(2)},{1,Infinity})");
    check("Csc(Interval({Pi/4,5*Pi/2}))", //
        "Interval({-Infinity,-1},{1,Infinity})");

    check("Cot(Interval({3*Pi/4,6*Pi/5}))", //
        "Interval({-Infinity,-1},{Sqrt(1+2/Sqrt(5)),Infinity})");
    check("Cot(Interval({Pi/4,3*Pi/4}))", //
        "Interval({-1,1})");
    check("Cot(Interval({-Pi/4,2*Pi/3}))", //
        "Interval({-Infinity,-1},{-1/Sqrt(3),Infinity})");
    check("Cot(Interval({4,7}))", //
        "Interval({-Infinity,Cot(4)},{Cot(7),Infinity})");
    check("Cot(Interval({4,8}))", //
        "Interval({-Infinity,Infinity})");
    check("Cot(Interval({2,3}))", //
        "Interval({Cot(3),Cot(2)})");
    check("Cot(Interval({Pi/4,5*Pi/4}))", //
        "Interval({-Infinity,Infinity})");
    check("Cot(Interval({Pi/4,5*Pi/2}))", //
        "Interval({-Infinity,Infinity})");

    check("Sec(Interval({Pi/4,3*Pi/5}))", //
        "Interval({-Infinity,4/(1-Sqrt(5))},{Sqrt(2),Infinity})");
    check("Sec(Interval({-Pi/4,2*Pi/3}))", //
        "Interval({-Infinity,-2},{1,Infinity})");
    check("Sec(Interval({4,7}))", //
        "Interval({-Infinity,Sec(4)},{1,Infinity})");
    check("Sec(Interval({4,8}))", //
        "Interval({-Infinity,Sec(4)},{1,Infinity})");
    check("Sec(Interval({2,3}))", //
        "Interval({Sec(2),Sec(3)})");
    check("Sec(Interval({Pi/4,5*Pi/4}))", //
        "Interval({-Infinity,-1},{Sqrt(2),Infinity})");
    check("Sec(Interval({Pi/4,5*Pi/2}))", //
        "Interval({-Infinity,-1},{1,Infinity})");

    check("Tan(Interval({Pi/4,3*Pi/5}))", //
        "Interval({-Infinity,-Sqrt(5+2*Sqrt(5))},{1,Infinity})");
    check("Tan(Interval({-Pi/4,2*Pi/3}))", //
        "Interval({-Infinity,-Sqrt(3)},{-1,Infinity})");
    check("Tan(Interval({4,7}))", //
        "Interval({-Infinity,Tan(7)},{Tan(4),Infinity})");
    check("Tan(Interval({4,8}))", //
        "Interval({-Infinity,Infinity})");
    check("Tan(Interval({2,3}))", //
        "Interval({Tan(2),Tan(3)})");
    check("Tan(Interval({Pi/4,5*Pi/4}))", //
        "Interval({-Infinity,Infinity})");
    check("Tan(Interval({Pi/4,5*Pi/2}))", //
        "Interval({-Infinity,Infinity})");

    check("Cos(Interval({0, Pi}))", //
        "Interval({-1,1})");
    check("Cos(Interval({0, 2*Pi}))", //
        "Interval({-1,1})");
    check("Cos(Interval({Pi/2, (3/2)*Pi}))", //
        "Interval({-1,0})");
    check("Cos(Interval({(3/4)*Pi, (7/4)*Pi}))", //
        "Interval({-1,1/Sqrt(2)})");
    check("Cos(Interval({2, 8}))", //
        "Interval({-1,1})");
    check("Cos(Interval({2, 7}))", //
        "Interval({-1,1})");
    check("Cos(Interval({2, 10}))", //
        "Interval({-1,1})");

    check("Cos(Interval({3, 4}))", //
        "Interval({-1,Cos(4)})");
    check("Cos(Interval({3, 5}))", //
        "Interval({-1,Cos(5)})");
    check("Cos(Interval({4, 7}))", //
        "Interval({Cos(4),1})");
    // https://en.wikipedia.org/wiki/Interval_arithmetic
    check("Sin(Interval({0, Pi}))", //
        "Interval({0,1})");
    check("Sin(Interval({0, 2*Pi}))", //
        "Interval({-1,1})");
    check("Sin(Interval({Pi/2, (3/2)*Pi}))", //
        "Interval({-1,1})");
    check("Sin(Interval({(3/4)*Pi, (7/4)*Pi}))", //
        "Interval({-1,1/Sqrt(2)})");
    check("Sin(Interval({2, 8}))", //
        "Interval({-1,1})");
    check("Sin(Interval({2, 7}))", //
        "Interval({-1,Sin(2)})");
    check("Sin(Interval({2, 10}))", //
        "Interval({-1,1})");

    check("Sin(Interval({3, 4}))", //
        "Interval({Sin(4),Sin(3)})");
    check("Sin(Interval({3, 5}))", //
        "Interval({-1,Sin(3)})");
    check("Sin(Interval({4, 7}))", //
        "Interval({-1,Sin(7)})");

    // independent intervals otherwise result should be Interval({-1/4,2})
    check("test = Interval({-1, 1}); test^2+test", //
        "Interval({-1,2})");

    check("Sin(Interval({2.5, 5.5}))", //
        "Interval({-1,0.598472})");

    check("Interval({6,9},{12,14})*Interval({5,8},{11,13})", //
        "Interval({30,117},{132,182})");
    check("3/4*Interval({5,8},{11,13})", //
        "Interval({15/4,6},{33/4,39/4})");

    check("Interval({6,9},{12,14})+Interval({5,8},{11,13})", //
        "Interval({11,22},{23,27})");
    check("3/4+Interval({5,8},{11,13})", //
        "Interval({23/4,35/4},{47/4,55/4})");

    check("Log(Interval({11,Infinity},{7,4}))", "Interval({Log(4),Log(7)},{Log(11),Infinity})");
    check("Log(Interval({3,Infinity},{-7,-4}))", "Log(Interval({-7,-4},{3,Infinity}))");
    check("Interval({3,Infinity},{-7,-4})", "Interval({-7,-4},{3,Infinity})");

    check("(0)^Interval({2,4},{-42,43})", "Indeterminate");

    check("(0)^Interval({2,4},{-42,43})", "Indeterminate");
    check("(0)^Interval({2,4},{42,43})", "Interval({0,0})");

    check("Interval({-7,11},{27,31},{1,17})", //
        "Interval({-7,17},{27,31})");
    check("Interval({-7,11},{9,13},{1,17})", //
        "Interval({-7,17})");
    check("Interval({7,11},{9,13},{1,17})", //
        "Interval({1,17})");
    check("Interval({7,11},{9,13})", //
        "Interval({7,13})");
    check("Interval({7,11},{9,10})", //
        "Interval({7,11})");

    check("(1/2)^Interval({-3, 4},{42, 43})", //
        "Interval({1/8796093022208,1/4398046511104},{1/16,8})");

    check("E^Interval({3, 4},{42, 43})", //
        "Interval({E^3,E^4},{E^42,E^43})");
    check("(-Pi)^Interval({-3, 4},{42, 43})", //
        "(-1)^Interval({-3,4},{42,43})*Interval({1/Pi^3,Pi^4},{Pi^42,Pi^43})");

    check("Interval({-Infinity,Infinity})^2", //
        "Interval({0,Infinity})");

    check("Interval({-2, 5})^(-2)", //
        "Interval({1/25,Infinity})");
    check("Interval({0, 0})^(-1)", //
        "Interval({-Infinity,Infinity})");
    check("Interval({-2, 0})^(-1)", //
        "Interval({-Infinity,-1/2})");
    check("Interval({-2, 1})^(-1)", //
        "Interval({-Infinity,-1/2},{1,Infinity})");
    check("Interval({-2, 5})^(-1)", //
        "Interval({-Infinity,-1/2},{1/5,Infinity})");

    check("Interval({-2, 5})^2", //
        "Interval({0,25})");
    check("Interval({-7, 5})^2", //
        "Interval({0,49})");
    check("Interval({-2, 5})^2", //
        "Interval({0,25})");
    check("Interval({2, 5})^2", //
        "Interval({4,25})");
    check("Interval({-2, 5})^3", //
        "Interval({-8,125})");
    check("Interval({-10, -5})^2", //
        "Interval({25,100})");

    check("Interval(42,43,44)", //
        "Interval({42,42},{43,43},{44,44})");

    check("Interval({3,-1})", //
        "Interval({-1,3})");
    check("Interval({-1,1})/Infinity", //
        "Interval({0,0})");
    check("Interval({1,1})", //
        "Interval({1,1})");

    check("Interval({1.5, 6}) * Interval({0.1, 2.7})", //
        "Interval({0.15,16.2})");
    check("Interval({1, 6}) * Interval({0, 2})", //
        "Interval({0,12})");
    check("Interval({1, 6}) + Interval({0, 2})", //
        "Interval({1,8})");
    check("Pi>3", //
        "True");
    check("3>Pi", //
        "False");
    check("Pi<3", //
        "False");
    check("3<Pi", //
        "True");
    check("Pi>=3", //
        "True");
    check("3>=Pi", //
        "False");
    check("Pi<=3", //
        "False");
    check("3<=Pi", //
        "True");

    check("Interval({5,8})>2", //
        "True");
    check("Interval({3,4})>Pi", //
        "Interval({3,4})>Pi");
    check("Interval({1,2})>Pi", //
        "False");
    check("Interval({5,8})<2", //
        "False");
    check("Interval({3,4})<Pi", //
        "Interval({3,4})<Pi");
    check("Interval({1,2})<Pi", //
        "True");
    check("Interval({5,8})>=2", //
        "True");
    check("Interval({3,4})>=Pi", //
        "Interval({3,4})>=Pi");
    check("Interval({1,2})>=Pi", //
        "False");
    check("Interval({5,8})<=2", //
        "False");
    check("Interval({3,4})<=Pi", //
        "Interval({3,4})<=Pi");
    check("Interval({1,2})<=Pi", //
        "True");

    check("Interval({5,8})>Interval({1,2})", //
        "True");
    check("Interval({3,4})>Interval({Pi,5})", //
        "Interval({3,4})>Interval({Pi,5})");
    check("Interval({1,2})>Interval({Pi,5})", //
        "False");
    check("Interval({5,8})<Interval({1,2})", //
        "False");
    check("Interval({3,4})<Interval({Pi,5})", //
        "Interval({3,4})<Interval({Pi,5})");
    check("Interval({1,2})<Interval({Pi,5})", //
        "True");

    check("Limit(Sin(x),x->Infinity)", //
        "Indeterminate");
    check("Limit(Sin(x),x->-Infinity)", //
        "Indeterminate");
    check("Limit(Sin(1/x),x->0)", //
        "Indeterminate");
    check("Max(Interval({2,4}))", //
        "4");
    check("Min(Interval({2,4}))", //
        "2");
    check("Max(Interval({-43/3,4}))", //
        "4");
    check("Min(Interval({-43/3,-4}))", //
        "-43/3");
    check("u=Interval({-1,1});u+u^2", //
        "Interval({-1,2})");
  }

  @Test
  public void testIntervalCos() {
    check("Cos(Interval({-Infinity,0}))", //
        "Interval({-1,1})");
    check("Cos(Interval({0,Pi/2}))", //
        "Interval({0,1})");
    check("Cos(Interval({Pi/2,Pi}))", //
        "Interval({-1,0})");
    check("Cos(Interval({Pi,3/2*Pi}))", //
        "Interval({-1,0})");
  }

  @Test
  public void testIntervalSin() {
    check("Sin(Interval({-Infinity,0}))", //
        "Interval({-1,1})");
    check("Sin(Interval({0,Pi/2}))", //
        "Interval({0,1})");
    check("Sin(Interval({Pi/2,Pi}))", //
        "Interval({0,1})");
    check("Sin(Interval({Pi, 3/2*Pi}))", //
        "Interval({-1,0})");
  }

  @Test
  public void testIntervalMemberQ() {
    check("IntervalMemberQ(Interval({4,6}), 2*E)", //
        "True");
    check("IntervalMemberQ(Interval({4,6}), 5.5)", //
        "True");
    check("IntervalMemberQ(Interval({4,10}), Interval({2*Pi, 3*Pi}))", //
        "True");
    check("IntervalMemberQ(Interval({4,10}), Interval({2*Pi, 4*Pi}))", //
        "False");
    check("IntervalMemberQ(Interval({4,6}), Interval({4, 6}))", //
        "True");
    check("IntervalMemberQ(Interval({3,7}), Interval({4, 6}))", //
        "True");
  }

  @Test
  public void testIntervalMemberQFloatingPoint() {
    // only floating-point values in intervals define a (small) extended interval
    check("IntervalMemberQ(Interval(1), Interval(1.0))", //
        "False");
    check("IntervalMemberQ(Interval(1.0), Interval(1))", //
        "True");
  }

  @Test
  public void testIntervalIntersection() {
    check("IntervalIntersection(Interval({-2, 3}), Interval({1, 4}))", //
        "Interval({1,3})");
    check("IntervalIntersection(Interval({-2, 0}), Interval({1, 4}))", //
        "Interval()");
    check("IntervalIntersection(Interval({-2, Pi}), Interval({E, 4}))", //
        "Interval({E,Pi})");
    check(
        "IntervalIntersection(Interval({1, 2}, {3, 4}, {5, 7}, {8, 8.5}), Interval({1.5, 3.5}, {4.1, 6}, {9, 10}))", //
        "Interval({1.5,2},{3,3.5},{5,6})");
  }

  @Test
  public void testIntervalIntersectionOfOnePartWithSeveral() {
    // one part meets several parts of the other interval
    check("IntervalIntersection(Interval({-8,5}), Interval({-9,1},{2,6}))", //
        "Interval({-8,1},{2,5})");
    check("IntervalIntersection(Interval({-9,1},{2,6}), Interval({-8,5}))", //
        "Interval({-8,1},{2,5})");
    check("IntervalIntersection(Interval({0,20}), Interval({1,2},{4,5},{7,30}), Interval({3/2,9/2}))", //
        "Interval({3/2,2},{4,9/2})");
  }

  @Test
  public void testIntervalMemberQOfSeveralParts() {
    check("IntervalMemberQ(Interval({-1,1}), Interval({-3/4,-1/4},{1/4,1}))", //
        "True");
    check("IntervalMemberQ(Interval({-1,0},{1/4,3}), Interval({-3/4,-1/4},{1/2,1},{2,3}))", //
        "True");
    check("IntervalMemberQ(Interval({-1,0},{1/4,3}), Interval({-3/4,-1/4},{0,1}))", //
        "False");
    check("IntervalMemberQ(Interval({-3/4,-1/4},{1/4,1}), Interval({-1,1}))", //
        "False");
  }

  @Test
  public void testIntervalUnion() {
    check("IntervalUnion(Interval({-2, 3}), Interval({1, 4}))", //
        "Interval({-2,4})");
    check("IntervalUnion(Interval({-2, 0}), Interval({1, 4}))", //
        "Interval({-2,0},{1,4})");
    check("IntervalUnion(Interval({-2, Pi}), Interval({E, 4}))", //
        "Interval({-2,4})");
    check("IntervalUnion(Interval({-2, E}), Interval({Pi, 4}))", //
        "Interval({-2,E},{Pi,4})");
    check(
        "IntervalUnion(Interval({1, 2}, {3, 4}, {5, 7}, {8, 8.5}), Interval({1.5, 3.5}, {4.1, 6}, {9, 10}))", //
        "Interval({1,4},{4.1,7},{8,8.5},{9,10})");
  }

  @Test
  public void testPlus() {
    // Basic addition of two positive intervals
    check("Interval({1,2})+Interval({3,4})", //
        "Interval({4,6})");
    // Addition with zero interval
    check("Interval({0,0})+Interval({3,4})", //
        "Interval({3,4})");
    // Addition of two negative intervals
    check("Interval({-4,-2})+Interval({-3,-1})", //
        "Interval({-7,-3})");
    // Addition with one negative and one positive interval
    check("Interval({-3,-1})+Interval({2,4})", //
        "Interval({-1,3})");
    // Addition where both intervals straddle zero
    check("Interval({-2,3})+Interval({-4,5})", //
        "Interval({-6,8})");
    // Addition with Infinity endpoints
    check("Interval({1,Infinity})+Interval({2,3})", //
        "Interval({3,Infinity})");
    check("Interval({-Infinity,-1})+Interval({2,3})", //
        "Interval({-Infinity,2})");
    // Addition of two intervals with Infinity
    check("Interval({1,Infinity})+Interval({1,Infinity})", //
        "Interval({2,Infinity})");
    // Addition with negative Infinity on both sides
    check("Interval({-Infinity,Infinity})+Interval({1,2})", //
        "Interval({-Infinity,Infinity})");
    // Both negative Infinity
    check("Interval({-Infinity,-1})+Interval({-Infinity,-2})", //
        "Interval({-Infinity,-3})");
    // Addition by scalar
    check("3+Interval({2,5})", //
        "Interval({5,8})");
    check("-3+Interval({2,5})", //
        "Interval({-1,2})");
    check("0+Interval({2,5})", //
        "Interval({2,5})");
    // Scalar addition with negative interval
    check("-1+Interval({-3,4})", //
        "Interval({-4,3})");
    // Multi-range interval addition
    check("Interval({1,2},{5,6})+Interval({3,4})", //
        "Interval({4,6},{8,10})");
    // Multi-range plus multi-range
    check("Interval({6,9},{12,14})+Interval({5,8},{11,13})", //
        "Interval({11,22},{23,27})");
    // Fractional scalar addition
    check("3/4+Interval({5,8},{11,13})", //
        "Interval({23/4,35/4},{47/4,55/4})");
    // Addition with single-point interval
    check("Interval({3,3})+Interval({7,7})", //
        "Interval({10,10})");
    // Addition with floating point intervals
    check("Interval({1.5,6.0})+Interval({0.1,2.7})", //
        "Interval({1.6,8.7})");
    // Zero plus zero
    check("Interval({0,0})+Interval({0,0})", //
        "Interval({0,0})");
    // Negative Infinity plus positive Infinity (full real line)
    check("Interval({-Infinity,0})+Interval({0,Infinity})", //
        "Interval({-Infinity,Infinity})");
    // Very small interval addition
    check("Interval({1/1000,1/999})+Interval({1/1000,1/999})", //
        "Interval({1/500,2/999})");
    // Addition with Pi
    check("Interval({0,1})+Pi", //
        "Interval({Pi,1+Pi})");
    // Addition with E
    check("Interval({-1,1})+E", //
        "Interval({-1+E,1+E})");
    // Subtraction as addition of negative
    check("Interval({1,2})-Interval({3,4})", //
        "Interval({-3,-1})");
    // Subtraction straddling zero
    check("Interval({-2,3})-Interval({-1,4})", //
        "Interval({-6,4})");
    // Subtraction with Infinity
    check("Interval({1,Infinity})-Interval({1,Infinity})", //
        "Interval({-Infinity,Infinity})");
    // Addition identity: x + 0
    check("Interval({-5,5})+0", //
        "Interval({-5,5})");
    // Overlapping multi-range result that merges
    check("Interval({0,3},{4,7})+Interval({-1,1})", //
        "Interval({-1,8})");
    // Large values
    check("Interval({10^10, 10^11})+Interval({10^10, 10^11})", //
        "Interval({20000000000,200000000000})");
  }

  @Test
  public void testPower() {
    // === Even exponent cases ===
    // Even power of interval straddling zero: min is 0
    check("Interval({-2, 5})^2", //
        "Interval({0,25})");
    check("Interval({-7, 5})^2", //
        "Interval({0,49})");
    check("Interval({-10, -5})^2", //
        "Interval({25,100})");
    check("Interval({2, 5})^2", //
        "Interval({4,25})");
    // Even power of 4
    check("Interval({-3, 2})^4", //
        "Interval({0,81})");
    check("Interval({2, 3})^4", //
        "Interval({16,81})");
    check("Interval({-3, -2})^4", //
        "Interval({16,81})");

    // === Odd exponent cases ===
    check("Interval({-2, 5})^3", //
        "Interval({-8,125})");
    check("Interval({-3, -1})^3", //
        "Interval({-27,-1})");
    check("Interval({1, 4})^3", //
        "Interval({1,64})");

    // === Exponent 0 ===
    check("Interval({2, 5})^0", //
        "Interval({1,1})");
    check("Interval({-3, 3})^0", //
        "Interval({0,1})");

    // === Exponent 1 ===
    check("Interval({-2, 5})^1", //
        "Interval({-2,5})");

    // === Negative integer exponents ===
    check("Interval({-2, 5})^(-1)", //
        "Interval({-Infinity,-1/2},{1/5,Infinity})");
    check("Interval({-2, 5})^(-2)", //
        "Interval({1/25,Infinity})");
    check("Interval({-2, 0})^(-1)", //
        "Interval({-Infinity,-1/2})");
    check("Interval({0, 0})^(-1)", //
        "Interval({-Infinity,Infinity})");
    check("Interval({2, 5})^(-1)", //
        "Interval({1/5,1/2})");
    check("Interval({-5, -2})^(-1)", //
        "Interval({-1/2,-1/5})");
    check("Interval({-2, 1})^(-1)", //
        "Interval({-Infinity,-1/2},{1,Infinity})");
    check("Interval({1, 4})^(-2)", //
        "Interval({1/16,1})");
    check("Interval({-4, -1})^(-2)", //
        "Interval({1/16,1})");
    check("Interval({-4, -1})^(-3)", //
        "Interval({-1,-1/64})");

    // === Fractional exponents ===
    check("Interval({0.1,10.0})^(3/4)", //
        "Interval({0.177828,5.62341})");
    check("Interval({0.1,10.0})^(4/3)", //
        "Interval({0.0464159,21.54435})");
    check("Interval({0.1,10.0})^0.75", //
        "Interval({0.177828,5.62341})");
    check("Interval({0.1,10.0})^1.33333", //
        "Interval({0.0464162,21.54418})");
    check("Interval({1.0,2.0})^2", //
        "Interval({1.0,4.0})");

    // === Infinity endpoints ===
    check("Interval({-Infinity,Infinity})^2", //
        "Interval({0,Infinity})");
    check("Interval({0,Infinity})^2", //
        "Interval({0,Infinity})");
    check("Interval({1,Infinity})^(-1)", //
        "Interval({0,1})");
    check("Interval({-Infinity,-1})^2", //
        "Interval({1,Infinity})");
    check("Interval({-Infinity,0})^2", //
        "Interval({0,Infinity})");

    // === Base with scalar exponent via Power ===
    check("(1/2)^Interval({-3, 4},{42, 43})", //
        "Interval({1/8796093022208,1/4398046511104},{1/16,8})");
    check("E^Interval({3, 4},{42, 43})", //
        "Interval({E^3,E^4},{E^42,E^43})");
    check("(-Pi)^Interval({-3, 4},{42, 43})", //
        "(-1)^Interval({-3,4},{42,43})*Interval({1/Pi^3,Pi^4},{Pi^42,Pi^43})");

    // === Zero base edge cases ===
    check("(0)^Interval({2,4},{42,43})", //
        "Interval({0,0})");
    check("(0)^Interval({2,4},{-42,43})", //
        "Indeterminate");

    // === Single point intervals ===
    check("Interval({3,3})^2", //
        "Interval({9,9})");
    check("Interval({-1,-1})^2", //
        "Interval({1,1})");
    check("Interval({-1,-1})^3", //
        "Interval({-1,-1})");
    check("Interval({0,0})^2", //
        "Interval({0,0})");

    // === Multi-range intervals ===
    check("Interval({-2,1},{3,5})^2", //
        "Interval({0,4},{9,25})");
    check("Interval({-3,-1},{2,4})^3", //
        "Interval({-27,-1},{8,64})");

    // === Sqrt as power 1/2 ===
    check("Sqrt(Interval({1.0,2.0}))", //
        "Interval({1.0,1.41421})");
    check("Sqrt(Interval({4,9}))", //
        "Interval({2,3})");
    // Sqrt of interval containing negatives should not evaluate
    check("Sqrt(Interval({-1,1}))", //
        "Sqrt(Interval({-1,1}))");

    // === Large exponent ===
    check("Interval({-1,1})^100", //
        "Interval({0,1})");
    check("Interval({2,3})^10", //
        "Interval({1024,59049})");
  }


  @Test
  public void testTimes() {
    // Basic multiplication of two positive intervals
    check("Interval({1,2})*Interval({3,4})", //
        "Interval({3,8})");
    // Multiplication with zero-containing interval
    check("Interval({0,2})*Interval({3,4})", //
        "Interval({0,8})");
    // Multiplication of two negative intervals
    check("Interval({-4,-2})*Interval({-3,-1})", //
        "Interval({2,12})");
    // Multiplication with one negative and one positive interval
    check("Interval({-3,-1})*Interval({2,4})", //
        "Interval({-12,-2})");
    // Multiplication where both intervals straddle zero
    check("Interval({-2,3})*Interval({-4,5})", //
        "Interval({-12,15})");
    // Multiplication with interval containing exactly zero
    check("Interval({0,0})*Interval({3,4})", //
        "Interval({0,0})");
    // Multiplication with Infinity endpoints
    check("Interval({1,Infinity})*Interval({2,3})", //
        "Interval({2,Infinity})");
    check("Interval({-Infinity,-1})*Interval({2,3})", //
        "Interval({-Infinity,-2})");
    // Multiplication of two intervals with Infinity
    check("Interval({1,Infinity})*Interval({1,Infinity})", //
        "Interval({1,Infinity})");
    // Multiplication with negative Infinity on both sides
    check("Interval({-Infinity,Infinity})*Interval({1,2})", //
        "Interval({-Infinity,Infinity})");
    // Multiplication by scalar
    check("3*Interval({2,5})", //
        "Interval({6,15})");
    check("-3*Interval({2,5})", //
        "Interval({-15,-6})");
    check("0*Interval({2,5})", //
        "Interval({0,0})");
    // Scalar multiplication flips interval when negative
    check("-1*Interval({-3,4})", //
        "Interval({-4,3})");
    // Multi-range interval multiplication
    check("Interval({1,2},{5,6})*Interval({3,4})", //
        "Interval({3,8},{15,24})");
    // Multi-range times multi-range
    check("Interval({6,9},{12,14})*Interval({5,8},{11,13})", //
        "Interval({30,117},{132,182})");
    // Fractional scalar multiplication
    check("3/4*Interval({5,8},{11,13})", //
        "Interval({15/4,6},{33/4,39/4})");
    // Multiplication with single-point interval
    check("Interval({3,3})*Interval({7,7})", //
        "Interval({21,21})");
    // Multiplication with floating point intervals
    check("Interval({1.5, 6}) * Interval({0.1, 2.7})", //
        "Interval({0.15,16.2})");
    // Zero times Infinity edge case (0 * Inf is indeterminate boundary)
    check("Interval({0,1})*Interval({0,Infinity})", //
        "Interval({0,Infinity})");
    // Negative infinity times positive interval
    check("Interval({-Infinity,0})*Interval({1,2})", //
        "Interval({-Infinity,0})");
    // Both intervals are {0,0}
    check("Interval({0,0})*Interval({0,0})", //
        "Interval({0,0})");
    // Interval straddling zero times Infinity interval
    check("Interval({-1,1})*Interval({1,Infinity})", //
        "Interval({-Infinity,Infinity})");
    // Multiplication associativity check
    check("Interval({1,2})*(Interval({3,4})*Interval({5,6}))", //
        "Interval({15,48})");
    // Negative Infinity times negative interval
    check("Interval({-Infinity,-1})*Interval({-3,-2})", //
        "Interval({2,Infinity})");
    // Very small interval multiplication
    check("Interval({1/1000,1/999})*Interval({1/1000,1/999})", //
        "Interval({1/1000000,1/998001})");
  }


  /**
   * Tests for construction and normalization of Interval
   */
  @Test
  public void testIntervalConstruction() {
    check("Interval({1,3})", "Interval({1,3})");
    check("Interval({5,1})", "Interval({1,5})");
    check("Interval({1,3},{2,4})", "Interval({1,4})");
    check("Interval({1,3},{3,5})", "Interval({1,5})");
    check("Interval({1,2},{4,5})", "Interval({1,2},{4,5})");
    check("Interval()", "Interval()");
    check("Interval({1,3},{5,7},{2,6})", "Interval({1,7})");
    check("Interval({1/3,2/3})", "Interval({1/3,2/3})");
    check("Interval({-Infinity,5})", "Interval({-Infinity,5})");
  }

  /**
   * Tests for arithmetic operations (Plus, Times, Divide, Power) on intervals
   */
  @Test
  public void testIntervalArithmetic() {
    // Plus
    check("Interval({1,2})+Interval({3,4})", "Interval({4,6})");
    check("Interval({1,2})+3", "Interval({4,5})");
    check("Interval({1,2})+Interval({3,5},{7,9})", "Interval({4,7},{8,11})");

    // Times
    check("Interval({-2,1})*Interval({3,4})", "Interval({-8,4})");
    check("2*Interval({1,3})", "Interval({2,6})");
    check("0*Interval({1,3})", "Interval({0,0})");
    check("Interval({1,2})*Interval({3,5},{7,9})", "Interval({3,18})");

    // Divide and Reciprocal
    check("1/Interval({2,4})", "Interval({1/4,1/2})");
    check("Interval({1,2})^(-1)", "Interval({1/2,1})");
    check("1/Interval({-2,3})", "Interval({-Infinity,-1/2},{1/3,Infinity})");
    check("Interval({-2,3})^(-1)", "Interval({-Infinity,-1/2},{1/3,Infinity})");
    check("2/Interval({-2,3})", "Interval({-Infinity,-1},{2/3,Infinity})");
    check("1/Interval({0,3})", "Interval({1/3,Infinity})");
    check("1/Interval({-3,0})", "Interval({-Infinity,-1/3})");
    check("1/Interval({-4,-2})", "Interval({-1/2,-1/4})");

    // Power
    check("Interval({-1,2})^2", "Interval({0,4})");
    check("Interval({-3,-1})^2", "Interval({1,9})");
    check("Interval({2,3})^2", "Interval({4,9})");
    check("Interval({2,3})^3", "Interval({8,27})");
    check("Interval({-2,1})^3", "Interval({-8,1})");

    // Interval Power Interval
    check("Interval({2,3})^Interval({2,3})", "Interval({4,27})");
    check("Interval({1/2,2})^Interval({2,3})", "Interval({1/8,8})");
    check("Interval({2,3})^Interval({-1,1})", "Interval({1/3,3})");
    check("Interval({3,5})^Interval({-2,-1})", "Interval({1/25,1/3})");
    check("Interval({0,2})^Interval({2,3})", "Interval({0,8})");
    check("Interval({-2,3})^Interval({2,3})", "Interval({-2,3})^Interval({2,3})");
  }

  /**
   * Tests for Min, Max, MinMax, and unions/intersections of intervals.
   */
  @Test
  public void testIntervalPropertiesAndSets() {
    // Min / Max / MinMax
    check("Min(Interval({3,5}))", "3");
    check("Max(Interval({1,3},{5,7}))", "7");
    check("Min(Interval({3,5},{1,2}))", "1");
    check("MinMax(Interval({2,7}))", "{2,7}");
    check("MinMax(Interval({-3,4}))", "{-3,4}");
    check("MinMax(Interval({1,2},{5,8}))", "{1,8}");
    check("MinMax(Interval({2,7}),1)", "{1,8}");
    check("MinMax(Interval({a,b}))", "MinMax(Interval({a,b}))");

    // Union and Intersection
    check("IntervalUnion(Interval({1,3}),Interval({5,7}))", "Interval({1,3},{5,7})");
    check("IntervalUnion(Interval({1,4}),Interval({3,7}))", "Interval({1,7})");
    check("IntervalIntersection(Interval({1,3}),Interval({2,5}))", "Interval({2,3})");
    check("IntervalIntersection(Interval({1,2}),Interval({4,5}))", "Interval()");
  }

  /**
   * Tests for IntervalMemberQ and relational operators.
   */
  @Test
  public void testIntervalMembershipAndComparisons() {
    // IntervalMemberQ
    check("IntervalMemberQ(Interval({1,5}),3)", "True");
    check("IntervalMemberQ(Interval({1,5}),6)", "False");
    check("IntervalMemberQ(Interval({1,5}),Interval({2,3}))", "True");
    check("IntervalMemberQ(Interval({1,3},{5,7}),4)", "False");
    check("IntervalMemberQ(Interval({1,3},{5,7}),6)", "True");
    check("IntervalMemberQ(Interval({1,5}),{2,7})", "{True,False}");
    check("IntervalMemberQ(Interval({1,5}),{0,3,6})", "{False,True,False}");
    check("IntervalMemberQ(Interval({1,3},{5,7}),{2,4,6})", "{True,False,True}");
    check("IntervalMemberQ(Interval({1,5}),{})", "{}");

    // Comparisons
    check("Less(Interval({1,2}),Interval({5,6}))", "True");
    check("Less(Interval({1,5}),Interval({3,7}))", "Interval({1,5})<Interval({3,7})");
    check("Greater(Interval({5,6}),3)", "True");
    check("LessEqual(Interval({1,2}),Interval({2,3}))", "True");
    check("GreaterEqual(Interval({5,6}),Interval({3,4}))", "True");
    check("Interval({2,3})<Interval({4,5})", "True");
    check("Interval({4,5})<Interval({2,3})", "False");
    check("Interval({2,3})>Interval({4,5})", "False");
    check("Interval({2,3})<=Interval({3,5})", "True");
    check("Interval({2,3})<4", "True");
    check("3<Interval({4,5})", "True");
    check("Interval({2,5})<Interval({4,7})", "Interval({2,5})<Interval({4,7})");
    check("Interval({1,2})<Interval({2,3})", "Interval({1,2})<Interval({2,3})");
    check("Interval({2,3})<2.5", "Interval({2,3})<2.5");

    // Equality
    check("Interval({2,3})==Interval({4,5})", "False");
    check("Interval({2,3})!=Interval({4,5})", "True");
    check("Interval({2,3})==Interval({2,3})", "True");
  }

  /**
   * Tests for CenteredInterval intersection/union
   */
  // @Test
  // public void testCenteredIntervals() {
  // check("CenteredInterval(5,1)", "CenteredInterval(5,1)");
  // check("IntervalIntersection(CenteredInterval(5,1),CenteredInterval(7,2))",
  // "CenteredInterval(11/2,1/2)");
  // check("IntervalUnion(CenteredInterval(5,1),CenteredInterval(7,2))",
  // "CenteredInterval(13/2,5/2)");
  // check("IntervalIntersection(CenteredInterval(2+3*I,1+I),CenteredInterval(1+I,2+2*I))",
  // "CenteredInterval(2+(5*I)/2,1+I/2)");
  // check("IntervalUnion(CenteredInterval(2+3*I,1+I),CenteredInterval(1+I,2+2*I))",
  // "CenteredInterval(1+(3*I)/2,2+(5*I)/2)");
  // check("IntervalIntersection(CenteredInterval(0,1),CenteredInterval(10,1))", "Interval()");
  // }

  /**
   * Tests for the arithmetic of real centered intervals through their <code>Interval</code>.
   */
  @Test
  public void testCenteredIntervalArithmetic() {
    // arbitrary precision ends keep their precision
    check("Precision(First(CenteredInterval(N(3,30), N(1/2,30)) + CenteredInterval(N(1,30), N(1/4,30))))", //
        "30");
    check("IntervalMemberQ(Sin(CenteredInterval(N(3/2,30), N(1/5,30))), Sin(N(13/10,30)))", //
        "True");
    // non-rational exact ends become machine reals instead of nesting
    check("LeafCount(Nest(Exp(#)-#&, CenteredInterval(1/3,1/7), 6))<30", //
        "True");
    check("IntervalMemberQ(Exp(CenteredInterval(1/2, 1/4)), Exp(3/4))", //
        "True");
    check("CenteredInterval(5, 1/3) + CenteredInterval(-2, 1/6)", //
        "CenteredInterval(3,1/2)");
    check("CenteredInterval(2, 1/2) * CenteredInterval(-3, 1)", //
        "CenteredInterval(-13/2,7/2)");
    check("3 * CenteredInterval(1/3, 1/9)", //
        "CenteredInterval(1,1/3)");
    check("CenteredInterval(1/2, 1/4)^2", //
        "CenteredInterval(5/16,1/4)");
    check("CenteredInterval(4, 1) - CenteredInterval(4, 1)", //
        "CenteredInterval(0,2)");
    check("1/CenteredInterval(3, 1)", //
        "CenteredInterval(3/8,1/8)");
    check("Cos(CenteredInterval(0., 0.5))", //
        "CenteredInterval(0.938791,0.0612087)");
    check("IntervalMemberQ(Exp(CenteredInterval(1/2, 1/4)), Exp(0.7))", //
        "True");
    check("IntervalMemberQ(CenteredInterval(2.5, 0.25) * CenteredInterval(-1, 1/2), -2.75*1.5)", //
        "True");
    // a pole inside or a complex centered interval stays unevaluated
    check("1/CenteredInterval(0, 1)", //
        "1/CenteredInterval(0,1)");
    check("CenteredInterval(2+I, 1/2) + 1", //
        "1+CenteredInterval(2+I,1/2)");
    check("CenteredInterval(4, 1) + y", //
        "y+CenteredInterval(4,1)");
    // conversions
    check("Interval(CenteredInterval(4, 3/2))", //
        "Interval({5/2,11/2})");
    check("CenteredInterval(Interval({-1, 7}))", //
        "CenteredInterval(3,4)");
    check("CenteredInterval(Interval({0, 1}, {3, 6}))", //
        "CenteredInterval(3,3)");
  }

  /**
   * Tests for sign predicates, Abs, Floor, Ceiling, Round.
   */
  @Test
  public void testIntervalSignAndRounding() {
    // Signs
    check("Positive(Interval({1,5}))", "True");
    check("Negative(Interval({1,5}))", "False");
    check("NonNegative(Interval({1,5}))", "True");
    check("NonPositive(Interval({1,5}))", "False");
    check("Positive(Interval({-5,-1}))", "False");
    check("Negative(Interval({-5,-1}))", "True");
    check("NonPositive(Interval({-5,-1}))", "True");

    check("Positive(Interval({-1,5}))", "Positive(Interval({-1,5}))");
    check("Negative(Interval({-1,5}))", "Negative(Interval({-1,5}))");

    check("Positive(Interval({0,5}))", "False");
    check("NonNegative(Interval({0,5}))", "True");
    check("NonPositive(Interval({-5,0}))", "True");
    // a union encloses one unknown value (WMA): undecided unless every part decides alike
    check("Positive(Interval({-2,-1},{1,2}))", "Positive(Interval({-2,-1},{1,2}))");
    check("Negative(Interval({-2,-1},{1,2}))", "Negative(Interval({-2,-1},{1,2}))");
    check("Positive(Interval({1,2},{-2,-1}))", "Positive(Interval({-2,-1},{1,2}))");
    check("Positive(Interval({1,2},{3,4}))", "True");
    check("Positive(Interval({-4,-3},{-2,-1}))", "False");
    check("Positive(Interval({-5,5},{-3,-2}))", "Positive(Interval({-5,5}))");
  }

  @Test
  public void testIntervalAbs() {
    // Abs
    check("Abs(Interval({-2,3}))", "Interval({0,3})");
    check("Abs(Interval({-3,1}))", "Interval({0,3})");
    check("Abs(Interval({2,5}))", "Interval({2,5})");
    check("Abs(Interval({-5,-2}))", "Interval({2,5})");
    check("Abs(Interval({1,2},{4,5}))", "Interval({1,2},{4,5})");
    check("Abs(Interval({-5,-2},{2,5}))", "Interval({2,5})");
  }

  @Test
  public void testIntervalFloorCeilingRound() {
    // Floor / Ceiling / Round
    check("Round(Interval({1.2,3.8}))", "Interval({1,4})");
    check("Floor(Interval({1.2,3.8}))", "Interval({1,3})");
    check("Ceiling(Interval({1.2,3.8}))", "Interval({2,4})");
    check("Floor(Interval({-2,2}))", "Interval({-2,2})");
    check("Round(Interval({1,3},{5,7}))", "Interval({1,3},{5,7})");
  }

  /**
   * Tests for monotonic elementary and trigonometric functions over intervals.
   */
  @Test
  public void testElementaryAndTrigonometricFunctions() {
    // Basic Elementary
    check("Sqrt(Interval({4,9}))", "Interval({2,3})");
    check("Sqrt(Interval({0,16}))", "Interval({0,4})");
    check("Sqrt(Interval({1,4},{9,16}))", "Interval({1,2},{3,4})");
    check("Exp(Interval({0,1}))", "Interval({1,E})");
    check("Exp(Interval({-1,1}))", "Interval({1/E,E})");
    check("Log(Interval({1,E}))", "Interval({0,1})");
    check("Log(Interval({1,100}))", "Interval({0,Log(100)})");
    check("Sqrt(Interval({-1,4}))", "Sqrt(Interval({-1,4}))");

    // Hyperbolic
    check("Sinh(Interval({0,1}))", "Interval({0,Sinh(1)})");
    check("Tanh(Interval({0,1}))", "Interval({0,Tanh(1)})");
    check("ArcSinh(Interval({0,1}))", "Interval({0,ArcSinh(1)})");
    check("ArcTanh(Interval({0,1/2}))", "Interval({0,ArcTanh(1/2)})");
    check("Cosh(Interval({-1,1}))", "Interval({1,Cosh(1)})");
    check("Cosh(Interval({-2,1}))", "Interval({1,Cosh(2)})");
    check("Cosh(Interval({1,2}))", "Interval({Cosh(1),Cosh(2)})");
    check("Cosh(Interval({-2,-1}))", "Interval({Cosh(1),Cosh(2)})");
    check("ArcCosh(Interval({2,3}))", "Interval({ArcCosh(2),ArcCosh(3)})");
    check("Sech(Interval({-1,1}))", "Interval({Sech(1),1})");
    check("Sech(Interval({1,2}))", "Interval({Sech(2),Sech(1)})");
    check("Coth(Interval({1,2}))", "Interval({Coth(2),Coth(1)})");
    check("Csch(Interval({1,2}))", "Interval({Csch(2),Csch(1)})");
    check("Coth(Interval({-1,2}))", "Interval({-Infinity,-Coth(1)},{Coth(2),Infinity})");
    check("Csch(Interval({-1,1}))", "Interval({-Infinity,-Csch(1)},{Csch(1),Infinity})");
    check("Coth(Interval({0,2}))", "Interval({Coth(2),Infinity})");
    // an end at the pole 0 contributes the one-sided infinite limit only
    check("Csch(Interval({0,3}))", "Interval({Csch(3),Infinity})");
    check("Coth(Interval({-2,0}))", "Interval({-Infinity,-Coth(2)})");
    check("Csch(Interval({-3,0}))", "Interval({-Infinity,-Csch(3)})");
    check("ArcTanh(Interval({0,2}))", "ArcTanh(Interval({0,2}))");

    // Trigonometric & Inverse Trigonometric
    check("Tan(Interval({0,1}))", "Interval({0,Tan(1)})");
    check("Tan(Interval({-1,1}))", "Interval({-Tan(1),Tan(1)})");
    check("Tan(Interval({0,2}))", "Interval({-Infinity,Tan(2)},{0,Infinity})");
    check("Tan(Interval({0,Pi}))", "Interval({-Infinity,Infinity})");
    check("Tan(Interval({0,5}))", "Interval({-Infinity,Infinity})");
    check("Cot(Interval({1,2}))", "Interval({Cot(2),Cot(1)})");
    check("Cot(Interval({Pi/6,Pi/3}))", "Interval({1/Sqrt(3),Sqrt(3)})");
    check("Cot(Interval({-1,1}))", "Interval({-Infinity,-Cot(1)},{Cot(1),Infinity})");
    check("Sec(Interval({0,1}))", "Interval({1,Sec(1)})");
    check("Sec(Interval({-1,1}))", "Interval({1,Sec(1)})");
    check("Sec(Interval({2,4}))", "Interval({Sec(2),-1})");
    check("Sec(Interval({0,2}))", "Interval({-Infinity,Sec(2)},{1,Infinity})");
    check("Sec(Interval({0,Pi}))", "Interval({-Infinity,-1},{1,Infinity})");
    check("Csc(Interval({1,2}))", "Interval({1,Csc(1)})");
    check("Csc(Interval({-1,1}))", "Interval({-Infinity,-Csc(1)},{Csc(1),Infinity})");
    check("Csc(Interval({0,7}))", "Interval({-Infinity,-1},{1,Infinity})");
    check("ArcTan(Interval({0,1}))", "Interval({0,Pi/4})");
    check("ArcSin(Interval({0,1/2}))", "Interval({0,Pi/6})");
    check("ArcSin(Interval({-1,1}))", "Interval({-Pi/2,Pi/2})");
    check("ArcCos(Interval({0,1/2}))", "Interval({Pi/3,Pi/2})");

    // Sine and Cosine special ranges
    check("Sin(Interval({Pi/6,Pi/3}))", "Interval({1/2,Sqrt(3)/2})");
    check("Sin(Interval({0,Pi}))", "Interval({0,1})");
    check("Sin(Interval({0,2*Pi}))", "Interval({-1,1})");
    check("Sin(Interval({-Pi/2,Pi/2}))", "Interval({-1,1})");
    check("Sin(Interval({Pi,2*Pi}))", "Interval({-1,0})");
    check("Cos(Interval({0,Pi}))", "Interval({-1,1})");
    check("Cos(Interval({0,Pi/2}))", "Interval({0,1})");
    check("Cos(Interval({Pi/3,2*Pi/3}))", "Interval({-1/2,1/2})");
  }
}
