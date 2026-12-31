## OverDot

```
OverDot(x)
```

> shows a dot over `x`.

It has no evaluation of its own; a definition like `OverDot(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(OverDot(x))
OverscriptBox(x,.)

>> TeXForm(OverDot(x))
\dot{x}
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
