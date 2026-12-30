## TabularColumn

```
TabularColumn({v1, v2, ...})
```

> is one column of a `Tabular`, as `table[[All, key]]` gives it. `Normal` gives the list of values.

`TabularColumn` has no evaluation of its own.

### Examples

```
>> Normal(Tabular({{4, "p"}, {5, "q"}}, {"n", "s"})[[All, "n"]])
{4,5}
```

### Related terms 
[Tabular](Tabular.md), [TabularRow](TabularRow.md)
