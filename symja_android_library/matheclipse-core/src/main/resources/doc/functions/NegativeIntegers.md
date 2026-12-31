## NegativeIntegers

```
NegativeIntegers
```

> is the domain of the negative integers `-1, -2, -3, ...`. It is used with `Element` and in assumptions.

`NegativeIntegers` has no evaluation of its own.

### Examples

```
>> Element(-3, NegativeIntegers)
True

>> Element(2.0, NegativeIntegers)
False

>> Refine(Abs(m), Element(m, NegativeIntegers))
-m
```

### Related terms 
[Element](Element.md), [Integers](Integers.md), [PositiveIntegers](PositiveIntegers.md), [NonNegativeIntegers](NonNegativeIntegers.md), `PositiveReals`, [Refine](Refine.md)
