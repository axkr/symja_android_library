## OverBar

```
OverBar(x)
```

> shows a bar over `x`.

It has no evaluation of its own; a definition like `OverBar(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(OverBar(x))
OverscriptBox(x,_)

>> TeXForm(OverBar(x))
\overline{x}
```

### Related terms 
[OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
