package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums and products over list values, <code>SortBy</code> with several functions, patterns named
 * like an iterator, assignments left by <code>Return</code>, and series of composed special
 * functions.
 */
public class ListSummandAndSortKeysTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumOfListValue() {
    check("v={3,5}; Sum(v+{0,k},{k,3})", //
        "{9,21}");
    check("v={3,5}; Sum({1,k}*v,{k,3})", //
        "{9,30}");
    check("w={2,7,1}; Sum(Total(w+{k,0,1}),{k,4})", //
        "54");
    check("h(n_):={n,2}; Sum(h(k)+{0,j},{k,2},{j,3})", //
        "{9,24}");
    check("v={3,5}; Sum(v+{0,k},{k,n})", //
        "{3*n,5*n+1/2*n*(1+n)}");
  }

  @Test
  public void testProductOfListValue() {
    check("v={3,5}; Product(v+{0,k},{k,2})", //
        "{9,42}");
    check("v={1,3}; Product(v+{0,k},{k,n})", //
        "{1,Gamma(4+n)/6}");
    check("v={3,5}; Product(v*{1,k+j},{k,n},{j,2})", //
        "{9^n,1/2*25^n*Gamma(2+n)*Gamma(3+n)}");
    // a test isn't decided for the symbolic index
    check("h(k_):=If(PrimeQ(k),{1,2},{3,k}); Product(h(k),{k,n})", //
        "Product(h(k),{k,n})");
  }

  @Test
  public void testProductOfIndexTest() {
    check("h(k_):=If(PrimeQ(k),k,1); Product(h(k),{k,n})/.n->7", //
        "210");
    check("Product(If(EvenQ(k),1,k),{k,n})", //
        "Product(If(EvenQ(k),1,k),{k,n})");
    check("Product(If(EvenQ(k),1,k),{k,n})/.n->7", //
        "105");
  }

  @Test
  public void testSortByFunctionList() {
    check("SortBy({{3,1},{2,8},{3,0},{2,5}},{First,Last})", //
        "{{2,5},{2,8},{3,0},{3,1}}");
    // elements with equal values stay in the order of the list
    check("SortBy({{3,1},{2,8},{3,0},{2,5}},{First})", //
        "{{2,8},{2,5},{3,1},{3,0}}");
    check("SortBy({{3,1},{2,8},{3,0},{2,5}},First)", //
        "{{2,5},{2,8},{3,0},{3,1}}");
    check("SortBy({\"pear\",\"fig\",\"plum\",\"kiwi\",\"date\"},{StringLength,StringTake(#,1)&})", //
        "{fig,date,kiwi,pear,plum}");
    check("SortBy({{3,1},{2,8},{3,0},{2,5}},{First,Last},Greater)", //
        "{{3,1},{3,0},{2,8},{2,5}}");
    check("SortBy(<|p->4,q->1,r->4,s->2|>,{-#&})", //
        "<|p->4,r->4,s->2,q->1|>");
    // no function decides: the canonical order
    check("SortBy({5,2,9},{})", //
        "{2,5,9}");
  }

  @Test
  public void testFunctionListOfSortByRelatives() {
    check("ReverseSortBy({{4,1},{1,6},{4,0},{1,2}},{First})", //
        "{{4,1},{4,0},{1,6},{1,2}}");
    check("ReverseSortBy({{4,1},{1,6},{4,0},{1,2}},{First,Last})", //
        "{{4,1},{4,0},{1,6},{1,2}}");
    check("ReverseSortBy({4,7,1},{})", //
        "{7,4,1}");
    check("OrderingBy({{4,1},{1,6},{4,0},{1,2}},{First})", //
        "{2,4,1,3}");
    // elements with the same value of a single function are in canonical order
    check("OrderingBy({{4,1},{1,6},{4,0},{1,2}},First)", //
        "{4,2,3,1}");
    check("OrderingBy({6,2,-6,1},Abs,-2)", //
        "{3,1}");
    check("KeySortBy(<|{4,1}->a,{1,6}->b,{4,0}->c,{1,2}->d|>,{First})", //
        "<|{1,6}->b,{1,2}->d,{4,1}->a,{4,0}->c|>");
    check("MaximalBy({{4,1},{1,6},{4,6},{1,2}},{Last,First})", //
        "{{4,6}}");
    check("TakeLargestBy({{4,1},{1,6},{4,0},{1,2}},{First,Last},3)", //
        "{{4,1},{4,0},{1,6}}");
    check("TakeSmallestBy({{4,1},{1,6},{4,0},{1,2}},{First,Last},2)", //
        "{{1,2},{1,6}}");
    check("DeleteDuplicatesBy({{4,1},{1,6},{4,0},{1,2}},{First})", //
        "{{4,1},{1,6}}");
  }

  @Test
  public void testPatternNamedLikeParameter() {
    check("Function(k,Cases({3,9},k_:>k+1))[5]", //
        "{4,10}");
    check("Array(Function(k,Cases({3,9},k_/;k>4)),2)", //
        "{{9},{9}}");
    check("Function(k,h(k_):=k+1)[5]; h(20)", //
        "21");
    check("Function(k,Replace(k,x_:>x+k))[5]", //
        "10");
  }

  @Test
  public void testPatternNamedLikeIterator() {
    check("Table(Cases({7,8},k_:>k+1),{k,2})", //
        "{{8,9},{8,9}}");
    check("Table({k,Cases({7,8},k_/;k>7)},{k,2})", //
        "{{1,{8}},{2,{8}}}");
    check("Table({k,m}/.m_Integer:>m*10,{m,2})", //
        "{{k,10},{k,20}}");
  }

  @Test
  public void testReturnInAssignment() {
    // the value which leaves the right-hand side is remembered
    check("g(n_):=g(n)=(If(n>4,Return(-1));n^2); {g(6),g(3),Length(DownValues(g))}", //
        "{-1,9,3}");
    check("s(1)=1; s(n_):=s(n)=For(c=1,True,c++,If(FreeQ(Array(s,n-1),c)&&Mod(c,3)!=0,Return(c)));"
        + "Array(s,6)", //
        "{1,2,4,5,7,8}");
  }

  @Test
  public void testRecurrenceTableChainedInitialValues() {
    check("RecurrenceTable({u(n+1)==2*u(n)-3*u(n-1),u(0)==u(1)==2},u,{n,0,5})", //
        "{2,2,-2,-10,-14,2}");
    check("RecurrenceTable({u(n+1)==u(n)+w(n),w(n+1)==3*u(n),u(0)==w(0)==1},{u,w},{n,0,3})", //
        "{{1,1},{2,3},{5,6},{11,15}}");
  }

  @Test
  public void testIntegerDigitsRadixOne() {
    check("IntegerDigits(23,MixedRadix({4,1,6}))", //
        "{3,0,5}");
    check("IntegerDigits(23,MixedRadix({4,0,6}))", //
        "IntegerDigits(23,MixedRadix({4,0,6}))");
  }

  @Test
  public void testJacobiPFractionalDegree() {
    // the parity in z holds only for an integer degree
    check("JacobiP(3/2,1/4,1/3,-2/5)//N", //
        "-0.667362");
    check("JacobiP(1.5,0.25,1/3,-0.4)", //
        "-0.667362");
    // a terminating hypergeometric series
    check("JacobiP(1/2,2,-9/2,-3)", //
        "5/2");
    check("JacobiP(1/2,2,-9/2,x)", //
        "5/32*(13-x)");
    // a symbolic degree may stand for 1/2
    check("JacobiP(n,a,b,-z)", //
        "JacobiP(n,a,b,-z)");
  }

  @Test
  public void testSeriesCoefficientRemovableSingularity() {
    check("SeriesCoefficient(1/(1+ProductLog(-2*z)),{z,0,3})", //
        "36");
    check("Table(SeriesCoefficient(1/(1+ProductLog(z))^2,{z,0,n}),{n,0,3})", //
        "{1,-2,5,-13}");
  }

  @Test
  public void testSeriesAtSquareRootBranchPoint() {
    check("SeriesCoefficient(ArcCos(1-x)^2,{x,0,3})", //
        "4/45");
    check("SeriesCoefficient(ArcCos(1-x)^2,{x,0,7})", //
        "32/21021");
    check("SeriesCoefficient(ArcCos(1-x)^3,{x,0,2})", //
        "0");
    check("Series(ArcSec(1+x)^2,{x,0,3})", //
        "2*x-5/3*x^2+64/45*x^3+O(x)^4");
    check("Series(ArcCos(Cos(x))^2,{x,0,3})", //
        "x^2+O(x)^4");
    check("Series(ArcSec(2*x-1)+x,{x,1,2})", //
        "1+2*Sqrt(-1+x)+(-1+x)-5/3*(-1+x)^(3/2)+O(-1+x)^(5/2)");
    check("Series(ProductLog(-1/E+x),{x,0,1})", //
        "-1+Sqrt(2*E)*Sqrt(x)-2/3*E*x+O(x)^(3/2)");
    check("SeriesCoefficient(ProductLog(-1/E+x)^2,{x,0,2})", //
        "311/135*E^2");
  }

  @Test
  public void testSeriesQBinomial() {
    check("Series(QBinomial(5,2,q),{q,0,3})", //
        "1+q+2*q^2+2*q^3+O(q)^4");
    check("Series(QBinomial(4,2,q),{q,1,2})", //
        "6+12*(-1+q)+11*(1-q)^2+O(-1+q)^3");
    check("SeriesCoefficient(QBinomial(-4,2,q),{q,1,1})", //
        "Derivative(0,0,1)[QBinomial][-4,2,1]");
    check("QBinomial(-4,2,1)", //
        "10");
    check("Series(QBinomial(300,2,q),{q,0,4})", //
        "1+q+2*q^2+2*q^3+3*q^4+O(q)^5");
  }

  @Test
  public void testSeriesHypergeometricComposition() {
    check("Series(HypergeometricPFQ({1/3,2/3},{1},x),{x,0,2})", //
        "1+2/9*x+10/81*x^2+O(x)^3");
    check("Series(HypergeometricPFQ({a,b},{c},x),{x,0,1})", //
        "1+(a*b*x)/c+O(x)^2");
    check("SeriesCoefficient(HypergeometricPFQ({1/3,2/3},{1},27*x/((1+x)*(1-2*x)^2)),{x,0,12})", //
        "11936122643406126");
    check("Series(HypergeometricPFQ({1/3,2/3},{1},27*x^2/((1+x)*(1-2*x)^2)),{x,0,4})", //
        "1+6*x^2+18*x^3+144*x^4+O(x)^5");
  }

  @Test
  public void testMultivariateSeriesCoefficient() {
    // the words with two of each of five letters without equal neighbours
    check("SeriesCoefficient(1/(1-Sum(y(i)/(1+y(i)),{i,5})),Sequence@@Table({y(i),0,2},{i,5}))", //
        "39480");
    check("SeriesCoefficient((1-3*x*y)/(2+x-y),{x,0,2},{y,0,3})", //
        "23/32");
    check("SeriesCoefficient((x^3*y+2)/((1-x*y^2)*(3-x)^2),{x,0,5},{y,0,4})", //
        "8/243");
    check("SeriesCoefficient(1/(1-x-y)^12,{x,0,20},{y,0,25})-Binomial(45,20)*Binomial(56,11)", //
        "0");
    // the numbers of coefficients up to these orders are large
    check("SeriesCoefficient(1/((1-x)*(1-3*y)),{x,0,1800},{y,0,1700})-3^1700", //
        "0");
  }
}
