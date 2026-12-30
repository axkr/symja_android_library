## FinancialBond

```
FinancialBond({"FaceValue" -> f, "Coupon" -> c, "Maturity" -> m}, {"InterestRate" -> r, "Settlement" -> s})
```

> returns the value of a bond at the time `s` without the accrued interest.

```
FinancialBond(params, ambientparams, prop)
```

> returns the property `prop`, a list of properties or all properties as `"Rules"`.

The bond pays the coupon rate `c` per year until the maturity `m`, and then the face value. The maturity and the settlement are both numbers of years or both dates. If the maturity is the last day of a month, the coupon dates are last days of months, too. Other parameters are:

* `"CouponInterval"` - the years between two coupons, `1` by default
* `"RedemptionValue"` - the payment at the maturity if it isn't the face value
* `"DayCountBasis"` - the convention for the days of a bond with dates: `"30/360"`, `"30E/360"`, `"30E/360German"`, `"30E+/360"`, `"Actual/360"`, `"Actual/365"`, `"Actual/365L"`, `"ActualICMA"`, `"ActualISDA"` or `"ActualAFB"`

The yield `r` per year is compounded once per coupon interval. A pure function as `"Coupon"` gives the amount of the coupon at a time, a pure function as `"InterestRate"` the force of interest. For a settlement at the time `0` the interest rate may also be a list with the rates of the successive years, or a list of rules `t -> r` with the effective yields up to the times `t`.

The properties are `"Value"`, `"FullValue"`, `"AccruedInterest"`, `"AccruedFactor"`, `"Duration"`, `"ModifiedDuration"`, `"Convexity"` and `"RemainingCoupons"`, and for a bond with dates also `"CouponPeriodDays"`, `"CouponToSettlementDays"`, `"SettlementToCouponDays"`, `"NextCouponDate"` and `"PreviousCouponDate"`. A property which doesn't apply, such as the convexity for an interest rate which isn't constant, is `Missing("NotApplicable")`.

See:
* [Wikipedia - Bond valuation](https://en.wikipedia.org/wiki/Bond_valuation)
* [Wikipedia - Day count convention](https://en.wikipedia.org/wiki/Day_count_convention)

### Examples

A bond with the yield as coupon rate costs its face value:

```
>> FinancialBond({"FaceValue" -> 1000, "Coupon" -> 6/100, "Maturity" -> 12}, {"InterestRate" -> 6/100, "Settlement" -> 0})
1000

>> FinancialBond({"FaceValue" -> 1000, "Coupon" -> 0.044, "Maturity" -> 8, "CouponInterval" -> 1/2}, {"InterestRate" -> 0.05, "Settlement" -> 3/4}, {"Value", "FullValue", "AccruedInterest"})
{963.8173,974.8173,11.0}

>> FinancialBond({"FaceValue" -> 1100, "Coupon" -> 1/10, "Maturity" -> 2}, {"InterestRate" -> {1/10, 1/4}, "Settlement" -> 0})
980
```

### Related terms
[Annuity](Annuity.md), [AnnuityDue](AnnuityDue.md), [EffectiveInterest](EffectiveInterest.md), [TimeValue](TimeValue.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FinancialBond](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FinancialBond.java#L45)
