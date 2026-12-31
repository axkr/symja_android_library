## SubMinus

```
SubMinus(x)
```

> shows `x` with the subscript `-`.

It has no evaluation of its own; a definition like `SubMinus(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(SubMinus(x))
SubscriptBox(x,-)

>> TeXForm(SubMinus(x))
{x}_-
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
