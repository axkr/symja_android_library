## SuperStar

```
SuperStar(expr)
```

> shows `expr` with a star as its superscript.

`SuperStar` has no evaluation of its own. `TeXForm` and `ToBoxes` write the star.

### Examples

```
>> TeXForm(SuperStar(a) + 1)
1 + {a}^*

>> ToBoxes(SuperStar(a))
SuperscriptBox(a,*)
```

### Related terms
`SuperDagger`, `Superscript`
