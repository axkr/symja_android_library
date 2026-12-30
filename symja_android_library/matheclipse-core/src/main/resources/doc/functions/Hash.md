## Hash

```
Hash(expression)
```

> the `Hash` function computes a hash value for any `expression`. It can generate both non-cryptographic integer hash codes and cryptographic hashes.  

```
Hash(expression, hash-type)
```

> computes a hash of the specified `hash-type`. A string is hashed by its UTF-8 bytes, a `ByteArray` by its bytes, any other expression by the bytes of its WXF serialization (see `BinarySerialize`), so that `12345` and `"12345"` hash differently.

```
Hash(expression, hash-type, format)
```

> gives the hash in the `format`.

The hash types, case-sensitive, are `"Expression"` (the default), `"MD2"`, `"MD4"`, `"MD5"`, `"RIPEMD160"`, `"RIPEMD160SHA256"` (RIPEMD-160 of the SHA-256 digest), `"SHA"` (SHA-1), `"SHA224"`, `"SHA256"`, `"SHA384"`, `"SHA512"`, `"SHA256SHA256"` (SHA-256 applied twice), `"SHA3-224"`, `"SHA3-256"`, `"SHA3-384"`, `"SHA3-512"`, `"Keccak224"`, `"Keccak256"`, `"Keccak384"`, `"Keccak512"` (the Keccak hashes before the SHA-3 padding), `"CRC32"` and `"Adler32"`.

The formats are `"Integer"` (the default), `"HexString"`, `"HexStringLittleEndian"` (the bytes in reverse order), `"DecimalString"`, `"Base36String"`, `"Base64Encoding"` and `"ByteArray"`. The `"HexString"`, `"HexStringLittleEndian"`, `"DecimalString"` and `"Base36String"` formats are padded with zeros to the width of the largest digest of the type; `"Base64Encoding"` encodes the digest bytes as they are.

### Examples

```
>> Hash("symja", "Keccak256", "HexString")
04b8e3278298433a05a8bfaf39f7cce1853ad0b63080cfeca8da13d14a313d9c

>> Hash("symja", "CRC32", "HexStringLittleEndian")
8408cf8b

>> Hash("symja", "RIPEMD160", "HexString")
1fb7cbf59d844a63ecd2fd0ce77bd5d590b8fc9e
```

### Related terms 
[FileHash](FileHash.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Hash](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Hash.java#L32)
