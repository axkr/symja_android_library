## RandomInstance

```
RandomInstance(seq)
```

> replaces each ambiguity letter of the [BioSequence](BioSequence.md) `seq` by a random one of the letters it stands for.

```
RandomInstance(seq, n)
```

> gives a list of `n` such sequences.

In a DNA sequence `N` can become any of the letters `A`, `C`, `G` and `T`, and `R` one of `A` and `G`. In a peptide `B` becomes `D` or `N`, and `X` any amino acid. The option `RandomSeeding -> s` gives the same sequences each time.

The function is part of the `matheclipse-bio` module. Geometric scenes are not supported.

### Examples

```
>> RandomInstance(BioSequence("DNA", "ACGT"))
BioSequence[Type: DNA, Content: ACGT (4 letters)]

>> StringLength(RandomInstance(BioSequence("DNA", "ANNT")))
4
```

### Related terms
[BioSequence](BioSequence.md), [BioSequenceInstances](BioSequenceInstances.md), [RandomChoice](RandomChoice.md), `SeedRandom`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of RandomInstance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-bio/src/main/java/org/matheclipse/bio/builtin/BioSequenceFunctions.java#L627)
