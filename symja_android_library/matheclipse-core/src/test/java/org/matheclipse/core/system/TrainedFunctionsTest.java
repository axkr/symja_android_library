package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Predict, DimensionReduce, DimensionReduction and LearnDistribution. */
public class TrainedFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testPredictForms() {
    check("Predict({2->7,3->10,5->16},10)", //
        "31.0");
    // the least squares line
    check("Predict({2,3,5}->{7,10,15},{4,6})", //
        "{12.42857,17.71429}");
    check("Chop(Predict({{1,1}->2,{1,2}->5,{2,1}->1,{3,3}->6},{{4,5},{0,0}}),10^(-9))", //
        "{11.0,0}");
    // the keys of an association may be the examples or their values
    check("Predict(<|1->4,3->8|>,7)", //
        "Predict(<|1->4,3->8|>,7)");
    // the second column has the values
    check("Predict({{1,9,2},{1,12,3},{2,8,2}}->2,{4,4})", //
        "12.0");
  }

  @Test
  public void testPredictMethods() {
    check("Predict({1->10,2->20,3->60,9->5},2.2,Method->{\"NearestNeighbors\",\"NeighborsNum"
        + "ber\"->1})", //
        "20.0");
    check("Predict({1->10,2->20,3->60,9->5},2.2,Method->\"NearestNeighbors\")", //
        "30.0");
    // the examples do not determine a linear function
    check("Information(Predict({{1,3}->1,{2,6}->5,{3,9}->2,{4,12}->8}),\"Method\")", //
        "NearestNeighbors");
    check("Predict({{1,3}->1,{2,6}->5,{3,9}->2,{4,12}->8},Method->\"LinearRegression\")", //
        "Predict({{1,3}->1,{2,6}->5,{3,9}->2,{4,12}->8},Method->LinearRegression)");
    check("Predict({1->x,2->3})", //
        "Predict({1->x,2->3})");
    check("Predict({1->2,2->3},Method->\"RandomForest\")", //
        "Predict({1->2,2->3},Method->RandomForest)");
  }

  @Test
  public void testPredictorFunction() {
    check("pp=Predict({0->1,1->4,2->5,3->8}); "
        + "{pp(4),pp({0,4}),pp(4,\"Distribution\"),pp(4,\"Properties\")}", //
        "{10.0,{1.2,10.0},NormalDistribution(10.0,0.632456),{Decision,Distribution,Properties}}");
    check("pp=Predict({0->1,1->4,2->5,3->8}); "
        + "{Information(pp,\"FeatureNumber\"),Information(pp,\"MethodOption\")}", //
        "{1,Method->LinearRegression}");
    check("Predict({0->1,1->4,2->5,3->8})", //
        "PredictorFunction(<|Method->LinearRegression,FeatureNumber->1,ExampleNumber->4|>)");
    check("pp=Predict({{0,1}->1,{1,3}->4,{2,2}->5}); "
        + "{pp({1,1}),pp({{1,1},{0,1}}),Head(pp({1,1,1}))===pp}", //
        "{2.66667,{2.66667,1.0},True}");
    check("pp=Predict({0->1,1->4,2->5,3->8}); ToExpression(ToString(pp,InputForm))===pp", //
        "True");
  }

  @Test
  public void testDimensionReduce() {
    // the columns have the standard deviation 1
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0},{2,2,6}}; "
        + "zz=Transpose(Map((#-Mean(#))/Sqrt(Mean((#-Mean(#))^2))&,Transpose(mm))); "
        + "Max(Abs(Abs(DimensionReduce(mm,2))-Abs(Take(PrincipalComponents(zz),All,2))))<10^(-12)", //
        "True");
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0},{2,2,6}}; "
        + "Max(Abs(DimensionReduce(mm,2,Method->\"MultidimensionalScaling\")"
        + "-Take(PrincipalComponents(mm),All,2)))<10^(-12)", //
        "True");
    // one dimension keeps almost all of the variance
    check("Dimensions(DimensionReduce({{1,2,3},{2,4,6.1},{3,6.1,9},{5,10,15}}))", //
        "{4,1}");
    check("DimensionReduce({{1,2},{3,4}},10^6)", //
        "DimensionReduce({{1,2},{3,4}},1000000)");
  }

  @Test
  public void testDimensionReduceMoreDimensions() {
    check("DimensionReduce({{1,2},{5,3}},4)", //
        "{{-1.41421,0.0,0.0,0.0},{1.41421,0.0,0.0,0.0}}");
    // the second column is constant
    check("DimensionReduce({{0.1,0.7},{0.4,0.7},{0.1,0.7}},2)", //
        "{{-0.707107,0.0},{1.41421,0.0},{-0.707107,0.0}}");
  }

  @Test
  public void testDimensionReduceNumbers() {
    check("DimensionReduce({2,4,9,5},1)", //
        "{{-1.1767},{-0.392232},{1.56893},{0.0}}");
    check("rr=DimensionReduction({2,4,9,5}); "
        + "{rr(5),rr({5,9}),rr({4}),rr({2,9},\"ReconstructedData\"),rr(4,\"ReconstructedData\"),"
        + "ToExpression(ToString(rr,InputForm))===rr}", //
        "{{0.0},{{0.0},{1.56893}},{{-0.392232}},{2.0,9.0},4.0,True}");
    check("rr=DimensionReduction({2,4,9,5}); Head(rr({{5}}))===rr", //
        "True");
  }

  @Test
  public void testDimensionReducerFunctionInput() {
    // the scale is optional
    check("DimensionReducerFunction(<|\"Method\"->\"Linear\",\"Center\"->{1,2},"
        + "\"Matrix\"->{{1},{0}}|>)[{3,4}]", //
        "{2.0}");
    check("DimensionReducerFunction(<|\"Method\"->\"Linear\",\"Center\"->{1,2},"
        + "\"Scale\"->{4,1},\"Matrix\"->{{1},{0}}|>)[{3,4}]", //
        "{0.5}");
  }

  @Test
  public void testReconstruction() {
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0},{2,2,6}}; "
        + "Max(Abs(DimensionReduction(mm,3,\"ReconstructedData\")-mm))<10^(-12)", //
        "True");
    // the squared error of the standardized data is the variance of the dropped component
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0},{2,2,6}}; "
        + "zz=Transpose(Map((#-Mean(#))/Sqrt(Mean((#-Mean(#))^2))&,Transpose(mm))); "
        + "sd=Map(Sqrt(Mean((#-Mean(#))^2))&,Transpose(mm)); "
        + "ee=Map(#/sd&,DimensionReduction(mm,2,\"ReconstructedData\")-mm); "
        + "Abs(Total(Flatten(ee^2))-Last(Eigenvalues(Transpose(zz).zz)))<10^(-10)", //
        "True");
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0},{2,2,6}}; "
        + "Abs(Total(Flatten((DimensionReduction(mm,2,\"ReconstructedData\",Method->\"Latent"
        + "SemanticAnalysis\")-mm)^2))-Last(SingularValueList(mm))^2)<10^(-10)", //
        "True");
  }

  @Test
  public void testDimensionReducerFunction() {
    check("mm={{1.0,4,2},{2,1,7},{5,3,3},{8,1,0}}; rr=DimensionReduction(mm,2); "
        + "{Head(rr),Max(Abs(rr(mm)-DimensionReduce(mm,2)))<10^(-12),rr({2,1,7})==rr(mm)["
        + "[2]],Information(rr,\"Dimension\"),ToExpression(ToString(rr,InputForm))==="
        + "rr}", //
        "{DimensionReducerFunction,True,True,2,True}");
    check("DimensionReduction({{1.0,4,2},{2,1,7},{5,3,3},{8,1,0}},2)", //
        "DimensionReducerFunction(<|Method->Linear,InputDimension->3,Dimension->2|>)");
  }

  @Test
  public void testLearnNormalDistribution() {
    check("dd=LearnDistribution({2,4,4,6},Method->\"Multinormal\"); "
        + "{Mean(dd),Variance(dd),PDF(dd,4)-PDF(NormalDistribution(4,Sqrt(2)),4.0),Medi"
        + "an(dd),Information(dd,\"ExampleNumber\")}", //
        "{4.0,2.0,0.0,4.0,4}");
    check("LearnDistribution({2,4,4,6},Method->\"Multinormal\")", //
        "LearnedDistribution(<|Method->Multinormal,ExampleNumber->4,Distribution->NormalDistribution(4.0,1.41421)|>)");
    check("mm={{1.0,4},{2,1},{5,3},{8,1}}; dd=LearnDistribution(mm,Method->\"Multinormal\"); "
        + "{Mean(dd)==Mean(mm),Max(Abs(Covariance(dd)-3/4*Covariance(mm)))<10^(-12),Dimension"
        + "s(RandomVariate(dd,6)),Length(RandomVariate(dd))}", //
        "{True,True,{6,2},2}");
    // the covariance is singular
    check("LearnDistribution({{1,2},{2,4},{3,6},{5,10}},Method->\"Multinormal\")", //
        "LearnDistribution({{1,2},{2,4},{3,6},{5,10}},Method->Multinormal)");
  }

  @Test
  public void testLearnAutomaticMethod() {
    check("Table(Information(LearnDistribution(k),\"Method\"),{k,{{3,1,7.5},Range(40)^1.3,"
        + "{{1,2},{2,4},{3,6}},{4,\"p\",4},{\"p\",\"q\"}}})", //
        "{KernelDensityEstimation,KernelDensityEstimation,KernelDensityEstimation,ContingencyTable,ContingencyTable}");
    // too many vectors for a kernel around each of them
    check("Information(LearnDistribution(Table({Sin(k),Cos(3.0*k)},{k,2001})),\"Method\")", //
        "Multinormal");
  }

  @Test
  public void testLearnGaussianMixture() {
    check("dd=LearnDistribution({0,0.2,-0.2,0.1,-0.1,9,9.2,8.8,9.1,8.9},Method->\"Gaussian"
        + "Mixture\"); {Length(Last(Information(dd,\"Distribution\"))),Mean(dd),CDF(dd,4.5),"
        + "Round(NIntegrate(PDF(dd,x),{x,-3,12}),10^(-6))==1,Abs(CDF(dd,Quantile(dd,0.2))"
        + "-0.2)<10^(-9)}", //
        "{2,4.5,0.5,True,True}");
    check("dd=LearnDistribution({1,2,3,4,5},Method->{\"GaussianMixture\",\"ComponentsNumber\""
        + "->1}); Length(Last(Information(dd,\"Distribution\")))", //
        "1");
    check("LearnDistribution({1,2,3},Method->{\"GaussianMixture\",\"ComponentsNumber\"->7})", //
        "LearnDistribution({1,2,3},Method->{GaussianMixture,ComponentsNumber->7})");
  }

  @Test
  public void testLearnKernelDensity() {
    check("mm={{1.0,4},{2,1},{5,3},{8,1}}; "
        + "dd=LearnDistribution(mm,Method->\"KernelDensityEstimation\"); "
        + "{Mean(dd)==Mean(mm),PDF(dd,{2,1})>PDF(dd,{20,1}),Dimensions(RandomVariate(dd,3"
        + "))}", //
        "{True,True,{3,2}}");
    check("dd=LearnDistribution({1.0,2,5,8},Method->\"KernelDensityEstimation\"); "
        + "{Mean(dd),Round(NIntegrate(PDF(dd,x),{x,-20,30}),10^(-5))==1}", //
        "{4.0,True}");
  }

  @Test
  public void testLearnContingencyTable() {
    check("dd=LearnDistribution({\"red\",\"blue\",\"red\",\"red\"}); "
        + "{PDF(dd,\"red\"),PDF(dd,\"green\"),PDF(dd,{\"blue\",\"red\"}),Complement(RandomVariate"
        + "(dd,30),{\"red\",\"blue\"})}", //
        "{0.749875,0,{0.250125,0.749875},{}}");
    check("dd=LearnDistribution({{u,1},{v,2},{u,1},{u,2}},Method->\"ContingencyTable\"); "
        + "{PDF(dd,{u,1}),PDF(dd,{v,1})}", //
        "{0.49975,0.00024975}");
    check("dd=LearnDistribution({\"red\",\"blue\",\"red\",\"red\"},Method->{\"ContingencyTable\","
        + "\"AdditiveSmoothing\"->1}); {PDF(dd,\"red\"),PDF(dd,\"blue\")}", //
        "{0.666667,0.333333}");
    check("LearnDistribution({\"red\",\"blue\"},Method->{\"ContingencyTable\","
        + "\"AdditiveSmoothing\"->-1})", //
        "LearnDistribution({red,blue},Method->{ContingencyTable,AdditiveSmoothing->-1})");
    // numbers and symbols are different values
    check("dd=LearnDistribution({3,u,u,5}); {Information(dd,\"Method\"),PDF(dd,u)>PDF(dd,3)}", //
        "{ContingencyTable,True}");
    check("LearnDistribution({3,u^2,5})", //
        "LearnDistribution({3,u^2,5})");
    check("Information(LearnDistribution({True,False,True}),\"Method\")", //
        "ContingencyTable");
  }

  @Test
  public void testSparseArrays() {
    check("mm={{1.0,4,0},{0,1,7},{5,0,3},{8,1,0}}; {DimensionReduce(SparseArray(mm),2)==D"
        + "imensionReduce(mm,2),Predict(SparseArray(mm)->{1,2,3,4},Method->\"NearestNeigh"
        + "bors\")===Predict(mm->{1,2,3,4},Method->\"NearestNeighbors\"),LearnDistributio"
        + "n(SparseArray(mm[[All,{1,2}]]))===LearnDistribution(mm[[All,{1,2}]])}", //
        "{True,True,True}");
    check("Predict({SparseArray({1,2})->1,{2,1}->2,{3,5}->3,{4,4}->5},SparseArray({1,1}))"
        + "==Predict({{1,2}->1,{2,1}->2,{3,5}->3,{4,4}->5},{1,1})", //
        "True");
  }

  @Test
  public void testDistributionOfExactFit() {
    check("pp=Predict({1->4,2->4,5->4}); dd=pp(3,\"Distribution\"); {Head(dd),First(dd),0"
        + "<Last(dd)<10^(-14)}", //
        "{NormalDistribution,4.0,True}");
    // two examples of a line leave the errors undetermined
    check("pp=Predict({1->4,2->7}); {pp(3),Head(pp(3,\"Distribution\"))===pp}", //
        "{10.0,True}");
  }

  @Test
  public void testSingularComponents() {
    // fewer points than dimensions
    check("SeedRandom(11); dd=LearnDistribution(RandomReal(1,{60,45}),Method->{\"Gaussian"
        + "Mixture\",\"ComponentsNumber\"->2}); {Head(dd),Length(Mean(dd))}", //
        "{LearnedDistribution,45}");
  }

  @Test
  public void testContingencyTableOfVectors() {
    check("dd=LearnDistribution({{\"p\",\"q\"},{\"r\",\"s\"},{\"p\",\"q\"},{\"p\",\"s\"}}"
        + "); {PDF(dd,{{\"p\",\"q\"},{\"p\",\"s\"},{\"r\",\"q\"}}),PDF(dd,{\"p\",\"q\"}),"
        + "PDF(dd,{\"q\",\"p\"})}", //
        "{{0.49975,0.25,0.00024975},0.49975,0}");
  }

  @Test
  public void testContingencyTableCombinations() {
    // the frequencies of all combinations of the components have the sum 1
    check("dd=LearnDistribution({{\"p\",\"q\"},{\"r\",\"s\"},{\"p\",\"q\"},{\"p\",\"t\"}});"
        + "Total(Flatten(Table(PDF(dd,{a,b}),{a,{\"p\",\"r\"}},{b,{\"q\",\"s\",\"t\"}})))", //
        "1.0");
    check("PDF(LearnDistribution({{\"p\",\"q\"},{\"r\",\"s\"}}),{{\"p\",\"u\"},{\"p\"}})", //
        "{0,0}");
    check("SeedRandom(5);dd=LearnDistribution({{\"p\",\"q\"},{\"r\",\"s\"}},"
        + "Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->50});"
        + "Union(RandomVariate(dd,200))", //
        "{{p,q},{p,s},{r,q},{r,s}}");
    check("SeedRandom(5);dd=LearnDistribution({{\"p\",\"q\"},{\"r\",\"s\"}},"
        + "Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->0});"
        + "Union(RandomVariate(dd,200))", //
        "{{p,q},{r,s}}");
  }

  @Test
  public void testContingencyTableOfLongVectors() {
    // 2^1100 combinations
    check("v=Table(If(EvenQ(Quotient(k,2^Mod(j,3))),\"u\",\"w\"),{k,0,5},{j,1100});"
        + "Head(LearnDistribution(v))", "LearnDistribution");
    check("d=LearnDistribution(v,Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->0});"
        + "Table(PDF(d,v[[k]]),{k,6})*6", "{1.0,1.0,1.0,1.0,1.0,1.0}");
  }

  @Test
  public void testContingencyTableOfVariable() {
    check("d=LearnDistribution({4,4,7},Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->0});"
        + "Head(PDF(d,x))", "PDF");
    check("Round(3*{PDF(d,x)/.x->4,PDF(d,x)/.x->7,PDF(d,5)})", "{2,1,0}");
    check("d=LearnDistribution({cat,dog,cat});{Head(PDF(d,bird)),PDF(d,cat)>1/2,PDF(d,2)}",
        "{PDF,True,0}");
    check("d=LearnDistribution({{\"u\",\"v\"},{\"w\",\"v\"}});"
        + "{Head(PDF(d,{x,\"v\"})),PDF(d,{\"u\",\"x\"})}", "{PDF,0}");
  }

  @Test
  public void testContingencyTableProbability() {
    check("d=LearnDistribution({4,4,7},Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->0});"
        + "Round(3*{Probability(x>5,Distributed(x,d)),Expectation(x^2,Distributed(x,d)),"
        + "NProbability(x<5,Distributed(x,d)),NExpectation(x,Distributed(x,d))})", "{1,81,2,15}");
    check("Expectation(c*x,Distributed(x,d))-5*c//Chop", "0");
    check("Head(Probability(x>c,Distributed(x,d)))", "Probability");
    check("d=LearnDistribution({\"u\",\"w\",\"u\"},"
        + "Method->{\"ContingencyTable\",\"AdditiveSmoothing\"->0});"
        + "{Round(3*Probability(x==\"u\",Distributed(x,d))),Head(Expectation(x,Distributed(x,d)))}",
        "{2,Expectation}");
    // also the combinations which aren't examples
    check("d=LearnDistribution({{\"u\",1},{\"w\",1},{\"u\",2}},Method->\"ContingencyTable\");"
        + "Chop({Probability(r==1||r==2,Distributed({s,r},d))-1,"
        + "Probability(s==\"w\"&&r==2,Distributed({s,r},d))-PDF(d,{\"w\",2})})", "{0,0}");
  }

  @Test
  public void testDensityOfManyKernels() {
    check("v=Table({Mod(k*37,101)/100.0,Mod(k*59,103)/100.0},{k,1500});d=LearnDistribution(v);"
        + "p=TimeConstrained(PDF(d,v),20,limited);Length(p)", "1500");
    check("Chop(p[[5]]-(PDF(d,{x,y})/.{x->v[[5,1]],y->v[[5,2]]}),10^-10)", "0");
    // components with different covariances
    check("d=LearnedDistribution(<|\"Method\"->\"GaussianMixture\",\"ExampleNumber\"->9,"
        + "\"Distribution\"->MixtureDistribution({0.25,0.75},"
        + "{MultinormalDistribution({0.0,1.0},{{2.0,0.5},{0.5,1.0}}),"
        + "MultinormalDistribution({3.0,1.0},{{1.0,0.0},{0.0,4.0}})})|>);"
        + "Chop(PDF(d,{1,2})-(PDF(d,{x,y})/.{x->1,y->2}),10^-12)", "0");
  }
}
