## BioSequenceBackTranslateList

```
BioSequenceBackTranslateList(peptide)
```

> returns a list of DNA sequences with IUPAC ambiguity letters, which together stand for all DNA sequences that translate to the peptide sequence `peptide` with the standard genetic code.

```
BioSequenceBackTranslateList(peptide, gtt)
```

> uses the genetic code translation table `gtt`, given in one of the forms of [BioSequenceTranslate](BioSequenceTranslate.md).

The codons of an amino acid are written with as few degenerate codons as possible, for example `CTN` and `TTR` for the six codons of leucine. The option `MaxItems -> n` (default `10000`) returns only the first `n` sequences. [BioSequenceInstances](BioSequenceInstances.md) gives the unambiguous sequences.

The function is part of the `matheclipse-bio` module, which is based on [BioJava](https://biojava.org).

### Examples

Methionine (`M`) and tryptophan (`W`) have one codon each, lysine (`K`) has `AAA` and `AAG`:

```
>> BioSequenceBackTranslateList(BioSequence("Peptide", "MW"))
{BioSequence[Type: DNA, Content: ATGTGG (6 letters)]}

>> BioSequenceBackTranslateList(BioSequence("Peptide", "MK"))
{BioSequence[Type: DNA, Content: ATGAAR (6 letters)]}
```

Leucine needs two degenerate codons:

```
>> BioSequenceBackTranslateList(BioSequence("Peptide", "L"))
{BioSequence[Type: DNA, Content: CTN (3 letters)],BioSequence[Type: DNA, Content: TTR (3 letters)]}

>> BioSequenceBackTranslateList(BioSequence("Peptide", "LL"), MaxItems -> 1)
{BioSequence[Type: DNA, Content: CTNCTN (6 letters)]}
```

In the vertebrate mitochondrial code `ATA` codes for methionine and `TGA` for tryptophan:

```
>> BioSequenceBackTranslateList(BioSequence("Peptide", "MW"), 2)
{BioSequence[Type: DNA, Content: ATRTGR (6 letters)]}
```

### Related terms
[BioSequence](BioSequence.md), [BioSequenceInstances](BioSequenceInstances.md), [BioSequenceTranslate](BioSequenceTranslate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BioSequenceBackTranslateList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-bio/src/main/java/org/matheclipse/bio/builtin/BioSequenceFunctions.java#L328)
