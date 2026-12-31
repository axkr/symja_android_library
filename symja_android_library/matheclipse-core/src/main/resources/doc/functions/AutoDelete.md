## AutoDelete

```
AutoDelete -> bool
```

> is an option of boxes such as `GridBox`, which says whether the box is deleted as a whole when its content is edited.

`AutoDelete` has no evaluation of its own. `ToBoxes` writes it for grids and number forms.

### Examples

```
>> ToBoxes(NumberForm(2.5, 3))
TagBox(InterpretationBox(StyleBox("2.5",ShowStringCharacters->False),2.5,AutoDelete->True),#1&)
```

### Related terms
[DeleteWithContents](DeleteWithContents.md), `ToBoxes`, `GridBox`
