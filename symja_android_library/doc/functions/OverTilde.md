## OverTilde

```
OverTilde(x)
```

> shows a tilde over `x`.

It has no evaluation of its own; a definition like `OverTilde(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(OverTilde(x))
OverscriptBox(x,~)

>> TeXForm(OverTilde(x))
\tilde{x}
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
