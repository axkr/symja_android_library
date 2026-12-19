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
  public void testFinancialBond() {
    // a bond at par, 5 years after the issue
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->6/100,\"Maturity\"->12},"
        + "{\"InterestRate\"->6/100,\"Settlement\"->5})", //
        "1000");
    check("FinancialBond({\"FaceValue\"->p,\"Coupon\"->c,\"Maturity\"->n,\"CouponInterval\"->1/f},"
        + "{\"InterestRate\"->r,\"Settlement\"->0})", //
        "p/(1+r/f)^(f*n)+(c*p*(1-1/(1+r/f)^(f*n)))/r");
    // without the accrued interest, half a coupon interval after a coupon
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->0.044,\"Maturity\"->8,"
        + "\"CouponInterval\"->1/2},{\"InterestRate\"->0.05,\"Settlement\"->3/4},"
        + "{\"Value\",\"FullValue\",\"AccruedInterest\",\"AccruedFactor\",\"RemainingCoupons\"})", //
        "{963.8173,974.8173,11.0,1/2,15}");
    // another redemption value, without interest
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->5,"
        + "\"RedemptionValue\"->110},{\"InterestRate\"->0,\"Settlement\"->0},"
        + "{\"Value\",\"Duration\"})", //
        "{160,35/8}");
    check("FinancialBond({\"FaceValue\"->500,\"Coupon\"->c,\"Maturity\"->Infinity},"
        + "{\"InterestRate\"->y,\"Settlement\"->0},{\"Value\",\"ModifiedDuration\"})", //
        "{(500*c)/y,1/y}");
    // the amounts of the coupons as a function of the time
    check("FinancialBond({\"FaceValue\"->300,\"Coupon\"->(7+#&),\"Maturity\"->3},"
        + "{\"InterestRate\"->y,\"Settlement\"->0})", //
        "310/(1+y)^3+9/(1+y)^2+8/(1+y)");
    // the constant force of interest of the rate 1/20
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->1/20,\"Maturity\"->6},"
        + "{\"InterestRate\"->(Log(21/20)&),\"Settlement\"->0},{\"Value\",\"Convexity\"})", //
        "{1000,Missing(NotApplicable)}");
    // only the redemption at the maturity
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->5},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->5},{\"Value\",\"RemainingCoupons\"})", //
        "{100,0}");
    // the maturity is no coupon time
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/5,\"Maturity\"->3/2},"
        + "{\"InterestRate\"->0.2,\"Settlement\"->0},{\"Value\",\"RemainingCoupons\"})", //
        "{100.0,2}");
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/5,\"Maturity\"->3/2},"
        + "{\"InterestRate\"->0,\"Settlement\"->0})", //
        "130");
  }

  @Test
  public void testFinancialBondTermStructure() {
    // the rates of the first and the second year
    check("FinancialBond({\"FaceValue\"->1100,\"Coupon\"->1/10,\"Maturity\"->2},"
        + "{\"InterestRate\"->{1/10,1/4},\"Settlement\"->0},{\"Value\",\"ModifiedDuration\"})", //
        "{980,Missing(NotApplicable)}");
    check("FinancialBond({\"FaceValue\"->1100,\"Coupon\"->0.1,\"Maturity\"->2},"
        + "{\"InterestRate\"->{0.1,0.25},\"Settlement\"->0})", //
        "980.0");
    // the yields up to the times 1 and 2
    check("FinancialBond({\"FaceValue\"->1100,\"Coupon\"->1/10,\"Maturity\"->2},"
        + "{\"InterestRate\"->{1->1/10,2->Sqrt(11/8)-1},\"Settlement\"->0})", //
        "980");
    // the rate 1/4 of the second year for each half of it
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->0,\"Maturity\"->2,"
        + "\"CouponInterval\"->1/2},{\"InterestRate\"->{1->0,2->Sqrt(5/4)-1},"
        + "\"Settlement\"->0})", //
        "6400/81");
    // no rate for the last year; the rate changes between two coupons; no rates
    check("Table(Head(FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->4,"
        + "\"CouponInterval\"->2},{\"InterestRate\"->r,\"Settlement\"->0})),"
        + "{r,{{2->1/10},{1->1/10,4->1/8},{{1,1/10},{4,1/8}}}})", //
        "{FinancialBond,FinancialBond,FinancialBond}");
    // the duration and the convexity are derivatives of the full value
    check("With({v=FinancialBond({\"FaceValue\"->p,\"Coupon\"->1/8,\"Maturity\"->3,"
        + "\"CouponInterval\"->1/2},{\"InterestRate\"->r,\"Settlement\"->1/3},"
        + "{\"FullValue\",\"ModifiedDuration\",\"Convexity\"})},"
        + "Chop(N({-D(v[[1]],r)/v[[1]]-v[[2]],D(v[[1]],{r,2})/v[[1]]-v[[3]]}/.r->1/7),10^-10))", //
        "{0,0}");
  }

  @Test
  public void testFinancialBondDates() {
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->3/100,\"Maturity\"->{2029,9,15},"
        + "\"CouponInterval\"->1/2},{\"InterestRate\"->0.04,\"Settlement\"->{2024,5,10}},"
        + "{\"CouponPeriodDays\",\"CouponToSettlementDays\",\"SettlementToCouponDays\","
        + "\"NextCouponDate\",\"PreviousCouponDate\",\"RemainingCoupons\",\"AccruedInterest\"})", //
        "{184,56,128,DateObject({2024,9,15},Day),DateObject({2024,3,15},Day),11,105/23}");
    // the accrued interest for the conventions which count the days
    check("Table(FinancialBond({\"FaceValue\"->1000,\"Coupon\"->36/1000,"
        + "\"Maturity\"->{2027,8,31},\"CouponInterval\"->1/2},{\"InterestRate\"->1/25,"
        + "\"Settlement\"->{2024,3,31},\"DayCountBasis\"->b},\"AccruedInterest\"),"
        + "{b,{Automatic,\"30/360\",\"30E/360\",\"30E+/360\",\"Actual/360\",\"Actual/365\","
        + "\"ActualISDA\",\"ActualAFB\",\"Actual/365L\"}})", //
        "{279/92,3,31/10,16/5,31/10,1116/365,186/61,186/61,186/61}");
    // the days of the period by the length of a year
    check("Table(FinancialBond({\"FaceValue\"->1000,\"Coupon\"->1/20,"
        + "\"Maturity\"->{2031,10,31},\"CouponInterval\"->1/2},{\"InterestRate\"->1/25,"
        + "\"Settlement\"->{2025,5,31},\"DayCountBasis\"->b},{\"CouponPeriodDays\","
        + "\"CouponToSettlementDays\",\"SettlementToCouponDays\"}),"
        + "{b,{Automatic,\"30/360\",\"30E+/360\",\"Actual/360\",\"Actual/365\"}})", //
        "{{184,31,153},{180,30,150},{180,31,150},{180,31,153},{365/2,31,153}}");
    // the maturity is the last day of a month
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->1/20,\"Maturity\"->{2030,2,28},"
        + "\"CouponInterval\"->1/4},{\"InterestRate\"->1/25,\"Settlement\"->{2025,6,30}},"
        + "{\"PreviousCouponDate\",\"NextCouponDate\"})", //
        "{DateObject({2025,5,31},Day),DateObject({2025,8,31},Day)}");
    // on a coupon date at par
    check("FinancialBond({\"FaceValue\"->1000,\"Coupon\"->1/20,\"Maturity\"->{2030,6,30}},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->{2026,6,30}})", //
        "1000");
  }

  @Test
  public void testFinancialBondInvalid() {
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->0})", //
        "FinancialBond({FaceValue->100,Coupon->1/10},{InterestRate->1/20,Settlement->0})");
    check("FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->5},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->0},\"NextCouponDate\")", //
        "Missing(NotApplicable)");
    // after the maturity; a date and a number; an unknown property
    check("Head(FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->5},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->6}))", //
        "FinancialBond");
    check("Head(FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->{2030,1,1}},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->5}))", //
        "FinancialBond");
    check("Head(FinancialBond({\"FaceValue\"->100,\"Coupon\"->1/10,\"Maturity\"->5},"
        + "{\"InterestRate\"->1/20,\"Settlement\"->0},\"Price\"))", //
        "FinancialBond");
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
