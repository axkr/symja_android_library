## UnderBar

```
UnderBar(x)
```

> shows a bar under `x`.

It has no evaluation of its own; a definition like `UnderBar(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(UnderBar(x))
UnderscriptBox(x,_)

>> TeXForm(UnderBar(x))
\underline{x}
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperMinus](SuperMinus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
