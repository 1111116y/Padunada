# Aturan R8 untuk Padunada.
# kotlinx.serialization, Compose, dan AndroidX membawa aturan konsumen sendiri; di sini hanya pengaman tambahan.

# Snapshot status (FileStateStore) dan meta foto venue didekode lewat serializer yang dibangkitkan plugin.
# Simpan serializer + companion agar JSON lama tetap terbaca setelah optimasi.
-keepclassmembers @kotlinx.serialization.Serializable class com.padunada.app.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.padunada.app.**$$serializer { *; }

# Nama enum disimpan di JSON snapshot (status pembayaran, keluarga venue, dll.).
-keepclassmembers enum com.padunada.app.model.** { *; }

# Stack trace yang masih bisa dibaca saat ada laporan crash.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Credential Manager (Masuk dengan Google): penyedia Play Services dimuat lewat refleksi saat runtime.
# Aturan dari dokumentasi Android Credential Manager untuk build yang diminifikasi.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
