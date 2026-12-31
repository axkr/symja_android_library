## SuperMinus

```
SuperMinus(x)
```

> shows `x` with the superscript `-`.

It has no evaluation of its own; a definition like `SuperMinus(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> ToBoxes(SuperMinus(x))
SuperscriptBox(x,-)

>> TeXForm(SuperMinus(x))
{x}^-
```

### Related terms 
[OverBar](OverBar.md), [OverHat](OverHat.md), [OverTilde](OverTilde.md), [OverDot](OverDot.md), [OverVector](OverVector.md), [UnderBar](UnderBar.md), [SubPlus](SubPlus.md), [SubMinus](SubMinus.md), [SubStar](SubStar.md), [SuperPlus](SuperPlus.md), [SuperStar](SuperStar.md), `SuperDagger`, `Overscript`, `Subscript`
