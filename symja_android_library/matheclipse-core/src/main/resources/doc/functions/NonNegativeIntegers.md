## NonNegativeIntegers

```
NonNegativeIntegers
```

> is the domain of the non-negative integers `0, 1, 2, ...`. It is used with `Element` and in assumptions.

`NonNegativeIntegers` has no evaluation of its own.

### Examples

```
>> Element(0, NonNegativeIntegers)
True

>> Element(-1, NonNegativeIntegers)
False

>> Simplify(Floor(m), Element(m, NonNegativeIntegers))
m
```

### Related terms 
[Element](Element.md), [Integers](Integers.md), [PositiveIntegers](PositiveIntegers.md), [NegativeIntegers](NegativeIntegers.md), `PositiveReals`, [Refine](Refine.md)
