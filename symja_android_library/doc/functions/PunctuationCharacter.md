## PunctuationCharacter

```
PunctuationCharacter
```

> is a string pattern for a punctuation character: the Unicode punctuation and the ASCII symbols `$ + < = > ^ ` | ~`.

`PunctuationCharacter` has no evaluation of its own.

### Examples

```
>> StringCases("hi, you! ok?", PunctuationCharacter)
{,,!,?}
```

### Related terms 
[StringMatchQ](StringMatchQ.md), [StringCases](StringCases.md), [DigitCharacter](DigitCharacter.md), [LetterCharacter](LetterCharacter.md), [HexadecimalCharacter](HexadecimalCharacter.md), [DatePattern](DatePattern.md)
