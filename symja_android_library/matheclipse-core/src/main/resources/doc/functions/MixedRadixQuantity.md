## MixedRadixQuantity

```
MixedRadixQuantity({d1, d2, ...}, {u1, u2, ...})
```

> gives the quantity with the digits `d1, d2, ...` in the units `u1, u2, ...`, like 5 feet 3 inches, as `Quantity(MixedMagnitude({d1, d2, ...}), MixedUnit({u1, u2, ...}))`.

### Examples

```
>> MixedRadixQuantity({5, 3}, {"Feet", "Inches"})
Quantity(MixedMagnitude({5,3}),MixedUnit({"Feet","Inches"}))

>> UnitConvert(MixedRadixQuantity({5, 3}, {"Feet", "Inches"}), "Inches")
Quantity(63,"Inches")
```

### Related terms 
[Quantity](Quantity.md), `MixedRadix`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MixedRadixQuantity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L496)
