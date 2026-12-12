package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** State-space models, their structure matrices, and option values and cash flows. */
public class StateSpaceFinanceTest extends ExprEvaluatorTestCase {

  @Test
  public void testStateSpaceModel() {
    // without a direct term, and with the states as outputs: kept as given
    check("StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{1,0}}})", //
        "StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{1,0}}})");
    check("TransferFunctionModel(StateSpaceModel({{{-1,0},{0,-3}},{{1},{2}}}))", //
        "TransferFunctionModel({{{3+s},{2+2*s}},3+4*s+s^2},s)");
    check("ObservabilityMatrix(StateSpaceModel({{{-1,0},{0,-3}},{{1},{2}}}))", //
        "{{1,0},{0,1},{-1,0},{0,-3}}");
    // inconsistent dimensions
    check("StateSpaceModel({{{0,1},{-6,-5}},{{0,1}},{{1,0}}})", //
        "StateSpaceModel({{{0,1},{-6,-5}},{{0,1}},{{1,0}}})");
    // the controllable realization
    check("StateSpaceModel(TransferFunctionModel((s+3)/(s^2+5*s+6), s))", //
        "StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{3,1}},{{0}}})");
    check("StateSpaceModel(TransferFunctionModel((2*s^2+1)/(s^2+5*s+6), s))", //
        "StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{-11,-10}},{{2}}})");
    check("StateSpaceModel(TransferFunctionModel({{1/(s+1), 1/(s+2)},{s/(s+1), 0}}, s))", //
        "StateSpaceModel({{{-1,0},{0,-2}},{{1,0},{0,1}},{{1,1},{-1,0}},{{0,0},{1,0}}})");
    // a polynomial part gets a nilpotent descriptor block
    check("StateSpaceModel(TransferFunctionModel(s^2/(s+1), s))", //
        "StateSpaceModel({{{-1,0,0},{0,1,0},{0,0,1}},{{1},{0},{1}},{{1,-1,1}},{{0}},{{1,0,\n" //
            + "0},{0,0,1},{0,0,0}}})");
    check("TransferFunctionModel(StateSpaceModel(TransferFunctionModel(s^2/(s+1), s)))", //
        "TransferFunctionModel({{{s^2}},1+s},s)");
    check("StateSpaceModel(TransferFunctionModel({{1/(s+1), s^2/(s+2)},{s/(s+1), 3}}, s))", //
        "StateSpaceModel({{{-1,0,0,0},{0,-2,0,0},{0,0,1,0},{0,0,0,1}},{{1,0},{0,1},{0,0},{\n" //
            + "0,1}},{{1,4,-1,2},{-1,0,0,-3}},{{0,0},{1,0}},{{1,0,0,0},{0,1,0,0},{0,0,0,1},{0,0,\n" //
            + "0,0}}})");
    // a static gain has no states
    check("StateSpaceModel(TransferFunctionModel(5, s))", //
        "StateSpaceModel({{},{},{},{{5}}})");
    check("TransferFunctionModel(StateSpaceModel({{},{},{},{{5}}}))", //
        "TransferFunctionModel({{{5}},1},s)");
    // a delay is a factor of the output
    check("StateSpaceModel(TransferFunctionModel({{E^(-s)/(s+1), 2/(s+1)}}, s))", //
        "StateSpaceModel({{{-1,0},{0,-1}},{{1,0},{0,1}},{{SystemsModelDelay(1),2}},{{0,0}}})");
    check("StateSpaceModel(TransferFunctionModel((z-1/2)/(z^2+1/4), z, SamplingPeriod->1/10))", //
        "StateSpaceModel({{{0,1},{-1/4,0}},{{0},{1}},{{-1/2,1}},{{0}}},SamplingPeriod->1/\n" //
            + "10)");
  }

  @Test
  public void testTransferFunctionOfStateSpaceModel() {
    // over the characteristic polynomial, nothing cancelled
    check("TransferFunctionModel(StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{3,1}},{{0}}}))", //
        "TransferFunctionModel({{{3+s}},6+5*s+s^2},s)");
    check("TransferFunctionModel(StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{3,1}},{{2}}}), w)", //
        "TransferFunctionModel({{{15+11*w+2*w^2}},6+5*w+w^2},w)");
    check("TransferFunctionModel(StateSpaceModel({{{0,1},{-6,-5}},{{0,1},{1,0}},{{1,0},{1,1}}}))", //
        "TransferFunctionModel({{{1,5+s},{1+s,-1+s}},6+5*s+s^2},s)");
    // an uncontrollable state stays in the denominator
    check("TransferFunctionModel(StateSpaceModel({{{-1,0},{0,-2}},{{1},{0}},{{1,1}}}), s)", //
        "TransferFunctionModel({{{2+s}},2+3*s+s^2},s)");
    // round trip
    check("TransferFunctionModel(StateSpaceModel(TransferFunctionModel((7*s+2)/(s^3+2*s+5), s)))", //
        "TransferFunctionModel({{{2+7*s}},5+2*s+s^3},s)");
    // the model as a function
    check("StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{3,1}},{{0}}})[2]", //
        "Missing()");
    check("TransferFunctionModel((s+3)/(s^2+5*s+6), s)[x]", //
        "{{(3+x)/(6+5*x+x^2)}}");
    check("TransferFunctionModel(E^(-2*s)/(s+1), s)[1]", //
        "{{SystemsModelDelay(2)/2}}");
    check("TransferFunctionModel(SystemsModelDelay(3)/(s+1), s)", //
        "TransferFunctionModel({{{SystemsModelDelay(3)}},1+s},s)");
    check("TransferFunctionModel(SystemsModelDelay(3)/(s+1), s)[1]", //
        "{{SystemsModelDelay(3)/2}}");
    check("{SystemsModelDelay(0), SystemsModelDelay(t)}", //
        "{1,SystemsModelDelay(t)}");
  }

