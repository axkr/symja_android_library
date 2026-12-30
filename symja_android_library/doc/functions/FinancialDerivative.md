## FinancialDerivative

```
FinancialDerivative({"European", type}, {"StrikePrice" -> k, "Expiration" -> t}, {"InterestRate" -> r, "Volatility" -> v, "CurrentPrice" -> s, "Dividend" -> q})
FinancialDerivative(instrument, params, ambient, prop)
```

> gives the Black-Scholes-Merton value of a European `"Call"` or `"Put"` option with the strike price `k` and the time `t` to expiration, at the continuous interest rate `r`, the volatility `v`, the current price `s` of the underlying and its continuous dividend yield `q` (default 0). The property `prop` is `"Value"` (the default), one of the Greeks `"Delta"`, `"Gamma"`, `"Rho"`, `"Theta"`, `"Vega"`, `"Greeks"` for all of them as rules, or a list of properties. `"Theta"` is the change of the value per year of calendar time. The Greeks are the exact derivatives of the closed form. The parameters must be numeric (message `checknumeric`); the result is a machine number. An unknown property prints `checkretparam`, a missing contract parameter `checkcp`.

### Examples

```
>> FinancialDerivative({"European","Call"},{"StrikePrice"->100,"Expiration"->1},{"InterestRate"->1/20,"Volatility"->1/5,"CurrentPrice"->100})
10.45058

>> FinancialDerivative({"European","Call"},{"StrikePrice"->55.,"Expiration"->0.5},{"InterestRate"->0.04,"Volatility"->0.25,"CurrentPrice"->50.},"Greeks")
{Delta->0.367821,Gamma->0.0426345,Rho->8.18054,Theta->-3.98527,Vega->13.32329}
```

### Related terms
[TimeValue](TimeValue.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FinancialDerivative](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FinancialFunctions.java#L331)
