# Obfuscation agresif: nama kelas diacak dan dipindah ke paket tunggal.
-repackageclasses 'k'
-allowaccessmodification
-overloadaggressively
# Hapus log di build rilis
-assumenosideeffects class android.util.Log { *; }
# BouncyCastle: hanya Ed25519 yang dipakai
-dontwarn org.bouncycastle.**
