package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The arguments of optimization, list and string functions: variables which are none, counts with
 * <code>UpTo</code>, empty ranges.
 */
public class OptimizerAndListArgumentsTest extends ExprEvaluatorTestCase {

  /** A product, power, relation or rule is no variable of an optimization. */
  @Test
  public void testOptimizerVariables() {
    check("NMinimize({u*v,0<=u*v<=2},{u*v})", //
        "NMinimize({u*v,0<=u*v<=2},{u*v})");
    check("NMaximize(-u^2,{Cos(u)})", //
        "NMaximize(-u^2,{Cos(u)})");
    check("NMinValue((u-1)^2,{u==1})", //
        "NMinValue((1-u)^2,{u==1})");
    check("Maximize(-u^2,{u->1})", //
        "Maximize(-u^2,{u->1})");
    check("ArgMax(-u^2,{3*u})", //
        "ArgMax(-u^2,{3*u})");
    check("Minimize((u-1)^2,u)", //
        "{0,{u->1}}");
    check("NMinimize({(g(1)-2)^2,g(1)<=1},{g(1)})", //
        "{1.0,{g(1)->1.0}}");
    check("Minimize((g(2)-1)^2,g(2))", //
        "{0,{g(2)->1}}");
    check("MaxValue(3-(g(2)-1)^2,g(2))", //
        "3");
    check("ArgMin((g(2)-1)^2,g(2))", //
        "1");
    check("NArgMin((g(u)-1)^2,g(u))", //
        "1.0");
    check("NMinValue({g(1)+g(2),g(1)>=1/2&&g(2)>=1/4},{g(1),g(2)})", //
        "0.75");
  }

  /** UpTo(n) takes the elements there are. */
  @Test
  public void testTakeLargestCounts() {
    check("TakeLargestBy({4,-9,6,1},Abs,UpTo(2))", //
        "{-9,6}");
    check("TakeLargestBy({4,-9,6,1},Abs,UpTo(7))", //
        "{-9,6,4,1}");
    check("TakeSmallestBy({4,-9,6,1},Abs,UpTo(0))", //
        "{}");
    check("TakeLargest({4,-9,6,1},UpTo(3))", //
        "{6,4,1}");
    check("TakeSmallest(<|a->4,b->1|>,UpTo(5))", //
        "<|b->1,a->4|>");
    check("TakeLargest({4,-9,6,1},0)", //
        "{}");
    check("TakeLargest({4,-9,6,1},5)", //
        "TakeLargest({4,-9,6,1},5)");
    check("TakeLargest({4,-9,6,1},Infinity)", //
        "TakeLargest({4,-9,6,1},Infinity)");
    check("TakeLargest({4,-9,6,1},10^20)", //
        "TakeLargest({4,-9,6,1},100000000000000000000)");
  }

  /** UpTo(n) keeps a shorter last part. */
  @Test
  public void testStringPartitionUpTo() {
    check("StringPartition(\"mnopqrstu\",UpTo(4))", //
        "{mnop,qrst,u}");
    check("StringPartition(\"mnopqrstu\",UpTo(4),3)", //
        "{mnop,pqrs,stu}");
    check("StringPartition(\"mnopqrstu\",UpTo(4),6)", //
        "{mnop,stu}");
    check("StringPartition(\"\",UpTo(3))", //
        "{}");
    check("StringPartition(\"mnopqrstu\",UpTo(0))", //
        "StringPartition(mnopqrstu,UpTo(0))");
    // the first argument is one string
    check("StringPartition({\"mnop\",\"qrs\"},2)", //
        "StringPartition({mnop,qrs},2)");
    check("StringPartition({},UpTo(3))", //
        "StringPartition({},UpTo(3))");
  }

  /** A problem <code>{f}</code> has no constraint. */
  @Test
  public void testProblemWithoutConstraint() {
    check("Maximize({5-(p+2)^2-3*q^2},{p,q})", //
        "{5,{p->-2,q->0}}");
    check("ArgMax({5-(p+2)^2-3*q^2},{p,q})", //
        "{-2,0}");
    check("MaxValue({5-(p+2)^2-3*q^2},{p,q})", //
        "5");
    check("Minimize({(2*p-1)^2+4},p)", //
        "{4,{p->1/2}}");
    check("ArgMin({(2*p-1)^2+4},p)", //
        "1/2");
    check("Minimize({(2*p-1)^2+q^2},{p,q},Reals)", //
        "{0,{p->1/2,q->0}}");
    check("Minimize({},p)", //
        "Minimize({},p)");
  }

  /** The specifications which are no count. */
  @Test
  public void testTakeLargestMessages() {
    check("TakeLargest({8,3,5},m)", //
        "TakeLargest({8,3,5},m)");
    check("TakeSmallest({8,3,5},UpTo(-2))", //
        "TakeSmallest({8,3,5},UpTo(-2))");
    check("TakeSmallest({8,3,5},UpTo(10^20))", //
        "{3,5,8}");
    check("Check(TakeLargest({8,3,5},m),bad,TakeLargest::innfup)", //
        "bad");
    check("Check(TakeSmallestBy({8,3,5},Abs,UpTo(m)),bad,TakeSmallestBy::innfup)", //
        "bad");
    check("Check(StringPartition({\"mnop\"},2),bad,StringPartition::string)", //
        "bad");
  }

  /** An empty range with a negative step has to start in the list. */
  @Test
  public void testEmptyRangeBeforeTheFirstElement() {
    check("Take(Range(9),{0,1,-1})", //
        "Take({1,2,3,4,5,6,7,8,9},{0,1,-1})");
    check("Take(Range(9),{1,2,-1})", //
        "{}");
    check("Drop(Range(9),{0,1,-1})", //
        "Drop({1,2,3,4,5,6,7,8,9},{0,1,-1})");
  }

  /** The range {-1,1} is the default one. */
  @Test
  public void testClipWithDefaultRange() {
    check("Clip(u,{-1,1})", //
        "Clip(u)");
    check("Clip({u,5,1/3},{-1,1})", //
        "Clip({u,5,1/3})");
    check("Clip({5,1/3},{-1,1})", //
        "{1,1/3}");
    check("Clip(u,{-1.0,1})", //
        "Clip(u,{-1.0,1})");
    check("Clip(u,{-1,1},{p,q})", //
        "Clip(u,{-1,1},{p,q})");
    check("Clip({u,7},{-1,1},{-1,1})", //
        "Clip({u,7})");
    check("Clip(u,{-1,1},{-1.0,1})", //
        "Clip(u,{-1,1},{-1.0,1})");
  }

  /** The factor I is distributed if the terms are real then. */
  @Test
  public void testRealFormOfCschIntegrals() {
    check("Integrate(Csch(2*t)^3,t)", //
        "ArcTanh(Cosh(2*t))/4-1/4*Coth(2*t)*Csch(2*t)");
    check("Integrate(Csch(t)^5,t)", //
        "-3/8*ArcTanh(Cosh(t))+3/8*Coth(t)*Csch(t)-1/4*Coth(t)*Csch(t)^3");
  }
}
