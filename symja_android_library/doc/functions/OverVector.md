## OverVector

```
OverVector(x)
```

> shows a vector arrow over `x`.

It has no evaluation of its own; a definition like `OverVector(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(OverVector(x))
OverscriptBox(x,⇀)

>> TeXForm(OverVector(x))
\vec{x}
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
