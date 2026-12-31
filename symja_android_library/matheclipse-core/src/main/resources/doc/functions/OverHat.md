## OverHat

```
OverHat(x)
```

> shows a hat over `x`.

It has no evaluation of its own; a definition like `OverHat(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(OverHat(x))
OverscriptBox(x,^)

>> TeXForm(OverHat(x))
\hat{x}
```

### Related terms 
[OverBar](OverBar.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
