## SubPlus

```
SubPlus(x)
```

> shows `x` with the subscript `+`.

It has no evaluation of its own; a definition like `SubPlus(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(SubPlus(x))
SubscriptBox(x,+)

>> TeXForm(SubPlus(x))
{x}_+
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
