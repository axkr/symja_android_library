## ShowStringCharacters

```
ShowStringCharacters -> bool
```

> is an option of `StyleBox`, which says whether the quotation marks of strings are shown.

`ShowStringCharacters` has no evaluation of its own. `ToBoxes` writes it for number forms.

### Examples

```
>> ToBoxes(NumberForm(2.5, 3))
TagBox(InterpretationBox(StyleBox("2.5",ShowStringCharacters->False),2.5,AutoDelete->True),#1&)
```

### Related terms
`ShowSpecialCharacters`, `StyleBox`, `ToBoxes`
