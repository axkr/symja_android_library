## ColumnKeys

```
ColumnKeys(table)
```

> gives the keys of the columns of the `Tabular` `table`, or `None` for a table without column keys. `Keys(table)` gives the key columns of a table, which are always `None`.

### Examples

```
>> ColumnKeys(Tabular({{4, "p"}}, {"n", "s"}))
{n,s}

>> ColumnKeys(Tabular({{4, "p"}}))
None
```

### Related terms 
[Tabular](Tabular.md), [ToTabular](ToTabular.md), [Keys](Keys.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ColumnKeys](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TabularFunctions.java#L575)
