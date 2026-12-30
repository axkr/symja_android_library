## HexadecimalCharacter

```
HexadecimalCharacter
```

> is a string pattern for a hexadecimal digit `0-9`, `a-f` or `A-F`.

`HexadecimalCharacter` has no evaluation of its own.

### Examples

```
>> StringMatchQ("a7F", HexadecimalCharacter ..)
True
```

### Related terms 
[StringMatchQ](StringMatchQ.md), [StringCases](StringCases.md), [DigitCharacter](DigitCharacter.md), [LetterCharacter](LetterCharacter.md), [PunctuationCharacter](PunctuationCharacter.md), [DatePattern](DatePattern.md)
