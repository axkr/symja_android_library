## Decrypt

```
Decrypt(key, encrypted)
```

> decrypts the `EncryptedObject` `encrypted` with the `SymmetricKey`, the password or the RSA key `key`. A key which doesn't fit gives `$Failed`.

See
* [Wikipedia - Encryption](https://en.wikipedia.org/wiki/Encryption)

### Examples

```
>> k = GenerateSymmetricKey();

>> Decrypt(k, Encrypt(k, "some text"))
some text

>> Decrypt(GenerateSymmetricKey(), Encrypt(k, "abc"))
$Failed
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [Encrypt](Encrypt.md), [GenerateDigitalSignature](GenerateDigitalSignature.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Decrypt](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L403)