  @Test
  public void testStructureMatrices() {
    check("ControllabilityMatrix(StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{1,0}}}))", //
        "{{0,1},{1,-5}}");
    check("ObservabilityMatrix(StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{1,0}}}))", //
        "{{1,0},{0,1}}");
    check("ControllabilityMatrix(StateSpaceModel({{{a,0},{0,b}},{{1},{1}},{{1,1}}}))", //
        "{{1,a},{1,b}}");
    check("ObservabilityMatrix(StateSpaceModel({{{1,1,0},{0,1,0},{0,0,2}},{{0,1},{1,0},{0,1}},"
        + "{{1,0,0},{0,0,1}}}))", //
        "{{1,0,0},{0,0,1},{1,1,0},{0,0,2},{1,2,0},{0,0,4}}");
    // only a state-space model
    check("ControllabilityMatrix(TransferFunctionModel(1/(s^2+3*s+2), s))", //
        "ControllabilityMatrix(TransferFunctionModel({{{1}},2+3*s+s^2},s))");
    check("ObservabilityMatrix(x)", //
        "ObservabilityMatrix(x)");
  }

  @Test
  public void testFinancialDerivative() {
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->55.,\"Expiration\"->0.5},"
        + "{\"InterestRate\"->0.04,\"Volatility\"->0.25,\"CurrentPrice\"->50.,\"Dividend\"->0.01})", //
        "1.93955");
    check("FinancialDerivative({\"European\",\"Put\"},{\"StrikePrice\"->55.,\"Expiration\"->0.5},"
        + "{\"InterestRate\"->0.04,\"Volatility\"->0.25,\"CurrentPrice\"->50.,\"Dividend\"->0.01})", //
        "6.09986");
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->55.,\"Expiration\"->0.5},"
        + "{\"InterestRate\"->0.04,\"Volatility\"->0.25,\"CurrentPrice\"->50.},\"Greeks\")", //
        "{Delta->0.367821,Gamma->0.0426345,Rho->8.18054,Theta->-3.98527,Vega->13.32329}");
    check("FinancialDerivative({\"European\",\"Put\"},{\"StrikePrice\"->55.,\"Expiration\"->0.5},"
        + "{\"InterestRate\"->0.04,\"Volatility\"->0.25,\"CurrentPrice\"->50.},"
        + "{\"Delta\",\"Theta\",\"Value\"})", //
        "{-0.632179,-1.82883,5.94088}");
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->100,\"Expiration\"->1},"
        + "{\"InterestRate\"->1/20,\"Volatility\"->1/5,\"CurrentPrice\"->100})", //
        "10.45058");
    check("FinancialDerivative({\"American\",\"Call\"},{\"StrikePrice\"->100,\"Expiration\"->1},"
        + "{\"InterestRate\"->1/20,\"Volatility\"->1/5,\"CurrentPrice\"->100})", //
        "FinancialDerivative({American,Call},{StrikePrice->100,Expiration->1},{InterestRate->\n" //
            + "1/20,Volatility->1/5,CurrentPrice->100})");
    // non-numeric parameters, unknown properties and missing contract parameters
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->k,\"Expiration\"->1},"
        + "{\"InterestRate\"->1/20,\"Volatility\"->1/5,\"CurrentPrice\"->100})", //
        "FinancialDerivative({European,Call},{StrikePrice->k,Expiration->1},{InterestRate->\n" //
            + "1/20,Volatility->1/5,CurrentPrice->100})");
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->100,\"Expiration\"->1},"
        + "{\"InterestRate\"->1/20,\"Volatility\"->1/5,\"CurrentPrice\"->100},\"Omega\")", //
        "FinancialDerivative({European,Call},{StrikePrice->100,Expiration->1},{InterestRate->\n" //
            + "1/20,Volatility->1/5,CurrentPrice->100},Omega)");
    check("FinancialDerivative({\"European\",\"Call\"},{\"StrikePrice\"->100},"
        + "{\"InterestRate\"->1/20,\"Volatility\"->1/5,\"CurrentPrice\"->100})", //
        "FinancialDerivative({European,Call},{StrikePrice->100},{InterestRate->1/20,Volatility->\n" //
            + "1/5,CurrentPrice->100})");
  }

  @Test
  public void testCashflow() {
    check("TimeValue(Cashflow({-100,30,40,50}), 0.05)", //
        "8.04449");
    check("TimeValue(Cashflow({-100,30,40,50}), r, 3)", //
        "50+40*(1+r)+30*(1+r)^2-100*(1+r)^3");
    check("TimeValue(Cashflow({{0,-100},{1.5,60},{3,60}}), 0.04)", //
        "9.91174");
    check("TimeValue(Cashflow({10,10,10}, 1/2), 1/10, 1)", //
        "21+Sqrt(110)");
  }
}
