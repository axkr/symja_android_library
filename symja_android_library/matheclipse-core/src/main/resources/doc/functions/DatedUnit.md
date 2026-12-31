## DatedUnit

```
DatedUnit(unit, date)
```

> a unit, like a currency, whose value is the one it had at `date`, a year like `1990` or a date list like `{1990}`. It is inert and may be the unit of a `Quantity`.

```
DatedUnit(unit)
```

> without a date it is `unit`.

### Examples

```
>> DatedUnit("USDollars")
USDollars

>> Quantity(5, DatedUnit("USDollars", {1990}))
Quantity(5,DatedUnit(USDollars,{1990}))
```

### Related terms
[Quantity](Quantity.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DatedUnit](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/QuantityFunctions.java#L70)
