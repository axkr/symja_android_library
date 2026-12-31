## SmithWatermanSimilarity

```
SmithWatermanSimilarity(s1, s2)
```

> returns the score of an optimal local alignment of the strings, lists or biomolecular sequences `s1` and `s2`, found with the [Smith-Waterman algorithm](https://en.wikipedia.org/wiki/Smith%E2%80%93Waterman_algorithm).

A local alignment aligns the best matching regions of `s1` and `s2` and leaves out the rest. The result is the largest score of all these alignments.

The elements of a string or a [BioSequence](BioSequence.md) are its characters; a list is aligned element by element. The alignment scores `+1` for two equal elements, `-1` for two different ones and `-1` for each element of a gap. The options are:

* `GapPenalty -> p` - an additional penalty `p` for each gap, so that a gap of `n` elements costs `p + n` (default `0`); `GapPenalty -> {open, extend}` has a penalty `open` for the first element of a gap and `extend` for each further element
* `IgnoreCase -> True` - compare letters ignoring their case (default `False`)
* `SimilarityRules -> "matrix"` - score with a named substitution matrix: `"BLOSUM30"` to `"BLOSUM100"`, `"PAM250"`, `"GONNET250"`, `"IDENTITY"`, `"NUC.4.2"` or `"NUC.4.4"`; the spelling of the name is normalized, so `"NUC44"` works too. A matrix of amino acids also scores the elements of a gap, and only knows letters in upper case; with `IgnoreCase -> True` the letters are converted
* `SimilarityRules -> {{a, b} -> s, ...}` - score `s` for aligning the element `a` with `b`; `a` and `b` may be patterns, as in `{{x_, x_} -> 2, {_, _} -> -1}`. The pair is tried in both orders, and a pair without a rule has the default score. The pair `{a, ""}` scores leaving out `a`, instead of the `-1` for an element of a gap

The named substitution matrices need the `matheclipse-bio` module, which is based on [BioJava](https://biojava.org).

### Examples

```
>> SmithWatermanSimilarity("xxxxABCx", "yABCyyyy")
3.0

>> SmithWatermanSimilarity("abc", "xyz")
0.0

>> SmithWatermanSimilarity({1, 2, 3, 4}, {1, 3, 4})
2.0

>> SmithWatermanSimilarity(BioSequence("DNA", "ACGT"), BioSequence("DNA", "ACGT"))
4.0
```

The global alignment also counts the parts which don't match:

```
>> NeedlemanWunschSimilarity("xxxxABCx", "yABCyyyy")
-5.0
```

With a substitution matrix and ignoring the case:

```
>> SmithWatermanSimilarity("MWAKL", "WAK", SimilarityRules -> "BLOSUM62")
20.0

>> SmithWatermanSimilarity("abc", "ABC", IgnoreCase -> True)
3.0
```

### Related terms
[BioSequence](BioSequence.md), [EditDistance](EditDistance.md), [NeedlemanWunschSimilarity](NeedlemanWunschSimilarity.md), [SequenceAlignment](SequenceAlignment.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SmithWatermanSimilarity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlignmentFunctions.java#L292)
