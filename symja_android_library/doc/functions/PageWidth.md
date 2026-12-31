## PageWidth

```
PageWidth -> n
```

> is an option of `ToString`: the number of characters in a line before the text is broken.

`PageWidth` has no evaluation of its own. It works for `FortranForm`.

### Examples

```
>> StringCount(ToString(FortranForm(Expand((a + b)^9)), PageWidth -> 40), "\n")
6
```

### Related terms
[ToString](ToString.md), [FortranForm](FortranForm.md)
