## FormulaData

```
FormulaData("name")
```

> gives the equation of the physical formula `name` between `QuantityVariable` expressions.

```
FormulaData("name", {"var1" -> value1, "var2" -> value2, ...})
```

> gives the equation with the values of some variables. If one variable is left, the equation is solved for it.

```
FormulaData("name", "property")
```

> gives a property of the formula.

`FormulaData()` gives the names of all formulas, `FormulaData("Properties")` the properties.

A value is a quantity in any unit of the right dimension, or a number in the SI base units. The formulas come
from the graph `OntologyData("Formulas")` in the context `` Semantic` ``.

| Property | Value |
| --- | --- |
| `"Equation"` | the equation |
| `"Name"`, `"Description"`, `"Subject"` | texts |
| `"QuantityVariables"` | the variables with their physical quantities |
| `"QuantityVariableNames"` | the names of the variables |
| `"QuantityVariableDescriptions"` | an association from the variables to their meaning |
| `"ExternalIdentifiers"` | the item of the formula in Wikidata |
| `"OpenMath"` | the equation as an OpenMath object |

### Examples

```
>> FormulaData("OhmsLaw")
QuantityVariable(V,ElectricPotential)==QuantityVariable(I,ElectricCurrent)*QuantityVariable(R,ElectricResistance)

>> FormulaData("HookesLaw", {"F" -> Quantity(2, "Newtons"), "x" -> Quantity(4, "Centimeters")})
QuantityVariable(k,SpringConstant)==Quantity(50,"Newtons"/"Meters")

>> FormulaData("SnellsLaw", "ExternalIdentifiers")
{ExternalIdentifier(WikidataID,Q208391)}

>> FormulaData("HookesLaw", "QuantityVariableDescriptions")
<|F->force,k->spring constant,x->extension|>
```

### Related terms
[FormulaLookup](FormulaLookup.md), [Quantity](Quantity.md), [UnitConvert](UnitConvert.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FormulaData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FormulaDataFunctions.java#L110)
