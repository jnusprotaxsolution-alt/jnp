# Kunci DEV (hanya untuk uji coba)

Pasangan kunci ini sengaja ada di repo supaya APK debug bisa diaktivasi saat pengembangan.
Kunci ini **bukan rahasia** dan **tidak boleh** dipakai untuk APK yang dijual.

Build rilis (`assembleRelease`) akan gagal jika `LICENSE_PUBLIC_KEY` masih kunci DEV.
Untuk rilis, jalankan `genkeys` ke folder di luar repo, simpan `private-key.txt` di tempat aman,
lalu build dengan `-PLICENSE_PUBLIC_KEY=<isi public-key.txt>`.
