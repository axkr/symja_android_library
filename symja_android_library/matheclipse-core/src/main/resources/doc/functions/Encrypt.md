## Encrypt

```
Encrypt(key, expr)
```

> encrypts `expr` with a `SymmetricKey`, a password string or an RSA `PublicKey` or `PrivateKey` and gives an `EncryptedObject(<|"Data"->ByteArray(...), ...|>)`. A string is encrypted in UTF-8, a `ByteArray` as it is and any other expression in its binary serialization; `Decrypt` gives back an expression of the same kind.

See
* [Wikipedia - Encryption](https://en.wikipedia.org/wiki/Encryption)

### Examples

```
>> k = GenerateSymmetricKey();

>> e = Encrypt(k, g(y, {3,-5/7}));

>> {Head(e), Keys(e[[1]])}
{EncryptedObject,{Data,InitializationVector,OriginalForm}}

>> Decrypt(k, e)
g(y,{3,-5/7})

>> Decrypt("pass phrase", Encrypt("pass phrase", {4,5,6}))
{4,5,6}
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [Decrypt](Decrypt.md), [GenerateDigitalSignature](GenerateDigitalSignature.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Encrypt](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L351)
