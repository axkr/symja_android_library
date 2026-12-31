## MultilineFunction

```
MultilineFunction -> f
```

> is an option of boxes such as `FractionBox` and `SuperscriptBox`: the function which writes the box if it doesn't fit in one line.

`MultilineFunction` has no evaluation of its own. `ToBoxes` writes `MultilineFunction -> None` for derivatives, so they stay in one line.

### Examples

```
>> ToBoxes(f'(x))
RowBox({SuperscriptBox(f,′,MultilineFunction->None),[,x,]})
```

### Related terms
`ToBoxes`, `FractionBox`, `SuperscriptBox`
