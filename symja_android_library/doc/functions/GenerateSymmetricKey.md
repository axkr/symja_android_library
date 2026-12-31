## GenerateSymmetricKey

```
GenerateSymmetricKey()
```

> gives a random 256-bit AES key `SymmetricKey(<|"Cipher"->"AES256", "BlockMode"->"CBC", "Key"->ByteArray(...), ...|>)`.

```
GenerateSymmetricKey("password")
```

> derives the key from a password with PBKDF2-HMAC-SHA256 and a random salt.

See
* [Wikipedia - Advanced Encryption Standard](https://en.wikipedia.org/wiki/Advanced_Encryption_Standard)

### Examples

```
>> k = GenerateSymmetricKey();

>> {Head(k), Keys(k[[1]]), Length(Normal(k[[1]]["Key"]))}
{SymmetricKey,{Cipher,BlockMode,Key,InitializationVector},32}

>> Decrypt(k, Encrypt(k, "some text"))
some text
```

### Related terms
[GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [Encrypt](Encrypt.md), [Decrypt](Decrypt.md), [GenerateDigitalSignature](GenerateDigitalSignature.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GenerateSymmetricKey](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L181)
