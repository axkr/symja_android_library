## Annuity

```
Annuity(p, t)
```

or 

```
Annuity(p, t, q)
```

> returns an annuity object.

```
Annuity({p, {first, last}}, t, q)
```

> an annuity with the additional payments `first` at the time `0` and `last` at the time `t`; `Annuity({p, first}, t, q)` has no last payment.
  

See:
* [Wikipedia - Annuity](https://en.wikipedia.org/wiki/Annuity)
 
### Examples

```
>> TimeValue(Annuity(100, 12), .01, 0)
1125.508

>> TimeValue(Annuity(100, 12), EffectiveInterest(.01, 0.25), 12)
1268.515
```

A bond with a coupon of 60 and a face value of 1000 costs its face value if the interest rate is the rate of the coupon:

```
>> TimeValue(Annuity({60, {0, 1000}}, 8), 6/100, 0)
1000
```

### Related terms 
[AnnuityDue](AnnuityDue.md), [EffectiveInterest](EffectiveInterest.md), [TimeValue](TimeValue.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Annuity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FinancialFunctions.java#L33)
