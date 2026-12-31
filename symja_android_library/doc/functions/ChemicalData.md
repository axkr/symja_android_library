## ChemicalData

```
ChemicalData("name", "property")
```

> gives a property of the chemical compound `name`.

```
ChemicalData("name")
```

> gives the structure diagram of the compound.

```
ChemicalData()
```

> gives the list of the compounds which are available.

```
ChemicalData("Properties")
```

> gives the list of the properties.

See
* [Wikipedia - Chemical compound](https://en.wikipedia.org/wiki/Chemical_compound)

### Examples

```
>> ChemicalData("Water", "MolecularFormulaString")
H2O

>> ChemicalData("Caffeine", "MolecularMass")
Quantity(194.19,"AtomicMassUnit")

>> ChemicalData("Ethanol", "SMILES")
CCO

>> ChemicalData("Ethanol", "ElementTally")
{{C,2},{H,6},{O,1}}

>> Take(ChemicalData(), 3)
{Entity(Chemical,Water),Entity(Chemical,HydrogenPeroxide),Entity(Chemical,Ammonia)}
```

### Related terms
[ElementData](ElementData.md), `Molecule`, `Entity`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChemicalData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-chem/src/main/java/org/matheclipse/chem/builtin/ChemicalDataFunctions.java#L415)
