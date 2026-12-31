## BondQ

```
BondQ(mol, Bond({i, j}))
BondQ(mol, Bond({i, j}, type))
BondQ(mol, {i, j})
```

> gives `True` if the atoms `i` and `j` of the `Molecule` `mol`, numbered as in `AtomList`, are bonded, and with a `type` (`"Single"`, `"Double"`, `"Triple"` or `"Aromatic"`) if the bond is of that type. A plain pair `{i, j}` is a bond of any type. Anything else gives `False`.

### Examples

```
>> m = Molecule("C=CO"); {BondQ(m, Bond({2, 1})), BondQ(m, Bond({2, 3}, "Double")), BondQ(m, Bond({1, 3})), BondQ(m, {3, 2})}
{True,False,False,True}
```

### Related terms 
`BondList`, `BondCount`, `AtomList`, `Molecule`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BondQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-chem/src/main/java/org/matheclipse/chem/builtin/MoleculeFunctions.java#L267)
