## FormulaLookup

```
FormulaLookup("query")
FormulaLookup("query", n)
FormulaLookup(All)
```

> gives the names of the `FormulaData` formulas which match every word of the query, case ignored. A word matches a part of the formula's name or a physical quantity of one of its variables. With the module `matheclipse-semantic` there are more formulas, and a word also matches the title or the subject of a formula. With `n` at most `n` names are returned; `All` gives every name.

### Examples

```
>> FormulaLookup("speed length")
{AverageSpeed,EscapeVelocity,ReynoldsNumber,WaveSpeed}

>> FormulaLookup("speed length", 2)
{AverageSpeed,EscapeVelocity}
```

### Related terms 
[FormulaData](FormulaData.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FormulaLookup](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FormulaDataFunctions.java#L316)
