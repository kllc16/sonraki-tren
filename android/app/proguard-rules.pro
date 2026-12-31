# Çökme kaydında dosya ve satır okunabilsin.
-keepattributes SourceFile,LineNumberTable

# Fotoğraftan yazı okuma (ML Kit) parçalarını adıyla bulup boş kurucusuyla başlatır; R8 bunu göremez ve kurucuyu siler.
# Bu satır olmadan uygulama açılır ama hiçbir fotoğraf okunamaz.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# PDF okuyucu JPEG 2000 resimler için isteğe bağlı bir kütüphane arar; tarifede yalnız yazı okunduğu için eklenmedi.
-dontwarn com.gemalto.jp2.**
