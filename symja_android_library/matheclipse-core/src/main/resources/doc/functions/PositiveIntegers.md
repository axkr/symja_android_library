## PositiveIntegers

```
PositiveIntegers
```

> is the domain of the positive integers `1, 2, 3, ...`. It is used with `Element` and in assumptions.

`PositiveIntegers` has no evaluation of its own.

### Examples

```
>> Element(4, PositiveIntegers)
True

>> Element(0, PositiveIntegers)
False

>> Refine(m >= 1, Element(m, PositiveIntegers))
True

>> Refine(Sin(m*Pi), Element(m, PositiveIntegers))
0
```

### Related terms 
[Element](Element.md), [Integers](Integers.md), [NonNegativeIntegers](NonNegativeIntegers.md), [NegativeIntegers](NegativeIntegers.md), `PositiveReals`, [Refine](Refine.md)
